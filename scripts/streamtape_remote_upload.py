#!/usr/bin/env python3
"""
Streamtape Remote Upload & Auto-Renewer for CFilm
Automates server-side remote uploading of video links into structured folders:
- Movies: Uploaded DIRECTLY into root 'peliculas' folder (no subfolder created).
- Series: Root 'series' -> Subfolder '[Clean Title]' -> Subfolder 's[Season]' (auto-created if missing).
- Anime: Root 'anime' -> Subfolder '[Clean Title]' -> Subfolder 's[Season]' (auto-created if missing).

100% Automated Inactive Videos Renewer:
- Reads 'inactivos.txt' automatically.
- Advanced Romaji & Anime particle detection (handles particles like ' no ', ' ga ', ' wo ' even across underscores/dashes).
- Triggers remote upload into the correct root folder ('peliculas', 'series', or 'anime').
- Performs targeted cleanup: checks root and target destination folder for old/duplicate files.
"""

import sys
import os
import re
import json
import time
import ssl
import argparse
import urllib.request
import urllib.parse
from typing import Dict, Any, Optional, List, Tuple

BASE_API_URL = "https://api.streamtape.com"

# SSL Context for HTTPS requests
ssl_context = ssl._create_unverified_context()

def load_credentials_from_secrets(secrets_file: str) -> Tuple[Optional[str], Optional[str], Optional[str]]:
    """Tries to read STREAMTAPE_LOGIN, STREAMTAPE_KEY, and STREAMTAPE_COOKIE from secrets.properties."""
    login, key, cookie = None, None, None
    if os.path.exists(secrets_file):
        try:
            with open(secrets_file, "r", encoding="utf-8") as f:
                for line in f:
                    line = line.strip()
                    if line.startswith("STREAMTAPE_LOGIN="):
                        login = line.split("=", 1)[1].strip()
                    elif line.startswith("STREAMTAPE_KEY="):
                        key = line.split("=", 1)[1].strip()
                    elif line.startswith("STREAMTAPE_COOKIE="):
                        cookie = line.split("=", 1)[1].strip()
        except Exception as e:
            print(f"[!] Warning reading secrets file: {e}")
    return login, key, cookie

def send_dev_notification(subject: str, message: str, topic: str = "cfilm_alertas_streamtape"):
    """Sends a real-time push notification to developer's phone/devices via ntfy.sh (ASCII safe headers)."""
    try:
        url = f"https://ntfy.sh/{topic}"
        safe_subject = subject.encode("ascii", "ignore").decode("ascii") or "CFilm Alerta"
        req = urllib.request.Request(
            url,
            data=message.encode("utf-8"),
            headers={
                "Title": safe_subject,
                "Tags": "warning,tv,film",
                "Priority": "high"
            }
        )
        with urllib.request.urlopen(req, context=ssl_context, timeout=10) as resp:
            print(f"[✓] Real-time push notification sent to '{topic}'")
    except Exception as e:
        print(f"[!] Warning sending notification: {e}")

def make_api_request(endpoint: str, params: Dict[str, Any]) -> Dict[str, Any]:
    """Sends a GET request to Streamtape API and returns parsed JSON result."""
    url_params = urllib.parse.urlencode({k: v for k, v in params.items() if v is not None})
    full_url = f"{BASE_API_URL}/{endpoint}?{url_params}"

    req = urllib.request.Request(
        full_url,
        headers={"User-Agent": "CFilm-Streamtape-Uploader/8.0"}
    )

    try:
        with urllib.request.urlopen(req, context=ssl_context, timeout=30) as response:
            data = response.read().decode("utf-8")
            return json.loads(data)
    except Exception as e:
        return {"status": 500, "msg": f"HTTP Error: {str(e)}", "result": None}

