package com.example.ui.home.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.MovieCreation
import androidx.compose.material.icons.rounded.MovieFilter
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImagePainter
import coil.compose.rememberAsyncImagePainter
import coil.request.ImageRequest
import coil.size.Precision
import coil.size.Scale
import com.example.data.model.MovieItem
import com.example.data.model.RankingCategoryTab
import com.example.ui.theme.ClayGridLoadMoreFooter
import com.example.ui.theme.ClayLanguageTag
import com.example.ui.theme.ClayPalette
import com.example.ui.theme.ClayServerEmptyRetryCard
import com.example.ui.theme.ClayShimmerBox
import com.example.ui.theme.ClayTheme
import kotlinx.coroutines.flow.distinctUntilChanged

private val RankedPosterShape = RoundedCornerShape(4.dp)
private val RankedActionButtonShape = RoundedCornerShape(4.dp)
private val RankedChipShape = RoundedCornerShape(4.dp)
private val RankedTopSheetShape = RoundedCornerShape(topStart = 10.dp, topEnd = 10.dp)
private val RibbonBookmarkShape = GenericShape { size, _ ->
    val w = size.width
    val h = size.height
    val cornerR = (w * 0.14f).coerceAtMost(6f)
    val notchDepth = h * 0.21f
    moveTo(cornerR, 0f)
    lineTo(w - cornerR, 0f)
    quadraticTo(w, 0f, w, cornerR)
    lineTo(w, h)
    lineTo(w * 0.5f, h - notchDepth)
    lineTo(0f, h)
    lineTo(0f, cornerR)
    quadraticTo(0f, 0f, cornerR, 0f)
    close()
}

