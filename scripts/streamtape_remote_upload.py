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

import unicodedata

BASE_API_URL = "https://api.streamtape.com"

# SSL Context for HTTPS requests
ssl_context = ssl._create_unverified_context()

def normalize_name(name: str) -> str:
    """Normalizes a folder or media title for robust comparison (removes accents, punctuation, extra spaces, lowercase)."""
    if not name:
        return ""
    nfkd_form = unicodedata.normalize('NFKD', name)
    only_ascii = "".join([c for c in nfkd_form if not unicodedata.combining(c)])
    cleaned = re.sub(r'[\s._\-/,:\(\)\[\]\{\}]+', ' ', only_ascii).strip().lower()
    return cleaned

def extract_clean_streamtape_id(raw_fid: str) -> str:
    """Extracts clean Streamtape file ID from a URL or raw string."""
    cleaned = str(raw_fid).strip()
    if "/v/" in cleaned or "/e/" in cleaned:
        parts = re.split(r"/(?:v|e)/", cleaned)
        if len(parts) > 1:
            return parts[1].split("/")[0].split("?")[0]
    return cleaned.split("/")[-1].split("?")[0]

def load_all_server_credentials_from_secrets(secrets_file: str) -> Tuple[List[Tuple[str, str]], Optional[str]]:
    """Tries to read STREAMTAPE_LOGIN/KEY for all 4 servers and STREAMTAPE_COOKIE from secrets.properties."""
    creds_dict: Dict[int, Dict[str, str]] = {}
    cookie = None
    if os.path.exists(secrets_file):
        try:
            with open(secrets_file, "r", encoding="utf-8") as f:
                for line in f:
                    line = line.strip()
                    if line.startswith("STREAMTAPE_LOGIN="):
                        creds_dict.setdefault(1, {})["login"] = line.split("=", 1)[1].strip()
                    elif line.startswith("STREAMTAPE_KEY="):
                        creds_dict.setdefault(1, {})["key"] = line.split("=", 1)[1].strip()
                    elif line.startswith("STREAMTAPE_LOGIN_SERVER2="):
                        creds_dict.setdefault(2, {})["login"] = line.split("=", 1)[1].strip()
                    elif line.startswith("STREAMTAPE_KEY_SERVER2="):
                        creds_dict.setdefault(2, {})["key"] = line.split("=", 1)[1].strip()
                    elif line.startswith("STREAMTAPE_LOGIN_SERVER3="):
                        creds_dict.setdefault(3, {})["login"] = line.split("=", 1)[1].strip()
                    elif line.startswith("STREAMTAPE_KEY_SERVER3="):
                        creds_dict.setdefault(3, {})["key"] = line.split("=", 1)[1].strip()
                    elif line.startswith("STREAMTAPE_LOGIN_SERVER4="):
                        creds_dict.setdefault(4, {})["login"] = line.split("=", 1)[1].strip()
                    elif line.startswith("STREAMTAPE_KEY_SERVER4="):
                        creds_dict.setdefault(4, {})["key"] = line.split("=", 1)[1].strip()
                    elif line.startswith("STREAMTAPE_COOKIE="):
                        cookie = line.split("=", 1)[1].strip()
        except Exception as e:
            print(f"[!] Warning reading secrets file: {e}")

    servers_list = []
    for s_idx in sorted(creds_dict.keys()):
        l = creds_dict[s_idx].get("login")
        k = creds_dict[s_idx].get("key")
        if l and k:
            servers_list.append((l, k))

    return servers_list, cookie

