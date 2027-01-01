package com.example.ui.home.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.Coil
import coil.compose.AsyncImagePainter
import coil.compose.rememberAsyncImagePainter
import coil.request.ImageRequest
import coil.size.Precision
import coil.size.Scale
import com.example.data.model.CategorySection
import com.example.data.model.CustomCollectionItem
import com.example.data.model.HeroBanner
import com.example.data.model.MobileBffBlock
import com.example.data.model.MobileBffTabFeedState
import com.example.data.model.MobileFilterChip
import com.example.data.model.MovieBoxBffTab
import com.example.data.model.MovieItem
import com.example.data.model.MultiTabRankingBlock
import com.example.data.model.MultiTabRankingSubTab
import com.example.ui.theme.ClayGridLoadMoreFooter
import com.example.ui.theme.ClayHomeSkeleton
import com.example.ui.theme.ClayLandscapeMovieCard
import com.example.ui.theme.ClayMovieBoxLogo
import com.example.ui.theme.ClayPalette
import com.example.ui.theme.ClayPortraitMovieCard
import com.example.ui.theme.ClaySectionHeader
import com.example.ui.theme.ClayServerEmptyRetryCard
import com.example.ui.theme.ClayTheme
import com.example.ui.theme.statusBarPaddingIfNoMiniPlayer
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
    onOpenSearch: () -> Unit = {},
    onOpenServerSheet: () -> Unit = {},
    searchPlaceholder: String = "Search movies, series...",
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
        val refPortraitW = (maxWidth * 0.2814f).coerceIn(96.dp, 132.dp)
        val refPortraitH = refPortraitW * 1.403f
        val compactPortraitW = (maxWidth * 0.24f).coerceIn(82.dp, 108.dp)
        val compactPortraitH = compactPortraitW * 1.403f
        val refLandscapeW = (maxWidth * 0.425f).coerceIn(148.dp, 210.dp)
        val refLandscapeH = refLandscapeW * 0.5625f
        val compactLandscapeW = (maxWidth * 0.38f).coerceIn(132.dp, 184.dp)
        val compactLandscapeH = compactLandscapeW * 0.5625f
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

        val hasAnyTabContent = tabState.banners.isNotEmpty() ||
            tabState.blocks.isNotEmpty() ||
            tabState.trendingItems.isNotEmpty()
        val liveSearchPlaceholder = remember(tabState.banners, searchPlaceholder) {
            tabState.banners.firstOrNull { it.title.isNotBlank() }?.title ?: searchPlaceholder
        }

        Column(modifier = Modifier.fillMaxSize()) {
            // 1. Top Category Tabs (Logo & Search Bar removed per user request; Hero sits cleanly BELOW)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(clay.canvas)
                    .statusBarPaddingIfNoMiniPlayer()
            ) {
                LazyRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .layout { measurable, constraints ->
                            val placeable = measurable.measure(constraints)
                            val trimTop = 7.dp.roundToPx()
                            val trimBottom = 7.dp.roundToPx()
                            val h = (placeable.height - trimTop - trimBottom).coerceAtLeast(0)
                            layout(placeable.width, h) {
                                placeable.place(0, -trimTop)
                            }
                        },
                    contentPadding = PaddingValues(horizontal = 14.dp),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    items(MovieBoxBffTab.entries, key = { it.id }) { tab ->
                        val isSelected = tab == activeTab
                        Box(
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .clip(RoundedCornerShape(4.dp))
                                .clickable(onClick = { onSelectTab(tab) })
                                .padding(horizontal = 2.dp)
                                .testTag("mobile_tab_${tab.id}"),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = tab.label,
                                color = if (isSelected) clay.textPrimary else clay.textSecondary,
                                fontSize = if (isSelected) 15.sp else 13.5.sp,
                                fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.Medium,
                                maxLines = 1
                            )
                        }
                    }
                }
            }

            // 2. Feed Content cleanly below the tabs bar
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            ) {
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
                            accentColor = ClayPalette.BrandEmerald,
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
                                        onBannerClick = onBannerClick,
                                        onPlayClick = onPlayBanner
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
                                    is MobileBffBlock.FilterBarBlock -> {
                                        if (block.filters.isNotEmpty()) {
                                            CategoriesStripSectionView(
                                                title = block.title.ifBlank { "Categories" },
                                                items = block.filters,
                                                onChipClick = remember(block.filters, activeTab.operatingTabId) {
                                                    { chip ->
                                                        latestOnDeepLinkClick(
                                                            chip.deepLink,
                                                            chip.title,
                                                            activeTab.operatingTabId,
                                                            "",
                                                            chip.categoryType
                                                        )
                                                    }
                                                }
                                            )
                                        }
                                    }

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
                                            cardWidth = if (useCompactCards) compactPortraitW else refPortraitW,
                                            cardHeight = if (useCompactCards) compactPortraitH else refPortraitH,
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
                                                    portraitCardWidth = if (useCompactCards) compactPortraitW else refPortraitW,
                                                    portraitCardHeight = if (useCompactCards) compactPortraitH else refPortraitH,
                                                    landscapeCardWidth = if (useCompactCards) compactLandscapeW else refLandscapeW,
                                                    landscapeCardHeight = if (useCompactCards) compactLandscapeH else refLandscapeH,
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
                                        val isCategoryStripBlock = remember(block) {
                                            val titleSuggestsCat = block.title.contains("Categor", ignoreCase = true) ||
                                                block.title.contains("Genre", ignoreCase = true) ||
                                                block.title.contains("Filter", ignoreCase = true)
                                            val dims = block.items.filter { it.imageWidth > 0 && it.imageHeight > 0 }
                                            val hasWideBannerPills = dims.isNotEmpty() &&
                                                dims.count { it.imageWidth.toFloat() / it.imageHeight.toFloat() >= 1.9f } * 2 >= dims.size
                                            val hasNoSubjectsAndShortLabels = block.items.isNotEmpty() &&
                                                block.items.all { it.subject == null } &&
                                                block.items.any { it.title.isNotBlank() && it.title.length <= 20 } &&
                                                block.items.none { it.title.length > 26 } &&
                                                (titleSuggestsCat || hasWideBannerPills)
                                            titleSuggestsCat || hasNoSubjectsAndShortLabels
                                        }
                                        if (isCategoryStripBlock) {
                                            val categoryChips = remember(block.items) {
                                                block.items
                                                    .filter { it.title.isNotBlank() || it.imageUrl.isNotBlank() }
                                                    .map { item ->
                                                        MobileFilterChip(
                                                            id = item.id,
                                                            title = item.title,
                                                            deepLink = item.deepLink,
                                                            imageUrl = item.imageUrl
                                                        )
                                                    }
                                            }
                                            if (categoryChips.isNotEmpty()) {
                                                CategoriesStripSectionView(
                                                    title = block.title.ifBlank { "Categories" },
                                                    items = categoryChips,
                                                    onChipClick = remember(block, activeTab.operatingTabId) {
                                                        { chip ->
                                                            latestOnDeepLinkClick(
                                                                chip.deepLink,
                                                                chip.title.ifBlank { block.title },
                                                                activeTab.operatingTabId,
                                                                "",
                                                                chip.categoryType
                                                            )
                                                        }
                                                    }
                                                )
                                            }
                                        } else {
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
                                                    portraitCardWidth = if (useCompactCards) compactPortraitW else refPortraitW,
                                                    portraitCardHeight = if (useCompactCards) compactPortraitH else refPortraitH,
                                                    landscapeCardWidth = if (useCompactCards) compactLandscapeW else refLandscapeW,
                                                    landscapeCardHeight = if (useCompactCards) compactLandscapeH else refLandscapeH,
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
                                                            } else if (item.deepLink.isNotBlank() || item.title.isNotBlank()) {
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
                                            .padding(horizontal = 12.dp, vertical = 4.dp),
                                        horizontalArrangement = Arrangement.spacedBy(7.dp)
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
                                        accentColor = ClayPalette.BrandEmerald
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
}

@Composable
private fun MultiTabRankingSectionView(
    ranking: MultiTabRankingBlock,
    activeCategoryId: String,
    items: List<MovieItem>,
    isLoadingSubTab: Boolean,
    cardWidth: Dp,
    cardHeight: Dp,
    onSelectSubTab: (MultiTabRankingSubTab) -> Unit,
    onAllClick: () -> Unit,
    onMovieClick: (MovieItem) -> Unit
) {
    val clay = ClayTheme.colors
    val cardW = cardWidth
    val cardH = cardHeight

    val latestOnMovieClick by rememberUpdatedState(onMovieClick)
    val latestOnAllClick by rememberUpdatedState(onAllClick)
    val latestOnSelectSubTab by rememberUpdatedState(onSelectSubTab)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
    ) {
        if (ranking.title.isNotBlank()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 12.dp, end = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = ranking.title,
                    color = clay.textPrimary,
                    fontSize = 15.5.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = (-0.2).sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )

                if (ranking.hasAllDestination) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .clickable(onClick = { latestOnAllClick() })
                            .padding(horizontal = 6.dp)
                            .testTag("ranking_all_${ranking.id}")
                    ) {
                        Text(
                            text = "All",
                            color = clay.textSecondary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium
                        )
                        Spacer(modifier = Modifier.width(1.dp))
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                            contentDescription = "All Rankings",
                            tint = clay.textSecondary,
                            modifier = Modifier.size(15.dp)
                        )
                    }
                }
            }
        }

        if (ranking.tabs.size > 1) {
            LazyRow(
                modifier = Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                items(ranking.tabs, key = { "${ranking.id}_${it.categoryId}_${it.title}" }) { subTab ->
                    val isSubSelected = subTab.categoryId == activeCategoryId
                    val tabClick = remember(subTab) { { latestOnSelectSubTab(subTab) } }
                    Box(
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .clickable(onClick = tabClick),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(4.dp))
                                .background(
                                    if (isSubSelected) ClayPalette.BrandChipActive else Color.Transparent
                                )
                                .padding(horizontal = 10.dp, vertical = 4.5.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = subTab.title,
                                color = if (isSubSelected) Color.White else clay.textSecondary,
                                fontSize = 12.sp,
                                fontWeight = if (isSubSelected) FontWeight.Bold else FontWeight.Medium,
                                maxLines = 1
                            )
                        }
                    }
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
                    color = ClayPalette.BrandEmerald,
                    strokeWidth = 2.5.dp,
                    modifier = Modifier.size(28.dp)
                )
            }
        } else if (items.isNotEmpty()) {
            val allUntitled = remember(items) {
                items.isNotEmpty() && items.all { it.title.isBlank() }
            }
            LazyRow(
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(7.dp),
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
                        rank = if (!isUntitledViewMore) index + 1 else null,
                        transparentBgAfterLoad = allUntitled,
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
    portraitCardWidth: Dp,
    portraitCardHeight: Dp,
    landscapeCardWidth: Dp = if (compactCards) 148.dp else 164.dp,
    landscapeCardHeight: Dp = landscapeCardWidth * 0.5625f,
    onViewMoreClick: (() -> Unit)?,
    onItemClick: (CustomCollectionItem) -> Unit
) {
    if (block.items.isEmpty()) return

    val landscapeW = landscapeCardWidth
    val landscapeH = landscapeCardHeight
    val portraitW = portraitCardWidth
    val portraitH = portraitCardHeight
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
                padding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                onViewMoreClick = onViewMoreClick
            )
        }

        val allUntitled = remember(mappedEntries) {
            mappedEntries.isNotEmpty() && mappedEntries.all { it.movie.title.isBlank() }
        }

        LazyRow(
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(7.dp),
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
                        isCollectionTile = entry.isCollectionTile,
                        transparentBgAfterLoad = allUntitled
                    )
                } else {
                    ClayPortraitMovieCard(
                        movie = entry.movie,
                        onClick = cardClick,
                        useFixedDimension = true,
                        cardWidth = portraitW,
                        cardHeight = portraitH,
                        isCollectionTile = entry.isCollectionTile,
                        transparentBgAfterLoad = allUntitled
                    )
                }
            }
        }
    }
}

