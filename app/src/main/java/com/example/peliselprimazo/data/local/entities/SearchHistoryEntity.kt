package com.example.peliselprimazo.data.local.entities

data class SearchHistoryEntity(
    val query: String,
    val timestamp: Long = System.currentTimeMillis()
)
