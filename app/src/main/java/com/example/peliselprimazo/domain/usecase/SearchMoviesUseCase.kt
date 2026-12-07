package com.cfilm.app.domain.usecase

import com.cfilm.app.domain.model.Movie
import com.cfilm.app.domain.repository.MovieRepository
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject

class SearchMoviesUseCase @Inject constructor(
    private val repository: MovieRepository
) {
    operator fun invoke(query: String): Flow<List<Movie>> {
        return repository.searchMovies(query)
    }
}
