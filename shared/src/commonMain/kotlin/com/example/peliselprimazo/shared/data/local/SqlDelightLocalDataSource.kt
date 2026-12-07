package com.example.peliselprimazo.shared.data.local

import app.cash.sqldelight.coroutines.asFlow
import app.cash.sqldelight.coroutines.mapToList
import app.cash.sqldelight.coroutines.mapToOneOrNull
import com.example.peliselprimazo.domain.model.CastMember
import com.example.peliselprimazo.domain.model.ContentType
import com.example.peliselprimazo.domain.model.Movie
import com.example.peliselprimazo.domain.model.ServerLink
import com.example.peliselprimazo.domain.model.User
import com.example.peliselprimazo.shared.db.MovieEntity
import com.example.peliselprimazo.shared.db.PelisDatabase
import com.example.peliselprimazo.shared.network.KtorClientFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

class SqlDelightLocalDataSource(private val database: PelisDatabase) {
    private val queries = database.pelisDatabaseQueries
    private val json = KtorClientFactory.jsonInstance

    fun getAllMovies(): Flow<List<Movie>> {
        return queries.getAllMovies()
            .asFlow()
            .mapToList(Dispatchers.IO)
            .map { list -> list.map { it.toMovie(json) } }
    }

    fun getMoviesByType(type: ContentType): Flow<List<Movie>> {
        return queries.getMoviesByType(type.name)
            .asFlow()
            .mapToList(Dispatchers.IO)
            .map { list -> list.map { it.toMovie(json) } }
    }

    suspend fun getMovieById(id: Int): Movie? {
        return queries.getMovieById(id.toLong()).executeAsOneOrNull()?.toMovie(json)
    }

    suspend fun insertMovies(movies: List<Movie>) {
        database.transaction {
            movies.forEach { movie ->
                queries.insertMovie(
                    id = movie.id.toLong(),
                    title = movie.title,
                    overview = movie.overview,
                    posterUrl = movie.posterUrl,
                    backdropUrl = movie.backdropUrl,
                    releaseDate = movie.releaseDate,
                    rating = movie.rating,
                    contentType = movie.contentType.name,
                    year = movie.year,
                    genresJson = json.encodeToString(movie.genres),
                    serverLinksJson = json.encodeToString(movie.serverLinks),
                    trailerUrl = movie.trailerUrl,
                    castJson = json.encodeToString(movie.cast),
                    season = movie.season?.toLong(),
                    episode = movie.episode?.toLong(),
                    duration = movie.duration,
                    isLiked = if (movie.isLiked) 1L else 0L,
                    isWatchLater = if (movie.isWatchLater) 1L else 0L,
                    isWatching = if (movie.isWatching) 1L else 0L,
                    isSaved = if (movie.isSaved) 1L else 0L,
                    isFinished = if (movie.isFinished) 1L else 0L,
                    lastPosition = movie.lastPosition,
                    totalDuration = movie.totalDuration,
                    timestamp = System.currentTimeMillis(),
                    lastUpdated = System.currentTimeMillis()
                )
            }
        }
    }

    fun searchMovies(query: String): Flow<List<Movie>> {
        return queries.searchMovies(query)
            .asFlow()
            .mapToList(Dispatchers.IO)
            .map { list -> list.map { it.toMovie(json) } }
    }

    suspend fun updateLiked(id: Int, isLiked: Boolean) {
        queries.updateLiked(if (isLiked) 1L else 0L, id.toLong())
    }

    suspend fun updateSaved(id: Int, isSaved: Boolean) {
        queries.updateSaved(if (isSaved) 1L else 0L, id.toLong())
    }

    suspend fun updateWatchLater(id: Int, isWatchLater: Boolean) {
        queries.updateWatchLater(if (isWatchLater) 1L else 0L, id.toLong())
    }

    suspend fun updateWatching(id: Int, isWatching: Boolean, timestamp: Long) {
        queries.updateWatching(if (isWatching) 1L else 0L, timestamp, id.toLong())
    }

    suspend fun updateFinished(id: Int, isFinished: Boolean) {
        queries.updateFinished(if (isFinished) 1L else 0L, id.toLong())
    }

    suspend fun updatePlaybackProgress(id: Int, position: Long, total: Long) {
        queries.updatePlaybackProgress(position, total, id.toLong())
    }

    // Search History
    fun getSearchHistory(): Flow<List<String>> {
        return queries.getSearchHistory()
            .asFlow()
            .mapToList(Dispatchers.IO)
    }

    suspend fun insertSearch(query: String) {
        queries.insertSearch(query, System.currentTimeMillis())
    }

    suspend fun clearHistory() {
        queries.clearHistory()
    }

    // User
    fun getUser(): Flow<User?> {
        return queries.getUser()
            .asFlow()
            .mapToOneOrNull(Dispatchers.IO)
            .map { userEntity ->
                userEntity?.let {
                    User(
                        username = it.username,
                        email = it.email,
                        profilePictureUri = it.profilePictureUri,
                        isLoggedIn = it.isLoggedIn == 1L
                    )
                }
            }
    }

    suspend fun insertUser(user: User, password: String = "") {
        queries.insertUser(
            id = 1L,
            username = user.username,
            email = user.email,
            password = password,
            profilePictureUri = user.profilePictureUri,
            isLoggedIn = if (user.isLoggedIn) 1L else 0L
        )
    }

    suspend fun deleteUser() {
        queries.deleteUser()
    }

    private fun MovieEntity.toMovie(json: Json): Movie {
        val genresList: List<String> = try { json.decodeFromString(genresJson) } catch (e: Exception) { emptyList() }
        val serversList: List<ServerLink> = try { json.decodeFromString(serverLinksJson) } catch (e: Exception) { emptyList() }
        val castList: List<CastMember> = try { json.decodeFromString(castJson) } catch (e: Exception) { emptyList() }
        val type = try { ContentType.valueOf(contentType) } catch (e: Exception) { ContentType.MOVIE }

        return Movie(
            id = id.toInt(),
            title = title,
            overview = overview,
            posterUrl = posterUrl,
            backdropUrl = backdropUrl,
            releaseDate = releaseDate,
            rating = rating,
            serverLinks = serversList,
            contentType = type,
            genres = genresList,
            trailerUrl = trailerUrl,
            cast = castList,
            year = year,
            season = season?.toInt(),
            episode = episode?.toInt(),
            duration = duration,
            lastPosition = lastPosition,
            totalDuration = totalDuration,
            isLiked = isLiked == 1L,
            isWatchLater = isWatchLater == 1L,
            isWatching = isWatching == 1L,
            isSaved = isSaved == 1L,
            isFinished = isFinished == 1L
        )
    }
}
