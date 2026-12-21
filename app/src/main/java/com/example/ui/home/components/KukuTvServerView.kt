package com.example.ui.home.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.api.KukuTvApiClient
import com.example.data.api.KukuTvTab
import com.example.data.model.CategorySection
import com.example.data.model.MovieItem
import com.example.ui.theme.ClayGridLoadMoreFooter
import com.example.ui.theme.ClayGridSkeleton
import com.example.ui.theme.ClayPalette
import com.example.ui.theme.ClayPillChip
import com.example.ui.theme.ClayPortraitMovieCard
import com.example.ui.theme.ClaySectionHeader
import com.example.ui.theme.ClayServerEmptyRetryCard
import com.example.ui.theme.ClayTheme
import kotlinx.coroutines.flow.distinctUntilChanged

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun KukuTvServerView(
    tabs: List<KukuTvTab>,
    selectedTabSlug: String,
    heroItems: List<MovieItem>,
    sections: List<CategorySection>,
    items: List<MovieItem>,
    isLoading: Boolean,
    isLoadingMore: Boolean,
    hasMore: Boolean,
    onSelectTab: (KukuTvTab) -> Unit,
    onGenreCardClick: (MovieItem) -> Unit,
    onMovieClick: (MovieItem, List<MovieItem>, Boolean) -> Unit,
    onViewMoreClick: (CategorySection) -> Unit,
    onLoadMore: () -> Unit,
    onRefresh: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val clay = ClayTheme.colors
    val listState = rememberLazyListState()

    val fullPlaylist = remember(items, heroItems, sections) {
        if (items.isNotEmpty()) {
            items
        } else {
            buildList {
                addAll(heroItems)
                sections.filter { it.type != "KUKUTV_GENRE_CARDS" }.forEach { addAll(it.items) }
            }.distinctBy { it.id }
        }
    }

    LaunchedEffect(selectedTabSlug) {
        listState.scrollToItem(0)
    }

    LaunchedEffect(listState, hasMore, isLoading, isLoadingMore) {
        snapshotFlow {
            val layoutInfo = listState.layoutInfo
            val totalItems = layoutInfo.totalItemsCount
            val lastVisibleIndex = layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            totalItems > 0 && lastVisibleIndex >= totalItems - 4
        }
            .distinctUntilChanged()
            .collect { isNearBottom ->
                if (isNearBottom && hasMore && !isLoading && !isLoadingMore) {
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

        val gridRows = remember(items, gridColumns) {
            items.chunked(gridColumns)
        }

        val resolvedHero = remember(heroItems, fullPlaylist) { heroItems.ifEmpty { fullPlaylist.take(7) } }
        val nonEmptySections = remember(sections) { sections.filter { it.items.isNotEmpty() } }
        val latestFullPlaylist by rememberUpdatedState(fullPlaylist)
        val latestOnMovieClick by rememberUpdatedState(onMovieClick)
        val latestOnViewMoreClick by rememberUpdatedState(onViewMoreClick)
        val hasAnyContent = resolvedHero.isNotEmpty() || nonEmptySections.isNotEmpty() || gridRows.isNotEmpty()

        PullToRefreshBox(
            isRefreshing = false,
            onRefresh = onRefresh,
            modifier = Modifier.fillMaxSize()
        ) {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize()
            ) {
                item(key = "kukutv_top_spacer") {
                    Spacer(modifier = Modifier.height(8.dp))
                }

                if (tabs.isNotEmpty()) {
                    item(key = "kukutv_tabs_bar") {
                        LazyRow(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp),
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            items(tabs, key = { it.slug }) { tab ->
                                val isSelected = selectedTabSlug == tab.slug
                                ClayPillChip(
                                    label = tab.title,
                                    selected = isSelected,
                                    accentColor = ClayPalette.KukuOrange,
                                    borderRadius = 6.dp,
                                    onClick = { onSelectTab(tab) },
                                    modifier = Modifier.testTag("kukutv_tab_${tab.slug}")
                                )
                            }
                        }
                    }
                }

                when {
                    isLoading && !hasAnyContent -> {
                        item(key = "kukutv_skeleton") {
                            ClayGridSkeleton()
                        }
                    }

                    else -> {
                        if (resolvedHero.isNotEmpty()) {
                            item(key = "kukutv_hero", contentType = "hero") {
                                ClayShortsHeroCarousel(
                                    items = resolvedHero,
                                    onItemClick = { clicked ->
                                        onMovieClick(clicked, fullPlaylist, true)
                                    },
                                    modifier = Modifier.padding(top = 6.dp, bottom = 8.dp)
                                )
                            }
                        }

                        itemsIndexed(
                            items = nonEmptySections,
                            key = { idx, sec -> "${sec.id}_$idx" },
                            contentType = { _, sec -> if (sec.type == "KUKUTV_GENRE_CARDS") "genre_cards" else "kukutv_section_row" }
                        ) { _, section ->
                            if (section.type == "KUKUTV_GENRE_CARDS") {
                                ClaySectionHeader(title = section.title)
                                LazyRow(
                                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    itemsIndexed(section.items, key = { idx, card -> "${card.id}_$idx" }) { idx, card ->
                                        val colorLong = if (card.coverWidth != 0) {
                                            card.coverWidth.toLong() and 0xFFFFFFFFL
                                        } else {
                                            KukuTvApiClient.LANGUAGE_PALETTE[idx % KukuTvApiClient.LANGUAGE_PALETTE.size]
                                        }
                                        val baseColor = Color(colorLong)
                                        KukuTvGenreGradientCard(
                                            title = card.title,
                                            baseColor = baseColor,
                                            onClick = { onGenreCardClick(card) },
                                            modifier = Modifier.testTag("kukutv_genre_${card.id}")
                                        )
                                    }
                                }
                            } else {
                                MovieRow(
                                    section = section,
                                    isLandscape = false,
                                    compactCards = false,
                                    onMovieClick = remember(section.items) {
                                        { movie -> latestOnMovieClick(movie, section.items, true) }
                                    },
                                    onViewMoreClick = if (section.genreTopId.isNotBlank()) {
                                        remember { { clickedSection -> latestOnViewMoreClick(clickedSection) } }
                                    } else {
                                        null
                                    }
                                )
                            }
                        }

                        if (!hasAnyContent) {
                            item(key = "kukutv_empty_retry") {
                                ClayServerEmptyRetryCard(
                                    icon = Icons.Rounded.LocalFireDepartment,
                                    accentColor = ClayPalette.KukuOrange,
                                    title = "Kuku TV dramas are taking a moment to load.",
                                    onRetry = onRefresh,
                                    modifier = Modifier.padding(top = 36.dp)
                                )
                            }
                        } else {
                            if (gridRows.isNotEmpty()) {
                                item(key = "kukutv_all_dramas_header", contentType = "header") {
                                    ClaySectionHeader(title = "More KukuTV Dramas")
                                }

                                itemsIndexed(
                                    items = gridRows,
                                    key = { idx, row -> "kuku_grid_${idx}_${row.firstOrNull()?.id.orEmpty()}" },
                                    contentType = { _, _ -> "kukutv_grid_row" }
                                ) { _, row ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 14.dp, vertical = 5.dp),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        row.forEach { movie ->
                                            val cardClick = remember(movie) {
                                                { latestOnMovieClick(movie, latestFullPlaylist, true) }
                                            }
                                            ClayPortraitMovieCard(
                                                movie = movie,
                                                onClick = cardClick,
                                                modifier = Modifier.weight(1f),
                                                useFixedDimension = false
                                            )
                                        }
                                        repeat((gridColumns - row.size).coerceAtLeast(0)) {
                                            Spacer(modifier = Modifier.weight(1f))
                                        }
                                    }
                                }
                            }

                            item(key = "kukutv_load_more") {
                                ClayGridLoadMoreFooter(
                                    isLoadingMore = isLoadingMore,
                                    hasMore = hasMore,
                                    accentColor = ClayPalette.KukuOrange,
                                    onLoadMore = onLoadMore
                                )
                            }
                        }
                    }
                }

                item(key = "kukutv_bottom_spacer") {
                    Spacer(modifier = Modifier.height(92.dp))
                }
            }
        }
    }
}

@Composable
private fun KukuTvGenreGradientCard(
    title: String,
    baseColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val darker = Color(
        red = (baseColor.red * 0.68f).coerceIn(0f, 1f),
        green = (baseColor.green * 0.68f).coerceIn(0f, 1f),
        blue = (baseColor.blue * 0.68f).coerceIn(0f, 1f),
        alpha = 1f
    )
    Box(
        modifier = modifier
            .width(118.dp)
            .height(64.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(
                Brush.linearGradient(
                    colors = listOf(baseColor, darker)
                )
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        contentAlignment = Alignment.BottomStart
    ) {
        Text(
            text = title,
            color = Color.White,
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
