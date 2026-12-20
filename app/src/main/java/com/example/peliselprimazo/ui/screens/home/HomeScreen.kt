package com.cfilm.app.ui.screens.home

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.ui.zIndex
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.cfilm.app.R
import com.cfilm.app.ui.utils.LanguageManager
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.cfilm.app.domain.model.Movie
import com.cfilm.app.domain.model.User
import com.cfilm.app.ui.components.*
import com.cfilm.app.ui.screens.home.components.*
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    viewModel: HomeViewModel,
    onMovieClick: (Int) -> Unit,
    onDirectPlayClick: (Movie) -> Unit
) {
    val context = LocalContext.current
    val activity = context as Activity
    val isLoading by viewModel.isLoading.collectAsState()
    val isLoadingAuth by viewModel.isLoadingAuth.collectAsState()
    val isRefreshing by viewModel.isRefreshing.collectAsState()
    val isPreloading by viewModel.isPreloading.collectAsState()
    val error by viewModel.error.collectAsState()
    val uiState by viewModel.uiState.collectAsState()
    val isSearchActive by viewModel.isSearchActive.collectAsState()
    val searchQuery by viewModel.searchQuery.collectAsState()
    val selectedGenre by viewModel.selectedGenre.collectAsState()
    val user by viewModel.user.collectAsState()
    val isVip by viewModel.isVip.collectAsState()
    val searchHistory by viewModel.searchHistory.collectAsState()
    
    val homeSections by viewModel.homeSections.collectAsState()
    val movieSections by viewModel.movieSections.collectAsState()
    val seriesSections by viewModel.seriesSections.collectAsState()
    
    val moviesListFiltered by viewModel.moviesListFiltered.collectAsState()
    val seriesListFiltered by viewModel.seriesListFiltered.collectAsState()
    val homeListFiltered by viewModel.homeListFiltered.collectAsState()
    val searchResults by viewModel.searchResults.collectAsState()

    val watchingContent by viewModel.watchingContent.collectAsState()
    val savedContent by viewModel.savedContent.collectAsState()
    val likedContent by viewModel.likedContent.collectAsState()
    val watchLaterContent by viewModel.watchLaterContent.collectAsState()
    val finishedContent by viewModel.finishedContent.collectAsState()
    val totalHours by viewModel.totalHours.collectAsState()
    
    val updateConfig by viewModel.updateConfig.collectAsState()
    
    val isDownloading by viewModel.isDownloading.collectAsState()
    val downloadProgress by viewModel.downloadProgress.collectAsState()
    val updateError by viewModel.updateError.collectAsState()

    val coroutineScope = rememberCoroutineScope()
    var showAuthDialog by remember { mutableStateOf(false) }
    var showSupportDialog by remember { mutableStateOf(false) }
    var showPremiumDialog by remember { mutableStateOf(false) }
    var showLanguageDialog by remember { mutableStateOf(!LanguageManager.hasUserSelectedLanguage(context)) }
    var pendingMovieToPlay by remember { mutableStateOf<Movie?>(null) }
    var showUpdateDialog by rememberSaveable { mutableStateOf(true) }

    val appTitle = updateConfig?.visualFlags?.getOrDefault("ui_app_title", "CFilm") ?: "CFilm"
    val homeAnnouncement = updateConfig?.visualFlags?.getOrDefault("ui_home_announcement", "")?.ifBlank { null }
    val loadingText = updateConfig?.visualFlags?.getOrDefault("ui_loading_text", "Preparando el cine...") ?: "Preparando el cine..."
    val cambiosStatus = updateConfig?.visualFlags?.getOrDefault("Cambios", "") ?: ""

    LaunchedEffect(user?.isLoggedIn) {
        val targetMovie = pendingMovieToPlay
        if ((user?.isLoggedIn == true || viewModel.isGuestMode()) && targetMovie != null) {
            pendingMovieToPlay = null
            showAuthDialog = false
            delay(300)
            onDirectPlayClick(targetMovie)
        }
    }

    LaunchedEffect(error) {
        error?.let { msg ->
            if (homeSections.isNotEmpty()) {
                Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
            }
        }
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.checkPendingInstall()
                viewModel.refreshData(isFirstLoad = false, showRefreshingIndicator = true)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    val categories = listOf(
        "all" to stringResource(R.string.tab_home),
        "movie" to stringResource(R.string.tab_movies),
        "series" to stringResource(R.string.tab_series),
        "profile" to stringResource(R.string.tab_profile)
    )

    val pagerState = rememberPagerState(initialPage = 0) { categories.size }

    var lastBackPressTime by remember { mutableLongStateOf(0L) }
    val backMessage = stringResource(R.string.press_back_again_to_exit)

    BackHandler(enabled = true) {
        when {
            isSearchActive -> viewModel.onSearchActiveChange(false)
            selectedGenre != null -> viewModel.setSelectedGenre(null)
            pagerState.currentPage != 0 -> {
                coroutineScope.launch {
                    pagerState.scrollToPage(0)
                }
            }
            else -> {
                val currentTime = System.currentTimeMillis()
                if (currentTime - lastBackPressTime < 2000L) {
                    activity.finish()
                } else {
                    lastBackPressTime = currentTime
                    Toast.makeText(context, backMessage, Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    var isScrolling by remember { mutableStateOf(false) }
    val nestedScrollConnection = remember {
        object : NestedScrollConnection {
            private var scrollJob: Job? = null

            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (available.y != 0f || available.x != 0f) {
                    isScrolling = true
                    scrollJob?.cancel()
                    scrollJob = coroutineScope.launch {
                        delay(350L)
                        isScrolling = false
                    }
                }
                return Offset.Zero
            }
        }
    }

    val handlePlayRequest = { movie: Movie ->
        if (user?.isLoggedIn == true || viewModel.isGuestMode()) {
            onDirectPlayClick(movie)
        } else {
            pendingMovieToPlay = movie
            showAuthDialog = true
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .nestedScroll(nestedScrollConnection)
    ) {
        if (uiState is HomeUiState.Error) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp)
                    .zIndex(20f)
                    .background(Color(0xFFD32F2F).copy(alpha = 0.95f), RoundedCornerShape(12.dp))
                    .padding(16.dp)
                    .align(Alignment.TopCenter),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Rounded.WifiOff, contentDescription = null, tint = Color.White, modifier = Modifier.size(22.dp))
                        Text(
                            text = (uiState as HomeUiState.Error).message,
                            color = Color.White,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center
                        )
                    }
                    Button(
                        onClick = { viewModel.refreshData(isFirstLoad = true) },
                        colors = ButtonDefaults.buttonColors(containerColor = Color.Black)
                    ) {
                        Text("Reintentar conexión", color = Color.White, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
        
        if (isLoading && homeSections.isEmpty()) {
            Box(
                modifier = Modifier.fillMaxSize().background(Color.Black),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                    Text(
                        text = stringResource(R.string.updating_content),
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp
                    )
                }
            }
        }

        PullToRefreshBox(
            isRefreshing = isRefreshing,
            onRefresh = { viewModel.refreshData() },
            modifier = Modifier.fillMaxSize(),
            state = rememberPullToRefreshState(),
            indicator = {}
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                HorizontalPager(
                    state = pagerState,
                    modifier = Modifier.fillMaxSize(),
                    userScrollEnabled = !isSearchActive
                ) { page ->
                    when (page) {
                        0 -> HomeTabContent(
                            sections = homeSections,
                            filteredList = homeListFiltered,
                            selectedGenre = selectedGenre,
                            onMovieClick = onMovieClick,
                            onDirectPlayClick = handlePlayRequest,
                            announcement = homeAnnouncement as String?
                        )
                        1 -> CategoryTabContent(
                            sections = movieSections,
                            filteredList = moviesListFiltered,
                            selectedGenre = selectedGenre,
                            onMovieClick = onMovieClick
                        )
                        2 -> CategoryTabContent(
                            sections = seriesSections,
                            filteredList = seriesListFiltered,
                            selectedGenre = selectedGenre,
                            onMovieClick = onMovieClick
                        )
                        3 -> ProfileScreenContent(
                            user = user,
                            watching = watchingContent,
                            saved = savedContent,
                            liked = likedContent,
                            watchLater = watchLaterContent,
                            finished = finishedContent,
                            totalHours = totalHours,
                            viewModel = viewModel,
                            onMovieClick = onMovieClick,
                            onDirectPlayClick = handlePlayRequest,
                            cambiosStatus = cambiosStatus,
                            onSupportClick = { showSupportDialog = true },
                            onVipClick = { showPremiumDialog = true },
                            onLanguageClick = { showLanguageDialog = true }
                        )
                    }
                }

                AnimatedVisibility(
                    visible = !isScrolling && !pagerState.isScrollInProgress && !isSearchActive && pagerState.currentPage in 0..2,
                    enter = fadeIn() + scaleIn(),
                    exit = fadeOut() + scaleOut(),
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(bottom = 90.dp, end = 16.dp)
                        .zIndex(10f)
                ) {
                    ExpandableGenreBubble(
                        selectedGenre = selectedGenre,
                        onGenreSelected = { viewModel.setSelectedGenre(it) }
                    )
                }

    val currentAccentHex by viewModel.selectedAccentColor.collectAsState()
    val accentColor = remember(currentAccentHex) {
        try {
            Color(android.graphics.Color.parseColor(currentAccentHex ?: "#E50914"))
        } catch (_: Exception) {
            Color(0xFFE50914)
        }
    }

                AnimatedVisibility(
                    visible = !isScrolling && !isSearchActive,
                    enter = fadeIn() + slideInVertically { it } + scaleIn(),
                    exit = fadeOut() + slideOutVertically { it } + scaleOut(),
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 16.dp, start = 12.dp, end = 12.dp)
                        .zIndex(15f)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        categories.forEachIndexed { index, (_, title) ->
                            val selected = pagerState.currentPage == index
                            Surface(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(24.dp))
                                    .clickable {
                                        coroutineScope.launch {
                                            pagerState.scrollToPage(index)
                                        }
                                    },
                                color = if (selected) accentColor.copy(alpha = 0.3f) else Color(0xFF141418).copy(alpha = 0.95f),
                                shape = RoundedCornerShape(24.dp),
                                border = if (selected) BorderStroke(1.5.dp, accentColor) else BorderStroke(1.dp, Color.White.copy(alpha = 0.15f)),
                                shadowElevation = 6.dp
                            ) {
                                Box(
                                    modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = title,
                                        color = if (selected) Color.White else Color.LightGray,
                                        fontSize = 12.sp,
                                        fontWeight = if (selected) FontWeight.Black else FontWeight.Bold,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Floating Refresh Button (Placado justo abajo de la barra superior, se oculta mientras el usuario scrollea)
        AnimatedVisibility(
            visible = !isScrolling && !pagerState.isScrollInProgress && !isSearchActive,
            enter = fadeIn() + scaleIn(),
            exit = fadeOut() + scaleOut(),
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(top = 115.dp, end = 16.dp)
                .zIndex(15f)
        ) {
            Surface(
                onClick = { viewModel.refreshData() },
                shape = CircleShape,
                color = Color(0xFF1E1E1E).copy(alpha = 0.95f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.8f)),
                shadowElevation = 8.dp,
                modifier = Modifier.size(40.dp)
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.fillMaxSize()
                ) {
                    Icon(
                        imageVector = Icons.Default.Refresh,
                        contentDescription = "Actualizar",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }

        // Top Bar
        if (!isSearchActive) {
            TopBarHeader(
                appTitle = appTitle,
                isLoading = isLoading,
                isRefreshing = isRefreshing,
                isVip = isVip,
                onSearchClick = { viewModel.onSearchActiveChange(true) },
                onVipClick = { showPremiumDialog = true },
                onSupportClick = { showSupportDialog = true },
                modifier = Modifier.zIndex(5f)
            )
        } else {
            TopSearchBar(
                searchQuery = searchQuery,
                onSearchQueryChange = { viewModel.onSearchQueryChange(it) },
                onSearchSubmit = { viewModel.submitSearchQuery(it) },
                onCloseClick = { viewModel.onSearchActiveChange(false) },
                modifier = Modifier.zIndex(20f)
            )
        }

        if (isSearchActive) {
            Box(modifier = Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.95f)).zIndex(15f)) {
                SearchContent(
                    query = searchQuery,
                    history = searchHistory,
                    results = searchResults,
                    viewModel = viewModel,
                    onQueryChange = { viewModel.onSearchQueryChange(it) },
                    onMovieClick = { movieId ->
                        viewModel.onSearchActiveChange(false)
                        onMovieClick(movieId)
                    },
                    onClearHistory = { viewModel.clearSearchHistory() }
                )
            }
        }

        if (showAuthDialog) {
            AuthDialog(
                isLoading = isLoadingAuth,
                error = error,
                onLogin = { e, p -> viewModel.login(e, p) { showAuthDialog = false } },
                onRegister = { u, e, p -> viewModel.register(u, e, p) { showAuthDialog = false } },
                onGuestLogin = { guestAlias ->
                    viewModel.continueAsGuest(guestAlias) {
                        showAuthDialog = false
                        val target = pendingMovieToPlay
                        if (target != null) {
                            pendingMovieToPlay = null
                            onDirectPlayClick(target)
                        }
                    }
                },
                onResetPassword = { email, callback ->
                    viewModel.sendPasswordResetEmail(email) { isSuccess, msg ->
                        callback(isSuccess, msg)
                    }
                },
                onDismiss = { 
                    showAuthDialog = false 
                    pendingMovieToPlay = null
                }
            )
        }

        if (showSupportDialog) {
            SupportDialog(
                onDismiss = { showSupportDialog = false }
            )
        }

        if (showPremiumDialog) {
            PremiumBenefitsDialog(
                onDismiss = { showPremiumDialog = false },
                onRequestPaymentMethods = {
                    showPremiumDialog = false
                    showSupportDialog = true
                }
            )
        }

        if (showLanguageDialog) {
            LanguageSelectionDialog(
                onDismiss = { showLanguageDialog = false }
            )
        }
        
        // Update Dialog
        if (updateConfig?.isUpdateAvailable == true && showUpdateDialog) {
            var expanded by remember { mutableStateOf(false) }
            val changelogBullets = listOf(
                "🚀 Transmisión a TV (Chromecast) 100% optimizada con metadatos y carátulas.",
                "⏳ Nueva sección diaria de 'Próximamente' con actualización automática.",
                "💬 Notificaciones de mensajes de soporte y chat en tiempo real.",
                "⚡ Optimización general de velocidad y estabilidad."
            )

            AlertDialog(
                onDismissRequest = { showUpdateDialog = false },
                title = { Text("¡Nueva versión v${updateConfig?.latestVersionName} disponible!", fontWeight = FontWeight.Black) },
                text = { 
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = "Se han implementado mejoras importantes en esta versión:",
                            lineHeight = 20.sp,
                            color = Color.LightGray
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        
                        Text(text = "• ${changelogBullets[0]}", color = Color.White, fontSize = 14.sp)

                        if (expanded) {
                            Spacer(modifier = Modifier.height(4.dp))
                            changelogBullets.drop(1).forEach { bullet ->
                                Text(text = "• $bullet", color = Color.White, fontSize = 14.sp)
                                Spacer(modifier = Modifier.height(2.dp))
                            }
                        }

                        Spacer(modifier = Modifier.height(6.dp))
                        TextButton(
                            onClick = { expanded = !expanded },
                            contentPadding = PaddingValues(0.dp)
                        ) {
                            Text(
                                text = if (expanded) "▲ Leer menos" else "▼ Leer más cambios",
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp
                            )
                        }

                        Spacer(modifier = Modifier.height(10.dp))
                        HorizontalDivider(color = Color.White.copy(alpha = 0.15f))
                        Spacer(modifier = Modifier.height(10.dp))

                        Text(
                            text = "💡 O si lo prefieres, puedes descargar la actualización directamente desde nuestra web oficial:",
                            fontSize = 12.sp,
                            color = Color.Gray,
                            lineHeight = 16.sp
                        )

                        Spacer(modifier = Modifier.height(6.dp))
                        OutlinedButton(
                            onClick = {
                                try {
                                    val webUrl = "https://cfilm.github.io/App.CFilm/"
                                    val intent = Intent(android.content.Intent.ACTION_VIEW, Uri.parse(webUrl)).apply {
                                        flags = android.content.Intent.FLAG_ACTIVITY_NEW_TASK
                                    }
                                    context.startActivity(intent)
                                } catch (_: Exception) {}
                                showUpdateDialog = false
                            },
                            modifier = Modifier.fillMaxWidth(),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.6f)),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.primary)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Language,
                                contentDescription = "Web",
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Descargar desde la Web", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        }
                    }
                },
                confirmButton = {
                    Button(
                        onClick = {
                            updateConfig?.updateUrl?.let { url ->
                                viewModel.startUpdate(url)
                            }
                            showUpdateDialog = false
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
                    ) {
                        Text("Actualizar Ahora", color = Color.Black, fontWeight = FontWeight.Bold)
                    }
                },
                dismissButton = {
                    if (updateConfig?.isForceUpdate == false) {
                        TextButton(onClick = { showUpdateDialog = false }) {
                            Text("Más tarde", color = Color.Gray)
                        }
                    }
                },
                containerColor = Color(0xFF1A1A1A),
                titleContentColor = Color.White,
                textContentColor = Color.LightGray
            )
        }

        // Error Update Dialog
        if (updateError != null) {
            AlertDialog(
                onDismissRequest = { viewModel.clearUpdateError() },
                title = { Text("Error de actualización", fontWeight = FontWeight.Bold, color = Color.White) },
                text = { Text(updateError ?: "", color = Color.LightGray) },
                confirmButton = {
                    Button(
                        onClick = { viewModel.clearUpdateError() },
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
                    ) {
                        Text("Aceptar", color = Color.Black, fontWeight = FontWeight.Bold)
                    }
                },
                containerColor = Color(0xFF1A1A1A),
                titleContentColor = Color.White,
                textContentColor = Color.LightGray
            )
        }

        // Blocking Update Progress Dialog
        if (isDownloading) {
            DownloadProgressDialog(downloadProgress = (downloadProgress * 100).toInt())
        }
    }
}

@Composable
fun HomeTabContent(
    sections: List<HomeSection>,
    filteredList: List<Movie>,
    selectedGenre: String?,
    onMovieClick: (Int) -> Unit,
    onDirectPlayClick: (Movie) -> Unit,
    announcement: String? = null
) {
    HomeSectionsContent(
        sections = sections,
        filteredList = filteredList,
        selectedGenre = selectedGenre,
        onMovieClick = onMovieClick,
        onDirectPlayClick = onDirectPlayClick,
        announcement = announcement
    )
}

@Composable
fun ProfileScreenContent(
    user: User?,
    watching: List<Movie>,
    saved: List<Movie>,
    liked: List<Movie>,
    watchLater: List<Movie>,
    finished: List<Movie>,
    totalHours: Long,
    viewModel: HomeViewModel,
    onMovieClick: (Int) -> Unit,
    onDirectPlayClick: (Movie) -> Unit,
    cambiosStatus: String,
    onSupportClick: () -> Unit,
    onVipClick: () -> Unit,
    onLanguageClick: () -> Unit
) {
    var selectedListCategory by remember { mutableStateOf<String?>(null) }
    
    BackHandler(enabled = selectedListCategory != null) {
        selectedListCategory = null
    }

    Box(modifier = Modifier.fillMaxSize()) {
        AnimatedContent(
            targetState = selectedListCategory,
            transitionSpec = {
                if (targetState != null) {
                    slideInHorizontally { it } + fadeIn() togetherWith slideOutHorizontally { -it } + fadeOut()
                } else {
                    slideInHorizontally { -it } + fadeIn() togetherWith slideOutHorizontally { it } + fadeOut()
                }
            },
            label = "ProfileContentTransition"
        ) { category ->
            if (category == null) {
                ProfileMainContent(
                    user = user,
                    watchingCount = watching.size,
                    likedCount = liked.size,
                    finishedCount = finished.size,
                    watchLaterCount = watchLater.size,
                    totalCount = watching.size + liked.size + finished.size + watchLater.size,
                    totalHours = totalHours,
                    onCategoryClick = { selectedListCategory = it },
                    viewModel = viewModel,
                    cambiosStatus = cambiosStatus,
                    onSupportClick = onSupportClick,
                    onVipClick = onVipClick,
                    onLanguageClick = onLanguageClick
                )
            } else {
                val listToShow = when(category) {
                    "Favoritos" -> liked
                    "Viendo" -> watching
                    "Terminados" -> finished
                    "Ver Después" -> watchLater
                    "Guardados" -> saved
                    else -> emptyList()
                }
                ProfileListDetail(
                    title = category,
                    items = listToShow,
                    onBack = { selectedListCategory = null },
                    onMovieClick = onMovieClick
                )
            }
        }
    }
}

@Composable
fun ProfileMainContent(
    user: User?,
    watchingCount: Int,
    likedCount: Int,
    finishedCount: Int,
    watchLaterCount: Int,
    totalCount: Int,
    totalHours: Long,
    onCategoryClick: (String) -> Unit,
    viewModel: HomeViewModel,
    cambiosStatus: String,
    onSupportClick: () -> Unit,
    onVipClick: () -> Unit,
    onLanguageClick: () -> Unit
) {
    val context = LocalContext.current
    val activity = context as Activity
    val launcher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        uri?.let { viewModel.updateAvatar(it.toString()) }
    }

    var showColorPicker by remember { mutableStateOf(false) }
    var showOfflineDownloadsDialog by remember { mutableStateOf(false) }

    if (showColorPicker) {
        ColorPickerDialog(
            currentAccent = viewModel.selectedAccentColor.collectAsState().value,
            onColorSelected = { viewModel.setAccentColor(it) },
            onDismiss = { showColorPicker = false }
        )
    }

    if (showOfflineDownloadsDialog) {
        OfflineDownloadsDialog(
            onDismiss = { showOfflineDownloadsDialog = false }
        )
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(top = 80.dp, bottom = 120.dp, start = 16.dp, end = 16.dp)
    ) {
        // 1. Header (Avatar, Username, Plan Badge, CFilm Premium Card)
        item {
            Column(modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Box(contentAlignment = Alignment.BottomEnd) {
                    Surface(modifier = Modifier.size(100.dp).clip(CircleShape).clickable { launcher.launch("image/*") }, color = Color.DarkGray) {
                        if (user?.profilePictureUri != null) {
                            AsyncImage(
                                model = ImageRequest.Builder(context).data(user.profilePictureUri).crossfade(true).build(),
                                contentDescription = null,
                                modifier = Modifier.fillMaxSize(),
                                contentScale = ContentScale.Crop
                            )
                        } else {
                            Icon(imageVector = Icons.Default.Person, contentDescription = null, modifier = Modifier.padding(20.dp), tint = Color.White)
                        }
                    }
                    Surface(modifier = Modifier.size(32.dp).clip(CircleShape).clickable { launcher.launch("image/*") }, color = MaterialTheme.colorScheme.primary, contentColor = Color.Black) {
                        Icon(imageVector = Icons.Default.Edit, contentDescription = stringResource(R.string.edit), modifier = Modifier.padding(8.dp).size(16.dp))
                    }
                }
                Text(
                    text = user?.username ?: stringResource(R.string.cfilm_user),
                    color = Color.White,
                    style = MaterialTheme.typography.headlineSmall,
                    modifier = Modifier.padding(top = 16.dp),
                    fontWeight = FontWeight.Bold
                )

                val isVip by viewModel.isVip.collectAsState()

                // Plan Badge
                Surface(
                    modifier = Modifier.padding(top = 8.dp),
                    color = if (isVip) Color(0xFFFFD700).copy(alpha = 0.15f) else Color.White.copy(alpha = 0.08f),
                    shape = RoundedCornerShape(20.dp),
                    border = BorderStroke(1.dp, if (isVip) Color(0xFFFFD700) else Color.White.copy(alpha = 0.15f))
                ) {
                    Text(
                        text = if (isVip) "Plan Premium" else stringResource(R.string.free_plan_general),
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                        color = if (isVip) Color(0xFFFFD700) else Color.LightGray,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                if (!isVip) {
                    // CFilm Premium Button / Card (Strictly Horizontal)
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 16.dp)
                            .clip(RoundedCornerShape(20.dp))
                            .clickable { onVipClick() },
                        shape = RoundedCornerShape(20.dp),
                        color = Color(0xFF1E1E1E),
                        border = BorderStroke(
                            1.5.dp,
                            Brush.horizontalGradient(listOf(Color(0xFFFFD700), Color(0xFFFFA000)))
                        )
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Surface(
                                    shape = CircleShape,
                                    color = Color(0xFFFFD700).copy(alpha = 0.2f),
                                    modifier = Modifier.size(44.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.Default.Star,
                                            contentDescription = null,
                                            tint = Color(0xFFFFD700),
                                            modifier = Modifier.size(24.dp)
                                        )
                                    }
                                }
                                Column {
                                    Text(
                                        text = "CFilm Premium",
                                        color = Color(0xFFFFD700),
                                        fontWeight = FontWeight.Black,
                                        fontSize = 16.sp
                                    )
                                    Text(
                                        text = stringResource(R.string.tap_to_see_vip_benefits),
                                        color = Color.Gray,
                                        fontSize = 12.sp
                                    )
                                }
                            }
                            Button(
                                onClick = onVipClick,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = Color(0xFFFFD700),
                                    contentColor = Color.Black
                                ),
                                shape = RoundedCornerShape(12.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                            ) {
                                Text(stringResource(R.string.see_benefits), fontWeight = FontWeight.Bold, fontSize = 12.sp)
                            }
                        }
                    }
                }
            }
        }

        // 2. Ajustes (Settings at top)
        item {
            Spacer(modifier = Modifier.height(16.dp))
            Text(text = stringResource(R.string.settings), color = Color.White, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, modifier = Modifier.padding(bottom = 8.dp))
            ProfileSettingItem(title = stringResource(R.string.language), icon = Icons.Default.Language, onClick = onLanguageClick)
            ProfileSettingItem(
                title = "Descargas Offline",
                icon = Icons.Default.FileDownload,
                onClick = {
                    showOfflineDownloadsDialog = true
                }
            )
            ProfileSettingItem(title = stringResource(R.string.support_and_report), icon = Icons.Default.SupportAgent, onClick = onSupportClick)
            ProfileSettingItem(title = stringResource(R.string.clear_cache), icon = Icons.Default.Delete, onClick = { viewModel.clearCache() })
            if (user?.isLoggedIn == true) {
                ProfileSettingItem(title = stringResource(R.string.logout), icon = Icons.AutoMirrored.Filled.ExitToApp, iconColor = Color.Red, textColor = Color.Red, onClick = { viewModel.logout() })
            }
        }

        // 3. Temas de la app (App Accent Color with '+' button for 30+ colors)
        item {
            Spacer(modifier = Modifier.height(24.dp))
            Text(text = stringResource(R.string.app_accent_color), color = Color.White, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Black, modifier = Modifier.padding(bottom = 16.dp))
            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = Color(0xFF1A1A1A),
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.1f))
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val colors = listOf(
                        stringResource(R.string.color_red) to "#E50914",
                        stringResource(R.string.color_blue) to "#00D2FF",
                        stringResource(R.string.color_green) to "#00E676",
                        stringResource(R.string.color_gold) to "#FFD700",
                        stringResource(R.string.color_purple) to "#9D50BB"
                    )
                    val currentAccent by viewModel.selectedAccentColor.collectAsState()

                    colors.forEach { (name, hex) ->
                        val isSelected = currentAccent == hex || (currentAccent == null && hex == "#E50914")
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.clickable { viewModel.setAccentColor(hex) }
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .background(Color(android.graphics.Color.parseColor(hex)))
                                    .let {
                                        if (isSelected) it.border(2.dp, Color.White, CircleShape) else it
                                    }
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(name, color = if (isSelected) Color.White else Color.Gray, fontSize = 11.sp)
                        }
                    }

                    // Botón '+' para más de 30 colores adicionales
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.clickable { showColorPicker = true }
                    ) {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(Color(0xFF2A2A2A))
                                .border(1.5.dp, Color.White.copy(alpha = 0.5f), CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Add,
                                contentDescription = "Más colores",
                                tint = Color.White,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Text("Más", color = Color.Gray, fontSize = 11.sp)
                    }
                }
            }
        }

        // 4. Mis Listas (My Lists at bottom)
        item {
            Spacer(modifier = Modifier.height(24.dp))
            Text(text = stringResource(R.string.my_lists), color = Color.White, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Black, modifier = Modifier.padding(bottom = 16.dp))
        }

        item {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    ProfileGridItem(title = stringResource(R.string.favorites), count = likedCount, icon = Icons.Rounded.Favorite, iconColor = Color(0xFFE50914), modifier = Modifier.weight(1f), onClick = { onCategoryClick("Favoritos") })
                    ProfileGridItem(title = stringResource(R.string.watching), count = watchingCount, icon = Icons.Rounded.PlayCircle, iconColor = Color(0xFF2196F3), modifier = Modifier.weight(1f), onClick = { onCategoryClick("Viendo") })
                }
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    ProfileGridItem(title = stringResource(R.string.finished), count = finishedCount, icon = Icons.Rounded.CheckCircle, iconColor = Color(0xFF4CAF50), modifier = Modifier.weight(1f), onClick = { onCategoryClick("Terminados") })
                    ProfileGridItem(title = stringResource(R.string.watch_later), count = watchLaterCount, icon = Icons.Rounded.WatchLater, iconColor = Color(0xFFFF9800), modifier = Modifier.weight(1f), onClick = { onCategoryClick("Ver Después") })
                }
            }
        }

        item {
            Spacer(modifier = Modifier.height(20.dp))
            Surface(modifier = Modifier.fillMaxWidth(), color = Color(0xFF1A1A1A), shape = RoundedCornerShape(20.dp)) {
                Row(modifier = Modifier.padding(24.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(text = totalCount.toString(), color = Color(0xFFE50914), fontSize = 24.sp, fontWeight = FontWeight.Black)
                        Text(text = stringResource(R.string.total_content), color = Color.Gray, fontSize = 12.sp)
                    }
                    Box(modifier = Modifier.width(1.dp).height(40.dp).background(Color.DarkGray).align(Alignment.CenterVertically))
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(text = "~$totalHours", color = Color(0xFFE50914), fontSize = 24.sp, fontWeight = FontWeight.Black)
                        Text(text = stringResource(R.string.approx_hours), color = Color.Gray, fontSize = 12.sp)
                    }
                }
            }
        }
    }
}