def parse_media_info_from_filename(filename_or_url: str) -> Tuple[str, Optional[int], Optional[int], str]:
    """
    Parses filename or URL to extract (title, season, episode, category).
    category is one of: 'movie', 'series', 'anime'
    Features robust Romaji & Anime particle detection (e.g. ' no ', ' ga ', ' wo ') to correctly route anime to 'anime'.
    """
    unquoted = urllib.parse.unquote(filename_or_url)
    clean_name = unquoted.split("?")[0].split("#")[0].split("/")[-1]
    clean_name = re.sub(r"\.(mp4|mkv|avi|mov|wmv|flv|webm|m3u8)$", "", clean_name, flags=re.IGNORECASE)

    # Normalize underscores, dashes, and dots to spaces for robust particle matching
    search_str = f" {clean_name.lower().replace('_', ' ').replace('-', ' ').replace('.', ' ')} "

    anime_particles = [" no ", " ga ", " wo ", " wa ", " ni ", " o ", " de ", " to ", " ka ", " tachi ", " kyou ", " shi "]
    has_anime_particle = any(p in search_str for p in anime_particles)

    anime_keywords = [
        "anime", "animé", "sub esp", "crunchyroll", "horriblesubs", "erai-raws", "eac",
        "naruto", "one piece", "dragon ball", "shingeki", "boruto", "bleach", "jujutsu",
        "demon slayer", "kimetsu", "choujun", "boku", "kaisen", "academia", "sword art",
        "tokyo revengers", "spy x family", "chainsaw", "blue lock", "vinland", "oshi no ko",
        "solo leveling", "kaiju", "mashle", "frieren", "one punch", "dr stone", "hunter",
        "fullmetal", "death note", "steins", "code geass", "mob psycho", "black clover",
        "fairy tail", "senpai", "kun", "chan", "sama", "otaku", "kyou", "shoujo", "shonen",
        "hyouken", "majutsushi", "suberu", "sekai", "isekai", "tensura", "rezero", "gundam"
    ]

    is_anime_keyword = any(kw in search_str for kw in anime_keywords) or has_anime_particle

    name_clean = re.sub(r"[._\-/]", " ", clean_name)

    # Match S01E02 / S1E2 / S01.E02
    m1 = re.search(r"(?i)\bs(\d{1,2})[\s._-]*e(\d{1,3})\b", name_clean)
    if m1:
        season = int(m1.group(1))
        episode = int(m1.group(2))
        title_part = name_clean[:m1.start()].strip()
        title = title_part.title() if title_part else "Series"
        category = "anime" if is_anime_keyword else "series"
        return title, season, episode, category

    # Match 1x02 / 01x02
    m2 = re.search(r"(?i)\b(\d{1,2})x(\d{1,3})\b", name_clean)
    if m2:
        season = int(m2.group(1))
        episode = int(m2.group(2))
        title_part = name_clean[:m2.start()].strip()
        title = title_part.title() if title_part else "Series"
        category = "anime" if is_anime_keyword else "series"
        return title, season, episode, category

    # Match Season 1 Episode 2 / Temp 1 Cap 2
    m3 = re.search(r"(?i)\b(?:season|temp|temporada)\s*(\d{1,2})[\s._-]*(?:ep|episodio|cap|capitulo|e)?\s*(\d{1,3})\b", name_clean)
    if m3:
        season = int(m3.group(1))
        episode = int(m3.group(2))
        title_part = name_clean[:m3.start()].strip()
        title = title_part.title() if title_part else "Series"
        category = "anime" if is_anime_keyword else "series"
        return title, season, episode, category

    # Match standalone Episode/Cap e.g. "cap 4", "ep 02"
    m4 = re.search(r"(?i)\b(?:ep|episodio|cap|capitulo|e)\s*(\d{1,3})\b", name_clean)
    if m4:
        season = 1
        episode = int(m4.group(1))
        title_part = name_clean[:m4.start()].strip()
        title = title_part.title() if title_part else "Series"
        category = "anime" if is_anime_keyword else "series"
        return title, season, episode, category

    # Default: Movie
    title = re.sub(r"\b(19|20)\d{2}\b", "", name_clean).strip().title()
    return title or "Pelicula", None, None, "movie"

