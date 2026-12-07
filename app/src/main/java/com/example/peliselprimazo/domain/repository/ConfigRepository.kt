package com.cfilm.app.domain.repository

import com.cfilm.app.domain.model.UpdateConfig
import kotlinx.coroutines.flow.Flow

interface ConfigRepository {
    fun getUpdateConfig(): Flow<UpdateConfig>
    suspend fun fetchAndActivate(): Boolean
}
