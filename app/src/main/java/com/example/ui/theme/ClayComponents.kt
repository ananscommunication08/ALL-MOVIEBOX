package com.example.ui.theme

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.MovieCreation
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.compose.AsyncImagePainter
import coil.compose.rememberAsyncImagePainter
import coil.decode.SvgDecoder
import coil.request.ImageRequest
import coil.size.Precision
import coil.size.Scale
import com.example.data.model.AppServer
import com.example.data.model.MovieItem

private val CardPosterShape = RoundedCornerShape(6.dp)

val AppServer.clayAccentColor: Color
    get() = Color(clayAccentHex)

fun Modifier.clayPuffy(
    clay: ClayColors,
    color: Color = clay.surface,
    radius: Dp = 20.dp,
    depth: Float = 1.0f,
    useShadow: Boolean = true
): Modifier {
    val topLeftTint = lerp(color, Color.White, if (clay.isDark) 0.10f else 0.52f)
    val bottomRightTint = lerp(
        color,
        if (clay.isDark) Color.Black else Color(0xFF9C8DC4),
        if (clay.isDark) 0.16f else 0.13f
    )
    val shape = RoundedCornerShape(radius)
    val elevation = (5.5f * depth).coerceIn(0f, 12f).dp
    val shadowColor = if (clay.isDark) Color.Black.copy(alpha = 0.28f) else Color(0x307B6BA3)
    return this
        .then(
            if (useShadow && depth > 0.05f) {
                Modifier.shadow(
                    elevation = elevation,
                    shape = shape,
                    ambientColor = shadowColor,
                    spotColor = shadowColor
                )
            } else {
                Modifier
            }
        )
        .clip(shape)
        .background(
            Brush.linearGradient(
                colors = listOf(topLeftTint, color, bottomRightTint),
                start = Offset.Zero,
                end = Offset(Float.POSITIVE_INFINITY, Float.POSITIVE_INFINITY)
            ),
            shape = shape
        )
}

fun Modifier.clayPastelPill(
    clay: ClayColors,
    pastelColor: Color,
    radius: Dp = 999.dp,
    depth: Float = 0.85f,
    useShadow: Boolean = true
): Modifier {
    val base = if (clay.isDark) lerp(pastelColor, Color(0xFF211E38), 0.34f) else pastelColor
    val topLeftTint = lerp(base, Color.White, if (clay.isDark) 0.18f else 0.46f)
    val bottomRightTint = lerp(
        base,
        if (clay.isDark) Color.Black else Color(0xFF6B5B95),
        if (clay.isDark) 0.22f else 0.14f
    )
    val shape = RoundedCornerShape(radius)
    val elevation = (4.5f * depth).coerceIn(0f, 10f).dp
    val shadowColor = if (clay.isDark) Color.Black.copy(alpha = 0.28f) else Color(0x2E7B6BA3)
    return this
        .then(
            if (useShadow && depth > 0.05f) {
                Modifier.shadow(
                    elevation = elevation,
                    shape = shape,
                    ambientColor = shadowColor,
                    spotColor = shadowColor
                )
            } else {
                Modifier
            }
        )
        .clip(shape)
        .background(
            Brush.linearGradient(
                colors = listOf(topLeftTint, base, bottomRightTint),
                start = Offset.Zero,
                end = Offset(Float.POSITIVE_INFINITY, Float.POSITIVE_INFINITY)
            ),
            shape = shape
        )
}

fun Modifier.clayInset(
    clay: ClayColors,
    color: Color = clay.canvasDeep,
    radius: Dp = 16.dp
): Modifier {
    val shape = RoundedCornerShape(radius)
    return this
        .clip(shape)
        .background(color, shape = shape)
}

fun Modifier.clayCrimsonOrb(
    radius: Dp = 999.dp
): Modifier {
    val shape = RoundedCornerShape(radius)
    return this
        .clip(shape)
        .background(
            Brush.linearGradient(
                colors = listOf(
                    ClayPalette.MovieBoxRedLight,
                    ClayPalette.MovieBoxRed,
                    ClayPalette.MovieBoxRedDark
                ),
                start = Offset.Zero,
                end = Offset(Float.POSITIVE_INFINITY, Float.POSITIVE_INFINITY)
            ),
            shape = shape
        )
}

