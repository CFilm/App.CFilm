package com.example.peliselprimazo.domain.model

import kotlinx.serialization.Serializable

@Serializable
enum class ContentType {
    MOVIE, TV, ANIME
}

@Serializable
data class CastMember(
    val name: String,
    val character: String,
    val profilePath: String?
)

@Serializable
data class Movie(
    val id: Int,
    val title: String,
    val overview: String = "",
    val posterUrl: String? = null,
    val backdropUrl: String? = null,
    val releaseDate: String? = null,
    val rating: Double = 0.0,
    val serverLinks: List<ServerLink>,
    val contentType: ContentType,
    val genres: List<String> = emptyList(),
    val trailerUrl: String? = null,
    val cast: List<CastMember> = emptyList(),
    val year: String? = null,
    val season: Int? = null,
    val episode: Int? = null,
    val duration: String? = null,
    val lastPosition: Long = 0L,
    val totalDuration: Long = 0L,
    val isLiked: Boolean = false,
    val isWatchLater: Boolean = false,
    val isWatching: Boolean = false,
    val isSaved: Boolean = false,
    val isFinished: Boolean = false
)
