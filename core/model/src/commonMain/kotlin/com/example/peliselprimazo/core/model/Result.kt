package com.example.peliselprimazo.core.model

import kotlinx.serialization.Serializable

@Serializable
sealed interface Result<out T> {
    @Serializable
    data class Success<T>(val data: T) : Result<T>
    @Serializable
    data class Error(val exceptionMessage: String, val hasCachedData: Boolean = false) : Result<Nothing>
    @Serializable
    data object Loading : Result<Nothing>
}
