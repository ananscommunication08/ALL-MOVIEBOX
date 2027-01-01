package com.example.ui.home

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.PersonOutline
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.api.KukuTvGenreFilter
import com.example.data.api.KukuTvTab
import com.example.data.api.LookrCategory
import com.example.data.api.LookrSubTag
import com.example.data.api.StoryTvLanguage
import com.example.data.download.DownloadStatus
import com.example.data.download.MovieDownloadManager
import com.example.data.model.AppServer
import com.example.data.model.CategorySection
import com.example.data.model.HeroBanner
import com.example.data.model.MediaItem
import com.example.data.model.MobileBffTabFeedState
import com.example.data.model.MovieBoxBffTab
import com.example.data.model.MovieItem
import com.example.data.model.toMediaItemOrNull
import com.example.data.model.toMovieItem
import com.example.data.model.toSaavnSongOrNull
import com.example.ui.home.components.FreeReelsServerView
import com.example.ui.home.components.HeroBannerCarousel
import com.example.ui.home.components.KukuTvServerView
import com.example.ui.home.components.LookrServerView
import com.example.ui.home.components.MovieBoxServerView
import com.example.ui.home.components.MovieRow
import com.example.ui.home.components.NetworkStreamDialog
import com.example.ui.home.components.ShortsReelPlayer
import com.example.ui.home.components.StoryTvServerView
import com.example.ui.music.FullScreenMusicPlayer
import com.example.ui.music.JioSaavnSearchScreen
import com.example.ui.music.JioSaavnServerView
import com.example.ui.music.SaavnCollectionScreen
import com.example.ui.music.components.MiniMusicPlayer
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.CompositionLocalProvider
import com.example.data.music.MusicPlayerManager
import com.example.ui.components.NoInternetAnimatedView
import com.example.ui.theme.ClayHomeSkeleton
import com.example.ui.theme.ClayIconButton
import com.example.ui.theme.ClayPalette
import com.example.ui.theme.ClayPortraitMovieCard
import com.example.ui.theme.ClaySectionHeader
import com.example.ui.theme.ClayServerBadgeIcon
import com.example.ui.theme.ClayServerBottomSheet
import com.example.ui.theme.ClayServerEmptyRetryCard
import com.example.ui.theme.ClayTheme
import com.example.ui.theme.LocalMiniPlayerVisible
import com.example.ui.theme.statusBarPaddingIfNoMiniPlayer
import kotlinx.coroutines.flow.distinctUntilChanged

