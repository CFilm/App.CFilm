package com.cfilm.app.data.repository.helpers

import android.util.Log
import com.cfilm.app.data.model.TmdbAlternativeTitlesResponse
import com.cfilm.app.data.remote.TmdbApi
import com.cfilm.app.domain.model.CastMember
import javax.inject.Inject

data class TmdbData(
    val title: String,
    val overview: String,
    val posterUrl: String?,
    val backdropUrl: String?,
    val releaseDate: String?,
    val rating: Double,
    val genres: List<String>,
    val trailerUrl: String?,
    val cast: List<CastMember>,
    val duration: String?
)

class TmdbEnricher @Inject constructor(
    private val tmdbApi: TmdbApi
) {
    suspend fun fetchTmdbData(info: InternalFileInfo, maxSeason: Int? = null, language: String = "es-MX"): TmdbData? {
        return try {
            suspend fun searchTvId(year: String?): Int? =
                tmdbApi.searchTv(info.cleanTitle, year, language).results.firstOrNull()?.id
                    ?: tmdbApi.searchTv(info.cleanTitle, year, "en-US").results.firstOrNull()?.id
                    ?: tmdbApi.searchTv(info.cleanTitle, year, "ja-JP").results.firstOrNull()?.id

            suspend fun searchMovieId(year: String?): Int? =
                tmdbApi.searchMovie(info.cleanTitle, year, language).results.firstOrNull()?.id
                    ?: tmdbApi.searchMovie(info.cleanTitle, year, "en-US").results.firstOrNull()?.id
                    ?: tmdbApi.searchMovie(info.cleanTitle, year, "ja-JP").results.firstOrNull()?.id

            // Una película de anime puede venir clasificada como anime/serie:
            // si no aparece como TV, se busca como película (y al revés).
            var resultIsTv = info.isTv || info.isAnime
            var id = if (resultIsTv) searchTvId(info.year) else searchMovieId(info.year)
            if (id == null && info.year != null) {
                id = if (resultIsTv) searchTvId(null) else searchMovieId(null)
            }
            if (id == null) {
                id = if (resultIsTv) searchMovieId(info.year) else searchTvId(info.year)
                if (id != null) resultIsTv = !resultIsTv
            }
            if (id == null && info.year != null) {
                id = if (resultIsTv) searchMovieId(null) else searchTvId(null)
                if (id != null) resultIsTv = !resultIsTv
            }
            id ?: return null

            if (resultIsTv) {
                val details = tmdbApi.getTvDetails(id, language)
                val displayTitle = if (info.isAnime) {
                    selectRomajiOrBestTitle(details.name, details.originalName, details.alternativeTitles, info.cleanTitle, true)
                } else {
                    if (isAuthorizedTitle(details.name, false)) {
                        details.name
                    } else {
                        info.cleanTitle.capitalizeWords()
                    }
                }

                var seasonPosterUrl: String? = null
                if (maxSeason != null && maxSeason > 0) {
                    try {
                        val seasonDetail = tmdbApi.getTvSeasonDetails(id, maxSeason, language)
                        seasonPosterUrl = seasonDetail.posterPath?.let { "https://image.tmdb.org/t/p/w500$it" }
                    } catch (_: Exception) {}
                }

                val posterUrl = seasonPosterUrl ?: details.posterPath?.let { "https://image.tmdb.org/t/p/w500$it" }
                val altTitlesList = (details.alternativeTitles?.results ?: emptyList()) + (details.alternativeTitles?.titles ?: emptyList())
                val altNamesString = altTitlesList.mapNotNull { it.title ?: it.name }.distinct().take(10).joinToString(", ")
                val enrichedOverview = if (altNamesString.isNotBlank()) {
                    "${details.overview}\n\nTítulos alternativos: $altNamesString, ${details.name}, ${details.originalName ?: ""}, ${info.cleanTitle}"
                } else {
                    details.overview
                }

                TmdbData(
                    title = displayTitle,
                    overview = enrichedOverview,
                    posterUrl = details.posterPath?.let { "https://image.tmdb.org/t/p/w500$it" },
                    backdropUrl = details.backdropPath?.let { "https://image.tmdb.org/t/p/w780$it" },
                    releaseDate = details.firstAirDate,
                    rating = details.voteAverage,
                    genres = details.genres?.map { it.name } ?: emptyList(),
                    trailerUrl = details.videos?.results?.firstOrNull { it.site == "YouTube" && it.type == "Trailer" }?.let { "https://www.youtube.com/watch?v=${it.key}" },
                    cast = details.credits?.cast?.take(10)?.map { CastMember(it.name, it.character, it.profilePath?.let { p -> "https://image.tmdb.org/t/p/w185$p" }) } ?: emptyList(),
                    duration = details.episodeRunTime?.firstOrNull()?.let { "$it min" }
                )
            } else {
                val details = tmdbApi.getMovieDetails(id, language)
                val displayTitle = if (isAuthorizedTitle(details.title, false)) {
                    details.title
                } else {
                    info.cleanTitle.capitalizeWords()
                }
                val altTitlesList = (details.alternativeTitles?.results ?: emptyList()) + (details.alternativeTitles?.titles ?: emptyList())
                val altNamesString = altTitlesList.mapNotNull { it.title ?: it.name }.distinct().take(10).joinToString(", ")
                val enrichedOverview = if (altNamesString.isNotBlank()) {
                    "${details.overview}\n\nTítulos alternativos: $altNamesString, ${details.title}, ${details.originalTitle ?: ""}, ${info.cleanTitle}"
                } else {
                    details.overview
                }

                TmdbData(
                    title = displayTitle,
                    overview = enrichedOverview,
                    posterUrl = details.posterPath?.let { "https://image.tmdb.org/t/p/w500$it" },
                    backdropUrl = details.backdropPath?.let { "https://image.tmdb.org/t/p/w780$it" },
                    releaseDate = details.releaseDate,
                    rating = details.voteAverage,
                    genres = details.genres?.map { it.name } ?: emptyList(),
                    trailerUrl = details.videos?.results?.firstOrNull { it.site == "YouTube" && it.type == "Trailer" }?.let { "https://www.youtube.com/watch?v=${it.key}" },
                    cast = details.credits?.cast?.take(10)?.map { CastMember(it.name, it.character, it.profilePath?.let { p -> "https://image.tmdb.org/t/p/w185$p" }) } ?: emptyList(),
                    duration = details.runtime?.let { "$it min" }
                )
            }
        } catch (e: Exception) {
            Log.e("TMDB", "Error fetching data for ${info.cleanTitle}: ${e.message}")
            null
        }
    }

    private fun containsJapaneseChars(text: String): Boolean {
        val japaneseRegex = Regex("[\\u3000-\\u303f\\u3040-\\u309f\\u30a0-\\u30ff\\uff00-\\uffef\\u4e00-\\u9faf]")
        return japaneseRegex.containsMatchIn(text)
    }

    private fun selectRomajiOrBestTitle(
        primaryTitle: String,
        originalTitle: String?,
        altTitles: TmdbAlternativeTitlesResponse?,
        fallbackTitle: String,
        isAnime: Boolean
    ): String {
        val allAlts = (altTitles?.results ?: emptyList()) + (altTitles?.titles ?: emptyList())

        val romaji = allAlts.find { it.type?.equals("Romaji", ignoreCase = true) == true && !it.title.isNullOrBlank() && !containsJapaneseChars(it.title) }?.title
            ?: allAlts.find { it.type?.equals("Romaji", ignoreCase = true) == true && !it.name.isNullOrBlank() && !containsJapaneseChars(it.name) }?.name
            ?: allAlts.find { (it.isoCountry?.equals("US", ignoreCase = true) == true || it.isoCountry?.equals("JP", ignoreCase = true) == true) && !it.title.isNullOrBlank() && !containsJapaneseChars(it.title) }?.title
            ?: allAlts.find { !it.title.isNullOrBlank() && !containsJapaneseChars(it.title) }?.title

        if (!romaji.isNullOrBlank() && !containsJapaneseChars(romaji)) {
            return romaji
        }

        if (isAnime && !fallbackTitle.isBlank() && !containsJapaneseChars(fallbackTitle)) {
            return fallbackTitle
        }

        if (!containsJapaneseChars(primaryTitle)) {
            return primaryTitle
        }
        if (originalTitle != null && !containsJapaneseChars(originalTitle)) {
            return originalTitle
        }
        if (!containsJapaneseChars(fallbackTitle)) {
            return fallbackTitle
        }
        return if (!fallbackTitle.isBlank()) fallbackTitle else primaryTitle
    }

    private fun isAuthorizedTitle(text: String, isAnime: Boolean): Boolean {
        if (text.isBlank()) return false
        val forbiddenRegex = Regex("[\\u0600-\\u06ff\\u0400-\\u04ff\\uac00-\\ud7af]")
        if (forbiddenRegex.containsMatchIn(text)) return false
        if (isAnime && containsJapaneseChars(text)) return false
        return true
    }

    private fun String.capitalizeWords() = split(" ").joinToString(" ") { it.replaceFirstChar { c -> c.uppercase() } }
}