@Composable
fun ColorPickerDialog(
    currentAccent: String?,
    onColorSelected: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val extendedColors = listOf(
        "#E50914", "#FF1744", "#F50057", "#FF4081",
        "#D500F9", "#AA00FF", "#6200EE", "#304FFE",
        "#2979FF", "#00B0FF", "#00E5FF", "#1DE9B6",
        "#00E676", "#76FF03", "#C6FF00", "#FFEA00",
        "#FFC400", "#FF9100", "#FF3D00", "#FF6E40",
        "#8D6E63", "#B0BEC5", "#78909C", "#00ACC1",
        "#3949AB", "#8E24AA", "#D81B60", "#43A047",
        "#F4511E", "#6D4C41", "#FFD700", "#00D2FF"
    )

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .wrapContentHeight(),
            shape = RoundedCornerShape(24.dp),
            color = Color(0xFF141414),
            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.2f))
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = "Selecciona un color de acento",
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    fontSize = 18.sp
                )
                Spacer(modifier = Modifier.height(16.dp))
                LazyVerticalGrid(
                    columns = GridCells.Fixed(4),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 320.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(extendedColors) { hex ->
                        val isSelected = currentAccent == hex || (currentAccent == null && hex == "#E50914")
                        Box(
                            modifier = Modifier
                                .size(50.dp)
                                .clip(CircleShape)
                                .background(Color(android.graphics.Color.parseColor(hex)))
                                .clickable {
                                    onColorSelected(hex)
                                    onDismiss()
                                }
                                .let {
                                    if (isSelected) it.border(3.dp, Color.White, CircleShape) else it
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            if (isSelected) {
                                Icon(
                                    imageVector = Icons.Default.Check,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(24.dp)
                                )
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(20.dp))
                Button(
                    onClick = onDismiss,
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF262626)),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text("Cerrar", color = Color.White)
                }
            }
        }
    }
}

