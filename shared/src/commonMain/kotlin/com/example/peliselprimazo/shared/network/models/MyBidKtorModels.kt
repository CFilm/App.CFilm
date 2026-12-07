package com.example.peliselprimazo.shared.network.models

import kotlinx.serialization.Serializable

@Serializable
data class KtorMyBidResponse<T>(
    val success: Boolean,
    val data: T? = null,
    val error: String? = null,
    val message: String? = null
)

@Serializable
data class KtorMyBidSpot(
    val id: String,
    val name: String,
    val adformat: String,
    val status: String,
    val tag_url: String? = null
)

@Serializable
data class KtorMyBidStat(
    val date: String? = null,
    val impressions: String? = null,
    val clicks: String? = null,
    val money: String? = null,
    val adformat: String? = null
)
