package com.cfilm.app.ui.screens.home

import android.app.Activity
import android.app.Application
import android.content.Context
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.cfilm.app.data.AdsManager
import com.cfilm.app.data.UpdateManager
import com.cfilm.app.data.util.AnalyticsHelper
import com.cfilm.app.data.util.NetworkMonitor
import com.cfilm.app.domain.model.ContentType
import com.cfilm.app.domain.model.Movie
import com.cfilm.app.domain.repository.MovieRepository
import com.cfilm.app.domain.usecase.GetStreamUrlUseCase
import com.cfilm.app.domain.usecase.GetUpdateConfigUseCase
import com.cfilm.app.domain.usecase.SyncContentUseCase
import com.cfilm.app.ui.utils.DailyNotificationScheduler
import com.cfilm.app.ui.utils.NotificationHelper
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import javax.inject.Inject

@HiltViewModel
class HomeViewModel @Inject constructor(
    private val application: Application,
    private val repository: MovieRepository,
    private val syncContentUseCase: SyncContentUseCase,
    private val getStreamUrlUseCase: GetStreamUrlUseCase,
    private val networkMonitor: NetworkMonitor,
    private val adsManager: AdsManager,
    private val getUpdateConfigUseCase: GetUpdateConfigUseCase,
    private val updateManager: UpdateManager,
    private val analyticsHelper: AnalyticsHelper,
    private val notificationHelper: NotificationHelper
) : ViewModel() {

    private val _isLoading = MutableStateFlow(true)
    val isLoading = _isLoading.asStateFlow()

    private val _isLoadingAuth = MutableStateFlow(false)
    val isLoadingAuth = _isLoadingAuth.asStateFlow()

    private val _uiState = MutableStateFlow<HomeUiState>(HomeUiState.Idle)
    val uiState: StateFlow<HomeUiState> = _uiState.asStateFlow()

    private val _isRefreshing = MutableStateFlow(false)
    val isRefreshing = _isRefreshing.asStateFlow()

    private val _isPreloading = MutableStateFlow(false)
    val isPreloading = _isPreloading.asStateFlow()

    private val _error = MutableStateFlow<String?>(null)
    val error = _error.asStateFlow()

    private val _isServerOnline = MutableStateFlow(true)
    val isServerOnline = _isServerOnline.asStateFlow()

    private val _isSearchActive = MutableStateFlow(false)
    val isSearchActive = _isSearchActive.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery = _searchQuery.asStateFlow()

    private val _selectedGenre = MutableStateFlow<String?>(null)
    val selectedGenre = _selectedGenre.asStateFlow()

    val user = repository.getUser()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    private val allContent = repository.getAllContent()
        .catch { Log.e("HomeViewModel", "Error cargando todo el contenido", it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val watchingContent = repository.getWatchingContent()
        .catch { Log.e("HomeViewModel", "Error cargando contenido viendo", it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val finishedContent = repository.getFinishedContent()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val savedContent = repository.getSavedContent()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val likedContent = repository.getLikedContent()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    
    val watchLaterContent = repository.getWatchLaterContent()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val searchHistory = repository.getSearchHistory()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val trendingContent = repository.getTrends()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val isRewardedVideoReady = adsManager.isRewardedVideoReady
    val isVip = adsManager.isVip

    // Update Configuration
    val updateConfig = getUpdateConfigUseCase()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val isDownloading = updateManager.isDownloading
    val downloadProgress = updateManager.downloadProgress
    val updateError = updateManager.error

    val moviesListFiltered = combine(allContent, _selectedGenre) { list, genre ->
        list.filter { it.contentType == ContentType.MOVIE && (genre == null || it.genres.contains(genre)) }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val seriesListFiltered = combine(allContent, _selectedGenre) { list, genre ->
        list.filter { (it.contentType == ContentType.TV || it.contentType == ContentType.ANIME) && (genre == null || it.genres.contains(genre)) }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val homeListFiltered = combine(allContent, _selectedGenre) { list, genre ->
        list.filter { genre == null || it.genres.contains(genre) }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val searchTypeFilter = MutableStateFlow<String>("ALL")
    val searchGenreFilter = MutableStateFlow<String?>(null)
    val searchRatingFilter = MutableStateFlow<Double?>(null)
    val searchYearFilter = MutableStateFlow<String?>(null)

    val searchResults = combine(
        allContent,
        _searchQuery,
        searchTypeFilter,
        searchGenreFilter,
        searchRatingFilter,
        searchYearFilter
    ) { flows: Array<Any?> ->
        @Suppress("UNCHECKED_CAST")
        val list = flows[0] as List<Movie>
        val query = flows[1] as String
        val type = flows[2] as String
        val genre = flows[3] as String?
        val rating = flows[4] as Double?
        val year = flows[5] as String?

        var filtered = list

        if (query.isNotBlank()) {
            filtered = filtered.filter { movie ->
                movie.title.contains(query, ignoreCase = true) ||
                movie.overview.contains(query, ignoreCase = true)
            }
        }

        if (type != "ALL") {
            filtered = filtered.filter { it.contentType.name.equals(type, ignoreCase = true) }
        }

        if (genre != null && genre != "ALL") {
            filtered = filtered.filter { m -> m.genres.any { g -> g.contains(genre, ignoreCase = true) } }
        }

        if (rating != null && rating > 0.0) {
            filtered = filtered.filter { it.rating >= rating }
        }

        if (year != null && year != "ALL") {
            filtered = filtered.filter { it.year == year || (it.releaseDate != null && it.releaseDate.startsWith(year)) }
        }

        filtered
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val totalHours = allContent.map { list ->
        val totalMs = list.sumOf { it.totalDuration }
        totalMs / (1000 * 60 * 60)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0L)

    val upcomingContent = MutableStateFlow<List<Movie>>(emptyList())

    private fun loadUpcomingContent(forceRefresh: Boolean = false) {
        viewModelScope.launch {
            try {
                val prefs = application.getSharedPreferences("app_prefs", Context.MODE_PRIVATE)
                val lastUpdateDate = prefs.getString("upcoming_last_update_date", "")
                val currentDate = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.getDefault()).format(java.util.Date())

                if (forceRefresh || lastUpdateDate != currentDate || upcomingContent.value.isEmpty()) {
                    val upcoming = repository.getUpcomingContent()
                    if (upcoming.isNotEmpty()) {
                        upcomingContent.value = upcoming
                        prefs.edit().putString("upcoming_last_update_date", currentDate).apply()
                        Log.d("CFilmHome", "Fetched ${upcoming.size} upcoming items for date $currentDate")
                    }
                }
            } catch (e: Exception) {
                Log.e("CFilmHome", "Error loading upcoming content: ${e.message}")
            }
        }
    }

    private fun normalizeTitle(text: String): String {
        return text.lowercase()
            .replace(Regex("[^a-z0-9]"), "")
            .trim()
    }

    val homeSections = combine(allContent, watchingContent, trendingContent, upcomingContent) { list, watching, trends, upcoming ->
        val featured = list.filter { !it.posterUrl.isNullOrBlank() }.shuffled().firstOrNull()
        if (featured != null) {
            try {
                DailyNotificationScheduler.scheduleDynamicRecommendation(
                    application, featured.id, featured.title, featured.posterUrl
                )
            } catch (e: Exception) {
                Log.e("CFilmHome", "Error updating daily recommendation: ${e.message}")
            }
        }
        HomeSectionBuilder.createSections(list, watching, trends, upcoming)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val movieSections = allContent.map { list ->
        HomeSectionBuilder.createMovieSections(list.filter { it.contentType == ContentType.MOVIE })
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val seriesSections = allContent.map { list ->
        HomeSectionBuilder.createSeriesSections(list.filter { it.contentType == ContentType.TV || it.contentType == ContentType.ANIME })
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _selectedAccentColor = MutableStateFlow<String?>(null)
    val selectedAccentColor = _selectedAccentColor.asStateFlow()

    fun setAccentColor(hex: String) {
        _selectedAccentColor.value = hex
        val prefs = application.getSharedPreferences("app_prefs", Context.MODE_PRIVATE)
        prefs.edit().putString("selected_accent_color", hex).apply()
    }

    private val syncMutex = Mutex()
    @Volatile
    private var pendingRefreshRequested = false
    @Volatile
    private var lastSyncCompletedAtMs: Long = 0L

    init {
        Log.d("CFilmHome", "HomeViewModel initialized")
        val prefs = application.getSharedPreferences("app_prefs", Context.MODE_PRIVATE)
        val savedAccent = prefs.getString("selected_accent_color", null)
        if (savedAccent != null) {
            _selectedAccentColor.value = savedAccent
        }

        viewModelScope.launch {
            getUpdateConfigUseCase().collect { config ->
                if (config.isUpdateAvailable && !config.latestVersionName.isNullOrBlank()) {
                    val lastNotified = prefs.getString("last_notified_update_version", "")
                    if (lastNotified != config.latestVersionName) {
                        prefs.edit().putString("last_notified_update_version", config.latestVersionName).apply()
                        notificationHelper.showUpdateAvailableNotification(config.latestVersionName!!, config.updateUrl)
                    }
                }
            }
        }

        viewModelScope.launch {
            try {
                val cached = repository.getAllContent().first()
                if (cached.isNotEmpty()) {
                    _isLoading.value = false
                }
            } catch (_: Exception) {}
        }

        viewModelScope.launch {
            allContent.collect { list ->
                Log.d("CFilmHome", "AllContent collected: ${list.size} items")
                if (list.isNotEmpty()) {
                    _isLoading.value = false
                    _uiState.value = HomeUiState.Success(list.size)
                }
            }
        }



        // Auto-sync when internet / server connectivity returns
        var isInitial = true
        viewModelScope.launch {
            networkMonitor.isConnected.collect { connected ->
                if (isInitial) {
                    isInitial = false
                    return@collect
                }
                if (connected) {
                    Log.d("CFilmHome", "Network connectivity restored, auto-syncing...")
                    refreshData()
                }
            }
        }

        // Auto-sync periodically while app is open so server title/cover changes reflect live
        viewModelScope.launch {
            while (true) {
                delay(60_000L)
                if (networkMonitor.isConnected.first()) {
                    syncIfStale(minIntervalMs = 55_000L, showRefreshingIndicator = false)
                }
            }
        }

        refreshData(isFirstLoad = true)
        loadUpcomingContent()
        syncConfig()
    }

    fun syncConfig() {
        viewModelScope.launch {
            try {
                getUpdateConfigUseCase.sync()
            } catch (e: Exception) {
                Log.e("HomeViewModel", "Error syncing config: ${e.message}")
            }
        }
    }

    fun startUpdate(url: String) {
        updateManager.downloadAndInstall(url)
    }

    fun checkPendingInstall() {
        updateManager.checkAndInstallPending()
    }

    fun setSearchActive(active: Boolean) {
        _isSearchActive.value = active
        if (!active) {
            _searchQuery.value = ""
            searchGenreFilter.value = null
            searchTypeFilter.value = "ALL"
            searchRatingFilter.value = null
            searchYearFilter.value = null
        }
    }

    fun setSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun submitSearchQuery(query: String) {
        if (query.isNotBlank()) {
            viewModelScope.launch {
                repository.addSearchQuery(query.trim())
            }
        }
    }

    fun onSearchQueryChange(query: String) {
        setSearchQuery(query)
    }

    fun onSearchActiveChange(active: Boolean) {
        setSearchActive(active)
    }

    fun setSearchTypeFilter(type: String) { searchTypeFilter.value = type }
    fun setSearchGenreFilter(genre: String?) { searchGenreFilter.value = genre }
    fun setSearchRatingFilter(rating: Double?) { searchRatingFilter.value = rating }
    fun setSearchYearFilter(year: String?) { searchYearFilter.value = year }

    fun resetSearchFilters() {
        searchTypeFilter.value = "ALL"
        searchGenreFilter.value = null
        searchRatingFilter.value = null
        searchYearFilter.value = null
    }

    fun clearSearchHistory() {
        viewModelScope.launch {
            repository.clearSearchHistory()
        }
    }

    fun setSelectedGenre(genre: String?) {
        _selectedGenre.value = if (_selectedGenre.value == genre) null else genre
    }

    fun showRewardedVideo(activity: Activity, placementName: String? = null, onReward: () -> Unit) {
        adsManager.showRewardedVideo(activity, placementName, onReward)
    }

    fun launchTestSuite(activity: Activity) {
        adsManager.launchTestSuite(activity)
    }

    fun syncIfStale(minIntervalMs: Long = 20_000L, showRefreshingIndicator: Boolean = false) {
        if (System.currentTimeMillis() - lastSyncCompletedAtMs >= minIntervalMs) {
            refreshData(isFirstLoad = false, showRefreshingIndicator = showRefreshingIndicator)
        }
    }

    fun refreshData(isFirstLoad: Boolean = false, showRefreshingIndicator: Boolean = true) {
        viewModelScope.launch {
            if (showRefreshingIndicator) {
                _isRefreshing.value = true
            }
            if (!syncMutex.tryLock()) {
                pendingRefreshRequested = true
                Log.d("CFilmHome", "refreshData queued as pending because syncMutex is locked")
                syncMutex.withLock { }
                if (!pendingRefreshRequested && !_isRefreshing.value) {
                    return@launch
                }
            }
            try {
                do {
                    pendingRefreshRequested = false
                    Log.d("CFilmHome", "refreshData execution started: isFirstLoad=$isFirstLoad, cachedItems=${allContent.value.size}")
                    if (isFirstLoad) {
                        if (allContent.value.isNotEmpty()) {
                            _isLoading.value = false
                            _uiState.value = HomeUiState.Success(allContent.value.size)
                        } else {
                            val hasLocalData = allContent.value.isNotEmpty()
                            _isLoading.value = !hasLocalData
                            if (hasLocalData) {
                                _uiState.value = HomeUiState.Success(allContent.value.size)
                            } else {
                                _uiState.value = HomeUiState.Loading
                            }
                        }
                    }
                    try {
                        syncContentUseCase()
                        loadUpcomingContent(forceRefresh = true)
                        delay(400)
                        lastSyncCompletedAtMs = System.currentTimeMillis()

                        Log.d("CFilmHome", "syncContentUseCase completed successfully")
                        _error.value = null
                        _isServerOnline.value = true
                        _uiState.value = HomeUiState.Success(allContent.value.size)
                    } catch (e: Exception) {
                        Log.e("CFilmHome", "refreshData exception (offline/error): ${e.message}", e)
                        val hasLocalMovies = allContent.value.isNotEmpty()
                        val isTimeout = e is java.net.SocketTimeoutException ||
                                        e is kotlinx.coroutines.TimeoutCancellationException ||
                                        e is java.io.InterruptedIOException ||
                                        e.message?.contains("timeout", ignoreCase = true) == true ||
                                        e.message?.contains("timed out", ignoreCase = true) == true

                        val networkMsg = if (isTimeout) "Problemas de conexión lenta" else "Problemas de conexión"
                        _error.value = networkMsg
                        _isServerOnline.value = false

                        if (hasLocalMovies) {
                            _uiState.value = HomeUiState.Success(allContent.value.size)
                        } else {
                            _uiState.value = HomeUiState.Error(networkMsg)
                        }
                    }
                } while (pendingRefreshRequested)
            } finally {
                _isLoading.value = allContent.value.isEmpty() && _uiState.value is HomeUiState.Loading
                _isRefreshing.value = false
                syncMutex.unlock()
            }
        }
    }

    fun prefetchStream(server: String, fileId: String) {
        viewModelScope.launch {
            try {
                getStreamUrlUseCase(server, fileId)
            } catch (e: Exception) {
                Log.e("HomeViewModel", "Error prefetching stream: ${e.message}")
            }
        }
    }

    fun prepareAndPlay(movie: Movie, onReady: (String) -> Unit) {
        val firstLink = movie.serverLinks.firstOrNull() ?: return
        viewModelScope.launch {
            _isPreloading.value = true
            try {
                val videoUrl = getStreamUrlUseCase(firstLink.serverName, firstLink.fileId).url
                if (!videoUrl.isNullOrBlank()) {
                    onReady(videoUrl)
                } else {
                    _error.value = "No se pudo obtener el enlace de reproducción"
                }
            } catch (e: Exception) {
                _error.value = "Error al preparar video: ${e.message}"
            } finally {
                _isPreloading.value = false
            }
        }
    }

    fun clearCache() {
        viewModelScope.launch {
            repository.clearCache()
            refreshData()
        }
    }

    fun clearUpdateError() {
        updateManager.clearError()
    }

    fun downloadUpdate(url: String) {
        updateManager.downloadAndInstall(url)
    }

    fun updateAvatar(uri: String) { viewModelScope.launch { repository.updateAvatar(uri) } }
    
    fun clearAuthStatus() {
        _isLoadingAuth.value = false
        _error.value = null
    }

    fun isGuestMode(): Boolean = repository.isGuestMode()

    fun continueAsGuest(onSuccess: () -> Unit) {
        continueAsGuest("Invitado", onSuccess)
    }

    fun continueAsGuest(guestName: String = "Invitado", onSuccess: () -> Unit) {
        viewModelScope.launch {
            _error.value = null
            _isLoadingAuth.value = true
            try {
                repository.continueAsGuest(guestName)
                if (repository.loginAnonymously()) {
                    analyticsHelper.logGuestModeEntered()
                    _isLoadingAuth.value = false
                    refreshData(isFirstLoad = true, showRefreshingIndicator = true)
                    onSuccess()
                } else {
                    _error.value = "Error al ingresar como invitado"
                    _isLoadingAuth.value = false
                }
            } catch (e: Exception) {
                _error.value = e.message ?: "Error al ingresar como invitado"
                _isLoadingAuth.value = false
            }
        }
    }

    fun register(u: String, e: String, p: String, onSuccess: () -> Unit) {
        viewModelScope.launch {
            _error.value = null
            _isLoadingAuth.value = true
            try {
                repository.register(u, e, p)
                _isLoadingAuth.value = false
                refreshData(isFirstLoad = true, showRefreshingIndicator = true)
                onSuccess()
            } catch (e: Exception) {
                _error.value = e.message ?: "Error al registrarse"
                _isLoadingAuth.value = false
            }
        }
    }

    fun login(e: String, p: String, onSuccess: () -> Unit) {
        viewModelScope.launch {
            _error.value = null
            _isLoadingAuth.value = true
            try {
                if (repository.login(e, p)) {
                    _isLoadingAuth.value = false
                    refreshData(isFirstLoad = true, showRefreshingIndicator = true)
                    onSuccess()
                } else {
                    _error.value = "Credenciales incorrectas"
                    _isLoadingAuth.value = false
                }
            } catch (e: Exception) {
                _error.value = e.message ?: "Error al iniciar sesión"
                _isLoadingAuth.value = false
            }
        }
    }

    fun sendPasswordResetEmail(email: String, onResult: (Boolean, String) -> Unit) {
        val cleanEmail = email.trim()
        if (cleanEmail.isBlank()) {
            onResult(false, "Ingresa tu correo para restablecer la contraseña.")
            return
        }
        viewModelScope.launch {
            _error.value = null
            _isLoadingAuth.value = true
            try {
                val (success, message) = repository.sendPasswordResetEmail(cleanEmail)
                _isLoadingAuth.value = false
                if (!success) {
                    _error.value = message
                }
                onResult(success, message)
            } catch (e: Exception) {
                val msg = e.localizedMessage ?: "Error al enviar correo de recuperación"
                _error.value = msg
                _isLoadingAuth.value = false
                onResult(false, msg)
            }
        }
    }

    fun logout() {
        viewModelScope.launch {
            repository.logout()
        }
    }
}

sealed interface HomeUiState {
    data object Idle : HomeUiState
    data object Loading : HomeUiState
    data class Success(val contentCount: Int) : HomeUiState
    data class Error(val message: String) : HomeUiState
}
