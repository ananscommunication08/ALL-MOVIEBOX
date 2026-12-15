package com.example.ui.home.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.material.icons.rounded.LiveTv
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import coil.Coil
import coil.request.ImageRequest
import coil.size.Precision
import coil.size.Scale
import com.example.data.api.StoryTvLanguage
import com.example.data.api.StoryTvMixedEntry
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

private sealed class StoryTvGridRowItem {
    data class GridRow(val movies: List<MovieItem>) : StoryTvGridRowItem()
    data class InlineRow(val section: CategorySection) : StoryTvGridRowItem()
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StoryTvServerView(
    languages: List<StoryTvLanguage>,
    selectedLanguage: StoryTvLanguage?,
    heroItems: List<MovieItem>,
    sections: List<CategorySection>,
    trendingEntries: List<StoryTvMixedEntry>,
    items: List<MovieItem>,
    isLoading: Boolean,
    isLoadingMore: Boolean,
    hasMore: Boolean,
    onSelectLanguage: (StoryTvLanguage) -> Unit,
    onMovieClick: (MovieItem, List<MovieItem>, Boolean) -> Unit,
    onViewMoreClick: (CategorySection) -> Unit,
    onLoadMore: () -> Unit,
    onRefresh: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val clay = ClayTheme.colors
    val listState = rememberLazyListState()
    val appContext = LocalContext.current.applicationContext

    val fullPlaylist = remember(items, heroItems, sections, trendingEntries) {
        if (items.isNotEmpty()) {
            items
        } else {
            buildList {
                addAll(heroItems)
                sections.forEach { addAll(it.items) }
                trendingEntries.forEach { entry ->
                    when (entry) {
                        is StoryTvMixedEntry.SingleShow -> add(entry.movie)
                        is StoryTvMixedEntry.CollectionRow -> addAll(entry.items)
                    }
                }
            }.distinctBy { it.id }
        }
    }

    LaunchedEffect(heroItems.size, sections.size, trendingEntries.size) {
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
        heroItems.take(2).forEach { warm(it.coverUrl, 380, 520) }
        sections.firstOrNull()?.items?.take(3)?.forEach { warm(it.coverUrl, 260, 390) }
    }

    LaunchedEffect(selectedLanguage?.langId) {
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

        val gridRows = remember(trendingEntries, items, gridColumns) {
            val entries = if (trendingEntries.isNotEmpty()) {
                trendingEntries
            } else {
                items.map { StoryTvMixedEntry.SingleShow(it) }
            }
            val out = mutableListOf<StoryTvGridRowItem>()
            val pendingShows = mutableListOf<MovieItem>()
            fun flushShows() {
                if (pendingShows.isEmpty()) return
                pendingShows.chunked(gridColumns).forEach { rowChunk ->
                    out.add(StoryTvGridRowItem.GridRow(rowChunk))
                }
                pendingShows.clear()
            }
            entries.forEach { entry ->
                when (entry) {
                    is StoryTvMixedEntry.SingleShow -> {
                        if (entry.movie.coverUrl.isNotBlank() || entry.movie.backdropUrl.isNotBlank()) {
                            pendingShows.add(entry.movie)
                        }
                    }
                    is StoryTvMixedEntry.CollectionRow -> {
                        flushShows()
                        val validItems = entry.items.filter { it.coverUrl.isNotBlank() || it.backdropUrl.isNotBlank() }
                        if (validItems.isNotEmpty()) {
                            out.add(
                                StoryTvGridRowItem.InlineRow(
                                    CategorySection(
                                        id = "storytv_inline_${entry.id}",
                                        title = entry.title,
                                        type = "STORYTV_INLINE",
                                        items = validItems,
                                        isVskitSection = true
                                    )
                                )
                            )
                        }
                    }
                }
            }
            flushShows()
            out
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
                item(key = "storytv_top_spacer") {
                    Spacer(modifier = Modifier.height(8.dp))
                }

                if (languages.isNotEmpty()) {
                    item(key = "storytv_language_bar") {
                        LazyRow(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp),
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            items(languages, key = { it.langId }) { lang ->
                                val isSelected = selectedLanguage?.langId == lang.langId
                                ClayPillChip(
                                    label = lang.title,
                                    selected = isSelected,
                                    accentColor = ClayPalette.Rose,
                                    borderRadius = 6.dp,
                                    onClick = { onSelectLanguage(lang) },
                                    modifier = Modifier.testTag("storytv_lang_${lang.langId}")
                                )
                            }
                        }
                    }
                }

                when {
                    isLoading && !hasAnyContent -> {
                        item(key = "storytv_skeleton") {
                            ClayGridSkeleton()
                        }
                    }

                    else -> {
                        if (resolvedHero.isNotEmpty()) {
                            item(key = "storytv_hero", contentType = "hero") {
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
                            contentType = { _, _ -> "storytv_section_row" }
                        ) { _, section ->
                            MovieRow(
                                section = section,
                                isLandscape = false,
                                compactCards = false,
                                onMovieClick = remember(section.items) {
                                    { movie -> latestOnMovieClick(movie, section.items, true) }
                                },
                                onViewMoreClick = if (section.hasViewMoreDestination) {
                                    remember { { clickedSection -> latestOnViewMoreClick(clickedSection) } }
                                } else {
                                    null
                                }
                            )
                        }

                        if (!hasAnyContent) {
                            item(key = "storytv_empty_retry") {
                                ClayServerEmptyRetryCard(
                                    icon = Icons.Rounded.LiveTv,
                                    accentColor = ClayPalette.Rose,
                                    title = "Story TV dramas are taking a moment to wake up.",
                                    onRetry = onRefresh,
                                    modifier = Modifier.padding(top = 36.dp)
                                )
                            }
                        } else {
                            if (gridRows.isNotEmpty()) {
                                item(key = "storytv_all_dramas_header", contentType = "header") {
                                    ClaySectionHeader(title = "All Dramas")
                                }

                                itemsIndexed(
                                    items = gridRows,
                                    key = { idx, row ->
                                        when (row) {
                                            is StoryTvGridRowItem.GridRow -> "stv_grid_row_${idx}_${row.movies.firstOrNull()?.id.orEmpty()}"
                                            is StoryTvGridRowItem.InlineRow -> "stv_inline_${idx}_${row.section.id}"
                                        }
                                    },
                                    contentType = { _, row ->
                                        when (row) {
                                            is StoryTvGridRowItem.GridRow -> "storytv_grid_row"
                                            is StoryTvGridRowItem.InlineRow -> "storytv_inline_row"
                                        }
                                    }
                                ) { _, row ->
                                    when (row) {
                                        is StoryTvGridRowItem.InlineRow -> {
                                            MovieRow(
                                                section = row.section,
                                                isLandscape = false,
                                                compactCards = false,
                                                onMovieClick = { movie ->
                                                    onMovieClick(movie, row.section.items, true)
                                                },
                                                onViewMoreClick = null
                                            )
                                        }

                                        is StoryTvGridRowItem.GridRow -> {
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(horizontal = 14.dp, vertical = 5.dp),
                                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                row.movies.forEach { movie ->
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
                                                repeat((gridColumns - row.movies.size).coerceAtLeast(0)) {
                                                    Spacer(modifier = Modifier.weight(1f))
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            item(key = "storytv_load_more") {
                                ClayGridLoadMoreFooter(
                                    isLoadingMore = isLoadingMore,
                                    hasMore = hasMore,
                                    accentColor = ClayPalette.Rose,
                                    onLoadMore = onLoadMore
                                )
                            }
                        }
                    }
                }

                item(key = "storytv_bottom_spacer") {
                    Spacer(modifier = Modifier.height(92.dp))
                }
            }
        }
    }
}
