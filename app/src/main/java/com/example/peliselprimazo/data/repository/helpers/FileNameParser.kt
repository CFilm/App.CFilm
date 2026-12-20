package com.cfilm.app.data.repository.helpers

import java.text.Normalizer
import java.util.Calendar
import java.util.regex.Pattern

data class InternalFileInfo(
    val cleanTitle: String,
    val year: String?,
    val season: Int?,
    val episode: Int?,
    val isTv: Boolean,
    val isAnime: Boolean,
    val language: String = "Latino"
)

object FileNameParser {
    fun extractShowNameFromPath(path: String): String? {
        try {
            val parts = path.replace("\\", "/").split("/").filter { it.isNotBlank() }
            if (parts.size >= 2) {
                val parent = parts[parts.size - 2]
                if (!parent.equals("anime", true) && !parent.equals("series", true) && !parent.equals("tv", true) && !parent.equals("peliculas", true) && !parent.startsWith("season", true) && !parent.startsWith("temporada", true)) {
                    return parent
                }
            }
        } catch (_: Exception) {}
        return null
    }

    private val ANIME_REGEX = Pattern.compile(
        "(?i)\\b(" +
            "anime|animé|sub esp|crunchyroll|horriblesubs|erai-raws|" +
            "naruto|one piece|dragon ball|shingeki|boruto|bleach|jujutsu|" +
            "demon slayer|kimetsu|boku|kaisen|academia|sword art|" +
            "tokyo revengers|spy x family|chainsaw|blue lock|vinland|oshi no ko|" +
            "solo leveling|kaiju|mashle|frieren|one punch|dr stone|hunter|" +
            "fullmetal|death note|steins|code geass|mob psycho|black clover|" +
            "fairy tail|dandadan|overlord|isekai|tensura|rezero|gundam|" +
            "keroro|kyou|shoujo|shonen|hyouken|majutsushi|suberu|sekai|" +
            "senpai|sama|kun|chan|otaku" +
        ")\\b"
    )

    private val ROMAJI_PARTICLE_REGEX = Pattern.compile("(?i)\\b(no|ga|wo|ni|wa)\\b")

