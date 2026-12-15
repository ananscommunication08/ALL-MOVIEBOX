package com.example.ui.home.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.Coil
import coil.request.ImageRequest
import coil.size.Precision
import coil.size.Scale
import com.example.data.model.CategorySection
import com.example.data.model.CustomCollectionItem
import com.example.data.model.HeroBanner
import com.example.data.model.MobileBffBlock
import com.example.data.model.MobileBffTabFeedState
import com.example.data.model.MovieBoxBffTab
import com.example.data.model.MovieItem
import com.example.data.model.MultiTabRankingBlock
import com.example.data.model.MultiTabRankingSubTab
import com.example.ui.theme.ClayGridLoadMoreFooter
import com.example.ui.theme.ClayHomeSkeleton
import com.example.ui.theme.ClayLandscapeMovieCard
import com.example.ui.theme.ClayPalette
import com.example.ui.theme.ClayPillChip
import com.example.ui.theme.ClayPortraitMovieCard
import com.example.ui.theme.ClaySectionHeader
import com.example.ui.theme.ClayServerEmptyRetryCard
import com.example.ui.theme.ClayTheme
import kotlinx.coroutines.flow.distinctUntilChanged

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MovieBoxServerView(
    activeTab: MovieBoxBffTab,
    tabState: MobileBffTabFeedState,
    selectedRankingSubTabs: Map<String, String>,
    inlineRankingCache: Map<String, List<MovieItem>>,
    inlineRankingLoadingKeys: Set<String>,
    onSelectTab: (MovieBoxBffTab) -> Unit,
    onRefreshTab: () -> Unit,
    onSwitchToClassic: () -> Unit,
    onLoadMore: () -> Unit,
    onSelectRankingSubTab: (rankingBlockId: String, categoryId: String, preloaded: List<MovieItem>) -> Unit,
    onBannerClick: (HeroBanner) -> Unit,
    onPlayBanner: (HeroBanner) -> Unit,
    onMovieClick: (MovieItem, List<MovieItem>, Boolean) -> Unit,
    onViewMoreSection: (CategorySection, Boolean, Boolean) -> Unit,
    onDeepLinkClick: (
        deepLink: String,
        fallbackTitle: String,
        fallbackTabId: String,
        fallbackRankingListId: String,
        fallbackGenreTopId: String
    ) -> Unit,
    modifier: Modifier = Modifier
) {
    val clay = ClayTheme.colors
    val listState = rememberLazyListState()
    val appContext = LocalContext.current.applicationContext

    LaunchedEffect(activeTab, tabState.banners.size, tabState.blocks.size, tabState.trendingItems.size) {
        val loader = Coil.imageLoader(appContext)
        fun warm(url: String, w: Int, h: Int) {
            if (url.isBlank()) return
            loader.enqueue(
                ImageRequest.Builder(appContext)
                    .data(url)
                    .size(w, h)
                    .scale(Scale.FILL)
                    .precision(Precision.INEXACT)
                    .allowRgb565(true)
                    .allowHardware(true)
                    .build()
            )
        }
        tabState.banners.firstOrNull()?.let { banner ->
            val bg = banner.backdropUrl.ifBlank { banner.posterUrl }
            warm(bg, 720, 504)
            val poster = banner.posterUrl.ifBlank { banner.backdropUrl }
            warm(poster, 140, 210)
        }
        tabState.blocks.firstOrNull()?.let { block ->
            warmBlockImages(block, selectedRankingSubTabs, inlineRankingCache, ::warm)
        }
        if (tabState.blocks.isEmpty()) {
            tabState.trendingItems.take(3).forEach { movie ->
                warm(movie.coverUrl.ifBlank { movie.backdropUrl }, 260, 390)
            }
        }
    }

    LaunchedEffect(listState, activeTab, tabState.blocks.size, tabState.trendingItems.size) {
        val loader = Coil.imageLoader(appContext)
        val prefetchedIndices = HashSet<Int>()
        fun warm(url: String, w: Int, h: Int) {
            if (url.isBlank()) return
            loader.enqueue(
                ImageRequest.Builder(appContext)
                    .data(url)
                    .size(w, h)
                    .scale(Scale.FILL)
                    .precision(Precision.INEXACT)
                    .allowRgb565(true)
                    .allowHardware(true)
                    .build()
            )
        }
        snapshotFlow {
            listState.isScrollInProgress to (listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0)
        }
            .distinctUntilChanged()
            .collect { (isScrolling, lastVisible) ->
                if (isScrolling) return@collect
                val blockOffset = if (tabState.banners.isNotEmpty()) 1 else 0
                val lookAheadStart = (lastVisible - blockOffset + 1).coerceAtLeast(0)
                val lookAheadEnd = lookAheadStart.coerceAtMost(tabState.blocks.lastIndex)
                for (bi in lookAheadStart..lookAheadEnd) {
                    if (prefetchedIndices.add(bi)) {
                        warmBlockImages(tabState.blocks[bi], selectedRankingSubTabs, inlineRankingCache, ::warm)
                    }
                }
                val trendingStartIdx = blockOffset + tabState.blocks.size + 1
                if (lastVisible + 2 >= trendingStartIdx && tabState.trendingItems.isNotEmpty()) {
                    val approxTrendingItem = ((lastVisible - trendingStartIdx).coerceAtLeast(0)) * 3
                    tabState.trendingItems.drop(approxTrendingItem).take(3).forEach { movie ->
                        warm(movie.coverUrl.ifBlank { movie.backdropUrl }, 260, 390)
                    }
                }
            }
    }

    LaunchedEffect(activeTab) {
        listState.scrollToItem(0)
    }

    LaunchedEffect(
        listState,
        activeTab,
        tabState.operatingHasMore,
        tabState.trendingHasMore,
        tabState.isLoadingInitial,
        tabState.isLoadingMore
    ) {
        snapshotFlow {
            val layoutInfo = listState.layoutInfo
            val totalItems = layoutInfo.totalItemsCount
            val lastVisibleIndex = layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            totalItems > 0 && lastVisibleIndex >= totalItems - 4
        }
            .distinctUntilChanged()
            .collect { nearBottom ->
                val canLoadMore = (activeTab != MovieBoxBffTab.SHORTS && tabState.operatingHasMore) || tabState.trendingHasMore
                if (nearBottom && canLoadMore && !tabState.isLoadingInitial && !tabState.isLoadingMore && !tabState.hasFailed) {
                    onLoadMore()
                }
            }
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(clay.canvas)
    ) {
        val gridColumns = when {
            maxWidth >= 820.dp -> 5
            maxWidth >= 560.dp -> 4
            else -> 3
        }
        val visibleTrendingItems = remember(tabState.trendingItems) {
            tabState.trendingItems.filter {
                it.coverUrl.isNotBlank() || it.backdropUrl.isNotBlank()
            }
        }
        val trendingGridRows = remember(visibleTrendingItems, gridColumns) {
            visibleTrendingItems.chunked(gridColumns)
        }
        val latestOnMovieClick by rememberUpdatedState(onMovieClick)
        val latestOnDeepLinkClick by rememberUpdatedState(onDeepLinkClick)
        val latestOnViewMoreSection by rememberUpdatedState(onViewMoreSection)
        val latestOnSelectRankingSubTab by rememberUpdatedState(onSelectRankingSubTab)
        val latestVisibleTrending by rememberUpdatedState(visibleTrendingItems)

        Column(
            modifier = Modifier.fillMaxSize()
        ) {
            // 1. 6-Tab Top Switcher (ClayMobileTabSwitcher)
            LazyRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(clay.canvas)
                    .padding(top = 6.dp, bottom = 8.dp),
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                items(MovieBoxBffTab.entries, key = { it.id }) { tab ->
                    ClayPillChip(
                        label = tab.label,
                        selected = tab == activeTab,
                        accentColor = ClayPalette.MovieBoxRed,
                        borderRadius = 6.dp,
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 7.dp),
                        onClick = { onSelectTab(tab) },
                        modifier = Modifier.testTag("mobile_tab_${tab.id}")
                    )
                }
            }

            // 2. Tab Feed Content
            val hasAnyTabContent = tabState.banners.isNotEmpty() ||
                tabState.blocks.isNotEmpty() ||
                tabState.trendingItems.isNotEmpty()

            when {
                tabState.isLoadingInitial && !hasAnyTabContent -> {
                    ClayHomeSkeleton(modifier = Modifier.fillMaxSize())
                }

                tabState.hasFailed && !hasAnyTabContent -> {
                    PullToRefreshBox(
                        isRefreshing = false,
                        onRefresh = onRefreshTab,
                        modifier = Modifier.fillMaxSize()
                    ) {
                        ClayServerEmptyRetryCard(
                            icon = Icons.Rounded.CloudOff,
                            accentColor = ClayPalette.MovieBoxRed,
                            title = "Couldn't load ${activeTab.label}",
                            subtitle = "Check your connection or switch to the classic feed.",
                            onRetry = onRefreshTab,
                            secondaryActionLabel = "Classic Feed",
                            onSecondaryAction = onSwitchToClassic,
                            modifier = Modifier.padding(bottom = 90.dp)
                        )
                    }
                }

                else -> {
                    PullToRefreshBox(
                        isRefreshing = false,
                        onRefresh = onRefreshTab,
                        modifier = Modifier.fillMaxSize()
                    ) {
                        LazyColumn(
                            state = listState,
                            modifier = Modifier.fillMaxSize()
                        ) {
                            if (tabState.banners.isNotEmpty()) {
                                item(key = "mobile_hero_${activeTab.id}", contentType = "hero_banner") {
                                    HeroBannerCarousel(
                                        banners = tabState.banners,
                                        onBannerClick = { banner ->
                                            if (banner.subjectId.isNotBlank() || banner.detailPath.isNotBlank()) {
                                                onBannerClick(banner)
                                            } else if (banner.deepLink.isNotBlank()) {
                                                onDeepLinkClick(
                                                    banner.deepLink,
                                                    banner.title,
                                                    activeTab.operatingTabId,
                                                    "",
                                                    ""
                                                )
                                            } else {
                                                onBannerClick(banner)
                                            }
                                        },
                                        onPlayClick = { banner ->
                                            if (banner.subjectId.isNotBlank() || banner.detailPath.isNotBlank()) {
                                                onPlayBanner(banner)
                                            } else if (banner.deepLink.isNotBlank()) {
                                                onDeepLinkClick(
                                                    banner.deepLink,
                                                    banner.title,
                                                    activeTab.operatingTabId,
                                                    "",
                                                    ""
                                                )
                                            } else {
                                                onPlayBanner(banner)
                                            }
                                        }
                                    )
                                }
                            } else {
                                item(key = "mobile_hero_spacer_${activeTab.id}") {
                                    Spacer(modifier = Modifier.height(6.dp))
                                }
                            }

                            itemsIndexed(
                                items = tabState.blocks,
                                key = { index, block -> "${activeTab.id}_${block.blockId}_$index" },
                                contentType = { _, block -> block::class.simpleName ?: "block" }
                            ) { _, block ->
                                when (block) {
                                    is MobileBffBlock.FilterBarBlock,
                                    is MobileBffBlock.PromoBannerBlock -> {
                                    }

                                    is MobileBffBlock.MultiTabRankingUiBlock -> {
                                        val ranking = block.ranking
                                        val activeSubCatId = selectedRankingSubTabs[ranking.id]
                                            ?: ranking.tabs.firstOrNull()?.categoryId.orEmpty()
                                        val activeSubTab = remember(ranking, activeSubCatId) {
                                            ranking.tabs.find { it.categoryId == activeSubCatId }
                                                ?: ranking.tabs.firstOrNull()
                                        }
                                        val cacheKey = "${ranking.id}_$activeSubCatId"
                                        val cachedList = inlineRankingCache[cacheKey]
                                        val resolvedItems = remember(ranking, activeSubTab, cachedList) {
                                            val rawItems = activeSubTab?.subjects?.takeIf { it.isNotEmpty() }
                                                ?: cachedList.orEmpty()
                                            rawItems.filterNot {
                                                it.isLive || it.corner.trim().equals("LIVE", ignoreCase = true)
                                            }
                                        }
                                        val useCompactCards = remember(ranking, resolvedItems) {
                                            val titleSample = resolvedItems.ifEmpty {
                                                ranking.tabs.firstOrNull()?.subjects.orEmpty().filterNot {
                                                    it.isLive || it.corner.trim().equals("LIVE", ignoreCase = true)
                                                }
                                            }
                                            shouldUseCompactMovieBoxCards(
                                                hasDestination = ranking.hasAllDestination,
                                                totalCount = titleSample.size,
                                                titledCount = titleSample.count { it.title.isNotBlank() }
                                            )
                                        }
                                        val isLoadingSubTab = inlineRankingLoadingKeys.contains(cacheKey) && resolvedItems.isEmpty()

                                        MultiTabRankingSectionView(
                                            ranking = ranking,
                                            activeCategoryId = activeSubCatId,
                                            items = resolvedItems,
                                            isLoadingSubTab = isLoadingSubTab,
                                            compactCards = useCompactCards,
                                            onSelectSubTab = remember(ranking.id) {
                                                { subTab ->
                                                    latestOnSelectRankingSubTab(ranking.id, subTab.categoryId, subTab.subjects)
                                                }
                                            },
                                            onAllClick = remember(ranking, activeTab.operatingTabId) {
                                                {
                                                    latestOnDeepLinkClick(
                                                        ranking.deepLink,
                                                        ranking.title,
                                                        ranking.tabId.ifBlank { activeTab.operatingTabId },
                                                        ranking.rankingListId,
                                                        ""
                                                    )
                                                }
                                            },
                                            onMovieClick = remember(resolvedItems) {
                                                { movie ->
                                                    latestOnMovieClick(movie, resolvedItems, movie.subjectType == 7)
                                                }
                                            }
                                        )
                                    }

                                    is MobileBffBlock.CarouselSectionBlock -> {
                                        val rawSection = block.section
                                        if (!rawSection.type.equals("SPORT_LIVE", ignoreCase = true)) {
                                            val visibleItems = remember(rawSection) {
                                                rawSection.items.filter {
                                                    (it.coverUrl.isNotBlank() || it.backdropUrl.isNotBlank()) &&
                                                        !it.isLive &&
                                                        !it.corner.trim().equals("LIVE", ignoreCase = true)
                                                }
                                            }
                                            if (visibleItems.isNotEmpty()) {
                                                val section = remember(rawSection, visibleItems) {
                                                    rawSection.copy(items = visibleItems)
                                                }
                                                val isLandscape = remember(section) { section.isLandscapeDetected }
                                                val useCompactCards = remember(section, visibleItems) {
                                                    shouldUseCompactMovieBoxCards(
                                                        hasDestination = section.hasViewMoreDestination,
                                                        totalCount = visibleItems.size,
                                                        titledCount = visibleItems.count { it.title.isNotBlank() }
                                                    )
                                                }
                                                MovieRow(
                                                    section = section,
                                                    isLandscape = isLandscape,
                                                    compactCards = useCompactCards,
                                                    onMovieClick = remember(visibleItems) {
                                                        { movie ->
                                                            latestOnMovieClick(movie, visibleItems, movie.subjectType == 7)
                                                        }
                                                    },
                                                    onViewMoreClick = remember(section.hasViewMoreDestination, activeTab.operatingTabId) {
                                                        if (section.hasViewMoreDestination) {
                                                            { clickedSection ->
                                                                latestOnDeepLinkClick(
                                                                    clickedSection.deepLink,
                                                                    clickedSection.title,
                                                                    activeTab.operatingTabId,
                                                                    clickedSection.rankingListId,
                                                                    clickedSection.genreTopId
                                                                )
                                                            }
                                                        } else {
                                                            null
                                                        }
                                                    }
                                                )
                                            }
                                        }
                                    }

                                    is MobileBffBlock.CustomGridBlock -> {
                                        val filteredBlock = remember(block) {
                                            val visibleCustomItems = block.items.filter { item ->
                                                item.imageUrl.isNotBlank() &&
                                                    item.subject?.isLive != true &&
                                                    item.subject?.corner?.trim()?.equals("LIVE", ignoreCase = true) != true
                                            }
                                            if (visibleCustomItems.isEmpty()) null else block.copy(items = visibleCustomItems)
                                        }
                                        if (filteredBlock != null) {
                                            val isLandscapeBlock = remember(filteredBlock) {
                                                val itemsWithDims = filteredBlock.items.filter { it.imageWidth > 0 && it.imageHeight > 0 }
                                                itemsWithDims.isNotEmpty() &&
                                                    itemsWithDims.count { it.imageWidth > it.imageHeight } * 2 >= itemsWithDims.size
                                            }
                                            val playableItems = remember(filteredBlock) {
                                                filteredBlock.items.mapNotNull { it.subject }
                                            }
                                            val useCompactCards = remember(filteredBlock) {
                                                shouldUseCompactMovieBoxCards(
                                                    hasDestination = filteredBlock.hasViewMoreDestination,
                                                    totalCount = filteredBlock.items.size,
                                                    titledCount = filteredBlock.items.count { it.title.isNotBlank() }
                                                )
                                            }
                                            CustomHorizontalSectionView(
                                                block = filteredBlock,
                                                isLandscape = isLandscapeBlock,
                                                compactCards = useCompactCards,
                                                onViewMoreClick = remember(filteredBlock, activeTab.operatingTabId) {
                                                    if (filteredBlock.hasViewMoreDestination) {
                                                        {
                                                            latestOnDeepLinkClick(
                                                                filteredBlock.deepLink,
                                                                filteredBlock.title,
                                                                activeTab.operatingTabId,
                                                                "",
                                                                ""
                                                            )
                                                        }
                                                    } else null
                                                },
                                                onItemClick = remember(filteredBlock, playableItems, activeTab.operatingTabId) {
                                                    { item ->
                                                        val subj = item.subject
                                                        if (subj != null && (subj.id.isNotBlank() || subj.detailPath.isNotBlank())) {
                                                            val playlist = playableItems.ifEmpty { listOf(subj) }
                                                            latestOnMovieClick(subj, playlist, subj.subjectType == 7)
                                                        } else if (item.deepLink.isNotBlank()) {
                                                            latestOnDeepLinkClick(
                                                                item.deepLink,
                                                                item.title.ifBlank { filteredBlock.title },
                                                                activeTab.operatingTabId,
                                                                "",
                                                                ""
                                                            )
                                                        }
                                                    }
                                                }
                                            )
                                        }
                                    }
                                }
                            }

                            if (visibleTrendingItems.isNotEmpty()) {
                                val isShortsFeed = activeTab == MovieBoxBffTab.SHORTS
                                val trendingSectionType = if (isShortsFeed) "MOBILE_SHORTS_TRENDING" else "MOBILE_TRENDING"
                                val trendingTitle = if (isShortsFeed) "Most Trending Shorts" else "Trending"

                                item(key = "mobile_trending_header_${activeTab.id}", contentType = "trending_header") {
                                    ClaySectionHeader(
                                        title = trendingTitle,
                                        onViewMoreClick = remember(activeTab.id, trendingTitle, trendingSectionType, visibleTrendingItems) {
                                            {
                                                latestOnViewMoreSection(
                                                    CategorySection(
                                                        id = "mobile_trending_${activeTab.id}",
                                                        title = trendingTitle,
                                                        type = trendingSectionType,
                                                        items = visibleTrendingItems,
                                                        genreTopId = activeTab.trendingTabId
                                                    ),
                                                    isShortsFeed,
                                                    false
                                                )
                                            }
                                        }
                                    )
                                }

                                itemsIndexed(
                                    items = trendingGridRows,
                                    key = { rowIndex, rowItems ->
                                        "mobile_trending_grid_${activeTab.id}_${rowIndex}_${rowItems.firstOrNull()?.id ?: rowIndex}"
                                    },
                                    contentType = { _, _ -> "trending_grid_row" }
                                ) { _, rowItems ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 14.dp, vertical = 5.dp),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        rowItems.forEach { movie ->
                                            val cardClick = remember(movie) {
                                                {
                                                    latestOnMovieClick(
                                                        movie,
                                                        latestVisibleTrending,
                                                        movie.subjectType == 7
                                                    )
                                                }
                                            }
                                            ClayPortraitMovieCard(
                                                movie = movie,
                                                onClick = cardClick,
                                                modifier = Modifier.weight(1f),
                                                useFixedDimension = false
                                            )
                                        }
                                        val missingSlots = gridColumns - rowItems.size
                                        if (missingSlots > 0) {
                                            repeat(missingSlots) {
                                                Spacer(modifier = Modifier.weight(1f))
                                            }
                                        }
                                    }
                                }
                            }

                            val stillHasMore = (activeTab != MovieBoxBffTab.SHORTS && tabState.operatingHasMore) || tabState.trendingHasMore
                            if (tabState.isLoadingMore || stillHasMore) {
                                item(key = "mobile_loading_more_${activeTab.id}") {
                                    ClayGridLoadMoreFooter(
                                        isLoadingMore = tabState.isLoadingMore,
                                        hasMore = stillHasMore,
                                        onLoadMore = onLoadMore,
                                        accentColor = ClayPalette.MovieBoxRed
                                    )
                                }
                            }

                            item(key = "mobile_bottom_spacer_${activeTab.id}") {
                                Spacer(modifier = Modifier.height(108.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MultiTabRankingSectionView(
    ranking: MultiTabRankingBlock,
    activeCategoryId: String,
    items: List<MovieItem>,
    isLoadingSubTab: Boolean,
    compactCards: Boolean,
    onSelectSubTab: (MultiTabRankingSubTab) -> Unit,
    onAllClick: () -> Unit,
    onMovieClick: (MovieItem) -> Unit
) {
    val clay = ClayTheme.colors
    val cardW = if (compactCards) 90.dp else 128.dp
    val cardH = if (compactCards) 135.dp else 192.dp

    val latestOnMovieClick by rememberUpdatedState(onMovieClick)
    val latestOnAllClick by rememberUpdatedState(onAllClick)
    val latestOnSelectSubTab by rememberUpdatedState(onSelectSubTab)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp)
    ) {
        if (ranking.title.isNotBlank()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .width(5.dp)
                        .height(20.dp)
                        .clip(RoundedCornerShape(99.dp))
                        .background(ClayPalette.Gold)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = ranking.title,
                    color = clay.textPrimary,
                    fontSize = 16.5.sp,
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )

                if (ranking.hasAllDestination) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(onClick = { latestOnAllClick() })
                            .padding(horizontal = 6.dp, vertical = 8.dp)
                            .testTag("ranking_all_${ranking.id}")
                    ) {
                        Text(
                            text = "All",
                            color = ClayPalette.MovieBoxRed,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                        Spacer(modifier = Modifier.width(2.dp))
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                            contentDescription = "All Rankings",
                            tint = ClayPalette.MovieBoxRed,
                            modifier = Modifier.size(17.dp)
                        )
                    }
                }
            }
        }

        if (ranking.tabs.size > 1) {
            LazyRow(
                modifier = Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(ranking.tabs, key = { "${ranking.id}_${it.categoryId}_${it.title}" }) { subTab ->
                    val tabClick = remember(subTab) { { latestOnSelectSubTab(subTab) } }
                    ClayPillChip(
                        label = subTab.title,
                        selected = subTab.categoryId == activeCategoryId,
                        accentColor = ClayPalette.MovieBoxRed,
                        borderRadius = 6.dp,
                        contentPadding = PaddingValues(horizontal = 13.dp, vertical = 6.dp),
                        onClick = tabClick
                    )
                }
            }
        }

        if (isLoadingSubTab) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(cardH + 16.dp),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator(
                    color = ClayPalette.MovieBoxRed,
                    strokeWidth = 2.5.dp,
                    modifier = Modifier.size(28.dp)
                )
            }
        } else if (items.isNotEmpty()) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                itemsIndexed(
                    items = items,
                    key = { idx, movie -> "${ranking.id}_${activeCategoryId}_${movie.id}_$idx" },
                    contentType = { _, _ -> "ranking_portrait_card" }
                ) { index, movie ->
                    val isUntitledViewMore = movie.title.isBlank() && index == items.lastIndex
                    val cardClick = remember(movie, isUntitledViewMore) {
                        {
                            if (isUntitledViewMore) {
                                latestOnAllClick()
                            } else {
                                latestOnMovieClick(movie)
                            }
                        }
                    }
                    ClayPortraitMovieCard(
                        movie = movie,
                        useFixedDimension = true,
                        cardWidth = cardW,
                        cardHeight = cardH,
                        isCollectionTile = isUntitledViewMore,
                        onClick = cardClick
                    )
                }
            }
        }
    }
}

