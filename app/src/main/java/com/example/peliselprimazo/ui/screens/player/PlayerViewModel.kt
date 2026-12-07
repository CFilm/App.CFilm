package com.example.peliselprimazo.ui.screens.player

import android.util.Log
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.peliselprimazo.data.AdsManager
import com.example.peliselprimazo.data.util.AnalyticsHelper
import com.example.peliselprimazo.domain.model.ContentType
import com.example.peliselprimazo.domain.model.Movie
import com.example.peliselprimazo.domain.model.ServerLink
import com.example.peliselprimazo.domain.repository.MovieRepository
import com.example.peliselprimazo.domain.usecase.GetMovieDetailUseCase
import com.example.peliselprimazo.domain.usecase.GetStreamUrlUseCase
import com.example.peliselprimazo.domain.usecase.GetUpdateConfigUseCase
import com.example.peliselprimazo.domain.usecase.UpdatePlaybackProgressUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.launch
import javax.inject.Inject

sealed class PlayerUiState {
    data object Loading : PlayerUiState()
    data class Success(
        val movie: Movie,
        val currentLink: ServerLink? = null,
        val nextLink: ServerLink? = null,
        val prevLink: ServerLink? = null,
        val videoUrl: String,
        val adUrl: String? = null,
        val headers: Map<String, String> = emptyMap(),
        val isEmbed: Boolean = false,
        val serverName: String = "",
        val resumePosition: Long = 0L,
        val isChangingEpisode: Boolean = false
    ) : PlayerUiState()
    data class Error(val message: String) : PlayerUiState()
}

