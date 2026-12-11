package com.example.ui.home.components

import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.painter.ColorPainter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.Coil
import coil.compose.AsyncImage
import coil.request.ImageRequest
import coil.size.Precision
import coil.size.Scale
import com.example.data.api.StoryTvLanguage
import com.example.data.api.StoryTvMixedEntry
import com.example.data.model.CategorySection
import com.example.data.model.MovieItem
import com.example.ui.theme.DarkBackground
import com.example.ui.theme.DarkSurface
import com.example.ui.theme.MovieBoxRed
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlin.math.absoluteValue

private sealed class StoryTvGridRowItem {
    data class GridRow(val movies: List<MovieItem>) : StoryTvGridRowItem()
    data class InlineRow(val section: CategorySection) : StoryTvGridRowItem()
}

/**
 * Server 4: Story TV Server Screen (MovieBox-style Hero + Horizontal Rows + Mixed Grid)
 * Primary API: https://storytv.ixadrama.in (struct -> F1 hero, rows with View More, AD2 mixed grid)
 * Fallback API: https://elitemods-tv.onrender.com (explore shows grid)
 */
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
    modifier: Modifier = Modifier
) {
    val listState = rememberLazyListState()
    val context = LocalContext.current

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

    // Coil RAM image prewarming for Hero + top rows + initial grid
    LaunchedEffect(heroItems.size, sections.size, trendingEntries.size) {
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
        heroItems.take(5).forEach { warm(it.coverUrl, 400, 480) }
        sections.take(4).forEach { sec ->
            sec.items.take(8).forEach { warm(it.coverUrl, 260, 390) }
        }
        trendingEntries.take(12).forEach { entry ->
            when (entry) {
                is StoryTvMixedEntry.SingleShow -> warm(entry.movie.coverUrl, 260, 390)
                is StoryTvMixedEntry.CollectionRow -> entry.items.take(8).forEach { warm(it.coverUrl, 260, 390) }
            }
        }
    }

    // Reset scroll when language changes
    LaunchedEffect(selectedLanguage?.langId) {
        listState.scrollToItem(0)
    }

    // Infinite auto-pagination for Trending / All Dramas grid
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
            .background(DarkBackground)
    ) {
        val gridColumns = if (maxWidth >= 600.dp) 5 else 3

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

        Column(modifier = Modifier.fillMaxSize()) {
            // 1. Language Selector Bar (crisp MovieBox-style low radius tabs)
            if (languages.isNotEmpty()) {
                LazyRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(DarkBackground)
                        .padding(top = 4.dp, bottom = 8.dp),
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    item(key = "storytv_lang_icon") {
                        Icon(
                            imageVector = Icons.Default.Translate,
                            contentDescription = "Languages",
                            tint = Color(0xFFA1A1AA),
                            modifier = Modifier.size(16.dp)
                        )
                    }
                    items(languages, key = { it.langId }) { lang ->
                        val isSelected = selectedLanguage?.langId == lang.langId
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = if (isSelected) MovieBoxRed else Color(0xFF1A1C23),
                            border = if (isSelected) null else BorderStroke(1.dp, Color.White.copy(alpha = 0.08f)),
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .clickable { onSelectLanguage(lang) }
                                .testTag("storytv_lang_${lang.langId}")
                        ) {
                            Text(
                                text = lang.title,
                                color = if (isSelected) Color.White else Color(0xFFB4B6C2),
                                fontSize = 12.5.sp,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                modifier = Modifier.padding(horizontal = 13.dp, vertical = 7.dp)
                            )
                        }
                    }
                }
            }

            // 2. Main Story TV Feed
            when {
                isLoading && heroItems.isEmpty() && sections.isEmpty() && gridRows.isEmpty() -> {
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
                                text = "Loading Story TV...",
                                color = Color(0xFFA1A1AA),
                                fontSize = 14.sp
                            )
                        }
                    }
                }

                heroItems.isEmpty() && sections.isEmpty() && gridRows.isEmpty() -> {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "No dramas found",
                            color = Color(0xFFA1A1AA),
                            fontSize = 14.sp
                        )
                    }
                }

                else -> {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxSize()
                    ) {
                        // A. Hero Slide Carousel (F1)
                        val resolvedHero = heroItems.ifEmpty { fullPlaylist.take(7) }
                        if (resolvedHero.isNotEmpty()) {
                            item(key = "storytv_hero", contentType = "hero") {
                                StoryTvHeroCarousel(
                                    items = resolvedHero,
                                    onItemClick = { clicked ->
                                        onMovieClick(clicked, fullPlaylist, true)
                                    }
                                )
                            }
                        }

                        // B. Horizontal Category Rows from homepage/struct
                        itemsIndexed(
                            items = sections,
                            key = { idx, sec -> "${sec.id}_$idx" },
                            contentType = { _, _ -> "storytv_section_row" }
                        ) { _, section ->
                            MovieRow(
                                section = section,
                                isLandscape = false,
                                compactCards = false,
                                onMovieClick = { movie ->
                                    onMovieClick(movie, section.items, true)
                                },
                                onViewMoreClick = if (section.hasViewMoreDestination) {
                                    { clickedSection -> onViewMoreClick(clickedSection) }
                                } else {
                                    null
                                }
                            )
                        }

                        // C. All Dramas / Trending Mixed Grid Header + Rows
                        if (gridRows.isNotEmpty()) {
                            item(key = "storytv_all_dramas_header", contentType = "header") {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .width(4.dp)
                                            .height(18.dp)
                                            .clip(RoundedCornerShape(2.dp))
                                            .background(MovieBoxRed)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = "All Dramas",
                                        color = Color.White,
                                        fontSize = 16.5.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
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
                                                .padding(horizontal = 14.dp, vertical = 6.dp),
                                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                                        ) {
                                            row.movies.forEach { movie ->
                                                Box(modifier = Modifier.weight(1f)) {
                                                    MovieCard(
                                                        movie = movie,
                                                        onClick = { onMovieClick(movie, fullPlaylist, true) },
                                                        useFixedDimension = false,
                                                        forceShortsTag = false
                                                    )
                                                }
                                            }
                                            repeat((gridColumns - row.movies.size).coerceAtLeast(0)) {
                                                Spacer(modifier = Modifier.weight(1f))
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        if (isLoadingMore) {
                            item(key = "storytv_loading_more") {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 20.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    CircularProgressIndicator(
                                        color = MovieBoxRed,
                                        modifier = Modifier.size(28.dp),
                                        strokeWidth = 2.5.dp
                                    )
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
    }
}

@Composable
fun StoryTvHeroCarousel(
    items: List<MovieItem>,
    onItemClick: (MovieItem) -> Unit,
    modifier: Modifier = Modifier
) {
    if (items.isEmpty()) return

    val virtualCount = if (items.size > 1) items.size * 200 else 1
    val startPage = if (items.size > 1) items.size * 100 else 0
    val pagerState = rememberPagerState(initialPage = startPage, pageCount = { virtualCount })

    LaunchedEffect(items.size) {
        if (items.size <= 1) return@LaunchedEffect
        while (true) {
            delay(5000L)
            while (pagerState.isScrollInProgress) {
                delay(600L)
            }
            try {
                pagerState.animateScrollToPage(
                    page = pagerState.currentPage + 1,
                    animationSpec = tween(durationMillis = 520)
                )
            } catch (_: Exception) {}
        }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = 6.dp, bottom = 10.dp)
            .testTag("storytv_hero_carousel"),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        HorizontalPager(
            state = pagerState,
            contentPadding = PaddingValues(horizontal = 82.dp),
            pageSpacing = 12.dp,
            modifier = Modifier.fillMaxWidth()
        ) { page ->
            val idx = page % items.size
            val movie = items[idx]
            val pageOffset = ((pagerState.currentPage - page) + pagerState.currentPageOffsetFraction).absoluteValue
            val scale = (1f - (pageOffset.coerceIn(0f, 1f) * 0.10f))
            val alpha = (1f - (pageOffset.coerceIn(0f, 1f) * 0.22f))

            val context = LocalContext.current
            val imageUrl = movie.coverUrl.ifBlank { movie.backdropUrl }
            val imageRequest = remember(imageUrl, context) {
                ImageRequest.Builder(context)
                    .data(imageUrl)
                    .size(400, 480)
                    .scale(Scale.FILL)
                    .precision(Precision.INEXACT)
                    .allowRgb565(true)
                    .allowHardware(true)
                    .crossfade(false)
                    .build()
            }
            val placeholderPainter = remember { ColorPainter(DarkSurface) }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(5f / 6f)
                    .graphicsLayer {
                        scaleX = scale
                        scaleY = scale
                        this.alpha = alpha
                    }
                    .clip(RoundedCornerShape(16.dp))
                    .background(DarkSurface)
                    .clickable { onItemClick(movie) }
            ) {
                AsyncImage(
                    model = imageRequest,
                    contentDescription = movie.title,
                    contentScale = ContentScale.FillBounds,
                    placeholder = placeholderPainter,
                    error = placeholderPainter,
                    modifier = Modifier.fillMaxSize()
                )

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.BottomCenter)
                        .background(
                            Brush.verticalGradient(
                                listOf(Color.Transparent, Color.Black.copy(alpha = 0.85f))
                            )
                        )
                        .padding(horizontal = 12.dp, vertical = 10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            if (movie.title.isNotBlank()) {
                                Text(
                                    text = movie.title,
                                    color = Color.White,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            if (movie.genre.isNotBlank()) {
                                Text(
                                    text = movie.genre,
                                    color = Color(0xFFD4D4D8),
                                    fontSize = 11.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Surface(
                            shape = CircleShape,
                            color = MovieBoxRed,
                            modifier = Modifier.size(32.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Default.PlayArrow,
                                    contentDescription = "Watch Now",
                                    tint = Color.White,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
