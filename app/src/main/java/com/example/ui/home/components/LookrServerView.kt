package com.example.ui.home.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.MovieFilter
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.api.LookrCategory
import com.example.data.api.LookrSubTag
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
fun LookrServerView(
    categories: List<LookrCategory>,
    selectedCategory: LookrCategory,
    selectedSubTag: LookrSubTag,
    items: List<MovieItem>,
    isLoading: Boolean,
    isLoadingMore: Boolean,
    hasMore: Boolean,
    onSelectCategory: (LookrCategory) -> Unit,
    onSelectSubTag: (LookrSubTag) -> Unit,
    onMovieClick: (MovieItem, List<MovieItem>, Boolean) -> Unit,
    onLoadMore: () -> Unit,
    onRefresh: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val clay = ClayTheme.colors
    val listState = rememberLazyListState()

    LaunchedEffect(selectedCategory.tagName, selectedSubTag.tagName) {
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

    val sectionTitle = selectedSubTag.tagDisplayName.ifBlank { selectedCategory.tagDisplayName }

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
                item(key = "lookr_top_spacer") {
                    Spacer(modifier = Modifier.height(8.dp))
                }

                // 1. Equal-width Category Pills (Movies, Series, Anime, Short TV)
                item(key = "lookr_categories_bar") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        categories.forEach { category ->
                            val isSelected = category.tagName == selectedCategory.tagName
                            ClayPillChip(
                                label = category.tagDisplayName,
                                selected = isSelected,
                                accentColor = ClayPalette.Cyan,
                                borderRadius = 10.dp,
                                expand = true,
                                onClick = { onSelectCategory(category) },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("lookr_category_${category.tagName}")
                            )
                        }
                    }
                }

                // 2. SubTag Horizontal Filter Pills
                if (selectedCategory.subTags.isNotEmpty()) {
                    item(key = "lookr_subtags_bar") {
                        LazyRow(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(46.dp),
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            items(selectedCategory.subTags, key = { "${selectedCategory.tagName}_${it.tagName}" }) { subTag ->
                                val isSelected = subTag.tagName == selectedSubTag.tagName
                                ClayPillChip(
                                    label = subTag.tagDisplayName,
                                    selected = isSelected,
                                    accentColor = ClayPalette.Purple,
                                    borderRadius = 10.dp,
                                    onClick = { onSelectSubTag(subTag) },
                                    modifier = Modifier.testTag("lookr_subtag_${subTag.tagName}")
                                )
                            }
                        }
                    }
                }

                when {
                    isLoading && items.isEmpty() -> {
                        item(key = "lookr_skeleton") {
                            ClayGridSkeleton()
                        }
                    }

                    items.isEmpty() -> {
                        item(key = "lookr_empty_retry") {
                            ClayServerEmptyRetryCard(
                                icon = Icons.Rounded.MovieFilter,
                                accentColor = ClayPalette.Cyan,
                                title = "Could not load Lookr titles right now.",
                                onRetry = onRefresh,
                                modifier = Modifier.padding(top = 36.dp)
                            )
                        }
                    }

                    else -> {
                        item(key = "lookr_section_header", contentType = "header") {
                            ClaySectionHeader(title = sectionTitle)
                        }

                        itemsIndexed(
                            items = gridRows,
                            key = { rowIndex, rowItems -> "lookr_row_${rowIndex}_${rowItems.firstOrNull()?.id ?: rowIndex}" },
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
                                        { latestOnMovieClick(item, latestItems, item.subjectType == 7) }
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

                        item(key = "lookr_load_more") {
                            ClayGridLoadMoreFooter(
                                isLoadingMore = isLoadingMore,
                                hasMore = hasMore,
                                accentColor = ClayPalette.Cyan,
                                onLoadMore = onLoadMore
                            )
                        }
                    }
                }

                item(key = "lookr_bottom_spacer") {
                    Spacer(modifier = Modifier.height(92.dp))
                }
            }
        }
    }
}
