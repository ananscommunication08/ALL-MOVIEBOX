package com.example.ui.home

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import com.example.data.model.MobileFilterChip
import com.example.data.model.MovieItem
import com.example.data.model.RankingCategoryTab
import com.example.data.model.StaffProfileInfo
import com.example.ui.home.components.RankedListPage
import com.example.ui.home.components.RankedNoMoreContentFooter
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

    RankedListPage(
        title = title.ifBlank { "Rankings" },
        items = items,
        isLoading = isLoading,
        isLoadingMore = isLoadingMore,
        hasMore = hasMore,
        onMovieClick = onMovieClick,
        onLoadMore = onLoadMore,
        onBackClick = onBackClick,
        categories = categories,
        selectedCategoryType = selectedCategoryType,
        onSelectCategory = onSelectCategory,
        backButtonTestTag = "ranking_back_button",
        emptyTitle = "No ranking titles available right now.",
        onRetry = { onSelectCategory(selectedCategoryType) },
        modifier = modifier
    )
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

    RankedListPage(
        title = title.ifBlank { "Category" },
        items = items,
        isLoading = isLoading,
        isLoadingMore = isLoadingMore,
        hasMore = hasMore,
        onMovieClick = onMovieClick,
        onLoadMore = onLoadMore,
        onBackClick = onBackClick,
        backButtonTestTag = "category_back_button",
        emptyTitle = "No titles available in this category.",
        onRetry = onLoadMore,
        modifier = modifier
    )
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
                                contentScale = ContentScale.FillBounds,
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
                radius = 4.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(0.62f)
            )
        }
    }
}

@Composable
fun MobileFilterScreen(
    title: String,
    filterChips: List<MobileFilterChip>,
    selectedChipId: String,
    items: List<MovieItem>,
    isLoading: Boolean,
    isLoadingMore: Boolean,
    hasMore: Boolean,
    onSelectChip: (MobileFilterChip) -> Unit,
    onMovieClick: (MovieItem, List<MovieItem>, Boolean) -> Unit,
    onLoadMore: () -> Unit,
    onRetry: () -> Unit,
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler { onBackClick() }

    val clay = ClayTheme.colors
    val gridState = rememberLazyGridState()
    val chipShape = RoundedCornerShape(4.dp)

    LaunchedEffect(gridState, hasMore, isLoading, isLoadingMore) {
        snapshotFlow {
            val info = gridState.layoutInfo
            val total = info.totalItemsCount
            val lastVisible = info.visibleItemsInfo.lastOrNull()?.index ?: 0
            total > 0 && lastVisible >= total - 6
        }
            .distinctUntilChanged()
            .collect { nearBottom ->
                if (nearBottom && hasMore && !isLoading && !isLoadingMore) {
                    onLoadMore()
                }
            }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        Color(0xFF1A1F28),
                        Color(0xFF0C0E12),
                        Color(0xFF0C0E12)
                    )
                )
            )
            .statusBarsPadding()
            .testTag("mobile_filter_screen")
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Top bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onBackClick,
                    modifier = Modifier.testTag("filter_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Back",
                        tint = Color.White,
                        modifier = Modifier.size(22.dp)
                    )
                }
                Text(
                    text = title.ifBlank { "Filter" },
                    color = Color.White,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Box(
                    modifier = Modifier
                        .size(48.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Tune,
                        contentDescription = "Filter",
                        tint = ClayPalette.BrandEmerald,
                        modifier = Modifier.size(19.dp)
                    )
                }
            }

            // Sibling filter chips row
            if (filterChips.isNotEmpty()) {
                LazyRow(
                    modifier = Modifier.fillMaxWidth(),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 2.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    items(
                        items = filterChips,
                        key = { "fchip_${it.id}_${it.title}" }
                    ) { chip ->
                        val isSelected = chip.id == selectedChipId ||
                            (selectedChipId.isBlank() && chip.title.equals(title, ignoreCase = true))
                        Box(
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .clip(chipShape)
                                .clickable(onClick = { onSelectChip(chip) })
                                .testTag("filter_page_chip_${chip.id}"),
                            contentAlignment = Alignment.Center
                        ) {
                            Box(
                                modifier = Modifier
                                    .clip(chipShape)
                                    .background(
                                        if (isSelected) ClayPalette.BrandChipActive
                                        else Color.Transparent
                                    )
                                    .border(
                                        width = 1.dp,
                                        color = if (isSelected) ClayPalette.BrandEmerald.copy(alpha = 0.65f)
                                        else Color.White.copy(alpha = 0.14f),
                                        shape = chipShape
                                    )
                                    .padding(horizontal = 12.dp, vertical = 6.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = chip.title.ifBlank { "All" },
                                    color = if (isSelected) Color.White else clay.textSecondary,
                                    fontSize = 12.5.sp,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }

            // Content area
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            ) {
                val columns = when {
                    maxWidth >= 820.dp -> 5
                    maxWidth >= 560.dp -> 4
                    else -> 3
                }

                when {
                    isLoading && items.isEmpty() -> {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator(
                                color = ClayPalette.BrandEmerald,
                                strokeWidth = 2.5.dp,
                                modifier = Modifier.size(30.dp)
                            )
                        }
                    }

                    !isLoading && items.isEmpty() -> {
                        ClayServerEmptyRetryCard(
                            icon = Icons.Rounded.MovieFilter,
                            accentColor = ClayPalette.BrandEmerald,
                            title = "No titles found for this filter.",
                            subtitle = "Try another filter option or tap retry.",
                            onRetry = onRetry,
                            modifier = Modifier
                                .align(Alignment.Center)
                                .padding(horizontal = 24.dp)
                        )
                    }

                    else -> {
                        LazyVerticalGrid(
                            state = gridState,
                            columns = GridCells.Fixed(columns),
                            contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 0.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier
                                .fillMaxSize()
                                .navigationBarsPadding()
                        ) {
                            itemsIndexed(
                                items = items,
                                key = { idx, movie -> "filter_${movie.id.ifBlank { movie.title }}_$idx" },
                                contentType = { _, _ -> "filter_card" }
                            ) { _, movie ->
                                ClayPortraitMovieCard(
                                    movie = movie,
                                    useFixedDimension = false,
                                    onClick = { onMovieClick(movie, items, movie.subjectType == 7) }
                                )
                            }

                            if (isLoadingMore) {
                                item(span = { GridItemSpan(maxLineSpan) }) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 14.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        CircularProgressIndicator(
                                            color = ClayPalette.BrandEmerald,
                                            strokeWidth = 2.2.dp,
                                            modifier = Modifier.size(24.dp)
                                        )
                                    }
                                }
                            } else if (!hasMore) {
                                item(span = { GridItemSpan(maxLineSpan) }) {
                                    RankedNoMoreContentFooter()
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