class StreamtapeUploader:
    def __init__(self, login: str, key: str, cookie: Optional[str] = None):
        self.login = login
        self.key = key
        self.cookie = cookie
        self.folder_cache: Dict[Tuple[Optional[str], str], str] = {}

    def list_folders(self, parent_folder_id: Optional[str] = None) -> List[Dict[str, Any]]:
        """Lists all folders in Streamtape account under parent_folder_id (or root)."""
        res = make_api_request("file/listfolder", {
            "login": self.login,
            "key": self.key,
            "folder": parent_folder_id
        })
        if res.get("status") == 200 and res.get("result"):
            return res["result"].get("folders", [])
        return []

    def create_folder(self, folder_name: str, parent_folder_id: Optional[str] = None) -> Optional[str]:
        """Creates a folder in Streamtape under parent_folder_id and returns its new folder ID."""
        print(f"[*] Creating folder '{folder_name}' (Parent ID: {parent_folder_id or 'Root'})...")
        res = make_api_request("file/createfolder", {
            "login": self.login,
            "key": self.key,
            "name": folder_name.strip(),
            "pid": parent_folder_id
        })
        if res.get("status") == 200 and res.get("result"):
            folder_id = res["result"].get("folderid") or res["result"].get("id")
            if folder_id:
                print(f"[✓] Created folder '{folder_name}' successfully -> ID: {folder_id}")
                self.folder_cache[(parent_folder_id, folder_name.strip().lower())] = folder_id
                return folder_id
        print(f"[!] Failed to create folder '{folder_name}': {res.get('msg')}")
        return parent_folder_id

    def get_or_create_subfolder(self, parent_folder_id: Optional[str], folder_name: str) -> Optional[str]:
        """Locates an existing subfolder (normalized match) or creates it if missing."""
        cache_key = (parent_folder_id, folder_name.strip().lower())
        if cache_key in self.folder_cache:
            return self.folder_cache[cache_key]

        subfolders = self.list_folders(parent_folder_id)
        target_clean = folder_name.strip().lower().replace("_", " ").replace("-", " ")

        for f in subfolders:
            fname = f.get("name", "").strip().lower().replace("_", " ").replace("-", " ")
            if fname == target_clean or target_clean in fname or fname in target_clean:
                fid = f["id"]
                self.folder_cache[cache_key] = fid
                print(f"[✓] Located existing folder '{f.get('name')}' -> ID: {fid}")
                return fid

        # Not found -> create automatically
        new_fid = self.create_folder(folder_name, parent_folder_id)
        if new_fid:
            self.folder_cache[cache_key] = new_fid
        return new_fid

    def delete_file(self, file_id: str) -> bool:
        """Deletes an old/inactive file from Streamtape account."""
        print(f"[*] Deleting old file ID '{file_id}' from Streamtape...")
        res = make_api_request("file/delete", {
            "login": self.login,
            "key": self.key,
            "file": file_id
        })
        if res.get("status") == 200:
            print(f"[✓] Successfully deleted old file ID '{file_id}'.")
            return True
        else:
            print(f"[!] Failed to delete file ID '{file_id}': {res.get('msg')}")
            return False

    def delete_old_files_targeted(self, target_folder_id: Optional[str], title: str, exclude_file_id: Optional[str] = None):
        """
        Targeted lightning-fast cleanup:
        1. Checks root folder for loose matching files.
        2. Checks the specific target destination folder for matching files.
        """
        print(f"[*] Performing targeted cleanup for '{title}' (checking root and target folder)...")
        folders_to_check = [None] # None represents root
        if target_folder_id and str(target_folder_id).lower() != "none":
            folders_to_check.append(target_folder_id)

        clean_target = title.strip().lower().replace("_", " ").replace("-", " ")
        deleted_count = 0

        for f_id in folders_to_check:
            try:
                res = make_api_request("file/list", {
                    "login": self.login,
                    "key": self.key,
                    "folder": f_id
                })
                if res.get("status") == 200 and res.get("result"):
                    files = res["result"].get("files", [])
                    for file in files:
                        fid = file.get("link") or file.get("fileid") or file.get("id")
                        fname = file.get("name", "").strip().lower().replace("_", " ").replace("-", " ")
                        if fid and fid != exclude_file_id:
                            if clean_target in fname or fname in clean_target:
                                loc_desc = "root (loose file)" if f_id is None else "target folder"
                                print(f"[!] Found old duplicate in {loc_desc}: '{file.get('name')}' (ID: {fid})")
                                if self.delete_file(fid):
                                    deleted_count += 1
            except Exception as e:
                print(f"[!] Warning during targeted cleanup in folder {f_id}: {e}")

        print(f"[✓] Targeted cleanup completed: Deleted {deleted_count} old matching file(s).")

    def get_target_folder_id_for_media(self, category: str, title: str, season: Optional[int] = None) -> Tuple[Optional[str], str]:
        """
        Smart Folder Resolver & Auto-Creator:
        - Movies: Uploaded DIRECTLY into root 'peliculas' folder (no subfolder created).
        - Series: Root 'series' -> Subfolder '[Clean Title]' -> Subfolder 's[Season]' (auto-created if missing).
        - Anime: Root 'anime' -> Subfolder '[Clean Title]' -> Subfolder 's[Season]' (auto-created if missing).
        """
        clean_title = title.strip().lower().replace("_", " ").replace("-", " ").title()
        cat = category.strip().lower()

        root_folders = self.list_folders(None)

        if cat in ("movie", "peliculas", "película", "pelicula"):
            peliculas_root_id = None
            for f in root_folders:
                fname = f.get("name", "").strip().lower()
                if fname in ("peliculas", "pelicula", "películas", "movies", "movie"):
                    peliculas_root_id = f["id"]
                    print(f"[✓] Found root 'peliculas' folder -> ID: {peliculas_root_id}")
                    break
            if not peliculas_root_id:
                peliculas_root_id = self.create_folder("peliculas", None)

            # Movies go DIRECTLY into 'peliculas' root folder (no subfolder created!)
            print(f"[✓] Target Movie Folder (Directly inside 'peliculas') -> ID: {peliculas_root_id}")
            return peliculas_root_id, "movie"
        else:
            target_root_name = "anime" if cat == "anime" else "series"
            possible_names = ["anime", "animes"] if cat == "anime" else ["series", "serie", "series de tv"]

            root_id = None
            for f in root_folders:
                fname = f.get("name", "").strip().lower()
                if fname in possible_names:
                    root_id = f["id"]
                    print(f"[✓] Found root '{f.get('name')}' folder -> ID: {root_id}")
                    break
            if not root_id:
                root_id = self.create_folder(target_root_name, None)

            title_folder_id = self.get_or_create_subfolder(root_id, clean_title)
            season_name = f"s{season or 1}"
            season_folder_id = self.get_or_create_subfolder(title_folder_id, season_name)

            print(f"[✓] Target {cat.upper()} Folder (strictly inside '{target_root_name}') -> Title: '{clean_title}' | Season: '{season_name}' -> ID: {season_folder_id}")
            return season_folder_id, cat

    def add_remote_upload(self, video_url: str, folder_id: Optional[str] = None) -> Optional[Dict[str, Any]]:
        """Connects to Streamtape /remotedl/add endpoint to start server-side transfer."""
        print(f"[*] Submitting remote upload for: {video_url} (Folder ID: {folder_id})")
        params = {
            "login": self.login,
            "key": self.key,
            "url": video_url
        }
        if folder_id and str(folder_id).lower() != "none" and str(folder_id).strip():
            params["folder"] = str(folder_id).strip()

        res = make_api_request("remotedl/add", params)

        if res.get("status") == 200 and res.get("result"):
            result = res["result"]
            upload_id = result.get("id")
            print(f"[✓] Remote upload added successfully! (ID: {upload_id})")
            return result
        else:
            print(f"[!] Remote upload failed: {res.get('msg')}")
            return None

    def check_remote_status(self) -> Dict[str, Any]:
        """Queries status of active/pending remote downloads."""
        res = make_api_request("remotedl/status", {"login": self.login, "key": self.key})
        if res.get("status") != 200 or not res.get("result"):
            res = make_api_request("remotedl/list", {"login": self.login, "key": self.key})
        return res

    def process_inactive_video_links(self, urls: List[str]):
        """
        Takes a list of expiring links from 'inactivos.txt'.
        Parses media info, places movies directly into 'peliculas' root folder (no subfolder),
        puts series/anime in 'series/[Title]/s[Season]' or 'anime/[Title]/s[Season]',
        triggers remote upload, and performs lightning-fast targeted cleanup (root + target folder).
        """
        if not urls:
            print("[!] No inactive video links found to process.")
            return

        print(f"\n=========================================================================")
        print(f"[*] LIST OF INACTIVE LINKS DETECTED ({len(urls)} file(s)):")
        print(f"=========================================================================")
        for i, u in enumerate(urls, 1):
            print(f"  [{i}] {u}")
        print(f"=========================================================================\n")

        results_list = []
        success_count = 0

        for idx, video_url in enumerate(urls, 1):
            print(f"--- [{idx}/{len(urls)}] Processing Expiring Link ---")
            print(f" 🔗 Original Expiring Link : {video_url}")

            title, season, episode, category = parse_media_info_from_filename(video_url)
            ep_str = f"e{episode}" if episode else ""
            print(f" 📂 Detected Category      : '{category.upper()}'")
            print(f" 🎬 Detected Title         : '{title}'")
            print(f" 📌 Season / Episode       : 's{season or 1}{ep_str}'")

            target_folder_id, final_category = self.get_target_folder_id_for_media(category, title, season)
            print(f" 📂 Target Category        : '{final_category.upper()}'")
            print(f" 📁 Target Folder ID       : '{target_folder_id}'")

            result = self.add_remote_upload(video_url, folder_id=target_folder_id)

            if result:
                upload_id = result.get("id")
                success_count += 1

                # Delete specific old file
                m_file = re.search(r"/v/([a-zA-Z0-9]+)", video_url)
                old_file_id = m_file.group(1) if m_file else None
                if old_file_id:
                    self.delete_file(old_file_id)

                # Perform lightning-fast targeted cleanup (Root + Target Destination Folder)
                self.delete_old_files_targeted(target_folder_id, title, exclude_file_id=old_file_id)

                results_list.append({
                    "url": video_url,
                    "title": title,
                    "category": final_category,
                    "season": season or 1,
                    "upload_id": upload_id,
                    "folder_id": target_folder_id
                })

        print(f"\n=========================================================================")
        print(f"[✓] RENEWAL COMPLETED SUMMARY ({success_count}/{len(urls)} link(s) renewed):")
        print(f"=========================================================================")
        for item in results_list:
            print(f"  • Enlace: {item['url']}")
            print(f"    └─> Destino   : {item['category'].upper()} / {item['title']} / s{item['season']} (Folder ID: {item['folder_id']})")
            print(f"    └─> Remote ID : {item['upload_id']}")
        print(f"=========================================================================\n")

        send_dev_notification(
            subject="CFilm: Renovacion Automatica de Videos Completa",
            message=f"Se procesaron e iniciaron las re-subidas remotas de {success_count} de {len(urls)} videos inactivos en Streamtape."
        )

