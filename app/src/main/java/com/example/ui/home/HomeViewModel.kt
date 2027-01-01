package com.example.ui.home

import android.app.Application
import android.util.Log
import androidx.compose.runtime.Immutable
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.api.LookrApiClient
import com.example.data.api.LookrCategory
import com.example.data.api.LookrSubTag
import com.example.data.download.DownloadItem
import com.example.data.download.DownloadTaskMediaType
import com.example.data.download.DownloadTaskUi
import com.example.data.model.AppServer
import com.example.data.model.CategorySection
import com.example.data.model.DubLanguage
import com.example.data.model.GenreTopPageResult
import com.example.data.model.HeroBanner
import com.example.data.model.HomeFeedData
import com.example.data.model.MediaItem
import com.example.data.model.MobileBffBlock
import com.example.data.model.MobileBffOperatingPageResult
import com.example.data.model.MobileBffTabFeedState
import com.example.data.model.MovieBoxBffTab
import com.example.data.model.MovieBoxDeepLinkParser
import com.example.data.model.MovieBoxDeepLinkRoute
import com.example.data.model.MovieBoxSearchTab
import com.example.data.model.MovieItem
import com.example.data.model.RankingCategoryTab
import com.example.data.model.SeasonInfo
import com.example.data.model.StaffProfileInfo
import com.example.data.model.toMovieItem
import com.example.data.repository.MovieBoxRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

sealed interface AppScreen {
    data object Home : AppScreen
    data object Search : AppScreen
    data object Downloads : AppScreen
    data object WatchHistory : AppScreen
    data class Genre(
        val section: CategorySection,
        val isShortsPage: Boolean = false,
        val isLandscape: Boolean = false
    ) : AppScreen
    data class MovieDetail(
        val movie: MovieItem,
        val playlist: List<MovieItem> = emptyList(),
        val isFromShortsPage: Boolean = false,
        val isDownloaded: Boolean = false,
        val downloadedSeason: Int = 0,
        val downloadedEpisode: Int = 0,
        val downloadedEpisodes: List<DownloadItem> = emptyList(),
        val initialSeekMs: Long = 0L
    ) : AppScreen
    data class Shorts(
        val movie: MovieItem,
        val playlist: List<MovieItem> = emptyList(),
        val initialEpisode: Int = 1,
        val downloadedEpisodes: List<DownloadItem> = emptyList()
    ) : AppScreen
    data class DownloadPicker(
        val movie: MovieItem,
        val seasons: List<SeasonInfo> = emptyList(),
        val episodes: List<Int> = emptyList(),
        val initialSeason: Int = 1,
        val initialDub: DubLanguage? = null,
        val isShorts: Boolean = false
    ) : AppScreen
    data class SaavnCollection(
        val mediaItem: MediaItem
    ) : AppScreen
    data class MobileRanking(
        val tabId: String,
        val rankingListId: String,
        val categoryType: String = "",
        val title: String = "Rankings"
    ) : AppScreen
    data class MobileCategory(
        val categoryType: String,
        val title: String = "Category"
    ) : AppScreen
    data class MobileFilter(
        val filterKey: String,
        val title: String = "Filter",
        val tabId: String = "0"
    ) : AppScreen
    data class StarProfile(
        val staffId: String,
        val name: String = "",
        val avatarUrl: String = ""
    ) : AppScreen
}

@Immutable
data class HomeUiState(
    val feedData: HomeFeedData = HomeFeedData(),
    val isLoading: Boolean = false,
    val isRefreshing: Boolean = false,
    val selectedCategoryFilter: String = "All",
    val selectedPlatform: String? = null,
    val searchQuery: String = "",
    val committedSearchQuery: String = "",
    val searchSuggestions: List<String> = emptyList(),
    val isSearchingSuggestions: Boolean = false,
    val isSearchingMovies: Boolean = false,
    val isMovieBoxSearchAutoLoading: Boolean = false,
    val hasMoreSearchResults: Boolean = false,
    val selectedMovieBoxSearchTab: MovieBoxSearchTab = MovieBoxSearchTab.ALL,
    val isSearchOpen: Boolean = false,
    val selectedMovie: MovieItem? = null,
    val playingMovie: MovieItem? = null,
    val watchlistIds: Set<String> = emptySet(),
    val filteredSections: List<CategorySection> = emptyList(),
    val searchResults: List<MovieItem> = emptyList(),
    val selectedSectionPage: CategorySection? = null,
    val isGenrePageShorts: Boolean = false,
    val isGenrePageLandscape: Boolean = false,
    val genrePageMovies: List<MovieItem> = emptyList(),
    val isGenrePageLoading: Boolean = false,
    val isGenrePageLoadingMore: Boolean = false,
    val genrePageHasMore: Boolean = false,
    val genrePageCurrentPage: Int = 1,
    val screenStack: List<AppScreen> = listOf(AppScreen.Home),
    val activeServer: AppServer = AppServer.SERVER_1,
    val shortsTvFeedData: HomeFeedData = HomeFeedData(),
    val shortsTvRecommendList: List<MovieItem> = emptyList(),
    val isShortsTvLoading: Boolean = false,
    val isShortsTvRecommendLoadingMore: Boolean = false,
    val shortsTvRecommendHasMore: Boolean = true,
    val shortsTvRecommendPage: Int = 1,
    val vskitFilterShortsList: List<MovieItem> = emptyList(),
    val vskitFilterPage: Int = 1,
    val vskitFilterHasMore: Boolean = true,
    val isVskitFilterLoadingMore: Boolean = false,
    val lookrCategories: List<LookrCategory> = LookrApiClient.CATEGORIES,
    val selectedLookrCategory: LookrCategory = LookrApiClient.CATEGORIES.first(),
    val selectedLookrSubTag: LookrSubTag = LookrApiClient.CATEGORIES.first().subTags.firstOrNull() ?: LookrSubTag("", "", "0"),
    val lookrItems: List<MovieItem> = emptyList(),
    val isLookrLoading: Boolean = false,
    val isLookrLoadingMore: Boolean = false,
    val lookrHasMore: Boolean = true,
    val lookrPage: Int = 1,
    val storyTvItems: List<MovieItem> = emptyList(),
    val storyTvHeroItems: List<MovieItem> = emptyList(),
    val storyTvSections: List<CategorySection> = emptyList(),
    val storyTvTrendingSectionId: String = "133",
    val storyTvTrendingEntries: List<com.example.data.api.StoryTvMixedEntry> = emptyList(),
    val storyTvIsFallbackMode: Boolean = false,
    val isStoryTvLoading: Boolean = false,
    val isStoryTvLoadingMore: Boolean = false,
    val storyTvHasMore: Boolean = true,
    val storyTvPage: Int = 0,
    val storyTvLanguages: List<com.example.data.api.StoryTvLanguage> = emptyList(),
    val selectedStoryTvLanguage: com.example.data.api.StoryTvLanguage? = null,
    val freeReelsItems: List<MovieItem> = emptyList(),
    val isFreeReelsLoading: Boolean = false,
    val isFreeReelsLoadingMore: Boolean = false,
    val freeReelsHasMore: Boolean = true,
    val freeReelsNextCursor: String = "",
    // Server 7: KukuTV
    val kukuTvTabs: List<com.example.data.api.KukuTvTab> = com.example.data.api.KukuTvApiClient.DEFAULT_TABS,
    val selectedKukuTvTabSlug: String = "popular",
    val kukuTvFilters: List<com.example.data.api.KukuTvGenreFilter> = emptyList(),
    val selectedKukuTvFilterUri: String? = null,
    val kukuTvHeroItems: List<MovieItem> = emptyList(),
    val kukuTvSections: List<CategorySection> = emptyList(),
    val kukuTvItems: List<MovieItem> = emptyList(),
    val isKukuTvLoading: Boolean = false,
    val isKukuTvLoadingMore: Boolean = false,
    val kukuTvHasMore: Boolean = true,
    val kukuTvPage: Int = 1,
    val kukuTvSearchLanguages: List<com.example.data.api.KukuTvSearchLanguage> = emptyList(),
    val selectedKukuTvSearchLanguageId: String = "",
    // MovieBox Mobile BFF Primary Homepage + Sub-pages
    val isMobileBffActive: Boolean = true,
    val useMobileBffFallback: Boolean = false,
    val activeMobileTab: MovieBoxBffTab = MovieBoxBffTab.HOME,
    val mobileTabStates: Map<MovieBoxBffTab, MobileBffTabFeedState> = MovieBoxBffTab.entries.associateWith {
        MobileBffTabFeedState(tab = it, isLoadingInitial = it == MovieBoxBffTab.HOME)
    },
    val selectedRankingSubTabs: Map<String, String> = emptyMap(),
    val inlineRankingCache: Map<String, List<MovieItem>> = emptyMap(),
    val inlineRankingLoadingKeys: Set<String> = emptySet(),
    // Dedicated Ranking All Page
    val mobileRankingTitle: String = "Rankings",
    val mobileRankingTabId: String = "0",
    val mobileRankingListId: String = "",
    val mobileRankingCategories: List<RankingCategoryTab> = emptyList(),
    val mobileRankingSelectedCategoryType: String = "",
    val mobileRankingItems: List<MovieItem> = emptyList(),
    val isMobileRankingLoading: Boolean = false,
    val isMobileRankingLoadingMore: Boolean = false,
    val mobileRankingHasMore: Boolean = false,
    val mobileRankingNextPage: Int = 2,
    // Dedicated Category / Collection Grid Page
    val mobileCategoryType: String = "",
    val mobileCategoryTitle: String = "Category",
    val mobileCategoryDesc: String = "",
    val mobileCategoryItems: List<MovieItem> = emptyList(),
    val isMobileCategoryLoading: Boolean = false,
    val isMobileCategoryLoadingMore: Boolean = false,
    val mobileCategoryHasMore: Boolean = false,
    val mobileCategoryPage: Int = 1,
    // Dedicated Filter Page (for filter / unknown block cards — never opens Search)
    val mobileFilterTitle: String = "Filter",
    val mobileFilterKey: String = "",
    val mobileFilterTabId: String = "0",
    val mobileFilterChips: List<com.example.data.model.MobileFilterChip> = emptyList(),
    val selectedMobileFilterChipId: String = "",
    val mobileFilterItems: List<MovieItem> = emptyList(),
    val isMobileFilterLoading: Boolean = false,
    val isMobileFilterLoadingMore: Boolean = false,
    val mobileFilterHasMore: Boolean = false,
    val mobileFilterPage: Int = 1,
    // Dedicated Star / Actor Profile & Filmography Page
    val starProfileId: String = "",
    val starProfileInfo: StaffProfileInfo? = null,
    val starProfileItems: List<MovieItem> = emptyList(),
    val isStarProfileLoading: Boolean = false,
    val isStarProfileLoadingMore: Boolean = false,
    val starProfileHasMore: Boolean = false,
    val starProfileNextStart: Int = 1,
    val starProfileTotalCount: Int = 0,
    val favoriteStarIds: Set<String> = emptySet()
) {
    val currentScreen: AppScreen get() = screenStack.lastOrNull() ?: AppScreen.Home
}

class HomeViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = MovieBoxRepository(application.applicationContext)
    private val networkMonitor = com.example.util.NetworkMonitor.getInstance(application.applicationContext)

    private val _uiState = MutableStateFlow(HomeUiState(isLoading = true))
    val uiState: StateFlow<HomeUiState> = _uiState.asStateFlow()
    val isOnline: StateFlow<Boolean> = networkMonitor.isConnected

    private var suggestJob: Job? = null
    private var searchJob: Job? = null
    private var vskitAutoLoadJob: Job? = null
    private var lookrLoadJob: Job? = null
    private var mobileTabLoadJobs: MutableMap<MovieBoxBffTab, Job> = mutableMapOf()
    private var mobileRankingJob: Job? = null
    private var mobileCategoryJob: Job? = null
    private var mobileFilterJob: Job? = null
    private var starProfileJob: Job? = null
    private var movieBoxSearchPage = 1
    private var movieBoxSearchHasMore = false
    private var isMovieBoxSearchLoadingNextPage = false
    private var vskitSearchPage = 1
    private var vskitSearchHasMore = false
    private var isVskitSearchLoadingNextPage = false
    private var kukuTvSearchPage = 1
    private var kukuTvSearchHasMore = false
    private var isKukuTvSearchLoadingNextPage = false

    private val favoriteStarsPrefs by lazy {
        application.applicationContext.getSharedPreferences(
            "moviebox_favorite_stars_prefs",
            android.content.Context.MODE_PRIVATE
        )
    }

    init {
        com.example.data.api.MovieBoxBffApiClient.initDiskCache(application)
        com.example.data.repository.WatchHistoryManager.init(application)
        com.example.data.repository.RecentSearchesManager.init(application)
        val savedStars = favoriteStarsPrefs.getStringSet("favorite_star_ids", emptySet())?.toSet() ?: emptySet()
        if (savedStars.isNotEmpty()) {
            _uiState.update { it.copy(favoriteStarIds = savedStars) }
        }
        observeNetworkRecovery()
        loadData()
    }

    private fun observeNetworkRecovery() {
        var wasOffline = !networkMonitor.isConnected.value
        viewModelScope.launch {
            networkMonitor.isConnected.collect { online ->
                if (!online) {
                    wasOffline = true
                } else if (wasOffline) {
                    wasOffline = false
                    retryActiveContentIfNeeded(force = false)
                }
            }
        }
    }

    fun recheckNetworkAndRetry() {
        val online = networkMonitor.refreshStatus()
        if (online) {
            retryActiveContentIfNeeded(force = true)
        }
    }

    private fun retryActiveContentIfNeeded(force: Boolean) {
        val state = _uiState.value
        when (state.activeServer) {
            AppServer.SERVER_1 -> {
                if (!state.useMobileBffFallback) {
                    val tab = state.activeMobileTab
                    val tabState = state.mobileTabStates[tab]
                    if (force ||
                        tabState == null ||
                        tabState.hasFailed ||
                        (tabState.blocks.isEmpty() && !tabState.isLoadingInitial)
                    ) {
                        refreshMobileBffTab(tab)
                    }
                } else if (force || state.feedData.sections.isEmpty()) {
                    refresh()
                }
            }
            AppServer.SERVER_2 -> {
                if (force || (state.shortsTvFeedData.sections.isEmpty() && !state.isShortsTvLoading)) {
                    loadShortsTvData()
                }
            }
            AppServer.SERVER_3 -> {
                if (force || (state.lookrItems.isEmpty() && !state.isLookrLoading)) {
                    loadLookrFeed(isRefresh = true)
                }
            }
            AppServer.SERVER_4 -> {
                if (force || (state.storyTvItems.isEmpty() && state.storyTvSections.isEmpty() && !state.isStoryTvLoading)) {
                    loadStoryTvFeed(isRefresh = true)
                }
            }
            AppServer.SERVER_5 -> {
                if (force || (state.freeReelsItems.isEmpty() && !state.isFreeReelsLoading)) {
                    loadFreeReelsFeed(isRefresh = true)
                }
            }
            AppServer.SERVER_6 -> Unit
            AppServer.SERVER_7 -> {
                if (force || (state.kukuTvItems.isEmpty() && state.kukuTvSections.isEmpty() && !state.isKukuTvLoading)) {
                    loadKukuTvFeed(isRefresh = true)
                }
            }
        }
    }

    private fun loadData() {
        // Primary MovieBox Mobile BFF Home load (do not fire competing legacy H5 network requests at startup)
        loadMobileBffTab(MovieBoxBffTab.HOME, isInitialLaunch = true)

        // Load bundled classic feed from disk (< 5ms) in background solely as instant offline fallback
        viewModelScope.launch(Dispatchers.IO) {
            val bundled = com.example.data.api.MovieBoxApiClient.loadBundledHomeFeed(getApplication())
            if (bundled.sections.isNotEmpty() || bundled.heroBanners.isNotEmpty()) {
                val stateSnap = _uiState.value
                val filtered = computeFilteredSections(
                    bundled.sections,
                    stateSnap.selectedCategoryFilter,
                    stateSnap.selectedPlatform
                )
                withContext(Dispatchers.Main) {
                    _uiState.update { state ->
                        if (state.feedData.sections.isNotEmpty()) state
                        else state.copy(
                            feedData = bundled,
                            isLoading = if (state.useMobileBffFallback) false else state.isLoading,
                            filteredSections = filtered
                        )
                    }
                }
            }
        }
    }

    fun selectMobileTab(tab: MovieBoxBffTab) {
        _uiState.update { it.copy(activeMobileTab = tab) }
        val tabState = _uiState.value.mobileTabStates[tab]
        if (tabState == null || (!tabState.hasLoadedOnce && !tabState.isLoadingInitial) || tabState.hasFailed) {
            loadMobileBffTab(tab, isInitialLaunch = false)
        }
    }

    fun refreshMobileBffTab(tab: MovieBoxBffTab = _uiState.value.activeMobileTab) {
        if (_uiState.value.useMobileBffFallback && tab == MovieBoxBffTab.HOME) {
            // Also retry primary Mobile BFF when user pulls/taps refresh
            _uiState.update { it.copy(useMobileBffFallback = false, isMobileBffActive = true) }
        }
        loadMobileBffTab(tab, isInitialLaunch = tab == MovieBoxBffTab.HOME, forceRefresh = true)
    }

    fun switchToClassicFallback() {
        _uiState.update {
            it.copy(
                useMobileBffFallback = true,
                isMobileBffActive = false,
                isLoading = false,
                isRefreshing = false
            )
        }
        viewModelScope.launch {
            val fallbackFeed = repository.refreshHomeFeed()
            _uiState.update { state ->
                state.copy(
                    feedData = fallbackFeed,
                    filteredSections = computeFilteredSections(
                        fallbackFeed.sections,
                        state.selectedCategoryFilter,
                        state.selectedPlatform
                    )
                )
            }
        }
    }

    private fun updateMobileTabState(
        tab: MovieBoxBffTab,
        transform: (MobileBffTabFeedState) -> MobileBffTabFeedState
    ) {
        _uiState.update { state ->
            val current = state.mobileTabStates[tab] ?: MobileBffTabFeedState(tab = tab)
            val updatedMap = state.mobileTabStates.toMutableMap()
            updatedMap[tab] = transform(current)
            state.copy(mobileTabStates = updatedMap)
        }
    }

    private fun mergeBanners(existing: List<HeroBanner>, incoming: List<HeroBanner>): List<HeroBanner> {
        if (incoming.isEmpty()) return existing
        val seen = existing.map { it.id.ifBlank { it.title } }.toMutableSet()
        val result = existing.toMutableList()
        for (b in incoming) {
            val key = b.id.ifBlank { b.title }
            if (seen.add(key)) {
                result.add(b)
            }
        }
        return result
    }

    private fun mergeBlocks(existing: List<MobileBffBlock>, incoming: List<MobileBffBlock>): List<MobileBffBlock> {
        if (incoming.isEmpty()) return existing
        val seenIds = existing.map { it.blockId }.toMutableSet()
        val result = existing.toMutableList()
        for (block in incoming) {
            if (seenIds.add(block.blockId)) {
                result.add(block)
            }
        }
        return result
    }

    fun loadMobileBffTab(
        tab: MovieBoxBffTab,
        isInitialLaunch: Boolean = false,
        forceRefresh: Boolean = false
    ) {
        mobileTabLoadJobs[tab]?.cancel()
        val freshSessionId = java.util.UUID.randomUUID().toString()
        val syncCached = if (!forceRefresh && tab != MovieBoxBffTab.SHORTS) {
            com.example.data.api.MovieBoxBffApiClient.getCachedTabOperatingPage(tab)
        } else {
            null
        }
        val hasSyncCache = syncCached != null && (syncCached.banners.isNotEmpty() || syncCached.blocks.isNotEmpty())
        if (hasSyncCache && syncCached != null) {
            val cachedSubTabs = mutableMapOf<String, String>()
            syncCached.blocks.filterIsInstance<MobileBffBlock.MultiTabRankingUiBlock>().forEach { block ->
                val firstCatId = block.ranking.tabs.firstOrNull()?.categoryId
                if (!firstCatId.isNullOrBlank()) {
                    cachedSubTabs[block.ranking.id] = firstCatId
                }
            }
            if (cachedSubTabs.isNotEmpty()) {
                _uiState.update { state ->
                    state.copy(selectedRankingSubTabs = cachedSubTabs + state.selectedRankingSubTabs)
                }
            }
            updateMobileTabState(tab) { prev ->
                prev.copy(
                    banners = syncCached.banners,
                    blocks = syncCached.blocks,
                    operatingPageNum = 1,
                    operatingVersion = syncCached.version.ifBlank { tab.initialVersion },
                    operatingHasMore = syncCached.hasMore,
                    trendingPageNum = 0,
                    trendingHasMore = true,
                    sessionId = freshSessionId,
                    isLoadingInitial = false,
                    isLoadingMore = false,
                    hasLoadedOnce = true,
                    hasFailed = false
                )
            }
            _uiState.update {
                it.copy(
                    isMobileBffActive = true,
                    useMobileBffFallback = false,
                    isLoading = false,
                    isRefreshing = false
                )
            }
        } else {
            updateMobileTabState(tab) { prev ->
                prev.copy(
                    banners = if (forceRefresh) emptyList() else prev.banners,
                    blocks = if (forceRefresh) emptyList() else prev.blocks,
                    trendingItems = if (forceRefresh) emptyList() else prev.trendingItems,
                    operatingPageNum = 1,
                    operatingVersion = tab.initialVersion,
                    operatingHasMore = tab != MovieBoxBffTab.SHORTS,
                    trendingPageNum = 0,
                    trendingHasMore = true,
                    sessionId = freshSessionId,
                    isLoadingInitial = true,
                    isLoadingMore = false,
                    hasFailed = false
                )
            }
        }

        mobileTabLoadJobs[tab] = viewModelScope.launch {
            var accumulatedBanners = emptyList<HeroBanner>()
            var accumulatedBlocks = emptyList<MobileBffBlock>()
            var opPageNum = 1
            var opVersion = tab.initialVersion
            var opHasMore = tab != MovieBoxBffTab.SHORTS
            var anyOperatingSucceeded = false

            // Fetch page 1 (and auto-advance if page returns empty while hasMore == true)
            var attempts = 0
            while (attempts < 4) {
                attempts++
                val opRes = try {
                    repository.fetchMobileBffTabOperatingPage(
                        tab = tab,
                        pageNum = opPageNum,
                        version = opVersion
                    )
                } catch (_: Exception) {
                    MobileBffOperatingPageResult(isSuccess = false)
                }

                if (!opRes.isSuccess) {
                    if (attempts == 1) opHasMore = false
                    break
                }

                anyOperatingSucceeded = true
                accumulatedBanners = mergeBanners(accumulatedBanners, opRes.banners)
                accumulatedBlocks = mergeBlocks(accumulatedBlocks, opRes.blocks)
                if (opRes.version.isNotBlank()) {
                    opVersion = opRes.version
                }

                if (tab == MovieBoxBffTab.SHORTS) {
                    opHasMore = false
                    break
                }

                opHasMore = opRes.hasMore
                val hasEnoughContent = accumulatedBlocks.size >= 3
                val hasAnyContent = accumulatedBanners.isNotEmpty() || accumulatedBlocks.isNotEmpty()

                if (hasAnyContent && attempts == 1 && !hasSyncCache) {
                    val page1SubTabs = mutableMapOf<String, String>()
                    accumulatedBlocks.filterIsInstance<MobileBffBlock.MultiTabRankingUiBlock>().forEach { block ->
                        val firstCatId = block.ranking.tabs.firstOrNull()?.categoryId
                        if (!firstCatId.isNullOrBlank()) {
                            page1SubTabs[block.ranking.id] = firstCatId
                        }
                    }
                    if (page1SubTabs.isNotEmpty()) {
                        _uiState.update { state ->
                            state.copy(selectedRankingSubTabs = page1SubTabs + state.selectedRankingSubTabs)
                        }
                    }
                    updateMobileTabState(tab) { prev ->
                        prev.copy(
                            banners = accumulatedBanners,
                            blocks = accumulatedBlocks,
                            operatingPageNum = opPageNum,
                            operatingVersion = opVersion,
                            operatingHasMore = opHasMore,
                            sessionId = freshSessionId,
                            isLoadingInitial = false,
                            isLoadingMore = false,
                            hasLoadedOnce = true,
                            hasFailed = false
                        )
                    }
                    _uiState.update {
                        it.copy(
                            isMobileBffActive = true,
                            useMobileBffFallback = false,
                            isLoading = false,
                            isRefreshing = false
                        )
                    }
                }

                if (!opHasMore || hasEnoughContent) {
                    break
                }
                opPageNum++
            }

            // Initialize default active sub-tabs for MultiTabRankingUiBlock
            val defaultSubTabs = mutableMapOf<String, String>()
            accumulatedBlocks.filterIsInstance<MobileBffBlock.MultiTabRankingUiBlock>().forEach { block ->
                val firstCatId = block.ranking.tabs.firstOrNull()?.categoryId
                if (!firstCatId.isNullOrBlank()) {
                    defaultSubTabs[block.ranking.id] = firstCatId
                }
            }
            if (defaultSubTabs.isNotEmpty()) {
                _uiState.update { state ->
                    state.copy(selectedRankingSubTabs = defaultSubTabs + state.selectedRankingSubTabs)
                }
            }

            // If Shorts tab OR operating already exhausted OR operating failed, fetch trending/shorts grid page 1 immediately
            var initialTrendingItems = emptyList<MovieItem>()
            var initialTrendingHasMore = true
            var initialTrendingPage = 0
            if (!hasSyncCache && (tab == MovieBoxBffTab.SHORTS || !opHasMore || !anyOperatingSucceeded)) {
                val (items, hasMore) = try {
                    if (tab == MovieBoxBffTab.SHORTS) {
                        repository.fetchMobileBffShortsTrending(page = 1, sessionId = freshSessionId, perPage = 12)
                    } else {
                        repository.fetchMobileBffTrendingV2(tab = tab, page = 1, sessionId = freshSessionId, perPage = 12)
                    }
                } catch (_: Exception) {
                    Pair(emptyList(), false)
                }
                if (items.isNotEmpty()) {
                    initialTrendingItems = items
                    initialTrendingPage = 1
                    initialTrendingHasMore = hasMore
                } else if (!anyOperatingSucceeded) {
                    initialTrendingHasMore = false
                }
            }

            // Tabs without operating sections (e.g. Indian / Shorts): prefetch page 2 immediately so multiple horizontal rows populate
            if (!hasSyncCache && accumulatedBlocks.isEmpty() && initialTrendingHasMore && initialTrendingItems.isNotEmpty()) {
                val (page2Items, page2HasMore) = try {
                    if (tab == MovieBoxBffTab.SHORTS) {
                        repository.fetchMobileBffShortsTrending(page = 2, sessionId = freshSessionId, perPage = 12)
                    } else {
                        repository.fetchMobileBffTrendingV2(tab = tab, page = 2, sessionId = freshSessionId, perPage = 12)
                    }
                } catch (_: Exception) {
                    Pair(emptyList(), false)
                }
                if (page2Items.isNotEmpty()) {
                    val existingKeys = initialTrendingItems.map { it.id.ifBlank { it.title } }.toSet()
                    val uniquePage2 = page2Items.filter { it.id.ifBlank { it.title } !in existingKeys }
                    initialTrendingItems = initialTrendingItems + uniquePage2
                    initialTrendingPage = 2
                    initialTrendingHasMore = page2HasMore
                }
            }

            val totalLoaded = accumulatedBanners.isNotEmpty() || accumulatedBlocks.isNotEmpty() || initialTrendingItems.isNotEmpty()

            if (!totalLoaded) {
                if (hasSyncCache) {
                    _uiState.update { it.copy(isLoading = false, isRefreshing = false) }
                    return@launch
                }
                updateMobileTabState(tab) { prev ->
                    prev.copy(
                        isLoadingInitial = false,
                        isLoadingMore = false,
                        hasLoadedOnce = true,
                        hasFailed = true,
                        operatingHasMore = false,
                        trendingHasMore = false
                    )
                }
                if (isInitialLaunch && tab == MovieBoxBffTab.HOME) {
                    Log.w("HomeViewModel", "Primary Mobile BFF Home failed/empty, activating fallback MovieBox feed")
                    switchToClassicFallback()
                } else {
                    _uiState.update { it.copy(isLoading = false, isRefreshing = false) }
                }
                return@launch
            }

            updateMobileTabState(tab) { prev ->
                prev.copy(
                    banners = accumulatedBanners,
                    blocks = accumulatedBlocks,
                    trendingItems = if (initialTrendingItems.isNotEmpty()) initialTrendingItems else prev.trendingItems,
                    operatingPageNum = opPageNum,
                    operatingVersion = opVersion,
                    operatingHasMore = opHasMore,
                    trendingPageNum = if (initialTrendingPage > 0) initialTrendingPage else prev.trendingPageNum,
                    trendingHasMore = if (initialTrendingItems.isNotEmpty()) initialTrendingHasMore else prev.trendingHasMore,
                    sessionId = freshSessionId,
                    isLoadingInitial = false,
                    isLoadingMore = false,
                    hasLoadedOnce = true,
                    hasFailed = false
                )
            }
            _uiState.update {
                it.copy(
                    isMobileBffActive = true,
                    useMobileBffFallback = false,
                    isLoading = false,
                    isRefreshing = false
                )
            }
        }
    }

    fun loadMoreMobileTab(tab: MovieBoxBffTab = _uiState.value.activeMobileTab) {
        val tabState = _uiState.value.mobileTabStates[tab] ?: return
        if (tabState.isLoadingInitial || tabState.isLoadingMore || tabState.hasFailed) return
        if (tab != MovieBoxBffTab.SHORTS && tabState.operatingHasMore) {
            loadMoreMobileOperating(tab, tabState)
        } else if (tabState.trendingHasMore) {
            loadMoreMobileTrending(tab, tabState)
        }
    }

    private fun loadMoreMobileOperating(tab: MovieBoxBffTab, tabState: MobileBffTabFeedState) {
        updateMobileTabState(tab) { it.copy(isLoadingMore = true) }
        viewModelScope.launch {
            var nextPage = tabState.operatingPageNum + 1
            var currentVersion = tabState.operatingVersion
            var currentBanners = tabState.banners
            var currentBlocks = tabState.blocks
            var stillHasMore = true
            var addedBlocksCount = 0
            var loopCount = 0

            // Keep advancing while hasMore == true if intermediate page returned empty blocks
            while (stillHasMore && loopCount < 3) {
                loopCount++
                val res = try {
                    repository.fetchMobileBffTabOperatingPage(
                        tab = tab,
                        pageNum = nextPage,
                        version = currentVersion
                    )
                } catch (_: Exception) {
                    MobileBffOperatingPageResult(isSuccess = false)
                }
                if (!res.isSuccess) {
                    stillHasMore = false
                    break
                }
                val beforeSize = currentBlocks.size
                currentBanners = mergeBanners(currentBanners, res.banners)
                currentBlocks = mergeBlocks(currentBlocks, res.blocks)
                addedBlocksCount += (currentBlocks.size - beforeSize)
                if (res.version.isNotBlank()) currentVersion = res.version
                stillHasMore = res.hasMore
                if (addedBlocksCount > 0 || !stillHasMore) {
                    break
                }
                nextPage++
            }

            // Initialize default sub-tabs for newly arrived multi-tab rankings
            val newSubTabs = mutableMapOf<String, String>()
            currentBlocks.filterIsInstance<MobileBffBlock.MultiTabRankingUiBlock>().forEach { block ->
                if (!_uiState.value.selectedRankingSubTabs.containsKey(block.ranking.id)) {
                    block.ranking.tabs.firstOrNull()?.categoryId?.takeIf { it.isNotBlank() }?.let { firstId ->
                        newSubTabs[block.ranking.id] = firstId
                    }
                }
            }
            if (newSubTabs.isNotEmpty()) {
                _uiState.update { it.copy(selectedRankingSubTabs = it.selectedRankingSubTabs + newSubTabs) }
            }

            // Seamlessly transition into trending/v2 when operating finishes with no new blocks added
            var trendingItems = tabState.trendingItems
            var trendingPage = tabState.trendingPageNum
            var trendingHasMore = tabState.trendingHasMore
            if (!stillHasMore && addedBlocksCount == 0 && trendingHasMore) {
                val nextTPage = trendingPage + 1
                val (items, tHasMore) = try {
                    repository.fetchMobileBffTrendingV2(tab = tab, page = nextTPage, sessionId = tabState.sessionId, perPage = 12)
                } catch (_: Exception) {
                    Pair(emptyList(), false)
                }
                val existingKeys = trendingItems.map { it.id.ifBlank { it.title } }.toSet()
                val unique = items.filter { it.id.ifBlank { it.title } !in existingKeys }
                trendingItems = trendingItems + unique
                trendingPage = nextTPage
                trendingHasMore = tHasMore && items.isNotEmpty()
            }

            updateMobileTabState(tab) { prev ->
                prev.copy(
                    banners = currentBanners,
                    blocks = currentBlocks,
                    trendingItems = trendingItems,
                    operatingPageNum = nextPage,
                    operatingVersion = currentVersion,
                    operatingHasMore = stillHasMore,
                    trendingPageNum = trendingPage,
                    trendingHasMore = trendingHasMore,
                    isLoadingMore = false
                )
            }
        }
    }

    private fun loadMoreMobileTrending(tab: MovieBoxBffTab, tabState: MobileBffTabFeedState) {
        updateMobileTabState(tab) { it.copy(isLoadingMore = true) }
        val nextPage = tabState.trendingPageNum + 1
        viewModelScope.launch {
            val (items, hasMore) = try {
                if (tab == MovieBoxBffTab.SHORTS) {
                    repository.fetchMobileBffShortsTrending(page = nextPage, sessionId = tabState.sessionId, perPage = 8)
                } else {
                    repository.fetchMobileBffTrendingV2(tab = tab, page = nextPage, sessionId = tabState.sessionId, perPage = 12)
                }
            } catch (_: Exception) {
                Pair(emptyList(), false)
            }

            updateMobileTabState(tab) { prev ->
                val existingKeys = prev.trendingItems.map { it.id.ifBlank { it.title } }.toSet()
                val unique = items.filter { it.id.ifBlank { it.title } !in existingKeys }
                prev.copy(
                    trendingItems = prev.trendingItems + unique,
                    trendingPageNum = nextPage,
                    trendingHasMore = hasMore && items.isNotEmpty(),
                    isLoadingMore = false
                )
            }
        }
    }

    fun selectInlineRankingSubTab(
        rankingBlockId: String,
        categoryId: String,
        preloadedSubjects: List<MovieItem>
    ) {
        _uiState.update { state ->
            state.copy(
                selectedRankingSubTabs = state.selectedRankingSubTabs + (rankingBlockId to categoryId)
            )
        }
        if (preloadedSubjects.isNotEmpty() || categoryId.isBlank()) return
        val cacheKey = "${rankingBlockId}_$categoryId"
        if (_uiState.value.inlineRankingCache.containsKey(cacheKey) ||
            _uiState.value.inlineRankingLoadingKeys.contains(cacheKey)
        ) {
            return
        }

        _uiState.update { it.copy(inlineRankingLoadingKeys = it.inlineRankingLoadingKeys + cacheKey) }
        val isShortTab = _uiState.value.activeMobileTab == MovieBoxBffTab.SHORTS
        viewModelScope.launch {
            val loadedItems = try {
                val rankMultiItems = repository.fetchMobileBffOperatingRankListMulti(
                    opId = rankingBlockId,
                    categoryId = categoryId,
                    isShortTab = isShortTab
                )
                rankMultiItems.ifEmpty {
                    repository.fetchMobileBffGenreTop(categoryType = categoryId, page = 1, perPage = 12).items
                }
            } catch (_: Exception) {
                emptyList()
            }
            _uiState.update { state ->
                state.copy(
                    inlineRankingCache = if (loadedItems.isNotEmpty()) {
                        state.inlineRankingCache + (cacheKey to loadedItems)
                    } else {
                        state.inlineRankingCache
                    },
                    inlineRankingLoadingKeys = state.inlineRankingLoadingKeys - cacheKey
                )
            }
        }
    }

    fun openDeepLink(
        rawDeepLink: String,
        fallbackTitle: String = "",
        fallbackTabId: String = _uiState.value.activeMobileTab.operatingTabId,
        fallbackRankingListId: String = "",
        fallbackGenreTopId: String = ""
    ) {
        val route = MovieBoxDeepLinkParser.parse(
            rawDeepLink = rawDeepLink,
            fallbackTitle = fallbackTitle,
            fallbackTabId = fallbackTabId,
            fallbackRankingListId = fallbackRankingListId,
            fallbackGenreTopId = fallbackGenreTopId
        )
        when (route) {
            is MovieBoxDeepLinkRoute.RankAll -> openRankingPage(
                tabId = route.tabId,
                rankingListId = route.rankingListId,
                categoryType = route.categoryType,
                title = route.title
            )
            is MovieBoxDeepLinkRoute.HomeCategory -> openCategoryPage(
                categoryType = route.categoryType,
                title = route.title
            )
            is MovieBoxDeepLinkRoute.StaffProfile -> openStarProfile(
                staffId = route.staffId,
                name = route.name
            )
            is MovieBoxDeepLinkRoute.MovieDetail -> {
                val targetMovie = MovieItem(
                    id = route.subjectId,
                    title = fallbackTitle.ifBlank { "Details" },
                    detailPath = route.detailPath,
                    deepLink = rawDeepLink,
                    isShort = route.subjectType == 7,
                    subjectType = if (route.subjectType > 0) route.subjectType else 1
                )
                if (route.subjectType == 7) {
                    openShortsPlayer(targetMovie)
                } else {
                    openMovieDetail(targetMovie)
                }
            }
            null -> {
                openFilterPage(
                    filterKey = fallbackGenreTopId.ifBlank { rawDeepLink.ifBlank { fallbackTitle } },
                    title = fallbackTitle.ifBlank { "Filter" },
                    tabId = fallbackTabId
                )
            }
        }
    }

    fun openRankingPage(
        tabId: String,
        rankingListId: String,
        categoryType: String = "",
        title: String = "Rankings"
    ) {
        mobileRankingJob?.cancel()
        val cached = com.example.data.api.MovieBoxBffApiClient.getCachedTabRankingList(
            tabId = tabId,
            rankingListId = rankingListId,
            categoryType = categoryType,
            page = 1,
            perPage = 12
        )
        _uiState.update {
            it.copy(
                mobileRankingTitle = cached?.title?.ifBlank { title } ?: title,
                mobileRankingTabId = tabId,
                mobileRankingListId = rankingListId,
                mobileRankingCategories = cached?.categories ?: emptyList(),
                mobileRankingSelectedCategoryType = cached?.currentCategoryType?.ifBlank {
                    categoryType.ifBlank { cached.categories.firstOrNull()?.type ?: "" }
                } ?: categoryType,
                mobileRankingItems = cached?.subjects ?: emptyList(),
                isMobileRankingLoading = cached == null,
                isMobileRankingLoadingMore = false,
                mobileRankingHasMore = cached?.let { res -> res.hasMore && res.subjects.isNotEmpty() } ?: false,
                mobileRankingNextPage = cached?.nextPage ?: 2,
                screenStack = it.screenStack + AppScreen.MobileRanking(
                    tabId = tabId,
                    rankingListId = rankingListId,
                    categoryType = categoryType,
                    title = title
                )
            )
        }
        if (cached != null) return
        mobileRankingJob = viewModelScope.launch {
            val res = try {
                repository.fetchMobileBffRankingList(
                    tabId = tabId,
                    rankingListId = rankingListId,
                    categoryType = categoryType,
                    page = 1,
                    perPage = 12
                )
            } catch (_: Exception) {
                com.example.data.model.RankingListPageResult(isSuccess = false)
            }
            _uiState.update { state ->
                val resolvedTitle = res.title.ifBlank { title }
                val activeCat = res.currentCategoryType.ifBlank {
                    categoryType.ifBlank { res.categories.firstOrNull()?.type ?: "" }
                }
                state.copy(
                    mobileRankingTitle = resolvedTitle,
                    mobileRankingCategories = res.categories,
                    mobileRankingSelectedCategoryType = activeCat,
                    mobileRankingItems = res.subjects,
                    isMobileRankingLoading = false,
                    mobileRankingHasMore = res.hasMore && res.subjects.isNotEmpty(),
                    mobileRankingNextPage = res.nextPage
                )
            }
        }
    }

    fun selectRankingCategory(categoryType: String) {
        val state = _uiState.value
        if (state.mobileRankingSelectedCategoryType == categoryType && state.mobileRankingItems.isNotEmpty()) return
        mobileRankingJob?.cancel()
        val cached = com.example.data.api.MovieBoxBffApiClient.getCachedTabRankingList(
            tabId = state.mobileRankingTabId,
            rankingListId = state.mobileRankingListId,
            categoryType = categoryType,
            page = 1,
            perPage = 12
        )
        _uiState.update {
            it.copy(
                mobileRankingSelectedCategoryType = cached?.currentCategoryType?.ifBlank { categoryType } ?: categoryType,
                mobileRankingCategories = cached?.categories?.ifEmpty { it.mobileRankingCategories } ?: it.mobileRankingCategories,
                mobileRankingItems = cached?.subjects ?: emptyList(),
                isMobileRankingLoading = cached == null,
                isMobileRankingLoadingMore = false,
                mobileRankingHasMore = cached?.let { res -> res.hasMore && res.subjects.isNotEmpty() } ?: false,
                mobileRankingNextPage = cached?.nextPage ?: 2
            )
        }
        if (cached != null) return
        mobileRankingJob = viewModelScope.launch {
            val res = try {
                repository.fetchMobileBffRankingList(
                    tabId = state.mobileRankingTabId,
                    rankingListId = state.mobileRankingListId,
                    categoryType = categoryType,
                    page = 1,
                    perPage = 12
                )
            } catch (_: Exception) {
                com.example.data.model.RankingListPageResult(isSuccess = false)
            }
            _uiState.update { current ->
                current.copy(
                    mobileRankingCategories = if (res.categories.isNotEmpty()) res.categories else current.mobileRankingCategories,
                    mobileRankingSelectedCategoryType = res.currentCategoryType.ifBlank { categoryType },
                    mobileRankingItems = res.subjects,
                    isMobileRankingLoading = false,
                    mobileRankingHasMore = res.hasMore && res.subjects.isNotEmpty(),
                    mobileRankingNextPage = res.nextPage
                )
            }
        }
    }

    fun loadMoreRankingPage() {
        val state = _uiState.value
        if (state.isMobileRankingLoading || state.isMobileRankingLoadingMore || !state.mobileRankingHasMore) return
        val pageToLoad = state.mobileRankingNextPage
        _uiState.update { it.copy(isMobileRankingLoadingMore = true) }
        viewModelScope.launch {
            val res = try {
                repository.fetchMobileBffRankingList(
                    tabId = state.mobileRankingTabId,
                    rankingListId = state.mobileRankingListId,
                    categoryType = state.mobileRankingSelectedCategoryType,
                    page = pageToLoad,
                    perPage = 12
                )
            } catch (_: Exception) {
                com.example.data.model.RankingListPageResult(isSuccess = false)
            }
            _uiState.update { current ->
                val existingKeys = current.mobileRankingItems.map { it.id.ifBlank { it.title } }.toSet()
                val unique = res.subjects.filter { it.id.ifBlank { it.title } !in existingKeys }
                current.copy(
                    mobileRankingItems = current.mobileRankingItems + unique,
                    isMobileRankingLoadingMore = false,
                    mobileRankingHasMore = res.hasMore && res.subjects.isNotEmpty(),
                    mobileRankingNextPage = res.nextPage
                )
            }
        }
    }

    fun openCategoryPage(categoryType: String, title: String = "Category") {
        mobileCategoryJob?.cancel()
        val cached = com.example.data.api.MovieBoxBffApiClient.getCachedGenreTop(
            categoryType = categoryType,
            page = 1,
            perPage = 12
        )
        _uiState.update {
            it.copy(
                mobileCategoryType = categoryType,
                mobileCategoryTitle = title,
                mobileCategoryDesc = cached?.desc ?: "",
                mobileCategoryItems = cached?.items ?: emptyList(),
                isMobileCategoryLoading = cached == null,
                isMobileCategoryLoadingMore = false,
                mobileCategoryHasMore = cached?.let { res -> res.hasMore && res.items.isNotEmpty() } ?: false,
                mobileCategoryPage = 1,
                screenStack = it.screenStack + AppScreen.MobileCategory(categoryType = categoryType, title = title)
            )
        }
        if (cached != null) return
        mobileCategoryJob = viewModelScope.launch {
            val res = try {
                repository.fetchMobileBffGenreTop(categoryType = categoryType, page = 1, perPage = 12)
            } catch (_: Exception) {
                GenreTopPageResult()
            }
            if (res.items.isNotEmpty()) {
                _uiState.update {
                    it.copy(
                        mobileCategoryDesc = res.desc,
                        mobileCategoryItems = res.items,
                        isMobileCategoryLoading = false,
                        mobileCategoryHasMore = res.hasMore && res.items.isNotEmpty(),
                        mobileCategoryPage = 1
                    )
                }
            } else {
                val targetTab = resolveFilterTargetTab(title, _uiState.value.activeMobileTab.operatingTabId)
                val sessionId = _uiState.value.mobileTabStates[targetTab]?.sessionId
                    ?: java.util.UUID.randomUUID().toString()
                val (fallbackItems, fallbackHasMore) = try {
                    repository.fetchMobileBffTrendingV2(
                        tab = targetTab,
                        page = 1,
                        perPage = 12,
                        sessionId = sessionId
                    )
                } catch (_: Exception) {
                    Pair(emptyList(), false)
                }
                _uiState.update {
                    it.copy(
                        mobileCategoryDesc = res.desc,
                        mobileCategoryItems = fallbackItems,
                        isMobileCategoryLoading = false,
                        mobileCategoryHasMore = fallbackHasMore && fallbackItems.isNotEmpty(),
                        mobileCategoryPage = 1
                    )
                }
            }
        }
    }

    fun loadMoreCategoryPage() {
        val state = _uiState.value
        if (state.isMobileCategoryLoading || state.isMobileCategoryLoadingMore || !state.mobileCategoryHasMore) return
        val nextPage = state.mobileCategoryPage + 1
        _uiState.update { it.copy(isMobileCategoryLoadingMore = true) }
        viewModelScope.launch {
            val res = try {
                repository.fetchMobileBffGenreTop(categoryType = state.mobileCategoryType, page = nextPage, perPage = 12)
            } catch (_: Exception) {
                GenreTopPageResult()
            }
            val nextItems = if (res.items.isNotEmpty()) {
                res.items to res.hasMore
            } else {
                val targetTab = resolveFilterTargetTab(state.mobileCategoryTitle, state.activeMobileTab.operatingTabId)
                val sessionId = state.mobileTabStates[targetTab]?.sessionId
                    ?: java.util.UUID.randomUUID().toString()
                try {
                    repository.fetchMobileBffTrendingV2(
                        tab = targetTab,
                        page = nextPage,
                        perPage = 12,
                        sessionId = sessionId
                    )
                } catch (_: Exception) {
                    Pair(emptyList(), false)
                }
            }
            _uiState.update { current ->
                val existingKeys = current.mobileCategoryItems.map { it.id.ifBlank { it.title } }.toSet()
                val unique = nextItems.first.filter { it.id.ifBlank { it.title } !in existingKeys }
                current.copy(
                    mobileCategoryItems = current.mobileCategoryItems + unique,
                    isMobileCategoryLoadingMore = false,
                    mobileCategoryHasMore = nextItems.second && nextItems.first.isNotEmpty(),
                    mobileCategoryPage = nextPage
                )
            }
        }
    }

    private fun resolveFilterTargetTab(title: String, tabId: String): MovieBoxBffTab {
        val t = title.trim().lowercase()
        return when {
            t.contains("short") -> MovieBoxBffTab.SHORTS
            t.contains("anime") -> MovieBoxBffTab.ANIME
            t.contains("movie") && !t.contains("drama") && !t.contains("series") -> MovieBoxBffTab.MOVIES
            t.contains("drama") || t.contains("tv") || t.contains("series") -> MovieBoxBffTab.TV_SERIES
            t.contains("indian") || t.contains("punjabi") || t.contains("hindi") ||
                t.contains("tamil") || t.contains("telugu") || t.contains("bollywood") ||
                t.contains("south") || t.contains("bengali") || t.contains("marathi") ||
                t.contains("malayalam") || t.contains("kannada") || t.contains("bhojpuri") -> MovieBoxBffTab.INDIAN
            else -> MovieBoxBffTab.entries.find { it.operatingTabId == tabId }
                ?: _uiState.value.activeMobileTab
        }
    }

    private fun collectSiblingFilterChips(
        title: String,
        filterKey: String
    ): List<com.example.data.model.MobileFilterChip> {
        val activeState = _uiState.value.mobileTabStates[_uiState.value.activeMobileTab] ?: return emptyList()
        val filterBlockChips = activeState.blocks
            .filterIsInstance<MobileBffBlock.FilterBarBlock>()
            .firstOrNull { block ->
                block.filters.any {
                    (title.isNotBlank() && it.title.equals(title, ignoreCase = true)) ||
                        (filterKey.isNotBlank() && (it.categoryType == filterKey || it.deepLink == filterKey || it.id == filterKey))
                }
            }?.filters
        if (!filterBlockChips.isNullOrEmpty()) return filterBlockChips

        val customBlockChips = activeState.blocks
            .filterIsInstance<MobileBffBlock.CustomGridBlock>()
            .firstOrNull { block ->
                block.title.equals(title, ignoreCase = true) || block.items.any {
                    (title.isNotBlank() && it.title.equals(title, ignoreCase = true)) ||
                        (filterKey.isNotBlank() && it.deepLink == filterKey)
                }
            }?.items
            ?.filter { it.title.isNotBlank() }
            ?.map { item ->
                com.example.data.model.MobileFilterChip(
                    id = item.id,
                    title = item.title,
                    deepLink = item.deepLink,
                    categoryType = "",
                    imageUrl = item.imageUrl
                )
            }
        if (!customBlockChips.isNullOrEmpty()) return customBlockChips

        return activeState.blocks
            .filterIsInstance<MobileBffBlock.FilterBarBlock>()
            .firstOrNull()
            ?.filters
            .orEmpty()
    }

    fun openFilterPage(
        filterKey: String,
        title: String = "Filter",
        tabId: String = _uiState.value.activeMobileTab.operatingTabId
    ) {
        val resolvedTitle = title.ifBlank { "Filter" }
        val siblingChips = collectSiblingFilterChips(resolvedTitle, filterKey)
        val matchedChip = siblingChips.firstOrNull {
            (filterKey.isNotBlank() && (it.categoryType == filterKey || it.deepLink == filterKey || it.id == filterKey)) ||
                it.title.equals(resolvedTitle, ignoreCase = true)
        }
        val activeChipId = matchedChip?.id.orEmpty()
        _uiState.update {
            it.copy(
                mobileFilterTitle = resolvedTitle,
                mobileFilterKey = filterKey,
                mobileFilterTabId = tabId,
                mobileFilterChips = siblingChips,
                selectedMobileFilterChipId = activeChipId,
                mobileFilterItems = emptyList(),
                isMobileFilterLoading = true,
                isMobileFilterLoadingMore = false,
                mobileFilterHasMore = false,
                mobileFilterPage = 1,
                screenStack = it.screenStack + AppScreen.MobileFilter(
                    filterKey = filterKey,
                    title = resolvedTitle,
                    tabId = tabId
                )
            )
        }
        loadMobileFilterPage(
            filterKey = matchedChip?.categoryType?.ifBlank { matchedChip.deepLink } ?: filterKey,
            title = matchedChip?.title?.ifBlank { resolvedTitle } ?: resolvedTitle,
            tabId = tabId,
            page = 1,
            reset = true
        )
    }

    fun selectMobileFilterChip(chip: com.example.data.model.MobileFilterChip) {
        val state = _uiState.value
        val chipKey = chip.categoryType.ifBlank { chip.deepLink.ifBlank { chip.title } }
        val chipTitle = chip.title.ifBlank { state.mobileFilterTitle }
        _uiState.update {
            it.copy(
                selectedMobileFilterChipId = chip.id,
                mobileFilterTitle = chipTitle,
                mobileFilterKey = chipKey,
                mobileFilterItems = emptyList(),
                isMobileFilterLoading = true,
                isMobileFilterLoadingMore = false,
                mobileFilterHasMore = false,
                mobileFilterPage = 1
            )
        }
        loadMobileFilterPage(
            filterKey = chipKey,
            title = chipTitle,
            tabId = state.mobileFilterTabId,
            page = 1,
            reset = true
        )
    }

    fun retryMobileFilterPage() {
        val state = _uiState.value
        _uiState.update {
            it.copy(
                isMobileFilterLoading = true,
                isMobileFilterLoadingMore = false,
                mobileFilterHasMore = false,
                mobileFilterPage = 1
            )
        }
        loadMobileFilterPage(
            filterKey = state.mobileFilterKey,
            title = state.mobileFilterTitle,
            tabId = state.mobileFilterTabId,
            page = 1,
            reset = true
        )
    }

    fun loadMoreMobileFilterPage() {
        val state = _uiState.value
        if (state.isMobileFilterLoading || state.isMobileFilterLoadingMore || !state.mobileFilterHasMore) return
        val nextPage = state.mobileFilterPage + 1
        _uiState.update { it.copy(isMobileFilterLoadingMore = true) }
        loadMobileFilterPage(
            filterKey = state.mobileFilterKey,
            title = state.mobileFilterTitle,
            tabId = state.mobileFilterTabId,
            page = nextPage,
            reset = false
        )
    }

    private fun loadMobileFilterPage(
        filterKey: String,
        title: String,
        tabId: String,
        page: Int,
        reset: Boolean
    ) {
        if (reset) mobileFilterJob?.cancel()
        val job = viewModelScope.launch {
            val parsedParams = MovieBoxDeepLinkParser.parseParams(filterKey)
            val candidateCategoryType = parsedParams["categoryType"]?.ifBlank { null }
                ?: parsedParams["categoryId"]?.ifBlank { null }
                ?: parsedParams["genreTopId"]?.ifBlank { null }
                ?: parsedParams["collectionId"]?.ifBlank { null }
                ?: parsedParams["topicId"]?.ifBlank { null }
                ?: filterKey.takeIf {
                    it.isNotBlank() &&
                        !it.startsWith("http", ignoreCase = true) &&
                        !it.contains("://") &&
                        !it.contains("/") &&
                        !it.equals(title, ignoreCase = true)
                }.orEmpty()

            var loadedItems = emptyList<MovieItem>()
            var hasMore = false

            if (candidateCategoryType.isNotBlank()) {
                val genreRes = try {
                    repository.fetchMobileBffGenreTop(
                        categoryType = candidateCategoryType,
                        page = page,
                        perPage = 18
                    )
                } catch (_: Exception) {
                    GenreTopPageResult()
                }
                if (genreRes.items.isNotEmpty()) {
                    loadedItems = genreRes.items
                    hasMore = genreRes.hasMore
                }
            }

            if (loadedItems.isEmpty()) {
                val targetTab = resolveFilterTargetTab(title, tabId)
                val sessionId = _uiState.value.mobileTabStates[targetTab]?.sessionId
                    ?: java.util.UUID.randomUUID().toString()
                val trendingRes = try {
                    repository.fetchMobileBffTrendingV2(
                        tab = targetTab,
                        page = page,
                        perPage = 18,
                        sessionId = sessionId
                    )
                } catch (_: Exception) {
                    Pair(emptyList(), false)
                }
                loadedItems = trendingRes.first
                hasMore = trendingRes.second
            }

            _uiState.update { current ->
                if (reset) {
                    current.copy(
                        mobileFilterItems = loadedItems,
                        isMobileFilterLoading = false,
                        isMobileFilterLoadingMore = false,
                        mobileFilterHasMore = hasMore && loadedItems.isNotEmpty(),
                        mobileFilterPage = page
                    )
                } else {
                    val existingKeys = current.mobileFilterItems.map { it.id.ifBlank { it.title } }.toSet()
                    val unique = loadedItems.filter { it.id.ifBlank { it.title } !in existingKeys }
                    current.copy(
                        mobileFilterItems = current.mobileFilterItems + unique,
                        isMobileFilterLoadingMore = false,
                        mobileFilterHasMore = hasMore && loadedItems.isNotEmpty(),
                        mobileFilterPage = page
                    )
                }
            }
        }
        if (reset) mobileFilterJob = job
    }

    fun openStarProfile(staffId: String, name: String = "", avatarUrl: String = "") {
        if (staffId.isBlank()) return
        starProfileJob?.cancel()
        val cachedInfo = com.example.data.api.MovieBoxBffApiClient.getCachedStaffInfo(staffId)
        val cachedList = com.example.data.api.MovieBoxBffApiClient.getCachedStaffSubjects(staffId, 1, 15)
        val placeholderInfo = cachedInfo ?: StaffProfileInfo(
            staffId = staffId,
            name = name.ifBlank { "Star Profile" },
            avatarUrl = avatarUrl
        )
        _uiState.update {
            it.copy(
                starProfileId = staffId,
                starProfileInfo = placeholderInfo,
                starProfileItems = cachedList?.items ?: emptyList(),
                isStarProfileLoading = cachedList == null,
                isStarProfileLoadingMore = false,
                starProfileHasMore = cachedList?.let { res -> res.hasMore && res.items.isNotEmpty() } ?: false,
                starProfileNextStart = if (cachedList != null) cachedList.items.size + 1 else 1,
                starProfileTotalCount = cachedList?.totalCount?.takeIf { c -> c > 0 }
                    ?: (placeholderInfo.subjectNum.takeIf { n -> n > 0 } ?: (cachedList?.items?.size ?: 0)),
                screenStack = it.screenStack + AppScreen.StarProfile(staffId = staffId, name = name, avatarUrl = avatarUrl)
            )
        }
        if (cachedInfo != null && cachedList != null) return

        starProfileJob = viewModelScope.launch {
            if (cachedInfo == null) {
                launch {
                    val info = try {
                        repository.fetchMobileBffStaffInfo(staffId)
                    } catch (_: Exception) {
                        null
                    }
                    if (info != null) {
                        _uiState.update { current ->
                            if (current.starProfileId != staffId) return@update current
                            current.copy(
                                starProfileInfo = info,
                                starProfileTotalCount = current.starProfileTotalCount.takeIf { c -> c > 0 } ?: info.subjectNum
                            )
                        }
                    }
                }
            }
            if (cachedList == null) {
                launch {
                    val listRes = try {
                        repository.fetchMobileBffStaffSubjects(staffId = staffId, start = 1, end = 15)
                    } catch (_: Exception) {
                        com.example.data.model.StaffSubjectListResult(isSuccess = false)
                    }
                    _uiState.update { current ->
                        if (current.starProfileId != staffId) return@update current
                        current.copy(
                            starProfileItems = listRes.items,
                            isStarProfileLoading = false,
                            starProfileHasMore = listRes.hasMore && listRes.items.isNotEmpty(),
                            starProfileNextStart = listRes.items.size + 1,
                            starProfileTotalCount = listRes.totalCount.takeIf { c -> c > 0 }
                                ?: (current.starProfileInfo?.subjectNum?.takeIf { n -> n > 0 } ?: listRes.items.size)
                        )
                    }
                }
            }
        }
    }

    fun loadMoreStarFilmography() {
        val state = _uiState.value
        if (state.isStarProfileLoading || state.isStarProfileLoadingMore || !state.starProfileHasMore) return
        val start = state.starProfileNextStart
        val end = start + 14
        _uiState.update { it.copy(isStarProfileLoadingMore = true) }
        viewModelScope.launch {
            val res = try {
                repository.fetchMobileBffStaffSubjects(staffId = state.starProfileId, start = start, end = end)
            } catch (_: Exception) {
                com.example.data.model.StaffSubjectListResult(isSuccess = false)
            }
            _uiState.update { current ->
                val existingKeys = current.starProfileItems.map { it.id.ifBlank { it.title } }.toSet()
                val unique = res.items.filter { it.id.ifBlank { it.title } !in existingKeys }
                current.copy(
                    starProfileItems = current.starProfileItems + unique,
                    isStarProfileLoadingMore = false,
                    starProfileHasMore = res.hasMore && res.items.isNotEmpty(),
                    starProfileNextStart = end + 1
                )
            }
        }
    }

    fun switchServer(server: AppServer) {
        if (_uiState.value.activeServer == server) return
        _uiState.update { it.copy(activeServer = server) }
        if (server == AppServer.SERVER_2 && _uiState.value.shortsTvFeedData.sections.isEmpty()) {
            loadShortsTvData()
        }
        if (server == AppServer.SERVER_3 && _uiState.value.lookrItems.isEmpty()) {
            loadLookrFeed()
        }
        if (server == AppServer.SERVER_4 && _uiState.value.storyTvItems.isEmpty()) {
            loadStoryTvFeed()
        }
        if (server == AppServer.SERVER_5 && _uiState.value.freeReelsItems.isEmpty()) {
            loadFreeReelsFeed()
        }
        if (server == AppServer.SERVER_7 && _uiState.value.kukuTvSections.isEmpty() && _uiState.value.kukuTvItems.isEmpty()) {
            loadKukuTvFeed()
        }
    }

    fun selectLookrCategory(category: LookrCategory) {
        if (_uiState.value.selectedLookrCategory.tagName == category.tagName) return
        val defaultSubTag = category.subTags.firstOrNull() ?: LookrSubTag("", "", "0")
        lookrLoadJob?.cancel()
        _uiState.update {
            it.copy(
                selectedLookrCategory = category,
                selectedLookrSubTag = defaultSubTag,
                lookrItems = emptyList(),
                lookrPage = 1,
                lookrHasMore = true,
                isLookrLoading = true,
                isLookrLoadingMore = false
            )
        }
        loadLookrFeed(isRefresh = true)
    }

    fun selectLookrSubTag(subTag: LookrSubTag) {
        if (_uiState.value.selectedLookrSubTag.tagName == subTag.tagName) return
        lookrLoadJob?.cancel()
        _uiState.update {
            it.copy(
                selectedLookrSubTag = subTag,
                lookrItems = emptyList(),
                lookrPage = 1,
                lookrHasMore = true,
                isLookrLoading = true,
                isLookrLoadingMore = false
            )
        }
        loadLookrFeed(isRefresh = true)
    }

    fun loadLookrFeed(isRefresh: Boolean = false) {
        lookrLoadJob?.cancel()
        lookrLoadJob = viewModelScope.launch {
            val currentCategory = _uiState.value.selectedLookrCategory
            val currentSubTag = _uiState.value.selectedLookrSubTag

            _uiState.update {
                it.copy(
                    isLookrLoading = true,
                    isLookrLoadingMore = false,
                    lookrItems = if (isRefresh) emptyList() else it.lookrItems
                )
            }

            try {
                // Pre-fetching Initial Pages: Shuru me page 1 ke sath-sath page 2 ka data bhi fetch kiya jata hai
                val (page1Items, hasMore1) = LookrApiClient.fetchRecommend(
                    tag = currentCategory.tagName,
                    subTag = currentSubTag.tagName,
                    opId = currentSubTag.opId,
                    page = 1,
                    pageSize = 10
                )

                var combinedItems = page1Items
                var finalPage = 1
                var finalHasMore = hasMore1

                if (hasMore1 && page1Items.isNotEmpty()) {
                    try {
                        val (page2Items, hasMore2) = LookrApiClient.fetchRecommend(
                            tag = currentCategory.tagName,
                            subTag = currentSubTag.tagName,
                            opId = currentSubTag.opId,
                            page = 2,
                            pageSize = 10
                        )
                        if (page2Items.isNotEmpty()) {
                            val existingIds = page1Items.map { it.id }.toSet()
                            val uniquePage2 = page2Items.filter { it.id !in existingIds }
                            combinedItems = page1Items + uniquePage2
                            finalPage = 2
                            finalHasMore = hasMore2
                        }
                    } catch (e: Exception) {
                        Log.w("HomeViewModel", "Error pre-fetching Lookr page 2", e)
                    }
                }

                _uiState.update {
                    it.copy(
                        lookrItems = combinedItems,
                        lookrPage = finalPage,
                        lookrHasMore = finalHasMore,
                        isLookrLoading = false,
                        isLookrLoadingMore = false
                    )
                }
            } catch (e: Exception) {
                Log.e("HomeViewModel", "Error loading Lookr feed", e)
                _uiState.update {
                    it.copy(isLookrLoading = false, isLookrLoadingMore = false)
                }
            }
        }
    }

    fun loadMoreLookrItems() {
        if (_uiState.value.isLookrLoading || _uiState.value.isLookrLoadingMore || !_uiState.value.lookrHasMore) return
        _uiState.update { it.copy(isLookrLoadingMore = true) }
        viewModelScope.launch {
            val nextPage = _uiState.value.lookrPage + 1
            val currentCategory = _uiState.value.selectedLookrCategory
            val currentSubTag = _uiState.value.selectedLookrSubTag
            try {
                val (newItems, hasMore) = LookrApiClient.fetchRecommend(
                    tag = currentCategory.tagName,
                    subTag = currentSubTag.tagName,
                    opId = currentSubTag.opId,
                    page = nextPage,
                    pageSize = 10
                )
                _uiState.update { state ->
                    val existingIds = state.lookrItems.map { it.id }.toSet()
                    val filtered = newItems.filter { it.id !in existingIds }
                    state.copy(
                        lookrItems = state.lookrItems + filtered,
                        lookrHasMore = hasMore && newItems.isNotEmpty(),
                        lookrPage = nextPage,
                        isLookrLoadingMore = false
                    )
                }
            } catch (e: Exception) {
                Log.e("HomeViewModel", "Error loading more Lookr items page=$nextPage", e)
                _uiState.update { it.copy(isLookrLoadingMore = false) }
            }
        }
    }

    fun toggleServer() {
        val nextServer = when (_uiState.value.activeServer) {
            AppServer.SERVER_1 -> AppServer.SERVER_2
            AppServer.SERVER_2 -> AppServer.SERVER_3
            AppServer.SERVER_3 -> AppServer.SERVER_4
            AppServer.SERVER_4 -> AppServer.SERVER_5
            AppServer.SERVER_5 -> AppServer.SERVER_6
            AppServer.SERVER_6 -> AppServer.SERVER_7
            AppServer.SERVER_7 -> AppServer.SERVER_1
        }
        switchServer(nextServer)
    }

    /**
     * Server 4: Story TV Feed Loader
     */
    fun loadStoryTvFeed(isRefresh: Boolean = false) {
        viewModelScope.launch {
            if (isRefresh) {
                _uiState.update { it.copy(isStoryTvLoading = true, storyTvPage = 0, storyTvHasMore = true) }
            } else {
                _uiState.update {
                    it.copy(
                        isStoryTvLoading = it.storyTvItems.isEmpty() &&
                            it.storyTvHeroItems.isEmpty() &&
                            it.storyTvSections.isEmpty() &&
                            it.storyTvTrendingEntries.isEmpty()
                    )
                }
            }
            try {
                val startedLangId = com.example.data.api.StoryTvApiClient.activeLanguageId
                if (_uiState.value.storyTvLanguages.isEmpty()) {
                    val langs = repository.fetchStoryTvLanguages()
                    val preSelected = _uiState.value.selectedStoryTvLanguage
                        ?: langs.find { it.langId == 2 }
                        ?: langs.find { it.isPreSelected }
                        ?: langs.firstOrNull()
                    if (preSelected != null) {
                        com.example.data.api.StoryTvApiClient.activeLanguageId = preSelected.langId
                    }
                    _uiState.update { it.copy(storyTvLanguages = langs, selectedStoryTvLanguage = preSelected) }
                }

                val langChanged = com.example.data.api.StoryTvApiClient.activeLanguageId != startedLangId
                val feed = repository.fetchStoryTvHomepageFeed(forceRefresh = isRefresh || langChanged)
                val flattened = buildList {
                    addAll(feed.heroItems)
                    feed.sections.forEach { addAll(it.items) }
                    feed.trendingEntries.forEach { entry ->
                        when (entry) {
                            is com.example.data.api.StoryTvMixedEntry.SingleShow -> add(entry.movie)
                            is com.example.data.api.StoryTvMixedEntry.CollectionRow -> addAll(entry.items)
                        }
                    }
                }.distinctBy { it.id }

                _uiState.update {
                    it.copy(
                        storyTvItems = flattened,
                        storyTvHeroItems = feed.heroItems,
                        storyTvSections = feed.sections,
                        storyTvTrendingSectionId = feed.trendingSectionId,
                        storyTvTrendingEntries = feed.trendingEntries,
                        storyTvIsFallbackMode = feed.isFallbackExplore,
                        storyTvHasMore = feed.trendingHasMore,
                        storyTvPage = 0,
                        isStoryTvLoading = false
                    )
                }
            } catch (e: Exception) {
                Log.e("HomeViewModel", "Error loading Story TV feed", e)
                _uiState.update { it.copy(isStoryTvLoading = false) }
            }
        }
    }

    fun loadMoreStoryTvItems() {
        val state = _uiState.value
        if (state.isStoryTvLoading || state.isStoryTvLoadingMore || !state.storyTvHasMore) return
        val nextPage = state.storyTvPage + 1
        viewModelScope.launch {
            _uiState.update { it.copy(isStoryTvLoadingMore = true) }
            try {
                if (state.storyTvIsFallbackMode || state.storyTvTrendingSectionId.isBlank()) {
                    val (items, hasMore) = repository.fetchStoryTvShows(page = nextPage, size = 50)
                    _uiState.update { cur ->
                        val existingIds = cur.storyTvItems.map { item -> item.id }.toSet()
                        val filtered = items.filter { item -> item.id !in existingIds }
                        val newEntries = filtered.map { com.example.data.api.StoryTvMixedEntry.SingleShow(it) }
                        cur.copy(
                            storyTvItems = cur.storyTvItems + filtered,
                            storyTvTrendingEntries = cur.storyTvTrendingEntries + newEntries,
                            storyTvHasMore = hasMore && items.isNotEmpty(),
                            storyTvPage = nextPage,
                            isStoryTvLoadingMore = false
                        )
                    }
                } else {
                    val (entries, hasMore) = repository.fetchStoryTvMixedGridPage(
                        sectionId = state.storyTvTrendingSectionId,
                        page = nextPage,
                        size = 20
                    )
                    _uiState.update { cur ->
                        val existingShowIds = cur.storyTvTrendingEntries
                            .filterIsInstance<com.example.data.api.StoryTvMixedEntry.SingleShow>()
                            .map { it.movie.id }
                            .toSet()
                        val existingColIds = cur.storyTvTrendingEntries
                            .filterIsInstance<com.example.data.api.StoryTvMixedEntry.CollectionRow>()
                            .map { it.id }
                            .toSet()
                        val filteredEntries = entries.filter { entry ->
                            when (entry) {
                                is com.example.data.api.StoryTvMixedEntry.SingleShow -> entry.movie.id !in existingShowIds
                                is com.example.data.api.StoryTvMixedEntry.CollectionRow -> entry.id !in existingColIds && entry.items.isNotEmpty()
                            }
                        }
                        val extraFlat = filteredEntries.flatMap { entry ->
                            when (entry) {
                                is com.example.data.api.StoryTvMixedEntry.SingleShow -> listOf(entry.movie)
                                is com.example.data.api.StoryTvMixedEntry.CollectionRow -> entry.items
                            }
                        }
                        val flatSeen = cur.storyTvItems.map { it.id }.toSet()
                        val newFlat = extraFlat.filter { it.id !in flatSeen }
                        cur.copy(
                            storyTvItems = cur.storyTvItems + newFlat,
                            storyTvTrendingEntries = cur.storyTvTrendingEntries + filteredEntries,
                            storyTvHasMore = hasMore && entries.isNotEmpty(),
                            storyTvPage = nextPage,
                            isStoryTvLoadingMore = false
                        )
                    }
                }
            } catch (e: Exception) {
                Log.e("HomeViewModel", "Error loading more Story TV items page=$nextPage", e)
                _uiState.update { it.copy(isStoryTvLoadingMore = false) }
            }
        }
    }

    fun selectStoryTvLanguage(language: com.example.data.api.StoryTvLanguage) {
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    selectedStoryTvLanguage = language,
                    isStoryTvLoading = true,
                    storyTvItems = emptyList(),
                    storyTvHeroItems = emptyList(),
                    storyTvSections = emptyList(),
                    storyTvTrendingEntries = emptyList()
                )
            }
            try {
                repository.selectStoryTvLanguage(language.langId)
            } catch (e: Exception) {
                Log.e("HomeViewModel", "Error selecting Story TV language", e)
            }
            loadStoryTvFeed(isRefresh = true)
        }
    }

    /**
     * Server 5: FreeReels Feed Loader
     */
    fun loadFreeReelsFeed(isRefresh: Boolean = false) {
        viewModelScope.launch {
            if (isRefresh) {
                _uiState.update { it.copy(isFreeReelsLoading = true, freeReelsNextCursor = "", freeReelsHasMore = true) }
            } else {
                _uiState.update { it.copy(isFreeReelsLoading = it.freeReelsItems.isEmpty()) }
            }
            try {
                val (items, nextCursor) = repository.fetchFreeReelsHome(tabKey = "514", positionIndex = "10003")
                _uiState.update {
                    it.copy(
                        freeReelsItems = items,
                        freeReelsNextCursor = nextCursor ?: "",
                        freeReelsHasMore = !nextCursor.isNullOrBlank(),
                        isFreeReelsLoading = false
                    )
                }
            } catch (e: Exception) {
                Log.e("HomeViewModel", "Error loading FreeReels feed", e)
                _uiState.update { it.copy(isFreeReelsLoading = false) }
            }
        }
    }

    fun loadMoreFreeReelsItems() {
        val state = _uiState.value
        if (state.isFreeReelsLoading || state.isFreeReelsLoadingMore || !state.freeReelsHasMore || state.freeReelsNextCursor.isBlank()) return
        val cursor = state.freeReelsNextCursor
        viewModelScope.launch {
            _uiState.update { it.copy(isFreeReelsLoadingMore = true) }
            try {
                val (items, pageInfo) = repository.fetchFreeReelsFeed(cursor)
                val (newCursor, hasMore) = pageInfo
                _uiState.update {
                    val existingIds = it.freeReelsItems.map { item -> item.id }.toSet()
                    val filtered = items.filter { item -> item.id !in existingIds }
                    it.copy(
                        freeReelsItems = it.freeReelsItems + filtered,
                        freeReelsNextCursor = newCursor ?: "",
                        freeReelsHasMore = hasMore && !newCursor.isNullOrBlank(),
                        isFreeReelsLoadingMore = false
                    )
                }
            } catch (e: Exception) {
                Log.e("HomeViewModel", "Error loading more FreeReels items", e)
                _uiState.update { it.copy(isFreeReelsLoadingMore = false) }
            }
        }
    }

    /**
     * Server 7: KukuTV Feed Loader
     */
    fun loadKukuTvFeed(
        isRefresh: Boolean = false,
        tabSlug: String = _uiState.value.selectedKukuTvTabSlug,
        filterUri: String? = _uiState.value.selectedKukuTvFilterUri
    ) {
        viewModelScope.launch {
            val cleanTab = tabSlug.ifBlank { "popular" }
            val hasExisting = _uiState.value.kukuTvHeroItems.isNotEmpty() ||
                _uiState.value.kukuTvSections.isNotEmpty() ||
                _uiState.value.kukuTvItems.isNotEmpty()
            if (isRefresh) {
                _uiState.update {
                    it.copy(
                        isKukuTvLoading = true,
                        selectedKukuTvTabSlug = cleanTab,
                        selectedKukuTvFilterUri = filterUri,
                        kukuTvPage = 1,
                        kukuTvHasMore = true
                    )
                }
            } else {
                _uiState.update { it.copy(isKukuTvLoading = !hasExisting) }
            }

            try {
                if (!filterUri.isNullOrBlank()) {
                    val (filteredItems, hasMore) = repository.fetchKukuTvMoreShows(filterUri, page = 1)
                    _uiState.update {
                        it.copy(
                            selectedKukuTvFilterUri = filterUri,
                            kukuTvItems = filteredItems,
                            kukuTvHasMore = hasMore && filteredItems.isNotEmpty(),
                            kukuTvPage = 1,
                            isKukuTvLoading = false,
                            isKukuTvLoadingMore = false
                        )
                    }
                } else {
                    val feed = repository.fetchKukuTvHomepageFeed(tabSlug = cleanTab, page = 1, forceRefresh = isRefresh)
                    _uiState.update {
                        it.copy(
                            kukuTvTabs = feed.tabs.ifEmpty { com.example.data.api.KukuTvApiClient.DEFAULT_TABS },
                            selectedKukuTvTabSlug = cleanTab,
                            kukuTvFilters = feed.filters,
                            selectedKukuTvFilterUri = null,
                            kukuTvHeroItems = feed.heroItems,
                            kukuTvSections = feed.sections,
                            kukuTvItems = feed.gridShows,
                            kukuTvHasMore = feed.hasMore,
                            kukuTvPage = 1,
                            isKukuTvLoading = false,
                            isKukuTvLoadingMore = false
                        )
                    }
                }
            } catch (e: Exception) {
                Log.e("HomeViewModel", "Error loading KukuTV feed", e)
                _uiState.update { it.copy(isKukuTvLoading = false, isKukuTvLoadingMore = false) }
            }
        }
    }

    fun selectKukuTvTab(tab: com.example.data.api.KukuTvTab) {
        if (_uiState.value.selectedKukuTvTabSlug == tab.slug && _uiState.value.selectedKukuTvFilterUri.isNullOrBlank()) return
        _uiState.update {
            it.copy(
                selectedKukuTvTabSlug = tab.slug,
                selectedKukuTvFilterUri = null,
                kukuTvFilters = emptyList(),
                kukuTvHeroItems = emptyList(),
                kukuTvSections = emptyList(),
                kukuTvItems = emptyList(),
                kukuTvPage = 1,
                kukuTvHasMore = true,
                isKukuTvLoading = true
            )
        }
        loadKukuTvFeed(isRefresh = true, tabSlug = tab.slug, filterUri = null)
    }

    fun selectKukuTvFilter(filter: com.example.data.api.KukuTvGenreFilter?) {
        val rawUri = filter?.uri?.takeIf { it.isNotBlank() }
        val targetUri = if (rawUri != null && rawUri.contains("/home/all", ignoreCase = true)) null else rawUri
        if (_uiState.value.selectedKukuTvFilterUri == targetUri) return
        if (targetUri == null) {
            _uiState.update {
                it.copy(
                    selectedKukuTvFilterUri = null,
                    kukuTvItems = emptyList(),
                    isKukuTvLoading = true
                )
            }
            loadKukuTvFeed(isRefresh = false, tabSlug = _uiState.value.selectedKukuTvTabSlug, filterUri = null)
        } else {
            _uiState.update {
                it.copy(
                    selectedKukuTvFilterUri = targetUri,
                    kukuTvItems = emptyList(),
                    kukuTvPage = 1,
                    kukuTvHasMore = true,
                    isKukuTvLoading = true
                )
            }
            loadKukuTvFeed(isRefresh = true, tabSlug = _uiState.value.selectedKukuTvTabSlug, filterUri = targetUri)
        }
    }

    fun loadMoreKukuTvItems() {
        val state = _uiState.value
        if (state.isKukuTvLoading || state.isKukuTvLoadingMore || !state.kukuTvHasMore) return
        val nextPage = state.kukuTvPage + 1
        val requestedTab = state.selectedKukuTvTabSlug
        val requestedFilter = state.selectedKukuTvFilterUri
        viewModelScope.launch {
            _uiState.update { it.copy(isKukuTvLoadingMore = true) }
            try {
                if (!requestedFilter.isNullOrBlank()) {
                    val result = kotlinx.coroutines.withTimeoutOrNull(10_000L) {
                        repository.fetchKukuTvMoreShows(requestedFilter, page = nextPage)
                    } ?: Pair(emptyList<MovieItem>(), false)
                    _uiState.update { cur ->
                        if (cur.selectedKukuTvTabSlug != requestedTab || cur.selectedKukuTvFilterUri != requestedFilter) {
                            return@update cur.copy(isKukuTvLoadingMore = false)
                        }
                        val existingIds = cur.kukuTvItems.map { it.id }.toSet()
                        val unique = result.first.filter { it.id !in existingIds }
                        cur.copy(
                            kukuTvItems = cur.kukuTvItems + unique,
                            kukuTvHasMore = result.second && unique.isNotEmpty(),
                            kukuTvPage = nextPage,
                            isKukuTvLoadingMore = false
                        )
                    }
                } else {
                    val feed = kotlinx.coroutines.withTimeoutOrNull(10_000L) {
                        repository.fetchKukuTvHomepageFeed(tabSlug = requestedTab, page = nextPage)
                    }
                    if (feed == null) {
                        _uiState.update { it.copy(isKukuTvLoadingMore = false, kukuTvHasMore = false) }
                        return@launch
                    }
                    val incomingRows = feed.sections
                    val incomingShows = (feed.gridShows + incomingRows.flatMap { it.items }).distinctBy { it.id }
                    _uiState.update { cur ->
                        if (cur.selectedKukuTvTabSlug != requestedTab || cur.selectedKukuTvFilterUri != requestedFilter) {
                            return@update cur.copy(isKukuTvLoadingMore = false)
                        }
                        val existingSectionIds = cur.kukuTvSections.map { it.id }.toSet()
                        val newSections = incomingRows.filter { it.id !in existingSectionIds }
                        val existingGridIds = cur.kukuTvItems.map { it.id }.toSet()
                        val newGridShows = feed.gridShows.filter { it.id !in existingGridIds }
                        val finalGridShows = if (newSections.isEmpty() && newGridShows.isEmpty()) {
                            incomingShows.filter { it.id !in existingGridIds }
                        } else {
                            newGridShows
                        }
                        cur.copy(
                            kukuTvSections = cur.kukuTvSections + newSections,
                            kukuTvItems = cur.kukuTvItems + finalGridShows,
                            kukuTvHasMore = feed.hasMore && (newSections.isNotEmpty() || finalGridShows.isNotEmpty()),
                            kukuTvPage = nextPage,
                            isKukuTvLoadingMore = false
                        )
                    }
                }
            } catch (e: Exception) {
                Log.e("HomeViewModel", "Error loading more KukuTV items page=$nextPage", e)
                _uiState.update { it.copy(isKukuTvLoadingMore = false, kukuTvHasMore = false) }
            }
        }
    }

    fun loadShortsTvData() {
        viewModelScope.launch {
            _uiState.update { it.copy(isShortsTvLoading = it.shortsTvFeedData.sections.isEmpty() && it.vskitFilterShortsList.isEmpty()) }
            try {
                val feed = repository.refreshShortsTvFeed()
                val (filterList, filterHasMore) = repository.fetchFilterShortsList(page = 1, perPage = 24, channelId = 1012)
                _uiState.update {
                    it.copy(
                        shortsTvFeedData = feed,
                        vskitFilterShortsList = filterList,
                        vskitFilterHasMore = filterHasMore,
                        vskitFilterPage = 1,
                        isShortsTvLoading = false
                    )
                }
                // Automatic background load without requiring scroll
                startVskitAutoLoad()
            } catch (_: Exception) {
                _uiState.update { it.copy(isShortsTvLoading = false) }
            }
        }
    }

    /**
     * Automatically loads all available pages sequentially in background
     * without requiring user to scroll, keeping UI smooth.
     */
    fun startVskitAutoLoad() {
        vskitAutoLoadJob?.cancel()
        vskitAutoLoadJob = viewModelScope.launch {
            var currentPage = 2
            var hasMore = true
            // Pre-load up to 20 pages automatically in background
            while (hasMore && currentPage <= 20 && isActive) {
                try {
                    delay(350)
                    val (moreList, more) = repository.fetchFilterShortsList(
                        page = currentPage,
                        perPage = 24,
                        channelId = 1012
                    )
                    hasMore = more && moreList.isNotEmpty()
                    if (moreList.isNotEmpty()) {
                        _uiState.update { state ->
                            val combined = (state.vskitFilterShortsList + moreList).distinctBy { m -> m.id }
                            state.copy(
                                vskitFilterShortsList = combined,
                                vskitFilterPage = currentPage,
                                vskitFilterHasMore = hasMore,
                                isVskitFilterLoadingMore = false
                            )
                        }
                    } else {
                        hasMore = false
                        break
                    }
                    currentPage++
                } catch (_: Exception) {
                    hasMore = false
                    break
                }
            }
            // When auto-loading completes, mark hasMore to false and clear loading state so bottom indicator never lingers
            _uiState.update { state ->
                state.copy(
                    vskitFilterHasMore = false,
                    isVskitFilterLoadingMore = false
                )
            }
        }
    }

    /**
     * Infinite loader for VSKit filter API when user reaches bottom
     */
    fun loadMoreVskitFilterShorts() {
        val current = _uiState.value
        if (current.isVskitFilterLoadingMore || !current.vskitFilterHasMore || vskitAutoLoadJob?.isActive == true) return
        val nextPage = current.vskitFilterPage + 1
        viewModelScope.launch {
            _uiState.update { it.copy(isVskitFilterLoadingMore = true) }
            try {
                val (moreList, hasMore) = repository.fetchFilterShortsList(
                    page = nextPage,
                    perPage = 24,
                    channelId = 1012
                )
                val effectiveHasMore = hasMore && moreList.isNotEmpty()
                _uiState.update {
                    it.copy(
                        vskitFilterShortsList = (it.vskitFilterShortsList + moreList).distinctBy { m -> m.id },
                        vskitFilterHasMore = effectiveHasMore,
                        vskitFilterPage = nextPage,
                        isVskitFilterLoadingMore = false
                    )
                }
            } catch (_: Exception) {
                _uiState.update { it.copy(isVskitFilterLoadingMore = false, vskitFilterHasMore = false) }
            }
        }
    }

    fun loadMoreShortsTvRecommend() {
        val current = _uiState.value
        if (current.isShortsTvRecommendLoadingMore || !current.shortsTvRecommendHasMore) return
        val nextPage = current.shortsTvRecommendPage + 1
        viewModelScope.launch {
            _uiState.update { it.copy(isShortsTvRecommendLoadingMore = true) }
            try {
                val (moreList, hasMore) = repository.fetchShortsRecommendList(page = nextPage)
                _uiState.update {
                    it.copy(
                        shortsTvRecommendList = (it.shortsTvRecommendList + moreList).distinctBy { m -> m.id },
                        shortsTvRecommendHasMore = hasMore,
                        shortsTvRecommendPage = nextPage,
                        isShortsTvRecommendLoadingMore = false
                    )
                }
            } catch (_: Exception) {
                _uiState.update { it.copy(isShortsTvRecommendLoadingMore = false) }
            }
        }
    }

    fun refresh() {
        viewModelScope.launch {
            _uiState.update { it.copy(isRefreshing = true) }
            if (_uiState.value.activeServer == AppServer.SERVER_2) {
                try {
                    val feed = repository.refreshShortsTvFeed()
                    val (filterList, filterHasMore) = repository.fetchFilterShortsList(page = 1, perPage = 24, channelId = 1012)
                    _uiState.update {
                        it.copy(
                            shortsTvFeedData = feed,
                            vskitFilterShortsList = filterList,
                            vskitFilterHasMore = filterHasMore,
                            vskitFilterPage = 1,
                            isRefreshing = false
                        )
                    }
                    startVskitAutoLoad()
                } catch (_: Exception) {
                    _uiState.update { it.copy(isRefreshing = false) }
                }
            } else if (_uiState.value.activeServer == AppServer.SERVER_1 && !_uiState.value.useMobileBffFallback) {
                refreshMobileBffTab(_uiState.value.activeMobileTab)
            } else {
                val updatedFeed = repository.refreshHomeFeed()
                _uiState.update { state ->
                    val filtered = computeFilteredSections(
                        updatedFeed.sections,
                        state.selectedCategoryFilter,
                        state.selectedPlatform
                    )
                    state.copy(
                        feedData = updatedFeed,
                        isRefreshing = false,
                        filteredSections = filtered
                    )
                }
            }
        }
    }

    fun selectCategoryFilter(filter: String) {
        _uiState.update { state ->
            val newFilter = if (state.selectedCategoryFilter == filter) "All" else filter
            val filtered = computeFilteredSections(
                state.feedData.sections,
                newFilter,
                state.selectedPlatform
            )
            state.copy(
                selectedCategoryFilter = newFilter,
                filteredSections = filtered
            )
        }
    }

    fun selectPlatform(platform: String?) {
        _uiState.update { state ->
            val newPlatform = if (state.selectedPlatform == platform) null else platform
            val filtered = computeFilteredSections(
                state.feedData.sections,
                state.selectedCategoryFilter,
                newPlatform
            )
            state.copy(
                selectedPlatform = newPlatform,
                filteredSections = filtered
            )
        }
    }

    fun onSearchQueryChanged(query: String) {
        // Only update typing input and query live search suggestions - do NOT navigate or show search results yet!
        _uiState.update {
            it.copy(
                searchQuery = query,
            )
        }

        suggestJob?.cancel()
        val trimmed = query.trim()
        if (trimmed.isBlank()) {
            _uiState.update {
                it.copy(
                    searchSuggestions = emptyList(),
                    isSearchingSuggestions = false,
                    committedSearchQuery = "",
                    searchResults = emptyList()
                )
            }
            return
        }

        suggestJob = viewModelScope.launch {
            delay(150) // fast debounce typing
            _uiState.update { it.copy(isSearchingSuggestions = true) }
            val suggestions = when (_uiState.value.activeServer) {
                AppServer.SERVER_5 -> {
                    val remoteSuggestions = try {
                        com.example.data.api.FreeReelsApiClient.fetchSearchKeywords(trimmed)
                    } catch (_: Exception) {
                        emptyList()
                    }
                    val localSuggestions = _uiState.value.freeReelsItems.map { it.title }
                        .filter { it.contains(trimmed, ignoreCase = true) }
                        .distinct()
                    (remoteSuggestions + localSuggestions).distinct()
                }
                AppServer.SERVER_4 -> {
                    val remoteSuggestions = try {
                        repository.fetchStoryTvSearchSuggestions(trimmed)
                    } catch (_: Exception) {
                        emptyList()
                    }
                    val localSuggestions = _uiState.value.storyTvItems.map { it.title }
                        .filter { it.contains(trimmed, ignoreCase = true) }
                    (remoteSuggestions + localSuggestions).distinct()
                }
                AppServer.SERVER_7 -> {
                    val remoteSuggestions = try {
                        repository.fetchKukuTvSearchSuggestions(trimmed)
                    } catch (_: Exception) {
                        emptyList()
                    }
                    val localPool = _uiState.value.kukuTvHeroItems +
                        _uiState.value.kukuTvSections.flatMap { it.items } +
                        _uiState.value.kukuTvItems
                    val localSuggestions = localPool.map { it.title }
                        .filter { it.contains(trimmed, ignoreCase = true) }
                    (remoteSuggestions + localSuggestions).distinct()
                }
                AppServer.SERVER_3 -> {
                    val remoteSuggestions = try {
                        LookrApiClient.fetchSearchSuggestions(trimmed)
                    } catch (_: Exception) {
                        emptyList()
                    }
                    val localSuggestions = _uiState.value.lookrItems.map { it.title }
                        .filter { it.contains(trimmed, ignoreCase = true) }
                        .distinct()
                    (remoteSuggestions + localSuggestions).distinct()
                }
                AppServer.SERVER_2 -> {
                    val remoteSuggestions = try {
                        repository.fetchShortsSearchSuggestions(trimmed)
                    } catch (_: Exception) {
                        emptyList()
                    }
                    val localItems = _uiState.value.shortsTvFeedData.sections.flatMap { it.items } + _uiState.value.shortsTvRecommendList
                    val localSuggestions = localItems.map { it.title }
                        .filter { it.contains(trimmed, ignoreCase = true) }
                        .distinct()
                    (remoteSuggestions + localSuggestions).distinct()
                }
                else -> {
                    val remoteSuggestions = try {
                        repository.fetchSearchSuggestions(trimmed)
                    } catch (_: Exception) {
                        emptyList()
                    }
                    val localSuggestions = if (remoteSuggestions.isEmpty()) {
                        (collectAllMobileBffItems() + _uiState.value.feedData.sections.flatMap { it.items })
                            .map { it.title }
                            .filter { it.contains(trimmed, ignoreCase = true) }
                            .distinct()
                    } else {
                        emptyList()
                    }
                    (remoteSuggestions + localSuggestions).distinct()
                }
            }
            _uiState.update {
                it.copy(
                    searchSuggestions = suggestions,
                    isSearchingSuggestions = false
                )
            }
        }
    }

    fun selectMovieBoxSearchTab(tab: MovieBoxSearchTab) {
        if (_uiState.value.selectedMovieBoxSearchTab == tab) return
        _uiState.update { it.copy(selectedMovieBoxSearchTab = tab) }
        val q = _uiState.value.committedSearchQuery.trim()
        if (q.isNotBlank()) {
            submitSearch(q)
        }
    }

    fun selectKukuTvSearchLanguage(languageId: String) {
        val currentId = _uiState.value.selectedKukuTvSearchLanguageId
        if (currentId == languageId && _uiState.value.committedSearchQuery.isNotBlank()) return
        _uiState.update { it.copy(selectedKukuTvSearchLanguageId = languageId) }
        val q = _uiState.value.committedSearchQuery.trim()
        if (q.isNotBlank()) {
            submitSearch(q)
        }
    }

    /**
     * Triggered ONLY when the user presses Enter on the keyboard OR selects a suggestion!
     * As explicitly requested: "jab tab search par type karke enter na kare ya suggetion select na kare search result search search par nhi jayega ok"
     */
    fun submitSearch(query: String? = null) {
        val q = (query ?: _uiState.value.searchQuery).trim()
        if (q.isBlank()) return

        com.example.data.repository.RecentSearchesManager.addSearchQuery(_uiState.value.activeServer, q)

        suggestJob?.cancel()
        searchJob?.cancel()

        _uiState.update {
            it.copy(
                searchQuery = q,
                committedSearchQuery = q,
                searchSuggestions = emptyList(),
                isSearchingSuggestions = false,
                isSearchingMovies = true
            )
        }

        searchJob = viewModelScope.launch {
            if (_uiState.value.activeServer == AppServer.SERVER_5) {
                // Server 5 (FreeReels) search
                val freeReelsMatches = try {
                    repository.searchFreeReels(q)
                } catch (_: Exception) {
                    emptyList()
                }
                val localMatches = _uiState.value.freeReelsItems
                    .distinctBy { it.id }
                    .filter {
                        it.title.contains(q, ignoreCase = true) ||
                                it.genre.contains(q, ignoreCase = true) ||
                                it.description.contains(q, ignoreCase = true)
                    }
                val combined = (freeReelsMatches + localMatches).distinctBy { it.id }
                _uiState.update {
                    it.copy(
                        searchResults = if (combined.isNotEmpty()) combined else localMatches,
                        isSearchingMovies = false,
                        hasMoreSearchResults = false,
                        isMovieBoxSearchAutoLoading = false
                    )
                }
            } else if (_uiState.value.activeServer == AppServer.SERVER_4) {
                // Server 4 (Story TV) search
                val storyMatches = try {
                    repository.searchStoryTv(q)
                } catch (_: Exception) {
                    emptyList()
                }
                val localMatches = _uiState.value.storyTvItems
                    .distinctBy { it.id }
                    .filter {
                        it.title.contains(q, ignoreCase = true) ||
                                it.genre.contains(q, ignoreCase = true) ||
                                it.description.contains(q, ignoreCase = true)
                    }
                val combined = (storyMatches + localMatches).distinctBy { it.id }
                _uiState.update {
                    it.copy(
                        searchResults = if (combined.isNotEmpty()) combined else localMatches,
                        isSearchingMovies = false,
                        hasMoreSearchResults = false,
                        isMovieBoxSearchAutoLoading = false
                    )
                }
            } else if (_uiState.value.activeServer == AppServer.SERVER_7) {
                // Server 7 (KukuTV) search with language filter tabs + pagination
                kukuTvSearchPage = 1
                kukuTvSearchHasMore = false
                isKukuTvSearchLoadingNextPage = false

                val activeLangId = _uiState.value.selectedKukuTvSearchLanguageId.ifBlank { "1" }
                val kukuRes = try {
                    kotlinx.coroutines.withTimeoutOrNull(10_000L) {
                        repository.searchKukuTvWithLanguages(q, languageId = activeLangId, page = 1)
                    } ?: com.example.data.api.KukuTvSearchResult()
                } catch (_: Exception) {
                    com.example.data.api.KukuTvSearchResult()
                }
                val resolvedLanguages = when {
                    kukuRes.languages.isNotEmpty() -> kukuRes.languages
                    _uiState.value.kukuTvSearchLanguages.isNotEmpty() -> _uiState.value.kukuTvSearchLanguages
                    else -> com.example.data.api.KukuTvApiClient.DEFAULT_SEARCH_LANGUAGES
                }
                val resolvedLangId = activeLangId.ifBlank { kukuRes.selectedLanguageId }
                    .ifBlank { resolvedLanguages.firstOrNull { it.isSelected }?.id.orEmpty() }
                    .ifBlank { resolvedLanguages.firstOrNull()?.id.orEmpty() }

                val localPool = _uiState.value.kukuTvHeroItems +
                    _uiState.value.kukuTvSections.filter { it.type != "KUKUTV_GENRE_CARDS" }.flatMap { it.items } +
                    _uiState.value.kukuTvItems
                val localMatches = if (activeLangId.isBlank() || activeLangId == "1") {
                    localPool
                        .distinctBy { it.id }
                        .filter {
                            it.title.contains(q, ignoreCase = true) ||
                                it.genre.contains(q, ignoreCase = true) ||
                                it.description.contains(q, ignoreCase = true)
                        }
                } else {
                    emptyList()
                }

                val combined = if (kukuRes.items.isNotEmpty()) {
                    kukuRes.items.distinctBy { it.id }
                } else {
                    localMatches
                }
                kukuTvSearchHasMore = kukuRes.hasMore && kukuRes.items.isNotEmpty()

                _uiState.update {
                    it.copy(
                        searchResults = combined,
                        kukuTvSearchLanguages = resolvedLanguages,
                        selectedKukuTvSearchLanguageId = resolvedLangId,
                        isSearchingMovies = false,
                        hasMoreSearchResults = kukuTvSearchHasMore,
                        isMovieBoxSearchAutoLoading = false
                    )
                }
            } else if (_uiState.value.activeServer == AppServer.SERVER_3) {
                // Server 3 (Lookr) search
                val lookrMatches = try {
                    LookrApiClient.searchMovies(q)
                } catch (_: Exception) {
                    emptyList()
                }
                val localMatches = _uiState.value.lookrItems
                    .distinctBy { it.id }
                    .filter {
                        it.title.contains(q, ignoreCase = true) ||
                                it.genre.contains(q, ignoreCase = true) ||
                                it.description.contains(q, ignoreCase = true)
                    }

                val combined = (lookrMatches + localMatches).distinctBy { it.id }
                _uiState.update {
                    it.copy(
                        searchResults = if (combined.isNotEmpty()) combined else localMatches,
                        isSearchingMovies = false,
                        hasMoreSearchResults = false,
                        isMovieBoxSearchAutoLoading = false
                    )
                }
            } else if (_uiState.value.activeServer == AppServer.SERVER_2) {
                // Server 2 search with pagination support
                vskitSearchPage = 1
                vskitSearchHasMore = false
                isVskitSearchLoadingNextPage = false

                val vskitMatches = try {
                    repository.searchShorts(q, page = 1, perPage = 20)
                } catch (_: Exception) {
                    emptyList()
                }
                vskitSearchHasMore = vskitMatches.size >= 20
                val localMatches = (_uiState.value.shortsTvFeedData.sections.flatMap { it.items } + _uiState.value.shortsTvRecommendList)
                    .distinctBy { it.id }
                    .filter {
                        it.title.contains(q, ignoreCase = true) ||
                                it.genre.contains(q, ignoreCase = true) ||
                                it.description.contains(q, ignoreCase = true)
                    }

                val combined = (vskitMatches + localMatches).distinctBy { it.id }
                _uiState.update {
                    it.copy(
                        searchResults = if (combined.isNotEmpty()) combined else localMatches,
                        isSearchingMovies = false,
                        hasMoreSearchResults = vskitSearchHasMore,
                        isMovieBoxSearchAutoLoading = false
                    )
                }
            } else {
                // Server 1 search (MovieBox Mobile BFF Primary with H5 Fallback)
                val activeTab = _uiState.value.selectedMovieBoxSearchTab
                val localMatches = if (activeTab == MovieBoxSearchTab.ALL) {
                    (collectAllMobileBffItems() + _uiState.value.feedData.sections.flatMap { it.items })
                        .distinctBy { it.id.ifBlank { it.title } }
                        .filter {
                            it.title.contains(q, ignoreCase = true) ||
                                it.genre.contains(q, ignoreCase = true) ||
                                it.country.contains(q, ignoreCase = true)
                        }
                } else {
                    emptyList()
                }

                movieBoxSearchPage = 1
                movieBoxSearchHasMore = false
                isMovieBoxSearchLoadingNextPage = false

                val (page1Matches, initialHasMore) = try {
                    repository.searchMoviesPage(q, page = 1, perPage = 20, tab = activeTab)
                } catch (e: Exception) {
                    android.util.Log.e("HomeViewModel", "Remote search error page 1 for '$q' (${activeTab.apiTabId})", e)
                    Pair(emptyList<MovieItem>(), false)
                }

                movieBoxSearchPage = 1
                movieBoxSearchHasMore = initialHasMore && page1Matches.isNotEmpty()

                val initialCombined = if (page1Matches.isNotEmpty()) {
                    page1Matches.distinctBy { "${it.id.ifBlank { it.title }}_${it.source}" }
                } else {
                    localMatches
                }

                _uiState.update {
                    it.copy(
                        searchResults = initialCombined,
                        isSearchingMovies = false,
                        isMovieBoxSearchAutoLoading = false,
                        hasMoreSearchResults = movieBoxSearchHasMore
                    )
                }
            }
        }
    }

    fun loadMoreSearchResults() {
        val activeSrv = _uiState.value.activeServer
        val q = _uiState.value.committedSearchQuery.trim()
        if (q.isBlank()) return

        if (activeSrv == AppServer.SERVER_2) {
            if (!vskitSearchHasMore || isVskitSearchLoadingNextPage) return
            viewModelScope.launch {
                if (!vskitSearchHasMore || isVskitSearchLoadingNextPage) return@launch
                isVskitSearchLoadingNextPage = true
                _uiState.update { it.copy(isMovieBoxSearchAutoLoading = true) }

                val nextPage = vskitSearchPage + 1
                val items = try {
                    repository.searchShorts(q, page = nextPage, perPage = 20)
                } catch (_: Exception) {
                    emptyList()
                }

                vskitSearchPage = nextPage
                val existingIds = _uiState.value.searchResults.map { it.id }.toSet()
                val newUnique = items.filter { it.id !in existingIds }
                vskitSearchHasMore = items.size >= 20 && newUnique.isNotEmpty()
                isVskitSearchLoadingNextPage = false

                _uiState.update { state ->
                    state.copy(
                        searchResults = if (newUnique.isNotEmpty()) state.searchResults + newUnique else state.searchResults,
                        hasMoreSearchResults = vskitSearchHasMore,
                        isMovieBoxSearchAutoLoading = false
                    )
                }
            }
            return
        }

        if (activeSrv == AppServer.SERVER_7) {
            if (!kukuTvSearchHasMore || isKukuTvSearchLoadingNextPage) return
            val activeLangId = _uiState.value.selectedKukuTvSearchLanguageId.ifBlank { "1" }
            viewModelScope.launch {
                if (!kukuTvSearchHasMore || isKukuTvSearchLoadingNextPage) return@launch
                isKukuTvSearchLoadingNextPage = true
                _uiState.update { it.copy(isMovieBoxSearchAutoLoading = true) }

                val nextPage = kukuTvSearchPage + 1
                try {
                    val res = kotlinx.coroutines.withTimeoutOrNull(8_000L) {
                        repository.searchKukuTvWithLanguages(q, languageId = activeLangId, page = nextPage)
                    } ?: com.example.data.api.KukuTvSearchResult()

                    if (_uiState.value.committedSearchQuery.trim() != q ||
                        _uiState.value.selectedKukuTvSearchLanguageId.ifBlank { "1" } != activeLangId
                    ) {
                        _uiState.update { it.copy(isMovieBoxSearchAutoLoading = false) }
                        return@launch
                    }

                    kukuTvSearchPage = nextPage
                    val existingIds = _uiState.value.searchResults.map { it.id }.toSet()
                    val newUnique = res.items.filter { it.id !in existingIds }
                    // KukuTV v3 search repeats the final short page instead of returning 0 items
                    kukuTvSearchHasMore = res.hasMore && res.items.size >= 20 && newUnique.isNotEmpty()

                    _uiState.update { state ->
                        state.copy(
                            searchResults = if (newUnique.isNotEmpty()) state.searchResults + newUnique else state.searchResults,
                            hasMoreSearchResults = kukuTvSearchHasMore,
                            isMovieBoxSearchAutoLoading = false
                        )
                    }
                } catch (_: Exception) {
                    kukuTvSearchHasMore = false
                    _uiState.update {
                        it.copy(
                            hasMoreSearchResults = false,
                            isMovieBoxSearchAutoLoading = false
                        )
                    }
                } finally {
                    isKukuTvSearchLoadingNextPage = false
                }
            }
            return
        }

        if (activeSrv != AppServer.SERVER_1) return
        if (!movieBoxSearchHasMore || isMovieBoxSearchLoadingNextPage) return

        val activeTab = _uiState.value.selectedMovieBoxSearchTab

        viewModelScope.launch {
            if (!movieBoxSearchHasMore || isMovieBoxSearchLoadingNextPage) return@launch
            isMovieBoxSearchLoadingNextPage = true
            _uiState.update { it.copy(isMovieBoxSearchAutoLoading = true) }

            val nextPage = movieBoxSearchPage + 1
            val (items, hasMore) = try {
                repository.searchMoviesPage(q, page = nextPage, perPage = 20, tab = activeTab)
            } catch (_: Exception) {
                Pair(emptyList<MovieItem>(), false)
            }

            if (_uiState.value.committedSearchQuery.trim() != q ||
                _uiState.value.selectedMovieBoxSearchTab != activeTab
            ) {
                isMovieBoxSearchLoadingNextPage = false
                return@launch
            }

            movieBoxSearchPage = nextPage
            movieBoxSearchHasMore = hasMore && items.isNotEmpty()
            isMovieBoxSearchLoadingNextPage = false

            if (items.isNotEmpty()) {
                _uiState.update { state ->
                    val existingKeys = state.searchResults.map { "${it.id.ifBlank { it.title }}_${it.source}" }.toSet()
                    val newUnique = items.filter { "${it.id.ifBlank { it.title }}_${it.source}" !in existingKeys }
                    state.copy(
                        searchResults = state.searchResults + newUnique,
                        isMovieBoxSearchAutoLoading = false,
                        hasMoreSearchResults = movieBoxSearchHasMore && newUnique.isNotEmpty()
                    )
                }
            } else {
                _uiState.update {
                    it.copy(
                        isMovieBoxSearchAutoLoading = false,
                        hasMoreSearchResults = false
                    )
                }
            }
        }
    }

    fun clearSearch() {
        suggestJob?.cancel()
        searchJob?.cancel()
        movieBoxSearchPage = 1
        movieBoxSearchHasMore = false
        isMovieBoxSearchLoadingNextPage = false
        vskitSearchPage = 1
        vskitSearchHasMore = false
        isVskitSearchLoadingNextPage = false
        kukuTvSearchPage = 1
        kukuTvSearchHasMore = false
        isKukuTvSearchLoadingNextPage = false
        _uiState.update {
            it.copy(
                searchQuery = "",
                committedSearchQuery = "",
                searchSuggestions = emptyList(),
                searchResults = emptyList(),
                isSearchingMovies = false,
                isSearchingSuggestions = false,
                isMovieBoxSearchAutoLoading = false,
                hasMoreSearchResults = false,
                selectedMovieBoxSearchTab = MovieBoxSearchTab.ALL,
                kukuTvSearchLanguages = emptyList(),
                selectedKukuTvSearchLanguageId = ""
            )
        }
    }

    fun openSearch() {
        clearSearch()
        _uiState.update {
            it.copy(
                isSearchOpen = true,
                screenStack = it.screenStack + AppScreen.Search
            )
        }
    }

    fun openSearchWithQuery(query: String) {
        val q = query.trim()
        _uiState.update {
            it.copy(
                searchQuery = q,
                committedSearchQuery = q,
                isSearchOpen = true,
                screenStack = it.screenStack + AppScreen.Search
            )
        }
    }

    fun toggleSearch(open: Boolean? = null) {
        val currentlyOpen = _uiState.value.currentScreen is AppScreen.Search
        val targetOpen = open ?: !currentlyOpen
        if (targetOpen) {
            openSearch()
        } else {
            navigateBack()
        }
    }

    fun openDownloads() {
        _uiState.update {
            it.copy(
                screenStack = it.screenStack + AppScreen.Downloads
            )
        }
    }

    fun openWatchHistory() {
        _uiState.update {
            it.copy(
                screenStack = it.screenStack + AppScreen.WatchHistory
            )
        }
    }

    fun clearRecentSearches() {
        com.example.data.repository.RecentSearchesManager.clearRecentSearches(_uiState.value.activeServer)
    }

    fun removeRecentSearch(query: String) {
        com.example.data.repository.RecentSearchesManager.removeSearchQuery(_uiState.value.activeServer, query)
    }

    fun playHistoryItem(item: com.example.data.model.WatchHistoryItem) {
        val isStorySource = item.source.equals("storytv", ignoreCase = true)
        val isFreeReelsSource = item.source.equals("freereels", ignoreCase = true)
        val isKukuTvSource = item.source.equals("kukutv", ignoreCase = true)
        val isVskitSource = item.source.equals("vskit", ignoreCase = true)
        val shouldPlayInShorts = isVskitSource ||
            isStorySource ||
            isFreeReelsSource ||
            isKukuTvSource ||
            item.subjectType == 7

        val resolvedSubjectType = when {
            (isVskitSource || isStorySource || isFreeReelsSource || isKukuTvSource) && item.subjectType <= 1 -> 7
            item.isSeries && !shouldPlayInShorts && item.subjectType <= 1 -> 2
            else -> item.subjectType
        }

        val movie = MovieItem(
            id = item.movieId,
            title = item.title,
            description = item.genre,
            coverUrl = item.coverUrl,
            backdropUrl = item.backdropUrl,
            rating = "",
            genre = item.genre,
            releaseDate = "",
            releaseYear = "",
            country = "",
            corner = "",
            detailPath = item.detailPath,
            isShort = shouldPlayInShorts,
            subjectType = resolvedSubjectType,
            source = item.source,
            isSeries = item.isSeries,
            isVskitServer = isVskitSource,
            isStoryTvServer = isStorySource,
            isFreeReelsServer = isFreeReelsSource,
            isKukuTvServer = isKukuTvSource
        )

        if (shouldPlayInShorts) {
            val targetEp = if (item.episode > 0) item.episode else 1
            openShortsPlayer(movie, initialEpisode = targetEp)
        } else {
            _uiState.update {
                it.copy(
                    selectedMovie = movie,
                    playingMovie = movie,
                    screenStack = it.screenStack + AppScreen.MovieDetail(
                        movie = movie,
                        playlist = emptyList(),
                        isFromShortsPage = false,
                        isDownloaded = false,
                        downloadedSeason = if (item.isSeries) item.season.coerceAtLeast(1) else 0,
                        downloadedEpisode = if (item.isSeries) item.episode.coerceAtLeast(1) else 0,
                        initialSeekMs = item.lastPositionMs
                    )
                )
            }
        }
    }

    fun openDownloadPicker(
        movie: MovieItem,
        seasons: List<SeasonInfo> = emptyList(),
        episodes: List<Int> = emptyList(),
        initialSeason: Int = 1,
        initialDub: DubLanguage? = null,
        isShorts: Boolean = false
    ) {
        _uiState.update {
            it.copy(
                screenStack = it.screenStack + AppScreen.DownloadPicker(
                    movie = movie,
                    seasons = seasons,
                    episodes = episodes,
                    initialSeason = initialSeason,
                    initialDub = initialDub,
                    isShorts = isShorts
                )
            )
        }
    }

    fun openSaavnCollection(mediaItem: MediaItem) {
        _uiState.update {
            it.copy(
                screenStack = it.screenStack + AppScreen.SaavnCollection(mediaItem = mediaItem)
            )
        }
    }

    fun openSaavnViewMore(title: String, items: List<MovieItem>) {
        val section = CategorySection(
            id = "saavn_${title.lowercase()}",
            title = title,
            type = "MUSIC",
            items = items
        )
        _uiState.update {
            it.copy(
                selectedSectionPage = section,
                isGenrePageShorts = false,
                isGenrePageLandscape = false,
                genrePageMovies = items,
                genrePageCurrentPage = 1,
                genrePageHasMore = true,
                isGenrePageLoading = false,
                isGenrePageLoadingMore = false,
                screenStack = it.screenStack + AppScreen.Genre(
                    section = section,
                    isShortsPage = false,
                    isLandscape = false
                )
            )
        }
    }

    fun openOfflineTask(task: DownloadTaskUi) {
        val sortedEps = task.episodes.sortedWith(
            compareBy<DownloadItem> { it.seasonNumber }.thenBy { it.episodeNumber }
        )
        val firstEp = sortedEps.firstOrNull() ?: return
        val isShortTask = task.isShort ||
            task.mediaType == DownloadTaskMediaType.SHORTS ||
            task.subjectType == 7

        val movie = MovieItem(
            id = task.movieId,
            title = task.title,
            description = "Downloaded Offline Video (${task.quality})",
            coverUrl = task.coverUrl,
            backdropUrl = task.backdropUrl,
            rating = "10",
            genre = task.dubLabel.ifBlank { "Offline" },
            corner = task.quality,
            detailPath = task.detailPath,
            directUrl = firstEp.localFilePath,
            isShort = isShortTask,
            subjectType = if (isShortTask) 7 else task.subjectType,
            source = task.source,
            isSeries = task.isSeries || sortedEps.size > 1,
            dubs = if (task.dubLabel.isNotBlank()) listOf(DubLanguage(lanName = task.dubLabel)) else emptyList()
        )

        if (isShortTask) {
            _uiState.update {
                it.copy(
                    selectedMovie = movie,
                    screenStack = it.screenStack + AppScreen.Shorts(
                        movie = movie,
                        playlist = emptyList(),
                        initialEpisode = firstEp.episodeNumber.coerceAtLeast(1),
                        downloadedEpisodes = sortedEps
                    )
                )
            }
        } else {
            _uiState.update {
                it.copy(
                    selectedMovie = movie,
                    playingMovie = movie,
                    screenStack = it.screenStack + AppScreen.MovieDetail(
                        movie = movie,
                        isDownloaded = true,
                        downloadedSeason = firstEp.seasonNumber,
                        downloadedEpisode = firstEp.episodeNumber,
                        downloadedEpisodes = sortedEps
                    )
                )
            }
        }
    }

    fun playOfflineMovie(downloadItem: DownloadItem) {
        val movie = MovieItem(
            id = downloadItem.movieId,
            title = downloadItem.title,
            description = "Downloaded Offline Video (${downloadItem.quality})",
            coverUrl = downloadItem.coverUrl,
            backdropUrl = downloadItem.backdropUrl,
            rating = "10",
            genre = downloadItem.dubLabel.ifBlank { "Offline" },
            releaseDate = "",
            releaseYear = "",
            country = "",
            corner = downloadItem.quality,
            detailPath = downloadItem.detailPath,
            directUrl = downloadItem.localFilePath,
            isShort = downloadItem.isShort,
            subjectType = downloadItem.subjectType,
            source = downloadItem.source,
            isSeries = downloadItem.isSeries,
            dubs = if (downloadItem.dubLabel.isNotBlank()) listOf(DubLanguage(lanName = downloadItem.dubLabel)) else emptyList()
        )
        _uiState.update {
            it.copy(
                selectedMovie = movie,
                playingMovie = movie,
                screenStack = it.screenStack + AppScreen.MovieDetail(
                    movie = movie,
                    isDownloaded = true,
                    downloadedSeason = downloadItem.seasonNumber,
                    downloadedEpisode = downloadItem.episodeNumber,
                    downloadedEpisodes = listOf(downloadItem)
                )
            )
        }
    }

    /**
     * Opens dedicated page for a row, displaying its items immediately,
     * and fetching more items via genreTopId from API.
     */
    fun openSectionPage(
        section: CategorySection,
        isShortsSection: Boolean = false,
        isLandscape: Boolean = false
    ) {
        val effectiveIsShorts = isShortsSection || section.isHotShortTvSection || section.type == "MOBILE_SHORTS_TRENDING" || section.type == "STORYTV_SECTION" || section.type == "KUKUTV_SECTION"
        val effectiveIsLandscape = isLandscape || section.isLandscapeDetected
        val isMobileTrending = section.type == "MOBILE_TRENDING" || section.type == "MOBILE_SHORTS_TRENDING"
        val isStoryTvSection = section.type == "STORYTV_SECTION"
        val isKukuTvSection = section.type == "KUKUTV_SECTION"
        val isCustomCollection = section.type == "CUSTOM_COLLECTION"

        if (isKukuTvSection) {
            val sectionUri = section.genreTopId
            _uiState.update {
                it.copy(
                    selectedSectionPage = section,
                    isGenrePageShorts = true,
                    isGenrePageLandscape = false,
                    genrePageMovies = section.items,
                    genrePageCurrentPage = 1,
                    genrePageHasMore = sectionUri.isNotBlank(),
                    isGenrePageLoading = section.items.isEmpty() && sectionUri.isNotBlank(),
                    screenStack = it.screenStack + AppScreen.Genre(section, isShortsPage = true, isLandscape = false)
                )
            }
            if (sectionUri.isNotBlank()) {
                viewModelScope.launch {
                    val (fetched, hasMore) = try {
                        repository.fetchKukuTvMoreShows(sectionUri, page = 1)
                    } catch (_: Exception) {
                        Pair(emptyList(), false)
                    }
                    _uiState.update { state ->
                        if (state.selectedSectionPage?.id == section.id) {
                            val merged = if (fetched.isNotEmpty()) {
                                (fetched + section.items).distinctBy { it.id }
                            } else {
                                section.items
                            }
                            state.copy(
                                genrePageMovies = merged,
                                genrePageHasMore = hasMore,
                                genrePageCurrentPage = 1,
                                isGenrePageLoading = false
                            )
                        } else {
                            state
                        }
                    }
                }
            }
            return
        }

        if (isStoryTvSection) {
            val sectionId = section.genreTopId.ifBlank { section.opId }
            val hasInitialFullPage = section.items.size >= 20
            _uiState.update {
                it.copy(
                    selectedSectionPage = section,
                    isGenrePageShorts = true,
                    isGenrePageLandscape = false,
                    genrePageMovies = section.items,
                    genrePageCurrentPage = 0,
                    genrePageHasMore = sectionId.isNotBlank() && (section.items.isEmpty() || hasInitialFullPage),
                    isGenrePageLoading = section.items.isEmpty() && sectionId.isNotBlank(),
                    screenStack = it.screenStack + AppScreen.Genre(section, isShortsPage = true, isLandscape = false)
                )
            }
            if (section.items.isEmpty() && sectionId.isNotBlank()) {
                viewModelScope.launch {
                    val (fetched, hasMore) = try {
                        repository.fetchStoryTvSectionShows(sectionId, page = 0, size = 20)
                    } catch (_: Exception) {
                        Pair(emptyList(), false)
                    }
                    _uiState.update { state ->
                        if (state.selectedSectionPage?.id == section.id) {
                            state.copy(
                                genrePageMovies = fetched,
                                genrePageHasMore = hasMore,
                                genrePageCurrentPage = 0,
                                isGenrePageLoading = false
                            )
                        } else {
                            state
                        }
                    }
                }
            }
            return
        }

        if (isMobileTrending) {
            val mobileTab = MovieBoxBffTab.entries.find {
                "mobile_trending_${it.id}" == section.id || it.trendingTabId == section.genreTopId
            } ?: _uiState.value.activeMobileTab
            val tabState = _uiState.value.mobileTabStates[mobileTab]
            val initialItems = tabState?.trendingItems?.takeIf { it.isNotEmpty() } ?: section.items
            val currentPage = (tabState?.trendingPageNum ?: 1).coerceAtLeast(1)
            val hasMore = tabState?.trendingHasMore ?: true

            _uiState.update {
                it.copy(
                    selectedSectionPage = section,
                    isGenrePageShorts = effectiveIsShorts,
                    isGenrePageLandscape = effectiveIsLandscape,
                    genrePageMovies = initialItems,
                    genrePageCurrentPage = currentPage,
                    genrePageHasMore = hasMore,
                    isGenrePageLoading = initialItems.isEmpty() && hasMore,
                    screenStack = it.screenStack + AppScreen.Genre(section, effectiveIsShorts, effectiveIsLandscape)
                )
            }
            if (initialItems.size < 18 && hasMore) {
                loadMoreGenreMovies()
            }
            return
        }

        val shouldFetchGenreTop = !isCustomCollection && section.genreTopId.isNotBlank()
        _uiState.update {
            it.copy(
                selectedSectionPage = section,
                isGenrePageShorts = effectiveIsShorts,
                isGenrePageLandscape = effectiveIsLandscape,
                genrePageMovies = section.items,
                genrePageCurrentPage = 1,
                genrePageHasMore = shouldFetchGenreTop,
                isGenrePageLoading = shouldFetchGenreTop,
                screenStack = it.screenStack + AppScreen.Genre(section, effectiveIsShorts, effectiveIsLandscape)
            )
        }

        if (shouldFetchGenreTop) {
            viewModelScope.launch {
                val (fetchedMovies, hasMore) = try {
                    repository.fetchGenreRanking(section.genreTopId, page = 1, perPage = 20)
                } catch (_: Exception) {
                    Pair(emptyList(), false)
                }

                _uiState.update { state ->
                    if (state.selectedSectionPage?.id == section.id) {
                        val merged = if (fetchedMovies.isNotEmpty()) {
                            (fetchedMovies + section.items).distinctBy { it.id.ifBlank { it.title } }
                        } else {
                            section.items
                        }
                        state.copy(
                            genrePageMovies = merged,
                            genrePageHasMore = hasMore,
                            isGenrePageLoading = false
                        )
                    } else {
                        state
                    }
                }
            }
        }
    }

    fun loadMoreGenreMovies() {
        val state = _uiState.value
        val section = state.selectedSectionPage ?: return
        val isMobileTrending = section.type == "MOBILE_TRENDING" || section.type == "MOBILE_SHORTS_TRENDING"
        val isStoryTvSection = section.type == "STORYTV_SECTION"
        val isKukuTvSection = section.type == "KUKUTV_SECTION"
        val isMusicSection = section.type == "MUSIC"
        val isCustomCollection = section.type == "CUSTOM_COLLECTION"

        if (!state.genrePageHasMore || state.isGenrePageLoadingMore) return
        if (!isMobileTrending && !isStoryTvSection && !isKukuTvSection && !isMusicSection && (isCustomCollection || section.genreTopId.isBlank())) return

        val nextPage = state.genrePageCurrentPage + 1
        _uiState.update { it.copy(isGenrePageLoadingMore = true) }

        viewModelScope.launch {
            val (newMovies, hasMore) = try {
                if (isMusicSection) {
                    val fetched = com.example.data.api.JioSaavnApiClient.fetchSectionPage(
                        sectionTitle = section.title,
                        page = nextPage,
                        limit = 20
                    )
                    Pair(fetched, fetched.isNotEmpty())
                } else if (isKukuTvSection) {
                    repository.fetchKukuTvMoreShows(section.genreTopId, page = nextPage)
                } else if (isStoryTvSection) {
                    val sid = section.genreTopId.ifBlank { section.opId }
                    repository.fetchStoryTvSectionShows(sid, page = nextPage, size = 20)
                } else if (isMobileTrending) {
                    val mobileTab = MovieBoxBffTab.entries.find {
                        "mobile_trending_${it.id}" == section.id || it.trendingTabId == section.genreTopId
                    } ?: state.activeMobileTab
                    val sessionId = state.mobileTabStates[mobileTab]?.sessionId
                        ?.takeIf { it.isNotBlank() }
                        ?: java.util.UUID.randomUUID().toString()
                    if (section.type == "MOBILE_SHORTS_TRENDING" || mobileTab == MovieBoxBffTab.SHORTS) {
                        repository.fetchMobileBffShortsTrending(page = nextPage, sessionId = sessionId, perPage = 12)
                    } else {
                        repository.fetchMobileBffTrendingV2(tab = mobileTab, page = nextPage, sessionId = sessionId, perPage = 12)
                    }
                } else {
                    repository.fetchGenreRanking(section.genreTopId, page = nextPage, perPage = 20)
                }
            } catch (_: Exception) {
                Pair(emptyList(), false)
            }

            _uiState.update { current ->
                if (current.selectedSectionPage?.id == section.id) {
                    val updatedList = (current.genrePageMovies + newMovies).distinctBy { it.id.ifBlank { it.title } }
                    current.copy(
                        genrePageMovies = updatedList,
                        genrePageCurrentPage = nextPage,
                        genrePageHasMore = hasMore && newMovies.isNotEmpty(),
                        isGenrePageLoading = false,
                        isGenrePageLoadingMore = false
                    )
                } else {
                    current.copy(isGenrePageLoading = false, isGenrePageLoadingMore = false)
                }
            }
        }
    }

    fun closeSectionPage() {
        navigateBack()
    }

    fun openMovieDetail(
        movie: MovieItem,
        playlist: List<MovieItem> = emptyList(),
        isFromShortsPage: Boolean = false
    ) {
        if (movie.source.equals("kukutv_category", ignoreCase = true) && movie.detailPath.isNotBlank()) {
            val catSection = CategorySection(
                id = movie.id,
                title = movie.genre.ifBlank { movie.description }.ifBlank { "Dramas" },
                type = "KUKUTV_SECTION",
                items = emptyList(),
                genreTopId = movie.detailPath,
                detailPath = movie.id,
                isVskitSection = true
            )
            openSectionPage(catSection, isShortsSection = true, isLandscape = false)
            return
        }
        if (_uiState.value.activeServer == AppServer.SERVER_2 ||
            _uiState.value.activeServer == AppServer.SERVER_4 ||
            _uiState.value.activeServer == AppServer.SERVER_5 ||
            _uiState.value.activeServer == AppServer.SERVER_7 ||
            movie.isStoryTvServer ||
            movie.isFreeReelsServer ||
            movie.isKukuTvServer ||
            movie.source.equals("storytv", ignoreCase = true) ||
            movie.source.equals("freereels", ignoreCase = true) ||
            movie.source.equals("kukutv", ignoreCase = true)
        ) {
            openShortsPlayer(movie, playlist)
            return
        }
        _uiState.update {
            it.copy(
                selectedMovie = movie,
                screenStack = it.screenStack + AppScreen.MovieDetail(movie, playlist, isFromShortsPage = false)
            )
        }
    }

    fun openShortsPlayer(
        movie: MovieItem,
        playlist: List<MovieItem> = emptyList(),
        initialEpisode: Int = 1
    ) {
        if (movie.isKukuTvServer || movie.source.equals("kukutv", ignoreCase = true)) {
            val slug = movie.detailPath.ifBlank { movie.id }
            if (slug.isNotBlank()) {
                viewModelScope.launch(Dispatchers.IO) {
                    try {
                        com.example.data.api.KukuTvApiClient.prefetchEpisodePage(slug, initialEpisode)
                    } catch (_: Exception) {}
                }
            }
        }
        _uiState.update {
            it.copy(
                selectedMovie = movie,
                screenStack = it.screenStack + AppScreen.Shorts(movie, playlist, initialEpisode = initialEpisode)
            )
        }
    }

    fun openBannerDetail(banner: HeroBanner) {
        val state = _uiState.value
        val fallbackTabId = banner.tabId.ifBlank { state.activeMobileTab.operatingTabId }
        val movie = banner.toMovieItem()

        fun openMediaItem(target: MovieItem) {
            if (state.activeServer == AppServer.SERVER_2 ||
                state.activeServer == AppServer.SERVER_4 ||
                state.activeServer == AppServer.SERVER_5 ||
                state.activeServer == AppServer.SERVER_7 ||
                target.isStoryTvServer ||
                target.isFreeReelsServer ||
                target.isKukuTvServer ||
                target.isVskitServer ||
                target.subjectType == 7
            ) {
                openShortsPlayer(target)
            } else {
                openMovieDetail(target, isFromShortsPage = false)
            }
        }

        when (banner.contentType) {
            com.example.data.model.HeroBannerContentType.RANKING_LIST -> {
                if (banner.rankingListId.isNotBlank() || banner.categoryType.isNotBlank()) {
                    openRankingPage(
                        tabId = fallbackTabId,
                        rankingListId = banner.rankingListId,
                        categoryType = banner.categoryType,
                        title = banner.title.ifBlank { "Rankings" }
                    )
                    return
                }
                if (banner.deepLink.isNotBlank()) {
                    openDeepLink(
                        rawDeepLink = banner.deepLink,
                        fallbackTitle = banner.title,
                        fallbackTabId = fallbackTabId,
                        fallbackRankingListId = banner.rankingListId,
                        fallbackGenreTopId = banner.categoryType
                    )
                    return
                }
            }

            com.example.data.model.HeroBannerContentType.CATEGORY_GRID -> {
                if (banner.categoryType.isNotBlank()) {
                    openCategoryPage(
                        categoryType = banner.categoryType,
                        title = banner.title.ifBlank { "Collection" }
                    )
                    return
                }
                if (banner.deepLink.isNotBlank()) {
                    openDeepLink(
                        rawDeepLink = banner.deepLink,
                        fallbackTitle = banner.title,
                        fallbackTabId = fallbackTabId,
                        fallbackRankingListId = banner.rankingListId,
                        fallbackGenreTopId = banner.categoryType
                    )
                    return
                }
                if (banner.embeddedSubjects.isNotEmpty()) {
                    openSectionPage(
                        section = CategorySection(
                            id = "hero_${banner.id}",
                            title = banner.title.ifBlank { "Featured Collection" },
                            type = "CUSTOM_COLLECTION",
                            items = banner.embeddedSubjects
                        ),
                        isShortsSection = false,
                        isLandscape = false
                    )
                    return
                }
                if (banner.title.isNotBlank()) {
                    openSearchWithQuery(banner.title)
                    submitSearch(banner.title)
                    return
                }
            }

            com.example.data.model.HeroBannerContentType.STAR_PROFILE -> {
                if (banner.staffId.isNotBlank()) {
                    openStarProfile(
                        staffId = banner.staffId,
                        name = banner.title.ifBlank { "Star Profile" },
                        avatarUrl = banner.posterUrl.ifBlank { banner.backdropUrl }
                    )
                    return
                }
                if (banner.deepLink.isNotBlank()) {
                    openDeepLink(
                        rawDeepLink = banner.deepLink,
                        fallbackTitle = banner.title,
                        fallbackTabId = fallbackTabId
                    )
                    return
                }
            }

            com.example.data.model.HeroBannerContentType.SUBJECT_LIST -> {
                if (banner.embeddedSubjects.size == 1) {
                    openMediaItem(banner.embeddedSubjects.first())
                    return
                }
                if (banner.embeddedSubjects.isNotEmpty()) {
                    openSectionPage(
                        section = CategorySection(
                            id = "hero_${banner.id}",
                            title = banner.title.ifBlank { "Featured Collection" },
                            type = "CUSTOM_COLLECTION",
                            items = banner.embeddedSubjects
                        ),
                        isShortsSection = false,
                        isLandscape = false
                    )
                    return
                }
            }

            com.example.data.model.HeroBannerContentType.SHORTS -> {
                openShortsPlayer(movie)
                return
            }

            com.example.data.model.HeroBannerContentType.MOVIE,
            com.example.data.model.HeroBannerContentType.SERIES,
            com.example.data.model.HeroBannerContentType.MUSIC -> {
                openMediaItem(movie)
                return
            }

            com.example.data.model.HeroBannerContentType.UNKNOWN -> {
                if (banner.deepLink.isNotBlank()) {
                    val parsed = MovieBoxDeepLinkParser.parse(
                        rawDeepLink = banner.deepLink,
                        fallbackTitle = banner.title,
                        fallbackTabId = fallbackTabId,
                        fallbackRankingListId = banner.rankingListId,
                        fallbackGenreTopId = banner.categoryType
                    )
                    if (parsed != null) {
                        openDeepLink(
                            rawDeepLink = banner.deepLink,
                            fallbackTitle = banner.title,
                            fallbackTabId = fallbackTabId,
                            fallbackRankingListId = banner.rankingListId,
                            fallbackGenreTopId = banner.categoryType
                        )
                        return
                    }
                }
                if (banner.subjectId.isNotBlank() || banner.detailPath.isNotBlank()) {
                    openMediaItem(movie)
                    return
                }
                if (banner.embeddedSubjects.isNotEmpty()) {
                    openSectionPage(
                        section = CategorySection(
                            id = "hero_${banner.id}",
                            title = banner.title.ifBlank { "Featured Collection" },
                            type = "CUSTOM_COLLECTION",
                            items = banner.embeddedSubjects
                        ),
                        isShortsSection = false,
                        isLandscape = false
                    )
                    return
                }
                if (banner.title.isNotBlank()) {
                    openSearchWithQuery(banner.title)
                    submitSearch(banner.title)
                    return
                }
            }
        }

        if (banner.deepLink.isNotBlank()) {
            openDeepLink(
                rawDeepLink = banner.deepLink,
                fallbackTitle = banner.title,
                fallbackTabId = fallbackTabId,
                fallbackRankingListId = banner.rankingListId,
                fallbackGenreTopId = banner.categoryType
            )
        } else if (banner.subjectId.isNotBlank() || banner.detailPath.isNotBlank()) {
            openMediaItem(movie)
        } else if (banner.title.isNotBlank()) {
            openSearchWithQuery(banner.title)
            submitSearch(banner.title)
        }
    }

    fun closeMovieDetail() {
        navigateBack()
    }

    fun navigateBack(): Boolean {
        val currentStack = _uiState.value.screenStack
        if (currentStack.size > 1) {
            val newStack = currentStack.dropLast(1)
            val newScreen = newStack.lastOrNull() ?: AppScreen.Home
            _uiState.update { state ->
                state.copy(
                    screenStack = newStack,
                    isSearchOpen = newScreen is AppScreen.Search,
                    selectedMovie = when (newScreen) {
                        is AppScreen.MovieDetail -> newScreen.movie
                        is AppScreen.Shorts -> newScreen.movie
                        else -> null
                    },
                    selectedSectionPage = if (newScreen is AppScreen.Genre) newScreen.section else null,
                    isGenrePageShorts = if (newScreen is AppScreen.Genre) newScreen.isShortsPage else false
                )
            }
            return true
        }
        return false
    }

    fun playMovie(movie: MovieItem) {
        openMovieDetail(movie)
    }

    fun closePlayer() {
        _uiState.update { it.copy(playingMovie = null) }
    }

    fun toggleWatchlist(movieId: String) {
        _uiState.update { state ->
            val set = state.watchlistIds.toMutableSet()
            if (set.contains(movieId)) {
                set.remove(movieId)
            } else {
                set.add(movieId)
            }
            state.copy(watchlistIds = set)
        }
    }

    fun toggleFavoriteStar(staffId: String) {
        val trimmed = staffId.trim()
        if (trimmed.isEmpty()) return
        _uiState.update { state ->
            val set = state.favoriteStarIds.toMutableSet()
            if (set.contains(trimmed)) {
                set.remove(trimmed)
            } else {
                set.add(trimmed)
            }
            favoriteStarsPrefs.edit().putStringSet("favorite_star_ids", set).apply()
            state.copy(favoriteStarIds = set)
        }
    }

    private fun computeFilteredSections(
        sections: List<CategorySection>,
        categoryFilter: String,
        platform: String?
    ): List<CategorySection> {
        var result = sections

        // Platform filter if active
        if (!platform.isNullOrBlank()) {
            result = result.filter { section ->
                section.title.contains(platform, ignoreCase = true) ||
                        section.items.any { it.title.contains(platform, ignoreCase = true) }
            }
            if (result.isEmpty()) {
                // If no exact match for platform in title, return all with platform badge highlight
                result = sections
            }
        }

        // Category tabs: All, Movies, TV Series, Shorts, Anime, K-Drama
        return when (categoryFilter) {
            "Movies" -> result.filter {
                it.title.contains("Movie", ignoreCase = true) ||
                        it.title.contains("Film", ignoreCase = true)
            }
            "TV Series" -> result.filter {
                it.title.contains("Series", ignoreCase = true) ||
                        it.title.contains("Sitcom", ignoreCase = true) ||
                        it.title.contains("Show", ignoreCase = true)
            }
            "Shorts" -> result.filter {
                it.title.contains("Short", ignoreCase = true) ||
                        it.title.contains("Fight Zone", ignoreCase = true) ||
                        it.items.any { item -> item.isShort }
            }
            "Anime" -> result.filter {
                it.title.contains("Anime", ignoreCase = true) ||
                        it.title.contains("Animation", ignoreCase = true)
            }
            "K-Drama" -> result.filter {
                it.title.contains("K-Drama", ignoreCase = true) ||
                        it.title.contains("C-Drama", ignoreCase = true)
            }
            else -> result
        }
    }

    private fun collectAllMobileBffItems(): List<MovieItem> {
        val state = _uiState.value
        val items = mutableListOf<MovieItem>()
        state.mobileTabStates.values.forEach { tabFeed ->
            tabFeed.banners.forEach { banner ->
                if (banner.subjectId.isNotBlank() || banner.detailPath.isNotBlank()) {
                    items.add(banner.toMovieItem())
                }
                if (banner.embeddedSubjects.isNotEmpty()) {
                    items.addAll(banner.embeddedSubjects)
                }
            }
            tabFeed.blocks.forEach { block ->
                when (block) {
                    is MobileBffBlock.CarouselSectionBlock -> items.addAll(block.section.items)
                    is MobileBffBlock.MultiTabRankingUiBlock -> {
                        block.ranking.tabs.forEach { items.addAll(it.subjects) }
                    }
                    is MobileBffBlock.CustomGridBlock -> {
                        block.items.forEach { customItem ->
                            customItem.subject?.let { items.add(it) }
                        }
                    }
                    is MobileBffBlock.PromoBannerBlock -> {
                        block.banner.subject?.let { items.add(it) }
                    }
                    is MobileBffBlock.FilterBarBlock -> Unit
                }
            }
            items.addAll(tabFeed.trendingItems)
        }
        state.inlineRankingCache.values.forEach { items.addAll(it) }
        return items
    }
}
