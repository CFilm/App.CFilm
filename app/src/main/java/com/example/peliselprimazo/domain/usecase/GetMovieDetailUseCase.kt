package com.cfilm.app.domain.usecase

import com.cfilm.app.domain.model.Movie
import com.cfilm.app.domain.repository.MovieRepository
import javax.inject.Inject

class GetMovieDetailUseCase @Inject constructor(
    private val repository: MovieRepository
) {
    suspend operator fun invoke(movieId: Int): Movie? {
        return repository.getMovieById(movieId)
    }
}
