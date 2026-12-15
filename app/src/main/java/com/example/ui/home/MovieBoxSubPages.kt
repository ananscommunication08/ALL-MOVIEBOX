package com.example.ui.home

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.MovieFilter
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.ColorPainter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import coil.size.Precision
import coil.size.Scale
import com.example.data.model.MovieItem
import com.example.data.model.RankingCategoryTab
import com.example.data.model.StaffProfileInfo
import com.example.ui.theme.ClayContainer
import com.example.ui.theme.ClayGridLoadMoreFooter
import com.example.ui.theme.ClayIconButton
import com.example.ui.theme.ClayPalette
import com.example.ui.theme.ClayPillChip
import com.example.ui.theme.ClayPortraitMovieCard
import com.example.ui.theme.ClayServerEmptyRetryCard
import com.example.ui.theme.ClayShimmerBox
import com.example.ui.theme.ClayTheme
import kotlinx.coroutines.flow.distinctUntilChanged

@Composable
fun MobileRankingScreen(
    title: String,
    categories: List<RankingCategoryTab>,
    selectedCategoryType: String,
    items: List<MovieItem>,
    isLoading: Boolean,
    isLoadingMore: Boolean,
    hasMore: Boolean,
    onSelectCategory: (String) -> Unit,
    onMovieClick: (MovieItem, List<MovieItem>, Boolean) -> Unit,
    onLoadMore: () -> Unit,
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler { onBackClick() }

    val clay = ClayTheme.colors
    val gridState = rememberLazyGridState()
    LaunchedEffect(selectedCategoryType) {
        gridState.scrollToItem(0)
    }

    LaunchedEffect(gridState, hasMore, isLoading, isLoadingMore) {
        snapshotFlow {
            val info = gridState.layoutInfo
            val total = info.totalItemsCount
            val lastVisible = info.visibleItemsInfo.lastOrNull()?.index ?: 0
            total > 0 && lastVisible >= total - 4
        }
            .distinctUntilChanged()
            .collect { nearBottom ->
                if (nearBottom && hasMore && !isLoading && !isLoadingMore) {
                    onLoadMore()
                }
            }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(clay.canvas)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        SubPageTopBar(
            title = title.ifBlank { "Rankings" },
            accentColor = ClayPalette.MovieBoxRed,
            onBackClick = onBackClick,
            testTag = "ranking_back_button"
        )

        if (categories.isNotEmpty()) {
            LazyRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp),
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(categories, key = { "${it.type}_${it.name}" }) { cat ->
                    val isSelected = cat.type == selectedCategoryType
                    ClayPillChip(
                        label = cat.name,
                        selected = isSelected,
                        accentColor = ClayPalette.MovieBoxRed,
                        borderRadius = 10.dp,
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                        onClick = { onSelectCategory(cat.type) },
                        modifier = Modifier.testTag("ranking_cat_${cat.type}")
                    )
                }
            }
        }

        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val columns = when {
                maxWidth >= 820.dp -> 5
                maxWidth >= 560.dp -> 4
                else -> 3
            }

            if (isLoading && items.isEmpty()) {
                SubPageSkeletonGrid(columns = columns)
            } else if (items.isEmpty()) {
                ClayServerEmptyRetryCard(
                    icon = Icons.Rounded.MovieFilter,
                    accentColor = ClayPalette.MovieBoxRed,
                    title = "No ranking titles available right now.",
                    onRetry = { onSelectCategory(selectedCategoryType) }
                )
            } else {
                LazyVerticalGrid(
                    state = gridState,
                    columns = GridCells.Fixed(columns),
                    contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 8.dp, bottom = 36.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    itemsIndexed(
                        items = items,
                        key = { idx, movie -> "rank_${movie.id.ifBlank { movie.title }}_$idx" }
                    ) { _, movie ->
                        ClayPortraitMovieCard(
                            movie = movie,
                            useFixedDimension = false,
                            onClick = {
                                onMovieClick(movie, items, movie.subjectType == 7)
                            }
                        )
                    }

                    if (isLoadingMore || hasMore) {
                        item(span = { GridItemSpan(maxLineSpan) }) {
                            ClayGridLoadMoreFooter(
                                isLoadingMore = isLoadingMore,
                                hasMore = hasMore,
                                onLoadMore = onLoadMore
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun MobileCategoryScreen(
    title: String,
    @Suppress("UNUSED_PARAMETER") description: String,
    items: List<MovieItem>,
    isLoading: Boolean,
    isLoadingMore: Boolean,
    hasMore: Boolean,
    onMovieClick: (MovieItem, List<MovieItem>, Boolean) -> Unit,
    onLoadMore: () -> Unit,
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler { onBackClick() }

    val clay = ClayTheme.colors
    val gridState = rememberLazyGridState()

    LaunchedEffect(gridState, hasMore, isLoading, isLoadingMore) {
        snapshotFlow {
            val info = gridState.layoutInfo
            val total = info.totalItemsCount
            val lastVisible = info.visibleItemsInfo.lastOrNull()?.index ?: 0
            total > 0 && lastVisible >= total - 4
        }
            .distinctUntilChanged()
            .collect { nearBottom ->
                if (nearBottom && hasMore && !isLoading && !isLoadingMore) {
                    onLoadMore()
                }
            }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(clay.canvas)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        SubPageTopBar(
            title = title.ifBlank { "Category" },
            accentColor = ClayPalette.MovieBoxRed,
            onBackClick = onBackClick,
            testTag = "category_back_button"
        )

        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val columns = when {
                maxWidth >= 820.dp -> 5
                maxWidth >= 560.dp -> 4
                else -> 3
            }

            if (isLoading && items.isEmpty()) {
                SubPageSkeletonGrid(columns = columns)
            } else if (items.isEmpty()) {
                ClayServerEmptyRetryCard(
                    icon = Icons.Rounded.MovieFilter,
                    accentColor = ClayPalette.MovieBoxRed,
                    title = "No titles available in this category.",
                    onRetry = onLoadMore
                )
            } else {
                LazyVerticalGrid(
                    state = gridState,
                    columns = GridCells.Fixed(columns),
                    contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 8.dp, bottom = 36.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    itemsIndexed(
                        items = items,
                        key = { idx, movie -> "cat_${movie.id.ifBlank { movie.title }}_$idx" }
                    ) { _, movie ->
                        val isShort = movie.subjectType == 7
                        ClayPortraitMovieCard(
                            movie = movie,
                            useFixedDimension = false,
                            onClick = { onMovieClick(movie, items, isShort) }
                        )
                    }

                    if (isLoadingMore || hasMore) {
                        item(span = { GridItemSpan(maxLineSpan) }) {
                            ClayGridLoadMoreFooter(
                                isLoadingMore = isLoadingMore,
                                hasMore = hasMore,
                                onLoadMore = onLoadMore
                            )
                        }
                    }
                }
            }
        }
    }
}

internal fun formatFilmographyTitle(totalCount: Int): String {
    return if (totalCount > 0) "Filmography ($totalCount)" else "Filmography"
}

@Composable
fun StarProfileScreen(
    staffInfo: StaffProfileInfo?,
    items: List<MovieItem>,
    totalCount: Int,
    isLoading: Boolean,
    isLoadingMore: Boolean,
    hasMore: Boolean,
    onMovieClick: (MovieItem, List<MovieItem>, Boolean) -> Unit,
    onLoadMore: () -> Unit,
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler { onBackClick() }

    val clay = ClayTheme.colors
    val gridState = rememberLazyGridState()
    var bioExpanded by remember { mutableStateOf(false) }
    val context = LocalContext.current

    val resolvedName = staffInfo?.name?.ifBlank { "Artist" } ?: "Artist"
    val roleText = remember(staffInfo?.staffTypes) {
        staffInfo?.staffTypes
            .orEmpty()
            .filter { it.isNotBlank() }
            .joinToString(" • ")
    }
    val filmographyHeader = remember(totalCount) { formatFilmographyTitle(totalCount) }
    val avatarUrl = staffInfo?.avatarUrl.orEmpty()
    val heroImageRequest = remember(avatarUrl, context) {
        if (avatarUrl.isBlank()) {
            null
        } else {
            ImageRequest.Builder(context)
                .data(avatarUrl)
                .size(800, 1080)
                .scale(Scale.FILL)
                .precision(Precision.INEXACT)
                .allowRgb565(true)
                .allowHardware(true)
                .crossfade(false)
                .build()
        }
    }
    val heroPlaceholderPainter = remember { ColorPainter(Color(0xFF1D1827)) }

    LaunchedEffect(gridState, hasMore, isLoading, isLoadingMore) {
        snapshotFlow {
            val info = gridState.layoutInfo
            val total = info.totalItemsCount
            val lastVisible = info.visibleItemsInfo.lastOrNull()?.index ?: 0
            total > 0 && lastVisible >= total - 7
        }
            .distinctUntilChanged()
            .collect { nearBottom ->
                if (nearBottom && hasMore && !isLoading && !isLoadingMore) {
                    onLoadMore()
                }
            }
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(clay.canvas)
            .statusBarsPadding()
    ) {
        val columns = when {
            maxWidth >= 820.dp -> 5
            maxWidth >= 560.dp -> 4
            else -> 3
        }

        LazyVerticalGrid(
            state = gridState,
            columns = GridCells.Fixed(columns),
            contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 0.dp, bottom = 32.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier
                .fillMaxSize()
                .navigationBarsPadding()
        ) {
            // Full-bleed edge-to-edge tall hero portrait + rounded-top clay sheet overlap
            item(span = { GridItemSpan(maxLineSpan) }, contentType = "star_hero") {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .layout { measurable, constraints ->
                            val sidePad = 14.dp.roundToPx()
                            val fullWidth = constraints.maxWidth + sidePad * 2
                            val placeable = measurable.measure(
                                constraints.copy(minWidth = fullWidth, maxWidth = fullWidth)
                            )
                            layout(constraints.maxWidth, placeable.height) {
                                placeable.place(-sidePad, 0)
                            }
                        }
                        .testTag("star_profile_hero")
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(480.dp)
                            .background(
                                Brush.verticalGradient(
                                    colors = listOf(Color(0xFF282032), Color(0xFF15131D))
                                )
                            )
                    ) {
                        if (heroImageRequest != null) {
                            AsyncImage(
                                model = heroImageRequest,
                                contentDescription = resolvedName,
                                placeholder = heroPlaceholderPainter,
                                error = heroPlaceholderPainter,
                                contentScale = ContentScale.Crop,
                                alignment = Alignment.TopCenter,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.fillMaxSize()
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Person,
                                    contentDescription = resolvedName,
                                    tint = Color(0xFF71717A),
                                    modifier = Modifier.size(96.dp)
                                )
                            }
                        }

                        // Soft top contrast scrim under system status bar
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(84.dp)
                                .align(Alignment.TopCenter)
                                .background(
                                    Brush.verticalGradient(
                                        colors = listOf(
                                            Color.Black.copy(alpha = 0.36f),
                                            Color.Transparent
                                        )
                                    )
                                )
                        )

                        // Bottom dark gradient scrim behind name & role
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(210.dp)
                                .align(Alignment.BottomCenter)
                                .background(
                                    Brush.verticalGradient(
                                        colors = listOf(
                                            Color.Transparent,
                                            Color.Black.copy(alpha = 0.56f),
                                            Color.Black.copy(alpha = 0.90f)
                                        )
                                    )
                                )
                        )

                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .align(Alignment.BottomStart)
                                .padding(start = 18.dp, end = 18.dp, bottom = 34.dp)
                        ) {
                            Text(
                                text = resolvedName,
                                color = Color.White,
                                fontSize = 24.sp,
                                lineHeight = 29.sp,
                                fontWeight = FontWeight.ExtraBold,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.testTag("star_profile_name")
                            )
                            if (roleText.isNotEmpty()) {
                                Spacer(modifier = Modifier.height(3.dp))
                                Text(
                                    text = roleText,
                                    color = Color.White.copy(alpha = 0.78f),
                                    fontSize = 13.5.sp,
                                    fontWeight = FontWeight.Normal,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }

                    // Rounded-top clay sheet overlapping bottom 20.dp of the hero photo
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 460.dp)
                            .clip(RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp))
                            .background(clay.canvas)
                            .padding(start = 16.dp, end = 16.dp, top = 18.dp, bottom = 4.dp)
                    ) {
                        Text(
                            text = filmographyHeader,
                            color = clay.textPrimary,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.ExtraBold,
                            modifier = Modifier.testTag("star_profile_filmography_title")
                        )

                        if (!staffInfo?.description.isNullOrBlank()) {
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = staffInfo?.description.orEmpty(),
                                color = clay.textSecondary,
                                fontSize = 13.sp,
                                lineHeight = 18.sp,
                                maxLines = if (bioExpanded) Int.MAX_VALUE else 3,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.clickable { bioExpanded = !bioExpanded }
                            )
                        }
                    }
                }
            }

            if (isLoading && items.isEmpty()) {
                items(9, contentType = { "star_skeleton" }) {
                    ClayShimmerBox(
                        radius = 12.dp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(0.56f)
                    )
                }
            } else if (items.isEmpty()) {
                item(span = { GridItemSpan(maxLineSpan) }, contentType = "star_empty") {
                    ClayServerEmptyRetryCard(
                        icon = Icons.Rounded.MovieFilter,
                        accentColor = ClayPalette.MovieBoxRed,
                        title = "No titles found for $resolvedName.",
                        onRetry = onLoadMore
                    )
                }
            } else {
                itemsIndexed(
                    items = items,
                    key = { idx, movie -> "star_${movie.id.ifBlank { movie.title }}_$idx" },
                    contentType = { _, _ -> "star_poster" }
                ) { _, movie ->
                    ClayPortraitMovieCard(
                        movie = movie,
                        useFixedDimension = false,
                        onClick = { onMovieClick(movie, items, movie.subjectType == 7) }
                    )
                }
            }

            if (isLoadingMore || hasMore) {
                item(span = { GridItemSpan(maxLineSpan) }, contentType = "star_bottom_loader") {
                    ClayGridLoadMoreFooter(
                        isLoadingMore = isLoadingMore,
                        hasMore = hasMore,
                        onLoadMore = onLoadMore
                    )
                }
            }
        }
    }
}

@Composable
private fun SubPageTopBar(
    title: String,
    accentColor: Color,
    onBackClick: () -> Unit,
    testTag: String
) {
    val clay = ClayTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 12.dp, top = 10.dp, end = 16.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        ClayIconButton(
            icon = Icons.AutoMirrored.Rounded.ArrowBack,
            contentDescription = "Back",
            onClick = onBackClick,
            modifier = Modifier.testTag(testTag)
        )
        Spacer(modifier = Modifier.width(8.dp))
        ClayContainer(
            modifier = Modifier.weight(1f),
            radius = 18.dp,
            depth = 0.78f,
            color = clay.surfaceElevated,
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .width(5.dp)
                        .height(18.dp)
                        .clip(RoundedCornerShape(99.dp))
                        .background(accentColor)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = title,
                    color = clay.textPrimary,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = (-0.2).sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun SubPageSkeletonGrid(columns: Int) {
    LazyVerticalGrid(
        columns = GridCells.Fixed(columns),
        userScrollEnabled = false,
        contentPadding = PaddingValues(16.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        items(12) {
            ClayShimmerBox(
                radius = 12.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(0.62f)
            )
        }
    }
}