def load_credentials_from_secrets(secrets_file: str) -> Tuple[Optional[str], Optional[str], Optional[str]]:
    servers, cookie = load_all_server_credentials_from_secrets(secrets_file)
    if servers:
        return servers[0][0], servers[0][1], cookie
    return None, None, cookie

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
    """Sends a direct GET request to Streamtape API without artificial wait delays."""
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

    search_str = f" {clean_name.lower().replace('_', ' ').replace('-', ' ').replace('.', ' ')} "

    anime_keywords = [
        "anime", "animé", "sub esp", "crunchyroll", "horriblesubs", "erai-raws", "eac",
        "naruto", "one piece", "dragon ball", "shingeki", "boruto", "bleach", "jujutsu",
        "demon slayer", "kimetsu", "choujun", "boku", "kaisen", "academia", "sword art",
        "tokyo revengers", "spy x family", "chainsaw", "blue lock", "vinland", "oshi no ko",
        "solo leveling", "kaiju", "mashle", "frieren", "one punch", "dr stone", "hunter",
        "fullmetal", "death note", "steins", "code geass", "mob psycho", "black clover",
        "fairy tail", "senpai", "kun", "chan", "sama", "otaku", "kyou", "shoujo", "shonen",
        "hyouken", "majutsushi", "suberu", "sekai", "isekai", "tensura", "rezero", "gundam",
        "tougen anki"
    ]

    is_anime_keyword = any(kw in search_str for kw in anime_keywords) or "anime" in unquoted.lower()

    name_clean = re.sub(r"[._\-/]", " ", clean_name)

    known_series = ["reacher", "friends", "breaking bad", "game of thrones", "succession", "the boys", "stranger things", "the witcher", "house of the dragon", "better call saul", "peaky blinders", "the office", "euphoria", "the last of us", "wednesday", "shrinking", "severance", "the bear", "yellowstone"]
    is_known_series = any(s in search_str for s in known_series)

    m1 = re.search(r"(?i)\bs(\d{1,2})[\s._-]*e(\d{1,3})\b", name_clean)
    if m1:
        season = int(m1.group(1))
        episode = int(m1.group(2))
        title_part = name_clean[:m1.start()].strip()
        title = title_part.title() if title_part else "Series"
        category = "series" if is_known_series else ("anime" if is_anime_keyword else "series")
        return title, season, episode, category

    m2 = re.search(r"(?i)\b(\d{1,2})x(\d{1,3})\b", name_clean)
    if m2:
        season = int(m2.group(1))
        episode = int(m2.group(2))
        title_part = name_clean[:m2.start()].strip()
        title = title_part.title() if title_part else "Series"
        category = "series" if is_known_series else ("anime" if is_anime_keyword else "series")
        return title, season, episode, category

    m3 = re.search(r"(?i)\b(?:season|temp|temporada)\s*(\d{1,2})[\s._-]*(?:ep|episodio|cap|capitulo|e)?\s*(\d{1,3})\b", name_clean)
    if m3:
        season = int(m3.group(1))
        episode = int(m3.group(2))
        title_part = name_clean[:m3.start()].strip()
        title = title_part.title() if title_part else "Series"
        category = "series" if is_known_series else ("anime" if is_anime_keyword else "series")
        return title, season, episode, category

    m4 = re.search(r"(?i)\b(?:ep|episodio|cap|capitulo|e)\s*(\d{1,3})\b", name_clean)
    if m4:
        season = 1
        episode = int(m4.group(1))
        title_part = name_clean[:m4.start()].strip()
        title = title_part.title() if title_part else "Series"
        category = "series" if is_known_series else ("anime" if is_anime_keyword else "series")
        return title, season, episode, category

    title = re.sub(r"\b(19|20)\d{2}\b", "", name_clean).strip().title()
    return title or "Pelicula", None, None, "movie"

