package com.cfilm.app.domain.model

import kotlinx.serialization.Serializable

@Serializable
data class ServerLink(
    val serverName: String,
    val fileId: String,
    val quality: String = "HD",
    val season: Int? = null,
    val episode: Int? = null,
    val episodeTitle: String? = null,
    val language: String = "Latino",
    val thumbnailUri: String? = null,
    val overview: String? = null,
    val fileName: String? = null,
    val serverIndex: Int = 1
)