def main():
    parser = argparse.ArgumentParser(description="Streamtape Inactive Videos Auto-Renewer & Structurer for CFilm")
    parser.add_argument("--fetch-inactive", action="store_true", help="Scrape Streamtape panel 'Inactive Videos' and re-upload all expiring files automatically")
    parser.add_argument("--url", type=str, help="Direct video URL or Streamtape URL to upload/renew")
    parser.add_argument("--file", type=str, help="Path to text file containing list of inactive video URLs")
    parser.add_argument("--inactive-file", type=str, help="Alias for --file")

    # Manual Category & Title Overrides
    parser.add_argument("--movie", action="store_true", help="Upload as movie into root 'peliculas' folder")
    parser.add_argument("--series", type=str, help="Series title (uploads to 'series/[Title]/s[Season]')")
    parser.add_argument("--anime", type=str, help="Anime title (uploads to 'anime/[Title]/s[Season]')")
    parser.add_argument("--season", type=int, help="Season number (e.g. 1 for 's1')")
    parser.add_argument("--type", type=str, choices=["movie", "series", "anime"], help="Explicit category type")

    parser.add_argument("--list-folders", action="store_true", help="List all root folders in Streamtape")
    parser.add_argument("--status", action="store_true", help="Check status of active remote downloads")
    parser.add_argument("--login", type=str, help="Streamtape API Login ID")
    parser.add_argument("--key", type=str, help="Streamtape API Key")
    parser.add_argument("--cookie", type=str, help="Streamtape Session Cookie for web panel scraping")

    args = parser.parse_args()

    project_root = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
    secrets_path = os.path.join(project_root, "secrets.properties")

    sc_login, sc_key, sc_cookie = load_credentials_from_secrets(secrets_path)
    login = args.login or sc_login
    key = args.key or sc_key
    cookie = args.cookie or sc_cookie

    if not login or not key:
        print("[!] Error: STREAMTAPE_LOGIN and STREAMTAPE_KEY are required in secrets.properties.")
        sys.exit(1)

    uploader = StreamtapeUploader(login, key, cookie=cookie)

    if args.list_folders:
        print("\n--- Listing Streamtape Root Folders ---")
        folders = uploader.list_folders()
        for f in folders:
            print(f"📁 Folder ID: {f.get('id')}  |  Name: {f.get('name')}")
        return

    if args.status:
        print("\n--- Remote Upload Status ---")
        status_res = uploader.check_remote_status()
        print(json.dumps(status_res, indent=2, ensure_ascii=False))
        return

    file_path = args.file or args.inactive_file
    if file_path:
        if not os.path.exists(file_path):
            print(f"[!] File not found: {file_path}")
            sys.exit(1)
        with open(file_path, "r", encoding="utf-8") as f:
            urls = [line.strip() for line in f if line.strip() and not line.strip().startswith("#")]

        uploader.process_inactive_video_links(urls)
        return

    if args.fetch_inactive:
        urls = uploader.fetch_inactive_links_from_streamtape_panel()
        if urls:
            uploader.process_inactive_video_links(urls)
        else:
            print("[!] No inactive links fetched automatically. You can also pass a file via --file inactivos.txt")
        return

    if args.url:
        if args.movie or args.type == "movie":
            category = "movie"
            title = "Pelicula"
            season = None
        elif args.anime or args.type == "anime":
            category = "anime"
            title = args.anime or "Anime"
            season = args.season or 1
        elif args.series or args.type == "series":
            category = "series"
            title = args.series or "Series"
            season = args.season or 1
        else:
            title, season, episode, category = parse_media_info_from_filename(args.url)
            print(f"[*] Auto-detected: Category='{category}', Title='{title}', Season={season or 'N/A'}, Episode={episode or 'N/A'}")

        target_folder_id, final_category = self.get_target_folder_id_for_media(category, title, season)
        uploader.add_remote_upload(args.url, folder_id=target_folder_id)
        return

    parser.print_help()

if __name__ == "__main__":
    main()
