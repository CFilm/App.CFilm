package com.cfilm.app.data.repository

import android.content.Context
import android.util.Log
import androidx.core.net.toUri
import androidx.paging.Pager
import androidx.paging.PagingConfig
import androidx.paging.PagingData
import androidx.paging.map
import com.cfilm.app.BuildConfig
import com.cfilm.app.data.local.LocalUserStorage
import com.cfilm.app.data.local.dao.MovieDao
import com.cfilm.app.data.local.dao.SearchHistoryDao
import com.cfilm.app.data.local.entities.MovieEntity
import com.cfilm.app.data.local.entities.SearchHistoryEntity
import com.cfilm.app.data.model.*
import com.cfilm.app.data.remote.StreamtapeApi
import com.cfilm.app.data.remote.TmdbApi
import com.cfilm.app.data.repository.helpers.FileNameParser
import com.cfilm.app.data.repository.helpers.InternalFileInfo
import com.cfilm.app.data.repository.helpers.TmdbEnricher
import com.cfilm.app.domain.model.CastMember
import com.cfilm.app.domain.model.ContentType
import com.cfilm.app.domain.model.Movie
import com.cfilm.app.domain.model.ServerLink
import com.cfilm.app.domain.model.User
import com.cfilm.app.domain.repository.MovieRepository
import com.cfilm.app.ui.utils.NotificationHelper
import com.cfilm.app.ui.utils.LanguageManager
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.UserProfileChangeRequest
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.tasks.await
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

data class RemoteUserData(
    val liked: List<Int> = emptyList(),
    val saved: List<Int> = emptyList(),
    val watchLater: List<Int> = emptyList(),
    val finished: List<Int> = emptyList(),
    val watching: Map<Int, RemoteWatchingProgress> = emptyMap()
)

data class RemoteWatchingProgress(
    val position: Long,
    val duration: Long,
    val timestamp: Long
)

