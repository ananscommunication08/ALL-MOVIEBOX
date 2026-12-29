package com.aistudio.moviebox.rust

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import com.aistudio.moviebox.rust.data.CastActor
import com.aistudio.moviebox.rust.data.DownloadStore
import com.aistudio.moviebox.rust.data.HomeSection
import com.aistudio.moviebox.rust.data.MovieItem
import com.aistudio.moviebox.rust.ui.ActorScreen
import com.aistudio.moviebox.rust.ui.CollectionScreen
import com.aistudio.moviebox.rust.ui.DetailPlayerScreen
import com.aistudio.moviebox.rust.ui.DownloadsScreen
import com.aistudio.moviebox.rust.ui.EmeraldAccent
import com.aistudio.moviebox.rust.ui.HomeScreen
import com.aistudio.moviebox.rust.ui.MovieBoxRustTheme
import com.aistudio.moviebox.rust.ui.ObsidianBg
import com.aistudio.moviebox.rust.ui.ObsidianSurface
import com.aistudio.moviebox.rust.ui.ProfileScreen
import com.aistudio.moviebox.rust.ui.SearchScreen
import com.aistudio.moviebox.rust.ui.SplashScreen
import com.aistudio.moviebox.rust.ui.TextMuted

private sealed class RustRoute {
    data object Main : RustRoute()
    data object Search : RustRoute()
    data class Collection(val section: HomeSection) : RustRoute()
    data class Detail(val movie: MovieItem, val localFilePath: String? = null) : RustRoute()
    data class Actor(val actor: CastActor) : RustRoute()
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        DownloadStore.init(this)

        setContent {
            MovieBoxRustTheme {
                var showSplash by remember { mutableStateOf(true) }
                if (showSplash) {
                    SplashScreen(onFinished = { showSplash = false })
                } else {
                    MovieBoxRustApp()
                }
            }
        }
    }
}

@Composable
private fun MovieBoxRustApp() {
    var selectedBottomTab by remember { mutableIntStateOf(0) }
    var stack by remember { mutableStateOf<List<RustRoute>>(listOf(RustRoute.Main)) }
    val current = stack.last()

    fun push(route: RustRoute) {
        stack = stack + route
    }

    fun pop() {
        if (stack.size > 1) stack = stack.dropLast(1)
    }

    BackHandler(enabled = stack.size > 1) {
        pop()
    }

    when (current) {
        is RustRoute.Main -> {
            Scaffold(
                containerColor = ObsidianBg,
                bottomBar = {
                    NavigationBar(
                        containerColor = ObsidianSurface,
                        modifier = Modifier.navigationBarsPadding()
                    ) {
                        val navItems = listOf(
                            Triple(0, "Home", Icons.Rounded.Home),
                            Triple(1, "Search", Icons.Rounded.Search),
                            Triple(2, "Downloads", Icons.Rounded.CloudDownload),
                            Triple(3, "Me", Icons.Rounded.Person)
                        )
                        navItems.forEach { (idx, label, icon) ->
                            NavigationBarItem(
                                selected = selectedBottomTab == idx,
                                onClick = { selectedBottomTab = idx },
                                icon = { Icon(icon, contentDescription = label) },
                                label = { Text(label) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = EmeraldAccent,
                                    selectedTextColor = EmeraldAccent,
                                    unselectedIconColor = TextMuted,
                                    unselectedTextColor = TextMuted,
                                    indicatorColor = Color.Transparent
                                )
                            )
                        }
                    }
                }
            ) { innerPadding ->
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    when (selectedBottomTab) {
                        0 -> HomeScreen(
                            onOpenSearch = { push(RustRoute.Search) },
                            onOpenMovie = { push(RustRoute.Detail(it)) },
                            onOpenCollection = { push(RustRoute.Collection(it)) }
                        )
                        1 -> SearchScreen(
                            onBack = { selectedBottomTab = 0 },
                            onOpenMovie = { push(RustRoute.Detail(it)) }
                        )
                        2 -> DownloadsScreen(
                            onPlayOffline = { dl ->
                                push(
                                    RustRoute.Detail(
                                        movie = MovieItem(
                                            id = dl.subjectId,
                                            title = dl.title,
                                            posterUrl = dl.posterUrl,
                                            backdropUrl = dl.posterUrl,
                                            rating = "",
                                            year = "",
                                            genre = "Offline",
                                            country = "",
                                            cornerBadge = dl.resolution,
                                            description = "Downloaded offline file",
                                            detailPath = "",
                                            isSeries = false,
                                            isShort = false,
                                            durationSeconds = 0L,
                                            rank = 0,
                                            subjectType = 1
                                        ),
                                        localFilePath = dl.filePath
                                    )
                                )
                            }
                        )
                        3 -> ProfileScreen(onOpenDownloads = { selectedBottomTab = 2 })
                    }
                }
            }
        }
        is RustRoute.Search -> {
            Box(Modifier.fillMaxSize().background(ObsidianBg).statusBarsPadding()) {
                SearchScreen(onBack = { pop() }, onOpenMovie = { push(RustRoute.Detail(it)) })
            }
        }
        is RustRoute.Collection -> {
            Box(Modifier.fillMaxSize().background(ObsidianBg).statusBarsPadding()) {
                CollectionScreen(
                    section = current.section,
                    onBack = { pop() },
                    onOpenMovie = { push(RustRoute.Detail(it)) }
                )
            }
        }
        is RustRoute.Actor -> {
            Box(Modifier.fillMaxSize().background(ObsidianBg).statusBarsPadding()) {
                ActorScreen(
                    actor = current.actor,
                    onBack = { pop() },
                    onOpenMovie = { push(RustRoute.Detail(it)) }
                )
            }
        }
        is RustRoute.Detail -> {
            Box(Modifier.fillMaxSize().background(Color.Black).statusBarsPadding()) {
                DetailPlayerScreen(
                    movie = current.movie,
                    localFilePath = current.localFilePath,
                    onBack = { pop() },
                    onOpenMovie = { push(RustRoute.Detail(it)) },
                    onOpenActor = { push(RustRoute.Actor(it)) },
                    onDownloadStarted = {
                        stack = listOf(RustRoute.Main)
                        selectedBottomTab = 2
                    }
                )
            }
        }
    }
}
