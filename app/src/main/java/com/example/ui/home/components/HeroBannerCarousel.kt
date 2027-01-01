package com.example.ui.home.components

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PageSize
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.MovieCreation
import androidx.compose.material.icons.rounded.MovieFilter
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import coil.compose.AsyncImagePainter
import coil.compose.rememberAsyncImagePainter
import coil.request.ImageRequest
import coil.size.Precision
import coil.size.Scale
import com.example.data.model.HeroBanner
import com.example.data.model.MovieItem
import com.example.ui.theme.ClayPalette
import com.example.ui.theme.ClayTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs

private val HeroTitleBarShape = RoundedCornerShape(4.dp)
private val HeroPosterShape = RoundedCornerShape(3.dp)
private val ShortsHeroCardShape = RoundedCornerShape(12.dp)

@Suppress("UNUSED_PARAMETER")
@Composable
fun HeroBannerCarousel(
    banners: List<HeroBanner>,
    onBannerClick: (HeroBanner) -> Unit,
    onPlayClick: ((HeroBanner) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    if (banners.isEmpty()) return

    val clay = ClayTheme.colors
    val bannersSignature = remember(banners) {
        banners.joinToString("||") { "${it.id}|${it.title}|${it.backdropUrl}|${it.posterUrl}|${it.contentType}|${it.deepLink}" }
    }

    key(bannersSignature) {
        val virtualPageCount = if (banners.size > 1) banners.size * 200 else banners.size
        val initialPage = if (banners.size > 1) (banners.size * 100) else 0

        val pagerState = rememberPagerState(
            initialPage = initialPage,
            pageCount = { virtualPageCount }
        )

        LaunchedEffect(bannersSignature) {
            if (banners.size <= 1) return@LaunchedEffect
            while (true) {
                delay(5000L)
                while (pagerState.isScrollInProgress) {
                    delay(800L)
                }
                try {
                    pagerState.animateScrollToPage(
                        page = pagerState.currentPage + 1,
                        animationSpec = tween(durationMillis = 520)
                    )
                } catch (_: Exception) {
                }
            }
        }

        val actualCurrentIndex = (pagerState.currentPage % banners.size).coerceIn(0, banners.size - 1)
        val currentBanner = banners[actualCurrentIndex]

        Column(
            modifier = modifier
                .fillMaxWidth()
                .testTag("hero_banner_carousel")
        ) {
            val heroBgFallback = clay.canvasDeep
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 10.2f)
                    .clickable(
                        interactionSource = null,
                        indication = null
                    ) {
                        onBannerClick(currentBanner)
                    }
            ) {
                Crossfade(
                    targetState = currentBanner,
                    animationSpec = tween(durationMillis = 260),
                    modifier = Modifier.fillMaxSize(),
                    label = "HeroBackdropCrossfade"
                ) { banner ->
                    val appContext = LocalContext.current.applicationContext
                    val backdropUrl = banner.backdropUrl.ifBlank { banner.posterUrl }.trim()
                    if (backdropUrl.isNotBlank()) {
                        val backdropRequest = remember(backdropUrl, appContext) {
                            ImageRequest.Builder(appContext)
                                .data(backdropUrl)
                                .size(800, 560)
                                .scale(Scale.FILL)
                                .precision(Precision.INEXACT)
                                .allowRgb565(true)
                                .allowHardware(true)
                                .crossfade(false)
                                .build()
                        }
                        val backdropPainter = rememberAsyncImagePainter(
                            model = backdropRequest,
                            contentScale = ContentScale.FillBounds
                        )
                        Image(
                            painter = backdropPainter,
                            contentDescription = banner.title,
                            contentScale = ContentScale.FillBounds,
                            modifier = Modifier
                                .fillMaxSize()
                                .drawBehind {
                                    if (backdropPainter.state !is AsyncImagePainter.State.Success) {
                                        drawRect(heroBgFallback)
                                    }
                                }
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(clay.surface),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.MovieFilter,
                                contentDescription = banner.title,
                                tint = clay.textMuted,
                                modifier = Modifier.size(40.dp)
                            )
                        }
                    }
                }
            }

            // Compact mini-cards strip positioned below the hero artwork (poster peeks 12dp upward)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(58.dp)
                    .layout { measurable, constraints ->
                        val placeable = measurable.measure(constraints)
                        val overlapPx = 12.dp.roundToPx()
                        layout(placeable.width, (placeable.height - overlapPx).coerceAtLeast(0)) {
                            placeable.place(0, -overlapPx)
                        }
                    }
                    .padding(bottom = 2.dp)
            ) {
                HorizontalPager(
                    state = pagerState,
                    contentPadding = PaddingValues(start = 12.dp, end = 92.dp),
                    pageSpacing = 10.dp,
                    modifier = Modifier.fillMaxSize()
                ) { page ->
                    val actualIndex = (page % banners.size).coerceIn(0, banners.size - 1)
                    val banner = banners[actualIndex]
                    if (banner.title.isBlank()) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .clickable(
                                    interactionSource = null,
                                    indication = null
                                ) {
                                    onBannerClick(banner)
                                }
                                .testTag("hero_banner_card_$actualIndex")
                        )
                    } else {
                        val metaLine = remember(banner.releaseYear, banner.genre, banner.rating) {
                            listOf(
                                banner.releaseYear.trim(),
                                banner.genre.split(",", "/").firstOrNull()?.trim().orEmpty(),
                                banner.rating.trim().takeIf { it.isNotBlank() && it != "0" && it != "0.0" }?.let { "★ $it" }.orEmpty()
                            ).filter { it.isNotBlank() }.joinToString(" | ")
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .clickable(
                                    interactionSource = null,
                                    indication = null
                                ) {
                                    onBannerClick(banner)
                                }
                                .testTag("hero_banner_card_$actualIndex"),
                            contentAlignment = Alignment.BottomStart
                        ) {
                            // Slim dark charcoal card body (no border, no green circular icon)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(42.dp)
                                    .clip(HeroTitleBarShape)
                                    .background(Color(0xF21E1F23))
                                    .padding(start = 52.dp, end = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(1.dp, Alignment.CenterVertically)
                                ) {
                                    Text(
                                        text = banner.title,
                                        style = TextStyle(
                                            color = Color.White,
                                            fontSize = 12.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            lineHeight = 14.sp,
                                            platformStyle = PlatformTextStyle(includeFontPadding = false)
                                        ),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (metaLine.isNotBlank()) {
                                        Text(
                                            text = metaLine,
                                            style = TextStyle(
                                                color = Color.White.copy(alpha = 0.68f),
                                                fontSize = 10.5.sp,
                                                fontWeight = FontWeight.Normal,
                                                lineHeight = 12.sp,
                                                platformStyle = PlatformTextStyle(includeFontPadding = false)
                                            ),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }

                            // Popping portrait thumbnail on top-left
                            val leftPoster = banner.posterUrl.ifBlank { banner.backdropUrl }.trim()
                            if (leftPoster.isNotBlank()) {
                                val posterContext = LocalContext.current.applicationContext
                                val posterRequest = remember(leftPoster, posterContext) {
                                    ImageRequest.Builder(posterContext)
                                        .data(leftPoster)
                                        .size(160, 230)
                                        .scale(Scale.FILL)
                                        .precision(Precision.INEXACT)
                                        .allowRgb565(true)
                                        .allowHardware(true)
                                        .crossfade(false)
                                        .build()
                                }
                                val posterPainter = rememberAsyncImagePainter(
                                    model = posterRequest,
                                    contentScale = ContentScale.FillBounds
                                )
                                Image(
                                    painter = posterPainter,
                                    contentDescription = banner.title,
                                    contentScale = ContentScale.FillBounds,
                                    modifier = Modifier
                                        .padding(start = 6.dp, bottom = 3.dp)
                                        .width(38.dp)
                                        .height(53.dp)
                                        .clip(HeroPosterShape)
                                        .drawBehind {
                                            if (posterPainter.state !is AsyncImagePainter.State.Success) {
                                                drawRect(heroBgFallback)
                                            }
                                        }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Center-focused 3D peek portrait carousel matching Flutter's ClayShortsHeroCarousel.
 */
@Composable
fun ClayShortsHeroCarousel(
    items: List<MovieItem>,
    onItemClick: (MovieItem) -> Unit,
    modifier: Modifier = Modifier
) {
    if (items.isEmpty()) return

    val clay = ClayTheme.colors
    val coroutineScope = rememberCoroutineScope()
    val sig = remember(items) { items.joinToString("|") { it.id } }

    key(sig) {
        val virtualCount = if (items.size > 1) items.size * 200 else 1
        val startPage = if (items.size > 1) items.size * 100 else 0
        val pagerState = rememberPagerState(initialPage = startPage, pageCount = { virtualCount })

        LaunchedEffect(sig) {
            if (items.size <= 1) return@LaunchedEffect
            while (true) {
                delay(5000L)
                while (pagerState.isScrollInProgress) {
                    delay(600L)
                }
                try {
                    pagerState.animateScrollToPage(
                        page = pagerState.currentPage + 1,
                        animationSpec = tween(durationMillis = 480)
                    )
                } catch (_: Exception) {
                }
            }
        }

        BoxWithConstraints(
            modifier = modifier
                .fillMaxWidth()
                .testTag("storytv_hero_carousel")
        ) {
            val maxW = if (maxWidth.value > 0f) maxWidth else 390.dp
            val cardWidth = maxW * 0.54f
            val carouselHeight = (maxW.value * 0.72f).coerceIn(245f, 330f).dp
            val density = LocalDensity.current
            val cardWidthPx = with(density) { cardWidth.toPx() }
            val shadowElevationPx = with(density) { 8.dp.toPx() }
            val sideInset = ((maxW - cardWidth) / 2f).coerceAtLeast(0.dp)
            val placeholderBg = clay.surfaceElevated

            HorizontalPager(
                state = pagerState,
                pageSize = PageSize.Fixed(cardWidth),
                contentPadding = PaddingValues(horizontal = sideInset),
                beyondViewportPageCount = 1,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(carouselHeight)
            ) { page ->
                val idx = page % items.size
                val item = items[idx]
                val diff = (pagerState.currentPage - page) + pagerState.currentPageOffsetFraction
                val absDiff = abs(diff)
                val clampedAbs = absDiff.coerceIn(0f, 1f)
                val scale = 1f - (clampedAbs * 0.12f)
                val cardAlpha = if (absDiff <= 1f) {
                    (1f - clampedAbs * 0.14f).coerceIn(0.84f, 1f)
                } else {
                    (0.86f * (1f - (absDiff - 1f) / 0.65f)).coerceIn(0f, 0.86f)
                }
                val tuckX = diff * cardWidthPx * 0.66f
                val tiltZ = -diff * 8.0f
                val tiltY = -diff * 6.8f
                val appContext = LocalContext.current.applicationContext
                val imageUrl = item.coverUrl.ifBlank { item.backdropUrl }.trim()
                val imageRequest = remember(imageUrl, appContext) {
                    if (imageUrl.isBlank()) {
                        null
                    } else {
                        ImageRequest.Builder(appContext)
                            .data(imageUrl)
                            .size(380, 520)
                            .scale(Scale.FILL)
                            .precision(Precision.INEXACT)
                            .allowRgb565(true)
                            .allowHardware(true)
                            .crossfade(false)
                            .build()
                    }
                }

                val painter = if (imageRequest != null) {
                    rememberAsyncImagePainter(
                        model = imageRequest,
                        contentScale = ContentScale.FillBounds
                    )
                } else {
                    null
                }

                Box(
                    modifier = Modifier
                        .zIndex(-absDiff)
                        .fillMaxSize()
                        .padding(vertical = 6.dp)
                        .graphicsLayer {
                            translationX = tuckX
                            scaleX = scale
                            scaleY = scale
                            rotationZ = tiltZ
                            rotationY = tiltY
                            cameraDistance = 14f * this.density
                            transformOrigin = TransformOrigin(0.5f, 1.0f)
                            alpha = cardAlpha
                            shadowElevation = shadowElevationPx
                            shape = ShortsHeroCardShape
                            clip = true
                            ambientShadowColor = Color.Black.copy(alpha = 0.28f)
                            spotShadowColor = Color.Black.copy(alpha = 0.28f)
                        }
                        .drawBehind {
                            if (painter == null || painter.state !is AsyncImagePainter.State.Success) {
                                drawRect(placeholderBg)
                            }
                        }
                        .clickable(
                            interactionSource = null,
                            indication = null
                        ) {
                            if (page == pagerState.currentPage || items.size == 1) {
                                onItemClick(item)
                            } else {
                                coroutineScope.launch {
                                    pagerState.animateScrollToPage(
                                        page = page,
                                        animationSpec = tween(durationMillis = 320)
                                    )
                                }
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    if (painter != null) {
                        Image(
                            painter = painter,
                            contentDescription = item.title,
                            contentScale = ContentScale.FillBounds,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.MovieCreation,
                            contentDescription = item.title,
                            tint = clay.textMuted,
                            modifier = Modifier.size(36.dp)
                        )
                    }

                    if (item.titleImageUrl.isNotBlank()) {
                        val titleImgRequest = remember(item.titleImageUrl, appContext) {
                            ImageRequest.Builder(appContext)
                                .data(item.titleImageUrl)
                                .size(360, 180)
                                .scale(Scale.FIT)
                                .precision(Precision.INEXACT)
                                .allowRgb565(false)
                                .allowHardware(true)
                                .crossfade(false)
                                .build()
                        }
                        val titleImgPainter = rememberAsyncImagePainter(
                            model = titleImgRequest,
                            contentScale = ContentScale.Fit
                        )
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .fillMaxWidth()
                                .height(84.dp)
                                .background(
                                    androidx.compose.ui.graphics.Brush.verticalGradient(
                                        0f to Color.Transparent,
                                        1f to Color.Black.copy(alpha = 0.55f)
                                    )
                                )
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            contentAlignment = Alignment.BottomCenter
                        ) {
                            Image(
                                painter = titleImgPainter,
                                contentDescription = null,
                                contentScale = ContentScale.Fit,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                    }
                }
            }
        }
    }
}
