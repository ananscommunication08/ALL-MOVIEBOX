package com.example.ui.home.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.ColorPainter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import coil.size.Precision
import coil.size.Scale
import com.example.data.model.CategorySection
import com.example.data.model.MovieItem
import com.example.ui.components.SubjectTypeBadge
import com.example.ui.theme.DarkSurface
import com.example.ui.theme.DarkSurfaceBorder
import com.example.ui.theme.DarkSurfaceVariant
import com.example.ui.theme.MovieBoxGold
import com.example.ui.theme.MovieBoxRed

@Composable
fun MovieRow(
    section: CategorySection,
    onMovieClick: (MovieItem) -> Unit,
    onViewMoreClick: ((CategorySection) -> Unit)? = null,
    modifier: Modifier = Modifier,
    isLandscape: Boolean = false,
    compactCards: Boolean = false
) {
    val visibleItems = remember(section.items) {
        section.items.filter { it.coverUrl.isNotBlank() || it.backdropUrl.isNotBlank() }
    }
    if (visibleItems.isEmpty()) return

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp)
            .testTag("movie_section_${section.id}")
    ) {
        // Section Header (only display title bar if API provided a section title)
        if (section.title.isNotBlank()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f, fill = false)
                ) {
                    // Red decorative accent bar
                    Box(
                        modifier = Modifier
                            .width(3.5.dp)
                            .height(18.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(MovieBoxRed)
                    )

                    Text(
                        text = section.title,
                        color = Color.White,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                // "View More" button at the end of the row title (only when row has a real destination)
                if (onViewMoreClick != null) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .clickable { onViewMoreClick(section) }
                            .padding(horizontal = 6.dp, vertical = 4.dp)
                            .testTag("view_more_${section.id}")
                    ) {
                        Text(
                            text = "View More",
                            color = MovieBoxRed,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                            contentDescription = "View More",
                            tint = MovieBoxRed,
                            modifier = Modifier.size(13.dp)
                        )
                    }
                }
            }
        }

        // Horizontal List of Cards (Landscape or Portrait based on isLandscape)
        val isShortSection = section.isHotShortTvSection
        val portraitWidth = if (compactCards) 90.dp else 128.dp
        val portraitHeight = if (compactCards) 135.dp else 192.dp
        val landscapeWidth = if (compactCards) 176.dp else 210.dp
        val landscapeHeight = if (compactCards) 99.dp else 118.dp

        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(if (compactCards) 10.dp else 12.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            itemsIndexed(
                visibleItems,
                key = { index, movie -> "${section.id}_${movie.id.ifBlank { movie.title }}_$index" },
                contentType = { _, _ -> if (isLandscape) "landscape_card" else "portrait_card" }
            ) { _, movie ->
                if (isLandscape) {
                    MovieLandscapeCard(
                        movie = movie,
                        onClick = { onMovieClick(movie) },
                        cardWidth = landscapeWidth,
                        cardHeight = landscapeHeight,
                        forceShortsTag = isShortSection
                    )
                } else {
                    MovieCard(
                        movie = movie,
                        onClick = { onMovieClick(movie) },
                        cardWidth = portraitWidth,
                        cardHeight = portraitHeight,
                        forceShortsTag = isShortSection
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
    cardWidth: Dp = 128.dp,
    cardHeight: Dp = 192.dp,
    forceShortsTag: Boolean = false,
    @Suppress("UNUSED_PARAMETER") rank: Int? = null,
    isCollectionTile: Boolean = false
) {
    var isFocused by remember { mutableStateOf(false) }
    val focusScale = if (isFocused) Modifier.scale(1.04f) else Modifier
    val isCompact = useFixedDimension && cardWidth <= 105.dp

    val baseModifier = if (useFixedDimension) {
        modifier.width(cardWidth)
    } else {
        modifier.fillMaxWidth()
    }

    val effectiveSubjectTypeInfo = if (forceShortsTag) {
        com.example.data.model.SubjectTypeInfo.from(7)
    } else {
        movie.subjectTypeInfo
    }

    val isStaffCard = movie.source.equals("staff", ignoreCase = true)
    val imageModel = movie.coverUrl.ifBlank { movie.backdropUrl }
    if (imageModel.isBlank() && !isStaffCard) return
    val context = LocalContext.current
    val decodeW = if (isCompact) 180 else 260
    val decodeH = if (isCompact) 270 else 390
    val imageRequest = remember(imageModel, context, decodeW, decodeH) {
        ImageRequest.Builder(context)
            .data(imageModel)
            .size(decodeW, decodeH)
            .scale(Scale.FILL)
            .precision(Precision.INEXACT)
            .allowRgb565(true)
            .allowHardware(true)
            .crossfade(false)
            .build()
    }
    val placeholderPainter = remember { ColorPainter(DarkSurface) }

    Column(
        modifier = baseModifier
            .then(focusScale)
            .onFocusChanged { isFocused = it.isFocused }
            .focusable()
            .clickable(onClick = onClick)
            .testTag("movie_card_${movie.id}")
    ) {
        // Poster Card with transparent container and zero-recomposition ColorPainter placeholder
        Card(
            shape = RoundedCornerShape(8.dp),
            colors = CardDefaults.cardColors(containerColor = Color.Transparent),
            elevation = CardDefaults.cardElevation(defaultElevation = if (isFocused) 8.dp else 0.dp),
            border = if (isFocused) BorderStroke(3.dp, Color.White) else null,
            modifier = if (useFixedDimension) {
                Modifier
                    .fillMaxWidth()
                    .height(cardHeight)
            } else {
                Modifier
                    .fillMaxWidth()
                    .aspectRatio(2f / 3f)
            }
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                if (imageModel.isNotBlank()) {
                    AsyncImage(
                        model = imageRequest,
                        contentDescription = movie.title,
                        contentScale = ContentScale.FillBounds,
                        placeholder = placeholderPainter,
                        error = placeholderPainter,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(DarkSurfaceVariant),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Person,
                            contentDescription = movie.title,
                            tint = Color(0xFF9CA3AF),
                            modifier = Modifier.size(40.dp)
                        )
                    }
                }

                // Corner tag (rank badges are intentionally never shown on cards)
                if (movie.corner.isNotBlank()) {
                    Surface(
                        shape = RoundedCornerShape(bottomEnd = 5.dp, topStart = 5.dp),
                        color = MovieBoxRed,
                        modifier = Modifier.align(Alignment.TopStart)
                    ) {
                        Text(
                            text = movie.corner.take(8).uppercase(),
                            color = Color.White,
                            fontSize = if (isCompact) 8.sp else 9.sp,
                            fontWeight = FontWeight.ExtraBold,
                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                        )
                    }
                }

                // Distinct Subject Type Badge (Bottom Left)
                if (!isCollectionTile && !isStaffCard) {
                    SubjectTypeBadge(
                        subjectTypeInfo = effectiveSubjectTypeInfo,
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(5.dp)
                    )
                }

                // IMDb Rating Badge (Top Right)
                if (!isCollectionTile && movie.rating.isNotBlank() && movie.rating != "0") {
                    Surface(
                        shape = RoundedCornerShape(bottomStart = 5.dp, topEnd = 5.dp),
                        color = Color(0xCC000000),
                        modifier = Modifier.align(Alignment.TopEnd)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Star,
                                contentDescription = null,
                                tint = MovieBoxGold,
                                modifier = Modifier.size(11.dp)
                            )
                            Spacer(modifier = Modifier.width(2.dp))
                            Text(
                                text = movie.rating,
                                color = Color.White,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }

        if (movie.title.isNotBlank()) {
            Spacer(modifier = Modifier.height(if (isCompact) 4.dp else 6.dp))

            // Title
            Text(
                text = movie.title,
                color = Color(0xFFF4F4F5),
                fontSize = if (isCompact) 11.5.sp else 13.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        // Subtitle (Subject Type Icon + Release Year + Primary Genre) only when title exists
        if (!isCollectionTile && movie.title.isNotBlank() && (movie.releaseYear.isNotBlank() || movie.genre.isNotBlank())) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Icon(
                    imageVector = effectiveSubjectTypeInfo.icon,
                    contentDescription = effectiveSubjectTypeInfo.title,
                    tint = effectiveSubjectTypeInfo.primaryColor,
                    modifier = Modifier.size(if (isCompact) 10.dp else 11.dp)
                )
                if (movie.releaseYear.isNotBlank()) {
                    Text(
                        text = movie.releaseYear,
                        color = Color(0xFF71717A),
                        fontSize = if (isCompact) 10.sp else 11.sp,
                        fontWeight = FontWeight.Normal
                    )
                }
                if (movie.releaseYear.isNotBlank() && movie.genre.isNotBlank()) {
                    Text(
                        text = "•",
                        color = Color(0xFF52525B),
                        fontSize = if (isCompact) 10.sp else 11.sp
                    )
                }
                if (movie.genre.isNotBlank()) {
                    Text(
                        text = movie.genre.split(",").firstOrNull() ?: "",
                        color = Color(0xFFA1A1AA),
                        fontSize = if (isCompact) 10.sp else 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
fun MovieLandscapeCard(
    movie: MovieItem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    useFixedDimension: Boolean = true,
    cardWidth: Dp = 210.dp,
    cardHeight: Dp = 118.dp,
    forceShortsTag: Boolean = false,
    isCollectionTile: Boolean = false
) {
    var isFocused by remember { mutableStateOf(false) }
    val focusScale = if (isFocused) Modifier.scale(1.04f) else Modifier
    val isCompact = useFixedDimension && cardWidth <= 190.dp

    // Uniform 16:9 widescreen landscape card dimensions
    val baseModifier = if (useFixedDimension) {
        modifier.width(cardWidth)
    } else {
        modifier.fillMaxWidth()
    }

    val effectiveLandscapeSubjectTypeInfo = if (forceShortsTag) {
        com.example.data.model.SubjectTypeInfo.from(7)
    } else {
        movie.subjectTypeInfo
    }

    val imageModel = movie.backdropUrl.ifBlank { movie.coverUrl }
    if (imageModel.isBlank()) return
    val context = LocalContext.current
    val decodeW = if (isCompact) 352 else 420
    val decodeH = if (isCompact) 198 else 236
    val imageRequest = remember(imageModel, context, decodeW, decodeH) {
        ImageRequest.Builder(context)
            .data(imageModel)
            .size(decodeW, decodeH)
            .scale(Scale.FILL)
            .precision(Precision.INEXACT)
            .allowRgb565(true)
            .allowHardware(true)
            .crossfade(false)
            .build()
    }
    val placeholderPainter = remember { ColorPainter(DarkSurface) }

    Column(
        modifier = baseModifier
            .then(focusScale)
            .onFocusChanged { isFocused = it.isFocused }
            .focusable()
            .clickable(onClick = onClick)
            .testTag("movie_landscape_card_${movie.id}")
    ) {
        // Landscape 16:9 widescreen card - zero-recomposition ColorPainter placeholder
        Card(
            shape = RoundedCornerShape(5.dp),
            colors = CardDefaults.cardColors(containerColor = Color.Transparent),
            elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
            border = null,
            modifier = if (useFixedDimension) {
                Modifier
                    .fillMaxWidth()
                    .height(cardHeight)
            } else {
                Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f)
            }
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                AsyncImage(
                    model = imageRequest,
                    contentDescription = movie.title,
                    contentScale = ContentScale.FillBounds,
                    placeholder = placeholderPainter,
                    error = placeholderPainter,
                    modifier = Modifier.fillMaxSize()
                )

                // Corner Tag (e.g. "HD", "New", "Hot")
                if (movie.corner.isNotBlank()) {
                    Surface(
                        shape = RoundedCornerShape(bottomEnd = 5.dp, topStart = 5.dp),
                        color = MovieBoxRed,
                        modifier = Modifier.align(Alignment.TopStart)
                    ) {
                        Text(
                            text = movie.corner.take(8).uppercase(),
                            color = Color.White,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.ExtraBold,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }

                // Distinct Subject Type Badge (Bottom Left)
                if (!isCollectionTile) {
                    SubjectTypeBadge(
                        subjectTypeInfo = effectiveLandscapeSubjectTypeInfo,
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(5.dp)
                    )
                }

                // IMDb Rating Badge (Top Right)
                if (!isCollectionTile && movie.rating.isNotBlank() && movie.rating != "0") {
                    Surface(
                        shape = RoundedCornerShape(bottomStart = 5.dp, topEnd = 5.dp),
                        color = Color(0xCC000000),
                        modifier = Modifier.align(Alignment.TopEnd)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Star,
                                contentDescription = null,
                                tint = MovieBoxGold,
                                modifier = Modifier.size(11.dp)
                            )
                            Spacer(modifier = Modifier.width(2.dp))
                            Text(
                                text = movie.rating,
                                color = Color.White,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                // Duration / Tag in bottom right if available
                if (!isCollectionTile && movie.duration.isNotBlank()) {
                    Surface(
                        shape = RoundedCornerShape(4.dp),
                        color = Color(0xBB000000),
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(6.dp)
                    ) {
                        Text(
                            text = movie.duration,
                            color = Color(0xFFE4E4E7),
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                        )
                    }
                }
            }
        }

        if (movie.title.isNotBlank()) {
            Spacer(modifier = Modifier.height(6.dp))

            // Title
            Text(
                text = movie.title,
                color = Color(0xFFF4F4F5),
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        // Subtitle (Subject Type Icon + Release Year + Genre) only when title exists
        if (!isCollectionTile && movie.title.isNotBlank() && (movie.releaseYear.isNotBlank() || movie.genre.isNotBlank())) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(
                    imageVector = effectiveLandscapeSubjectTypeInfo.icon,
                    contentDescription = effectiveLandscapeSubjectTypeInfo.title,
                    tint = effectiveLandscapeSubjectTypeInfo.primaryColor,
                    modifier = Modifier.size(11.dp)
                )
                if (movie.releaseYear.isNotBlank()) {
                    Text(
                        text = movie.releaseYear,
                        color = Color(0xFF71717A),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Normal
                    )
                }
                if (movie.releaseYear.isNotBlank() && movie.genre.isNotBlank()) {
                    Text(
                        text = "•",
                        color = Color(0xFF52525B),
                        fontSize = 11.sp
                    )
                }
                if (movie.genre.isNotBlank()) {
                    Text(
                        text = movie.genre.split(",").firstOrNull() ?: "",
                        color = Color(0xFFA1A1AA),
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