    fun parseFileName(fileName: String): InternalFileInfo {
        val nameWithoutExt = fileName.replace(Regex("\\.(mp4|mkv|avi|mov|wmv|flv|webm|m3u8)$", RegexOption.IGNORE_CASE), "")
        var name = nameWithoutExt.replace(Regex("[._\\-/]"), " ")

        val currentYear = Calendar.getInstance().get(Calendar.YEAR)
        val bracketYearPattern = Pattern.compile("[\\(\\[]\\s*((?:19|20)\\d{2})\\s*[\\)\\]]")
        val bracketYearMatcher = bracketYearPattern.matcher(nameWithoutExt)
        var yearToDelete: String? = null
        var year: String? = if (bracketYearMatcher.find()) {
            val matchedYear = bracketYearMatcher.group(1)
            yearToDelete = bracketYearMatcher.group(0)
            val yearInt = matchedYear.toIntOrNull() ?: 0
            if (yearInt in 1920..(currentYear + 1)) matchedYear else null
        } else null

        var season: Int? = null
        var episode: Int? = null
        var seMatch: String? = null

        // Pattern 1: s1e2, S01E02, s1.e2, s1 e2, s1_e2, s1-e2 (case-insensitive)
        val p1 = Pattern.compile("(?i)s(\\d{1,2})[\\s._-]*e(\\d{1,3})")
        val m1 = p1.matcher(name)
        if (m1.find()) {
            seMatch = m1.group()
            season = m1.group(1)?.toIntOrNull()
            episode = m1.group(2)?.toIntOrNull()
        }

        // Pattern 2: 1x02
        if (season == null || episode == null) {
            val p2 = Pattern.compile("(?i)\\b(\\d{1,2})x(\\d{1,3})\\b")
            val m2 = p2.matcher(name)
            if (m2.find()) {
                seMatch = m2.group()
                season = m2.group(1)?.toIntOrNull()
                episode = m2.group(2)?.toIntOrNull()
            }
        }

        // Pattern 3: Season 1 Episode 2 / Temp 1 Cap 2
        if (season == null || episode == null) {
            val p3 = Pattern.compile("(?i)(?:season|temp|temporada)\\s*(\\d{1,2})[\\s._-]*(?:ep|episodio|cap|capitulo|e)?\\s*(\\d{1,3})")
            val m3 = p3.matcher(name)
            if (m3.find()) {
                seMatch = m3.group()
                season = m3.group(1)?.toIntOrNull()
                episode = m3.group(2)?.toIntOrNull()
            }
        }

        // Pattern 4: Episode / Cap / Ep number standalone (e.g. "ep 4", "cap 4", "e04")
        if (season == null || episode == null) {
            val p4 = Pattern.compile("(?i)\\b(?:ep|episodio|cap|capitulo|e)\\s*(\\d{1,3})\\b")
            val m4 = p4.matcher(name)
            if (m4.find()) {
                seMatch = m4.group()
                season = 1
                episode = m4.group(1)?.toIntOrNull()
            }
        }

        // Pattern 5: Dash followed by number (e.g. " - 04")
        if (season == null || episode == null) {
            val p5 = Pattern.compile("\\b-\\s*(\\d{1,3})\\b")
            val m5 = p5.matcher(name)
            if (m5.find()) {
                val num = m5.group(1)?.toIntOrNull()
                if (num != null && num in 1..999 && num != year?.toIntOrNull()) {
                    season = 1
                    episode = num
                    seMatch = m5.group()
                }
            }
        }

        // Soporte para prefijo explícito de categoría al inicio ("movie ", "pelicula ", "serie ", "anime ")
        val lowerName = name.lowercase().trim()
        val hasExplicitMoviePrefix = lowerName.startsWith("movie ") || lowerName.startsWith("pelicula ") || lowerName.startsWith("peliculas ") || lowerName.startsWith("película ")
        val hasExplicitAnimePrefix = lowerName.startsWith("anime ") || lowerName.startsWith("animé ")
        val hasExplicitSeriePrefix = lowerName.startsWith("serie ") || lowerName.startsWith("series ") || lowerName.startsWith("tv ")

        val normalized = Normalizer.normalize(name.lowercase(), Normalizer.Form.NFD)
            .replace(Regex("\\p{InCombiningDiacriticalMarks}+"), "")

        val isAnimeDetected = ANIME_REGEX.matcher(normalized).find() ||
                (name.lowercase().contains("shingeki") || ROMAJI_PARTICLE_REGEX.matcher(normalized).find() && (name.lowercase().contains("boku") || name.lowercase().contains("kyojin") || name.lowercase().contains("yaiba")))

        val isAnime = (hasExplicitAnimePrefix || (season != null && isAnimeDetected)) && !hasExplicitMoviePrefix
        val isTv = (season != null || hasExplicitSeriePrefix || isAnime) && !hasExplicitMoviePrefix

        if (!isTv && year == null) {
            val yearPattern = Pattern.compile("\\b(19|20)\\d{2}\\b")
            val yearMatcher = yearPattern.matcher(name)
            if (yearMatcher.find()) {
                val matchedYear = yearMatcher.group()
                val yearInt = matchedYear.toIntOrNull() ?: 0
                if (yearInt in 1920..(currentYear + 1)) {
                    year = matchedYear
                    yearToDelete = matchedYear
                }
            }
        }

        var cleanTitle = name

        if (seMatch != null) {
            val index = cleanTitle.indexOf(seMatch)
            if (index != -1) {
                cleanTitle = cleanTitle.substring(0, index)
            }
        }

        if (yearToDelete != null) {
            cleanTitle = cleanTitle.replace(yearToDelete, "")
        }

        val language = when {
            normalized.contains("ingles") || normalized.contains("english") -> "Inglés"
            normalized.contains("aleman") || normalized.contains("german") -> "Alemán"
            normalized.contains("frances") || normalized.contains("french") -> "Francés"
            normalized.contains("japones") || normalized.contains("japanese") -> "Japonés"
            normalized.contains("castellano") || normalized.contains("espanol") -> "Castellano"
            normalized.contains("sub") || normalized.contains("subtitulado") -> "Subtitulado"
            normalized.contains("latino") || normalized.contains("lat") -> "Latino"
            else -> "Latino"
        }

        // Limpiar prefijos de categoría explícitos ("movie", "pelicula", "serie", "anime", etc.) de cleanTitle
        val categoryPrefixes = listOf("movie", "pelicula", "peliculas", "película", "serie", "series", "anime", "animé")
        categoryPrefixes.forEach { tag ->
            cleanTitle = cleanTitle.replace(Regex("(?i)^$tag\\b"), "")
        }

        val noiseTags = listOf(
            "1080p", "720p", "480p", "h264", "h265", "x264", "x265",
            "bluray", "webrip", "latino", "español", "castellano", "dual",
            "sub", "subs", "subtitulado", "multi", "hdrip", "dvdrip", "remux", "streamtape",
            "ingles", "english", "aleman", "german", "frances", "french", "japones", "japanese"
        )
        noiseTags.forEach { tag ->
            cleanTitle = cleanTitle.replace(Regex("(?i)\\b$tag\\b"), "")
        }

        // Limpiar prefijos de temporada al inicio (ej. "S10 Friends" -> "Friends")
        cleanTitle = cleanTitle.replace(Regex("(?i)^s\\d{1,2}\\b"), "")
            .replace(Regex("(?i)^season\\s*\\d{1,2}\\b"), "")
            .replace(Regex("(?i)^temporada\\s*\\d{1,2}\\b"), "")
            .replace(Regex("[()\\[\\]{}]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()

        if (cleanTitle.isEmpty()) cleanTitle = nameWithoutExt.trim()

        return InternalFileInfo(cleanTitle, year, season, episode, isTv, isAnime, language)
    }
}