@HiltViewModel
class PlayerViewModel @Inject constructor(
    private val repository: MovieRepository,
    private val getMovieDetailUseCase: GetMovieDetailUseCase,
    private val getStreamUrlUseCase: GetStreamUrlUseCase,
    private val updatePlaybackProgressUseCase: UpdatePlaybackProgressUseCase,
    private val adsManager: AdsManager,
    private val getUpdateConfigUseCase: GetUpdateConfigUseCase,
    private val analyticsHelper: AnalyticsHelper,
    savedStateHandle: SavedStateHandle
) : ViewModel() {

    private val tag = "PlayerViewModel"
    private val _uiState = MutableStateFlow<PlayerUiState>(PlayerUiState.Loading)
    val uiState: StateFlow<PlayerUiState> = _uiState.asStateFlow()

    private var currentMovieId: Int? = null
    private var lastServerName: String? = null
    private var lastFileId: String? = null
    private var lastMovieId: Int? = null

    init {
        val serverName: String? = savedStateHandle["serverName"]
        val fileId: String? = savedStateHandle["fileId"]
        val movieId: Int? = savedStateHandle["movieId"]
        val videoUrl: String? = savedStateHandle["videoUrl"]
        val passedAdUrl: String? = savedStateHandle["adUrl"]

        if (serverName != null && fileId != null) {
            loadVideo(serverName, fileId, movieId, videoUrl, passedAdUrl)
        } else {
            _uiState.value = PlayerUiState.Error("Faltan parámetros de reproducción")
        }
    }

    fun loadVideo(
        serverName: String, 
        fileId: String, 
        movieId: Int? = null, 
        preloadedUrl: String? = null,
        preloadedAdUrl: String? = null
    ) {
        currentMovieId = movieId
        lastServerName = serverName
        lastFileId = fileId
        lastMovieId = movieId
        viewModelScope.launch {
            val currentState = _uiState.value
            
            if (currentState is PlayerUiState.Success && currentState.currentLink?.fileId == fileId && !currentState.isChangingEpisode) return@launch

            if (currentState is PlayerUiState.Success) {
                _uiState.value = currentState.copy(isChangingEpisode = true)
            } else {
                _uiState.value = PlayerUiState.Loading
            }

            try {
                val movie = movieId?.let { getMovieDetailUseCase(it) }
                if (movie == null) {
                    _uiState.value = PlayerUiState.Error("No se encontró información del contenido")
                    return@launch
                }

                val validPreloaded = if (!preloadedUrl.isNullOrBlank() && preloadedUrl != "null") preloadedUrl else null
                val streamResult = getStreamUrlUseCase(serverName, fileId, movie.contentType)
                val videoUrlToLoad = validPreloaded ?: streamResult.url
                val headers = if (validPreloaded != null) emptyMap<String, String>() else streamResult.headers
                Log.d(tag, "Loading video: server=$serverName, fileId=$fileId, hasPreloadedUrl=${validPreloaded != null}, hasStreamUrl=${!streamResult.url.isNullOrBlank()}")

                if (!videoUrlToLoad.isNullOrBlank()) {
                    val currentLink = movie.serverLinks.find { it.fileId == fileId }
                    val nextLink = findNextEpisode(movie, currentLink)
                    val prevLink = findPreviousEpisode(movie, currentLink)

                    val config = getUpdateConfigUseCase().firstOrNull()
                    val remoteAdUrl = config?.visualFlags?.get("ui_player_ad_vast_url")
                    val adUrl = preloadedAdUrl ?: remoteAdUrl ?: adsManager.getPlayerAdUrl()

                    _uiState.value = PlayerUiState.Success(
                        movie = movie,
                        currentLink = currentLink,
                        nextLink = nextLink,
                        prevLink = prevLink,
                        videoUrl = videoUrlToLoad,
                        adUrl = adUrl,
                        headers = headers,
                        isEmbed = false,
                        serverName = serverName,
                        resumePosition = if (currentState is PlayerUiState.Success) 0L else movie.lastPosition,
                        isChangingEpisode = false
                    )
                    
                    repository.addToWatching(movie.id)
                    analyticsHelper.logVideoPlayed(movie.id, movie.title, movie.contentType.name, serverName)
                } else {
                    _uiState.value = PlayerUiState.Error("No se pudo obtener el enlace de reproducción")
                }
            } catch (e: Exception) {
                Log.e(tag, "Error cargando video", e)
                _uiState.value = PlayerUiState.Error("Error: ${e.message}")
            }
        }
    }

    private fun findNextEpisode(movie: Movie, current: ServerLink?): ServerLink? {
        val currEp = current?.episode ?: return null
        val currSeason = current?.season
        val currServer = current?.serverName
        val nextInSameServer = movie.serverLinks
            .filter { it.season == currSeason && it.serverName == currServer }
            .find { it.episode == currEp + 1 }
        if (nextInSameServer != null) return nextInSameServer
        val nextInAnyServer = movie.serverLinks
            .filter { it.season == currSeason }
            .find { it.episode == currEp + 1 }
        if (nextInAnyServer != null) return nextInAnyServer
        return null
    }

    private fun findPreviousEpisode(movie: Movie, current: ServerLink?): ServerLink? {
        val currEp = current?.episode ?: return null
        if (currEp <= 1) return null
        val currSeason = current?.season
        val currServer = current?.serverName
        val prevInSameServer = movie.serverLinks
            .filter { it.season == currSeason && it.serverName == currServer }
            .find { it.episode == currEp - 1 }
        if (prevInSameServer != null) return prevInSameServer
        val prevInAnyServer = movie.serverLinks
            .filter { it.season == currSeason }
            .find { it.episode == currEp - 1 }
        if (prevInAnyServer != null) return prevInAnyServer
        return null
    }

    fun updateProgress(position: Long, duration: Long) {
        val id = currentMovieId ?: return
        if (duration <= 0) return
        viewModelScope.launch { updatePlaybackProgressUseCase(id, position, duration) }
    }

    fun reportError() {
        val state = _uiState.value as? PlayerUiState.Success ?: return
        viewModelScope.launch {
            repository.reportBrokenLink(state.movie.id, state.serverName, state.currentLink?.fileId ?: "")
        }
    }

    fun onPlaybackError(errorMessage: String? = null) {
        val message = if (!errorMessage.isNullOrBlank()) {
            errorMessage
        } else {
            "Error al reproducir el video"
        }
        _uiState.value = PlayerUiState.Error(message)
    }

    fun retry() {
        val s = lastServerName
        val f = lastFileId
        if (s != null && f != null) {
            _uiState.value = PlayerUiState.Loading
            loadVideo(s, f, lastMovieId)
        }
    }
}
