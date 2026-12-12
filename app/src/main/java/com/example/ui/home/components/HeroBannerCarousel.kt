package com.example.ui.home.components

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.ColorPainter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.data.model.HeroBanner
import kotlinx.coroutines.delay

@Suppress("UNUSED_PARAMETER")
@Composable
fun HeroBannerCarousel(
    banners: List<HeroBanner>,
    onBannerClick: (HeroBanner) -> Unit,
    onPlayClick: ((HeroBanner) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    if (banners.isEmpty()) return

    val bannersSignature = remember(banners) {
        banners.joinToString("|") { "${it.id}:${it.title}:${it.backdropUrl}:${it.posterUrl}" }
    }

    key(bannersSignature) {
        val virtualPageCount = if (banners.size > 1) banners.size * 200 else banners.size
        val initialPage = if (banners.size > 1) (banners.size * 100) else 0

        val pagerState = rememberPagerState(
            initialPage = initialPage,
            pageCount = { virtualPageCount }
        )

        // Auto-advance banner carousel smoothly every 5 seconds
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
                        animationSpec = tween(durationMillis = 650)
                    )
                } catch (_: Exception) {
                    // Loop continues seamlessly if cancelled during touch
                }
            }
        }

        val actualCurrentIndex = (pagerState.currentPage % banners.size).coerceIn(0, banners.size - 1)
        val currentBanner = banners[actualCurrentIndex]

        Box(
            modifier = modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .testTag("hero_banner_carousel")
        ) {
            val heroPlaceholderPainter = remember { ColorPainter(Color(0xFF161822)) }
            Crossfade(
                targetState = currentBanner,
                animationSpec = tween(durationMillis = 180),
                modifier = Modifier.fillMaxSize(),
                label = "HeroBackdropCrossfade"
            ) { banner ->
                val context = LocalContext.current
                val backdropUrl = banner.backdropUrl.ifBlank { banner.posterUrl }
                val backdropRequest = remember(backdropUrl, context) {
                    ImageRequest.Builder(context)
                        .data(backdropUrl)
                        .size(720, 405)
                        .scale(coil.size.Scale.FILL)
                        .precision(coil.size.Precision.INEXACT)
                        .allowRgb565(true)
                        .allowHardware(true)
                        .crossfade(false)
                        .build()
                }
                AsyncImage(
                    model = backdropRequest,
                    contentDescription = banner.title,
                    contentScale = ContentScale.FillBounds,
                    placeholder = heroPlaceholderPainter,
                    error = heroPlaceholderPainter,
                    modifier = Modifier.fillMaxSize()
                )
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 8.dp)
            ) {
                HorizontalPager(
                    state = pagerState,
                    contentPadding = PaddingValues(start = 12.dp, end = 52.dp),
                    pageSpacing = 10.dp,
                    modifier = Modifier.fillMaxWidth()
                ) { page ->
                    val actualIndex = (page % banners.size).coerceIn(0, banners.size - 1)
                    val banner = banners[actualIndex]
                    val metaParts = listOfNotNull(
                        banner.releaseYear.takeIf { it.isNotBlank() },
                        banner.genre.split(",").firstOrNull()?.trim()?.takeIf { it.isNotBlank() }
                    )

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(76.dp)
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null
                            ) {
                                onBannerClick(banner)
                            }
                            .testTag("hero_banner_card_$actualIndex"),
                        contentAlignment = Alignment.BottomStart
                    ) {
                        if (banner.title.isNotBlank() || metaParts.isNotEmpty()) {
                            val displayTitle = banner.title.ifBlank { metaParts.joinToString(" | ") }
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = Color.White.copy(alpha = 0.10f),
                                shadowElevation = 0.dp,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(32.dp)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(start = 60.dp, end = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = displayTitle,
                                        color = Color.White,
                                        fontSize = 12.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }

                            val leftPoster = banner.posterUrl.ifBlank { banner.backdropUrl }
                            if (leftPoster.isNotBlank()) {
                                val posterContext = LocalContext.current
                                val posterRequest = remember(leftPoster, posterContext) {
                                    ImageRequest.Builder(posterContext)
                                        .data(leftPoster)
                                        .size(140, 210)
                                        .scale(coil.size.Scale.FILL)
                                        .precision(coil.size.Precision.INEXACT)
                                        .allowRgb565(true)
                                        .allowHardware(true)
                                        .crossfade(false)
                                        .build()
                                }
                                AsyncImage(
                                    model = posterRequest,
                                    contentDescription = banner.title,
                                    contentScale = ContentScale.FillBounds,
                                    placeholder = heroPlaceholderPainter,
                                    error = heroPlaceholderPainter,
                                    modifier = Modifier
                                        .padding(start = 8.dp, bottom = 3.dp)
                                        .width(44.dp)
                                        .height(68.dp)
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
