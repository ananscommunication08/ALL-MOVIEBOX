package com.example.ui.home

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.MovieFilter
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.CategorySection
import com.example.data.model.MovieItem
import com.example.ui.theme.ClayContainer
import com.example.ui.theme.ClayGridLoadMoreFooter
import com.example.ui.theme.ClayIconButton
import com.example.ui.theme.ClayLandscapeMovieCard
import com.example.ui.theme.ClayPalette
import com.example.ui.theme.ClayPortraitMovieCard
import com.example.ui.theme.ClayShimmerBox
import com.example.ui.theme.ClayTheme
import com.example.ui.theme.clayCrimsonOrb

@Composable
fun GenreDetailScreen(
    section: CategorySection,
    movies: List<MovieItem>,
    isLoading: Boolean,
    isLoadingMore: Boolean,
    hasMore: Boolean,
    isShortsPage: Boolean = false,
    isLandscape: Boolean = false,
    onBackClick: () -> Unit,
    onMovieClick: (MovieItem, List<MovieItem>, Boolean) -> Unit,
    onLoadMore: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBackClick)

    val clay = ClayTheme.colors
    val gridState = rememberLazyGridState()

    val shouldLoadMore by remember(hasMore, isLoadingMore, isLoading) {
        derivedStateOf {
            if (!hasMore || isLoadingMore || isLoading) return@derivedStateOf false
            val layoutInfo = gridState.layoutInfo
            val totalItems = layoutInfo.totalItemsCount
            if (totalItems == 0) return@derivedStateOf false
            val lastVisibleIndex = layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            lastVisibleIndex >= totalItems - 8
        }
    }

    LaunchedEffect(shouldLoadMore) {
        if (shouldLoadMore) {
            onLoadMore()
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(clay.canvas)
            .statusBarsPadding()
            .navigationBarsPadding()
            .testTag("genre_detail_screen_${section.id}")
    ) {
        // Clay Top Bar matching ViewMoreScreen
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, top = 10.dp, end = 16.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ClayIconButton(
                icon = Icons.AutoMirrored.Rounded.ArrowBack,
                contentDescription = "Back",
                onClick = onBackClick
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
                            .clayCrimsonOrb(radius = 99.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = section.title,
                        color = clay.textPrimary,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = (-0.2).sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.testTag("genre_detail_title")
                    )
                }
            }
        }

        val effectiveIsShorts = isShortsPage || section.isShortsSection
        val effectiveIsLandscape = isLandscape || section.isLandscapeDetected

        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val portraitColumns = when {
                maxWidth >= 820.dp -> 5
                maxWidth >= 560.dp -> 4
                else -> 3
            }

            if (isLoading && movies.isEmpty()) {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(portraitColumns),
                    userScrollEnabled = false,
                    contentPadding = PaddingValues(16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    items(12) {
                        ClayShimmerBox(
                            radius = 18.dp,
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(0.62f)
                        )
                    }
                }
            } else if (movies.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    ClayContainer(
                        radius = 26.dp,
                        depth = 0.85f,
                        color = clay.surfaceElevated,
                        contentPadding = PaddingValues(24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(
                                imageVector = Icons.Rounded.MovieFilter,
                                contentDescription = null,
                                tint = ClayPalette.MovieBoxRed,
                                modifier = Modifier.size(40.dp)
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            Text(
                                text = "No titles available yet",
                                color = clay.textPrimary,
                                fontSize = 15.5.sp,
                                fontWeight = FontWeight.ExtraBold,
                                textAlign = TextAlign.Center
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "Try opening another category or check back shortly.",
                                color = clay.textSecondary,
                                fontSize = 12.5.sp,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
            } else {
                val gridColumns = if (effectiveIsLandscape) {
                    GridCells.Adaptive(minSize = 156.dp)
                } else {
                    GridCells.Fixed(portraitColumns)
                }

                LazyVerticalGrid(
                    columns = gridColumns,
                    state = gridState,
                    contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 8.dp, bottom = 36.dp),
                    horizontalArrangement = Arrangement.spacedBy(if (effectiveIsLandscape) 12.dp else 10.dp),
                    verticalArrangement = Arrangement.spacedBy(if (effectiveIsLandscape) 14.dp else 12.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    itemsIndexed(movies, key = { index, item ->
                        if (item.id.isNotBlank()) "${item.id}_$index" else "${item.title}_$index"
                    }) { index, movie ->
                        if (index >= movies.size - 4 && hasMore && !isLoadingMore && !isLoading) {
                            LaunchedEffect(index) {
                                onLoadMore()
                            }
                        }

                        if (effectiveIsLandscape) {
                            ClayLandscapeMovieCard(
                                movie = movie,
                                onClick = { onMovieClick(movie, movies, effectiveIsShorts) },
                                modifier = Modifier.fillMaxWidth(),
                                useFixedDimension = false
                            )
                        } else {
                            ClayPortraitMovieCard(
                                movie = movie,
                                onClick = { onMovieClick(movie, movies, effectiveIsShorts) },
                                modifier = Modifier.fillMaxWidth(),
                                useFixedDimension = false
                            )
                        }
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