@Composable
fun LanguageSelectionDialog(
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val currentCode = LanguageManager.getCurrentLanguageCode(context)
    var selectedCode by remember { mutableStateOf(currentCode) }
    val primaryRed = Color(0xFFE50914)

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .wrapContentHeight()
                .padding(vertical = 16.dp),
            shape = RoundedCornerShape(28.dp),
            color = Color(0xFF141414),
            border = BorderStroke(1.dp, Brush.linearGradient(listOf(primaryRed.copy(0.4f), Color.Transparent)))
        ) {
            Column(
                modifier = Modifier
                    .padding(24.dp)
                    .fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = "¡Bienvenido a CFilm!",
                    color = Color.White,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Black,
                    textAlign = TextAlign.Center
                )

                Text(
                    text = "Elige tu idioma preferido para la aplicación:",
                    color = Color.Gray,
                    fontSize = 13.sp,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(top = 6.dp, bottom = 20.dp)
                )

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 380.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    LanguageManager.supportedLanguages.forEach { lang ->
                        val isSelected = lang.code == selectedCode
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .clickable { selectedCode = lang.code },
                            color = if (isSelected) primaryRed.copy(alpha = 0.15f) else Color(0xFF1C1C1C),
                            shape = RoundedCornerShape(16.dp),
                            border = BorderStroke(
                                if (isSelected) 2.dp else 1.dp,
                                if (isSelected) primaryRed else Color(0xFF333333)
                            )
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Text(text = lang.flagEmoji, fontSize = 22.sp)
                                    Text(
                                        text = lang.displayName,
                                        color = if (isSelected) primaryRed else Color.White,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                        fontSize = 15.sp
                                    )
                                }
                                if (isSelected) {
                                    Icon(
                                        imageVector = Icons.Default.Check,
                                        contentDescription = null,
                                        tint = primaryRed,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        }
                    }
                }