fun Modifier.clayCoralOrb(
    radius: Dp = 22.dp
): Modifier {
    val shape = RoundedCornerShape(radius)
    return this
        .clip(shape)
        .background(
            Brush.linearGradient(
                colors = listOf(
                    ClayPalette.CoralPinkLight,
                    ClayPalette.CoralPink,
                    ClayPalette.CoralPinkDark
                ),
                start = Offset.Zero,
                end = Offset(Float.POSITIVE_INFINITY, Float.POSITIVE_INFINITY)
            ),
            shape = shape
        )
}

fun Modifier.clayPlayerWhiteTile(
    radius: Dp = 16.dp
): Modifier {
    val shape = RoundedCornerShape(radius)
    return this
        .clip(shape)
        .background(
            Brush.linearGradient(
                colors = listOf(
                    Color(0xFFFFFFFF),
                    ClayPalette.PlayerTileWhite,
                    Color(0xFFE7E2F9)
                ),
                start = Offset.Zero,
                end = Offset(Float.POSITIVE_INFINITY, Float.POSITIVE_INFINITY)
            ),
            shape = shape
        )
}

@Composable
fun ClayContainer(
    modifier: Modifier = Modifier,
    color: Color? = null,
    radius: Dp = 20.dp,
    depth: Float = 1.0f,
    contentPadding: PaddingValues = PaddingValues(0.dp),
    contentAlignment: Alignment = Alignment.TopStart,
    content: @Composable BoxScope.() -> Unit
) {
    val clay = ClayTheme.colors
    Box(
        modifier = modifier
            .clayPuffy(clay = clay, color = color ?: clay.surface, radius = radius, depth = depth)
            .padding(contentPadding),
        contentAlignment = contentAlignment,
        content = content
    )
}

@Composable
fun ClayIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 40.dp,
    badgeCount: Int = 0,
    iconColor: Color? = null
) {
    val clay = ClayTheme.colors
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.90f else 1f,
        animationSpec = tween(100),
        label = "clay_icon_press"
    )

    Box(
        modifier = modifier
            .defaultMinSize(minWidth = 44.dp, minHeight = 48.dp)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClick = onClick
            )
            .semantics { this.contentDescription = contentDescription },
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier.size(size),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .clayPuffy(
                        clay = clay,
                        color = clay.surfaceElevated,
                        radius = 14.dp,
                        depth = if (pressed) 0.4f else 0.72f
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = iconColor ?: clay.textPrimary,
                    modifier = Modifier.size((19f * scale).dp)
                )
            }
            if (badgeCount > 0) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .offset(x = 2.dp, y = (-2).dp)
                        .size(11.dp)
                        .clayCrimsonOrb(radius = 99.dp)
                )
            }
        }
    }
}

@Composable
fun ClayPillChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    accentColor: Color = ClayPalette.MovieBoxRed,
    borderRadius: Dp = 999.dp,
    expand: Boolean = false,
    contentPadding: PaddingValues = PaddingValues(
        horizontal = if (expand) 6.dp else 15.dp,
        vertical = 9.dp
    )
) {
    val clay = ClayTheme.colors
    val bgColor by animateColorAsState(
        targetValue = if (selected) accentColor else clay.surface,
        animationSpec = tween(160),
        label = "pill_chip_bg"
    )
    val contentModifier = if (selected) {
        modifier.clayPastelPill(
            clay = clay,
            pastelColor = bgColor,
            radius = borderRadius,
            depth = 0.9f,
            useShadow = false
        )
    } else {
        modifier.clayPuffy(
            clay = clay,
            color = bgColor,
            radius = borderRadius,
            depth = 0.8f,
            useShadow = false
        )
    }

    Row(
        modifier = contentModifier
            .then(if (expand) Modifier.fillMaxWidth() else Modifier)
            .clickable(
                interactionSource = null,
                indication = null,
                role = Role.Button,
                onClick = onClick
            )
            .padding(contentPadding),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (selected) Color.White else clay.textSecondary,
                modifier = Modifier.size(14.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
        }
        Text(
            text = label,
            color = if (selected) Color.White else clay.textPrimary,
            fontSize = 12.5.sp,
            fontWeight = FontWeight.ExtraBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
fun ClaySectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    padding: PaddingValues = PaddingValues(start = 16.dp, top = 14.dp, end = 16.dp, bottom = 10.dp),
    accentBarColor: Color? = null,
    onViewMoreClick: (() -> Unit)? = null,
    actionLabel: String = "View More"
) {
    if (title.isBlank()) return
    val clay = ClayTheme.colors
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(padding),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (accentBarColor != null) {
            Box(
                modifier = Modifier
                    .width(5.dp)
                    .height(20.dp)
                    .clip(RoundedCornerShape(99.dp))
                    .background(accentBarColor)
            )
        } else {
            Box(
                modifier = Modifier
                    .width(5.dp)
                    .height(20.dp)
                    .clayCrimsonOrb(radius = 99.dp)
            )
        }
        Spacer(modifier = Modifier.width(10.dp))
        Text(
            text = title,
            color = clay.textPrimary,
            fontSize = 16.5.sp,
            fontWeight = FontWeight.ExtraBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        if (onViewMoreClick != null) {
            Spacer(modifier = Modifier.width(8.dp))
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(role = Role.Button, onClick = onViewMoreClick)
                    .padding(horizontal = 6.dp, vertical = 10.dp)
            ) {
                Text(
                    text = actionLabel,
                    color = ClayPalette.MovieBoxRed,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.ExtraBold
                )
            }
        }
    }
}

@Composable
fun ClayMovieBoxLogo(
    size: Dp = 36.dp,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .size(size)
            .clayCrimsonOrb(radius = size * 0.34f),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val cx = this.size.width * 0.53f
            val cy = this.size.height * 0.5f
            val r = this.size.width * 0.24f
            val path = Path().apply {
                moveTo(cx - r * 0.65f, cy - r * 0.9f)
                lineTo(cx + r * 0.95f, cy)
                lineTo(cx - r * 0.65f, cy + r * 0.9f)
                close()
            }
            drawPath(path = path, color = Color.White)
        }
    }
}

