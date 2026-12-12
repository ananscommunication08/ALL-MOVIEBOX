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
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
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
    isFavorite: Boolean = false,
    onToggleFavorite: () -> Unit = {},
    onMovieClick: (MovieItem, List<MovieItem>, Boolean) -> Unit,
    onLoadMore: () -> Unit,
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler { onBackClick() }

    val gridState = rememberLazyGridState()
    var bioExpanded by remember { mutableStateOf(false) }

    val resolvedName = staffInfo?.name?.ifBlank { "Artist" } ?: "Artist"
    val roleText = staffInfo?.staffTypes
        .orEmpty()
        .filter { it.isNotBlank() }
        .joinToString(" • ")
    val filmographyHeader = formatFilmographyTitle(totalCount)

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

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(DarkBackground)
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
            // Full-bleed edge-to-edge hero portrait + rounded-top sheet overlap
            item(span = { GridItemSpan(3) }) {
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
                    // Tall edge-to-edge hero portrait
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(390.dp)
                            .background(
                                Brush.verticalGradient(
                                    colors = listOf(Color(0xFF282032), Color(0xFF15131D))
                                )
                            )
                    ) {
                        if (!staffInfo?.avatarUrl.isNullOrBlank()) {
                            AsyncImage(
                                model = staffInfo?.avatarUrl,
                                contentDescription = resolvedName,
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
                                    modifier = Modifier.size(88.dp)
                                )
                            }
                        }

                        // Soft top scrim for status icons & floating back button legibility
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(104.dp)
                                .align(Alignment.TopCenter)
                                .background(
                                    Brush.verticalGradient(
                                        colors = listOf(
                                            Color.Black.copy(alpha = 0.48f),
                                            Color.Transparent
                                        )
                                    )
                                )
                        )

                        // Bottom dark gradient scrim behind name, role & favorite toggle
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(190.dp)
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

                        // Actor Name, Role Subtitle & Favorite Action overlaid cleanly above rounded sheet
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .align(Alignment.BottomCenter)
                                .padding(start = 18.dp, end = 10.dp, bottom = 34.dp)
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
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

                            Spacer(modifier = Modifier.width(8.dp))

                            IconButton(
                                onClick = onToggleFavorite,
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("star_profile_favorite_button")
                            ) {
                                Icon(
                                    imageVector = if (isFavorite) {
                                        Icons.Default.Favorite
                                    } else {
                                        Icons.Default.FavoriteBorder
                                    },
                                    contentDescription = if (isFavorite) {
                                        "Remove favorite star"
                                    } else {
                                        "Favorite star"
                                    },
                                    tint = if (isFavorite) MovieBoxRed else Color.White,
                                    modifier = Modifier.size(25.dp)
                                )
                            }
                        }
                    }

                    // Rounded-top sheet overlapping the bottom 20.dp of the hero photo
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 370.dp)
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
                item(span = { GridItemSpan(3) }) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(200.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(
                            color = MovieBoxRed,
                            strokeWidth = 3.dp,
                            modifier = Modifier.size(36.dp)
                        )
                    }
                }
            } else if (items.isEmpty()) {
                item(span = { GridItemSpan(3) }) {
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
                    key = { idx, movie -> "star_${movie.id.ifBlank { movie.title }}_$idx" }
                ) { _, movie ->
                    MovieCard(
                        movie = movie,
                        useFixedDimension = false,
                        onClick = { onMovieClick(movie, items, movie.subjectType == 7) }
                    )
                }
            }

            if (isLoadingMore) {
                item(span = { GridItemSpan(3) }) {
                    SubPageBottomLoader()
                }
            }
        }

        // Pinned translucent circular Back button overlaid within status bar safe area
        IconButton(
            onClick = onBackClick,
            modifier = Modifier
                .align(Alignment.TopStart)
                .statusBarsPadding()
                .padding(start = 12.dp, top = 8.dp)
                .size(48.dp)
                .clip(CircleShape)
                .background(Color.Black.copy(alpha = 0.44f))
                .testTag("star_profile_back_button")
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = "Back",
                tint = Color.White,
                modifier = Modifier.size(22.dp)
            )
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