@Composable
fun RankedListPage(
    title: String,
    items: List<MovieItem>,
    isLoading: Boolean,
    isLoadingMore: Boolean,
    hasMore: Boolean,
    onMovieClick: (MovieItem, List<MovieItem>, Boolean) -> Unit,
    onLoadMore: () -> Unit,
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier,
    categories: List<RankingCategoryTab> = emptyList(),
    selectedCategoryType: String = "",
    onSelectCategory: ((String) -> Unit)? = null,
    backButtonTestTag: String = "ranked_list_back_button",
    emptyTitle: String = "No titles available right now.",
    onRetry: (() -> Unit)? = null,
    isShortsDefault: Boolean = false
) {
    val clay = ClayTheme.colors
    val listState: LazyListState = rememberLazyListState()
    val appContext = LocalContext.current.applicationContext

    LaunchedEffect(selectedCategoryType) {
        if (selectedCategoryType.isNotBlank()) {
            listState.scrollToItem(0)
        }
    }

    LaunchedEffect(listState, hasMore, isLoading, isLoadingMore) {
        snapshotFlow {
            val info = listState.layoutInfo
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

    val headerImageUrl = remember(items) {
        items.firstOrNull { it.backdropUrl.isNotBlank() || it.coverUrl.isNotBlank() }
            ?.let { it.backdropUrl.ifBlank { it.coverUrl } }
            .orEmpty()
    }

    val baseBg = if (clay.isDark) Color(0xFF0C0E12) else clay.canvas
    val sheetTopGlow = if (clay.isDark) Color(0xFF1A1F28) else clay.surfaceElevated
    val sheetBgBrush = remember(clay.isDark, baseBg, sheetTopGlow) {
        Brush.verticalGradient(
            0f to sheetTopGlow,
            0.22f to baseBg,
            1f to baseBg
        )
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(baseBg)
    ) {
        val statusTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
        val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
        val usableHeight = (maxHeight - statusTop - navBottom).coerceAtLeast(520.dp)
        val heroInnerHeight = (usableHeight * 0.33f).coerceIn(215.dp, 320.dp)
        val heroTotalHeight = statusTop + heroInnerHeight + 14.dp

        @Composable
        fun ScrollableHeroBanner() {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(heroTotalHeight)
            ) {
                if (headerImageUrl.isNotBlank()) {
                    val heroRequest = remember(headerImageUrl, appContext) {
                        ImageRequest.Builder(appContext)
                            .data(headerImageUrl)
                            .size(800, 640)
                            .scale(Scale.FILL)
                            .precision(Precision.INEXACT)
                            .allowRgb565(true)
                            .allowHardware(true)
                            .crossfade(false)
                            .build()
                    }
                    val heroPainter = rememberAsyncImagePainter(
                        model = heroRequest,
                        contentScale = ContentScale.Crop
                    )
                    Image(
                        painter = heroPainter,
                        contentDescription = title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxSize()
                            .drawBehind {
                                if (heroPainter.state !is AsyncImagePainter.State.Success) {
                                    drawRect(Color(0xFF181B22))
                                }
                            }
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    listOf(Color(0xFF1D222D), baseBg)
                                )
                            )
                    )
                }

                // Centered title only (no back icon)
                Text(
                    text = title.ifBlank { "Rankings" },
                    style = TextStyle(
                        color = Color.White,
                        fontSize = 21.sp,
                        fontWeight = FontWeight.ExtraBold,
                        shadow = Shadow(
                            color = Color.Black.copy(alpha = 0.72f),
                            offset = Offset(0f, 2f),
                            blurRadius = 6f
                        )
                    ),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(start = 24.dp, end = 24.dp, bottom = 28.dp)
                )

                // Rounded sheet cap rendered flush inside hero banner to avoid any seam line
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .height(12.dp)
                        .clip(RankedTopSheetShape)
                        .background(sheetTopGlow)
                )
            }
        }

        // Scrollable single LazyColumn so top banner slides up smoothly off screen with content
        LazyColumn(
            state = listState,
            contentPadding = PaddingValues(top = 0.dp, bottom = 0.dp),
            modifier = Modifier
                .fillMaxSize()
                .navigationBarsPadding()
        ) {
            item(key = "ranked_hero_banner") {
                ScrollableHeroBanner()
            }

            if (categories.isNotEmpty() && onSelectCategory != null) {
                item(key = "ranked_categories_bar") {
                    LazyRow(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(sheetBgBrush),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        items(categories, key = { "${it.type}_${it.name}" }) { cat ->
                            val isSelected = cat.type == selectedCategoryType
                            Box(
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .clip(RankedChipShape)
                                    .clickable { onSelectCategory(cat.type) }
                                    .testTag("ranking_cat_${cat.type}"),
                                contentAlignment = Alignment.Center
                            ) {
                                Box(
                                    modifier = Modifier
                                        .clip(RankedChipShape)
                                        .background(
                                            if (isSelected) ClayPalette.BrandChipActive
                                            else Color.Transparent
                                        )
                                        .padding(horizontal = 11.dp, vertical = 5.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = cat.name,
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
            }

            when {
                isLoading && items.isEmpty() -> {
                    item(key = "ranked_skeleton") {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(sheetBgBrush)
                        ) {
                            RankedListSkeleton()
                        }
                    }
                }

                items.isEmpty() -> {
                    item(key = "ranked_empty") {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 320.dp)
                                .background(sheetBgBrush),
                            contentAlignment = Alignment.Center
                        ) {
                            ClayServerEmptyRetryCard(
                                icon = Icons.Rounded.MovieFilter,
                                accentColor = ClayPalette.BrandEmerald,
                                title = emptyTitle,
                                onRetry = { (onRetry ?: onLoadMore)() }
                            )
                        }
                    }
                }

                else -> {
                    itemsIndexed(
                        items = items,
                        key = { idx, movie -> "ranked_${movie.id.ifBlank { movie.title }}_$idx" }
                    ) { index, movie ->
                        val isShort = isShortsDefault || movie.subjectType == 7
                        val rowBg = if (index == 0) {
                            Brush.verticalGradient(0f to sheetTopGlow, 1f to baseBg)
                        } else {
                            Brush.verticalGradient(0f to baseBg, 1f to baseBg)
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(rowBg)
                                .padding(top = if (index == 0) 6.dp else 0.dp)
                        ) {
                            RankedMovieListRow(
                                rank = index + 1,
                                movie = movie,
                                onClick = { onMovieClick(movie, items, isShort) }
                            )
                        }
                    }

                    if (isLoadingMore || hasMore) {
                        item(key = "ranked_load_more") {
                            ClayGridLoadMoreFooter(
                                isLoadingMore = isLoadingMore,
                                hasMore = hasMore,
                                onLoadMore = onLoadMore,
                                accentColor = ClayPalette.BrandEmerald
                            )
                        }
                    } else if (items.isNotEmpty()) {
                        item(key = "ranked_no_more_content") {
                            RankedNoMoreContentFooter()
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RankedMovieListRow(
    rank: Int,
    movie: MovieItem,
    onClick: () -> Unit
) {
    val clay = ClayTheme.colors
    val appContext = LocalContext.current.applicationContext
    val imageUrl = movie.coverUrl.ifBlank { movie.backdropUrl }.trim()
    val placeholderBg = clay.surfaceElevated

    val imageRequest = remember(imageUrl, appContext) {
        if (imageUrl.isBlank()) null
        else ImageRequest.Builder(appContext)
            .data(imageUrl)
            .size(260, 360)
            .scale(Scale.FILL)
            .precision(Precision.INEXACT)
            .allowRgb565(true)
            .allowHardware(true)
            .crossfade(false)
            .build()
    }
    val painter = imageRequest?.let {
        rememberAsyncImagePainter(model = it, contentScale = ContentScale.FillBounds)
    }

    val languageBadge = remember(
        movie.id,
        movie.language,
        movie.corner,
        movie.title,
        movie.genre,
        movie.country,
        movie.dubs
    ) {
        movie.movieLanguageBadge
    }

    val displayRating = remember(movie.rating) {
        val raw = movie.rating.trim()
        if (raw.isBlank() || raw == "0" || raw == "0.0") "" else raw
    }

    val descriptionText = remember(movie.description, movie.releaseYear, movie.genre, movie.country) {
        movie.description.trim().ifBlank {
            listOf(
                movie.releaseYear.trim(),
                movie.genre.trim(),
                movie.country.trim()
            ).filter { it.isNotBlank() }.joinToString(" • ")
        }
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 7.dp)
            .testTag("ranked_item_${movie.id}"),
        verticalAlignment = Alignment.Top
    ) {
        // Left Poster with TOP 01/02/03/04+ Badge & Flush Language Tag
        Box(
            modifier = Modifier
                .width(92.dp)
                .height(126.dp)
                .clip(RankedPosterShape)
                .drawBehind {
                    if (painter == null || painter.state !is AsyncImagePainter.State.Success) {
                        drawRect(placeholderBg)
                    }
                },
            contentAlignment = Alignment.Center
        ) {
            if (painter != null) {
                Image(
                    painter = painter,
                    contentDescription = movie.title,
                    contentScale = ContentScale.FillBounds,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Icon(
                    imageVector = Icons.Rounded.MovieCreation,
                    contentDescription = movie.title,
                    tint = clay.textMuted,
                    modifier = Modifier.size(30.dp)
                )
            }

            RankedCornerBadge(
                rank = rank,
                modifier = Modifier.align(Alignment.TopStart)
            )

            if (!languageBadge.isNullOrBlank()) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .clip(RoundedCornerShape(bottomStart = 4.dp))
                        .background(Color.Black.copy(alpha = 0.70f))
                        .padding(horizontal = 5.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = languageBadge,
                        color = Color.White,
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1
                    )
                }
            }
        }

        Spacer(modifier = Modifier.width(12.dp))

        // Right Info Column locked strictly to 126.dp poster height (guarantees 4 cards fit cleanly)
        Column(
            modifier = Modifier
                .weight(1f)
                .height(126.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = movie.title,
                        color = clay.textPrimary,
                        fontSize = 15.5.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    if (displayRating.isNotBlank()) {
                        Spacer(modifier = Modifier.width(6.dp))
                        Icon(
                            imageVector = Icons.Rounded.Star,
                            contentDescription = null,
                            tint = Color(0xFFFFC107),
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(modifier = Modifier.width(2.dp))
                        Text(
                            text = displayRating,
                            color = Color(0xFFFFC107),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                    }
                }

                if (descriptionText.isNotBlank()) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = descriptionText,
                        color = clay.textSecondary,
                        fontSize = 12.sp,
                        lineHeight = 16.sp,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            // Compact Pure Green Gradient Play Button (no blue)
            Row(
                modifier = Modifier
                    .padding(top = 6.dp)
                    .height(30.dp)
                    .clip(RankedActionButtonShape)
                    .background(
                        Brush.linearGradient(
                            listOf(Color(0xFF28E08E), Color(0xFF0FB867))
                        )
                    )
                    .padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.PlayArrow,
                    contentDescription = "Play ${movie.title}",
                    tint = Color.White,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = "Play",
                    color = Color.White,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@Composable
private fun RankedCornerBadge(
    rank: Int,
    modifier: Modifier = Modifier
) {
    val rankLabel = remember(rank) { if (rank < 10) "0$rank" else "$rank" }
    val bgColor = when (rank) {
        1 -> Color(0xFFFF3E9D)
        2 -> Color(0xFFFF6B35)
        3 -> Color(0xFFF5A623)
        else -> Color(0xFF4F8BFF)
    }

    Box(
        modifier = modifier
            .widthIn(min = 26.dp)
            .height(29.dp)
            .clip(RibbonBookmarkShape)
            .background(bgColor)
            .padding(start = 4.dp, end = 4.dp, bottom = 5.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = rankLabel,
            color = Color.White,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.ExtraBold,
            lineHeight = 12.sp,
            maxLines = 1,
            softWrap = false
        )
    }
}

@Composable
internal fun RankedNoMoreContentFooter() {
    val lineColor = ClayTheme.colors.textMuted.copy(alpha = 0.28f)
    val labelColor = ClayTheme.colors.textMuted.copy(alpha = 0.72f)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 10.dp, bottom = 8.dp, start = 32.dp, end = 32.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        Box(
            modifier = Modifier
                .width(24.dp)
                .height(1.dp)
                .background(lineColor)
        )
        Text(
            text = "No more content",
            color = labelColor,
            fontSize = 12.sp,
            fontWeight = FontWeight.Normal,
            modifier = Modifier.padding(horizontal = 10.dp)
        )
        Box(
            modifier = Modifier
                .width(24.dp)
                .height(1.dp)
                .background(lineColor)
        )
    }
}

@Composable
private fun RankedListSkeleton() {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(top = 12.dp)
    ) {
        repeat(6) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 9.dp),
                verticalAlignment = Alignment.Top
            ) {
                ClayShimmerBox(
                    radius = 4.dp,
                    modifier = Modifier
                        .width(94.dp)
                        .height(132.dp)
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    ClayShimmerBox(
                        radius = 3.dp,
                        modifier = Modifier
                            .fillMaxWidth(0.75f)
                            .height(18.dp)
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    ClayShimmerBox(
                        radius = 3.dp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(12.dp)
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    ClayShimmerBox(
                        radius = 3.dp,
                        modifier = Modifier
                            .fillMaxWidth(0.88f)
                            .height(12.dp)
                    )
                    Spacer(modifier = Modifier.height(26.dp))
                    ClayShimmerBox(
                        radius = 4.dp,
                        modifier = Modifier
                            .width(96.dp)
                            .height(34.dp)
                    )
                }
            }
        }
    }
}
