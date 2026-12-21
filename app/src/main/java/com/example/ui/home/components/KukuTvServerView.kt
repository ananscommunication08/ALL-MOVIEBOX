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
import androidx.compose.material.icons.rounded.LocalFireDepartment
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import coil.Coil
import coil.request.ImageRequest
import coil.size.Precision
import coil.size.Scale
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImagePainter
import coil.compose.rememberAsyncImagePainter
import com.example.data.api.KukuTvGenreFilter
import com.example.data.api.KukuTvTab
import com.example.data.model.AppServer
import com.example.data.model.CategorySection
import com.example.data.model.MovieItem
import com.example.ui.theme.ClayGridLoadMoreFooter
import com.example.ui.theme.ClayGridSkeleton
import com.example.ui.theme.ClayPillChip
import com.example.ui.theme.ClayPortraitMovieCard
import com.example.ui.theme.ClaySectionHeader
import com.example.ui.theme.ClayServerEmptyRetryCard
import com.example.ui.theme.ClayTheme
import com.example.ui.theme.NunitoFontFamily
import kotlinx.coroutines.flow.distinctUntilChanged

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun KukuTvServerView(
    tabs: List<KukuTvTab>,
    selectedTabSlug: String,
    filters: List<KukuTvGenreFilter>,
    selectedFilterUri: String?,
    heroItems: List<MovieItem>,
    sections: List<CategorySection>,
    items: List<MovieItem>,
    isLoading: Boolean,
    isLoadingMore: Boolean,
    hasMore: Boolean,
    onSelectTab: (KukuTvTab) -> Unit,
    onSelectFilter: (KukuTvGenreFilter?) -> Unit,
    onMovieClick: (MovieItem, List<MovieItem>, Boolean) -> Unit,
    onViewMoreClick: (CategorySection) -> Unit,
    onLoadMore: () -> Unit,
    onRefresh: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val clay = ClayTheme.colors
    val accent = Color(AppServer.SERVER_7.clayAccentHex)
    val listState = rememberLazyListState()
    val appContext = LocalContext.current.applicationContext

    val fullPlaylist = remember(items, heroItems, sections) {
        buildList {
            addAll(heroItems)
            sections.filter { it.type != "KUKUTV_GENRE_CARDS" }.forEach { addAll(it.items) }
            addAll(items)
        }.distinctBy { it.id }
    }

    LaunchedEffect(heroItems.size, sections.size, items.size) {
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
        sections.firstOrNull { it.type != "KUKUTV_GENRE_CARDS" }?.items?.take(3)?.forEach { warm(it.coverUrl, 260, 390) }
        sections.filter { it.type == "KUKUTV_GENRE_CARDS" }.forEach { sec ->
            sec.items.take(4).forEach { warm(it.backdropUrl.ifBlank { it.coverUrl }, 352, 122) }
        }
    }

    LaunchedEffect(selectedTabSlug, selectedFilterUri) {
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

        val resolvedHero = remember(heroItems, selectedFilterUri) {
            if (selectedFilterUri.isNullOrBlank()) heroItems else emptyList()
        }
        val nonEmptySections = remember(sections, selectedFilterUri) {
            if (selectedFilterUri.isNullOrBlank()) sections.filter { it.items.isNotEmpty() } else emptyList()
        }
        val gridRows = remember(items, gridColumns) {
            items.filter { it.coverUrl.isNotBlank() || it.backdropUrl.isNotBlank() }.chunked(gridColumns)
        }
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
                    item(key = "kukutv_tab_bar") {
                        LazyRow(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp),
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            items(tabs, key = { it.slug }) { tab ->
                                val isSelected = tab.slug == selectedTabSlug
                                ClayPillChip(
                                    label = tab.title,
                                    selected = isSelected,
                                    accentColor = accent,
                                    borderRadius = 6.dp,
                                    onClick = { onSelectTab(tab) },
                                    modifier = Modifier.testTag("kukutv_tab_${tab.slug}")
                                )
                            }
                        }
                    }
                }

                if (filters.isNotEmpty()) {
                    val hasHomeDefaultFilter = filters.any { it.uri.contains("/home/all", ignoreCase = true) }
                    item(key = "kukutv_filter_bar") {
                        LazyRow(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(44.dp),
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 2.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (!hasHomeDefaultFilter) {
                                item(key = "kuku_filter_all") {
                                    ClayPillChip(
                                        label = "All",
                                        selected = selectedFilterUri.isNullOrBlank(),
                                        accentColor = accent,
                                        borderRadius = 6.dp,
                                        onClick = { onSelectFilter(null) },
                                        modifier = Modifier.testTag("kukutv_filter_all")
                                    )
                                }
                            }
                            items(filters, key = { it.slug }) { filter ->
                                val isDefaultFilter = filter.uri.contains("/home/all", ignoreCase = true)
                                val isSelected = if (isDefaultFilter) {
                                    selectedFilterUri.isNullOrBlank() || selectedFilterUri == filter.uri
                                } else {
                                    selectedFilterUri == filter.uri
                                }
                                ClayPillChip(
                                    label = filter.title,
                                    selected = isSelected,
                                    accentColor = accent,
                                    borderRadius = 6.dp,
                                    onClick = {
                                        if (isDefaultFilter || isSelected) onSelectFilter(null) else onSelectFilter(filter)
                                    },
                                    modifier = Modifier.testTag("kukutv_filter_${filter.slug}")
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

                    !hasAnyContent -> {
                        item(key = "kukutv_empty_retry") {
                            ClayServerEmptyRetryCard(
                                icon = Icons.Rounded.LocalFireDepartment,
                                accentColor = accent,
                                title = "Could not load KukuTV dramas right now.",
                                onRetry = onRefresh,
                                modifier = Modifier.padding(top = 36.dp)
                            )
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
                            contentType = { _, sec ->
                                if (sec.type == "KUKUTV_GENRE_CARDS") "kukutv_genre_row" else "kukutv_section_row"
                            }
                        ) { _, section ->
                            if (section.type == "KUKUTV_GENRE_CARDS") {
                                val isLanguageRow = remember(section.id, section.title, section.detailPath) {
                                    section.title.contains("language", ignoreCase = true) ||
                                        section.detailPath.contains("language", ignoreCase = true) ||
                                        section.id.contains("language", ignoreCase = true)
                                }
                                if (section.title.isNotBlank()) {
                                    ClaySectionHeader(
                                        title = section.title,
                                        padding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                                        onViewMoreClick = null
                                    )
                                }
                                LazyRow(
                                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    itemsIndexed(
                                        items = section.items,
                                        key = { gIdx, card -> "${section.id}_${card.id}_$gIdx" },
                                        contentType = { _, _ -> "kukutv_genre_card" }
                                    ) { _, card ->
                                        val cardClick = remember(card) {
                                            { latestOnMovieClick(card, section.items, false) }
                                        }
                                        KukuTvUnknownCard(
                                            movie = card,
                                            isLanguageCard = isLanguageRow,
                                            onClick = cardClick,
                                            cardWidth = if (isLanguageRow) 172.dp else 188.dp,
                                            cardHeight = 68.dp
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

                        if (gridRows.isNotEmpty()) {
                            val gridTitle = filters.firstOrNull { it.uri == selectedFilterUri }?.title
                                ?: if (selectedTabSlug == "ranking") "Top Ranked Dramas" else "All KukuTV Dramas"
                            item(key = "kukutv_grid_header", contentType = "header") {
                                ClaySectionHeader(title = gridTitle)
                            }

                            itemsIndexed(
                                items = gridRows,
                                key = { idx, rowItems -> "kuku_grid_${idx}_${rowItems.firstOrNull()?.id.orEmpty()}" },
                                contentType = { _, _ -> "kukutv_grid_row" }
                            ) { _, rowItems ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 14.dp, vertical = 5.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    rowItems.forEach { movie ->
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
                                    repeat((gridColumns - rowItems.size).coerceAtLeast(0)) {
                                        Spacer(modifier = Modifier.weight(1f))
                                    }
                                }
                            }
                        }

                        item(key = "kukutv_load_more") {
                            ClayGridLoadMoreFooter(
                                isLoadingMore = isLoadingMore,
                                hasMore = hasMore,
                                accentColor = accent,
                                onLoadMore = onLoadMore
                            )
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
private fun KukuTvUnknownCard(
    movie: MovieItem,
    isLanguageCard: Boolean,
    onClick: () -> Unit,
    cardWidth: Dp = 188.dp,
    cardHeight: Dp = 68.dp,
    modifier: Modifier = Modifier
) {
    val clay = ClayTheme.colors
    val appContext = LocalContext.current.applicationContext
    val imageUrl = movie.backdropUrl.ifBlank { movie.coverUrl }.trim()
    val cardLabel = movie.genre.ifBlank { movie.description }.trim()
    val shape = remember { RoundedCornerShape(10.dp) }

    val imageRequest = remember(imageUrl, appContext) {
        ImageRequest.Builder(appContext)
            .data(imageUrl)
            .size(376, 136)
            .scale(Scale.FILL)
            .precision(Precision.INEXACT)
            .allowRgb565(true)
            .allowHardware(true)
            .crossfade(false)
            .build()
    }
    val painter = rememberAsyncImagePainter(
        model = imageRequest,
        contentScale = ContentScale.FillBounds
    )
    val leftScrim = remember(isLanguageCard) {
        if (isLanguageCard) {
            Brush.horizontalGradient(
                0f to Color.Black.copy(alpha = 0.16f),
                0.55f to Color.Transparent
            )
        } else {
            Brush.horizontalGradient(
                0f to Color.Black.copy(alpha = 0.50f),
                0.65f to Color.Black.copy(alpha = 0.12f),
                1f to Color.Transparent
            )
        }
    }

    Box(
        modifier = modifier
            .width(cardWidth)
            .height(cardHeight)
            .clip(shape)
            .background(if (painter.state !is AsyncImagePainter.State.Success) clay.surfaceElevated else Color.Transparent)
            .clickable(
                interactionSource = null,
                indication = null,
                role = Role.Button,
                onClick = onClick
            )
            .testTag("kukutv_unknown_card_${movie.id}")
    ) {
        if (imageUrl.isNotBlank()) {
            Image(
                painter = painter,
                contentDescription = cardLabel.ifBlank { "Category" },
                contentScale = ContentScale.FillBounds,
                modifier = Modifier.fillMaxSize()
            )
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(leftScrim)
        )

        if (cardLabel.isNotBlank()) {
            Text(
                text = cardLabel,
                style = TextStyle(
                    fontFamily = NunitoFontFamily,
                    color = Color.White,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    shadow = Shadow(
                        color = Color.Black.copy(alpha = 0.45f),
                        offset = Offset(0f, 1.5f),
                        blurRadius = 4f
                    )
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(
                        start = 12.dp,
                        bottom = 11.dp,
                        end = if (isLanguageCard) 54.dp else 14.dp
                    )
            )
        }
    }
}
