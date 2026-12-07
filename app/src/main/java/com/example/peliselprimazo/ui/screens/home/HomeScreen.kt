package com.cfilm.app.ui.screens.home

import android.app.Activity
import android.net.Uri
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.cfilm.app.R
import com.cfilm.app.ui.utils.LanguageManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.cfilm.app.domain.model.Movie
import com.cfilm.app.domain.model.User
import com.cfilm.app.ui.components.*
import com.cfilm.app.ui.screens.home.components.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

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

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.checkPendingInstall()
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

    // Interceptar el botón Atrás del sistema para no cerrar la app al buscar o filtrar
    BackHandler(enabled = isSearchActive || selectedGenre != null || pagerState.currentPage != 0) {
        when {
            isSearchActive -> viewModel.onSearchActiveChange(false)
            selectedGenre != null -> viewModel.setSelectedGenre(null)
            pagerState.currentPage != 0 -> {
                coroutineScope.launch {
                    pagerState.animateScrollToPage(0)
                }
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

    Box(modifier = Modifier.fillMaxSize().background(Color.Black)) {
        if (uiState is HomeUiState.Error) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp)
                    .zIndex(20f)
                    .background(Color.Red.copy(alpha = 0.9f), RoundedCornerShape(12.dp))
                    .padding(16.dp)
                    .align(Alignment.TopCenter),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Error de red o carga: ${(uiState as HomeUiState.Error).message}",
                        color = Color.White,
                        style = MaterialTheme.typography.bodyMedium,
                        textAlign = TextAlign.Center
                    )
                    Button(
                        onClick = { viewModel.refreshData(isFirstLoad = true) },
                        colors = ButtonDefaults.buttonColors(containerColor = Color.Black)
                    ) {
                        Text("Inténtalo de nuevo", color = Color.White, fontWeight = FontWeight.Bold)
                    }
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
                if (isSearchActive) {
                    SearchContent(
                        query = searchQuery,
                        history = searchHistory,
                        results = searchResults,
                        viewModel = viewModel,
                        onQueryChange = { viewModel.onSearchQueryChange(it) },
                        onMovieClick = onMovieClick,
                        onClearHistory = { viewModel.clearSearchHistory() }
                    )
                } else {
                    HorizontalPager(
                        state = pagerState,
                        modifier = Modifier.fillMaxSize(),
                        userScrollEnabled = true,
                        beyondViewportPageCount = 1
                    ) { page ->
                        Box(modifier = Modifier.fillMaxSize()) {
                            when (page) {
                                0 -> HomeSectionsContent(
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
                                    onSupportClick = { showSupportDialog = true }
                                )
                            }
                        }
                    }
                }
            }
        }

        // Top Bar
        if (!isSearchActive) {
            TopBarHeader(
                appTitle = appTitle,
                isLoading = isLoading,
                isRefreshing = isRefreshing,
                onSearchClick = { viewModel.onSearchActiveChange(true) },
                onSupportClick = { showSupportDialog = true },
                modifier = Modifier.zIndex(5f)
            )
        } else {
            TopSearchBar(
                searchQuery = searchQuery,
                onSearchQueryChange = { viewModel.onSearchQueryChange(it) },
                onSearchSubmit = { viewModel.submitSearchQuery(it) },
                onCloseClick = { viewModel.onSearchActiveChange(false) },
                modifier = Modifier.zIndex(5f)
            )
        }

        // Overlay central para pre-extracción de video
        AnimatedVisibility(
            visible = isPreloading,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.zIndex(100f)
        ) {
            Box(modifier = Modifier.fillMaxSize().background(Color.Black).clickable(enabled = false) {}, contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    ParticleLoading(size = 200.dp)
                    Spacer(modifier = Modifier.height(24.dp))
                    Text(
                        loadingText,
                        color = Color.White.copy(alpha = 0.7f),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        // BURBUJA EXPANDIBLE DE GÉNEROS (Arriba de la barra inferior / 'Perfil')
        if (!isSearchActive && pagerState.currentPage in 0..2) {
            ExpandableGenreBubble(
                selectedGenre = selectedGenre,
                onGenreSelected = { viewModel.setSelectedGenre(it) },
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .navigationBarsPadding()
                    .padding(bottom = 85.dp, end = 16.dp)
                    .zIndex(15f)
            )
        }

        // BARRA INFERIOR (Bottom navigation - Floating Bubbles)
        if (!isSearchActive) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(bottom = 20.dp, start = 16.dp, end = 16.dp)
                    .zIndex(10f), 
                contentAlignment = Alignment.Center
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    categories.forEachIndexed { index, pair ->
                        CategoryBubbleItem(
                            label = pair.second,
                            selected = pagerState.currentPage == index,
                            onClick = {
                                coroutineScope.launch {
                                    pagerState.scrollToPage(index)
                                }
                            }
                        )
                    }
                }
            }
        }

        if (showAuthDialog) {
            AuthDialog(
                isLoading = isLoadingAuth,
                error = error,
                onLogin = { e, p -> viewModel.login(e, p) { } },
                onRegister = { u, e, p -> viewModel.register(u, e, p) { } },
                onGuestLogin = {
                    viewModel.continueAsGuest {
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
        
        // Update Dialog
        if (updateConfig?.isUpdateAvailable == true && showUpdateDialog) {
            AlertDialog(
                onDismissRequest = { showUpdateDialog = false },
                title = { Text("¡Nueva versión disponible!", fontWeight = FontWeight.Black) },
                text = { 
                    Text(
                        text = "Hay una actualización disponible (v${updateConfig?.latestVersionName}) de CFilm con mejoras y nuevas funciones. ¿Quieres descargarla e instalarla ahora?",
                        lineHeight = 20.sp
                    ) 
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
    onSupportClick: () -> Unit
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
                    onSupportClick = onSupportClick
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
    onSupportClick: () -> Unit
) {
    val context = LocalContext.current
    val activity = context as Activity
    val launcher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        uri?.let { viewModel.updateAvatar(it.toString()) }
    }

    var showPremiumDialog by remember { mutableStateOf(false) }
    var showLanguageDialog by remember { mutableStateOf(false) }

    if (showPremiumDialog) {
        PremiumBenefitsDialog(
            onDismiss = { showPremiumDialog = false }
        )
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(top = 80.dp, bottom = 120.dp, start = 16.dp, end = 16.dp)
    ) {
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

                // Plan Badge
                Surface(
                    modifier = Modifier.padding(top = 8.dp),
                    color = Color.White.copy(alpha = 0.08f),
                    shape = RoundedCornerShape(20.dp),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.15f))
                ) {
                    Text(
                        text = stringResource(R.string.free_plan_general),
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                        color = Color.LightGray,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                // CFilm Premium Button / Card (Hidden for now)
                if (false) {
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 16.dp)
                            .clickable { showPremiumDialog = true },
                        shape = RoundedCornerShape(20.dp),
                        color = Color(0xFF1E1E1E),
                        border = BorderStroke(
                            1.5.dp,
                            Brush.horizontalGradient(listOf(Color(0xFFFFD700), Color(0xFFFFA000)))
                        )
                    ) {
                        Row(
                            modifier = Modifier.padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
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
                                onClick = { showPremiumDialog = true },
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
                }
            }
            Spacer(modifier = Modifier.height(16.dp))
        }

        item {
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

        item {
            Spacer(modifier = Modifier.height(32.dp))
            Text(text = stringResource(R.string.settings), color = Color.White, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, modifier = Modifier.padding(bottom = 8.dp))
            ProfileSettingItem(title = stringResource(R.string.language), icon = Icons.Default.Language, onClick = { showLanguageDialog = true })
            ProfileSettingItem(title = stringResource(R.string.support_and_report), icon = Icons.Default.SupportAgent, onClick = onSupportClick)
            ProfileSettingItem(title = stringResource(R.string.clear_cache), icon = Icons.Default.Delete, onClick = { viewModel.clearCache() })
            if (user?.isLoggedIn == true) {
                ProfileSettingItem(title = stringResource(R.string.logout), icon = Icons.AutoMirrored.Filled.ExitToApp, iconColor = Color.Red, textColor = Color.Red, onClick = { viewModel.logout() })
            }
        }
    }

    if (showLanguageDialog) {
        LanguageSelectionDialog(
            onDismiss = { showLanguageDialog = false }
        )
    }
}

@Composable
fun LanguageSelectionDialog(
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val currentCode = LanguageManager.getCurrentLanguageCode(context)

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF1E1E1E),
        title = {
            Text(
                text = stringResource(R.string.select_language),
                color = Color.White,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                LanguageManager.supportedLanguages.forEach { lang ->
                    val isSelected = lang.code == currentCode
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (isSelected) Color(0xFFE50914).copy(alpha = 0.2f) else Color.Transparent)
                            .clickable {
                                LanguageManager.setAppLanguage(context, lang.code)
                                onDismiss()
                            }
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(text = lang.flagEmoji, fontSize = 20.sp)
                            Spacer(Modifier.width(12.dp))
                            Text(
                                text = lang.displayName,
                                color = if (isSelected) Color(0xFFE50914) else Color.White,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                            )
                        }
                        if (isSelected) {
                            Icon(
                                imageVector = Icons.Default.Check,
                                contentDescription = null,
                                tint = Color(0xFFE50914)
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.cancel), color = Color.Gray)
            }
        }
    )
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
    Column(modifier = Modifier.fillMaxSize().background(Color.Black)) {
        Row(modifier = Modifier.statusBarsPadding().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Volver", tint = Color.White) }
            Spacer(Modifier.width(8.dp))
            Text(text = title, color = Color.White, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Black)
        }
        if (items.isEmpty()) { Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text(text = stringResource(R.string.nothing_here_yet), color = Color.Gray) } } else {
            LazyVerticalGrid(columns = GridCells.Fixed(3), modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                items(items, key = { it.id }) { movie -> MovieCardItem(movie, onClick = onMovieClick) }
            }
        }
    }
}