@Singleton
class MovieRepositoryImpl @Inject constructor(
    @ApplicationContext private val context: Context,
    private val localUserStorage: LocalUserStorage,
    private val streamtapeApi: StreamtapeApi,
    private val tmdbApi: TmdbApi,
    private val tmdbEnricher: TmdbEnricher,
    private val movieDao: MovieDao,
    private val searchHistoryDao: SearchHistoryDao,
    private val firebaseAuth: FirebaseAuth,
    private val firestore: FirebaseFirestore,
    private val notificationHelper: NotificationHelper
) : MovieRepository {

    private val streamtapeLogin = BuildConfig.STREAMTAPE_LOGIN
    private val streamtapeKey = BuildConfig.STREAMTAPE_KEY
    private val server2Login = try { BuildConfig.STREAMTAPE_LOGIN_SERVER2 } catch (_: Exception) { "" }
    private val server2Key = try { BuildConfig.STREAMTAPE_KEY_SERVER2 } catch (_: Exception) { "" }
    private val server3Login = try { BuildConfig.STREAMTAPE_LOGIN_SERVER3 } catch (_: Exception) { "" }
    private val server3Key = try { BuildConfig.STREAMTAPE_KEY_SERVER3 } catch (_: Exception) { "" }
    private val server4Login = try { BuildConfig.STREAMTAPE_LOGIN_SERVER4 } catch (_: Exception) { "" }
    private val server4Key = try { BuildConfig.STREAMTAPE_KEY_SERVER4 } catch (_: Exception) { "" }
    private val tmdbApiKey = BuildConfig.TMDB_API_KEY

    private fun getStreamtapeCredentials(contentType: ContentType?): Pair<String, String> {
        val allServers = listOf(
            Pair(streamtapeLogin, streamtapeKey),
            Pair(server2Login, server2Key),
            Pair(server3Login, server3Key),
            Pair(server4Login, server4Key)
        ).filter { it.first.isNotBlank() && it.second.isNotBlank() }.distinct()

        if (allServers.isEmpty()) return Pair(streamtapeLogin, streamtapeKey)

        val uid = firebaseAuth.currentUser?.uid ?: localUserStorage.guestUsername ?: "default_session"
        val stickyIndex = Math.abs(uid.hashCode()) % allServers.size

        return allServers[stickyIndex]
    }

    private val parallelSemaphore = Semaphore(50)
    private val refreshMutex = Mutex()

    private val _currentUser = MutableStateFlow<User?>(null)
    private val _avatarOverride = MutableStateFlow<String?>(null)
    private val _isServerOnline = MutableStateFlow(true)
    override val isServerOnline: Flow<Boolean> = _isServerOnline.asStateFlow()

    private val lastProgressUpdate = mutableMapOf<Int, Long>()
    private val countedTrendsSession = mutableSetOf<Int>()
    private val reportedFiles = mutableSetOf<String>()

    init {
        firebaseAuth.addAuthStateListener { auth ->
            val firebaseUser = auth.currentUser
            if (firebaseUser != null) {
                _currentUser.value = User(
                    username = firebaseUser.displayName ?: if (firebaseUser.isAnonymous) "Invitado" else "Usuario",
                    email = firebaseUser.email ?: "",
                    profilePictureUri = firebaseUser.photoUrl?.toString(),
                    isLoggedIn = true
                )
            } else {
                val isGuest = context.getSharedPreferences("app_prefs", Context.MODE_PRIVATE).getBoolean("is_guest_mode", false)
                val guestName = localUserStorage.guestUsername ?: "Invitado"
                _currentUser.value = if (isGuest) User(username = guestName, isLoggedIn = true) else null
            }
        }
    }

    override fun getAllContent(): Flow<List<Movie>> = movieDao.getAllMovies().map { entities ->
        entities.map { it.toDomain() }
    }

    override fun getPagedContent(): Flow<PagingData<Movie>> {
        return Pager(
            config = PagingConfig(pageSize = 20, prefetchDistance = 2),
            pagingSourceFactory = { movieDao.getPagedMovies() }
        ).flow.map { pagingData ->
            pagingData.map { it.toDomain() }
        }
    }

    override fun getPagedMovies(): Flow<PagingData<Movie>> {
        return Pager(
            config = PagingConfig(pageSize = 20, prefetchDistance = 2),
            pagingSourceFactory = { movieDao.getPagedMoviesByType(ContentType.MOVIE.name) }
        ).flow.map { pagingData ->
            pagingData.map { it.toDomain() }
        }
    }

    override fun getPagedSeries(): Flow<PagingData<Movie>> {
        return Pager(
            config = PagingConfig(pageSize = 20, prefetchDistance = 2),
            pagingSourceFactory = { movieDao.getPagedMoviesByType(ContentType.TV.name) }
        ).flow.map { pagingData ->
            pagingData.map { it.toDomain() }
        }
    }

    override fun getMovies(): Flow<List<Movie>> = movieDao.getMoviesByType(ContentType.MOVIE.name).map { entities ->
        entities.map { it.toDomain() }
    }

    override fun getSeries(): Flow<List<Movie>> = movieDao.getMoviesByType(ContentType.TV.name).map { entities ->
        entities.map { it.toDomain() }
    }

    override fun getTrends(): Flow<List<Movie>> = flow {
        try {
            val snapshot = firestore.collection("trends")
                .orderBy("count", Query.Direction.DESCENDING)
                .limit(10)
                .get()
                .await()
            
            val trendingIds = snapshot.documents.mapNotNull { it.id.toIntOrNull() }
            val movies = trendingIds.mapNotNull { id ->
                movieDao.getMovieById(id)?.toDomain()
            }
            emit(movies)
        } catch (e: Exception) {
            emit(emptyList())
        }
    }

    override suspend fun getMovieById(id: Int): Movie? {
        val localMovie = movieDao.getMovieById(id)
        if (localMovie != null) {
            return localMovie.toDomain()
        }

        val fallbackLocal = movieDao.getAllMoviesSync().find { entity ->
            entity.id == id || entity.serverLinks.any { link -> link.fileId.isNotBlank() && getStableMovieId(entity.title, entity.year, entity.contentType == ContentType.TV.name, entity.contentType == ContentType.ANIME.name) == id }
        }
        if (fallbackLocal != null) {
            return fallbackLocal.toDomain()
        }

        if (id >= 1_000_000_000) {
            val tmdbId = id - 1_000_000_000
            return withContext(Dispatchers.IO) {
                try {
                    val tmdbLang = LanguageManager.getTmdbLanguageCode(context)
                    val details = try { tmdbApi.getMovieDetails(tmdbId, tmdbLang) } catch (_: Exception) { null }
                    if (details != null && !details.title.isNullOrBlank()) {
                        return@withContext Movie(
                            id = id,
                            title = details.title,
                            overview = details.overview.ifBlank { "Próximamente en cines y plataformas." },
                            posterUrl = details.posterPath?.let { "https://image.tmdb.org/t/p/w500$it" },
                            backdropUrl = details.backdropPath?.let { "https://image.tmdb.org/t/p/w780$it" },
                            releaseDate = details.releaseDate ?: "Próximamente",
                            rating = details.voteAverage,
                            serverLinks = emptyList(),
                            contentType = ContentType.MOVIE,
                            genres = details.genres?.map { it.name } ?: emptyList(),
                            trailerUrl = details.videos?.results?.firstOrNull { it.site == "YouTube" && it.type == "Trailer" }?.let { "https://www.youtube.com/watch?v=${it.key}" },
                            cast = details.credits?.cast?.take(10)?.map { CastMember(it.name, it.character, it.profilePath?.let { p -> "https://image.tmdb.org/t/p/w185$p" }) } ?: emptyList(),
                            duration = details.runtime?.let { "$it min" }
                        )
                    }

                    val tvDetails = try { tmdbApi.getTvDetails(tmdbId, tmdbLang) } catch (_: Exception) { null }
                    if (tvDetails != null && !tvDetails.name.isNullOrBlank()) {
                        return@withContext Movie(
                            id = id,
                            title = tvDetails.name,
                            overview = tvDetails.overview.ifBlank { "Próximamente en cines y plataformas." },
                            posterUrl = tvDetails.posterPath?.let { "https://image.tmdb.org/t/p/w500$it" },
                            backdropUrl = tvDetails.backdropPath?.let { "https://image.tmdb.org/t/p/w780$it" },
                            releaseDate = tvDetails.firstAirDate ?: "Próximamente",
                            rating = tvDetails.voteAverage,
                            serverLinks = emptyList(),
                            contentType = ContentType.TV,
                            genres = tvDetails.genres?.map { it.name } ?: emptyList(),
                            trailerUrl = tvDetails.videos?.results?.firstOrNull { it.site == "YouTube" && it.type == "Trailer" }?.let { "https://www.youtube.com/watch?v=${it.key}" },
                            cast = tvDetails.credits?.cast?.take(10)?.map { CastMember(it.name, it.character, it.profilePath?.let { p -> "https://image.tmdb.org/t/p/w185$p" }) } ?: emptyList(),
                            duration = tvDetails.episodeRunTime?.firstOrNull()?.let { "$it min" }
                        )
                    }
                    null
                } catch (e: Exception) {
                    Log.w("MovieRepository", "Error fetching upcoming TMDB details for id=$tmdbId: ${e.message}")
                    null
                }
            }
        }
        return null
    }

    override suspend fun getUpcomingContent(): List<Movie> = withContext(Dispatchers.IO) {
        try {
            if (tmdbApiKey.isBlank()) return@withContext emptyList()
            val tmdbLang = LanguageManager.getTmdbLanguageCode(context)
            val response = tmdbApi.getUpcomingMovies(tmdbLang)
            response.results.mapNotNull { item ->
                if (item.title.isBlank()) return@mapNotNull null
                Movie(
                    id = 1_000_000_000 + item.id,
                    title = item.title,
                    overview = item.overview?.takeIf { it.isNotBlank() } ?: "Próximamente en cines y plataformas.",
                    posterUrl = item.posterPath?.let { "https://image.tmdb.org/t/p/w500$it" },
                    backdropUrl = item.backdropPath?.let { "https://image.tmdb.org/t/p/w780$it" },
                    releaseDate = item.releaseDate ?: "Próximamente",
                    rating = item.voteAverage ?: 0.0,
                    serverLinks = emptyList(),
                    contentType = ContentType.MOVIE,
                    genres = emptyList()
                )
            }
        } catch (e: Exception) {
            Log.w("MovieRepository", "Error fetching upcoming content from TMDB: ${e.message}")
            emptyList()
        }
    }

    private val streamUrlCache = ConcurrentHashMap<String, Pair<String, Long>>()

    override suspend fun getDownloadUrl(serverName: String, fileId: String): String? {
        return resolveDownloadUrl(
            serverName = serverName,
            fileId = fileId,
            contentType = null,
            forceRefresh = false
        )
    }

    suspend fun getDownloadUrl(serverName: String, fileId: String, contentType: ContentType?): String? {
        return resolveDownloadUrl(
            serverName = serverName,
            fileId = fileId,
            contentType = contentType,
            forceRefresh = false
        )
    }

    private fun extractCleanStreamtapeId(raw: String): String {
        var clean = raw.trim()
        if (clean.contains("/v/") || clean.contains("/e/")) {
            val parts = clean.split(Regex("/[ve]/"))
            if (parts.size > 1) {
                clean = parts[1].split("/")[0].split("?")[0].split("#")[0]
            }
        } else if (clean.contains("/")) {
            clean = clean.split("/").last().split("?")[0].split("#")[0]
        }
        return clean
    }

    private suspend fun resolveDownloadUrl(
        serverName: String,
        fileId: String,
        contentType: ContentType?,
        forceRefresh: Boolean
    ): String? {
        Log.d("MovieRepository", "Resolving stream URL for server=$serverName, fileId=$fileId, contentType=$contentType, forceRefresh=$forceRefresh")

        if (fileId.isBlank()) return null

        val cleanFileId = extractCleanStreamtapeId(fileId)

        if (forceRefresh) {
            streamUrlCache.remove(cleanFileId)
            streamUrlCache.remove(fileId)
        } else {
            val cached = streamUrlCache[cleanFileId] ?: streamUrlCache[fileId]
            if (cached != null) {
                val (url, timestamp) = cached
                if (System.currentTimeMillis() - timestamp < 5 * 60 * 1000L && !url.isNullOrBlank()) {
                    Log.d("MovieRepository", "Returning cached stream URL for fileId=$cleanFileId")
                    return url
                } else {
                    streamUrlCache.remove(cleanFileId)
                    streamUrlCache.remove(fileId)
                }
            }
        }

        val stickyCreds = getStreamtapeCredentials(contentType)
        val allServers = listOf(
            Pair(streamtapeLogin, streamtapeKey),
            Pair(server2Login, server2Key),
            Pair(server3Login, server3Key),
            Pair(server4Login, server4Key)
        ).filter { it.first.isNotBlank() && it.second.isNotBlank() }.distinct()

        val credentialsList = mutableListOf<Pair<String, String>>()
        if (stickyCreds.first.isNotBlank() && stickyCreds.second.isNotBlank()) {
            credentialsList.add(stickyCreds)
        }
        for (srv in allServers) {
            if (srv != stickyCreds && !credentialsList.contains(srv)) {
                credentialsList.add(srv)
            }
        }

        for ((login, key) in credentialsList) {
            if (login.isBlank() || key.isBlank()) continue

            try {
                Log.d("StreamtapeApi", "Resolving download URL for cleanFileId=$cleanFileId (login=$login)")
                val ticketResp = streamtapeApi.getDownloadTicket(cleanFileId, login, key)

                if (ticketResp?.status == 200) {
                    val ticket = ticketResp.result?.ticket
                    if (!ticket.isNullOrBlank()) {
                        val waitSeconds = ticketResp.result?.waitTime?.coerceAtLeast(5) ?: 5
                        val waitMs = (waitSeconds * 1000L) + 1000L

                        Log.d("StreamtapeApi", "Waiting $waitMs ms (min 5s) before fetching download link for ticket=$ticket...")
                        delay(waitMs)

                        val dlResp = streamtapeApi.getDownloadLink(cleanFileId, ticket)
                        val rawUrl = dlResp.result?.url
                        if (!rawUrl.isNullOrBlank()) {
                            val finalUrl = if (rawUrl.startsWith("//")) "https:$rawUrl" else rawUrl
                            if (finalUrl.startsWith("http://") || finalUrl.startsWith("https://")) {
                                Log.d("StreamtapeApi", "Successfully resolved final stream URL: $finalUrl")
                                streamUrlCache[cleanFileId] = finalUrl to System.currentTimeMillis()
                                streamUrlCache[fileId] = finalUrl to System.currentTimeMillis()
                                return finalUrl
                            }
                        }
                    }
                } else {
                    Log.w("StreamtapeApi", "Server login=$login status=${ticketResp?.status} (${ticketResp?.msg}) for fileId=$cleanFileId")
                }
            } catch (e: Exception) {
                Log.e("StreamtapeApi", "Error resolving download URL for login=$login: ${e.message}", e)
            }
        }

        return null
    }

    override suspend fun refreshMovieById(movieId: Int): Movie? = withContext(Dispatchers.IO) {
        val syncStartTime = System.currentTimeMillis()
        val existing = movieDao.getMovieById(movieId) ?: return@withContext null

        val existingFileIds = existing.serverLinks.map { it.fileId }.toSet()
        existingFileIds.forEach { streamUrlCache.remove(it) }

        val initialPrimaryLink = existing.serverLinks.firstOrNull()

        coroutineScope {
            val folderScanDeferred = async(Dispatchers.IO) {
                fetchStreamtapeFilesWithStatus()
            }

            val initialLinkResolveDeferred = initialPrimaryLink?.let { link ->
                async(Dispatchers.IO) {
                    withTimeoutOrNull(12_000L) {
                        resolveDownloadUrl(
                            serverName = link.serverName,
                            fileId = link.fileId,
                            contentType = try { ContentType.valueOf(existing.contentType) } catch (_: Exception) { null },
                            forceRefresh = true
                        )
                    }
                }
            }

            val (allFiles, folderScanSucceeded) = folderScanDeferred.await()

            val matchedItems = if (allFiles.isNotEmpty()) {
                allFiles.mapNotNull { triple ->
                    val info = FileNameParser.parseFileName(triple.first)
                    val link = triple.second.copy(
                        season = info.season,
                        episode = info.episode,
                        language = info.language,
                        fileName = triple.first
                    )

                    val stableId = getStableMovieId(info.cleanTitle, info.year, info.isTv, info.isAnime)
                    val isExistingTv = existing.contentType != ContentType.MOVIE.name
                    val isCandidateTv = info.isTv || info.isAnime
                    val matchesTitle = info.cleanTitle.equals(existing.title, ignoreCase = true) && isExistingTv == isCandidateTv

                    if (link.fileId in existingFileIds || stableId == movieId || matchesTitle) {
                        info to link
                    } else {
                        null
                    }
                }
            } else {
                emptyList()
            }

            val existingLinksById = existing.serverLinks.associateBy { it.fileId }
            val existingLinksBySeasonEp = existing.serverLinks
                .filter { it.season != null && it.episode != null }
                .associateBy { (it.season!! to it.episode!!) }

            val hasNameChanged = matchedItems.any { (info, link) ->
                val prev = existingLinksById[link.fileId] ?: return@any false
                val prevParsed = prev.fileName?.let { FileNameParser.parseFileName(it) }
                if (prevParsed != null) {
                    !prevParsed.cleanTitle.equals(info.cleanTitle, ignoreCase = true) ||
                        prevParsed.year != info.year ||
                        prevParsed.isTv != info.isTv ||
                        prevParsed.isAnime != info.isAnime ||
                        prevParsed.season != info.season ||
                        prevParsed.episode != info.episode
                } else {
                    getStableMovieId(info.cleanTitle, info.year, info.isTv, info.isAnime) != movieId &&
                        !existing.title.contains(info.cleanTitle, ignoreCase = true) &&
                        !existing.overview.contains(info.cleanTitle, ignoreCase = true)
                }
            }

            val updatedLinks: List<ServerLink> = if (matchedItems.isNotEmpty()) {
                val freshStreamtapeLinks = matchedItems
                    .map { (_, link) ->
                        val prev = if (hasNameChanged) null else {
                            existingLinksById[link.fileId]
                                ?: if (link.season != null && link.episode != null) {
                                    existingLinksBySeasonEp[link.season to link.episode]
                                } else {
                                    null
                                }
                        }
                        link.copy(
                            thumbnailUri = prev?.thumbnailUri?.ifBlank { null } ?: link.thumbnailUri,
                            episodeTitle = prev?.episodeTitle?.ifBlank { null } ?: link.episodeTitle,
                            overview = prev?.overview?.ifBlank { null } ?: link.overview
                        )
                    }
                    .distinctBy { "${it.serverName}_${it.fileId}" }

                val existingNonStreamtape = existing.serverLinks.filter { !it.serverName.equals("Streamtape", true) }
                (freshStreamtapeLinks + existingNonStreamtape).distinctBy { "${it.serverName}_${it.fileId}" }
            } else {
                existing.serverLinks
            }

            val primaryInfo = matchedItems.firstOrNull()?.first ?: InternalFileInfo(
                cleanTitle = existing.title,
                year = existing.year,
                season = existing.season,
                episode = existing.episode,
                isTv = existing.contentType == ContentType.TV.name,
                isAnime = existing.contentType == ContentType.ANIME.name
            )

            var finalLinks = updatedLinks
            var title = if (hasNameChanged) primaryInfo.cleanTitle.capitalizeWords() else existing.title
            var overview = if (hasNameChanged) "Contenido disponible." else existing.overview
            var posterUrl = if (hasNameChanged) null else existing.posterUrl
            var backdropUrl = if (hasNameChanged) null else existing.backdropUrl
            var rating = if (hasNameChanged) 0.0 else existing.rating
            var genres = if (hasNameChanged) emptyList() else existing.genres
            var trailerUrl = if (hasNameChanged) null else existing.trailerUrl
            var cast = if (hasNameChanged) emptyList() else existing.cast
            var duration = if (hasNameChanged) null else existing.duration
            var releaseDate = if (hasNameChanged) (primaryInfo.year ?: "Desconocido") else existing.releaseDate

            val seasonsNeedingThumbnails = finalLinks
                .filter { it.thumbnailUri.isNullOrBlank() && it.season != null }
                .mapNotNull { it.season }
                .distinct()

            val needsTmdbMetadata = hasNameChanged ||
                posterUrl.isNullOrBlank() ||
                overview == "Cargando metadatos..." ||
                overview == "Contenido disponible."

            if ((primaryInfo.isTv || primaryInfo.isAnime) && tmdbApiKey.isNotBlank() && seasonsNeedingThumbnails.isNotEmpty()) {
                try {
                    val episodeThumbnails = mutableMapOf<Pair<Int, Int>, Triple<String?, String?, String?>>()
                    val tvId = tmdbApi.searchTv(primaryInfo.cleanTitle, primaryInfo.year, "es-MX").results.firstOrNull()?.id
                        ?: tmdbApi.searchTv(primaryInfo.cleanTitle, primaryInfo.year, "en-US").results.firstOrNull()?.id
                        ?: tmdbApi.searchTv(primaryInfo.cleanTitle, null, "es-MX").results.firstOrNull()?.id
                        ?: tmdbApi.searchTv(primaryInfo.cleanTitle, null, "en-US").results.firstOrNull()?.id

                    if (tvId != null) {
                        seasonsNeedingThumbnails.forEach { seasonNum ->
                            try {
                                val seasonDetailEs = try { tmdbApi.getTvSeasonDetails(tvId, seasonNum, "es-MX") } catch (_: Exception) { null }
                                val seasonDetailEn = try { tmdbApi.getTvSeasonDetails(tvId, seasonNum, "en-US") } catch (_: Exception) { null }
                                val episodesEs = seasonDetailEs?.episodes ?: emptyList()
                                val episodesEn = seasonDetailEn?.episodes ?: emptyList()
                                val epEnMap = episodesEn.associateBy { it.episodeNumber }
                                val allEpNumbers = (episodesEs.mapNotNull { it.episodeNumber } + episodesEn.mapNotNull { it.episodeNumber }).distinct()

                                allEpNumbers.forEach { epNum ->
                                    val epEs = episodesEs.find { it.episodeNumber == epNum }
                                    val epEn = epEnMap[epNum]
                                    val stillPath = epEs?.stillPath ?: epEn?.stillPath
                                    val thumb = stillPath?.let { "https://image.tmdb.org/t/p/w300$it" }
                                    val epName = epEs?.name?.takeIf { it.isNotBlank() } ?: epEn?.name?.takeIf { it.isNotBlank() }
                                    val epOverview = epEs?.overview?.takeIf { it.isNotBlank() } ?: epEn?.overview?.takeIf { it.isNotBlank() }
                                    episodeThumbnails[seasonNum to epNum] = Triple(thumb, epName, epOverview)
                                }
                            } catch (_: Exception) {}
                        }
                    }

                    finalLinks = finalLinks.map { link ->
                        val s = link.season ?: 1
                        val e = link.episode ?: 1
                        val thumbInfo = episodeThumbnails[s to e]
                        link.copy(
                            thumbnailUri = link.thumbnailUri?.ifBlank { null } ?: thumbInfo?.first,
                            episodeTitle = link.episodeTitle?.ifBlank { null } ?: thumbInfo?.second,
                            overview = link.overview?.ifBlank { null } ?: thumbInfo?.third
                        )
                    }
                } catch (e: Exception) {
                    Log.w("PrimazoSync", "Error updating episode metadata for movieId=$movieId: ${e.message}")
                }
            }

            if (needsTmdbMetadata && tmdbApiKey.isNotBlank()) {
                try {
                    val maxSeason = finalLinks.mapNotNull { it.season }.maxOrNull()
                    val tmdbLang = LanguageManager.getTmdbLanguageCode(context)
                    val tmdbData = tmdbEnricher.fetchTmdbData(primaryInfo, maxSeason, tmdbLang)
                    if (tmdbData != null) {
                        title = tmdbData.title
                        overview = tmdbData.overview
                        posterUrl = tmdbData.posterUrl ?: posterUrl
                        backdropUrl = tmdbData.backdropUrl ?: backdropUrl
                        rating = tmdbData.rating
                        genres = tmdbData.genres
                        trailerUrl = tmdbData.trailerUrl ?: trailerUrl
                        cast = tmdbData.cast
                        duration = tmdbData.duration ?: duration
                        if (!tmdbData.releaseDate.isNullOrBlank()) releaseDate = tmdbData.releaseDate
                    }
                } catch (e: Exception) {
                    Log.w("PrimazoSync", "Error enriching single movieId=$movieId: ${e.message}")
                }
            }

            finalLinks.forEach { link ->
                if (link.fileId != initialPrimaryLink?.fileId) {
                    streamUrlCache.remove(link.fileId)
                }
            }

            val updatedEntity = existing.copy(
                title = title,
                overview = overview,
                posterUrl = posterUrl,
                backdropUrl = backdropUrl,
                releaseDate = releaseDate,
                rating = rating,
                contentType = when {
                    primaryInfo.isAnime -> ContentType.ANIME.name
                    primaryInfo.isTv -> ContentType.TV.name
                    else -> ContentType.MOVIE.name
                },
                year = primaryInfo.year ?: existing.year,
                serverLinks = finalLinks,
                genres = genres,
                trailerUrl = trailerUrl,
                cast = cast,
                duration = duration,
                lastUpdated = syncStartTime
            )

            movieDao.insertMovies(listOf(updatedEntity))

            val finalPrimaryLink = finalLinks.firstOrNull()
            val resolvedPrimaryUrl: String? = if (finalPrimaryLink == null) {
                initialLinkResolveDeferred?.cancel()
                null
            } else if (finalPrimaryLink.fileId == initialPrimaryLink?.fileId && initialLinkResolveDeferred != null) {
                initialLinkResolveDeferred.await()
            } else {
                initialLinkResolveDeferred?.cancel()
                withTimeoutOrNull(12_000L) {
                    resolveDownloadUrl(
                        serverName = finalPrimaryLink.serverName,
                        fileId = finalPrimaryLink.fileId,
                        contentType = try { ContentType.valueOf(existing.contentType) } catch (_: Exception) { null },
                        forceRefresh = true
                    )
                }
            }

            val didRefreshSucceed = folderScanSucceeded || !resolvedPrimaryUrl.isNullOrBlank()
            if (didRefreshSucceed) {
                _isServerOnline.value = true
                return@coroutineScope updatedEntity.toDomain()
            } else {
                throw IllegalStateException("No se pudo conectar con el servidor para actualizar el enlace")
            }
        }
    }

    override suspend fun refreshContent() {
        withContext(Dispatchers.IO) {
            refreshMutex.withLock {
                val syncStartTime = System.currentTimeMillis()
                try {
                val remoteData = fetchRemoteUserData()
                
                val allFiles = try {
                    val list = getStreamtapeFilesSafe()
                    _isServerOnline.value = list.isNotEmpty()
                    list
                } catch (e: Exception) {
                    Log.e("PrimazoSync", "Streamtape server warning/offline: ${e.message}")
                    val hasLocalMovies = movieDao.getAllMoviesSync().isNotEmpty()
                    _isServerOnline.value = hasLocalMovies || _isServerOnline.value
                    emptyList()
                }

                if (allFiles.isEmpty()) {
                    return@withContext
                }

                val existingMoviesForLookup = movieDao.getAllMoviesSync()
                val existingByIdMap = existingMoviesForLookup.associateBy { it.id }
                val fileIdToMovieAndLinkMap = mutableMapOf<String, Pair<MovieEntity, ServerLink>>()
                existingMoviesForLookup.forEach { movie ->
                    movie.serverLinks.forEach { link ->
                        fileIdToMovieAndLinkMap[link.fileId] = movie to link
                    }
                }

                data class ResolvedSyncItem(
                    val info: InternalFileInfo,
                    val link: ServerLink,
                    val movieId: Int,
                    val isRenamed: Boolean
                )

                val resolvedItems = allFiles.map { triple ->
                    val info = FileNameParser.parseFileName(triple.first)
                    val link = triple.second.copy(
                        season = info.season,
                        episode = info.episode,
                        language = info.language,
                        fileName = triple.first
                    )

                    val stableId = getStableMovieId(info.cleanTitle, info.year, info.isTv, info.isAnime)
                    val prevMatch = fileIdToMovieAndLinkMap[link.fileId]
                    val prevMovie = prevMatch?.first
                    val prevLink = prevMatch?.second
                    val prevParsed = prevLink?.fileName?.let { FileNameParser.parseFileName(it) }

                    val isRenamed = prevMatch != null && (
                        if (prevParsed != null) {
                            !prevParsed.cleanTitle.equals(info.cleanTitle, ignoreCase = true) ||
                                prevParsed.year != info.year ||
                                prevParsed.isTv != info.isTv ||
                                prevParsed.isAnime != info.isAnime ||
                                prevParsed.season != info.season ||
                                prevParsed.episode != info.episode
                        } else {
                            stableId != prevMovie?.id &&
                                !prevMovie!!.title.contains(info.cleanTitle, ignoreCase = true) &&
                                !prevMovie.overview.contains(info.cleanTitle, ignoreCase = true)
                        }
                    )

                    val id = if (isRenamed || prevMovie == null) stableId else prevMovie.id
                    ResolvedSyncItem(info, link, id, isRenamed)
                }

                val grouped = resolvedItems.groupBy { it.movieId }

                val activeMovieIds = mutableSetOf<Int>()

                // Carga Atómica en 1 solo paso: Procesamiento paralelo en memoria con TMDB y caché antes de guardar en DB
                val deferredMovies = grouped.values.map { items ->
                    async(Dispatchers.IO) {
                        val primaryInfo = items.first().info
                        val hasRenamedFile = items.any { it.isRenamed }
                        val allLinks = items.map { it.link }.distinctBy { "${it.serverName}_${it.fileId}" }
                        val id = items.first().movieId
                        activeMovieIds.add(id)

                        val existing = existingByIdMap[id]
                        val existingLinksByFileId = existing?.serverLinks?.associateBy { it.fileId } ?: emptyMap()
                        val existingNonStreamtape = existing?.serverLinks?.filter { !it.serverName.equals("Streamtape", true) } ?: emptyList()
                        val mergedLinks = (allLinks.map { newLink ->
                            val prevLink = if (hasRenamedFile) null else existingLinksByFileId[newLink.fileId]
                            newLink.copy(
                                thumbnailUri = prevLink?.thumbnailUri?.ifBlank { null } ?: newLink.thumbnailUri,
                                episodeTitle = prevLink?.episodeTitle?.ifBlank { null } ?: newLink.episodeTitle,
                                overview = prevLink?.overview?.ifBlank { null } ?: newLink.overview
                            )
                        } + existingNonStreamtape).distinctBy { "${it.serverName}_${it.fileId}" }

                        val isLiked = if (remoteData != null) remoteData.liked.contains(id) else existing?.isLiked ?: false
                        val isSaved = if (remoteData != null) remoteData.saved.contains(id) else existing?.isSaved ?: false
                        val isWatchLater = if (remoteData != null) remoteData.watchLater.contains(id) else existing?.isWatchLater ?: false
                        val isFinished = if (remoteData != null) remoteData.finished.contains(id) else existing?.isFinished ?: false
                        
                        val remoteProgress = remoteData?.watching?.get(id)
                        val isWatching = remoteProgress != null || (existing?.isWatching ?: false)
                        val lastPos = remoteProgress?.position ?: existing?.lastPosition ?: 0L
                        val totalDur = remoteProgress?.duration ?: existing?.totalDuration ?: 0L
                        val timestamp = remoteProgress?.timestamp ?: existing?.timestamp ?: System.currentTimeMillis()

                        var title = if (hasRenamedFile) primaryInfo.cleanTitle.capitalizeWords() else (existing?.title ?: primaryInfo.cleanTitle.capitalizeWords())
                        var overview = if (hasRenamedFile) "Contenido disponible." else (existing?.overview ?: "Contenido disponible.")
                        var posterUrl = if (hasRenamedFile) null else existing?.posterUrl
                        var backdropUrl = if (hasRenamedFile) null else existing?.backdropUrl
                        var releaseDate = if (hasRenamedFile) (primaryInfo.year ?: "Desconocido") else (existing?.releaseDate ?: primaryInfo.year ?: "Desconocido")
                        var rating = if (hasRenamedFile) 0.0 else (existing?.rating ?: 0.0)
                        var genres = if (hasRenamedFile) emptyList() else (existing?.genres ?: emptyList())
                        var trailerUrl = if (hasRenamedFile) null else existing?.trailerUrl
                        var cast = if (hasRenamedFile) emptyList() else (existing?.cast ?: emptyList())
                        var duration = if (hasRenamedFile) null else existing?.duration
                        var finalLinks = mergedLinks

                        val isCompleteInCache = !hasRenamedFile &&
                            existing != null &&
                            !posterUrl.isNullOrBlank() &&
                            overview != "Cargando metadatos..." &&
                            overview != "Contenido disponible." &&
                            !(primaryInfo.isTv && finalLinks.any { it.thumbnailUri.isNullOrBlank() })

                        if (!isCompleteInCache) {
                            parallelSemaphore.withPermit {
                                try {
                                    val seasons = finalLinks.mapNotNull { it.season }.distinct()
                                    val episodeThumbnails = mutableMapOf<Pair<Int, Int>, Triple<String?, String?, String?>>()

                                    if ((primaryInfo.isTv || primaryInfo.isAnime) && tmdbApiKey.isNotBlank() && seasons.isNotEmpty()) {
                                        try {
                                            val tvId = tmdbApi.searchTv(primaryInfo.cleanTitle, primaryInfo.year, "es-MX").results.firstOrNull()?.id
                                                ?: tmdbApi.searchTv(primaryInfo.cleanTitle, primaryInfo.year, "en-US").results.firstOrNull()?.id
                                                ?: tmdbApi.searchTv(primaryInfo.cleanTitle, primaryInfo.year, "ja-JP").results.firstOrNull()?.id
                                                ?: tmdbApi.searchTv(primaryInfo.cleanTitle, null, "es-MX").results.firstOrNull()?.id
                                                ?: tmdbApi.searchTv(primaryInfo.cleanTitle, null, "en-US").results.firstOrNull()?.id

                                            if (tvId != null) {
                                                seasons.forEach { seasonNum ->
                                                    try {
                                                        val seasonDetailEs = try { tmdbApi.getTvSeasonDetails(tvId, seasonNum, "es-MX") } catch (_: Exception) { null }
                                                        val seasonDetailEn = try { tmdbApi.getTvSeasonDetails(tvId, seasonNum, "en-US") } catch (_: Exception) { null }

                                                        val episodesEs = seasonDetailEs?.episodes ?: emptyList()
                                                        val episodesEn = seasonDetailEn?.episodes ?: emptyList()
                                                        val epEnMap = episodesEn.associateBy { it.episodeNumber }

                                                        val allEpNumbers = (episodesEs.mapNotNull { it.episodeNumber } + episodesEn.mapNotNull { it.episodeNumber }).distinct()

                                                        allEpNumbers.forEach { epNum ->
                                                            val epEs = episodesEs.find { it.episodeNumber == epNum }
                                                            val epEn = epEnMap[epNum]

                                                            val stillPath = epEs?.stillPath ?: epEn?.stillPath
                                                            val thumb = stillPath?.let { "https://image.tmdb.org/t/p/w300$it" }
                                                            val epName = epEs?.name?.takeIf { it.isNotBlank() } ?: epEn?.name?.takeIf { it.isNotBlank() }
                                                            val epOverview = epEs?.overview?.takeIf { it.isNotBlank() } ?: epEn?.overview?.takeIf { it.isNotBlank() }

                                                            episodeThumbnails[seasonNum to epNum] = Triple(thumb, epName, epOverview)
                                                        }
                                                    } catch (_: Exception) {}
                                                }
                                            }
                                        } catch (_: Exception) {}
                                    }

                                    finalLinks = finalLinks.map { link ->
                                        val s = link.season ?: 1
                                        val e = link.episode ?: 1
                                        val thumbInfo = episodeThumbnails[s to e]
                                        val epThumb = thumbInfo?.first ?: link.thumbnailUri?.takeIf { !it.isBlank() }
                                        val epTitle = thumbInfo?.second ?: link.episodeTitle
                                        val epOverview = thumbInfo?.third ?: link.overview?.takeIf { !it.isBlank() }

                                        link.copy(
                                            thumbnailUri = epThumb,
                                            episodeTitle = epTitle,
                                            overview = epOverview
                                        )
                                    }

                                    val maxSeason = finalLinks.mapNotNull { it.season }.maxOrNull()
                                    val tmdbLang = LanguageManager.getTmdbLanguageCode(context)
                                    val tmdbData = tmdbEnricher.fetchTmdbData(primaryInfo, maxSeason, tmdbLang)

                                    if (tmdbData != null) {
                                        title = tmdbData.title
                                        overview = tmdbData.overview
                                        posterUrl = tmdbData.posterUrl ?: posterUrl
                                        backdropUrl = tmdbData.backdropUrl ?: backdropUrl
                                        rating = tmdbData.rating
                                        genres = tmdbData.genres
                                        trailerUrl = tmdbData.trailerUrl ?: trailerUrl
                                        cast = tmdbData.cast
                                        duration = tmdbData.duration ?: duration
                                        if (!tmdbData.releaseDate.isNullOrBlank()) releaseDate = tmdbData.releaseDate
                                    }
                                    Unit
                                } catch (e: Exception) {
                                    Log.e("PrimazoSync", "Error enriqueciendo ${primaryInfo.cleanTitle}: ${e.message}")
                                }
                            }
                        }

                        MovieEntity(
                            id = id,
                            title = title,
                            overview = overview,
                            posterUrl = posterUrl,
                            backdropUrl = backdropUrl,
                            releaseDate = releaseDate,
                            rating = rating,
                            serverLinks = finalLinks,
                            contentType = when {
                                primaryInfo.isAnime -> ContentType.ANIME.name
                                primaryInfo.isTv -> ContentType.TV.name
                                else -> ContentType.MOVIE.name
                            },
                            genres = genres,
                            year = primaryInfo.year,
                            trailerUrl = trailerUrl,
                            cast = cast,
                            season = primaryInfo.season,
                            episode = primaryInfo.episode,
                            duration = duration,
                            isLiked = isLiked,
                            isSaved = isSaved,
                            isWatchLater = isWatchLater,
                            isWatching = isWatching,
                            isFinished = isFinished,
                            lastPosition = lastPos,
                            totalDuration = totalDur,
                            timestamp = timestamp,
                            lastUpdated = syncStartTime
                        )
                    }
                }

                val results = deferredMovies.awaitAll()
                
                if (results.isNotEmpty()) {
                    // Inserción única y atómica para contenido activo
                    movieDao.insertMovies(results)

                    // Si el servidor está ONLINE y devolvió archivos, cualquier contenido previo de Streamtape
                    // que ya no exista en activeMovieIds significa que el admin lo eliminó del servidor.
                    val existingEntities = movieDao.getAllMoviesSync()
                    val deletedByAdminEntities = existingEntities.filter { existing ->
                        !activeMovieIds.contains(existing.id) &&
                        existing.serverLinks.all { it.serverName.equals("Streamtape", ignoreCase = true) }
                    }

                    if (deletedByAdminEntities.isNotEmpty()) {
                        Log.d("PrimazoSync", "Eliminando ${deletedByAdminEntities.size} contenidos eliminados por el administrador del servidor")
                        movieDao.deleteMovies(deletedByAdminEntities)
                    }
                }
                Unit
            } catch (e: Exception) {
                Log.e("PrimazoSync", "Error en actualización: ${e.message}")
            }
            }
        }
    }

    private suspend fun fetchStreamtapeFilesSafe(): List<Triple<String, ServerLink, String>> {
        return fetchStreamtapeFilesWithStatus().first
    }

    private suspend fun fetchStreamtapeFilesWithStatus(): Pair<List<Triple<String, ServerLink, String>>, Boolean> = coroutineScope {
        val videoExtensions = listOf(".mp4", ".mkv", ".avi", ".mov", ".wmv", ".flv", ".webm", ".m3u8")
        val allResults = mutableListOf<Triple<String, ServerLink, String>>()
        var rootSucceeded = false

        val allServers = listOf(
            Pair(streamtapeLogin, streamtapeKey),
            Pair(server2Login, server2Key),
            Pair(server3Login, server3Key),
            Pair(server4Login, server4Key)
        ).filter { it.first.isNotBlank() && it.second.isNotBlank() }.distinct()

        val uid = firebaseAuth.currentUser?.uid ?: localUserStorage.guestUsername ?: "default_session"
        val stickyIndex = Math.abs(uid.hashCode()) % allServers.size

        val servers = mutableListOf<Pair<String, String>>()
        if (allServers.isNotEmpty()) {
            servers.add(allServers[stickyIndex])
            for (i in allServers.indices) {
                if (i != stickyIndex) servers.add(allServers[i])
            }
        }

        for ((login, key) in servers) {
            if (login.isBlank() || key.isBlank()) continue

            val serverResults = mutableListOf<Triple<String, ServerLink, String>>()

            suspend fun traverseFolder(folderId: String?, parentName: String?, forcedCategory: String?, currentShowName: String? = null): List<Triple<String, ServerLink, String>> {
                val list = mutableListOf<Triple<String, ServerLink, String>>()
                try {
                    val response = withTimeoutOrNull(10_000L) {
                        streamtapeApi.listFolder(login, key, folderId)
                    } ?: return list

                    val res = response.result ?: return list
                    if (folderId == null && response.status == 200) {
                        rootSucceeded = true
                    }

                    val isSeasonFolder = parentName != null && parentName.lowercase().matches(Regex("(?i)^(s\\d{1,2}|season\\s*\\d{1,2}|temp\\s*\\d{1,2}|temporada\\s*\\d{1,2})$"))
                    val isRootCategoryFolder = parentName != null && (parentName.equals("peliculas", true) || parentName.equals("series", true) || parentName.equals("anime", true))

                    val effectiveShowName = when {
                        isSeasonFolder -> currentShowName
                        !isRootCategoryFolder && parentName != null -> parentName
                        else -> currentShowName
                    }

                    res.files?.forEach { file ->
                        val fileName = file.name.lowercase()
                        if (videoExtensions.any { fileName.endsWith(it) }) {
                            val name = if (!effectiveShowName.isNullOrBlank() && !file.name.lowercase().contains(effectiveShowName.lowercase())) {
                                "$effectiveShowName ${file.name}"
                            } else {
                                file.name
                            }
                            val parsed = FileNameParser.parseFileName(name)
                            val catTag = forcedCategory ?: when {
                                parsed.isAnime -> "ANIME"
                                parsed.isTv -> "TV"
                                else -> "MOVIE"
                            }
                            list.add(Triple(name, ServerLink("Streamtape", file.linkid, "HD", season = parsed.season, episode = parsed.episode, language = parsed.language, fileName = name), catTag))
                        }
                    }

                    res.folders?.filter { folder ->
                        val folderName = folder.name.lowercase()
                        !folderName.contains("thumbnail") && !folderName.startsWith(".")
                    }?.map { folder ->
                        async(Dispatchers.IO) {
                            val folderLower = folder.name.lowercase()
                            val subCategory = when {
                                forcedCategory != null -> forcedCategory
                                folderLower.contains("pelicula") || folderLower.contains("movie") || folderLower.contains("cine") -> "MOVIE"
                                folderLower.contains("serie") || folderLower.contains("tv") || folderLower.contains("show") || folderLower.contains("temporada") -> "TV"
                                folderLower.contains("anime") -> "ANIME"
                                else -> null
                            }
                            traverseFolder(folder.id, folder.name, subCategory, effectiveShowName)
                        }
                    }?.awaitAll()?.forEach { subList ->
                        list.addAll(subList)
                    }
                } catch (e: Exception) {
                    Log.e("StreamtapeApi", "Error traversing folder id=$folderId for login=$login: ${e.message}")
                }
                return list
            }

            val catList = traverseFolder(null, null, null, null)
            serverResults.addAll(catList)

            if (serverResults.isNotEmpty()) {
                allResults.addAll(serverResults)
                Log.d("StreamtapeApi", "Server $login (Sticky/Active) scan successful -> Found ${serverResults.size} files")
                break // Stop fallback loop once a populated server is found!
            } else {
                Log.d("StreamtapeApi", "Server $login returned 0 files, trying next server fallback...")
            }
        }

        if (allResults.isEmpty() && streamtapeLogin.isNotBlank() && streamtapeKey.isNotBlank()) {
            try {
                suspend fun traverseFolderDefault(folderId: String?, parentName: String?, forcedCategory: String?): List<Triple<String, ServerLink, String>> {
                    val list = mutableListOf<Triple<String, ServerLink, String>>()
                    val response = withTimeoutOrNull(7_000L) {
                        streamtapeApi.listFolder(streamtapeLogin, streamtapeKey, folderId)
                    } ?: return@traverseFolderDefault list

                    val res = response.result ?: return@traverseFolderDefault list
                    if (folderId == null) {
                        rootSucceeded = true
                    }
                    res.files?.forEach { file ->
                        val fileName = file.name.lowercase()
                        if (videoExtensions.any { fileName.endsWith(it) }) {
                            val name = if (parentName != null && file.name.length < 10) "$parentName ${file.name}" else file.name
                            val parsed = FileNameParser.parseFileName(name)
                            val catTag = forcedCategory ?: when {
                                parsed.isAnime -> "ANIME"
                                parsed.isTv -> "TV"
                                else -> "MOVIE"
                            }
                            list.add(Triple(name, ServerLink("Streamtape", file.linkid, "HD", season = parsed.season, episode = parsed.episode, language = parsed.language, fileName = name), catTag))
                        }
                    }
                    res.folders?.filter { !it.name.lowercase().contains("thumbnail") && !it.name.lowercase().startsWith(".") }?.forEach { folder ->
                        val folderLower = folder.name.lowercase()
                        val subCategory = when {
                            forcedCategory != null -> forcedCategory
                            folderLower.contains("pelicula") || folderLower.contains("movie") || folderLower.contains("cine") -> "MOVIE"
                            folderLower.contains("serie") || folderLower.contains("tv") || folderLower.contains("show") || folderLower.contains("temporada") -> "TV"
                            folderLower.contains("anime") -> "ANIME"
                            else -> null
                        }
                        list.addAll(traverseFolderDefault(folder.id, folder.name, subCategory))
                    }
                    return list
                }
                allResults.addAll(traverseFolderDefault(null, null, null))
            } catch (e: Exception) {
                Log.e("StreamtapeApi", "Error traversing default folder: ${e.message}")
            }
        }

        Log.d("StreamtapeApi", "Total Streamtape files found across category accounts (Parallel): ${allResults.size}, rootSucceeded=$rootSucceeded")
        allResults to rootSucceeded
    }

    private suspend fun fetchRemoteUserData(): RemoteUserData? {
        return null
    }

    private suspend fun getStreamtapeFilesSafe(): List<Triple<String, ServerLink, String>> {
        return fetchStreamtapeFilesSafe()
    }

    override fun searchMovies(query: String): Flow<List<Movie>> = movieDao.searchMovies(query).map { entities ->
        entities.map { it.toDomain() }
    }

    override fun getLikedContent(): Flow<List<Movie>> = movieDao.getAllMovies().map { list ->
        list.filter { it.isLiked }.map { it.toDomain() }
    }

    override fun getWatchLaterContent(): Flow<List<Movie>> = movieDao.getAllMovies().map { list ->
        list.filter { it.isWatchLater }.map { it.toDomain() }
    }

    override fun getWatchingContent(): Flow<List<Movie>> = movieDao.getAllMovies().map { list ->
        list.filter { it.isWatching }.sortedByDescending { it.timestamp }.map { it.toDomain() }
    }

    override fun getSavedContent(): Flow<List<Movie>> = movieDao.getAllMovies().map { list ->
        list.filter { it.isSaved }.map { it.toDomain() }
    }

    override fun getFinishedContent(): Flow<List<Movie>> = movieDao.getAllMovies().map { list ->
        list.filter { it.isFinished }.map { it.toDomain() }
    }

    override suspend fun toggleLike(movieId: Int) {
        val m = movieDao.getMovieById(movieId) ?: return
        val newValue = !m.isLiked
        movieDao.updateLiked(movieId, newValue)
        localUserStorage.toggleFavorite(movieId)
    }

    override suspend fun toggleWatchLater(movieId: Int) {
        val m = movieDao.getMovieById(movieId) ?: return
        val newValue = !m.isWatchLater
        movieDao.updateWatchLater(movieId, newValue)
    }

    override suspend fun toggleSave(movieId: Int) {
        val m = movieDao.getMovieById(movieId) ?: return
        val newValue = !m.isSaved
        movieDao.updateSaved(movieId, newValue)
    }

    override suspend fun toggleFinished(movieId: Int) {
        val m = movieDao.getMovieById(movieId) ?: return
        val newValue = !m.isFinished
        movieDao.updateFinished(movieId, newValue)
    }

    override suspend fun addToWatching(movieId: Int) {
        val timestamp = System.currentTimeMillis()
        movieDao.updateWatching(movieId, true, timestamp)
    }

    override suspend fun updatePlaybackProgress(movieId: Int, position: Long, duration: Long) {
        movieDao.updatePlaybackProgress(movieId, position, duration)
        
        val now = System.currentTimeMillis()
        val lastUpdate = lastProgressUpdate[movieId] ?: 0L
        
        // Optimización de escritura: Guardado de progreso cada 30s en SharedPreferences para cuidar memorias de TV Box
        if (now - lastUpdate >= 30000L) {
            localUserStorage.updateWatchProgress(movieId, null, position, duration)
            lastProgressUpdate[movieId] = now
        }

        if (duration > 0 && position.toDouble() / duration.toDouble() > 0.95) {
            val m = movieDao.getMovieById(movieId)
            if (m != null && !m.isFinished) {
                toggleFinished(movieId)
            }
            com.cfilm.app.data.util.VideoCacheManager.clearVideoCache(context)
        }
    }

    override suspend fun clearWatchingHistory() {}

    override suspend fun clearCache() {
        movieDao.clearAllMovies()
        com.cfilm.app.data.util.VideoCacheManager.clearVideoCache(context)
    }

    override fun isMovieLiked(movieId: Int): Flow<Boolean> = movieDao.getAllMovies().map { list ->
        list.any { it.id == movieId && it.isLiked }
    }

    override fun isMovieSaved(movieId: Int): Flow<Boolean> = movieDao.getAllMovies().map { list ->
        list.any { it.id == movieId && it.isSaved }
    }

    override fun isMovieInWatchLater(movieId: Int): Flow<Boolean> = movieDao.getAllMovies().map { list ->
        list.any { it.id == movieId && it.isWatchLater }
    }

    override fun isMovieFinished(movieId: Int): Flow<Boolean> = movieDao.getAllMovies().map { list ->
        list.any { it.id == movieId && it.isFinished }
    }

    override fun getSearchHistory(): Flow<List<String>> = searchHistoryDao.getSearchHistory()

    override suspend fun addSearchQuery(query: String) {
        searchHistoryDao.insertSearch(SearchHistoryEntity(query))
    }

    override suspend fun clearSearchHistory() {
        searchHistoryDao.clearHistory()
    }

    override suspend fun reportBrokenLink(movieId: Int, serverName: String, fileId: String) {
        if (!reportedFiles.add(fileId)) return

        try {
            val uid = firebaseAuth.currentUser?.uid ?: return
            val report = mapOf(
                "movieId" to movieId,
                "server" to serverName,
                "fileId" to fileId,
                "timestamp" to System.currentTimeMillis(),
                "userId" to uid
            )
            firestore.collection("reports").add(report).await()
            com.cfilm.app.ui.utils.AdminNotificationHelper.sendAdminPush("Enlace Roto (ID: $movieId)", "Servidor: $serverName | FileId: $fileId")
        } catch (e: Exception) {
            Log.w("MovieRepository", "Firestore sync error in reportBrokenLink: ${e.message}")
        }
    }

    override fun getUser(): Flow<User?> = combine(_currentUser.asStateFlow(), _avatarOverride.asStateFlow()) { user, override ->
        val guestName = localUserStorage.guestUsername ?: "Invitado"
        val baseUser = user ?: if (isGuestMode()) User(username = guestName, isLoggedIn = true) else User(username = "Usuario", isLoggedIn = false)
        if (override != null) {
            baseUser.copy(profilePictureUri = override)
        } else {
            baseUser
        }
    }

    override fun isGuestMode(): Boolean {
        val prefs = context.getSharedPreferences("app_prefs", Context.MODE_PRIVATE)
        return prefs.getBoolean("is_guest_mode", false) || firebaseAuth.currentUser?.isAnonymous == true
    }

    override fun continueAsGuest(username: String) {
        val prefs = context.getSharedPreferences("app_prefs", Context.MODE_PRIVATE)
        prefs.edit().putBoolean("is_guest_mode", true).apply()
        val cleanName = username.trim().ifBlank { "Invitado" }
        localUserStorage.guestUsername = cleanName
        _currentUser.value = User(username = cleanName, isLoggedIn = true)
        if (firebaseAuth.currentUser == null) {
            firebaseAuth.signInAnonymously().addOnFailureListener {
                Log.w("MovieRepository", "Anonymous auth failed: ${it.message}")
            }
        }
    }

    override suspend fun loginAnonymously(): Boolean {
        try {
            firebaseAuth.signInAnonymously().await()
        } catch (e: Exception) {
            Log.w("MovieRepository", "Firebase anonymous auth warning (falling back to local guest mode): ${e.message}")
        }
        localUserStorage.isGuestMode = true
        _currentUser.value = User(username = "Invitado", email = "", isLoggedIn = true)
        return true
    }

    override suspend fun register(username: String, email: String, password: String) {
        val result = firebaseAuth.createUserWithEmailAndPassword(email, password).await()
        val firebaseUser = result.user ?: throw Exception("Error al crear usuario")
        
        _currentUser.value = User(username, email, null, true)
        
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val profileUpdates = UserProfileChangeRequest.Builder()
                    .setDisplayName(username)
                    .build()
                firebaseUser.updateProfile(profileUpdates).await()
                
                val userData = mapOf(
                    "username" to username,
                    "email" to email,
                    "createdAt" to System.currentTimeMillis(),
                    "liked" to emptyList<Int>(),
                    "saved" to emptyList<Int>(),
                    "watchLater" to emptyList<Int>(),
                    "finished" to emptyList<Int>(),
                    "watching" to emptyMap<String, Any>()
                )
                firestore.collection("users").document(firebaseUser.uid).set(userData).await()
            } catch (e: Exception) {
                Log.e("AuthBackground", "Error en tareas secundarias de registro: ${e.message}")
            }
        }
    }

    override suspend fun login(email: String, password: String): Boolean {
        return try {
            firebaseAuth.signInWithEmailAndPassword(email, password).await()
            true
        } catch (_: Exception) {
            false
        }
    }

    override suspend fun sendPasswordResetEmail(email: String): Pair<Boolean, String> {
        val cleanEmail = email.trim()
        if (cleanEmail.isBlank()) {
            return Pair(false, "Escribe tu correo para restablecer la contraseña.")
        }
        return try {
            Log.d("MovieRepository", "Enviando correo de restablecimiento a: '$cleanEmail'")
            withTimeout(15000L) {
                firebaseAuth.sendPasswordResetEmail(cleanEmail).await()
            }
            Log.d("MovieRepository", "Correo de restablecimiento enviado con éxito a: '$cleanEmail'")
            Pair(true, "Se ha enviado un correo a $cleanEmail para restablecer tu contraseña. Revisa tu bandeja de entrada o Spam.")
        } catch (e: TimeoutCancellationException) {
            Log.e("MovieRepository", "Tiempo de espera agotado al enviar correo de recuperación a: '$cleanEmail'")
            Pair(false, "El servidor tardó demasiado en responder. Verifica tu conexión e inténtalo de nuevo.")
        } catch (e: com.google.firebase.auth.FirebaseAuthInvalidUserException) {
            Log.e("MovieRepository", "Usuario no encontrado en Firebase: ${e.message}")
            Pair(false, "El correo $cleanEmail no está registrado.")
        } catch (e: com.google.firebase.auth.FirebaseAuthInvalidCredentialsException) {
            Log.e("MovieRepository", "Formato de correo inválido: ${e.message}")
            Pair(false, "El correo ingresado no es válido.")
        } catch (e: com.google.firebase.FirebaseNetworkException) {
            Log.e("MovieRepository", "Error de red al conectar con Firebase: ${e.message}")
            Pair(false, "Error de red. Verifica tu conexión a internet.")
        } catch (e: Exception) {
            Log.e("MovieRepository", "Error enviando correo de recuperación: ${e.message}", e)
            val msg = e.localizedMessage ?: "Error al enviar el correo de recuperación."
            Pair(false, msg)
        }
    }

    override suspend fun logout() {
        val prefs = context.getSharedPreferences("app_prefs", Context.MODE_PRIVATE)
        prefs.edit().putBoolean("is_guest_mode", false).apply()
        firebaseAuth.signOut()
        _currentUser.value = null
        _avatarOverride.value = null
    }

    override suspend fun updateAvatar(uri: String) {
        _avatarOverride.value = uri

        try {
            val firebaseUser = firebaseAuth.currentUser
            if (firebaseUser != null) {
                val profileUpdates = UserProfileChangeRequest.Builder()
                    .setPhotoUri(uri.toUri())
                    .build()
                firebaseUser.updateProfile(profileUpdates).await()
                
                firestore.collection("users").document(firebaseUser.uid)
                    .update("profilePictureUri", uri).await()
            }
        } catch (e: Exception) {
            Log.e("MovieRepository", "Error actualizando avatar: ${e.message}")
        }
    }

    private fun MovieEntity.toDomain() = Movie(
        id = id,
        title = title,
        overview = overview,
        posterUrl = posterUrl,
        backdropUrl = backdropUrl,
        releaseDate = releaseDate,
        rating = rating,
        serverLinks = serverLinks,
        contentType = ContentType.valueOf(contentType),
        genres = genres,
        trailerUrl = trailerUrl,
        cast = cast,
        year = year,
        season = season,
        episode = episode,
        duration = duration,
        lastPosition = lastPosition,
        totalDuration = totalDuration,
        isLiked = isLiked,
        isWatchLater = isWatchLater,
        isWatching = isWatching,
        isSaved = isSaved,
        isFinished = isFinished
    )

    private fun String.capitalizeWords() = split(" ").joinToString(" ") { it.replaceFirstChar { c -> c.uppercase() } }

    private fun getStableMovieId(cleanTitle: String, year: String?, isTv: Boolean, isAnime: Boolean): Int {
        val titleLower = cleanTitle.lowercase()
            .replace(Regex("[-–—:]"), " ")
            .replace(Regex("\\b(season|s\\d+|hen|part|cour|arc|ova|special|movie|uncut|season\\s*\\d+|temporada\\s*\\d+|capitulo\\s*\\d+|ep\\s*\\d+|vol\\s*\\d+|santen|sensou)\\b.*"), "")
            .replace(Regex("[^a-z0-9]"), " ")
            .trim()
        val words = titleLower.split(Regex("\\s+")).filter { it.isNotBlank() }
        val stableKey = if (isTv || isAnime) {
            val baseKey = words.take(3).joinToString(" ").ifBlank { titleLower }
            "tv|$baseKey"
        } else {
            val baseKey = words.joinToString(" ").ifBlank { titleLower }
            "movie|$baseKey|${year ?: "unknown"}"
        }
        return stableKey.hashCode()
    }
}