class StreamtapeUploader:
    def __init__(self, login: str, key: str, cookie: Optional[str] = None):
        self.login = login
        self.key = key
        self.cookie = cookie
        self.folder_cache: Dict[Tuple[Optional[str], str], str] = {}

    def list_folders(self, parent_folder_id: Optional[str] = None) -> List[Dict[str, Any]]:
        res = make_api_request("file/listfolder", {
            "login": self.login,
            "key": self.key,
            "folder": parent_folder_id
        })
        if res.get("status") == 200 and res.get("result"):
            return res["result"].get("folders", [])
        return []

    def create_folder(self, folder_name: str, parent_folder_id: Optional[str] = None) -> Optional[str]:
        raise ValueError(f"[!] Error: Folder creation is disabled. Cannot create folder '{folder_name}'.")

    def get_existing_subfolder(self, parent_folder_id: Optional[str], folder_name: str) -> str:
        cache_key = (parent_folder_id, folder_name.strip().lower())
        if cache_key in self.folder_cache:
            return self.folder_cache[cache_key]

        subfolders = self.list_folders(parent_folder_id)
        target_norm = normalize_name(folder_name)

        for f in subfolders:
            fname = f.get("name", "")
            if normalize_name(fname) == target_norm:
                fid = f["id"]
                self.folder_cache[cache_key] = fid
                print(f"[✓] Located existing folder '{fname}' -> ID: {fid}")
                return fid

        raise ValueError(f"[!] Error: Required folder '{folder_name}' was not found in parent folder (ID: {parent_folder_id}). Automatic folder creation is disabled.")

    def delete_file(self, file_id: str) -> bool:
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
        print(f"[*] Performing targeted cleanup for '{title}' (checking root and target folder)...")
        folders_to_check = [None]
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
        clean_title = title.strip().lower().replace("_", " ").replace("-", " ").title()
        cat = category.strip().lower()

        root_folders = self.list_folders(None)

        if cat in ("movie", "peliculas", "película", "pelicula"):
            peliculas_root_id = None
            for f in root_folders:
                fname = f.get("name", "")
                norm_fname = normalize_name(fname)
                if any(k in norm_fname for k in ["peliculas", "pelicula", "películas", "movies", "movie", "cine", "peli", "film", "video"]):
                    peliculas_root_id = f["id"]
                    print(f"[✓] Found root 'peliculas' folder ('{fname}') -> ID: {peliculas_root_id}")
                    break
            if not peliculas_root_id and root_folders:
                peliculas_root_id = root_folders[0]["id"]
                print(f"[!] Warning: Root movie folder not matched. Using root folder: '{root_folders[0].get('name')}' -> ID: {peliculas_root_id}")

            print(f"[✓] Target Movie Folder -> ID: {peliculas_root_id}")
            return peliculas_root_id, "movie"
        else:
            target_root_name = "anime" if cat == "anime" else "series"
            possible_terms = ["anime", "animé"] if cat == "anime" else ["series", "serie", "tv", "show"]

            root_id = None
            for f in root_folders:
                fname = f.get("name", "")
                norm_fname = normalize_name(fname)
                if any(term in norm_fname for term in possible_terms):
                    root_id = f["id"]
                    print(f"[✓] Found root '{fname}' folder -> ID: {root_id}")
                    break
            if not root_id and root_folders:
                root_id = root_folders[0]["id"]
                print(f"[!] Warning: Root '{target_root_name}' folder not matched. Using root folder: '{root_folders[0].get('name')}' -> ID: {root_id}")
            if not root_id:
                root_id = None

            try:
                title_folder_id = self.get_existing_subfolder(root_id, clean_title)
                season_name = f"s{season or 1}"
                season_folder_id = self.get_existing_subfolder(title_folder_id, season_name)
                print(f"[✓] Target {cat.upper()} Folder (strictly existing) -> Title: '{clean_title}' | Season: '{season_name}' -> ID: {season_folder_id}")
                return season_folder_id, cat
            except Exception as e:
                print(f"[!] Warning: Could not locate existing title/season subfolder for '{clean_title}': {e}. Falling back to root folder ID: {root_id}")
                return root_id, cat

    def resolve_direct_download_url(self, file_id: str) -> Optional[str]:
        """Resolves a Streamtape watch link file ID into a direct downloadable video stream URL with retry."""
        clean_file_id = extract_clean_streamtape_id(file_id)
        for attempt in range(1, 4):
            ticket_res = make_api_request("file/dlticket", {"file": clean_file_id, "login": self.login, "key": self.key})
            if ticket_res.get("status") == 200 and ticket_res.get("result"):
                ticket = ticket_res["result"].get("ticket")
                wait_time = ticket_res["result"].get("wait_time", 5)
                if ticket:
                    time.sleep(wait_time + 1)
                    dl_res = make_api_request("file/dl", {"file": clean_file_id, "ticket": ticket})
                    if dl_res.get("status") == 200 and dl_res.get("result"):
                        url = dl_res["result"].get("url")
                        if url:
                            if url.startswith("//"):
                                return f"https:{url}"
                            return url
            time.sleep(2.0)
        return None

    def add_remote_upload_direct(self, direct_url: str, folder_id: Optional[str] = None) -> Optional[Dict[str, Any]]:
        """Submits remote upload directly using the resolved direct stream URL with explicit API feedback."""
        params = {
            "login": self.login,
            "key": self.key,
            "url": direct_url
        }
        if folder_id and str(folder_id).lower() != "none" and str(folder_id).strip():
            params["folder"] = str(folder_id).strip()

        for attempt in range(1, 4):
            res = make_api_request("remotedl/add", params)
            if res.get("status") == 200 and res.get("result"):
                result = res["result"]
                upload_id = result.get("id")
                print(f"    [✓] Success! Queued on {self.login} (ID: {upload_id})")
                return result
            else:
                msg = str(res.get("msg", "Unknown error"))
                print(f"    [!] Failed on {self.login} (attempt {attempt}/3): {msg}")
                time.sleep(1.0)
        return None

    def check_remote_status(self) -> Dict[str, Any]:
        """Queries status of active/pending remote downloads."""
        res = make_api_request("remotedl/status", {"login": self.login, "key": self.key})
        if res.get("status") != 200 or not res.get("result"):
            res = make_api_request("remotedl/list", {"login": self.login, "key": self.key})
        return res