@Composable
fun HomeScreen(
    viewModel: HomeViewModel,
    isDarkTheme: Boolean = false,
    onToggleTheme: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val uiState by viewModel.uiState.collectAsState()
    val isOnline by viewModel.isOnline.collectAsState()
    var showNetworkStreamDialog by remember { mutableStateOf(false) }

    val context = LocalContext.current
    val activity = remember(context) {
        var ctx = context
        while (ctx is android.content.ContextWrapper) {
            if (ctx is android.app.Activity) return@remember ctx
            ctx = ctx.baseContext
        }
        null
    }
    val isTvDevice = remember { com.example.util.DeviceUtils.isAndroidTv(context) }
    val musicPlayerManager = remember { MusicPlayerManager.getInstance(context) }
    val currentMiniSong by musicPlayerManager.currentSong.collectAsState()
    val isFullPlayerOpen by musicPlayerManager.isPlayerOpen.collectAsState()
    val isMiniPlayerSuppressed by musicPlayerManager.suppressMiniPlayer.collectAsState()
    val isShortsOrPicker = uiState.currentScreen is AppScreen.Shorts || uiState.currentScreen is AppScreen.DownloadPicker
    val isMiniSongDownloaded = currentMiniSong?.let { it.isDownloaded || it.localFilePath.isNotBlank() } == true
    val isOfflineSongPlayingFull = isFullPlayerOpen && isMiniSongDownloaded
    val isOfflineAllowedScreen = when (val current = uiState.currentScreen) {
        is AppScreen.Downloads -> true
        is AppScreen.MovieDetail -> current.isDownloaded
        is AppScreen.Shorts -> current.downloadedEpisodes.isNotEmpty()
        else -> false
    } || isOfflineSongPlayingFull
    val showNoInternetOverlay = !isOnline && !isOfflineAllowedScreen
    val showTopMiniPlayer = !isTvDevice &&
        currentMiniSong != null &&
        !isFullPlayerOpen &&
        !isMiniPlayerSuppressed &&
        !isShortsOrPicker &&
        (isOnline || isMiniSongDownloaded)

    LaunchedEffect(uiState.currentScreen, isTvDevice, showNoInternetOverlay) {
        if (!isTvDevice &&
            (showNoInternetOverlay ||
                (uiState.currentScreen !is AppScreen.Shorts &&
                    uiState.currentScreen !is AppScreen.MovieDetail))
        ) {
            com.example.ui.theme.showSystemUI(activity)
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        CompositionLocalProvider(LocalMiniPlayerVisible provides showTopMiniPlayer) {
            Column(modifier = Modifier.fillMaxSize()) {
                if (!isTvDevice && !isShortsOrPicker && (isOnline || isMiniSongDownloaded)) {
                    MiniMusicPlayer(modifier = Modifier.fillMaxWidth())
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                ) {
                    AnimatedContent(
                        targetState = uiState.currentScreen,
                        transitionSpec = {
                            if (targetState is AppScreen.Home) {
                                fadeIn(animationSpec = tween(200)) togetherWith fadeOut(animationSpec = tween(200))
                            } else {
                                (slideInHorizontally(animationSpec = tween(240)) { width -> width / 4 } + fadeIn(animationSpec = tween(240)))
                                    .togetherWith(slideOutHorizontally(animationSpec = tween(240)) { width -> -width / 4 } + fadeOut(animationSpec = tween(240)))
                            }
                        },
                        label = "screen_page_navigation",
                        modifier = Modifier.fillMaxSize()
                    ) { screen ->
            when (screen) {
                is AppScreen.Home -> {
                    if (isTvDevice) {
                        com.example.ui.tv.TvHomeMainFeedView(
                            uiState = uiState,
                            onOpenSearch = { viewModel.openSearch() },
                            onOpenSearchWithQuery = { query -> viewModel.openSearchWithQuery(query) },
                            onOpenDownloads = { viewModel.openDownloads() },
                            onOpenWatchHistory = { viewModel.openWatchHistory() },
                            onBannerClick = { banner ->
                                viewModel.openBannerDetail(banner)
                            },
                            onPlayBanner = { banner ->
                                viewModel.openBannerDetail(banner)
                            },
                            onMovieClick = { movie, playlist, _ ->
                                if (movie.source.equals("kukutv_category", ignoreCase = true)) {
                                    viewModel.openMovieDetail(movie, playlist = playlist, isFromShortsPage = false)
                                } else if (movie.subjectType == 7 || uiState.activeServer == AppServer.SERVER_2 || uiState.activeServer == AppServer.SERVER_4 || uiState.activeServer == AppServer.SERVER_5 || uiState.activeServer == AppServer.SERVER_7 || movie.isStoryTvServer || movie.isFreeReelsServer || movie.isKukuTvServer || movie.isVskitServer) {
                                    viewModel.openShortsPlayer(movie, playlist)
                                } else {
                                    viewModel.openMovieDetail(movie, playlist = playlist, isFromShortsPage = false)
                                }
                            },
                            onViewMoreClick = { section, isShorts, isLandscape ->
                                val isShortsPage = if (uiState.activeServer == AppServer.SERVER_1 || uiState.activeServer == AppServer.SERVER_3) {
                                    false
                                } else {
                                    section.isHotShortTvSection || isShorts || true
                                }
                                viewModel.openSectionPage(section, isShortsSection = isShortsPage, isLandscape = isLandscape)
                            },
                            onToggleServer = { viewModel.toggleServer() },
                            onSelectServer = { server -> viewModel.switchServer(server) },
                            onLoadMoreRecommend = { viewModel.loadMoreVskitFilterShorts() },
                            onSelectLookrCategory = { viewModel.selectLookrCategory(it) },
                            onSelectLookrSubTag = { viewModel.selectLookrSubTag(it) },
                            onLoadMoreLookr = { viewModel.loadMoreLookrItems() },
                            onSelectStoryTvLanguage = { viewModel.selectStoryTvLanguage(it) },
                            onLoadMoreStoryTv = { viewModel.loadMoreStoryTvItems() },
                            onLoadMoreFreeReels = { viewModel.loadMoreFreeReelsItems() },
                            onSelectKukuTvTab = { viewModel.selectKukuTvTab(it) },
                            onLoadMoreKukuTv = { viewModel.loadMoreKukuTvItems() },
                            onSelectMobileTab = { viewModel.selectMobileTab(it) },
                            onLoadMoreMobileTab = { viewModel.loadMoreMobileTab() },
                            onDeepLinkClick = { deepLink, title, tabId, rankingId, genreId ->
                                viewModel.openDeepLink(deepLink, title, tabId, rankingId, genreId)
                            }
                        )
                    } else {
                        HomeMainFeedView(
                            uiState = uiState,
                            isDarkTheme = isDarkTheme,
                            onToggleTheme = onToggleTheme,
                            onOpenSearch = { viewModel.openSearch() },
                            onOpenSearchWithQuery = { query -> viewModel.openSearchWithQuery(query) },
                            onOpenDownloads = { viewModel.openDownloads() },
                            onOpenWatchHistory = { viewModel.openWatchHistory() },
                            onBannerClick = { banner ->
                                viewModel.openBannerDetail(banner)
                            },
                            onPlayBanner = { banner ->
                                viewModel.openBannerDetail(banner)
                            },
                            onMovieClick = { movie, playlist, _ ->
                                if (movie.source.equals("kukutv_category", ignoreCase = true)) {
                                    viewModel.openMovieDetail(movie, playlist = playlist, isFromShortsPage = false)
                                } else if (movie.subjectType == 7 || uiState.activeServer == AppServer.SERVER_2 || uiState.activeServer == AppServer.SERVER_4 || uiState.activeServer == AppServer.SERVER_5 || uiState.activeServer == AppServer.SERVER_7 || movie.isStoryTvServer || movie.isFreeReelsServer || movie.isKukuTvServer || movie.isVskitServer) {
                                    viewModel.openShortsPlayer(movie, playlist)
                                } else {
                                    viewModel.openMovieDetail(movie, playlist = playlist, isFromShortsPage = false)
                                }
                            },
                            onViewMoreClick = { section, isShorts, isLandscape ->
                                val isShortsPage = if (uiState.activeServer == AppServer.SERVER_1 || uiState.activeServer == AppServer.SERVER_3) {
                                    false
                                } else {
                                    section.isHotShortTvSection || isShorts || true
                                }
                                viewModel.openSectionPage(section, isShortsSection = isShortsPage, isLandscape = isLandscape)
                            },
                            onSelectServer = { server -> viewModel.switchServer(server) },
                            onLoadMoreRecommend = { viewModel.loadMoreVskitFilterShorts() },
                            onSelectLookrCategory = { viewModel.selectLookrCategory(it) },
                            onSelectLookrSubTag = { viewModel.selectLookrSubTag(it) },
                            onLoadMoreLookr = { viewModel.loadMoreLookrItems() },
                            onRefreshLookr = { viewModel.loadLookrFeed(isRefresh = true) },
                            onSelectStoryTvLanguage = { viewModel.selectStoryTvLanguage(it) },
                            onLoadMoreStoryTv = { viewModel.loadMoreStoryTvItems() },
                            onRefreshStoryTv = { viewModel.loadStoryTvFeed(isRefresh = true) },
                            onLoadMoreFreeReels = { viewModel.loadMoreFreeReelsItems() },
                            onRefreshFreeReels = { viewModel.loadFreeReelsFeed(isRefresh = true) },
                            onSelectKukuTvTab = { viewModel.selectKukuTvTab(it) },
                            onSelectKukuTvFilter = { viewModel.selectKukuTvFilter(it) },
                            onLoadMoreKukuTv = { viewModel.loadMoreKukuTvItems() },
                            onRefreshKukuTv = { viewModel.loadKukuTvFeed(isRefresh = true) },
                            onSelectMobileTab = { viewModel.selectMobileTab(it) },
                            onRefreshMobileTab = { viewModel.refreshMobileBffTab() },
                            onSwitchToClassicFallback = { viewModel.switchToClassicFallback() },
                            onLoadMoreMobileTab = { viewModel.loadMoreMobileTab() },
                            onSelectInlineRankingSubTab = { blockId, catId, preloaded ->
                                viewModel.selectInlineRankingSubTab(blockId, catId, preloaded)
                            },
                            onDeepLinkClick = { deepLink, title, tabId, rankingId, genreId ->
                                viewModel.openDeepLink(deepLink, title, tabId, rankingId, genreId)
                            },
                            onOpenSaavnCollection = { mediaItem ->
                                viewModel.openSaavnCollection(mediaItem)
                            },
                            onOpenSaavnViewMore = { title, items ->
                                viewModel.openSaavnViewMore(title, items)
                            }
                        )
                    }
                }

                is AppScreen.Downloads -> {
                    DownloadScreen(
                        onBackClick = { viewModel.navigateBack() },
                        onOpenOfflineTask = { task ->
                            viewModel.openOfflineTask(task)
                        }
                    )
                }

                is AppScreen.WatchHistory -> {
                    val historyItems by com.example.data.repository.WatchHistoryManager.historyFlow.collectAsState()
                    WatchHistoryScreen(
                        historyItems = historyItems,
                        onBackClick = { viewModel.navigateBack() },
                        onPlayItem = { historyItem ->
                            viewModel.playHistoryItem(historyItem)
                        },
                        onDeleteItem = { id ->
                            com.example.data.repository.WatchHistoryManager.deleteItem(id)
                        },
                        onClearAll = {
                            com.example.data.repository.WatchHistoryManager.clearAll()
                        }
                    )
                }

                is AppScreen.Search -> {
                    if (uiState.activeServer == AppServer.SERVER_6) {
                        JioSaavnSearchScreen(
                            initialQuery = uiState.searchQuery.ifBlank { null },
                            onBackClick = { viewModel.navigateBack() },
                            onOpenCollection = { mediaItem ->
                                viewModel.openSaavnCollection(mediaItem)
                            }
                        )
                    } else {
                        val recentSearches by remember(uiState.activeServer) {
                            com.example.data.repository.RecentSearchesManager.getRecentSearchesFlow(uiState.activeServer)
                        }.collectAsState()

                        SearchScreen(
                            searchQuery = uiState.searchQuery,
                            committedSearchQuery = uiState.committedSearchQuery,
                            searchSuggestions = uiState.searchSuggestions,
                            searchResults = uiState.searchResults,
                            isSearchingSuggestions = uiState.isSearchingSuggestions,
                            isSearchingMovies = uiState.isSearchingMovies,
                            isMovieBoxSearchAutoLoading = uiState.isMovieBoxSearchAutoLoading,
                            onQueryChanged = { viewModel.onSearchQueryChanged(it) },
                            onSubmitSearch = { viewModel.submitSearch(it) },
                            onClearSearch = { viewModel.clearSearch() },
                            onBackClick = { viewModel.navigateBack() },
                            onMovieClick = { movie ->
                                if (movie.source.equals("staff", ignoreCase = true)) {
                                    viewModel.openStarProfile(
                                        staffId = movie.id,
                                        name = movie.title,
                                        avatarUrl = movie.coverUrl
                                    )
                                } else if (movie.subjectType == 7 || uiState.activeServer == AppServer.SERVER_2 || uiState.activeServer == AppServer.SERVER_4 || uiState.activeServer == AppServer.SERVER_5 || uiState.activeServer == AppServer.SERVER_7 || movie.isStoryTvServer || movie.isFreeReelsServer || movie.isKukuTvServer || movie.isVskitServer) {
                                    viewModel.openShortsPlayer(movie, playlist = uiState.searchResults)
                                } else {
                                    viewModel.openMovieDetail(movie, playlist = uiState.searchResults, isFromShortsPage = false)
                                }
                            },
                            onLoadMore = { viewModel.loadMoreSearchResults() },
                            recentSearches = recentSearches,
                            onSelectRecentSearch = { query ->
                                viewModel.onSearchQueryChanged(query)
                                viewModel.submitSearch(query)
                            },
                            onClearRecentSearches = {
                                viewModel.clearRecentSearches()
                            },
                            isMovieBoxServer = uiState.activeServer == AppServer.SERVER_1,
                            selectedMovieBoxSearchTab = uiState.selectedMovieBoxSearchTab,
                            onSelectMovieBoxSearchTab = { tab ->
                                viewModel.selectMovieBoxSearchTab(tab)
                            },
                            isKukuTvServer = uiState.activeServer == AppServer.SERVER_7,
                            kukuTvSearchLanguages = uiState.kukuTvSearchLanguages,
                            selectedKukuTvSearchLanguageId = uiState.selectedKukuTvSearchLanguageId,
                            onSelectKukuTvSearchLanguage = { langId ->
                                viewModel.selectKukuTvSearchLanguage(langId)
                            },
                            serverTitle = uiState.activeServer.title
                        )
                    }
                }

                is AppScreen.Shorts -> {
                    val movie = screen.movie
                    val targetEpStr = if (screen.initialEpisode > 0) String.format("%02d", screen.initialEpisode) else "01"
                    val targetIndex = if (screen.initialEpisode > 0) screen.initialEpisode - 1 else 0
                    ShortsReelPlayer(
                        movie = movie,
                        playlist = screen.playlist,
                        currentEpisode = targetEpStr,
                        initialIndex = targetIndex,
                        downloadedEpisodes = screen.downloadedEpisodes,
                        onOpenDownloadPicker = { m, seasons, eps, initSe, dub ->
                            viewModel.openDownloadPicker(
                                movie = m,
                                seasons = seasons,
                                episodes = eps,
                                initialSeason = initSe,
                                initialDub = dub,
                                isShorts = true
                            )
                        },
                        onClose = { viewModel.navigateBack() },
                        modifier = Modifier.fillMaxSize()
                    )
                }

                is AppScreen.Genre -> {
                    val section = uiState.selectedSectionPage ?: screen.section
                    val isShorts = screen.isShortsPage || uiState.isGenrePageShorts || section.isShortsSection
                    val isLandscape = screen.isLandscape || uiState.isGenrePageLandscape || section.isLandscapeDetected
                    GenreDetailScreen(
                        section = section,
                        movies = uiState.genrePageMovies,
                        isLoading = uiState.isGenrePageLoading,
                        isLoadingMore = uiState.isGenrePageLoadingMore,
                        hasMore = uiState.genrePageHasMore,
                        isShortsPage = if (uiState.activeServer == AppServer.SERVER_1 || uiState.activeServer == AppServer.SERVER_3) {
                            false
                        } else {
                            isShorts
                        },
                        isLandscape = isLandscape,
                        onBackClick = { viewModel.navigateBack() },
                        onMovieClick = { movie, playlist, _ ->
                            if (section.type == "MUSIC" || movie.source.startsWith("saavn_", ignoreCase = true) || movie.subjectType == 6) {
                                val song = movie.toSaavnSongOrNull()
                                if (song != null) {
                                    val queue = playlist.mapNotNull { it.toSaavnSongOrNull() }.ifEmpty { listOf(song) }
                                    musicPlayerManager.playSong(song, queue)
                                    musicPlayerManager.openPlayer()
                                } else {
                                    val mediaItem = movie.toMediaItemOrNull()
                                    if (mediaItem != null) {
                                        viewModel.openSaavnCollection(mediaItem)
                                    } else {
                                        viewModel.openSearchWithQuery(movie.title)
                                    }
                                }
                            } else if (movie.subjectType == 7 || uiState.activeServer == AppServer.SERVER_2 || uiState.activeServer == AppServer.SERVER_4 || uiState.activeServer == AppServer.SERVER_5 || uiState.activeServer == AppServer.SERVER_7 || movie.isStoryTvServer || movie.isFreeReelsServer || movie.isKukuTvServer || movie.isVskitServer) {
                                viewModel.openShortsPlayer(movie, playlist)
                            } else {
                                viewModel.openMovieDetail(movie, playlist = playlist, isFromShortsPage = false)
                            }
                        },
                        onLoadMore = { viewModel.loadMoreGenreMovies() }
                    )
                }

                is AppScreen.MovieDetail -> {
                    val movie = screen.movie
                    MovieDetailScreen(
                        movie = movie,
                        playlist = screen.playlist,
                        isFromShortsPage = screen.isFromShortsPage,
                        isDownloaded = screen.isDownloaded,
                        downloadedSeason = screen.downloadedSeason,
                        downloadedEpisode = screen.downloadedEpisode,
                        downloadedEpisodes = screen.downloadedEpisodes,
                        initialSeekMs = screen.initialSeekMs,
                        isInWatchlist = uiState.watchlistIds.contains(movie.id),
                        onBackClick = { viewModel.navigateBack() },
                        onToggleWatchlist = { viewModel.toggleWatchlist(it) },
                        onActorClick = { actor ->
                            viewModel.openStarProfile(actor.staffId, actor.name, actor.avatarUrl)
                        },
                        onOpenDownloadPicker = { m, seasons, eps, initSe, dub ->
                            viewModel.openDownloadPicker(
                                movie = m,
                                seasons = seasons,
                                episodes = eps,
                                initialSeason = initSe,
                                initialDub = dub,
                                isShorts = false
                            )
                        }
                    )
                }

                is AppScreen.DownloadPicker -> {
                    DownloadPickerScreen(
                        movie = screen.movie,
                        dubs = screen.movie.dubs,
                        seasons = screen.seasons,
                        initialSeason = screen.initialSeason,
                        initialEpisodes = screen.episodes,
                        initialDub = screen.initialDub,
                        isShorts = screen.isShorts,
                        onBackClick = { viewModel.navigateBack() },
                        onDownloadsStarted = {
                            viewModel.navigateBack()
                            viewModel.openDownloads()
                        }
                    )
                }

                is AppScreen.SaavnCollection -> {
                    SaavnCollectionScreen(
                        mediaItem = screen.mediaItem,
                        onBackClick = { viewModel.navigateBack() },
                        onOpenCollection = { nextItem ->
                            viewModel.openSaavnCollection(nextItem)
                        }
                    )
                }

                is AppScreen.MobileRanking -> {
                    MobileRankingScreen(
                        title = uiState.mobileRankingTitle.ifBlank { screen.title },
                        categories = uiState.mobileRankingCategories,
                        selectedCategoryType = uiState.mobileRankingSelectedCategoryType,
                        items = uiState.mobileRankingItems,
                        isLoading = uiState.isMobileRankingLoading,
                        isLoadingMore = uiState.isMobileRankingLoadingMore,
                        hasMore = uiState.mobileRankingHasMore,
                        onSelectCategory = { catType -> viewModel.selectRankingCategory(catType) },
                        onMovieClick = { movie, list, _ ->
                            if (movie.subjectType == 7 || movie.isStoryTvServer || movie.isFreeReelsServer || movie.isKukuTvServer || movie.isVskitServer) {
                                viewModel.openShortsPlayer(movie, list)
                            } else {
                                viewModel.openMovieDetail(movie, playlist = list)
                            }
                        },
                        onLoadMore = { viewModel.loadMoreRankingPage() },
                        onBackClick = { viewModel.navigateBack() }
                    )
                }

                is AppScreen.MobileCategory -> {
                    MobileCategoryScreen(
                        title = uiState.mobileCategoryTitle.ifBlank { screen.title },
                        description = uiState.mobileCategoryDesc,
                        items = uiState.mobileCategoryItems,
                        isLoading = uiState.isMobileCategoryLoading,
                        isLoadingMore = uiState.isMobileCategoryLoadingMore,
                        hasMore = uiState.mobileCategoryHasMore,
                        onMovieClick = { movie, list, _ ->
                            if (movie.subjectType == 7 || movie.isStoryTvServer || movie.isFreeReelsServer || movie.isKukuTvServer || movie.isVskitServer) {
                                viewModel.openShortsPlayer(movie, list)
                            } else {
                                viewModel.openMovieDetail(movie, playlist = list)
                            }
                        },
                        onLoadMore = { viewModel.loadMoreCategoryPage() },
                        onBackClick = { viewModel.navigateBack() }
                    )
                }

                is AppScreen.MobileFilter -> {
                    MobileFilterScreen(
                        title = uiState.mobileFilterTitle.ifBlank { screen.title },
                        filterChips = uiState.mobileFilterChips,
                        selectedChipId = uiState.selectedMobileFilterChipId,
                        items = uiState.mobileFilterItems,
                        isLoading = uiState.isMobileFilterLoading,
                        isLoadingMore = uiState.isMobileFilterLoadingMore,
                        hasMore = uiState.mobileFilterHasMore,
                        onSelectChip = { chip -> viewModel.selectMobileFilterChip(chip) },
                        onMovieClick = { movie, list, _ ->
                            if (movie.subjectType == 7 || movie.isStoryTvServer || movie.isFreeReelsServer || movie.isKukuTvServer || movie.isVskitServer) {
                                viewModel.openShortsPlayer(movie, list)
                            } else {
                                viewModel.openMovieDetail(movie, playlist = list)
                            }
                        },
                        onLoadMore = { viewModel.loadMoreMobileFilterPage() },
                        onRetry = { viewModel.retryMobileFilterPage() },
                        onBackClick = { viewModel.navigateBack() }
                    )
                }

                is AppScreen.StarProfile -> {
                    StarProfileScreen(
                        staffInfo = uiState.starProfileInfo,
                        items = uiState.starProfileItems,
                        totalCount = uiState.starProfileTotalCount,
                        isLoading = uiState.isStarProfileLoading,
                        isLoadingMore = uiState.isStarProfileLoadingMore,
                        hasMore = uiState.starProfileHasMore,
                        onMovieClick = { movie, list, _ ->
                            if (movie.subjectType == 7 || movie.isStoryTvServer || movie.isFreeReelsServer || movie.isKukuTvServer || movie.isVskitServer) {
                                viewModel.openShortsPlayer(movie, list)
                            } else {
                                viewModel.openMovieDetail(movie, playlist = list)
                            }
                        },
                        onLoadMore = { viewModel.loadMoreStarFilmography() },
                        onBackClick = { viewModel.navigateBack() }
                    )
                }
            }
        }
                    androidx.compose.animation.AnimatedVisibility(
                        visible = showNoInternetOverlay,
                        enter = fadeIn(animationSpec = tween(240)),
                        exit = fadeOut(animationSpec = tween(220))
                    ) {
                        NoInternetAnimatedView(
                            onRetry = { viewModel.recheckNetworkAndRetry() },
                            onOpenDownloads = { viewModel.openDownloads() },
                            isTvDevice = isTvDevice,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }
            }
        }

        if (isTvDevice && (isOnline || isMiniSongDownloaded)) {
            MiniMusicPlayer(
                modifier = Modifier.align(Alignment.BottomCenter)
            )
        }

        FullScreenMusicPlayer()
    }

    if (showNetworkStreamDialog && !showNoInternetOverlay) {
        NetworkStreamDialog(
            onDismiss = { showNetworkStreamDialog = false },
            onPlayStream = { streamMovie ->
                showNetworkStreamDialog = false
                viewModel.openMovieDetail(streamMovie, isFromShortsPage = false)
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun HomeMainFeedView(
    uiState: HomeUiState,
    isDarkTheme: Boolean,
    onToggleTheme: () -> Unit,
    onOpenSearch: () -> Unit,
    onOpenSearchWithQuery: (String) -> Unit = {},
    onOpenDownloads: () -> Unit,
    onOpenWatchHistory: () -> Unit,
    onBannerClick: (HeroBanner) -> Unit,
    onPlayBanner: (HeroBanner) -> Unit,
    onMovieClick: (MovieItem, List<MovieItem>, Boolean) -> Unit,
    onViewMoreClick: (CategorySection, Boolean, Boolean) -> Unit,
    onSelectServer: (AppServer) -> Unit,
    onLoadMoreRecommend: () -> Unit,
    onSelectLookrCategory: (LookrCategory) -> Unit,
    onSelectLookrSubTag: (LookrSubTag) -> Unit,
    onLoadMoreLookr: () -> Unit,
    onRefreshLookr: () -> Unit,
    onSelectStoryTvLanguage: (StoryTvLanguage) -> Unit,
    onLoadMoreStoryTv: () -> Unit,
    onRefreshStoryTv: () -> Unit,
    onLoadMoreFreeReels: () -> Unit,
    onRefreshFreeReels: () -> Unit,
    onSelectKukuTvTab: (KukuTvTab) -> Unit,
    onSelectKukuTvFilter: (KukuTvGenreFilter?) -> Unit,
    onLoadMoreKukuTv: () -> Unit,
    onRefreshKukuTv: () -> Unit,
    onSelectMobileTab: (MovieBoxBffTab) -> Unit,
    onRefreshMobileTab: () -> Unit,
    onSwitchToClassicFallback: () -> Unit,
    onLoadMoreMobileTab: () -> Unit,
    onSelectInlineRankingSubTab: (String, String, List<MovieItem>) -> Unit,
    onDeepLinkClick: (String, String, String, String, String) -> Unit,
    onOpenSaavnCollection: (MediaItem) -> Unit,
    onOpenSaavnViewMore: (String, List<MovieItem>) -> Unit,
    modifier: Modifier = Modifier
) {
    val clay = ClayTheme.colors
    var isServerSheetOpen by remember { mutableStateOf(false) }
    var isSettingsSheetOpen by remember { mutableStateOf(false) }

    BackHandler(enabled = isServerSheetOpen || isSettingsSheetOpen) {
        if (isSettingsSheetOpen) {
            isSettingsSheetOpen = false
        } else {
            isServerSheetOpen = false
        }
    }

    val scrollState = rememberLazyListState()
    val latestOnMovieClick by androidx.compose.runtime.rememberUpdatedState(onMovieClick)
    val latestOnViewMoreClick by androidx.compose.runtime.rememberUpdatedState(onViewMoreClick)

    LaunchedEffect(scrollState, uiState.activeServer, uiState.vskitFilterHasMore, uiState.isVskitFilterLoadingMore) {
        if (uiState.activeServer == AppServer.SERVER_2) {
            snapshotFlow {
                val layoutInfo = scrollState.layoutInfo
                val totalItems = layoutInfo.totalItemsCount
                val lastVisibleIndex = layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
                totalItems > 0 && lastVisibleIndex >= totalItems - 6
            }
                .distinctUntilChanged()
                .collect { shouldLoadMore ->
                    if (shouldLoadMore && uiState.vskitFilterHasMore && !uiState.isVskitFilterLoadingMore) {
                        onLoadMoreRecommend()
                    }
                }
        }
    }

    val activeMobileStateForInsets = uiState.mobileTabStates[uiState.activeMobileTab]
        ?: MobileBffTabFeedState(tab = uiState.activeMobileTab)
    val isMovieBoxFullBleed = uiState.activeServer == AppServer.SERVER_1 &&
        !uiState.useMobileBffFallback &&
        (uiState.isMobileBffActive ||
            activeMobileStateForInsets.isLoadingInitial ||
            activeMobileStateForInsets.hasLoadedOnce)

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(clay.canvas)
            .then(if (isMovieBoxFullBleed) Modifier else Modifier.statusBarPaddingIfNoMiniPlayer())
            .navigationBarsPadding()
    ) {
        AnimatedContent(
            targetState = uiState.activeServer,
            transitionSpec = {
                fadeIn(animationSpec = tween(220)) togetherWith fadeOut(animationSpec = tween(220))
            },
            label = "server_body_switch",
            modifier = Modifier.fillMaxSize()
        ) { activeServer ->
            when (activeServer) {
                AppServer.SERVER_6 -> {
                    JioSaavnServerView(
                        onOpenSearchWithQuery = onOpenSearchWithQuery,
                        onOpenCollection = onOpenSaavnCollection,
                        onOpenViewMore = onOpenSaavnViewMore
                    )
                }

                AppServer.SERVER_7 -> {
                    KukuTvServerView(
                        tabs = uiState.kukuTvTabs,
                        selectedTabSlug = uiState.selectedKukuTvTabSlug,
                        filters = uiState.kukuTvFilters,
                        selectedFilterUri = uiState.selectedKukuTvFilterUri,
                        heroItems = uiState.kukuTvHeroItems,
                        sections = uiState.kukuTvSections,
                        items = uiState.kukuTvItems,
                        isLoading = uiState.isKukuTvLoading,
                        isLoadingMore = uiState.isKukuTvLoadingMore,
                        hasMore = uiState.kukuTvHasMore,
                        onSelectTab = onSelectKukuTvTab,
                        onSelectFilter = onSelectKukuTvFilter,
                        onMovieClick = onMovieClick,
                        onViewMoreClick = { sec -> onViewMoreClick(sec, true, false) },
                        onLoadMore = onLoadMoreKukuTv,
                        onRefresh = onRefreshKukuTv
                    )
                }

                AppServer.SERVER_5 -> {
                    FreeReelsServerView(
                        items = uiState.freeReelsItems,
                        isLoading = uiState.isFreeReelsLoading,
                        isLoadingMore = uiState.isFreeReelsLoadingMore,
                        hasMore = uiState.freeReelsHasMore,
                        onMovieClick = onMovieClick,
                        onLoadMore = onLoadMoreFreeReels,
                        onRefresh = onRefreshFreeReels
                    )
                }

                AppServer.SERVER_4 -> {
                    StoryTvServerView(
                        languages = uiState.storyTvLanguages,
                        selectedLanguage = uiState.selectedStoryTvLanguage,
                        heroItems = uiState.storyTvHeroItems,
                        sections = uiState.storyTvSections,
                        trendingEntries = uiState.storyTvTrendingEntries,
                        items = uiState.storyTvItems,
                        isLoading = uiState.isStoryTvLoading,
                        isLoadingMore = uiState.isStoryTvLoadingMore,
                        hasMore = uiState.storyTvHasMore,
                        onSelectLanguage = onSelectStoryTvLanguage,
                        onMovieClick = onMovieClick,
                        onViewMoreClick = { sec -> onViewMoreClick(sec, true, false) },
                        onLoadMore = onLoadMoreStoryTv,
                        onRefresh = onRefreshStoryTv
                    )
                }

                AppServer.SERVER_3 -> {
                    LookrServerView(
                        categories = uiState.lookrCategories,
                        selectedCategory = uiState.selectedLookrCategory,
                        selectedSubTag = uiState.selectedLookrSubTag,
                        items = uiState.lookrItems,
                        isLoading = uiState.isLookrLoading,
                        isLoadingMore = uiState.isLookrLoadingMore,
                        hasMore = uiState.lookrHasMore,
                        onSelectCategory = onSelectLookrCategory,
                        onSelectSubTag = onSelectLookrSubTag,
                        onMovieClick = onMovieClick,
                        onLoadMore = onLoadMoreLookr,
                        onRefresh = onRefreshLookr
                    )
                }

                AppServer.SERVER_2 -> {
                    BoxWithConstraints(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(clay.canvas)
                    ) {
                        val gridColumns = when {
                            maxWidth >= 820.dp -> 5
                            maxWidth >= 560.dp -> 4
                            else -> 3
                        }
                        val gridItems = remember(uiState.vskitFilterShortsList, uiState.shortsTvRecommendList) {
                            uiState.vskitFilterShortsList.ifEmpty { uiState.shortsTvRecommendList }
                        }
                        val vskitChunks = remember(gridItems, gridColumns) { gridItems.chunked(gridColumns) }
                        val latestVskitGridItems by androidx.compose.runtime.rememberUpdatedState(gridItems)
                        if (uiState.isShortsTvLoading) {
                            ClayHomeSkeleton()
                        } else {
                            LazyColumn(
                                state = scrollState,
                                modifier = Modifier.fillMaxSize()
                            ) {
                                if (uiState.shortsTvFeedData.heroBanners.isNotEmpty()) {
                                    item(key = "shorts_hero_carousel") {
                                        HeroBannerCarousel(
                                            banners = uiState.shortsTvFeedData.heroBanners,
                                            onBannerClick = onBannerClick,
                                            onPlayClick = onPlayBanner
                                        )
                                    }
                                }
                                itemsIndexed(
                                    uiState.shortsTvFeedData.sections,
                                    key = { index, section -> "shorts_sec_${section.id}_$index" },
                                    contentType = { _, _ -> "movie_row" }
                                ) { _, section ->
                                    MovieRow(
                                        section = section,
                                        isLandscape = false,
                                        onMovieClick = remember(section.items) {
                                            { movie -> latestOnMovieClick(movie, section.items, true) }
                                        },
                                        onViewMoreClick = remember {
                                            { clickedSection ->
                                                latestOnViewMoreClick(clickedSection, true, false)
                                            }
                                        }
                                    )
                                }
                                if (gridItems.isNotEmpty()) {
                                    item(key = "vskit_grid_header", contentType = "header") {
                                        ClaySectionHeader(title = "All Quick Shorts")
                                    }
                                    itemsIndexed(
                                        vskitChunks,
                                        key = { index, rowItems -> "vskit_chunk_${index}_${rowItems.firstOrNull()?.id ?: index}" },
                                        contentType = { _, _ -> "grid_row" }
                                    ) { _, rowItems ->
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 14.dp, vertical = 5.dp),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            rowItems.forEach { movie ->
                                                val cardClick = remember(movie) {
                                                    { latestOnMovieClick(movie, latestVskitGridItems, true) }
                                                }
                                                ClayPortraitMovieCard(
                                                    movie = movie,
                                                    onClick = cardClick,
                                                    modifier = Modifier.weight(1f),
                                                    useFixedDimension = false
                                                )
                                            }
                                            repeat((gridColumns - rowItems.size).coerceAtLeast(0)) {
                                                Spacer(modifier = Modifier.weight(1f))
                                            }
                                        }
                                    }
                                }
                                if (uiState.isVskitFilterLoadingMore && uiState.vskitFilterHasMore) {
                                    item(key = "auto_loading_vskit_filter") {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(vertical = 16.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            CircularProgressIndicator(
                                                color = ClayPalette.BrandEmerald,
                                                strokeWidth = 2.5.dp,
                                                modifier = Modifier.size(28.dp)
                                            )
                                        }
                                    }
                                }
                                item(key = "shorts_bottom_spacer") {
                                    Spacer(modifier = Modifier.height(108.dp))
                                }
                            }
                        }
                    }
                }

                AppServer.SERVER_1 -> {
                    val activeMobileState = uiState.mobileTabStates[uiState.activeMobileTab]
                        ?: MobileBffTabFeedState(tab = uiState.activeMobileTab)
                    val showMobileBffUi = !uiState.useMobileBffFallback &&
                        (uiState.isMobileBffActive ||
                            activeMobileState.isLoadingInitial ||
                            activeMobileState.hasLoadedOnce)

                    if (showMobileBffUi) {
                        MovieBoxServerView(
                            activeTab = uiState.activeMobileTab,
                            tabState = activeMobileState,
                            selectedRankingSubTabs = uiState.selectedRankingSubTabs,
                            inlineRankingCache = uiState.inlineRankingCache,
                            inlineRankingLoadingKeys = uiState.inlineRankingLoadingKeys,
                            onSelectTab = onSelectMobileTab,
                            onRefreshTab = onRefreshMobileTab,
                            onSwitchToClassic = onSwitchToClassicFallback,
                            onLoadMore = onLoadMoreMobileTab,
                            onSelectRankingSubTab = onSelectInlineRankingSubTab,
                            onBannerClick = onBannerClick,
                            onPlayBanner = onPlayBanner,
                            onMovieClick = onMovieClick,
                            onViewMoreSection = onViewMoreClick,
                            onDeepLinkClick = onDeepLinkClick,
                            onOpenSearch = onOpenSearch,
                            onOpenServerSheet = { isServerSheetOpen = true }
                        )
                    } else {
                        val hasAnyData = uiState.filteredSections.isNotEmpty() ||
                            uiState.feedData.heroBanners.isNotEmpty()
                        when {
                            uiState.isLoading && !hasAnyData -> {
                                ClayHomeSkeleton()
                            }

                            !hasAnyData -> {
                                PullToRefreshBox(
                                    isRefreshing = false,
                                    onRefresh = onRefreshMobileTab,
                                    modifier = Modifier.fillMaxSize()
                                ) {
                                    ClayServerEmptyRetryCard(
                                        icon = Icons.Rounded.CloudOff,
                                        accentColor = ClayPalette.BrandEmerald,
                                        title = "Could not load MovieBox catalog",
                                        subtitle = "Check your internet connection and tap retry.",
                                        onRetry = onRefreshMobileTab,
                                        modifier = Modifier.padding(bottom = 90.dp)
                                    )
                                }
                            }

                            else -> {
                                val watchlistSection = remember(uiState.feedData.sections, uiState.watchlistIds) {
                                    if (uiState.watchlistIds.isEmpty()) {
                                        null
                                    } else {
                                        val items = uiState.feedData.sections.flatMap { it.items }
                                            .filter { uiState.watchlistIds.contains(it.id) }
                                            .distinctBy { it.id }
                                        if (items.isEmpty()) null
                                        else CategorySection(
                                            id = "my_watchlist",
                                            title = "⭐ My Watchlist",
                                            type = "WATCHLIST",
                                            items = items
                                        )
                                    }
                                }
                                PullToRefreshBox(
                                    isRefreshing = false,
                                    onRefresh = onRefreshMobileTab,
                                    modifier = Modifier.fillMaxSize()
                                ) {
                                    LazyColumn(
                                        state = scrollState,
                                        modifier = Modifier.fillMaxSize()
                                    ) {
                                        if (uiState.feedData.heroBanners.isNotEmpty()) {
                                            item(key = "hero_carousel") {
                                                HeroBannerCarousel(
                                                    banners = uiState.feedData.heroBanners,
                                                    onBannerClick = onBannerClick,
                                                    onPlayClick = onPlayBanner
                                                )
                                            }
                                        } else {
                                            item(key = "classic_top_spacer") {
                                                Spacer(modifier = Modifier.height(8.dp))
                                            }
                                        }

                                        if (watchlistSection != null) {
                                            item(key = "user_watchlist") {
                                                MovieRow(
                                                    section = watchlistSection,
                                                    compactCards = false,
                                                    onMovieClick = remember(watchlistSection.items) {
                                                        { movie ->
                                                            latestOnMovieClick(movie, watchlistSection.items, false)
                                                        }
                                                    },
                                                    onViewMoreClick = remember {
                                                        { clickedSection ->
                                                            latestOnViewMoreClick(clickedSection, false, false)
                                                        }
                                                    }
                                                )
                                            }
                                        }

                                        itemsIndexed(
                                            uiState.filteredSections,
                                            key = { index, section -> "${section.id}_${section.title}_$index" },
                                            contentType = { _, section -> if (section.isLandscapeDetected) "landscape_row" else "portrait_row" }
                                        ) { _, section ->
                                            val isLandscape = remember(section) { section.isLandscapeDetected }
                                            val isShortsRow = remember(section) { section.isShortsSection }
                                            MovieRow(
                                                section = section,
                                                isLandscape = isLandscape,
                                                compactCards = false,
                                                onMovieClick = remember(section.items, isShortsRow) {
                                                    { movie ->
                                                        latestOnMovieClick(movie, section.items, isShortsRow)
                                                    }
                                                },
                                                onViewMoreClick = remember(isShortsRow, isLandscape) {
                                                    { clickedSection ->
                                                        latestOnViewMoreClick(clickedSection, isShortsRow, isLandscape)
                                                    }
                                                }
                                            )
                                        }

                                        item(key = "bottom_spacer") {
                                            Spacer(modifier = Modifier.height(108.dp))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Docked notched bottom tab bar with center active server logo
        ClayDockedBottomNav(
            activeServer = uiState.activeServer,
            isSettingsOpen = isSettingsSheetOpen,
            onOpenSearch = onOpenSearch,
            onOpenWatchHistory = onOpenWatchHistory,
            onOpenServerSheet = { isServerSheetOpen = true },
            onOpenDownloads = onOpenDownloads,
            onOpenSettings = { isSettingsSheetOpen = true },
            modifier = Modifier.align(Alignment.BottomCenter)
        )
    }

    if (isServerSheetOpen) {
        ClayServerBottomSheet(
            activeServer = uiState.activeServer,
            onSelectServer = onSelectServer,
            onDismiss = { isServerSheetOpen = false }
        )
    }

    if (isSettingsSheetOpen) {
        MeSettingsBottomSheet(
            activeServer = uiState.activeServer,
            isDarkTheme = isDarkTheme,
            onToggleTheme = onToggleTheme,
            onOpenServerSheet = {
                isSettingsSheetOpen = false
                isServerSheetOpen = true
            },
            onOpenWatchHistory = {
                isSettingsSheetOpen = false
                onOpenWatchHistory()
            },
            onOpenDownloads = {
                isSettingsSheetOpen = false
                onOpenDownloads()
            },
            onDismiss = { isSettingsSheetOpen = false }
        )
    }
}

@Composable
private fun ClayDockedBottomNav(
    activeServer: AppServer,
    isSettingsOpen: Boolean,
    onOpenSearch: () -> Unit,
    onOpenWatchHistory: () -> Unit,
    onOpenServerSheet: () -> Unit,
    onOpenDownloads: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    val clay = ClayTheme.colors
    val appContext = LocalContext.current.applicationContext
    val downloadManager = remember(appContext) { MovieDownloadManager.getInstance(appContext) }
    val downloads by downloadManager.downloads.collectAsState()
    val activeDownloadsCount = remember(downloads) {
        downloads.count { it.status == DownloadStatus.DOWNLOADING }
    }

    val barBg = if (clay.isDark) Color(0xFF202227) else clay.surfaceElevated
    val barBorder = if (clay.isDark) Color.White.copy(alpha = 0.08f) else clay.specularBorder
    val inactiveTint = if (clay.isDark) Color(0xFFD6DAE2) else clay.textPrimary
    val activeTint = ClayPalette.BrandEmerald

    val totalHeight = 76.dp
    val bodyHeight = 62.dp

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(totalHeight)
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val bodyTop = h - bodyHeight.toPx()
            val cornerR = 14.dp.toPx()
            val cx = w / 2f
            val notchHalf = 46.dp.toPx()
            val shoulderCtrl = 14.dp.toPx()
            val cradleDepth = 27.dp.toPx()
            val cradleCtrl = 30.dp.toPx()

            val topStrokePath = Path().apply {
                moveTo(0f, bodyTop + cornerR)
                quadraticTo(0f, bodyTop, cornerR, bodyTop)
                lineTo(cx - notchHalf, bodyTop)
                cubicTo(
                    cx - notchHalf + shoulderCtrl, bodyTop,
                    cx - cradleCtrl, bodyTop + cradleDepth,
                    cx, bodyTop + cradleDepth
                )
                cubicTo(
                    cx + cradleCtrl, bodyTop + cradleDepth,
                    cx + notchHalf - shoulderCtrl, bodyTop,
                    cx + notchHalf, bodyTop
                )
                lineTo(w - cornerR, bodyTop)
                quadraticTo(w, bodyTop, w, bodyTop + cornerR)
            }

            val fillPath = Path().apply {
                addPath(topStrokePath)
                lineTo(w, h)
                lineTo(0f, h)
                close()
            }

            drawPath(path = fillPath, color = barBg)
            drawPath(
                path = topStrokePath,
                color = barBorder,
                style = Stroke(width = 1.dp.toPx())
            )
        }

        Row(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .height(bodyHeight)
                .padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                DockedNavItem(
                    icon = Icons.Rounded.Search,
                    label = "Search",
                    tint = inactiveTint,
                    onClick = onOpenSearch,
                    testTag = "search_toggle_button",
                    modifier = Modifier.weight(1f)
                )
                DockedNavItem(
                    icon = Icons.Rounded.History,
                    label = "History",
                    tint = inactiveTint,
                    onClick = onOpenWatchHistory,
                    testTag = "home_history_button",
                    modifier = Modifier.weight(1f)
                )
            }

            Spacer(modifier = Modifier.width(82.dp))

            Row(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                DockedNavItem(
                    icon = Icons.Outlined.Download,
                    label = "Downloads",
                    tint = inactiveTint,
                    showBadgeDot = activeDownloadsCount > 0,
                    onClick = onOpenDownloads,
                    testTag = "home_downloads_button",
                    modifier = Modifier.weight(1f)
                )
                DockedNavItem(
                    icon = Icons.Outlined.PersonOutline,
                    label = "Me",
                    tint = if (isSettingsOpen) activeTint else inactiveTint,
                    onClick = onOpenSettings,
                    testTag = "home_me_settings_button",
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // Protruding center active server logo (replaces VIP emblem)
        Box(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 6.dp)
                .size(56.dp)
                .clip(CircleShape)
                .clickable(
                    interactionSource = null,
                    indication = null,
                    role = Role.Button,
                    onClick = onOpenServerSheet
                )
                .testTag("server_switcher_button"),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                shape = CircleShape,
                color = if (clay.isDark) Color(0xFF14161B) else clay.surface,
                border = BorderStroke(1.5.dp, barBorder),
                shadowElevation = 6.dp,
                modifier = Modifier.size(52.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    ClayServerBadgeIcon(
                        server = activeServer,
                        size = 48.dp,
                        circular = true
                    )
                }
            }
        }
    }
}

@Composable
private fun DockedNavItem(
    icon: ImageVector,
    label: String,
    tint: Color,
    onClick: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier,
    showBadgeDot: Boolean = false
) {
    Column(
        modifier = modifier
            .fillMaxHeight()
            .clickable(
                interactionSource = null,
                indication = null,
                role = Role.Tab,
                onClick = onClick
            )
            .testTag(testTag),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(contentAlignment = Alignment.TopEnd) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = tint,
                modifier = Modifier.size(23.dp)
            )
            if (showBadgeDot) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(Color(0xFFFF3B30))
                )
            }
        }
        Spacer(modifier = Modifier.height(3.dp))
        Text(
            text = label,
            color = tint,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MeSettingsBottomSheet(
    activeServer: AppServer,
    isDarkTheme: Boolean,
    onToggleTheme: () -> Unit,
    onOpenServerSheet: () -> Unit,
    onOpenWatchHistory: () -> Unit,
    onOpenDownloads: () -> Unit,
    onDismiss: () -> Unit
) {
    val clay = ClayTheme.colors
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val appContext = LocalContext.current.applicationContext
    val downloadManager = remember(appContext) { MovieDownloadManager.getInstance(appContext) }
    val downloads by downloadManager.downloads.collectAsState()
    val activeDownloadsCount = remember(downloads) {
        downloads.count { it.status == DownloadStatus.DOWNLOADING }
    }

    val sheetBg = if (clay.isDark) Color(0xFF14161A) else clay.canvas
    val cardBg = if (clay.isDark) Color(0xFF1F2229) else clay.surfaceElevated
    val dividerColor = if (clay.isDark) Color.White.copy(alpha = 0.07f) else clay.specularBorder

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = sheetBg,
        dragHandle = null,
        shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
        tonalElevation = 0.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            Box(
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .width(42.dp)
                    .height(4.dp)
                    .clip(RoundedCornerShape(99.dp))
                    .background(if (clay.isDark) Color.White.copy(alpha = 0.22f) else clay.textMuted.copy(alpha = 0.35f))
            )
            Spacer(modifier = Modifier.height(14.dp))

            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(
                    imageVector = Icons.Rounded.Settings,
                    contentDescription = null,
                    tint = clay.textPrimary,
                    modifier = Modifier.size(22.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Settings",
                    color = clay.textPrimary,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.ExtraBold
                )
            }
            Spacer(modifier = Modifier.height(14.dp))

            // Server Switcher Card
            Surface(
                color = cardBg,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(
                        interactionSource = null,
                        indication = null,
                        role = Role.Button,
                        onClick = onOpenServerSheet
                    )
                    .testTag("settings_server_row")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    ClayServerBadgeIcon(
                        server = activeServer,
                        size = 40.dp,
                        circular = true
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = activeServer.title,
                            color = clay.textPrimary,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Tap to switch server",
                            color = clay.textSecondary,
                            fontSize = 12.sp
                        )
                    }
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                        contentDescription = null,
                        tint = clay.textMuted,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Library Group Card
            Surface(
                color = cardBg,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    SettingsActionRow(
                        icon = Icons.Rounded.History,
                        title = "Watch History",
                        onClick = onOpenWatchHistory,
                        testTag = "settings_history_row"
                    )
                    HorizontalDivider(
                        color = dividerColor,
                        thickness = 1.dp,
                        modifier = Modifier.padding(horizontal = 14.dp)
                    )
                    SettingsActionRow(
                        icon = Icons.Outlined.Download,
                        title = "Downloads",
                        trailingText = if (activeDownloadsCount > 0) activeDownloadsCount.toString() else null,
                        onClick = onOpenDownloads,
                        testTag = "settings_downloads_row"
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Appearance Card
            Surface(
                color = cardBg,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(
                        interactionSource = null,
                        indication = null,
                        onClick = onToggleTheme
                    )
                    .testTag("settings_theme_toggle_row")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = if (isDarkTheme) Icons.Rounded.DarkMode else Icons.Rounded.LightMode,
                        contentDescription = null,
                        tint = if (isDarkTheme) ClayPalette.BrandEmerald else ClayPalette.BrandCyan,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Text(
                        text = if (isDarkTheme) "Dark Mode" else "Light Mode",
                        color = clay.textPrimary,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f)
                    )
                    Switch(
                        checked = isDarkTheme,
                        onCheckedChange = { onToggleTheme() },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color.White,
                            checkedTrackColor = ClayPalette.BrandEmerald
                        ),
                        modifier = Modifier.testTag("theme_toggle_button")
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
        }
    }
}

@Composable
private fun SettingsActionRow(
    icon: ImageVector,
    title: String,
    onClick: () -> Unit,
    testTag: String,
    trailingText: String? = null
) {
    val clay = ClayTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(54.dp)
            .clickable(
                interactionSource = null,
                indication = null,
                role = Role.Button,
                onClick = onClick
            )
            .padding(horizontal = 14.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = title,
            tint = clay.textPrimary,
            modifier = Modifier.size(22.dp)
        )
        Spacer(modifier = Modifier.width(12.dp))
        Text(
            text = title,
            color = clay.textPrimary,
            fontSize = 15.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.weight(1f)
        )
        if (!trailingText.isNullOrBlank()) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(99.dp))
                    .background(ClayPalette.BrandEmerald.copy(alpha = 0.2f))
                    .padding(horizontal = 8.dp, vertical = 2.dp)
            ) {
                Text(
                    text = trailingText,
                    color = ClayPalette.BrandEmerald,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                )
            }
            Spacer(modifier = Modifier.width(6.dp))
        }
        Icon(
            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
            contentDescription = null,
            tint = clay.textMuted,
            modifier = Modifier.size(22.dp)
        )
    }
}
