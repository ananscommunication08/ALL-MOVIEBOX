package com.example

import android.content.pm.ActivityInfo
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import androidx.lifecycle.lifecycleScope
import coil.Coil
import coil.ImageLoader
import coil.disk.DiskCache
import coil.memory.MemoryCache
import com.example.ui.home.HomeScreen
import com.example.ui.home.HomeViewModel
import com.example.ui.splash.SplashScreen
import com.example.ui.theme.ClayTheme
import com.example.ui.theme.ClayThemePrefs
import com.example.ui.theme.MyApplicationTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.ConnectionPool
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

class MainActivity : ComponentActivity() {

    private val homeViewModel: HomeViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            splashScreen.setOnExitAnimationListener { splashScreenView ->
                splashScreenView.remove()
            }
        }
        val isTv = com.example.util.DeviceUtils.isAndroidTv(applicationContext)
        val initialDarkTheme = isTv || ClayThemePrefs.isDarkTheme(applicationContext)
        window.setBackgroundDrawable(
            android.graphics.drawable.ColorDrawable(
                if (initialDarkTheme) 0xFF161724.toInt() else 0xFFEFEAFF.toInt()
            )
        )
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        enableEdgeToEdge()

        if (isTv) {
            try {
                requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            } catch (_: Exception) {}
        } else {
            try {
                requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
            } catch (_: Exception) {}
        }

        val shouldOpenDownloadsOnLaunch = intent?.getBooleanExtra("open_downloads", false) == true

        // Always fetch brand-new Lookr & MovieBox API tokens on every cold app open.
        refreshApiTokensOnLifecycle(forceRefresh = true)

        setContent {
            val context = LocalContext.current
            var isDarkTheme by remember {
                mutableStateOf(initialDarkTheme)
            }

            val view = LocalView.current
            if (!view.isInEditMode) {
                SideEffect {
                    val controller = WindowCompat.getInsetsController(window, view)
                    controller.isAppearanceLightStatusBars = !isDarkTheme
                    controller.isAppearanceLightNavigationBars = !isDarkTheme
                }
            }

            MyApplicationTheme(darkTheme = isDarkTheme) {
                val clay = ClayTheme.colors
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = clay.canvas
                ) {
                    var isMainContentMounted by remember { mutableStateOf(false) }
                    var isSplashVisible by remember { mutableStateOf(true) }
                    var minSplashElapsed by remember { mutableStateOf(false) }
                    var updateInfo by remember { mutableStateOf<com.example.data.updater.AppUpdateInfo?>(null) }

                    // Guarantee Frame 1 draws SplashScreen immediately before any ViewModel, JSON/disk, or HomeScreen work
                    LaunchedEffect(Unit) {
                        withFrameNanos { }
                        withContext(Dispatchers.IO) {
                            com.example.data.repository.WatchHistoryManager.init(applicationContext)
                            com.example.data.repository.RecentSearchesManager.init(applicationContext)
                            ensureImageLoaderConfigured(applicationContext, isTv)
                        }
                        if (shouldOpenDownloadsOnLaunch) {
                            homeViewModel.openDownloads()
                        }
                        isMainContentMounted = true

                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            if (checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
                                requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), 101)
                            }
                        }
                    }

                    LaunchedEffect(Unit) {
                        delay(950)
                        minSplashElapsed = true
                    }

                    LaunchedEffect(isMainContentMounted) {
                        if (!isMainContentMounted) return@LaunchedEffect
                        try {
                            val info = com.example.data.updater.AppUpdateManager.checkForUpdates()
                            if (info.hasUpdate) {
                                updateInfo = info
                            }
                        } catch (_: Exception) {}
                    }

                    val isHomeLoading = if (isMainContentMounted) {
                        homeViewModel.uiState.collectAsState().value.isLoading
                    } else {
                        true
                    }

                    LaunchedEffect(minSplashElapsed, isHomeLoading, updateInfo) {
                        if (updateInfo?.hasUpdate == true) {
                            isSplashVisible = false
                        } else if (minSplashElapsed) {
                            if (isHomeLoading) {
                                delay(250)
                            }
                            isSplashVisible = false
                        }
                    }

                    Box(modifier = Modifier.fillMaxSize()) {
                        if (isMainContentMounted) {
                            HomeScreen(
                                viewModel = homeViewModel,
                                isDarkTheme = isDarkTheme,
                                onToggleTheme = {
                                    val next = !isDarkTheme
                                    isDarkTheme = next
                                    ClayThemePrefs.setDarkTheme(context, next)
                                }
                            )
                        }

                        AnimatedVisibility(
                            visible = isSplashVisible,
                            enter = fadeIn(),
                            exit = fadeOut(animationSpec = tween(300))
                        ) {
                            SplashScreen()
                        }

                        updateInfo?.let { info ->
                            if (info.hasUpdate) {
                                com.example.ui.components.MandatoryUpdateDialog(
                                    updateInfo = info,
                                    onOpenUpdateLink = {
                                        try {
                                            val targetUrl = info.downloadUrl.ifBlank {
                                                "https://github.com/ananscommunication08/ALL-MOVIEBOX/releases/tag/release"
                                            }
                                            val browserIntent = android.content.Intent(
                                                android.content.Intent.ACTION_VIEW,
                                                android.net.Uri.parse(targetUrl)
                                            ).apply {
                                                flags = android.content.Intent.FLAG_ACTIVITY_NEW_TASK
                                            }
                                            context.startActivity(browserIntent)
                                        } catch (e: Exception) {
                                            try {
                                                val fallbackIntent = android.content.Intent(
                                                    android.content.Intent.ACTION_VIEW,
                                                    android.net.Uri.parse("https://github.com/ananscommunication08/ALL-MOVIEBOX/releases/tag/release")
                                                ).apply {
                                                    flags = android.content.Intent.FLAG_ACTIVITY_NEW_TASK
                                                }
                                                context.startActivity(fallbackIntent)
                                            } catch (_: Exception) {}
                                        }
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    override fun onRestart() {
        super.onRestart()
        // Always fetch brand-new Lookr & MovieBox API tokens whenever app restarts from background.
        refreshApiTokensOnLifecycle(forceRefresh = true)
    }

    private fun refreshApiTokensOnLifecycle(forceRefresh: Boolean) {
        lifecycleScope.launch(Dispatchers.IO) {
            try {
                com.example.data.api.MovieBoxApiClient.refreshSessionTokens(
                    context = applicationContext,
                    forceRefresh = forceRefresh
                )
            } catch (_: Exception) {}
        }
    }

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.getBooleanExtra("open_downloads", false)) {
            homeViewModel.openDownloads()
        }
    }

    companion object {
        @Volatile
        private var isImageLoaderConfigured = false

        @Synchronized
        fun ensureImageLoaderConfigured(appContext: android.content.Context, isTv: Boolean) {
            if (isImageLoaderConfigured) return
            isImageLoaderConfigured = true

            val imageDispatcher = okhttp3.Dispatcher().apply {
                maxRequests = if (isTv) 32 else 24
                maxRequestsPerHost = if (isTv) 10 else 8
            }
            val imageOkHttpClient = OkHttpClient.Builder()
                .dispatcher(imageDispatcher)
                .protocols(listOf(okhttp3.Protocol.HTTP_2, okhttp3.Protocol.HTTP_1_1))
                .connectionPool(ConnectionPool(10, 5, TimeUnit.MINUTES))
                .connectTimeout(5, TimeUnit.SECONDS)
                .readTimeout(10, TimeUnit.SECONDS)
                .retryOnConnectionFailure(true)
                .build()

            val imageLoader = ImageLoader.Builder(appContext)
                .okHttpClient(imageOkHttpClient)
                .fetcherDispatcher(kotlinx.coroutines.Dispatchers.IO.limitedParallelism(if (isTv) 12 else 10))
                .decoderDispatcher(kotlinx.coroutines.Dispatchers.Default.limitedParallelism(if (isTv) 4 else 4))
                .bitmapFactoryMaxParallelism(if (isTv) 4 else 4)
                .components {
                    add(coil.decode.SvgDecoder.Factory())
                }
                .memoryCache {
                    MemoryCache.Builder(appContext)
                        .maxSizePercent(if (isTv) 0.22 else 0.25)
                        .strongReferencesEnabled(true)
                        .build()
                }
                .diskCache {
                    DiskCache.Builder()
                        .directory(appContext.cacheDir.resolve("image_cache"))
                        .maxSizeBytes(250L * 1024 * 1024)
                        .build()
                }
                .allowRgb565(true)
                .allowHardware(true)
                .crossfade(false)
                .respectCacheHeaders(false)
                .build()
            Coil.setImageLoader(imageLoader)
        }
    }
}
