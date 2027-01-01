package com.example.ui.home.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.data.model.CategorySection
import com.example.data.model.MovieItem
import com.example.ui.theme.ClayLandscapeMovieCard
import com.example.ui.theme.ClayPortraitMovieCard
import com.example.ui.theme.ClaySectionHeader

@Composable
fun MovieRow(
    section: CategorySection,
    onMovieClick: (MovieItem) -> Unit,
    onViewMoreClick: ((CategorySection) -> Unit)? = null,
    modifier: Modifier = Modifier,
    isLandscape: Boolean = false,
    compactCards: Boolean = false,
    portraitCardWidth: Dp? = null,
    portraitCardHeight: Dp? = null,
    landscapeCardWidth: Dp? = null,
    landscapeCardHeight: Dp? = null
) {
    val visibleItems = remember(section.items) {
        section.items.filter { it.coverUrl.isNotBlank() || it.backdropUrl.isNotBlank() }
    }
    if (visibleItems.isEmpty()) return

    val latestOnMovieClick by rememberUpdatedState(onMovieClick)
    val latestOnViewMoreClick by rememberUpdatedState(onViewMoreClick)
    val viewMoreClickCallback: (() -> Unit)? = remember(onViewMoreClick != null, section) {
        if (onViewMoreClick != null) {
            {
                latestOnViewMoreClick?.invoke(section)
                Unit
            }
        } else {
            null
        }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp)
            .testTag("movie_section_${section.id}")
    ) {
        if (section.title.isNotBlank()) {
            ClaySectionHeader(
                title = section.title,
                padding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                onViewMoreClick = viewMoreClickCallback
            )
        }

        val portraitWidth = portraitCardWidth ?: if (compactCards) 88.dp else 104.dp
        val portraitHeight = portraitCardHeight ?: (portraitWidth * 1.403f)
        val landscapeWidth = landscapeCardWidth ?: if (compactCards) 144.dp else 164.dp
        val landscapeHeight = landscapeCardHeight ?: (landscapeWidth * 0.5625f)

        val allUntitled = remember(visibleItems) {
            visibleItems.isNotEmpty() && visibleItems.all { it.title.isBlank() }
        }

        LazyRow(
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(7.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            itemsIndexed(
                visibleItems,
                key = { index, movie -> "${section.id}_${movie.id.ifBlank { movie.title }}_$index" },
                contentType = { _, _ -> if (isLandscape) "landscape_card" else "portrait_card" }
            ) { _, movie ->
                val itemClick = remember(movie) { { latestOnMovieClick(movie) } }
                if (isLandscape) {
                    ClayLandscapeMovieCard(
                        movie = movie,
                        onClick = itemClick,
                        useFixedDimension = true,
                        cardWidth = landscapeWidth,
                        cardHeight = landscapeHeight,
                        transparentBgAfterLoad = allUntitled
                    )
                } else {
                    ClayPortraitMovieCard(
                        movie = movie,
                        onClick = itemClick,
                        useFixedDimension = true,
                        cardWidth = portraitWidth,
                        cardHeight = portraitHeight,
                        transparentBgAfterLoad = allUntitled
                    )
                }
            }
        }
    }
}

@Composable
fun MovieCard(
    movie: MovieItem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    useFixedDimension: Boolean = true,
    cardWidth: Dp = 104.dp,
    cardHeight: Dp = 146.dp,
    @Suppress("UNUSED_PARAMETER") forceShortsTag: Boolean = false,
    rank: Int? = null,
    isCollectionTile: Boolean = false
) {
    ClayPortraitMovieCard(
        movie = movie,
        onClick = onClick,
        modifier = modifier,
        useFixedDimension = useFixedDimension,
        cardWidth = cardWidth,
        cardHeight = cardHeight,
        isCollectionTile = isCollectionTile,
        rank = rank
    )
}

@Composable
fun MovieLandscapeCard(
    movie: MovieItem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    useFixedDimension: Boolean = true,
    cardWidth: Dp = 210.dp,
    cardHeight: Dp = 118.dp,
    @Suppress("UNUSED_PARAMETER") forceShortsTag: Boolean = false,
    isCollectionTile: Boolean = false
) {
    ClayLandscapeMovieCard(
        movie = movie,
        onClick = onClick,
        modifier = modifier,
        useFixedDimension = useFixedDimension,
        cardWidth = cardWidth,
        cardHeight = cardHeight,
        isCollectionTile = isCollectionTile
    )
}
