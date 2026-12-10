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

    // Prefetch hero banners and top 2 blocks immediately into Coil cache for instant display
    LaunchedEffect(activeTab, tabState.banners.size, tabState.blocks.size) {
        val loader = Coil.imageLoader(context)
        tabState.banners.take(3).forEach { banner ->
            val bg = banner.backdropUrl.ifBlank { banner.posterUrl }
            if (bg.isNotBlank()) {
                loader.enqueue(
                    ImageRequest.Builder(context)
                        .data(bg)
                        .size(720, 405)
                        .scale(Scale.FILL)
                        .precision(Precision.INEXACT)
                        .allowRgb565(true)
                        .build()
                )
            }
        }
        tabState.blocks.take(2).forEach { block ->
            when (block) {
                is MobileBffBlock.CarouselSectionBlock -> {
                    val isLand = block.section.isLandscapeDetected
                    block.section.items.take(6).forEach { item ->
                        val url = if (isLand) item.backdropUrl.ifBlank { item.coverUrl } else item.coverUrl.ifBlank { item.backdropUrl }
                        if (url.isNotBlank()) {
                            loader.enqueue(
                                ImageRequest.Builder(context)
                                    .data(url)
                                    .size(if (isLand) 360 else 200, if (isLand) 202 else 300)
                                    .scale(Scale.FILL)
                                    .precision(Precision.INEXACT)
                                    .allowRgb565(true)
                                    .build()
                            )
                        }
                    }
                }
                is MobileBffBlock.MultiTabRankingUiBlock -> {
                    block.ranking.tabs.firstOrNull()?.subjects?.take(6)?.forEach { item ->
                        val url = item.coverUrl.ifBlank { item.backdropUrl }
                        if (url.isNotBlank()) {
                            loader.enqueue(
                                ImageRequest.Builder(context)
                                    .data(url)
                                    .size(200, 300)
                                    .scale(Scale.FILL)
                                    .precision(Precision.INEXACT)
                                    .allowRgb565(true)
                                    .build()
                            )
                        }
                    }
                }
                is MobileBffBlock.CustomGridBlock -> {
                    block.items.take(6).forEach { item ->
                        if (item.imageUrl.isNotBlank()) {
                            val isLand = item.imageWidth > item.imageHeight
                            loader.enqueue(
                                ImageRequest.Builder(context)
                                    .data(item.imageUrl)
                                    .size(if (isLand) 360 else 200, if (isLand) 202 else 300)
                                    .scale(Scale.FILL)
                                    .precision(Precision.INEXACT)
                                    .allowRgb565(true)
                                    .build()
                            )
                        }
                    }
                }
                else -> Unit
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
        val gridColumns = if (maxWidth >= 600.dp) 6 else 4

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
                                val resolvedItems = activeSubTab?.subjects?.takeIf { it.isNotEmpty() }
                                    ?: inlineRankingCache[cacheKey].orEmpty()
                                val isLoadingSubTab = inlineRankingLoadingKeys.contains(cacheKey) && resolvedItems.isEmpty()

                                MultiTabRankingSectionView(
                                    ranking = ranking,
                                    activeCategoryId = activeSubCatId,
                                    items = resolvedItems,
                                    isLoadingSubTab = isLoadingSubTab,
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
                                val section = block.section
                                val isLandscape = section.isLandscapeDetected
                                val isShortsRow = activeTab == MovieBoxBffTab.SHORTS || section.isShortsSection
                                MovieRow(
                                    section = section,
                                    isLandscape = isLandscape,
                                    compactCards = true,
                                    onMovieClick = { movie ->
                                        onMovieClick(movie, section.items, isShortsRow || movie.subjectType == 7)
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

                            is MobileBffBlock.CustomGridBlock -> {
                                val visibleCustomItems = block.items.filter { it.imageUrl.isNotBlank() }
                                if (visibleCustomItems.isNotEmpty()) {
                                    val filteredBlock = block.copy(items = visibleCustomItems)
                                    val itemsWithDims = visibleCustomItems.filter { it.imageWidth > 0 && it.imageHeight > 0 }
                                    val isLandscapeBlock = itemsWithDims.isNotEmpty() &&
                                        itemsWithDims.count { it.imageWidth > it.imageHeight } * 2 >= itemsWithDims.size
                                    val playableItems = visibleCustomItems.mapNotNull { it.subject }
                                    CustomHorizontalSectionView(
                                        block = filteredBlock,
                                        isLandscape = isLandscapeBlock,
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
    onSelectSubTab: (com.example.data.model.MultiTabRankingSubTab) -> Unit,
    onAllClick: () -> Unit,
    onMovieClick: (MovieItem) -> Unit
) {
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

        // Horizontal Poster Row (no #1/#2 badges; compact 90x135 cards on MovieBox homepage; untitled trailing card acts as View More)
        if (isLoadingSubTab) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(147.dp),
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
                horizontalArrangement = Arrangement.spacedBy(10.dp),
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
                        cardWidth = 90.dp,
                        cardHeight = 135.dp,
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
    onViewMoreClick: (() -> Unit)?,
    onItemClick: (CustomCollectionItem) -> Unit
) {
    if (block.items.isEmpty()) return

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

        // Always render horizontally on homepage with uniform compact Portrait (90x135) or Landscape (176x99) cards
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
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
                        cardWidth = 176.dp,
                        cardHeight = 99.dp,
                        isCollectionTile = isCategoryArtworkTile
                    )
                } else {
                    MovieCard(
                        movie = cardMovie,
                        onClick = { onItemClick(item) },
                        useFixedDimension = true,
                        cardWidth = 90.dp,
                        cardHeight = 135.dp,
                        isCollectionTile = isCategoryArtworkTile
                    )
                }
            }
        }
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