@Composable
fun ClayServerBadgeIcon(
    server: AppServer,
    size: Dp = 36.dp,
    circular: Boolean = false,
    modifier: Modifier = Modifier
) {
    val clay = ClayTheme.colors
    val context = LocalContext.current
    val logo = server.clayLogoUrl
    if (logo.isBlank()) {
        if (circular) {
            Box(
                modifier = modifier
                    .size(size)
                    .clayCrimsonOrb(radius = 999.dp)
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val cx = this.size.width * 0.53f
                    val cy = this.size.height * 0.5f
                    val r = this.size.width * 0.24f
                    val path = Path().apply {
                        moveTo(cx - r * 0.65f, cy - r * 0.9f)
                        lineTo(cx + r * 0.95f, cy)
                        lineTo(cx - r * 0.65f, cy + r * 0.9f)
                        close()
                    }
                    drawPath(path = path, color = Color.White)
                }
            }
        } else {
            ClayMovieBoxLogo(size = size, modifier = modifier)
        }
        return
    }

    val boxRadius = if (circular) 999.dp else size * 0.32f
    val innerRadius = if (circular) 999.dp else size * 0.20f
    ClayContainer(
        modifier = modifier.size(size),
        radius = boxRadius,
        depth = 0.7f,
        color = clay.surfaceElevated,
        contentPadding = PaddingValues(if (circular) 2.dp else 5.dp),
        contentAlignment = Alignment.Center
    ) {
        val request = remember(logo, context) {
            ImageRequest.Builder(context)
                .data(logo)
                .apply {
                    if (logo.endsWith(".svg", ignoreCase = true)) {
                        decoderFactory(SvgDecoder.Factory())
                    }
                }
                .size(160, 160)
                .crossfade(false)
                .build()
        }
        AsyncImage(
            model = request,
            contentDescription = server.title,
            contentScale = if (circular) ContentScale.Crop else ContentScale.Fit,
            modifier = Modifier
                .fillMaxSize()
                .clip(RoundedCornerShape(innerRadius))
        )
    }
}

@Composable
fun ClayShimmerBox(
    modifier: Modifier = Modifier,
    radius: Dp = 18.dp
) {
    val clay = ClayTheme.colors
    val infinite = rememberInfiniteTransition(label = "clay_shimmer")
    val progress by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 0.7f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1100),
            repeatMode = RepeatMode.Reverse
        ),
        label = "clay_shimmer_progress"
    )
    val surface = clay.surface
    val surfaceBright = clay.surfaceBright
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(radius))
            .drawBehind {
                drawRect(lerp(surface, surfaceBright, progress))
            }
    )
}

