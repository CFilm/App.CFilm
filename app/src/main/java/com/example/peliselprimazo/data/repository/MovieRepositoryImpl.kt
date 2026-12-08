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
import kotlinx.coroutines.sync.Semaphore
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
    private val streamtapeLoginMovies = BuildConfig.STREAMTAPE_LOGIN_MOVIES
    private val streamtapeKeyMovies = BuildConfig.STREAMTAPE_KEY_MOVIES
    private val streamtapeLoginSeries = BuildConfig.STREAMTAPE_LOGIN_SERIES
    private val streamtapeKeySeries = BuildConfig.STREAMTAPE_KEY_SERIES
    private val streamtapeLoginAnime = BuildConfig.STREAMTAPE_LOGIN_ANIME
    private val streamtapeKeyAnime = BuildConfig.STREAMTAPE_KEY_ANIME
    private val tmdbApiKey = BuildConfig.TMDB_API_KEY

    private fun getStreamtapeCredentials(contentType: ContentType?): Pair<String, String> {
        return when (contentType) {
            ContentType.MOVIE -> {
                val login = if (streamtapeLoginMovies.isBlank()) streamtapeLogin else streamtapeLoginMovies
                val key = if (streamtapeKeyMovies.isBlank()) streamtapeKey else streamtapeKeyMovies
                Pair(login, key)
            }
            ContentType.TV -> {
                val login = if (streamtapeLoginSeries.isBlank()) streamtapeLogin else streamtapeLoginSeries
                val key = if (streamtapeKeySeries.isBlank()) streamtapeKey else streamtapeKeySeries
                Pair(login, key)
            }
            ContentType.ANIME -> {
                val login = if (streamtapeLoginAnime.isBlank()) streamtapeLogin else streamtapeLoginAnime
                val key = if (streamtapeKeyAnime.isBlank()) streamtapeKey else streamtapeKeyAnime
                Pair(login, key)
            }
            null -> Pair(streamtapeLogin, streamtapeKey)
        }
    }

    private val parallelSemaphore = Semaphore(50)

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
        return movieDao.getMovieById(id)?.toDomain()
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

    private suspend fun resolveDownloadUrl(
        serverName: String,
        fileId: String,
        contentType: ContentType?,
        forceRefresh: Boolean
    ): String? {
        Log.d("MovieRepository", "Resolving stream URL for server=$serverName, fileId=$fileId, contentType=$contentType, forceRefresh=$forceRefresh")

        if (fileId.startsWith("http://", ignoreCase = true) || fileId.startsWith("https://", ignoreCase = true)) {
            return fileId
        }

        if (forceRefresh) {
            streamUrlCache.remove(fileId)
        } else {
            val cached = streamUrlCache[fileId]
            if (cached != null) {
                val (url, timestamp) = cached
                if (System.currentTimeMillis() - timestamp < 5 * 60 * 1000L && !url.isNullOrBlank()) {
                    Log.d("MovieRepository", "Returning cached stream URL for fileId=$fileId")
                    return url
                } else {
                    streamUrlCache.remove(fileId)
                }
            }
        }

        val (login, key) = getStreamtapeCredentials(contentType)

        if (serverName.contains("Streamtape", ignoreCase = true) || login.isNotBlank()) {
            if (login.isBlank() || key.isBlank()) {
                Log.e("StreamtapeApi", "Streamtape credentials missing for category $contentType")
                return null
            }

            var attempt = 0
            while (attempt < 4) {
                attempt++
                try {
                    Log.d("StreamtapeApi", "Resolving download URL for fileId=$fileId (attempt $attempt/4, category=$contentType)")
                    val ticketResp = streamtapeApi.getDownloadTicket(fileId, login, key)
                    Log.d("StreamtapeApi", "Ticket status=${ticketResp?.status}, msg=${ticketResp?.msg}, result=${ticketResp?.result}")

                    if (ticketResp?.status == 200 && ticketResp.result?.ticket != null) {
                        val result = ticketResp.result
                        val ticket = result?.ticket
                        if (ticket != null) {
                            val waitSeconds = result.waitTime.coerceAtLeast(1)
                            val waitMs = (waitSeconds * 1000L) + 500L
                            Log.d("StreamtapeApi", "Streamtape ticket acquired. Waiting ${waitMs}ms before requesting link...")
                            delay(waitMs)

                            val dlResp = streamtapeApi.getDownloadLink(fileId, ticket)
                            Log.d("StreamtapeApi", "Download link status=${dlResp.status}, msg=${dlResp.msg}, hasUrl=${!dlResp.result?.url.isNullOrBlank()}")
                            val rawUrl = dlResp.result?.url
                            if (!rawUrl.isNullOrBlank()) {
                                val finalUrl = if (rawUrl.startsWith("//")) "https:$rawUrl" else rawUrl
                                if (finalUrl.startsWith("http://") || finalUrl.startsWith("https://")) {
                                    streamUrlCache[fileId] = finalUrl to System.currentTimeMillis()
                                    return finalUrl
                                }
                            }
                        }
                    }
                } catch (e: Exception) {
                    Log.e("StreamtapeApi", "Error resolving download URL on attempt $attempt: ${e.message}", e)
                }

                if (attempt < 4) {
                    val waitTimeMs = when (attempt) {
                        1 -> 2000L
                        2 -> 3500L
                        else -> 5000L
                    }
                    delay(waitTimeMs)
                }
            }
            Log.e("StreamtapeApi", "Failed to resolve valid download URL after 4 attempts.")
        }

        return null
    }

    suspend fun refreshMovieById(movieId: Int): Movie? = withContext(Dispatchers.IO) {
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
                    var info = FileNameParser.parseFileName(triple.first)
                    val link = triple.second.copy(season = info.season, episode = info.episode, language = info.language)

                    if (triple.third == "TV") {
                        info = info.copy(isTv = true)
                    } else if (triple.third == "MOVIE") {
                        info = info.copy(isTv = false, isAnime = false)
                    }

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

            val updatedLinks: List<ServerLink> = if (matchedItems.isNotEmpty()) {
                val freshStreamtapeLinks = matchedItems
                    .map { (_, link) ->
                        val prev = existingLinksById[link.fileId]
                            ?: if (link.season != null && link.episode != null) {
                                existingLinksBySeasonEp[link.season to link.episode]
                            } else {
                                null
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
            var title = existing.title
            var overview = existing.overview
            var posterUrl = existing.posterUrl
            var backdropUrl = existing.backdropUrl
            var rating = existing.rating
            var genres = existing.genres
            var trailerUrl = existing.trailerUrl
            var cast = existing.cast
            var duration = existing.duration

            val seasonsNeedingThumbnails = finalLinks
                .filter { it.thumbnailUri.isNullOrBlank() && it.season != null }
                .mapNotNull { it.season }
                .distinct()

            val needsTmdbMetadata = posterUrl.isNullOrBlank() ||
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
                        // Cambiar el idioma de la app no debe cambiar título ni portada:
                        // TMDB solo rellena lo que falte, nunca pisa metadatos ya guardados.
                        if (title.isBlank() || title.equals(primaryInfo.cleanTitle, ignoreCase = true)) {
                            title = tmdbData.title
                        }
                        if (overview.isBlank() || overview == "Cargando metadatos..." || overview == "Contenido disponible.") {
                            overview = tmdbData.overview
                        }
                        if (posterUrl.isNullOrBlank()) posterUrl = tmdbData.posterUrl
                        if (backdropUrl.isNullOrBlank()) backdropUrl = tmdbData.backdropUrl
                        if (rating == 0.0) rating = tmdbData.rating
                        if (genres.isEmpty()) genres = tmdbData.genres
                        if (trailerUrl.isNullOrBlank()) trailerUrl = tmdbData.trailerUrl
                        if (cast.isEmpty()) cast = tmdbData.cast
                        if (duration.isNullOrBlank()) duration = tmdbData.duration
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
                rating = rating,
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
                val fileIdToMovieIdMap = mutableMapOf<String, Int>()
                existingMoviesForLookup.forEach { movie ->
                    movie.serverLinks.forEach { link ->
                        fileIdToMovieIdMap[link.fileId] = movie.id
                    }
                }

                val resolvedItems = allFiles.map { triple ->
                    var info = FileNameParser.parseFileName(triple.first)
                    val link = triple.second.copy(season = info.season, episode = info.episode, language = info.language)
                    
                    if (triple.third == "TV") {
                        info = info.copy(isTv = true)
                    } else if (triple.third == "MOVIE") {
                        info = info.copy(isTv = false, isAnime = false)
                    }

                    val existingMovieId = fileIdToMovieIdMap[link.fileId]
                    val id = existingMovieId ?: getStableMovieId(info.cleanTitle, info.year, info.isTv, info.isAnime)
                    Triple(info, link, id)
                }

                val grouped = resolvedItems.groupBy { triple ->
                    triple.third // Group by the pre-resolved ID (unifying fileId matches and stable key matches)
                }

                val activeMovieIds = mutableSetOf<Int>()

                // Carga Atómica en 1 solo paso: Procesamiento paralelo en memoria con TMDB y caché antes de guardar en DB
                val deferredMovies = grouped.values.map { items ->
                    async(Dispatchers.IO) {
                        val primaryInfo = items.first().first
                        val allLinks = items.map { it.second }.distinctBy { "${it.serverName}_${it.fileId}" }
                        val id = items.first().third
                        activeMovieIds.add(id)

                        val existing = movieDao.getMovieById(id)
                        val existingNonStreamtape = existing?.serverLinks?.filter { !it.serverName.equals("Streamtape", true) } ?: emptyList()
                        val mergedLinks = (allLinks + existingNonStreamtape).distinctBy { "${it.serverName}_${it.fileId}" }

                        val isLiked = if (remoteData != null) remoteData.liked.contains(id) else existing?.isLiked ?: false
                        val isSaved = if (remoteData != null) remoteData.saved.contains(id) else existing?.isSaved ?: false
                        val isWatchLater = if (remoteData != null) remoteData.watchLater.contains(id) else existing?.isWatchLater ?: false
                        val isFinished = if (remoteData != null) remoteData.finished.contains(id) else existing?.isFinished ?: false
                        
                        val remoteProgress = remoteData?.watching?.get(id)
                        val isWatching = remoteProgress != null || (existing?.isWatching ?: false)
                        val lastPos = remoteProgress?.position ?: existing?.lastPosition ?: 0L
                        val totalDur = remoteProgress?.duration ?: existing?.totalDuration ?: 0L
                        val timestamp = remoteProgress?.timestamp ?: existing?.timestamp ?: System.currentTimeMillis()

                        var title = existing?.title ?: primaryInfo.cleanTitle.capitalizeWords()
                        var overview = existing?.overview ?: "Contenido disponible."
                        var posterUrl = existing?.posterUrl
                        var backdropUrl = existing?.backdropUrl
                        var releaseDate = existing?.releaseDate ?: primaryInfo.year ?: "Desconocido"
                        var rating = existing?.rating ?: 0.0
                        var genres = existing?.genres ?: emptyList()
                        var trailerUrl = existing?.trailerUrl
                        var cast = existing?.cast ?: emptyList()
                        var duration = existing?.duration
                        var finalLinks = mergedLinks

                        val isCompleteInCache = !posterUrl.isNullOrBlank() && overview != "Cargando metadatos..." && !finalLinks.any { it.thumbnailUri.isNullOrBlank() }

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
                                    tmdbData?.let { data ->
                                        // Igual que en el detalle: el refresh (p. ej. al cambiar
                                        // idioma) solo rellena huecos, no cambia título/portada.
                                        if (existing == null || title.isBlank() ||
                                            title.equals(primaryInfo.cleanTitle, ignoreCase = true)
                                        ) {
                                            title = data.title
                                        }
                                        if (overview.isBlank() || overview == "Cargando metadatos..." ||
                                            overview == "Contenido disponible."
                                        ) {
                                            overview = data.overview
                                        }
                                        if (posterUrl.isNullOrBlank()) posterUrl = data.posterUrl
                                        if (backdropUrl.isNullOrBlank()) backdropUrl = data.backdropUrl
                                        if (rating == 0.0) rating = data.rating
                                        if (genres.isEmpty()) genres = data.genres
                                        if (trailerUrl.isNullOrBlank()) trailerUrl = data.trailerUrl
                                        if (cast.isEmpty()) cast = data.cast
                                        if (duration.isNullOrBlank()) duration = data.duration
                                    }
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
            } catch (e: Exception) {
                Log.e("PrimazoSync", "Error en actualización: ${e.message}")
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

        // Soporte para 3 cuentas de Streamtape por categoría: películas, series y anime, usando el mismo servidor.
        // Cada archivo usa la credencial de su categoría respectiva. Si faltan credenciales específicas, recurre por defecto.
        val categories = listOf(
            Triple(ContentType.MOVIE, getStreamtapeCredentials(ContentType.MOVIE), "MOVIE"),
            Triple(ContentType.TV, getStreamtapeCredentials(ContentType.TV), "TV"),
            Triple(ContentType.ANIME, getStreamtapeCredentials(ContentType.ANIME), "ANIME")
        )

        for ((contentType, creds, defaultCategoryTag) in categories) {
            val (login, key) = creds
            if (login.isBlank() || key.isBlank()) {
                Log.w("StreamtapeApi", "Streamtape credentials missing for category $contentType. Configura STREAMTAPE_LOGIN_MOVIES/SERIES/ANIME en secrets.properties si deseas separarlas.")
                continue
            }

            suspend fun traverseFolder(folderId: String?, parentName: String?): List<Triple<String, ServerLink, String>> {
                val list = mutableListOf<Triple<String, ServerLink, String>>()
                try {
                    val response = streamtapeApi.listFolder(login, key, folderId)
                    val res = response.result ?: return@traverseFolder list
                    if (folderId == null) {
                        rootSucceeded = true
                    }

                    res.files?.forEach { file ->
                        val fileName = file.name.lowercase()
                        if (videoExtensions.any { fileName.endsWith(it) }) {
                            val name = if (parentName != null && file.name.length < 10) "$parentName ${file.name}" else file.name
                            val parsed = FileNameParser.parseFileName(name)
                            val catTag = when {
                                parsed.isAnime -> "ANIME"
                                parsed.isTv -> "TV"
                                else -> defaultCategoryTag
                            }
                            list.add(Triple(name, ServerLink("Streamtape", file.linkid, "HD", season = parsed.season, episode = parsed.episode, language = parsed.language), catTag))
                        }
                    }

                    val subfolderDeferreds = res.folders?.filter { folder ->
                        val folderName = folder.name.lowercase()
                        !folderName.contains("thumbnail") && !folderName.startsWith(".")
                    }?.map { folder ->
                        async(Dispatchers.IO) {
                            traverseFolder(folder.id, folder.name)
                        }
                    } ?: emptyList()

                    subfolderDeferreds.awaitAll().forEach { subList ->
                        list.addAll(subList)
                    }
                } catch (e: Exception) {
                    Log.e("StreamtapeApi", "Error traversing folder id=$folderId for category $contentType: ${e.message}")
                }
                return@traverseFolder list
            }

            val categoryResults = traverseFolder(null, null)
            allResults.addAll(categoryResults)
        }

        if (allResults.isEmpty() && streamtapeLogin.isNotBlank() && streamtapeKey.isNotBlank()) {
            try {
                suspend fun traverseFolderDefault(folderId: String?, parentName: String?): List<Triple<String, ServerLink, String>> {
                    val list = mutableListOf<Triple<String, ServerLink, String>>()
                    val response = streamtapeApi.listFolder(streamtapeLogin, streamtapeKey, folderId)
                    val res = response.result ?: return@traverseFolderDefault list
                    if (folderId == null) {
                        rootSucceeded = true
                    }
                    res.files?.forEach { file ->
                        val fileName = file.name.lowercase()
                        if (videoExtensions.any { fileName.endsWith(it) }) {
                            val name = if (parentName != null && file.name.length < 10) "$parentName ${file.name}" else file.name
                            val parsed = FileNameParser.parseFileName(name)
                            val catTag = if (parsed.isAnime) "ANIME" else if (parsed.isTv) "TV" else "MOVIE"
                            list.add(Triple(name, ServerLink("Streamtape", file.linkid, "HD", season = parsed.season, episode = parsed.episode, language = parsed.language), catTag))
                        }
                    }
                    res.folders?.filter { !it.name.lowercase().contains("thumbnail") && !it.name.lowercase().startsWith(".") }?.forEach { folder ->
                        list.addAll(traverseFolderDefault(folder.id, folder.name))
                    }
                    return list
                }
                allResults.addAll(traverseFolderDefault(null, null))
            } catch (e: Exception) {
                Log.e("StreamtapeApi", "Error traversing default folder: ${e.message}")
            }
        }

        Log.d("StreamtapeApi", "Total Streamtape files found across category accounts: ${allResults.size}, rootSucceeded=$rootSucceeded")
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
