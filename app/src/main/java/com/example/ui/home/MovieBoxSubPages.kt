package com.example.ui.home

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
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
import com.example.ui.home.components.MovieCard
import com.example.ui.theme.DarkBackground
import com.example.ui.theme.DarkSurfaceVariant
import com.example.ui.theme.MovieBoxRed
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
            .background(DarkBackground)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        SubPageTopBar(
            title = title.ifBlank { "Rankings" },
            onBackClick = onBackClick,
            testTag = "ranking_back_button"
        )

        if (categories.isNotEmpty()) {
            LazyRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 6.dp),
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(categories, key = { "${it.type}_${it.name}" }) { cat ->
                    val isSelected = cat.type == selectedCategoryType
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = if (isSelected) MovieBoxRed else DarkSurfaceVariant,
                        border = if (isSelected) null else BorderStroke(1.dp, Color.White.copy(alpha = 0.08f)),
                        modifier = Modifier
                            .clip(RoundedCornerShape(16.dp))
                            .clickable { onSelectCategory(cat.type) }
                            .testTag("ranking_cat_${cat.type}")
                    ) {
                        Text(
                            text = cat.name,
                            color = if (isSelected) Color.White else Color(0xFFB4B6C2),
                            fontSize = 13.sp,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp)
                        )
                    }
                }
            }
        }

        if (isLoading && items.isEmpty()) {
            SubPageLoadingState("Loading rankings...")
        } else if (items.isEmpty()) {
            SubPageEmptyState("No ranking titles found.")
        } else {
            LazyVerticalGrid(
                state = gridState,
                columns = GridCells.Fixed(3),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 92.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                itemsIndexed(
                    items = items,
                    key = { idx, movie -> "rank_${movie.id.ifBlank { movie.title }}_$idx" }
                ) { _, movie ->
                    MovieCard(
                        movie = movie,
                        useFixedDimension = false,
                        onClick = {
                            onMovieClick(movie, items, movie.subjectType == 7)
                        }
                    )
                }

                if (isLoadingMore) {
                    item(span = { GridItemSpan(3) }) {
                        SubPageBottomLoader()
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
            .background(DarkBackground)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        SubPageTopBar(
            title = title.ifBlank { "Category" },
            onBackClick = onBackClick,
            testTag = "category_back_button"
        )

        if (isLoading && items.isEmpty()) {
            SubPageLoadingState("Loading titles...")
        } else if (items.isEmpty()) {
            SubPageEmptyState("No titles found in this category.")
        } else {
            LazyVerticalGrid(
                state = gridState,
                columns = GridCells.Fixed(3),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 92.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                itemsIndexed(
                    items = items,
                    key = { idx, movie -> "cat_${movie.id.ifBlank { movie.title }}_$idx" }
                ) { _, movie ->
                    val isShort = movie.subjectType == 7
                    if (isShort) {
                        ShortsGemCard(
                            movie = movie,
                            onClick = { onMovieClick(movie, items, true) }
                        )
                    } else {
                        MovieCard(
                            movie = movie,
                            useFixedDimension = false,
                            onClick = { onMovieClick(movie, items, false) }
                        )
                    }
                }

                if (isLoadingMore) {
                    item(span = { GridItemSpan(3) }) {
                        SubPageBottomLoader()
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

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(DarkBackground)
            .statusBarsPadding()
    ) {
        LazyVerticalGrid(
            state = gridState,
            columns = GridCells.Fixed(3),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 0.dp, bottom = 92.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier
                .fillMaxSize()
                .navigationBarsPadding()
        ) {
            // Full-bleed edge-to-edge tall hero portrait + rounded-top sheet overlap
            item(span = { GridItemSpan(3) }, contentType = "star_hero") {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .layout { measurable, constraints ->
                            val sidePad = 16.dp.roundToPx()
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
                    // Tall edge-to-edge hero portrait (+33% taller: 520.dp)
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(520.dp)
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
                                    imageVector = Icons.Default.Person,
                                    contentDescription = resolvedName,
                                    tint = Color(0xFF71717A),
                                    modifier = Modifier.size(96.dp)
                                )
                            }
                        }

                        // Soft top gradient scrim under system status icons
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
                                            Color.Black.copy(alpha = 0.54f),
                                            Color.Black.copy(alpha = 0.90f)
                                        )
                                    )
                                )
                        )

                        // Actor Name & Role Subtitle overlaid cleanly above rounded sheet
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
                                fontWeight = FontWeight.Bold,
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

                    // Rounded-top sheet overlapping the bottom 20.dp of the hero photo
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 500.dp)
                            .clip(RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp))
                            .background(DarkBackground)
                            .padding(start = 16.dp, end = 16.dp, top = 18.dp, bottom = 2.dp)
                    ) {
                        Text(
                            text = filmographyHeader,
                            color = Color.White,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.testTag("star_profile_filmography_title")
                        )

                        if (!staffInfo?.description.isNullOrBlank()) {
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = staffInfo?.description.orEmpty(),
                                color = Color(0xFFB4B6C2),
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
                item(span = { GridItemSpan(3) }, contentType = "star_loading") {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(160.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(
                            color = MovieBoxRed,
                            strokeWidth = 3.dp,
                            modifier = Modifier.size(34.dp)
                        )
                    }
                }
            } else if (items.isEmpty()) {
                item(span = { GridItemSpan(3) }, contentType = "star_empty") {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 32.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "No filmography titles available.",
                            color = Color(0xFF9CA3AF),
                            fontSize = 13.sp
                        )
                    }
                }
            } else {
                itemsIndexed(
                    items = items,
                    key = { idx, movie -> "star_${movie.id.ifBlank { movie.title }}_$idx" },
                    contentType = { _, _ -> "star_poster" }
                ) { _, movie ->
                    MovieCard(
                        movie = movie,
                        useFixedDimension = false,
                        onClick = { onMovieClick(movie, items, movie.subjectType == 7) }
                    )
                }
            }

            if (isLoadingMore) {
                item(span = { GridItemSpan(3) }, contentType = "star_bottom_loader") {
                    SubPageBottomLoader()
                }
            }
        }
    }
}

@Composable
private fun SubPageTopBar(
    title: String,
    onBackClick: () -> Unit,
    testTag: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(
            onClick = onBackClick,
            modifier = Modifier
                .size(48.dp)
                .clip(CircleShape)
                .background(DarkSurfaceVariant)
                .testTag(testTag)
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = "Back",
                tint = Color.White,
                modifier = Modifier.size(22.dp)
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Text(
            text = title,
            color = Color.White,
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun SubPageLoadingState(message: String) {
    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            CircularProgressIndicator(
                color = MovieBoxRed,
                strokeWidth = 3.dp,
                modifier = Modifier.size(40.dp)
            )
            Spacer(modifier = Modifier.height(12.dp))
            Text(text = message, color = Color(0xFFA1A1AA), fontSize = 14.sp)
        }
    }
}

@Composable
private fun SubPageEmptyState(message: String) {
    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        Text(text = message, color = Color(0xFFA1A1AA), fontSize = 14.sp)
    }
}

@Composable
private fun SubPageBottomLoader() {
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