@Composable
fun ClayLanguageTag(
    language: String,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(5.dp))
            .background(Color.Black.copy(alpha = 0.42f))
            .padding(horizontal = 7.dp, vertical = 3.dp)
    ) {
        Text(
            text = language,
            style = TextStyle(
                fontFamily = NunitoFontFamily,
                color = ClayPalette.MovieBoxRed,
                fontSize = 9.5.sp,
                fontWeight = FontWeight.ExtraBold
            ),
            maxLines = 1
        )
    }
}

@Composable
fun ClayPortraitMovieCard(
    movie: MovieItem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    useFixedDimension: Boolean = true,
    cardWidth: Dp = 128.dp,
    cardHeight: Dp = 192.dp,
    isCollectionTile: Boolean = false
) {
    val clay = ClayTheme.colors
    val appContext = LocalContext.current.applicationContext
    val isCompact = useFixedDimension && cardWidth <= 105.dp
    val isStaff = movie.source.equals("staff", ignoreCase = true)
    val imageUrl = movie.coverUrl.ifBlank { movie.backdropUrl }.trim()
    if (imageUrl.isBlank() && !isStaff) return

    val languageBadge = remember(
        isCollectionTile,
        isStaff,
        movie.id,
        movie.language,
        movie.corner,
        movie.title,
        movie.genre,
        movie.country,
        movie.dubs
    ) {
        if (isCollectionTile || isStaff) null else movie.movieLanguageBadge
    }
    val decodeW = if (isCompact) 180 else 260
    val decodeH = if (isCompact) 270 else 390
    var useFallbackUrl by remember(imageUrl) { mutableStateOf(false) }
    val resolvedUrl = remember(imageUrl, useFallbackUrl) {
        if (useFallbackUrl) {
            com.example.data.api.KukuTvApiClient.fallbackRawImageUrl(imageUrl)
        } else {
            imageUrl
        }
    }
    val imageRequest = remember(resolvedUrl, appContext, decodeW, decodeH, movie.customHeaders) {
        if (resolvedUrl.isBlank()) {
            null
        } else {
            val extraHeaders = movie.customHeaders.ifEmpty {
                com.example.data.api.KukuTvApiClient.imageHeadersForUrl(resolvedUrl)
            }
            ImageRequest.Builder(appContext)
                .data(resolvedUrl)
                .apply {
                    extraHeaders.forEach { (k, v) -> addHeader(k, v) }
                }
                .size(decodeW, decodeH)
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
            contentScale = ContentScale.FillBounds,
            onError = {
                if (!useFallbackUrl && imageUrl.contains("images.cdn.kukufm.com")) {
                    useFallbackUrl = true
                }
            }
        )
    } else {
        null
    }
    val placeholderBg = clay.surfaceElevated

    Column(
        modifier = (if (useFixedDimension) modifier.width(cardWidth) else modifier.fillMaxWidth())
            .clickable(
                interactionSource = null,
                indication = null,
                role = Role.Button,
                onClick = onClick
            )
            .testTag("movie_card_${movie.id}"),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = (if (useFixedDimension) {
                Modifier
                    .fillMaxWidth()
                    .height(cardHeight)
            } else {
                Modifier
                    .fillMaxWidth()
                    .aspectRatio(2f / 3f)
            })
                .clip(CardPosterShape)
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
                    imageVector = if (isStaff) Icons.Rounded.Person else Icons.Rounded.MovieCreation,
                    contentDescription = movie.title,
                    tint = clay.textMuted,
                    modifier = Modifier.size(34.dp)
                )
            }

            if (!languageBadge.isNullOrBlank()) {
                ClayLanguageTag(
                    language = languageBadge,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(6.dp)
                )
            }

            if (movie.titleImageUrl.isNotBlank() && !isCollectionTile && !isStaff) {
                val titleImgRequest = remember(movie.titleImageUrl, appContext, decodeW) {
                    ImageRequest.Builder(appContext)
                        .data(movie.titleImageUrl)
                        .size(decodeW, (decodeW * 0.55f).toInt().coerceAtLeast(100))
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
                        .height(if (isCompact) 42.dp else 54.dp)
                        .background(
                            androidx.compose.ui.graphics.Brush.verticalGradient(
                                0f to Color.Transparent,
                                1f to Color.Black.copy(alpha = 0.55f)
                            )
                        )
                        .padding(horizontal = 8.dp, vertical = 6.dp),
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

        if (movie.title.isNotBlank()) {
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = movie.title,
                color = clay.textPrimary,
                fontSize = if (isCompact) 11.5.sp else 12.5.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
fun ClayLandscapeMovieCard(
    movie: MovieItem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    useFixedDimension: Boolean = true,
    cardWidth: Dp = 210.dp,
    cardHeight: Dp = 118.dp,
    isCollectionTile: Boolean = false
) {
    val clay = ClayTheme.colors
    val appContext = LocalContext.current.applicationContext
    val isCompact = useFixedDimension && cardWidth <= 190.dp
    val imageUrl = movie.backdropUrl.ifBlank { movie.coverUrl }.trim()
    if (imageUrl.isBlank()) return

    val languageBadge = remember(
        isCollectionTile,
        movie.id,
        movie.language,
        movie.corner,
        movie.title,
        movie.genre,
        movie.country,
        movie.dubs
    ) {
        if (isCollectionTile) null else movie.movieLanguageBadge
    }
    val decodeW = if (isCompact) 350 else 420
    val decodeH = if (isCompact) 198 else 236
    val imageRequest = remember(imageUrl, appContext, decodeW, decodeH) {
        ImageRequest.Builder(appContext)
            .data(imageUrl)
            .size(decodeW, decodeH)
            .scale(Scale.FILL)
            .precision(Precision.INEXACT)
            .allowRgb565(true)
            .allowHardware(true)
            .crossfade(false)
            .build()
    }
    val painter = rememberAsyncImagePainter(
        model = imageRequest,
        contentScale = ContentScale.FillBounds
    )
    val placeholderBg = clay.surfaceElevated

    Column(
        modifier = (if (useFixedDimension) modifier.width(cardWidth) else modifier.fillMaxWidth())
            .clickable(
                interactionSource = null,
                indication = null,
                role = Role.Button,
                onClick = onClick
            )
            .testTag("movie_landscape_card_${movie.id}"),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = (if (useFixedDimension) {
                Modifier
                    .fillMaxWidth()
                    .height(cardHeight)
            } else {
                Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f)
            })
                .clip(CardPosterShape)
                .drawBehind {
                    if (painter.state !is AsyncImagePainter.State.Success) {
                        drawRect(placeholderBg)
                    }
                },
            contentAlignment = Alignment.Center
        ) {
            Image(
                painter = painter,
                contentDescription = movie.title,
                contentScale = ContentScale.FillBounds,
                modifier = Modifier.fillMaxSize()
            )

            if (!languageBadge.isNullOrBlank()) {
                ClayLanguageTag(
                    language = languageBadge,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(6.dp)
                )
            }
        }

        if (movie.title.isNotBlank()) {
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = movie.title,
                color = clay.textPrimary,
                fontSize = if (isCompact) 12.sp else 12.5.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
fun ClayGridLoadMoreFooter(
    isLoadingMore: Boolean,
    hasMore: Boolean,
    onLoadMore: (() -> Unit)?,
    modifier: Modifier = Modifier,
    accentColor: Color = ClayPalette.MovieBoxRed
) {
    when {
        isLoadingMore -> {
            Box(
                modifier = modifier
                    .fillMaxWidth()
                    .padding(vertical = 22.dp),
                contentAlignment = Alignment.Center
            ) {
                ClayContainer(
                    modifier = Modifier.size(48.dp),
                    radius = 999.dp,
                    depth = 0.75f,
                    contentPadding = PaddingValues(11.dp),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(
                        color = accentColor,
                        strokeWidth = 2.8.dp,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
        }
        hasMore && onLoadMore != null -> {
            Box(
                modifier = modifier
                    .fillMaxWidth()
                    .padding(vertical = 18.dp),
                contentAlignment = Alignment.Center
            ) {
                ClayPillChip(
                    label = "Load More Titles",
                    icon = Icons.Rounded.Refresh,
                    selected = true,
                    accentColor = accentColor,
                    onClick = onLoadMore
                )
            }
        }
        else -> {
            Spacer(modifier = modifier.height(28.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ClayServerBottomSheet(
    activeServer: AppServer,
    onSelectServer: (AppServer) -> Unit,
    onDismiss: () -> Unit
) {
    val clay = ClayTheme.colors
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val servers = remember { AppServer.clayServers }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = Color.Transparent,
        dragHandle = null,
        tonalElevation = 0.dp
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(start = 12.dp, end = 12.dp, bottom = 14.dp)
        ) {
            ClayContainer(
                modifier = Modifier.fillMaxWidth(),
                radius = 10.dp,
                depth = 1.2f,
                color = clay.surface,
                contentPadding = PaddingValues(start = 16.dp, top = 12.dp, end = 16.dp, bottom = 18.dp)
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Box(
                        modifier = Modifier
                            .width(46.dp)
                            .height(5.dp)
                            .clayInset(clay = clay, color = clay.canvasDeep, radius = 99.dp)
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = "Choose Server",
                        color = clay.textPrimary,
                        fontSize = 17.5.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = (-0.2).sp,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(14.dp))
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(3),
                        userScrollEnabled = false,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(226.dp)
                    ) {
                        items(servers, key = { it.id }) { server ->
                            val selected = server == activeServer
                            val selectedBg = lerp(
                                clay.surfaceElevated,
                                server.clayAccentColor,
                                if (clay.isDark) 0.24f else 0.14f
                            )
                            ClayContainer(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .aspectRatio(0.96f)
                                    .clickable {
                                        onSelectServer(server)
                                        onDismiss()
                                    }
                                    .testTag("server_item_${server.id}"),
                                radius = 8.dp,
                                depth = if (selected) 1.05f else 0.72f,
                                color = if (selected) selectedBg else clay.surfaceElevated,
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center
                                ) {
                                    ClayServerBadgeIcon(server = server, size = 42.dp)
                                    Spacer(modifier = Modifier.height(10.dp))
                                    Text(
                                        text = server.title,
                                        color = clay.textPrimary,
                                        fontSize = 12.5.sp,
                                        fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        textAlign = TextAlign.Center
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ClayHomeSkeleton(
    modifier: Modifier = Modifier
) {
    val clay = ClayTheme.colors
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(clay.canvas)
    ) {
        ClayShimmerBox(
            radius = 0.dp,
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 11.2f)
        )
        Box(
            modifier = Modifier
                .padding(start = 16.dp, top = 16.dp, end = 16.dp, bottom = 10.dp)
        ) {
            ClayShimmerBox(
                radius = 6.dp,
                modifier = Modifier
                    .width(160.dp)
                    .height(22.dp)
            )
        }
        ClayGridSkeleton(modifier = Modifier.weight(1f))
    }
}

@Composable
fun ClayGridSkeleton(
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        repeat(3) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                repeat(3) {
                    ClayShimmerBox(
                        radius = 6.dp,
                        modifier = Modifier
                            .weight(1f)
                            .aspectRatio(0.58f)
                    )
                }
            }
        }
    }
}

@Composable
fun ClayServerEmptyRetryCard(
    icon: ImageVector,
    accentColor: Color,
    title: String,
    subtitle: String = "",
    onRetry: () -> Unit,
    secondaryActionLabel: String? = null,
    onSecondaryAction: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val clay = ClayTheme.colors
    Box(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 24.dp, vertical = 32.dp),
        contentAlignment = Alignment.Center
    ) {
        ClayContainer(
            modifier = Modifier.fillMaxWidth(),
            radius = 22.dp,
            depth = 0.85f,
            color = clay.surfaceElevated,
            contentPadding = PaddingValues(horizontal = 24.dp, vertical = 26.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = accentColor,
                    modifier = Modifier.size(42.dp)
                )
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = title,
                    color = clay.textPrimary,
                    fontSize = 15.5.sp,
                    fontWeight = FontWeight.ExtraBold,
                    textAlign = TextAlign.Center
                )
                if (subtitle.isNotBlank()) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = subtitle,
                        color = clay.textSecondary,
                        fontSize = 12.5.sp,
                        textAlign = TextAlign.Center
                    )
                }
                Spacer(modifier = Modifier.height(16.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    ClayPillChip(
                        label = "Retry",
                        icon = Icons.Rounded.Refresh,
                        selected = true,
                        accentColor = accentColor,
                        borderRadius = 12.dp,
                        onClick = onRetry,
                        modifier = Modifier.testTag("mobile_tab_retry_button")
                    )
                    if (!secondaryActionLabel.isNullOrBlank() && onSecondaryAction != null) {
                        ClayPillChip(
                            label = secondaryActionLabel,
                            selected = false,
                            accentColor = accentColor,
                            borderRadius = 12.dp,
                            onClick = onSecondaryAction,
                            modifier = Modifier.testTag("mobile_tab_fallback_button")
                        )
                    }
                }
            }
        }
    }
}