@Composable
private fun CategoriesStripSectionView(
    title: String,
    items: List<MobileFilterChip>,
    onChipClick: (MobileFilterChip) -> Unit
) {
    if (items.isEmpty()) return
    val clay = ClayTheme.colors
    val appContext = LocalContext.current.applicationContext
    val tileShape = RoundedCornerShape(4.dp)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 6.dp, bottom = 4.dp)
    ) {
        if (title.isNotBlank()) {
            Text(
                text = title,
                color = clay.textPrimary,
                fontSize = 15.5.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = (-0.2).sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
            )
        }

        LazyRow(
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            itemsIndexed(
                items = items,
                key = { idx, chip -> "cat_${chip.id}_${chip.title}_$idx" }
            ) { idx, chip ->
                val isShortAllTile = chip.title.equals("All", ignoreCase = true) ||
                    (idx == 0 && chip.title.length <= 4)
                val fallbackTint = remember(idx) {
                    val palette = listOf(
                        Color(0xFF1F3B36),
                        Color(0xFF283A4E),
                        Color(0xFF24433B),
                        Color(0xFF3E2D24),
                        Color(0xFF352845),
                        Color(0xFF1D3B46)
                    )
                    palette[idx % palette.size]
                }
                val imageRequest = remember(chip.imageUrl, appContext) {
                    if (chip.imageUrl.isBlank()) null
                    else ImageRequest.Builder(appContext)
                        .data(chip.imageUrl)
                        .size(280, 120)
                        .scale(Scale.FILL)
                        .precision(Precision.INEXACT)
                        .allowRgb565(true)
                        .allowHardware(true)
                        .crossfade(false)
                        .build()
                }
                val painter = imageRequest?.let {
                    rememberAsyncImagePainter(model = it, contentScale = ContentScale.FillBounds)
                }

                Box(
                    modifier = Modifier
                        .heightIn(min = 50.dp)
                        .clickable(onClick = { onChipClick(chip) })
                        .testTag("category_chip_${chip.id}"),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .then(
                                if (isShortAllTile) {
                                    Modifier.width(46.dp)
                                } else {
                                    Modifier.width(106.dp)
                                }
                            )
                            .height(50.dp)
                            .clip(tileShape)
                            .background(fallbackTint)
                            .drawBehind {
                                if (painter == null || painter.state !is AsyncImagePainter.State.Success) {
                                    drawRect(fallbackTint)
                                }
                            },
                        contentAlignment = if (isShortAllTile) Alignment.Center else Alignment.CenterStart
                    ) {
                        if (painter != null) {
                            Image(
                                painter = painter,
                                contentDescription = chip.title,
                                contentScale = ContentScale.FillBounds,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(
                                    if (isShortAllTile) {
                                        Brush.verticalGradient(
                                            listOf(
                                                Color.Black.copy(alpha = 0.45f),
                                                Color.Black.copy(alpha = 0.58f)
                                            )
                                        )
                                    } else {
                                        Brush.horizontalGradient(
                                            0f to fallbackTint.copy(alpha = 0.88f),
                                            0.55f to fallbackTint.copy(alpha = 0.56f),
                                            1f to Color.Black.copy(alpha = 0.16f)
                                        )
                                    }
                                )
                        )
                        if (chip.title.isNotBlank()) {
                            Text(
                                text = chip.title,
                                color = Color.White,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                textAlign = if (isShortAllTile) TextAlign.Center else TextAlign.Start,
                                modifier = if (isShortAllTile) {
                                    Modifier.padding(horizontal = 4.dp)
                                } else {
                                    Modifier.padding(horizontal = 9.dp)
                                }
                            )
                        }
                    }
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
        is MobileBffBlock.FilterBarBlock -> {
            block.filters.take(5).forEach { chip ->
                if (chip.imageUrl.isNotBlank()) {
                    warm(chip.imageUrl, 280, 120)
                }
            }
        }
        else -> {}
    }
}
