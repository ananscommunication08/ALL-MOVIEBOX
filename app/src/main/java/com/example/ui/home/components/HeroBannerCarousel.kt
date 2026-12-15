package com.example.ui.home.components

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.MovieCreation
import androidx.compose.material.icons.rounded.MovieFilter
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.painter.ColorPainter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import coil.compose.AsyncImage
import coil.request.ImageRequest
import coil.size.Precision
import coil.size.Scale
import com.example.data.model.HeroBanner
import com.example.data.model.MovieItem
import com.example.ui.theme.ClayTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs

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
        banners.joinToString("||") { "${it.id}|${it.title}|${it.backdropUrl}|${it.posterUrl}" }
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

        Box(
            modifier = modifier
                .fillMaxWidth()
                .aspectRatio(16f / 11.2f)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null
                ) {
                    onBannerClick(currentBanner)
                }
                .testTag("hero_banner_carousel")
        ) {
            val heroPlaceholderPainter = remember(clay.canvasDeep) { ColorPainter(clay.canvasDeep) }
            Crossfade(
                targetState = currentBanner,
                animationSpec = tween(durationMillis = 260),
                modifier = Modifier.fillMaxSize(),
                label = "HeroBackdropCrossfade"
            ) { banner ->
                val context = LocalContext.current
                val backdropUrl = banner.backdropUrl.ifBlank { banner.posterUrl }.trim()
                if (backdropUrl.isNotBlank()) {
                    val backdropRequest = remember(backdropUrl, context) {
                        ImageRequest.Builder(context)
                            .data(backdropUrl)
                            .size(720, 504)
                            .scale(Scale.FILL)
                            .precision(Precision.INEXACT)
                            .allowRgb565(true)
                            .allowHardware(true)
                            .crossfade(false)
                            .build()
                    }
                    var isBackdropLoaded by remember(backdropUrl) { mutableStateOf(false) }
                    AsyncImage(
                        model = backdropRequest,
                        contentDescription = banner.title,
                        contentScale = ContentScale.FillBounds,
                        placeholder = if (!isBackdropLoaded) heroPlaceholderPainter else null,
                        error = heroPlaceholderPainter,
                        onSuccess = { isBackdropLoaded = true },
                        modifier = Modifier.fillMaxSize()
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

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(80.dp)
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 10.dp)
            ) {
                HorizontalPager(
                    state = pagerState,
                    contentPadding = PaddingValues(start = 12.dp, end = 64.dp),
                    pageSpacing = 6.dp,
                    modifier = Modifier.fillMaxSize()
                ) { page ->
                    val actualIndex = (page % banners.size).coerceIn(0, banners.size - 1)
                    val banner = banners[actualIndex]
                    if (banner.title.isBlank()) {
                        Box(modifier = Modifier.fillMaxSize())
                    } else {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null
                                ) {
                                    onBannerClick(banner)
                                }
                                .testTag("hero_banner_card_$actualIndex"),
                            contentAlignment = Alignment.BottomStart
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(32.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(Color.White.copy(alpha = 0.10f))
                                    .padding(start = 60.dp, end = 12.dp),
                                contentAlignment = Alignment.CenterStart
                            ) {
                                Text(
                                    text = banner.title,
                                    style = TextStyle(
                                        fontFamily = com.example.ui.theme.NunitoFontFamily,
                                        color = Color.White,
                                        fontSize = 12.5.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        shadow = Shadow(
                                            color = Color.Black.copy(alpha = 0.54f),
                                            offset = Offset(0f, 1f),
                                            blurRadius = 4f
                                        )
                                    ),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            val leftPoster = banner.posterUrl.ifBlank { banner.backdropUrl }.trim()
                            if (leftPoster.isNotBlank()) {
                                val posterContext = LocalContext.current
                                val posterRequest = remember(leftPoster, posterContext) {
                                    ImageRequest.Builder(posterContext)
                                        .data(leftPoster)
                                        .size(140, 210)
                                        .scale(Scale.FILL)
                                        .precision(Precision.INEXACT)
                                        .allowRgb565(true)
                                        .allowHardware(true)
                                        .crossfade(false)
                                        .build()
                                }
                                var isPosterLoaded by remember(leftPoster) { mutableStateOf(false) }
                                AsyncImage(
                                    model = posterRequest,
                                    contentDescription = banner.title,
                                    contentScale = ContentScale.FillBounds,
                                    placeholder = if (!isPosterLoaded) heroPlaceholderPainter else null,
                                    error = heroPlaceholderPainter,
                                    onSuccess = { isPosterLoaded = true },
                                    modifier = Modifier
                                        .padding(start = 8.dp, bottom = 6.dp)
                                        .width(44.dp)
                                        .height(66.dp)
                                        .clip(RoundedCornerShape(5.dp))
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
            val cardWidthPx = with(LocalDensity.current) { cardWidth.toPx() }
            val sideInset = ((maxW - cardWidth) / 2f).coerceAtLeast(0.dp)
            val placeholderPainter = remember(clay.canvasDeep) { ColorPainter(clay.canvasDeep) }

            HorizontalPager(
                state = pagerState,
                pageSize = PageSize.Fixed(cardWidth),
                contentPadding = PaddingValues(horizontal = sideInset),
                beyondViewportPageCount = 2,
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
                val context = LocalContext.current
                val imageUrl = item.coverUrl.ifBlank { item.backdropUrl }.trim()
                val imageRequest = remember(imageUrl, context) {
                    ImageRequest.Builder(context)
                        .data(imageUrl)
                        .size(380, 520)
                        .scale(Scale.FILL)
                        .precision(Precision.INEXACT)
                        .allowRgb565(true)
                        .allowHardware(true)
                        .crossfade(false)
                        .build()
                }

                var isLoaded by remember(imageUrl) { mutableStateOf(false) }
                var hasError by remember(imageUrl) { mutableStateOf(false) }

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
                            cameraDistance = 14f * density
                            transformOrigin = TransformOrigin(0.5f, 1.0f)
                            alpha = cardAlpha
                        }
                        .shadow(
                            elevation = 8.dp,
                            shape = RoundedCornerShape(18.dp),
                            ambientColor = Color.Black.copy(alpha = 0.28f),
                            spotColor = Color.Black.copy(alpha = 0.28f)
                        )
                        .clip(RoundedCornerShape(17.dp))
                        .then(
                            if (!isLoaded || imageUrl.isBlank() || hasError) Modifier.background(clay.surfaceElevated) else Modifier
                        )
                        .clickable {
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
                    if (imageUrl.isNotBlank() && !hasError) {
                        AsyncImage(
                            model = imageRequest,
                            contentDescription = item.title,
                            contentScale = ContentScale.FillBounds,
                            placeholder = if (!isLoaded) placeholderPainter else null,
                            onSuccess = { isLoaded = true },
                            onError = { hasError = true },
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
                }
            }
        }
    }
}
