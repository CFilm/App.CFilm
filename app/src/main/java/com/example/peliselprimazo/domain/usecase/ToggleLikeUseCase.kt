package com.cfilm.app.domain.usecase

import com.cfilm.app.domain.repository.MovieRepository
import javax.inject.Inject

class ToggleLikeUseCase @Inject constructor(
    private val repository: MovieRepository
) {
    suspend operator fun invoke(movieId: Int) {
        repository.toggleLike(movieId)
    }
}
