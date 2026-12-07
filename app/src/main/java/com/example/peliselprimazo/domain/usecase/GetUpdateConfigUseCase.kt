package com.cfilm.app.domain.usecase

import com.cfilm.app.domain.model.UpdateConfig
import com.cfilm.app.domain.repository.ConfigRepository
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject

class GetUpdateConfigUseCase @Inject constructor(
    private val repository: ConfigRepository
) {
    operator fun invoke(): Flow<UpdateConfig> = repository.getUpdateConfig()
    
    suspend fun sync() = repository.fetchAndActivate()
}
