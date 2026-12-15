package com.example.ui.home.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.data.model.MovieItem
import com.example.ui.theme.ClayGridLoadMoreFooter
import com.example.ui.theme.ClayGridSkeleton
import com.example.ui.theme.ClayPalette
import com.example.ui.theme.ClayPortraitMovieCard
import com.example.ui.theme.ClaySectionHeader
import com.example.ui.theme.ClayServerEmptyRetryCard
import com.example.ui.theme.ClayTheme
import kotlinx.coroutines.flow.distinctUntilChanged

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FreeReelsServerView(
    items: List<MovieItem>,
    isLoading: Boolean,
    isLoadingMore: Boolean,
    hasMore: Boolean,
    onMovieClick: (MovieItem, List<MovieItem>, Boolean) -> Unit,
    onLoadMore: () -> Unit,
    onRefresh: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val clay = ClayTheme.colors
    val listState = rememberLazyListState()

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

        val heroItems = remember(items) { items.take(7) }
        val gridRows = remember(items, gridColumns) { items.chunked(gridColumns) }
        val latestItems by rememberUpdatedState(items)
        val latestOnMovieClick by rememberUpdatedState(onMovieClick)

        PullToRefreshBox(
            isRefreshing = false,
            onRefresh = onRefresh,
            modifier = Modifier.fillMaxSize()
        ) {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize()
            ) {
                item(key = "freereels_top_spacer") {
                    Spacer(modifier = Modifier.height(8.dp))
                }

                when {
                    isLoading && items.isEmpty() -> {
                        item(key = "freereels_skeleton") {
                            ClayGridSkeleton()
                        }
                    }

                    items.isEmpty() -> {
                        item(key = "freereels_empty_retry") {
                            ClayServerEmptyRetryCard(
                                icon = Icons.Rounded.Bolt,
                                accentColor = ClayPalette.Purple,
                                title = "Could not load FreeReels dramas right now.",
                                onRetry = onRefresh,
                                modifier = Modifier.padding(top = 48.dp)
                            )
                        }
                    }

                    else -> {
                        if (heroItems.isNotEmpty()) {
                            item(key = "freereels_hero", contentType = "hero") {
                                ClayShortsHeroCarousel(
                                    items = heroItems,
                                    onItemClick = { m -> onMovieClick(m, items, true) },
                                    modifier = Modifier.padding(top = 4.dp, bottom = 2.dp)
                                )
                            }
                        }

                        item(key = "freereels_header", contentType = "header") {
                            ClaySectionHeader(title = "FreeReels Short Dramas")
                        }

                        itemsIndexed(
                            items = gridRows,
                            key = { rowIndex, rowItems -> "freereels_row_${rowIndex}_${rowItems.firstOrNull()?.id ?: rowIndex}" },
                            contentType = { _, _ -> "grid_row" }
                        ) { _, rowItems ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 5.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                rowItems.forEach { item ->
                                    val cardClick = remember(item) {
                                        { latestOnMovieClick(item, latestItems, true) }
                                    }
                                    ClayPortraitMovieCard(
                                        movie = item,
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

                        item(key = "freereels_load_more") {
                            ClayGridLoadMoreFooter(
                                isLoadingMore = isLoadingMore,
                                hasMore = hasMore,
                                accentColor = ClayPalette.Purple,
                                onLoadMore = onLoadMore
                            )
                        }
                    }
                }

                item(key = "freereels_bottom_spacer") {
                    Spacer(modifier = Modifier.height(92.dp))
                }
            }
        }
    }
}