private data class CustomCardUiEntry(
    val item: CustomCollectionItem,
    val movie: MovieItem,
    val isCollectionTile: Boolean
)

@Composable
private fun CustomHorizontalSectionView(
    block: MobileBffBlock.CustomGridBlock,
    isLandscape: Boolean,
    compactCards: Boolean,
    onViewMoreClick: (() -> Unit)?,
    onItemClick: (CustomCollectionItem) -> Unit
) {
    if (block.items.isEmpty()) return

    val landscapeW = if (compactCards) 176.dp else 210.dp
    val landscapeH = if (compactCards) 99.dp else 118.dp
    val portraitW = if (compactCards) 90.dp else 128.dp
    val portraitH = if (compactCards) 135.dp else 192.dp
    val latestOnItemClick by rememberUpdatedState(onItemClick)
    val mappedEntries = remember(block.items) {
        block.items.map { item ->
            val hasNoTitle = item.title.isBlank()
            val isCategoryArtworkTile = item.subject == null || hasNoTitle
            val cardMovie = item.subject?.let { subj ->
                subj.copy(
                    title = item.title,
                    coverUrl = item.imageUrl.ifBlank { subj.coverUrl },
                    backdropUrl = item.imageUrl.ifBlank { subj.backdropUrl },
                    coverWidth = if (subj.coverWidth > 0) subj.coverWidth else item.imageWidth,
                    coverHeight = if (subj.coverHeight > 0) subj.coverHeight else item.imageHeight
                )
            } ?: MovieItem(
                id = item.id,
                title = item.title,
                coverUrl = item.imageUrl,
                backdropUrl = item.imageUrl,
                deepLink = item.deepLink,
                coverWidth = item.imageWidth,
                coverHeight = item.imageHeight
            )
            CustomCardUiEntry(
                item = item,
                movie = cardMovie,
                isCollectionTile = isCategoryArtworkTile
            )
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp)
    ) {
        if (block.title.isNotBlank()) {
            ClaySectionHeader(
                title = block.title,
                padding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                onViewMoreClick = onViewMoreClick
            )
        }

        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            itemsIndexed(
                items = mappedEntries,
                key = { idx, entry -> "${block.blockId}_${entry.item.id}_$idx" },
                contentType = { _, _ -> if (isLandscape) "custom_landscape_card" else "custom_portrait_card" }
            ) { _, entry ->
                val cardClick = remember(entry.item) { { latestOnItemClick(entry.item) } }
                if (isLandscape) {
                    ClayLandscapeMovieCard(
                        movie = entry.movie,
                        onClick = cardClick,
                        useFixedDimension = true,
                        cardWidth = landscapeW,
                        cardHeight = landscapeH,
                        isCollectionTile = entry.isCollectionTile
                    )
                } else {
                    ClayPortraitMovieCard(
                        movie = entry.movie,
                        onClick = cardClick,
                        useFixedDimension = true,
                        cardWidth = portraitW,
                        cardHeight = portraitH,
                        isCollectionTile = entry.isCollectionTile
                    )
                }
            }
        }
    }
}

