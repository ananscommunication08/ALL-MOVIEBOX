package com.example.ui.home.components

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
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
import com.example.ui.theme.DarkBackground
import com.example.ui.theme.DarkSurfaceVariant
import com.example.ui.theme.MovieBoxGold
import com.example.ui.theme.MovieBoxRed
import kotlinx.coroutines.flow.distinctUntilChanged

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
    val listState = rememberLazyListState()
    val context = LocalContext.current

    // Prefetch hero banners, top 5 operating blocks, and initial trending items with exact Coil MemoryCache keys
    LaunchedEffect(activeTab, tabState.banners.size, tabState.blocks.size, tabState.trendingItems.size) {
        val loader = Coil.imageLoader(context)
        fun warm(url: String, w: Int, h: Int) {
            if (url.isBlank()) return
            loader.enqueue(
                ImageRequest.Builder(context)
                    .data(url)
                    .size(w, h)
                    .scale(Scale.FILL)
                    .precision(Precision.INEXACT)
                    .allowRgb565(true)
                    .allowHardware(true)
                    .build()
            )
        }
        tabState.banners.take(4).forEach { banner ->
            val bg = banner.backdropUrl.ifBlank { banner.posterUrl }
            warm(bg, 720, 405)
            val poster = banner.posterUrl.ifBlank { banner.backdropUrl }
            warm(poster, 140, 210)
        }
        tabState.blocks.take(5).forEach { block ->
            warmBlockImages(block, selectedRankingSubTabs, inlineRankingCache, ::warm)
        }
        tabState.trendingItems.take(12).forEach { movie ->
            warm(movie.coverUrl.ifBlank { movie.backdropUrl }, 260, 390)
        }
    }

    // Scroll-ahead prefetching so upcoming rows and trending items are already decoded in RAM before reaching viewport
    LaunchedEffect(listState, activeTab, tabState.blocks.size, tabState.trendingItems.size) {
        val loader = Coil.imageLoader(context)
        val prefetchedIndices = HashSet<Int>()
        fun warm(url: String, w: Int, h: Int) {
            if (url.isBlank()) return
            loader.enqueue(
                ImageRequest.Builder(context)
                    .data(url)
                    .size(w, h)
                    .scale(Scale.FILL)
                    .precision(Precision.INEXACT)
                    .allowRgb565(true)
                    .allowHardware(true)
                    .build()
            )
        }
        snapshotFlow { listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0 }
            .distinctUntilChanged()
            .collect { lastVisible ->
                val blockOffset = if (tabState.banners.isNotEmpty()) 1 else 0
                val lookAheadStart = (lastVisible - blockOffset + 1).coerceAtLeast(0)
                val lookAheadEnd = (lookAheadStart + 3).coerceAtMost(tabState.blocks.lastIndex)
                for (bi in lookAheadStart..lookAheadEnd) {
                    if (prefetchedIndices.add(bi)) {
                        warmBlockImages(tabState.blocks[bi], selectedRankingSubTabs, inlineRankingCache, ::warm)
                    }
                }
                val trendingStartIdx = blockOffset + tabState.blocks.size + 1
                if (lastVisible + 3 >= trendingStartIdx && tabState.trendingItems.isNotEmpty()) {
                    val approxTrendingItem = ((lastVisible - trendingStartIdx).coerceAtLeast(0)) * 3
                    tabState.trendingItems.drop(approxTrendingItem).take(15).forEach { movie ->
                        warm(movie.coverUrl.ifBlank { movie.backdropUrl }, 260, 390)
                    }
                }
            }
    }

    // Reset scroll cleanly when switching top tabs
    LaunchedEffect(activeTab) {
        listState.scrollToItem(0)
    }

    // Infinite scroll across operating pages -> trending/v2 or shorts/most-trending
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
            .background(DarkBackground)
    ) {
        val gridColumns = if (maxWidth >= 600.dp) 5 else 3

        Column(
            modifier = Modifier.fillMaxSize()
        ) {
        // 1. 6-Tab Top Switcher (Home, Movies, TV Series, Anime, Indian, Shorts)
        LazyRow(
            modifier = Modifier
                .fillMaxWidth()
                .background(DarkBackground)
                .padding(top = 4.dp, bottom = 8.dp),
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            items(MovieBoxBffTab.entries, key = { it.id }) { tab ->
                val isSelected = tab == activeTab
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = if (isSelected) MovieBoxRed else Color(0xFF1A1C23),
                    border = if (isSelected) null else BorderStroke(1.dp, Color.White.copy(alpha = 0.08f)),
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .clickable { onSelectTab(tab) }
                        .testTag("mobile_tab_${tab.id}")
                ) {
                    Text(
                        text = tab.label,
                        color = if (isSelected) Color.White else Color(0xFFB4B6C2),
                        fontSize = 13.sp,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                        modifier = Modifier.padding(horizontal = 15.dp, vertical = 8.dp)
                    )
                }
            }
        }

        // 2. Tab Feed Content
        when {
            tabState.isLoadingInitial &&
                tabState.banners.isEmpty() &&
                tabState.blocks.isEmpty() &&
                tabState.trendingItems.isEmpty() -> {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        CircularProgressIndicator(
                            color = MovieBoxRed,
                            strokeWidth = 3.dp,
                            modifier = Modifier.size(42.dp)
                        )
                        Spacer(modifier = Modifier.height(14.dp))
                        Text(
                            text = "Loading ${activeTab.label}...",
                            color = Color(0xFFA1A1AA),
                            fontSize = 14.sp
                        )
                    }
                }
            }

            tabState.hasFailed &&
                tabState.banners.isEmpty() &&
                tabState.blocks.isEmpty() &&
                tabState.trendingItems.isEmpty() -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = "Couldn't load ${activeTab.label}",
                            color = Color.White,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "Check your connection or retry loading this feed.",
                            color = Color(0xFF9CA3AF),
                            fontSize = 13.sp
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Button(
                                onClick = onRefreshTab,
                                colors = ButtonDefaults.buttonColors(containerColor = MovieBoxRed),
                                modifier = Modifier.testTag("mobile_tab_retry_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Refresh,
                                    contentDescription = "Retry",
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Retry", fontWeight = FontWeight.Bold)
                            }
                            OutlinedButton(
                                onClick = onSwitchToClassic,
                                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.25f)),
                                modifier = Modifier.testTag("mobile_tab_fallback_button")
                            ) {
                                Text("Classic Feed", color = Color.White)
                            }
                        }
                    }
                }
            }

            else -> {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize()
                ) {
                    // A. Hero Banner Carousel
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
                    }

                    // B. Dynamic Operating Blocks
                    itemsIndexed(
                        items = tabState.blocks,
                        key = { index, block -> "${activeTab.id}_${block.blockId}_$index" },
                        contentType = { _, block -> block::class.simpleName ?: "block" }
                    ) { _, block ->
                        when (block) {
                            is MobileBffBlock.FilterBarBlock,
                            is MobileBffBlock.PromoBannerBlock -> {
                                // Standalone filter chip rows and promo/ad banners are omitted
                            }

                            is MobileBffBlock.MultiTabRankingUiBlock -> {
                                val ranking = block.ranking
                                val activeSubCatId = selectedRankingSubTabs[ranking.id]
                                    ?: ranking.tabs.firstOrNull()?.categoryId.orEmpty()
                                val activeSubTab = ranking.tabs.find { it.categoryId == activeSubCatId }
                                    ?: ranking.tabs.firstOrNull()
                                val cacheKey = "${ranking.id}_$activeSubCatId"
                                val rawItems = activeSubTab?.subjects?.takeIf { it.isNotEmpty() }
                                    ?: inlineRankingCache[cacheKey].orEmpty()
                                val resolvedItems = rawItems.filterNot {
                                    it.isLive || it.corner.trim().equals("LIVE", ignoreCase = true)
                                }
                                val titleSample = resolvedItems.ifEmpty {
                                    ranking.tabs.firstOrNull()?.subjects.orEmpty().filterNot {
                                        it.isLive || it.corner.trim().equals("LIVE", ignoreCase = true)
                                    }
                                }
                                val useCompactCards = shouldUseCompactMovieBoxCards(
                                    hasDestination = ranking.hasAllDestination,
                                    totalCount = titleSample.size,
                                    titledCount = titleSample.count { it.title.isNotBlank() }
                                )
                                val isLoadingSubTab = inlineRankingLoadingKeys.contains(cacheKey) && resolvedItems.isEmpty()

                                MultiTabRankingSectionView(
                                    ranking = ranking,
                                    activeCategoryId = activeSubCatId,
                                    items = resolvedItems,
                                    isLoadingSubTab = isLoadingSubTab,
                                    compactCards = useCompactCards,
                                    onSelectSubTab = { subTab ->
                                        onSelectRankingSubTab(ranking.id, subTab.categoryId, subTab.subjects)
                                    },
                                    onAllClick = {
                                        onDeepLinkClick(
                                            ranking.deepLink,
                                            ranking.title,
                                            ranking.tabId.ifBlank { activeTab.operatingTabId },
                                            ranking.rankingListId,
                                            ""
                                        )
                                    },
                                    onMovieClick = { movie ->
                                        onMovieClick(movie, resolvedItems, movie.subjectType == 7 || activeTab == MovieBoxBffTab.SHORTS)
                                    }
                                )
                            }

                            is MobileBffBlock.CarouselSectionBlock -> {
                                val rawSection = block.section
                                if (!rawSection.type.equals("SPORT_LIVE", ignoreCase = true)) {
                                    val visibleItems = rawSection.items.filter {
                                        (it.coverUrl.isNotBlank() || it.backdropUrl.isNotBlank()) &&
                                            !it.isLive &&
                                            !it.corner.trim().equals("LIVE", ignoreCase = true)
                                    }
                                    if (visibleItems.isNotEmpty()) {
                                        val section = rawSection.copy(items = visibleItems)
                                        val isLandscape = section.isLandscapeDetected
                                        val isShortsRow = activeTab == MovieBoxBffTab.SHORTS || section.isShortsSection
                                        val useCompactCards = shouldUseCompactMovieBoxCards(
                                            hasDestination = section.hasViewMoreDestination,
                                            totalCount = visibleItems.size,
                                            titledCount = visibleItems.count { it.title.isNotBlank() }
                                        )
                                        MovieRow(
                                            section = section,
                                            isLandscape = isLandscape,
                                            compactCards = useCompactCards,
                                            onMovieClick = { movie ->
                                                onMovieClick(movie, visibleItems, isShortsRow || movie.subjectType == 7)
                                            },
                                            onViewMoreClick = if (section.hasViewMoreDestination) {
                                                { clickedSection ->
                                                    onDeepLinkClick(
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
                                        )
                                    }
                                }
                            }

                            is MobileBffBlock.CustomGridBlock -> {
                                val visibleCustomItems = block.items.filter { item ->
                                    item.imageUrl.isNotBlank() &&
                                        item.subject?.isLive != true &&
                                        item.subject?.corner?.trim()?.equals("LIVE", ignoreCase = true) != true
                                }
                                if (visibleCustomItems.isNotEmpty()) {
                                    val filteredBlock = block.copy(items = visibleCustomItems)
                                    val itemsWithDims = visibleCustomItems.filter { it.imageWidth > 0 && it.imageHeight > 0 }
                                    val isLandscapeBlock = itemsWithDims.isNotEmpty() &&
                                        itemsWithDims.count { it.imageWidth > it.imageHeight } * 2 >= itemsWithDims.size
                                    val playableItems = visibleCustomItems.mapNotNull { it.subject }
                                    val useCompactCards = shouldUseCompactMovieBoxCards(
                                        hasDestination = filteredBlock.hasViewMoreDestination,
                                        totalCount = visibleCustomItems.size,
                                        titledCount = visibleCustomItems.count { it.title.isNotBlank() }
                                    )
                                    CustomHorizontalSectionView(
                                        block = filteredBlock,
                                        isLandscape = isLandscapeBlock,
                                        compactCards = useCompactCards,
                                        onViewMoreClick = if (filteredBlock.hasViewMoreDestination) {
                                            {
                                                onDeepLinkClick(
                                                    filteredBlock.deepLink,
                                                    filteredBlock.title,
                                                    activeTab.operatingTabId,
                                                    "",
                                                    ""
                                                )
                                            }
                                        } else null,
                                        onItemClick = { item ->
                                            val subj = item.subject
                                            if (subj != null && (subj.id.isNotBlank() || subj.detailPath.isNotBlank())) {
                                                val playlist = playableItems.ifEmpty { listOf(subj) }
                                                onMovieClick(subj, playlist, subj.subjectType == 7 || activeTab == MovieBoxBffTab.SHORTS)
                                            } else if (item.deepLink.isNotBlank()) {
                                                onDeepLinkClick(
                                                    item.deepLink,
                                                    item.title.ifBlank { filteredBlock.title },
                                                    activeTab.operatingTabId,
                                                    "",
                                                    ""
                                                )
                                            }
                                        }
                                    )
                                }
                            }
                        }
                    }

                    // C. Bottom Trending Section in Vertical Grid (NOT horizontal row)
                    val visibleTrendingItems = tabState.trendingItems.filter {
                        it.coverUrl.isNotBlank() || it.backdropUrl.isNotBlank()
                    }
                    if (visibleTrendingItems.isNotEmpty()) {
                        val isShortsFeed = activeTab == MovieBoxBffTab.SHORTS
                        val trendingSectionType = if (isShortsFeed) "MOBILE_SHORTS_TRENDING" else "MOBILE_TRENDING"
                        val trendingTitle = if (isShortsFeed) "Most Trending Shorts" else "Trending"

                        item(key = "mobile_trending_header_${activeTab.id}", contentType = "trending_header") {
                            TrendingGridHeader(
                                title = trendingTitle,
                                onViewMoreClick = {
                                    onViewMoreSection(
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
                            )
                        }

                        val gridRows = visibleTrendingItems.chunked(gridColumns)
                        itemsIndexed(
                            items = gridRows,
                            key = { rowIndex, rowItems ->
                                "mobile_trending_grid_${activeTab.id}_${rowIndex}_${rowItems.firstOrNull()?.id ?: rowIndex}"
                            },
                            contentType = { _, _ -> "trending_grid_row" }
                        ) { _, rowItems ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 5.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                rowItems.forEach { movie ->
                                    MovieCard(
                                        movie = movie,
                                        onClick = {
                                            onMovieClick(
                                                movie,
                                                visibleTrendingItems,
                                                isShortsFeed || movie.subjectType == 7
                                            )
                                        },
                                        modifier = Modifier.weight(1f),
                                        useFixedDimension = false,
                                        forceShortsTag = isShortsFeed || movie.subjectType == 7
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

                    // Bottom Loader during Operating / Trending Pagination
                    val stillHasMore = (activeTab != MovieBoxBffTab.SHORTS && tabState.operatingHasMore) || tabState.trendingHasMore
                    if (tabState.isLoadingMore || stillHasMore) {
                        item(key = "mobile_loading_more_${activeTab.id}") {
                            if (tabState.isLoadingMore) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 18.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    CircularProgressIndicator(
                                        color = MovieBoxRed,
                                        strokeWidth = 2.5.dp,
                                        modifier = Modifier.size(28.dp)
                                    )
                                }
                            }
                        }
                    }

                    item(key = "mobile_bottom_spacer_${activeTab.id}") {
                        Spacer(modifier = Modifier.height(92.dp))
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
    onSelectSubTab: (com.example.data.model.MultiTabRankingSubTab) -> Unit,
    onAllClick: () -> Unit,
    onMovieClick: (MovieItem) -> Unit
) {
    val cardW = if (compactCards) 90.dp else 128.dp
    val cardH = if (compactCards) 135.dp else 192.dp
    val context = LocalContext.current
    LaunchedEffect(activeCategoryId, items.size, compactCards) {
        if (items.isNotEmpty()) {
            val loader = Coil.imageLoader(context)
            val w = if (compactCards) 180 else 260
            val h = if (compactCards) 270 else 390
            items.take(8).forEach { movie ->
                val url = movie.coverUrl.ifBlank { movie.backdropUrl }
                if (url.isNotBlank()) {
                    loader.enqueue(
                        ImageRequest.Builder(context)
                            .data(url)
                            .size(w, h)
                            .scale(Scale.FILL)
                            .precision(Precision.INEXACT)
                            .allowRgb565(true)
                            .allowHardware(true)
                            .build()
                    )
                }
            }
        }
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp)
    ) {
        // Section Header + "All >" (only show title if provided by API)
        if (ranking.title.isNotBlank()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f, fill = false)
                ) {
                    Box(
                        modifier = Modifier
                            .width(3.5.dp)
                            .height(18.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(MovieBoxGold)
                    )
                    Text(
                        text = ranking.title,
                        color = Color.White,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (ranking.hasAllDestination) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(onClick = onAllClick)
                            .padding(horizontal = 8.dp, vertical = 6.dp)
                            .testTag("ranking_all_${ranking.id}")
                    ) {
                        Text(
                            text = "All",
                            color = MovieBoxRed,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = "All Rankings",
                            tint = MovieBoxRed,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        }

        // Inline Category Tabs
        if (ranking.tabs.size > 1) {
            LazyRow(
                modifier = Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(ranking.tabs, key = { "${ranking.id}_${it.categoryId}_${it.title}" }) { subTab ->
                    val isSelected = subTab.categoryId == activeCategoryId
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = if (isSelected) Color.White else DarkSurfaceVariant,
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .clickable { onSelectSubTab(subTab) }
                    ) {
                        Text(
                            text = subTab.title,
                            color = if (isSelected) Color.Black else Color(0xFFB4B6C2),
                            fontSize = 12.sp,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                        )
                    }
                }
            }
        }

        // Horizontal Poster Row (compact 90x135 only when "All" is absent; normal 128x192 when "All" is present)
        if (isLoadingSubTab) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(cardH + 12.dp),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator(
                    color = MovieBoxRed,
                    strokeWidth = 2.5.dp,
                    modifier = Modifier.size(28.dp)
                )
            }
        } else if (items.isNotEmpty()) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(if (compactCards) 10.dp else 12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                itemsIndexed(
                    items = items,
                    key = { idx, movie -> "${ranking.id}_${activeCategoryId}_${movie.id}_$idx" },
                    contentType = { _, _ -> "ranking_portrait_card" }
                ) { index, movie ->
                    val isUntitledViewMore = movie.title.isBlank() && index == items.lastIndex
                    MovieCard(
                        movie = movie,
                        useFixedDimension = true,
                        cardWidth = cardW,
                        cardHeight = cardH,
                        isCollectionTile = isUntitledViewMore,
                        onClick = {
                            if (isUntitledViewMore) {
                                onAllClick()
                            } else {
                                onMovieClick(movie)
                            }
                        }
                    )
                }
            }
        }
    }
}

@Composable
fun RankedPosterCard(
    movie: MovieItem,
    rank: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    useFixedWidth: Boolean = true
) {
    MovieCard(
        movie = movie,
        onClick = onClick,
        modifier = modifier,
        useFixedDimension = useFixedWidth,
        rank = rank
    )
}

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

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp)
    ) {
        if (block.title.isNotBlank()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f, fill = false)
                ) {
                    Box(
                        modifier = Modifier
                            .width(3.5.dp)
                            .height(18.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(MovieBoxRed)
                    )
                    Text(
                        text = block.title,
                        color = Color.White,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (onViewMoreClick != null) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .clickable(onClick = onViewMoreClick)
                            .padding(horizontal = 6.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = "View More",
                            color = MovieBoxRed,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = "View More",
                            tint = MovieBoxRed,
                            modifier = Modifier.size(15.dp)
                        )
                    }
                }
            }
        }

        // Compact only when "View More" is absent; normal size when "View More" is present
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(if (compactCards) 10.dp else 12.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            itemsIndexed(
                items = block.items,
                key = { idx, it -> "${block.blockId}_${it.id}_$idx" },
                contentType = { _, _ -> if (isLandscape) "custom_landscape_card" else "custom_portrait_card" }
            ) { _, item ->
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
                if (isLandscape) {
                    MovieLandscapeCard(
                        movie = cardMovie,
                        onClick = { onItemClick(item) },
                        useFixedDimension = true,
                        cardWidth = landscapeW,
                        cardHeight = landscapeH,
                        isCollectionTile = isCategoryArtworkTile
                    )
                } else {
                    MovieCard(
                        movie = cardMovie,
                        onClick = { onItemClick(item) },
                        useFixedDimension = true,
                        cardWidth = portraitW,
                        cardHeight = portraitH,
                        isCollectionTile = isCategoryArtworkTile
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
            visibleItems.take(8).forEach { item ->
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
            items.take(8).forEach { item ->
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
            visibleItems.take(8).forEach { item ->
                warm(item.imageUrl, w, h)
            }
        }
        else -> Unit
    }
}

@Composable
private fun TrendingGridHeader(
    title: String,
    onViewMoreClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.weight(1f, fill = false)
        ) {
            Box(
                modifier = Modifier
                    .width(3.5.dp)
                    .height(18.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(MovieBoxRed)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Icon(
                imageVector = Icons.Default.LocalFireDepartment,
                contentDescription = null,
                tint = MovieBoxRed,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(5.dp))
            Text(
                text = title,
                color = Color.White,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .clip(RoundedCornerShape(6.dp))
                .clickable(onClick = onViewMoreClick)
                .padding(horizontal = 6.dp, vertical = 4.dp)
        ) {
            Text(
                text = "View More",
                color = MovieBoxRed,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold
            )
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = "View More",
                tint = MovieBoxRed,
                modifier = Modifier.size(15.dp)
            )
        }
    }
}
