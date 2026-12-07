package com.cfilm.app.domain.usecase

import com.cfilm.app.domain.repository.MovieRepository
import javax.inject.Inject

class SyncContentUseCase @Inject constructor(
    private val repository: MovieRepository
) {
    suspend operator fun invoke() {
        repository.refreshContent()
    }
}
