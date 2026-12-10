package com.example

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
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import coil.Coil
import coil.ImageLoader
import coil.disk.DiskCache
import coil.memory.MemoryCache
import com.example.ui.home.HomeScreen
import com.example.ui.home.HomeViewModel
import com.example.ui.splash.SplashScreen
import com.example.ui.theme.DarkBackground
import com.example.ui.theme.MyApplicationTheme
import kotlinx.coroutines.delay
import okhttp3.Cache
import okhttp3.ConnectionPool
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

class MainActivity : ComponentActivity() {

    private val homeViewModel: HomeViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Keep screen always on while the app is active
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        enableEdgeToEdge()

        // Request POST_NOTIFICATIONS permission for Android 13+ background download alerts
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
            if (checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
                requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), 101)
            }
        }

        if (intent?.getBooleanExtra("open_downloads", false) == true) {
            homeViewModel.openDownloads()
        }

        com.example.data.repository.WatchHistoryManager.init(applicationContext)
        com.example.data.repository.RecentSearchesManager.init(applicationContext)

        // Configure ultra-high-performance Coil ImageLoader for instantaneous image rendering
        val imageDispatcher = okhttp3.Dispatcher().apply {
            maxRequests = 96
            maxRequestsPerHost = 32
        }
        val imageOkHttpClient = OkHttpClient.Builder()
            .dispatcher(imageDispatcher)
            .connectionPool(ConnectionPool(32, 5, TimeUnit.MINUTES))
            .connectTimeout(6, TimeUnit.SECONDS)
            .readTimeout(12, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .cache(Cache(applicationContext.cacheDir.resolve("http_image_cache"), 200L * 1024 * 1024))
            .build()

        val isTv = com.example.util.DeviceUtils.isAndroidTv(applicationContext)
        if (isTv) {
            try {
                requestedOrientation = android.content.pm.ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            } catch (_: Exception) {}
        } else {
            try {
                requestedOrientation = android.content.pm.ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
            } catch (_: Exception) {}
        }
        val imageLoader = ImageLoader.Builder(applicationContext)
            .okHttpClient(imageOkHttpClient)
            .fetcherDispatcher(kotlinx.coroutines.Dispatchers.IO.limitedParallelism(32))
            .decoderDispatcher(kotlinx.coroutines.Dispatchers.Default.limitedParallelism(8))
            .bitmapFactoryMaxParallelism(8)
            .components {
                add(coil.decode.SvgDecoder.Factory())
            }
            .memoryCache {
                MemoryCache.Builder(applicationContext)
                    .maxSizePercent(if (isTv) 0.22 else 0.35)
                    .strongReferencesEnabled(true)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(applicationContext.cacheDir.resolve("image_cache"))
                    .maxSizeBytes(250L * 1024 * 1024)
                    .build()
            }
            .allowRgb565(true)
            .allowHardware(true)
            .crossfade(false)
            .respectCacheHeaders(false)
            .build()
        Coil.setImageLoader(imageLoader)

        setContent {
            MyApplicationTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = DarkBackground
                ) {
                    val uiState by homeViewModel.uiState.collectAsState()
                    var isSplashVisible by remember { mutableStateOf(true) }
                    var updateInfo by remember { mutableStateOf<com.example.data.updater.AppUpdateInfo?>(null) }
                    val downloadState by com.example.data.updater.AppUpdateManager.downloadState.collectAsState()
                    val coroutineScope = androidx.compose.runtime.rememberCoroutineScope()
                    val context = androidx.compose.ui.platform.LocalContext.current

                    // Check for updates on startup
                    LaunchedEffect(Unit) {
                        try {
                            val info = com.example.data.updater.AppUpdateManager.checkForUpdates()
                            if (info.hasUpdate) {
                                updateInfo = info
                            }
                        } catch (_: Exception) {}
                    }

                    // Handle splash duration
                    LaunchedEffect(uiState.isLoading, updateInfo) {
                        if (updateInfo?.hasUpdate == true) {
                            // If update is needed, transition immediately so update dialog is shown
                            isSplashVisible = false
                        } else if (!uiState.isLoading) {
                            delay(180)
                            isSplashVisible = false
                        } else {
                            delay(500)
                            isSplashVisible = false
                        }
                    }

                    Box(modifier = Modifier.fillMaxSize()) {
                        // Main home screen loads in background
                        HomeScreen(viewModel = homeViewModel)

                        // Splash screen overlay with elegant fade out
                        AnimatedVisibility(
                            visible = isSplashVisible,
                            enter = fadeIn(),
                            exit = fadeOut(animationSpec = tween(300))
                        ) {
                            SplashScreen()
                        }

                        // Mandatory Update Dialog - Blocks old version if update is available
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

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.getBooleanExtra("open_downloads", false)) {
            homeViewModel.openDownloads()
        }
    }
}