internal fun shouldUseCompactMovieBoxCards(
    hasDestination: Boolean,
    totalCount: Int,
    titledCount: Int
): Boolean {
    if (hasDestination) return false
    val hasMostlyTitles = totalCount > 0 && titledCount > 0 && titledCount * 2 >= totalCount
    return !hasMostlyTitles
}

private inline fun warmBlockImages(
    block: MobileBffBlock,
    selectedRankingSubTabs: Map<String, String>,
    inlineRankingCache: Map<String, List<MovieItem>>,
    warm: (url: String, w: Int, h: Int) -> Unit
) {
    when (block) {
        is MobileBffBlock.CarouselSectionBlock -> {
            val sec = block.section
            if (sec.type.equals("SPORT_LIVE", ignoreCase = true)) return
            val visibleItems = sec.items.filter {
                (it.coverUrl.isNotBlank() || it.backdropUrl.isNotBlank()) &&
                    !it.isLive &&
                    !it.corner.trim().equals("LIVE", ignoreCase = true)
            }
            if (visibleItems.isEmpty()) return
            val isLand = sec.isLandscapeDetected
            val isCompact = shouldUseCompactMovieBoxCards(
                hasDestination = sec.hasViewMoreDestination,
                totalCount = visibleItems.size,
                titledCount = visibleItems.count { it.title.isNotBlank() }
            )
            val w = if (isLand) (if (isCompact) 352 else 420) else (if (isCompact) 180 else 260)
            val h = if (isLand) (if (isCompact) 198 else 236) else (if (isCompact) 270 else 390)
            visibleItems.take(4).forEach { item ->
                val url = if (isLand) item.backdropUrl.ifBlank { item.coverUrl } else item.coverUrl.ifBlank { item.backdropUrl }
                warm(url, w, h)
            }
        }
        is MobileBffBlock.MultiTabRankingUiBlock -> {
            val ranking = block.ranking
            val activeCat = selectedRankingSubTabs[ranking.id] ?: ranking.tabs.firstOrNull()?.categoryId.orEmpty()
            val items = (ranking.tabs.find { it.categoryId == activeCat }?.subjects?.takeIf { it.isNotEmpty() }
                ?: inlineRankingCache["${ranking.id}_$activeCat"]
                ?: ranking.tabs.firstOrNull()?.subjects.orEmpty())
                .filterNot { it.isLive || it.corner.trim().equals("LIVE", ignoreCase = true) }
            val isCompact = shouldUseCompactMovieBoxCards(
                hasDestination = ranking.hasAllDestination,
                totalCount = items.size,
                titledCount = items.count { it.title.isNotBlank() }
            )
            val w = if (isCompact) 180 else 260
            val h = if (isCompact) 270 else 390
            items.take(4).forEach { item ->
                warm(item.coverUrl.ifBlank { item.backdropUrl }, w, h)
            }
        }
        is MobileBffBlock.CustomGridBlock -> {
            val visibleItems = block.items.filter { item ->
                item.imageUrl.isNotBlank() &&
                    item.subject?.isLive != true &&
                    item.subject?.corner?.trim()?.equals("LIVE", ignoreCase = true) != true
            }
            if (visibleItems.isEmpty()) return
            val dims = visibleItems.filter { it.imageWidth > 0 && it.imageHeight > 0 }
            val isLand = dims.isNotEmpty() && dims.count { it.imageWidth > it.imageHeight } * 2 >= dims.size
            val isCompact = shouldUseCompactMovieBoxCards(
                hasDestination = block.hasViewMoreDestination,
                totalCount = visibleItems.size,
                titledCount = visibleItems.count { it.title.isNotBlank() }
            )
            val w = if (isLand) (if (isCompact) 352 else 420) else (if (isCompact) 180 else 260)
            val h = if (isLand) (if (isCompact) 198 else 236) else (if (isCompact) 270 else 390)
            visibleItems.take(4).forEach { item ->
                warm(item.imageUrl, w, h)
            }
        }
        else -> {}
    }
}
