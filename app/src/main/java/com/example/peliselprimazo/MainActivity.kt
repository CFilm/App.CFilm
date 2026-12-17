package com.cfilm.app

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.animation.core.EaseInOutQuart
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.NavController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.cfilm.app.data.AdsManager
import com.cfilm.app.ui.navigation.Screen
import com.cfilm.app.ui.screens.detail.DetailScreen
import com.cfilm.app.ui.screens.detail.DetailViewModel
import com.cfilm.app.ui.screens.home.HomeScreen
import com.cfilm.app.ui.screens.home.HomeViewModel
import com.cfilm.app.ui.screens.player.PlayerScreen
import com.cfilm.app.ui.screens.player.PlayerViewModel
import com.cfilm.app.ui.screens.splash.SplashScreen
import com.cfilm.app.ui.theme.CFilmTheme
import com.cfilm.app.ui.utils.DailyNotificationScheduler
import com.cfilm.app.ui.utils.NotificationHelper
import androidx.fragment.app.FragmentActivity
import dagger.hilt.android.AndroidEntryPoint
import java.net.URLEncoder
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : FragmentActivity() {

    override fun attachBaseContext(newBase: android.content.Context) {
        val localizedContext = com.cfilm.app.ui.utils.LanguageManager.applyLocaleToContext(newBase)
        super.attachBaseContext(localizedContext)
    }

    @Inject
    lateinit var adsManager: AdsManager

    @Inject
    lateinit var notificationHelper: NotificationHelper

    private var currentIntent by mutableStateOf<Intent?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Log.d("CFilmMain", "MainActivity onCreate started")
        
        try {
            adsManager.init(this)
            Log.d("CFilmMain", "AdsManager initialized successfully")
        } catch (e: Exception) {
            Log.e("CFilmMain", "Error initializing ads: ${e.message}", e)
        }

        try {
            DailyNotificationScheduler.scheduleDailyNotifications(this)
            notificationHelper.startUserSupportListener(this)
            com.cfilm.app.ui.utils.AdminNotificationHelper.startAdminRealtimeListener(this)
        } catch (e: Exception) {
            Log.e("CFilmMain", "Error starting listeners: ${e.message}")
        }
        
        currentIntent = intent
        enableEdgeToEdge()
        
        setContent {
            val homeViewModel: HomeViewModel = hiltViewModel()
            val updateConfig by homeViewModel.updateConfig.collectAsState()
            val userAccent by homeViewModel.selectedAccentColor.collectAsState()
            
            val primaryOverride = userAccent ?: updateConfig?.visualFlags?.get("ui_primary_color")
            val secondaryOverride = updateConfig?.visualFlags?.get("ui_secondary_color")

            CFilmTheme(
                primaryOverride = primaryOverride,
                secondaryOverride = secondaryOverride
            ) {
                RequestNotificationPermission()
                
                MainContent(
                    homeViewModel = homeViewModel, 
                    intent = currentIntent,
                    adsManager = adsManager
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        adsManager.onResume(this)
    }

    override fun onPause() {
        super.onPause()
        adsManager.onPause(this)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        currentIntent = intent
    }
}

@Composable
fun RequestNotificationPermission() {
    val context = LocalContext.current
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        val launcher = rememberLauncherForActivityResult(
            ActivityResultContracts.RequestPermission()
        ) { }
        SideEffect {
            if (ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) 
                != PackageManager.PERMISSION_GRANTED) {
                launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }
}

@Composable
fun MainContent(
    homeViewModel: HomeViewModel, 
    intent: Intent?,
    adsManager: AdsManager
) {
    val context = LocalContext.current
    val activity = context as ComponentActivity
    val navController = rememberNavController()
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route ?: ""
    val isPlayerVisible = currentRoute.startsWith("player")

    LaunchedEffect(intent) {
        intent?.let {
            val movieId = it.getIntExtra("MOVIE_ID", -1)
            if (movieId != -1) {
                navController.navigate(Screen.Detail.createRoute(movieId)) {
                    launchSingleTop = true
                }
            }
        }
    }

    Scaffold(containerColor = Color.Black) { innerPadding ->
        val finalPadding = if (isPlayerVisible) PaddingValues(0.dp) else innerPadding
        
        NavHost(
            navController = navController,
            startDestination = Screen.Splash.route,
            modifier = Modifier.padding(finalPadding),
            enterTransition = { slideInHorizontally(initialOffsetX = { it }, animationSpec = tween(400, easing = EaseInOutQuart)) + fadeIn(animationSpec = tween(400)) },
            exitTransition = { slideOutHorizontally(targetOffsetX = { -it / 3 }, animationSpec = tween(400, easing = EaseInOutQuart)) + fadeOut(animationSpec = tween(400)) },
            popEnterTransition = { slideInHorizontally(initialOffsetX = { -it / 3 }, animationSpec = tween(400, easing = EaseInOutQuart)) + fadeIn(animationSpec = tween(400)) },
            popExitTransition = { slideOutHorizontally(targetOffsetX = { it }, animationSpec = tween(400, easing = EaseInOutQuart)) + fadeOut(animationSpec = tween(400)) }
        ) {
            composable(Screen.Splash.route) {
                SplashScreen(
                    onAnimationFinished = {
                        navController.navigate(Screen.Home.route) {
                            popUpTo(Screen.Splash.route) { inclusive = true }
                        }
                    }
                )
            }

            composable(Screen.Home.route) {
                HomeScreen(
                    viewModel = homeViewModel,
                    onMovieClick = { movieId -> navController.navigate(Screen.Detail.createRoute(movieId)) },
                    onDirectPlayClick = { movie ->
                        movie.serverLinks.firstOrNull()?.let { link ->
                            homeViewModel.prefetchStream(link.serverName, link.fileId)
                            adsManager.showRewardedVideoForContent(activity, movie.contentType) {
                                navController.navigateToPlayer(link.serverName, link.fileId, movie.id)
                            }
                        }
                    }
                )
            }

            composable(
                route = Screen.Detail.route,
                arguments = listOf(navArgument("movieId") { type = NavType.IntType })
            ) { backStackEntry ->
                val movieId = backStackEntry.arguments?.getInt("movieId") ?: 0
                val detailViewModel: DetailViewModel = hiltViewModel()
                DetailScreen(
                    viewModel = detailViewModel,
                    onBack = { navController.popBackStack() },
                    onPlay = { server, fileId -> 
                        detailViewModel.prefetchStream(server, fileId)
                        val currentMovie = (detailViewModel.uiState.value as? com.cfilm.app.ui.screens.detail.DetailUiState.Success)?.movie
                        adsManager.showRewardedVideoForContent(activity, currentMovie?.contentType) {
                            navController.navigateToPlayer(server, fileId, movieId)
                        }
                    },
                    onMovieClick = { newId ->
                        navController.navigate(Screen.Detail.createRoute(newId))
                    }
                )
            }

            composable(
                route = Screen.Player.route,
                arguments = listOf(
                    navArgument("serverName") { type = NavType.StringType },
                    navArgument("fileId") { type = NavType.StringType },
                    navArgument("movieId") { type = NavType.IntType },
                    navArgument("videoUrl") { 
                        type = NavType.StringType
                        nullable = true
                        defaultValue = null
                    },
                    navArgument("adUrl") { 
                        type = NavType.StringType
                        nullable = true
                        defaultValue = null
                    }
                )
            ) { 
                val playerViewModel: PlayerViewModel = hiltViewModel()
                PlayerScreen(
                    viewModel = playerViewModel,
                    adsManager = adsManager,
                    onBack = { navController.popBackStack() }
                )
            }
        }
    }
}

private fun NavController.navigateToPlayer(server: String, fileId: String, movieId: Int, videoUrl: String? = null, adUrl: String? = null) {
    try {
        val encodedId = URLEncoder.encode(fileId, "UTF-8")
        val encodedVideoUrl = videoUrl?.let { URLEncoder.encode(it, "UTF-8") }
        val encodedAdUrl = adUrl?.let { URLEncoder.encode(it, "UTF-8") }
        navigate(Screen.Player.createRoute(server, encodedId, movieId, encodedVideoUrl, encodedAdUrl))
    } catch (e: Exception) {
        Log.e("Navigation", "Error encoding parameters", e)
    }
}