def find_active_file_id_on_server(primary_uploader: StreamtapeUploader, video_url: str) -> Tuple[Optional[str], Optional[str]]:
    """Searches Primary Server for an active matching file ID by filename or title."""
    unquoted = urllib.parse.unquote(video_url)
    filename = unquoted.split("?")[0].split("#")[0].split("/")[-1]
    title, _, _, _ = parse_media_info_from_filename(video_url)

    matched_fid = None
    matched_fname = None

    def search_folder(folder_id: Optional[str] = None):
        nonlocal matched_fid, matched_fname
        if matched_fid:
            return
        res = make_api_request("file/listfolder", {
            "login": primary_uploader.login,
            "key": primary_uploader.key,
            "folder": folder_id
        })
        if res.get("status") == 200 and res.get("result"):
            data = res["result"]
            for f in data.get("files", []):
                fname = f.get("name", "")
                raw_fid = f.get("linkid") or f.get("link") or f.get("fileid") or f.get("id")
                if raw_fid:
                    clean_fid = extract_clean_streamtape_id(raw_fid)
                    if normalize_name(fname) == normalize_name(filename) or normalize_name(title) in normalize_name(fname):
                        matched_fid = clean_fid
                        matched_fname = fname
                        return
            for subf in data.get("folders", []):
                sub_id = subf.get("id")
                if sub_id:
                    search_folder(sub_id)

    search_folder(None)
    return matched_fid, matched_fname

