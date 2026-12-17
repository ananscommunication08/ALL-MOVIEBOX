package com.example.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DownloadForOffline
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.theme.ClayColors
import com.example.ui.theme.ClayPalette
import com.example.ui.theme.ClayTheme
import com.example.ui.theme.clayCrimsonOrb
import com.example.ui.theme.clayPastelPill
import com.example.ui.theme.clayPuffy
import com.example.ui.theme.statusBarPaddingIfNoMiniPlayer
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun NoInternetAnimatedView(
    onRetry: () -> Unit,
    onOpenDownloads: () -> Unit,
    isTvDevice: Boolean = false,
    modifier: Modifier = Modifier
) {
    val clay = ClayTheme.colors
    var retrySpinTrigger by remember { mutableStateOf(false) }
    var targetSpinAngle by remember { mutableFloatStateOf(0f) }
    val spinRotation by animateFloatAsState(
        targetValue = targetSpinAngle,
        animationSpec = tween(durationMillis = 550, easing = FastOutSlowInEasing),
        label = "retry_spin"
    )

    LaunchedEffect(retrySpinTrigger) {
        if (retrySpinTrigger) {
            delay(600)
            retrySpinTrigger = false
        }
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        clay.canvas,
                        lerp(clay.canvas, clay.canvasDeep, 0.55f),
                        clay.canvas
                    )
                )
            )
            .statusBarPaddingIfNoMiniPlayer()
            .navigationBarsPadding()
            .testTag("no_internet_view")
    ) {
        val isCompactHeight = maxHeight < 580.dp
        val isNarrowWidth = maxWidth < 340.dp
        val illustrationSize = when {
            isTvDevice -> 270.dp
            isCompactHeight -> 200.dp
            maxWidth >= 560.dp -> 290.dp
            else -> 252.dp
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Column(
                modifier = Modifier.widthIn(max = 480.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Status Pill Badge
                Row(
                    modifier = Modifier
                        .clayPastelPill(
                            clay = clay,
                            pastelColor = if (clay.isDark) Color(0xFF35213B) else ClayPalette.CoralPinkLight,
                            depth = 0.65f
                        )
                        .padding(horizontal = 14.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.WifiOff,
                        contentDescription = null,
                        tint = if (clay.isDark) ClayPalette.CoralPinkLight else ClayPalette.MovieBoxRedDark,
                        modifier = Modifier.size(15.dp)
                    )
                    Text(
                        text = stringResource(R.string.no_internet_badge),
                        color = if (clay.isDark) Color(0xFFFFD8E3) else ClayPalette.PlayerPlum,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = 0.2.sp
                    )
                }

                Spacer(modifier = Modifier.height(if (isCompactHeight) 10.dp else 16.dp))

                // Custom Jetpack Compose Vector Illustration (matches Man Having No Network animation)
                NoInternetCharacterIllustration(
                    clay = clay,
                    modifier = Modifier.size(illustrationSize)
                )

                Spacer(modifier = Modifier.height(if (isCompactHeight) 10.dp else 16.dp))

                Text(
                    text = stringResource(R.string.no_internet_title),
                    color = clay.textPrimary,
                    fontSize = if (isCompactHeight) 20.sp else 23.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = (-0.4).sp,
                    textAlign = TextAlign.Center
                )

                Spacer(modifier = Modifier.height(8.dp))

                Text(
                    text = stringResource(R.string.no_internet_subtitle),
                    color = clay.textSecondary,
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    lineHeight = 20.sp,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 8.dp)
                )

                Spacer(modifier = Modifier.height(if (isCompactHeight) 18.dp else 24.dp))

                if (isNarrowWidth) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        RetryActionButton(
                            spinRotation = spinRotation,
                            isTvDevice = isTvDevice,
                            onClick = {
                                targetSpinAngle += 360f
                                retrySpinTrigger = true
                                onRetry()
                            },
                            modifier = Modifier.fillMaxWidth()
                        )
                        DownloadsActionButton(
                            clay = clay,
                            isTvDevice = isTvDevice,
                            onClick = onOpenDownloads,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RetryActionButton(
                            spinRotation = spinRotation,
                            isTvDevice = isTvDevice,
                            onClick = {
                                targetSpinAngle += 360f
                                retrySpinTrigger = true
                                onRetry()
                            },
                            modifier = Modifier.weight(1f)
                        )
                        DownloadsActionButton(
                            clay = clay,
                            isTvDevice = isTvDevice,
                            onClick = onOpenDownloads,
                            modifier = Modifier.weight(1.15f)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun RetryActionButton(
    spinRotation: Float,
    isTvDevice: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    var isFocused by remember { mutableStateOf(false) }
    val pressScale by animateFloatAsState(
        targetValue = when {
            isPressed -> 0.96f
            isFocused -> 1.03f
            else -> 1f
        },
        animationSpec = tween(120),
        label = "retry_btn_scale"
    )

    Box(
        modifier = modifier
            .heightIn(min = 50.dp)
            .scale(pressScale)
            .then(
                if (isTvDevice && isFocused) {
                    Modifier.border(2.dp, Color.White, RoundedCornerShape(26.dp))
                } else {
                    Modifier
                }
            )
            .clayCrimsonOrb(radius = 26.dp)
            .onFocusChanged { isFocused = it.isFocused }
            .focusable(enabled = isTvDevice)
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(color = Color.White.copy(alpha = 0.25f)),
                role = Role.Button,
                onClick = onClick
            )
            .padding(horizontal = 18.dp, vertical = 12.dp)
            .testTag("no_internet_retry_button"),
        contentAlignment = Alignment.Center
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.Refresh,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier
                    .size(19.dp)
                    .rotate(spinRotation)
            )
            Text(
                text = stringResource(R.string.no_internet_retry),
                color = Color.White,
                fontSize = 14.5.sp,
                fontWeight = FontWeight.ExtraBold,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun DownloadsActionButton(
    clay: ClayColors,
    isTvDevice: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    var isFocused by remember { mutableStateOf(false) }
    val pressScale by animateFloatAsState(
        targetValue = when {
            isPressed -> 0.96f
            isFocused -> 1.03f
            else -> 1f
        },
        animationSpec = tween(120),
        label = "downloads_btn_scale"
    )

    Surface(
        shape = RoundedCornerShape(26.dp),
        color = clay.surfaceElevated,
        border = BorderStroke(
            width = if (isTvDevice && isFocused) 2.dp else 1.dp,
            color = if (isTvDevice && isFocused) ClayPalette.Blue else clay.specularBorder
        ),
        shadowElevation = 6.dp,
        modifier = modifier
            .heightIn(min = 50.dp)
            .scale(pressScale)
            .clayPuffy(clay = clay, color = clay.surfaceElevated, radius = 26.dp, depth = 0.85f)
            .onFocusChanged { isFocused = it.isFocused }
            .focusable(enabled = isTvDevice)
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(),
                role = Role.Button,
                onClick = onClick
            )
            .testTag("no_internet_downloads_button")
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 12.dp),
            contentAlignment = Alignment.Center
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.DownloadForOffline,
                    contentDescription = null,
                    tint = if (clay.isDark) ClayPalette.PastelBlue else ClayPalette.Blue,
                    modifier = Modifier.size(19.dp)
                )
                Text(
                    text = stringResource(R.string.no_internet_downloads),
                    color = clay.textPrimary,
                    fontSize = 14.5.sp,
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
private fun NoInternetCharacterIllustration(
    clay: ClayColors,
    modifier: Modifier = Modifier
) {
    val infiniteTransition = rememberInfiniteTransition(label = "no_internet_scene")

    // Main choreography timeline (3.4s cycle matching video 00:00 -> 00:01 -> 00:02 reveal & hold)
    val cycleProgress by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 3400, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "cycle_progress"
    )

    // Continuous smooth breathing / floating motion
    val breathPhase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2800, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "breath_phase"
    )

    // Periodic leaf sway
    val leafPhase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 3800, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "leaf_phase"
    )

    val textMeasurer = rememberTextMeasurer()

    Canvas(modifier = modifier) {
        val minDim = minOf(size.width, size.height)
        val unit = minDim / 400f
        val offsetX = (size.width - minDim) / 2f
        val offsetY = (size.height - minDim) / 2f

        val breath = sin(breathPhase)
        val bodyBob = breath * 2.6f
        val phoneTiltOsc = cos(breathPhase) * 1.4f
        val leafSwayA = sin(leafPhase) * 3.2f
        val leafSwayB = cos(leafPhase) * 2.8f

        // Natural eye blink around cycleProgress 0.48..0.54
        val blinkScale = when {
            cycleProgress in 0.48f..0.51f -> {
                val t = (cycleProgress - 0.48f) / 0.03f
                1f - t * 0.88f
            }
            cycleProgress in 0.51f..0.54f -> {
                val t = (cycleProgress - 0.51f) / 0.03f
                0.12f + t * 0.88f
            }
            else -> 1f
        }

        // Theme-adaptive scene palette
        val blobColor = if (clay.isDark) {
            lerp(clay.surface, clay.surfaceElevated, 0.42f)
        } else {
            lerp(clay.canvasDeep, Color(0xFFE9ECF5), 0.55f)
        }
        val floorShadowColor = if (clay.isDark) {
            Color(0xFF0A0C18).copy(alpha = 0.72f)
        } else {
            Color(0xFF8BB7DD).copy(alpha = 0.58f)
        }
        val floorHighlightRim = if (clay.isDark) {
            Color(0xFF2B3558).copy(alpha = 0.35f)
        } else {
            Color.Transparent
        }

        val leafDarkNavy = if (clay.isDark) Color(0xFF17314E) else Color(0xFF12233B)
        val leafDeepTeal = if (clay.isDark) Color(0xFF0E4B5E) else Color(0xFF0D3A4B)
        val leafBrightTeal = if (clay.isDark) Color(0xFF14999D) else Color(0xFF107E82)
        val leafVeinColor = if (clay.isDark) Color(0xFF43B5C4).copy(alpha = 0.55f) else Color(0xFF2D658A).copy(alpha = 0.65f)

        val shoeColor = if (clay.isDark) Color(0xFF111524) else Color(0xFF182235)
        val shoeSoleColor = if (clay.isDark) Color(0xFF4C5573) else Color(0xFF33415C)
        val pantLeftColor = Color(0xFF0B5CE5)
        val pantRightColor = Color(0xFF1E75FF)
        val pantCreaseColor = Color(0xFF073FA3)
        val sweaterColor = if (clay.isDark) Color(0xFF1C354D) else Color(0xFF162A3C)
        val sweaterHighlight = if (clay.isDark) Color(0xFF2B4C6B) else Color(0xFF233F59)
        val sweaterCuff = if (clay.isDark) Color(0xFF32597C) else Color(0xFF284866)
        val skinColor = Color(0xFFEC7A60)
        val skinShadow = Color(0xFFD76048)
        val blushColor = Color(0xFFDF5645).copy(alpha = 0.55f)
        val hairColor = Color(0xFF182235)

        val phoneFrameColor = if (clay.isDark) Color(0xFF1E2434) else Color(0xFF202632)
        val phoneBorderColor = if (clay.isDark) Color(0xFF525E7D) else Color(0xFF343D4F)
        val phoneScreenColor = if (clay.isDark) Color(0xFFF3F6FF) else Color(0xFFFFFFFF)

        withTransform({
            translate(left = offsetX, top = offsetY)
            scale(scaleX = unit, scaleY = unit, pivot = Offset.Zero)
        }) {
            // 1. Soft Organic Backdrop Blob
            val blobPath = Path().apply {
                moveTo(205f, 52f)
                cubicTo(278f, 48f, 342f, 96f, 336f, 168f)
                cubicTo(332f, 212f, 348f, 248f, 332f, 294f)
                cubicTo(314f, 336f, 258f, 342f, 198f, 340f)
                cubicTo(132f, 338f, 76f, 326f, 66f, 266f)
                cubicTo(58f, 216f, 74f, 174f, 78f, 134f)
                cubicTo(84f, 84f, 138f, 55f, 205f, 52f)
                close()
            }
            drawPath(path = blobPath, color = blobColor)

            // 2. Elliptical Ground Shadow
            drawOval(
                color = floorShadowColor,
                topLeft = Offset(58f, 332f),
                size = Size(284f, 22f)
            )
            if (clay.isDark) {
                drawOval(
                    color = floorHighlightRim,
                    topLeft = Offset(58f, 332f),
                    size = Size(284f, 22f),
                    style = Stroke(width = 1.5f)
                )
            }

            // 3. Left Botanical Leaf (behind hip & legs)
            rotate(degrees = leafSwayA, pivot = Offset(124f, 336f)) {
                val leftLeaf = Path().apply {
                    moveTo(124f, 336f)
                    cubicTo(95f, 322f, 66f, 292f, 72f, 256f)
                    cubicTo(98f, 262f, 122f, 294f, 124f, 336f)
                    close()
                }
                drawPath(path = leftLeaf, color = leafDarkNavy)
                // Midrib + veins
                drawLine(
                    color = leafVeinColor,
                    start = Offset(121f, 333f),
                    end = Offset(79f, 267f),
                    strokeWidth = 2f,
                    cap = StrokeCap.Round
                )
                drawLine(
                    color = leafVeinColor,
                    start = Offset(104f, 306f),
                    end = Offset(86f, 299f),
                    strokeWidth = 1.5f,
                    cap = StrokeCap.Round
                )
                drawLine(
                    color = leafVeinColor,
                    start = Offset(94f, 290f),
                    end = Offset(96f, 274f),
                    strokeWidth = 1.5f,
                    cap = StrokeCap.Round
                )
            }

            // 4. Right Botanical Leaves (behind phone bottom-right)
            rotate(degrees = -leafSwayB, pivot = Offset(286f, 338f)) {
                val rightTallLeaf = Path().apply {
                    moveTo(278f, 338f)
                    cubicTo(266f, 276f, 292f, 220f, 326f, 200f)
                    cubicTo(342f, 240f, 326f, 302f, 286f, 338f)
                    close()
                }
                drawPath(path = rightTallLeaf, color = leafDeepTeal)
                drawLine(
                    color = leafVeinColor,
                    start = Offset(283f, 332f),
                    end = Offset(320f, 212f),
                    strokeWidth = 2f,
                    cap = StrokeCap.Round
                )
            }

            rotate(degrees = leafSwayB * 1.15f, pivot = Offset(284f, 338f)) {
                val rightFrontLeaf = Path().apply {
                    moveTo(282f, 338f)
                    cubicTo(294f, 288f, 324f, 258f, 352f, 248f)
                    cubicTo(356f, 288f, 334f, 326f, 288f, 338f)
                    close()
                }
                drawPath(path = rightFrontLeaf, color = leafBrightTeal)
                drawLine(
                    color = Color.White.copy(alpha = 0.28f),
                    start = Offset(287f, 334f),
                    end = Offset(343f, 258f),
                    strokeWidth = 1.8f,
                    cap = StrokeCap.Round
                )
                drawLine(
                    color = Color.White.copy(alpha = 0.24f),
                    start = Offset(312f, 303f),
                    end = Offset(308f, 284f),
                    strokeWidth = 1.4f,
                    cap = StrokeCap.Round
                )
                drawLine(
                    color = Color.White.copy(alpha = 0.24f),
                    start = Offset(326f, 284f),
                    end = Offset(342f, 287f),
                    strokeWidth = 1.4f,
                    cap = StrokeCap.Round
                )
            }

            // 5. Character Legs & Shoes (grounded softly on shadow)
            // Left Shoe
            val leftShoePath = Path().apply {
                moveTo(143f, 324f)
                lineTo(146f, 338f)
                cubicTo(146f, 341f, 138f, 342f, 128f, 342f)
                lineTo(106f, 342f)
                cubicTo(97f, 342f, 97f, 335f, 106f, 332f)
                lineTo(125f, 324f)
                close()
            }
            drawPath(path = leftShoePath, color = shoeColor)
            drawLine(
                color = shoeSoleColor,
                start = Offset(102f, 341f),
                end = Offset(145f, 341f),
                strokeWidth = 2f,
                cap = StrokeCap.Round
            )

            // Right Shoe
            val rightShoePath = Path().apply {
                moveTo(153f, 324f)
                lineTo(171f, 324f)
                lineTo(192f, 332f)
                cubicTo(201f, 335f, 200f, 342f, 191f, 342f)
                lineTo(162f, 342f)
                cubicTo(154f, 342f, 151f, 341f, 151f, 337f)
                close()
            }
            drawPath(path = rightShoePath, color = shoeColor)
            drawLine(
                color = shoeSoleColor,
                start = Offset(152f, 341f),
                end = Offset(196f, 341f),
                strokeWidth = 2f,
                cap = StrokeCap.Round
            )

            // Wide Royal-Blue Trousers (with subtle hip bob)
            withTransform({
                translate(top = bodyBob * 0.35f)
            }) {
                // Left Pant Leg
                val leftLeg = Path().apply {
                    moveTo(114f, 224f)
                    lineTo(148f, 224f)
                    lineTo(146f, 328f)
                    lineTo(116f, 328f)
                    cubicTo(114f, 294f, 112f, 256f, 114f, 224f)
                    close()
                }
                drawPath(path = leftLeg, color = pantLeftColor)

                // Right Pant Leg
                val rightLeg = Path().apply {
                    moveTo(146f, 224f)
                    lineTo(182f, 224f)
                    cubicTo(186f, 260f, 185f, 296f, 182f, 328f)
                    lineTo(150f, 328f)
                    lineTo(148f, 252f)
                    close()
                }
                drawPath(path = rightLeg, color = pantRightColor)

                // Center crease & pocket detailing
                drawLine(
                    color = pantCreaseColor,
                    start = Offset(147f, 232f),
                    end = Offset(148f, 260f),
                    strokeWidth = 2f,
                    cap = StrokeCap.Round
                )
                drawLine(
                    color = pantCreaseColor,
                    start = Offset(128f, 232f),
                    end = Offset(130f, 324f),
                    strokeWidth = 1.4f,
                    cap = StrokeCap.Round
                )
                drawLine(
                    color = pantCreaseColor.copy(alpha = 0.7f),
                    start = Offset(164f, 234f),
                    end = Offset(166f, 324f),
                    strokeWidth = 1.4f,
                    cap = StrokeCap.Round
                )
            }

            // 6. Upper Body (Torso, Sweater, Head, Hair, Right Back Sleeve)
            withTransform({
                translate(top = bodyBob)
            }) {
                // Right arm reaching behind phone
                val rightBackSleeve = Path().apply {
                    moveTo(166f, 138f)
                    cubicTo(192f, 144f, 206f, 168f, 212f, 198f)
                    lineTo(180f, 208f)
                    lineTo(166f, 168f)
                    close()
                }
                drawPath(path = rightBackSleeve, color = sweaterColor)

                // Sweater Torso
                val torsoPath = Path().apply {
                    moveTo(118f, 134f)
                    cubicTo(132f, 128f, 160f, 128f, 174f, 135f)
                    cubicTo(184f, 144f, 186f, 184f, 183f, 226f)
                    lineTo(113f, 226f)
                    cubicTo(109f, 190f, 108f, 150f, 118f, 134f)
                    close()
                }
                drawPath(path = torsoPath, color = sweaterColor)

                // Subtle chest highlight & sweater hem band
                drawRoundRect(
                    color = sweaterHighlight.copy(alpha = 0.55f),
                    topLeft = Offset(122f, 140f),
                    size = Size(32f, 36f),
                    cornerRadius = CornerRadius(14f, 14f)
                )
                drawRoundRect(
                    color = sweaterCuff,
                    topLeft = Offset(112f, 218f),
                    size = Size(72f, 10f),
                    cornerRadius = CornerRadius(4f, 4f)
                )
                // Collar band
                drawArc(
                    color = sweaterCuff,
                    startAngle = 15f,
                    sweepAngle = 150f,
                    useCenter = false,
                    topLeft = Offset(132f, 126f),
                    size = Size(30f, 14f),
                    style = Stroke(width = 4.5f, cap = StrokeCap.Round)
                )

                // Neck
                drawRoundRect(
                    color = skinShadow,
                    topLeft = Offset(139f, 110f),
                    size = Size(16f, 23f),
                    cornerRadius = CornerRadius(7f, 7f)
                )

                // Left Ear
                drawCircle(
                    color = skinShadow,
                    radius = 6f,
                    center = Offset(128f, 96f)
                )
                drawArc(
                    color = Color(0xFFB34432),
                    startAngle = 110f,
                    sweepAngle = 140f,
                    useCenter = false,
                    topLeft = Offset(124f, 92f),
                    size = Size(7f, 8f),
                    style = Stroke(width = 1.4f, cap = StrokeCap.Round)
                )

                // Head
                drawOval(
                    color = skinColor,
                    topLeft = Offset(129f, 72f),
                    size = Size(38f, 44f)
                )

                // Hair (tousled dark cap with bangs & sideburn)
                val hairPath = Path().apply {
                    moveTo(127f, 92f)
                    cubicTo(123f, 74f, 134f, 59f, 150f, 60f)
                    cubicTo(165f, 61f, 173f, 73f, 168f, 87f)
                    cubicTo(164f, 79f, 156f, 77f, 148f, 79f)
                    cubicTo(141f, 80f, 136f, 84f, 134f, 92f)
                    lineTo(131f, 95f)
                    close()
                }
                drawPath(path = hairPath, color = hairColor)
                // Little hair flip at crown
                val hairFlip = Path().apply {
                    moveTo(138f, 63f)
                    cubicTo(144f, 55f, 156f, 56f, 161f, 63f)
                    close()
                }
                drawPath(path = hairFlip, color = hairColor)

                // Blush spots
                drawOval(
                    color = blushColor,
                    topLeft = Offset(137f, 97f),
                    size = Size(7f, 4.5f)
                )
                drawOval(
                    color = blushColor,
                    topLeft = Offset(157f, 97f),
                    size = Size(6.5f, 4.5f)
                )

                // Eyebrows
                drawLine(
                    color = hairColor,
                    start = Offset(141f, 86f),
                    end = Offset(147f, 85f),
                    strokeWidth = 2f,
                    cap = StrokeCap.Round
                )
                drawLine(
                    color = hairColor,
                    start = Offset(156f, 85f),
                    end = Offset(162f, 86f),
                    strokeWidth = 2f,
                    cap = StrokeCap.Round
                )

                // Animated Blinking Eyes
                drawOval(
                    color = hairColor,
                    topLeft = Offset(143f, 90f + (1f - blinkScale) * 2f),
                    size = Size(3.6f, 4.6f * blinkScale)
                )
                drawOval(
                    color = hairColor,
                    topLeft = Offset(157f, 90f + (1f - blinkScale) * 2f),
                    size = Size(3.6f, 4.6f * blinkScale)
                )

                // Cute Nose & Calm/Confused Mouth
                val nosePath = Path().apply {
                    moveTo(152f, 90f)
                    lineTo(154f, 96f)
                    lineTo(150.5f, 97f)
                }
                drawPath(
                    path = nosePath,
                    color = Color(0xFFBC4A38),
                    style = Stroke(width = 1.6f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                )
                drawArc(
                    color = Color(0xFF9F3B2B),
                    startAngle = 15f,
                    sweepAngle = 150f,
                    useCenter = false,
                    topLeft = Offset(147f, 102f),
                    size = Size(8f, 4f),
                    style = Stroke(width = 1.6f, cap = StrokeCap.Round)
                )
            }

            // 7. Oversized Tilted Smartphone + Animated NO NETWORK Card + Gripping Hands
            val phonePivot = Offset(228f, 206f)
            val phoneAngle = -7.5f + phoneTiltOsc

            withTransform({
                translate(top = bodyBob * 0.85f)
                rotate(degrees = phoneAngle, pivot = phonePivot)
            }) {
                val phoneLeft = 171f
                val phoneTop = 104f
                val phoneWidth = 114f
                val phoneHeight = 198f

                // Subtle drop shadow behind phone
                drawRoundRect(
                    color = Color.Black.copy(alpha = if (clay.isDark) 0.42f else 0.14f),
                    topLeft = Offset(phoneLeft + 5f, phoneTop + 6f),
                    size = Size(phoneWidth, phoneHeight),
                    cornerRadius = CornerRadius(17f, 17f)
                )

                // Outer Phone Chassis
                drawRoundRect(
                    color = phoneFrameColor,
                    topLeft = Offset(phoneLeft, phoneTop),
                    size = Size(phoneWidth, phoneHeight),
                    cornerRadius = CornerRadius(17f, 17f)
                )
                drawRoundRect(
                    color = phoneBorderColor,
                    topLeft = Offset(phoneLeft, phoneTop),
                    size = Size(phoneWidth, phoneHeight),
                    cornerRadius = CornerRadius(17f, 17f),
                    style = Stroke(width = 1.8f)
                )

                // Inner Crisp Screen
                val screenLeft = phoneLeft + 7.5f
                val screenTop = phoneTop + 8.5f
                val screenWidth = phoneWidth - 15f
                val screenHeight = phoneHeight - 17f
                drawRoundRect(
                    color = phoneScreenColor,
                    topLeft = Offset(screenLeft, screenTop),
                    size = Size(screenWidth, screenHeight),
                    cornerRadius = CornerRadius(11f, 11f)
                )

                // Top Notch Cutout
                drawRoundRect(
                    color = phoneFrameColor,
                    topLeft = Offset(phoneLeft + (phoneWidth - 36f) / 2f, screenTop - 1f),
                    size = Size(36f, 8f),
                    cornerRadius = CornerRadius(4f, 4f)
                )

                // 3 Status Dots at Top-Right of Screen (Green, Amber, Red)
                val dotsY = screenTop + 13f
                drawCircle(
                    color = Color(0xFF22C55E),
                    radius = 2.6f,
                    center = Offset(screenLeft + screenWidth - 22f, dotsY)
                )
                drawCircle(
                    color = Color(0xFFF59E0B),
                    radius = 2.6f,
                    center = Offset(screenLeft + screenWidth - 15f, dotsY)
                )
                drawCircle(
                    color = Color(0xFFEF4444),
                    radius = 2.6f,
                    center = Offset(screenLeft + screenWidth - 8f, dotsY)
                )

                // Animated Screen Content:
                // 0.00..0.18: Blank white screen with faint searching dots (matches 00:00 frame)
                // 0.18..0.34: Elastic pop-in + micro wobble of "NO NETWORK" framed badge (matches 00:01)
                // 0.34..0.88: Sharp "NO NETWORK" badge with gentle breathing (matches 00:02)
                // 0.88..1.00: Smooth tuck back to white screen for seamless loop
                val badgeCenterX = screenLeft + screenWidth / 2f
                val badgeCenterY = screenTop + screenHeight * 0.44f

                if (cycleProgress < 0.22f || cycleProgress > 0.90f) {
                    // Subtle signal-search pulsing dots on blank white screen
                    val pulseAlpha = ((sin(cycleProgress * 22f) + 1f) * 0.25f + 0.15f).coerceIn(0.15f, 0.65f)
                    for (i in -1..1) {
                        drawCircle(
                            color = Color(0xFF94A3B8).copy(alpha = pulseAlpha),
                            radius = 3.2f,
                            center = Offset(badgeCenterX + i * 11f, badgeCenterY)
                        )
                    }
                }

                val badgeAnimState = computeBadgeRevealState(cycleProgress)
                if (badgeAnimState.alpha > 0.01f && badgeAnimState.scale > 0.01f) {
                    drawNoNetworkScreenBadge(
                        center = Offset(badgeCenterX + badgeAnimState.offsetX, badgeCenterY),
                        badgeScale = badgeAnimState.scale,
                        badgeTilt = badgeAnimState.tiltDegrees,
                        alpha = badgeAnimState.alpha,
                        textMeasurer = textMeasurer
                    )
                }

                // Right Hand Fingers gripping right edge of phone
                for (i in 0..3) {
                    val fy = phoneTop + 90f + i * 8.2f
                    drawOval(
                        color = skinColor,
                        topLeft = Offset(phoneLeft + phoneWidth - 5f, fy),
                        size = Size(12.5f, 7.2f)
                    )
                    drawOval(
                        color = skinShadow.copy(alpha = 0.45f),
                        topLeft = Offset(phoneLeft + phoneWidth - 5f, fy),
                        size = Size(12.5f, 7.2f),
                        style = Stroke(width = 0.9f)
                    )
                }
            }

            // 8. Left Foreground Bent Arm + Hand gripping left side of phone
            withTransform({
                translate(top = bodyBob)
            }) {
                val leftArmPath = Path().apply {
                    moveTo(114f, 138f)
                    cubicTo(94f, 154f, 94f, 198f, 114f, 206f)
                    lineTo(156f, 205f)
                    lineTo(156f, 185f)
                    lineTo(123f, 184f)
                    cubicTo(118f, 174f, 119f, 156f, 126f, 146f)
                    close()
                }
                drawPath(path = leftArmPath, color = sweaterHighlight)
                // Cuff at wrist
                drawRoundRect(
                    color = sweaterCuff,
                    topLeft = Offset(152f, 184f),
                    size = Size(8f, 22f),
                    cornerRadius = CornerRadius(3f, 3f)
                )
                // Palm & 4 rounded fingers gripping left edge of phone
                drawOval(
                    color = skinColor,
                    topLeft = Offset(158f, 185f),
                    size = Size(19f, 20f)
                )
                for (i in 0..3) {
                    drawOval(
                        color = skinColor,
                        topLeft = Offset(168f, 184f + i * 5.2f),
                        size = Size(12f, 5f)
                    )
                    drawOval(
                        color = skinShadow.copy(alpha = 0.45f),
                        topLeft = Offset(168f, 184f + i * 5.2f),
                        size = Size(12f, 5f),
                        style = Stroke(width = 0.8f)
                    )
                }
            }
        }
    }
}

private data class BadgeRevealState(
    val scale: Float,
    val offsetX: Float,
    val tiltDegrees: Float,
    val alpha: Float
)

private fun computeBadgeRevealState(t: Float): BadgeRevealState {
    return when {
        t < 0.16f -> BadgeRevealState(0f, 0f, 0f, 0f)
        t < 0.34f -> {
            // Elastic overshoot pop-in + slight slide from right like video frame 00:01 -> 00:02
            val p = (t - 0.16f) / 0.18f
            val overshoot = 1f - (1f - p) * (1f - p) * cos(p * 3.8f)
            val wobble = sin(p * 3f * PI.toFloat()) * (1f - p) * 3.2f
            BadgeRevealState(
                scale = overshoot.coerceIn(0f, 1.14f),
                offsetX = (1f - p) * 14f,
                tiltDegrees = wobble,
                alpha = (p * 1.4f).coerceIn(0f, 1f)
            )
        }
        t < 0.86f -> {
            // Crisp steady badge with subtle pulse
            val p = (t - 0.34f) / 0.52f
            val gentlePulse = 1f + sin(p * 2f * PI.toFloat()) * 0.025f
            BadgeRevealState(
                scale = gentlePulse,
                offsetX = 0f,
                tiltDegrees = 0f,
                alpha = 1f
            )
        }
        t < 0.96f -> {
            val p = (t - 0.86f) / 0.10f
            BadgeRevealState(
                scale = (1f - p * 0.85f).coerceAtLeast(0f),
                offsetX = -p * 6f,
                tiltDegrees = 0f,
                alpha = (1f - p).coerceAtLeast(0f)
            )
        }
        else -> BadgeRevealState(0f, 0f, 0f, 0f)
    }
}

private fun DrawScope.drawNoNetworkScreenBadge(
    center: Offset,
    badgeScale: Float,
    badgeTilt: Float,
    alpha: Float,
    textMeasurer: TextMeasurer
) {
    val cardW = 80f
    val cardH = 48f
    val cardLeft = center.x - cardW / 2f
    val cardTop = center.y - cardH / 2f

    withTransform({
        rotate(degrees = badgeTilt, pivot = center)
        scale(scaleX = badgeScale, scaleY = badgeScale, pivot = center)
    }) {
        // White pill card with vibrant blue outline (matching video frame 00:02)
        drawRoundRect(
            color = Color.White.copy(alpha = alpha),
            topLeft = Offset(cardLeft, cardTop),
            size = Size(cardW, cardH),
            cornerRadius = CornerRadius(7.5f, 7.5f)
        )
        drawRoundRect(
            color = Color(0xFF2563EB).copy(alpha = alpha),
            topLeft = Offset(cardLeft, cardTop),
            size = Size(cardW, cardH),
            cornerRadius = CornerRadius(7.5f, 7.5f),
            style = Stroke(width = 2.4f)
        )

        val noLayout = textMeasurer.measure(
            text = "NO",
            maxLines = 1,
            softWrap = false,
            style = TextStyle(
                color = Color(0xFFE1261C).copy(alpha = alpha),
                fontSize = 20f.toSp(),
                fontWeight = FontWeight.Black,
                letterSpacing = 0.8f.toSp()
            )
        )
        val networkLayout = textMeasurer.measure(
            text = "NETWORK",
            maxLines = 1,
            softWrap = false,
            style = TextStyle(
                color = Color(0xFF162A3C).copy(alpha = alpha),
                fontSize = 12f.toSp(),
                fontWeight = FontWeight.Black,
                letterSpacing = 0.3f.toSp()
            )
        )

        val lineGap = -2f
        val totalTextH = noLayout.size.height + networkLayout.size.height + lineGap
        val startY = center.y - totalTextH / 2f

        drawText(
            textLayoutResult = noLayout,
            topLeft = Offset(
                x = center.x - noLayout.size.width / 2f,
                y = startY
            )
        )
        drawText(
            textLayoutResult = networkLayout,
            topLeft = Offset(
                x = center.x - networkLayout.size.width / 2f,
                y = startY + noLayout.size.height + lineGap
            )
        )
    }
}
