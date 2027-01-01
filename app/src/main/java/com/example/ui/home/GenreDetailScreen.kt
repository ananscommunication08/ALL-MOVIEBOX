package com.example.ui.home

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import com.example.data.model.CategorySection
import com.example.data.model.MovieItem
import com.example.ui.home.components.RankedListPage

@Composable
fun GenreDetailScreen(
    section: CategorySection,
    movies: List<MovieItem>,
    isLoading: Boolean,
    isLoadingMore: Boolean,
    hasMore: Boolean,
    isShortsPage: Boolean = false,
    @Suppress("UNUSED_PARAMETER") isLandscape: Boolean = false,
    onBackClick: () -> Unit,
    onMovieClick: (MovieItem, List<MovieItem>, Boolean) -> Unit,
    onLoadMore: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBackClick)

    val effectiveIsShorts = isShortsPage || section.isShortsSection

    RankedListPage(
        title = section.title,
        items = movies,
        isLoading = isLoading,
        isLoadingMore = isLoadingMore,
        hasMore = hasMore,
        onMovieClick = onMovieClick,
        onLoadMore = onLoadMore,
        onBackClick = onBackClick,
        backButtonTestTag = "genre_detail_back_button",
        emptyTitle = "No titles available yet",
        onRetry = onLoadMore,
        isShortsDefault = effectiveIsShorts,
        modifier = modifier.testTag("genre_detail_screen_${section.id}")
    )
}