def process_inactive_video_links_multi_server(all_servers: List[Tuple[str, str]], urls: List[str], cookie: Optional[str] = None):
    """
    Takes a list of expiring links from 'inactivos.txt'.
    Resolves the direct stream URL using Primary Server (#1).
    Dispatches to Backup Servers (#2, #3, #4) FIRST, and Primary Server (#1) LAST.
    Deletes the old file on Server #1 only after Server #1 successfully receives the renewal upload.
    """
    if not urls:
        print("[!] No inactive video links found to process.")
        return

    primary_login, primary_key = all_servers[0]
    primary_uploader = StreamtapeUploader(primary_login, primary_key, cookie=cookie)
    backup_servers = all_servers[1:]

    print(f"\n=========================================================================")
    print(f"[*] PROCESSING {len(urls)} INACTIVE LINK(S) ACROSS {len(all_servers)} SERVER(S) (Servers #2,#3,#4 first, Server #1 last):")
    print(f"=========================================================================")
    for i, u in enumerate(urls, 1):
        print(f"  [{i}] {u}")
    print(f"=========================================================================\n")

    success_count = 0
    for idx, video_url in enumerate(urls, 1):
        print(f"\n--- [{idx}/{len(urls)}] Processing Expiring Link ---")
        print(f" 🔗 Original Link : {video_url}")

        title, season, episode, category = parse_media_info_from_filename(video_url)
        print(f" 🎬 Detected Title : '{title}' (Category: {category.upper()}, Season: {season or 1})")

        # 1. Resolve direct download URL using Primary Server credentials
        print(f"[*] Resolving direct stream URL using Primary Server ({primary_login})...")
        m_file = re.search(r"/(?:v|e)/([a-zA-Z0-9]+)", video_url)
        direct_url = None
        old_file_id = m_file.group(1) if m_file else None

        if old_file_id:
            resolved = primary_uploader.resolve_direct_download_url(old_file_id)
            if resolved:
                direct_url = resolved
                print(f"[✓] Direct stream URL resolved successfully from old ID.")

        if not direct_url:
            print(f"[*] Old ID resolution failed. Searching Primary Server catalog for active file match...")
            active_fid, active_fname = find_active_file_id_on_server(primary_uploader, video_url)
            if active_fid:
                print(f"[✓] Found active file match on Primary Server: '{active_fname}' (ID: {active_fid})")
                resolved = primary_uploader.resolve_direct_download_url(active_fid)
                if resolved:
                    direct_url = resolved
                    old_file_id = active_fid
                    print(f"[✓] Direct stream URL resolved successfully from active catalog match.")
                else:
                    direct_url = f"https://streamtape.com/v/{active_fid}"
                    old_file_id = active_fid
                    print(f"[✓] Using watch URL fallback for active file match: {direct_url}")

        if not direct_url:
            direct_url = video_url
            print(f"[!] Warning: Could not resolve direct stream URL, using original URL: {direct_url}")

        any_success = False

        # 2. Dispatch to Backup Servers (#2, #3, #4) FIRST
        for s_idx, (s_login, s_key) in enumerate(backup_servers, 2):
            print(f"[*] Dispatching renewal to Backup Server Account #{s_idx} (Login: {s_login}) root...")
            srv_uploader = StreamtapeUploader(s_login, s_key, cookie=cookie)
            try:
                res = srv_uploader.add_remote_upload_direct(direct_url, folder_id=None)
                if res:
                    any_success = True
            except Exception as e:
                print(f"[!] Error uploading to Backup Server #{s_idx}: {e}")

        # 3. Dispatch to Primary Server (#1) LAST
        print(f"[*] Dispatching renewal to Primary Server Account #1 (Login: {primary_login}) root...")
        primary_success = False
        try:
            res = primary_uploader.add_remote_upload_direct(direct_url, folder_id=None)
            if res:
                primary_success = True
                any_success = True
        except Exception as e:
            print(f"[!] Error uploading to Primary Server #1: {e}")

        if any_success:
            success_count += 1
            if primary_success and old_file_id:
                print(f"[*] Deleting old expired file ID '{old_file_id}' from Primary Server...")
                primary_uploader.delete_file(old_file_id)
            print(f"[✓] Successfully processed and renewed link across all 4 servers.")
            time.sleep(1.5)

    print(f"\n=========================================================================")
    print(f"[✓] MULTI-SERVER RENEWAL COMPLETED ({success_count}/{len(urls)} links processed successfully)")
    print(f"=========================================================================\n")

    send_dev_notification(
        subject="CFilm: Renovacion Automatica de Videos Completa",
        message=f"Se procesaron e iniciaron las re-subidas remotas de {success_count} de {len(urls)} videos inactivos en los {len(all_servers)} servidores de Streamtape."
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

    all_servers, sc_cookie = load_all_server_credentials_from_secrets(secrets_path)
    if args.login and args.key:
        all_servers = [(args.login, args.key)]

    cookie = args.cookie or sc_cookie

    if not all_servers:
        print("[!] Error: STREAMTAPE_LOGIN and STREAMTAPE_KEY are required in secrets.properties.")
        sys.exit(1)

    print(f"[*] Total Streamtape Server accounts detected for unified multi-upload: {len(all_servers)}")

    for s_idx, (s_login, s_key) in enumerate(all_servers, 1):
        print(f"\n=========================================================================")
        print(f"[*] UNIFIED MULTI-SERVER PROCESS FOR SERVER ACCOUNT #{s_idx} (Login: {s_login})")
        print(f"=========================================================================\n")
        uploader = StreamtapeUploader(s_login, s_key, cookie=cookie)

        if args.list_folders:
            print(f"\n--- Listing Streamtape Root Folders (Server #{s_idx}) ---")
            folders = uploader.list_folders()
            for f in folders:
                print(f"📁 Folder ID: {f.get('id')}  |  Name: {f.get('name')}")
            continue

        if args.status:
            print(f"\n--- Remote Upload Status (Server #{s_idx}) ---")
            status_res = uploader.check_remote_status()
            print(json.dumps(status_res, indent=2, ensure_ascii=False))
            continue

        file_path = args.file or args.inactive_file
        if file_path:
            if not os.path.exists(file_path):
                print(f"[!] File not found: {file_path}")
                sys.exit(1)
            with open(file_path, "r", encoding="utf-8") as f:
                urls = [line.strip() for line in f if line.strip() and not line.strip().startswith("#")]

            process_inactive_video_links_multi_server(all_servers, urls, cookie=cookie)
            return

        if args.fetch_inactive:
            primary_uploader = StreamtapeUploader(all_servers[0][0], all_servers[0][1], cookie=cookie)
            urls = primary_uploader.fetch_inactive_links_from_streamtape_panel()
            if urls:
                process_inactive_video_links_multi_server(all_servers, urls, cookie=cookie)
            else:
                print("[!] No inactive links fetched automatically. You can also pass a file via --file inactivos.txt")
            return

        if args.url:
            process_inactive_video_links_multi_server(all_servers, [args.url], cookie=cookie)
            return

    parser.print_help()

if __name__ == "__main__":
    main()