Spacer(modifier = Modifier.height(24.dp))

                Button(
                    onClick = {
                        LanguageManager.setAppLanguage(context, selectedCode)
                        onDismiss()
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp),
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = primaryRed,
                        contentColor = Color.White
                    )
                ) {
                    Text(
                        text = "Confirmar Idioma",
                        fontWeight = FontWeight.Black,
                        fontSize = 14.sp,
                        letterSpacing = 0.5.sp
                    )
                }
            }
        }
    }
}

@Composable
fun ProfileGridItem(title: String, count: Int, icon: ImageVector, iconColor: Color, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Surface(modifier = modifier.height(120.dp).clickable { onClick() }, color = Color(0xFF1A1A1A), shape = RoundedCornerShape(20.dp), border = BorderStroke(1.dp, Color.White.copy(alpha = 0.05f))) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.SpaceBetween) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(imageVector = icon, contentDescription = null, tint = iconColor, modifier = Modifier.size(24.dp))
                Spacer(Modifier.width(8.dp))
                Text(text = count.toString(), color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Black)
            }
            Text(text = title, color = Color.Gray, fontSize = 14.sp, fontWeight = FontWeight.Medium)
        }
    }
}

@Composable
fun ProfileSettingItem(title: String, icon: ImageVector, iconColor: Color = Color.Gray, textColor: Color = Color.White, onClick: () -> Unit) {
    ListItem(headlineContent = { Text(title, color = textColor) }, leadingContent = { Icon(icon, contentDescription = null, tint = iconColor) }, colors = ListItemDefaults.colors(containerColor = Color.Transparent), modifier = Modifier.clickable { onClick() })
}

@Composable
fun ProfileListDetail(title: String, items: List<Movie>, onBack: () -> Unit, onMovieClick: (Int) -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .padding(top = 105.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack, modifier = Modifier.size(36.dp)) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Volver", tint = Color.White)
            }
            Spacer(Modifier.width(8.dp))
            Text(
                text = title,
                color = Color.White,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Black
            )
        }
        Spacer(modifier = Modifier.height(4.dp))
        if (items.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(text = stringResource(R.string.nothing_here_yet), color = Color.Gray)
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Fixed(3),
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 120.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(items, key = { it.id }) { movie ->
                    MovieCardItem(movie, onClick = onMovieClick)
                }
            }
        }
    }
}
