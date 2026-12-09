package com.example.ui.home.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.data.model.CategorySection
import com.example.data.model.CustomCollectionItem
import com.example.data.model.HeroBanner
import com.example.data.model.MobileBffBlock
import com.example.data.model.MobileBffTabFeedState
import com.example.data.model.MovieBoxBffTab
import com.example.data.model.MovieItem
import com.example.data.model.MultiTabRankingBlock
import com.example.data.model.SingleImageBannerBlock
import com.example.data.model.toMovieItem
import com.example.ui.components.SubjectTypeBadge
import com.example.ui.home.ShortsGemCard
import com.example.ui.theme.DarkBackground
import com.example.ui.theme.DarkSurface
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

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(DarkBackground)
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
                    shape = RoundedCornerShape(20.dp),
                    color = if (isSelected) MovieBoxRed else Color(0xFF1A1C23),
                    border = if (isSelected) null else BorderStroke(1.dp, Color.White.copy(alpha = 0.08f)),
                    modifier = Modifier
                        .clip(RoundedCornerShape(20.dp))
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
                        item(key = "mobile_hero_${activeTab.id}") {
                            HeroBannerCarousel(
                                banners = tabState.banners,
                                onBannerClick = { banner ->
                                    val asMovie = banner.toMovieItem()
                                    if (asMovie.id.isNotBlank() || asMovie.detailPath.isNotBlank()) {
                                        onBannerClick(banner)
                                    } else if (banner.deepLink.isNotBlank()) {
                                        onDeepLinkClick(
                                            banner.deepLink,
                                            banner.title,
                                            activeTab.operatingTabId,
                                            "",
                                            ""
                                        )
                                    }
                                },
                                onPlayClick = { banner ->
                                    val asMovie = banner.toMovieItem()
                                    if (asMovie.id.isNotBlank() || asMovie.detailPath.isNotBlank()) {
                                        onPlayBanner(banner)
                                    } else if (banner.deepLink.isNotBlank()) {
                                        onDeepLinkClick(
                                            banner.deepLink,
                                            banner.title,
                                            activeTab.operatingTabId,
                                            "",
                                            ""
                                        )
                                    }
                                }
                            )
                        }
                    }

                    // B. Dynamic Operating Blocks
                    itemsIndexed(
                        items = tabState.blocks,
                        key = { index, block -> "${activeTab.id}_${block.blockId}_$index" }
                    ) { _, block ->
                        when (block) {
                            is MobileBffBlock.FilterBarBlock -> {
                                LazyRow(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 8.dp),
                                    contentPadding = PaddingValues(horizontal = 16.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    itemsIndexed(block.filters) { fIdx, chip ->
                                        Surface(
                                            shape = RoundedCornerShape(14.dp),
                                            color = DarkSurfaceVariant,
                                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.08f)),
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(14.dp))
                                                .clickable {
                                                    onDeepLinkClick(
                                                        chip.deepLink,
                                                        chip.title,
                                                        activeTab.operatingTabId,
                                                        "",
                                                        chip.categoryType
                                                    )
                                                }
                                                .testTag("mobile_filter_chip_${fIdx}")
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                                            ) {
                                                if (chip.imageUrl.isNotBlank()) {
                                                    AsyncImage(
                                                        model = chip.imageUrl,
                                                        contentDescription = chip.title,
                                                        contentScale = ContentScale.Crop,
                                                        modifier = Modifier
                                                            .size(18.dp)
                                                            .clip(CircleShape)
                                                    )
                                                    Spacer(modifier = Modifier.width(6.dp))
                                                }
                                                Text(
                                                    text = chip.title,
                                                    color = Color(0xFFE4E4E7),
                                                    fontSize = 12.5.sp,
                                                    fontWeight = FontWeight.SemiBold,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }
                                    }
                                }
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
                                    onMovieClick = { movie ->
                                        onMovieClick(movie, section.items, isShortsRow || movie.subjectType == 7)
                                    },
                                    onViewMoreClick = { clickedSection ->
                                        if (clickedSection.deepLink.isNotBlank() ||
                                            clickedSection.rankingListId.isNotBlank() ||
                                            clickedSection.genreTopId.isNotBlank()
                                        ) {
                                            onDeepLinkClick(
                                                clickedSection.deepLink,
                                                clickedSection.title,
                                                activeTab.operatingTabId,
                                                clickedSection.rankingListId,
                                                clickedSection.genreTopId
                                            )
                                        } else {
                                            onViewMoreSection(clickedSection, isShortsRow, isLandscape)
                                        }
                                    }
                                )
                            }

                            is MobileBffBlock.CustomGridBlock -> {
                                CustomCollectionBlockView(
                                    block = block,
                                    onHeaderClick = {
                                        if (block.deepLink.isNotBlank()) {
                                            onDeepLinkClick(
                                                block.deepLink,
                                                block.title,
                                                activeTab.operatingTabId,
                                                "",
                                                ""
                                            )
                                        }
                                    },
                                    onItemClick = { item ->
                                        val subj = item.subject
                                        if (subj != null && (subj.id.isNotBlank() || subj.detailPath.isNotBlank())) {
                                            onMovieClick(subj, listOf(subj), subj.subjectType == 7 || activeTab == MovieBoxBffTab.SHORTS)
                                        } else if (item.deepLink.isNotBlank()) {
                                            onDeepLinkClick(
                                                item.deepLink,
                                                item.title.ifBlank { block.title },
                                                activeTab.operatingTabId,
                                                "",
                                                ""
                                            )
                                        }
                                    }
                                )
                            }

                            is MobileBffBlock.PromoBannerBlock -> {
                                SinglePromoBannerView(
                                    banner = block.banner,
                                    onClick = {
                                        val subj = block.banner.subject
                                        if (subj != null && (subj.id.isNotBlank() || subj.detailPath.isNotBlank())) {
                                            onMovieClick(subj, listOf(subj), subj.subjectType == 7)
                                        } else if (block.banner.deepLink.isNotBlank()) {
                                            onDeepLinkClick(
                                                block.banner.deepLink,
                                                block.banner.title,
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

                    // C. Infinite Trending / Shorts Grid Header & 3-Column Grid
                    if (tabState.trendingItems.isNotEmpty()) {
                        item(key = "mobile_trending_header_${activeTab.id}") {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 16.dp, end = 16.dp, top = 18.dp, bottom = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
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
                                    text = if (activeTab == MovieBoxBffTab.SHORTS) "Most Trending Shorts" else "Trending in ${activeTab.label}",
                                    color = Color.White,
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }

                        val chunks = tabState.trendingItems.chunked(3)
                        itemsIndexed(
                            items = chunks,
                            key = { idx, _ -> "mobile_trending_row_${activeTab.id}_$idx" }
                        ) { _, rowItems ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 6.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                rowItems.forEach { movie ->
                                    if (activeTab == MovieBoxBffTab.SHORTS || movie.subjectType == 7) {
                                        ShortsGemCard(
                                            movie = movie,
                                            onClick = {
                                                onMovieClick(movie, tabState.trendingItems, true)
                                            },
                                            modifier = Modifier.weight(1f)
                                        )
                                    } else {
                                        MovieCard(
                                            movie = movie,
                                            useFixedDimension = false,
                                            onClick = {
                                                onMovieClick(movie, tabState.trendingItems, false)
                                            },
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                }
                                if (rowItems.size < 3) {
                                    repeat(3 - rowItems.size) {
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
        // Section Header + "All >"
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
                        shape = RoundedCornerShape(10.dp),
                        color = if (isSelected) Color.White else DarkSurfaceVariant,
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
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

        // Ranked Horizontal Poster Row or Sub-Tab Loader
        if (isLoadingSubTab) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(180.dp),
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
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                itemsIndexed(
                    items = items,
                    key = { idx, movie -> "${ranking.id}_${activeCategoryId}_${movie.id}_$idx" }
                ) { index, movie ->
                    RankedPosterCard(
                        movie = movie,
                        rank = index + 1,
                        onClick = { onMovieClick(movie) }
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
    val rankColor = when (rank) {
        1 -> Color(0xFFF59E0B) // Gold
        2 -> Color(0xFF94A3B8) // Silver
        3 -> Color(0xFFD97706) // Bronze
        else -> Color(0xCC18181B)
    }

    Column(
        modifier = (if (useFixedWidth) modifier.width(126.dp) else modifier.fillMaxWidth())
            .clickable(onClick = onClick)
            .testTag("ranked_card_${movie.id}")
    ) {
        Card(
            shape = RoundedCornerShape(8.dp),
            colors = CardDefaults.cardColors(containerColor = DarkSurface),
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(2f / 3f)
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                AsyncImage(
                    model = movie.coverUrl.ifBlank { movie.backdropUrl },
                    contentDescription = movie.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )

                // Rank Number Top-Start
                Surface(
                    shape = RoundedCornerShape(bottomEnd = 8.dp),
                    color = rankColor,
                    modifier = Modifier.align(Alignment.TopStart)
                ) {
                    Text(
                        text = "#$rank",
                        color = if (rank <= 2) Color.Black else Color.White,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.ExtraBold,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                    )
                }

                // IMDb Rating Top-End
                if (movie.rating.isNotBlank() && movie.rating != "0") {
                    Surface(
                        shape = RoundedCornerShape(bottomStart = 6.dp),
                        color = Color(0xCC000000),
                        modifier = Modifier.align(Alignment.TopEnd)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Star,
                                contentDescription = null,
                                tint = MovieBoxGold,
                                modifier = Modifier.size(10.dp)
                            )
                            Spacer(modifier = Modifier.width(2.dp))
                            Text(
                                text = movie.rating,
                                color = Color.White,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                SubjectTypeBadge(
                    subjectTypeInfo = movie.subjectTypeInfo,
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(5.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = movie.title,
            color = Color(0xFFF4F4F5),
            fontSize = 12.5.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        if (movie.genre.isNotBlank() || movie.releaseYear.isNotBlank()) {
            Text(
                text = listOfNotNull(
                    movie.releaseYear.takeIf { it.isNotBlank() },
                    movie.genre.split(",").firstOrNull()?.trim()?.takeIf { it.isNotBlank() }
                ).joinToString(" • "),
                color = Color(0xFF9CA3AF),
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun CustomCollectionBlockView(
    block: MobileBffBlock.CustomGridBlock,
    onHeaderClick: () -> Unit,
    onItemClick: (CustomCollectionItem) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp)
    ) {
        if (block.title.isNotBlank()) {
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

                if (block.deepLink.isNotBlank()) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .clickable(onClick = onHeaderClick)
                            .padding(horizontal = 6.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = "Explore",
                            color = MovieBoxRed,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = "Explore",
                            tint = MovieBoxRed,
                            modifier = Modifier.size(15.dp)
                        )
                    }
                }
            }
        }

        if (block.rowCount >= 2 && block.items.size >= 4) {
            // 2-column grid for multi-row custom blocks
            val rows = block.items.chunked(2)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                rows.forEach { pair ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        pair.forEach { item ->
                            CustomCollectionTile(
                                item = item,
                                onClick = { onItemClick(item) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                        if (pair.size == 1) {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }
            }
        } else {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                itemsIndexed(block.items, key = { idx, it -> "${block.blockId}_${it.id}_$idx" }) { _, item ->
                    CustomCollectionTile(
                        item = item,
                        onClick = { onItemClick(item) },
                        modifier = Modifier.width(156.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun CustomCollectionTile(
    item: CustomCollectionItem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        shape = RoundedCornerShape(10.dp),
        colors = CardDefaults.cardColors(containerColor = DarkSurface),
        modifier = modifier
            .aspectRatio(16f / 10f)
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .testTag("custom_tile_${item.id}")
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            AsyncImage(
                model = item.imageUrl,
                contentDescription = item.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            if (item.title.isNotBlank()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.BottomCenter)
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.84f))
                            )
                        )
                        .padding(horizontal = 8.dp, vertical = 6.dp)
                ) {
                    Text(
                        text = item.title,
                        color = Color.White,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun SinglePromoBannerView(
    banner: SingleImageBannerBlock,
    onClick: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = DarkSurface),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .aspectRatio(2.6f)
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .testTag("single_promo_banner_${banner.id}")
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            AsyncImage(
                model = banner.imageUrl,
                contentDescription = banner.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            if (banner.title.isNotBlank()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.BottomStart)
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.78f))
                            )
                        )
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    Text(
                        text = banner.title,
                        color = Color.White,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}
