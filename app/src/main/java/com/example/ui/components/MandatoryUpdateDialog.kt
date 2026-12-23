package com.example.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.updater.AppUpdateInfo
import com.example.ui.theme.ClayTheme
import com.example.ui.theme.NunitoFontFamily

// Signature palette matched to the rocket upgrade illustration
private val NightSkyColor = Color(0xFF1A1B4B)
private val InkOutlineColor = Color(0xFF0C0E2B)
private val RocketTealColor = Color(0xFF68C5BC)
private val RocketCreamColor = Color(0xFFFDF6C8)
private val PortholeAmberColor = Color(0xFFE79A36)
private val StarCreamColor = Color(0xFFFAF2BD)
private val CloudShadowColor = Color(0xFF3E3A3C)
private val UpdateTitleColor = Color(0xFF3E3E42)
private val UpdateBodyColor = Color(0xFF8C8C93)
private val UpdateDividerColor = Color(0xFFE8E8EC)
private val UpgradeButtonGreen = Color(0xFF28B98B)

private val CardCornerRadius = 10.dp
private val RocketTopOverflow = 56.dp
private val RocketEndOverflow = 28.dp
private val SkyHeaderHeight = 200.dp

@Composable
fun MandatoryUpdateDialog(
    updateInfo: AppUpdateInfo,
    onOpenUpdateLink: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(enabled = true) { }

    val clay = ClayTheme.colors
    val blockInteractionSource = remember { MutableInteractionSource() }
    val upgradeInteractionSource = remember { MutableInteractionSource() }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = if (clay.isDark) 0.78f else 0.58f))
            .clickable(
                interactionSource = blockInteractionSource,
                indication = null,
                onClick = { }
            )
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent()
                        event.changes.forEach { it.consume() }
                    }
                }
            }
            .testTag("mandatory_update_overlay"),
        contentAlignment = Alignment.Center
    ) {
        // Outer wrapper reserves unclipped overflow space so the rocket breaks past the top-right edge.
        Box(
            modifier = Modifier
                .padding(horizontal = 24.dp)
                .fillMaxWidth()
                .widthIn(max = 336.dp)
        ) {
            // Card body (white rounded card matching the reference artwork)
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = RocketTopOverflow, end = RocketEndOverflow)
                    .testTag("mandatory_update_card"),
                shape = RoundedCornerShape(CardCornerRadius),
                color = Color.White,
                shadowElevation = 18.dp
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.Start
                ) {
                    // Space occupied by the starry sky + billowing clouds drawn above
                    Spacer(modifier = Modifier.height(SkyHeaderHeight))

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 26.dp)
                            .padding(top = 6.dp, bottom = 26.dp)
                    ) {
                        Text(
                            text = "Dear User",
                            fontFamily = NunitoFontFamily,
                            fontSize = 24.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = UpdateTitleColor,
                            letterSpacing = (-0.2).sp
                        )

                        Spacer(modifier = Modifier.height(10.dp))

                        Text(
                            text = "For more features and a better user experience, please upgrade this app.",
                            fontFamily = NunitoFontFamily,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Medium,
                            color = UpdateBodyColor,
                            lineHeight = 22.sp
                        )

                        if (updateInfo.latestVersion.isNotBlank() &&
                            updateInfo.latestVersion != updateInfo.currentVersion
                        ) {
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = "v${updateInfo.currentVersion}  →  v${updateInfo.latestVersion}",
                                fontFamily = NunitoFontFamily,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = UpgradeButtonGreen
                            )
                        }

                        Spacer(modifier = Modifier.height(22.dp))

                        HorizontalDivider(
                            thickness = 1.dp,
                            color = UpdateDividerColor
                        )

                        Spacer(modifier = Modifier.height(22.dp))

                        Box(
                            modifier = Modifier.fillMaxWidth(),
                            contentAlignment = Alignment.Center
                        ) {
                            Box(
                                modifier = Modifier
                                    .widthIn(min = 172.dp)
                                    .height(48.dp)
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(UpgradeButtonGreen)
                                    .clickable(
                                        interactionSource = upgradeInteractionSource,
                                        indication = ripple(color = Color.White.copy(alpha = 0.25f)),
                                        role = Role.Button,
                                        onClick = onOpenUpdateLink
                                    )
                                    .semantics {
                                        contentDescription = "Upgrade app to version ${updateInfo.latestVersion}"
                                    }
                                    .padding(horizontal = 34.dp)
                                    .testTag("update_now_button"),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "UPGRADE",
                                    fontFamily = NunitoFontFamily,
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = Color.White,
                                    letterSpacing = 0.6.sp
                                )
                            }
                        }
                    }
                }
            }

            // Shared unclipped vector artwork: clipped sky/clouds + overflowing rocket
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(RocketTopOverflow + SkyHeaderHeight + 14.dp)
                    .align(Alignment.TopStart)
                    .semantics {
                        contentDescription = "Rocket illustration representing app upgrade"
                    }
            ) {
                val topPx = RocketTopOverflow.toPx()
                val endPx = RocketEndOverflow.toPx()
                val cardW = size.width - endPx
                val cornerPx = CardCornerRadius.toPx()
                val skyBottomPx = topPx + SkyHeaderHeight.toPx()

                // 1) Night sky + stars + shooting star + billowing clouds clipped to card top shape
                val cardHeaderClip = Path().apply {
                    addRoundRect(
                        RoundRect(
                            rect = Rect(0f, topPx, cardW, skyBottomPx + cornerPx),
                            topLeft = CornerRadius(cornerPx, cornerPx),
                            topRight = CornerRadius(cornerPx, cornerPx),
                            bottomLeft = CornerRadius.Zero,
                            bottomRight = CornerRadius.Zero
                        )
                    )
                }
                clipPath(cardHeaderClip) {
                    // Deep indigo-navy background
                    drawRect(
                        color = NightSkyColor,
                        topLeft = Offset(0f, topPx),
                        size = Size(cardW, skyBottomPx - topPx + 6f)
                    )

                    // Sparkle stars scattered across the night sky
                    drawFourPointStar(Offset(cardW * 0.16f, topPx + cardW * 0.09f), cardW * 0.017f)
                    drawFourPointStar(Offset(cardW * 0.22f, topPx + cardW * 0.19f), cardW * 0.022f)
                    drawFourPointStar(Offset(cardW * 0.13f, topPx + cardW * 0.26f), cardW * 0.014f)
                    drawFourPointStar(Offset(cardW * 0.31f, topPx + cardW * 0.39f), cardW * 0.013f)
                    drawFourPointStar(Offset(cardW * 0.50f, topPx + cardW * 0.20f), cardW * 0.014f)
                    drawFourPointStar(Offset(cardW * 0.56f, topPx + cardW * 0.41f), cardW * 0.018f)
                    drawFourPointStar(Offset(cardW * 0.67f, topPx + cardW * 0.06f), cardW * 0.016f)
                    drawFourPointStar(Offset(cardW * 0.94f, topPx + cardW * 0.47f), cardW * 0.016f)
                    drawFourPointStar(Offset(cardW * 0.91f, topPx + cardW * 0.57f), cardW * 0.027f)

                    val u = cardW / 280f

                    // Glowing diagonal shooting star
                    drawShootingStar(
                        head = Offset(cardW * 0.39f, topPx + cardW * 0.14f),
                        tail = Offset(cardW * 0.45f, topPx + cardW * 0.08f),
                        unit = u
                    )

                    // White comic exhaust blast emerging from the cloud pocket
                    drawExhaustBlast(
                        nozzleCenter = Offset(cardW * 0.76f, topPx + cardW * 0.30f),
                        cloudBase = Offset(cardW * 0.65f, topPx + cardW * 0.56f),
                        scale = u
                    )

                    // Billowing white cloud wave merging seamlessly into the white card body
                    val cBottom = skyBottomPx + 8f
                    val clouds = listOf(
                        Triple(cardW * 0.07f, topPx + cardW * 0.45f, cardW * 0.13f),
                        Triple(cardW * 0.18f, topPx + cardW * 0.49f, cardW * 0.12f),
                        Triple(cardW * 0.29f, topPx + cardW * 0.53f, cardW * 0.12f),
                        Triple(cardW * 0.40f, topPx + cardW * 0.51f, cardW * 0.11f),
                        Triple(cardW * 0.50f, topPx + cardW * 0.55f, cardW * 0.11f),
                        Triple(cardW * 0.60f, topPx + cardW * 0.59f, cardW * 0.11f),
                        Triple(cardW * 0.71f, topPx + cardW * 0.61f, cardW * 0.11f),
                        Triple(cardW * 0.81f, topPx + cardW * 0.64f, cardW * 0.09f),
                        Triple(cardW * 0.99f, topPx + cardW * 0.68f, cardW * 0.12f)
                    )
                    val cloudFillPath = Path().apply {
                        moveTo(-10f, cBottom)
                        lineTo(-10f, topPx + cardW * 0.41f)
                        lineTo(cardW * 0.12f, topPx + cardW * 0.43f)
                        lineTo(cardW * 0.34f, topPx + cardW * 0.48f)
                        lineTo(cardW * 0.64f, topPx + cardW * 0.55f)
                        lineTo(cardW * 0.88f, topPx + cardW * 0.65f)
                        lineTo(cardW + 10f, topPx + cardW * 0.62f)
                        lineTo(cardW + 10f, cBottom)
                        close()
                    }
                    drawPath(cloudFillPath, color = Color.White)
                    clouds.forEach { (cx, cy, r) ->
                        drawCircle(color = Color.White, radius = r, center = Offset(cx, cy))
                    }

                    // Bold tapered comic arcs along the cloud billows
                    drawCloudArc(
                        start = Offset(cardW * 0.34f, topPx + cardW * 0.51f),
                        ctrl = Offset(cardW * 0.42f, topPx + cardW * 0.49f),
                        end = Offset(cardW * 0.47f, topPx + cardW * 0.54f),
                        strokePx = 3.2f * u
                    )
                    drawCloudArc(
                        start = Offset(cardW * 0.49f, topPx + cardW * 0.55f),
                        ctrl = Offset(cardW * 0.56f, topPx + cardW * 0.54f),
                        end = Offset(cardW * 0.61f, topPx + cardW * 0.59f),
                        strokePx = 3.0f * u
                    )
                    drawCloudArc(
                        start = Offset(cardW * 0.58f, topPx + cardW * 0.62f),
                        ctrl = Offset(cardW * 0.64f, topPx + cardW * 0.61f),
                        end = Offset(cardW * 0.68f, topPx + cardW * 0.66f),
                        strokePx = 2.6f * u
                    )
                    drawCloudArc(
                        start = Offset(cardW * 0.68f, topPx + cardW * 0.63f),
                        ctrl = Offset(cardW * 0.76f, topPx + cardW * 0.63f),
                        end = Offset(cardW * 0.80f, topPx + cardW * 0.67f),
                        strokePx = 3.1f * u
                    )
                    drawCloudArc(
                        start = Offset(cardW * 0.45f, topPx + cardW * 0.46f),
                        ctrl = Offset(cardW * 0.48f, topPx + cardW * 0.40f),
                        end = Offset(cardW * 0.53f, topPx + cardW * 0.43f),
                        strokePx = 2.4f * u
                    )
                }

                // 2) Unclipped overflowing rocket angled up-right past the card corner
                val rocketScale = cardW / 280f
                val rocketPivot = Offset(
                    x = cardW * 0.88f,
                    y = topPx + cardW * 0.13f
                )
                withTransform({
                    translate(left = rocketPivot.x, top = rocketPivot.y)
                    rotate(degrees = 33f, pivot = Offset.Zero)
                    scale(scaleX = rocketScale, scaleY = rocketScale, pivot = Offset.Zero)
                }) {
                    drawStylizedRocket()
                }
            }
        }
    }
}

private fun DrawScope.drawFourPointStar(center: Offset, radius: Float) {
    val inner = radius * 0.28f
    val path = Path().apply {
        moveTo(center.x, center.y - radius)
        quadraticTo(center.x + inner * 0.35f, center.y - inner * 0.35f, center.x + radius, center.y)
        quadraticTo(center.x + inner * 0.35f, center.y + inner * 0.35f, center.x, center.y + radius)
        quadraticTo(center.x - inner * 0.35f, center.y + inner * 0.35f, center.x - radius, center.y)
        quadraticTo(center.x - inner * 0.35f, center.y - inner * 0.35f, center.x, center.y - radius)
        close()
    }
    drawPath(path, color = StarCreamColor)
}

private fun DrawScope.drawShootingStar(head: Offset, tail: Offset, unit: Float) {
    drawLine(
        brush = Brush.linearGradient(
            colors = listOf(Color.White, StarCreamColor.copy(alpha = 0.7f), Color.Transparent),
            start = head,
            end = tail
        ),
        start = head,
        end = tail,
        strokeWidth = 3.0f * unit,
        cap = StrokeCap.Round
    )
    drawCircle(
        color = StarCreamColor.copy(alpha = 0.32f),
        radius = 6.2f * unit,
        center = head
    )
    drawCircle(
        color = Color.White,
        radius = 2.5f * unit,
        center = head
    )
}

private fun DrawScope.drawCloudArc(
    start: Offset,
    ctrl: Offset,
    end: Offset,
    strokePx: Float
) {
    val path = Path().apply {
        moveTo(start.x, start.y)
        quadraticTo(ctrl.x, ctrl.y, end.x, end.y)
    }
    drawPath(
        path = path,
        color = CloudShadowColor,
        style = Stroke(
            width = strokePx,
            cap = StrokeCap.Round,
            join = StrokeJoin.Round
        )
    )
}

private fun DrawScope.drawExhaustBlast(
    nozzleCenter: Offset,
    cloudBase: Offset,
    scale: Float
) {
    val blast = Path().apply {
        moveTo(nozzleCenter.x - 10f * scale, nozzleCenter.y - 4f * scale)
        lineTo(cloudBase.x - 18f * scale, cloudBase.y + 8f * scale)
        lineTo(cloudBase.x - 5f * scale, cloudBase.y + 4f * scale)
        lineTo(nozzleCenter.x - 1f * scale, nozzleCenter.y + 12f * scale)
        lineTo(cloudBase.x + 8f * scale, cloudBase.y + 6f * scale)
        lineTo(cloudBase.x + 22f * scale, cloudBase.y + 14f * scale)
        lineTo(nozzleCenter.x + 11f * scale, nozzleCenter.y + 6f * scale)
        close()
    }
    drawPath(blast, color = Color.White)
}

/**
 * Draws the mint-teal & cream rocket centered around (0, 0) pointing straight UP.
 * Caller rotates & scales it to burst out of the card's top-right corner.
 */
private fun DrawScope.drawStylizedRocket() {
    val outlineStroke = Stroke(
        width = 6.2f,
        cap = StrokeCap.Round,
        join = StrokeJoin.Round
    )

    // Left swept fin
    val leftFin = Path().apply {
        moveTo(-24f, 18f)
        quadraticTo(-58f, 34f, -66f, 80f)
        quadraticTo(-42f, 64f, -20f, 58f)
        close()
    }
    drawPath(leftFin, color = RocketTealColor)
    val leftFinHighlight = Path().apply {
        moveTo(-26f, 24f)
        quadraticTo(-52f, 38f, -59f, 70f)
        quadraticTo(-48f, 55f, -34f, 44f)
        quadraticTo(-28f, 38f, -23f, 34f)
        close()
    }
    drawPath(leftFinHighlight, color = RocketCreamColor)
    drawPath(leftFin, color = InkOutlineColor, style = outlineStroke)
    drawCircle(InkOutlineColor, radius = 2.6f, center = Offset(-36f, 52f))

    // Right swept fin
    val rightFin = Path().apply {
        moveTo(24f, 18f)
        quadraticTo(58f, 34f, 66f, 80f)
        quadraticTo(42f, 64f, 20f, 58f)
        close()
    }
    drawPath(rightFin, color = RocketTealColor)
    val rightFinHighlight = Path().apply {
        moveTo(26f, 24f)
        quadraticTo(52f, 38f, 59f, 70f)
        quadraticTo(48f, 55f, 34f, 44f)
        quadraticTo(28f, 38f, 23f, 34f)
        close()
    }
    drawPath(rightFinHighlight, color = RocketCreamColor)
    drawPath(rightFin, color = InkOutlineColor, style = outlineStroke)
    drawCircle(InkOutlineColor, radius = 2.6f, center = Offset(36f, 52f))

    // Fuselage body
    val body = Path().apply {
        moveTo(0f, -92f)
        cubicTo(32f, -58f, 42f, 2f, 26f, 58f)
        lineTo(-26f, 58f)
        cubicTo(-42f, 2f, -32f, -58f, 0f, -92f)
        close()
    }
    drawPath(body, color = RocketTealColor)

    // Cream highlight along right side of fuselage
    val bodyHighlight = Path().apply {
        moveTo(2f, -84f)
        cubicTo(28f, -50f, 36f, 4f, 22f, 54f)
        lineTo(8f, 54f)
        cubicTo(20f, 6f, 16f, -44f, 2f, -84f)
        close()
    }
    drawPath(bodyHighlight, color = RocketCreamColor)
    drawPath(body, color = InkOutlineColor, style = outlineStroke)

    // Bottom engine bell
    val nozzle = Path().apply {
        moveTo(-18f, 58f)
        lineTo(18f, 58f)
        lineTo(14f, 66f)
        lineTo(-14f, 66f)
        close()
    }
    drawPath(nozzle, color = RocketCreamColor)
    drawPath(nozzle, color = InkOutlineColor, style = Stroke(width = 4.5f, join = StrokeJoin.Round))

    // Center dorsal tail fin
    val centerFin = Path().apply {
        moveTo(0f, 16f)
        quadraticTo(10f, 38f, 7f, 66f)
        lineTo(-7f, 66f)
        quadraticTo(-10f, 38f, 0f, 16f)
        close()
    }
    drawPath(centerFin, color = InkOutlineColor)

    // Upper porthole window
    drawPorthole(center = Offset(0f, -18f), radius = 14.5f)
    // Lower smaller porthole window
    drawPorthole(center = Offset(0f, 5f), radius = 7.5f)

    // Small decorative rivets along fuselage edges
    drawCircle(InkOutlineColor, radius = 2.0f, center = Offset(-6f, -66f))
    drawCircle(InkOutlineColor, radius = 2.0f, center = Offset(-24f, 26f))
    drawCircle(InkOutlineColor, radius = 2.0f, center = Offset(22f, -10f))
    drawCircle(InkOutlineColor, radius = 2.0f, center = Offset(22f, 18f))
}

private fun DrawScope.drawPorthole(center: Offset, radius: Float) {
    drawCircle(color = PortholeAmberColor, radius = radius, center = center)
    // Diagonal comic glare bar inside porthole
    val circleClip = Path().apply {
        addOval(Rect(center.x - radius, center.y - radius, center.x + radius, center.y + radius))
    }
    clipPath(circleClip) {
        rotate(degrees = 26f, pivot = center) {
            drawRect(
                color = InkOutlineColor,
                topLeft = Offset(center.x - radius * 0.16f, center.y - radius * 1.2f),
                size = Size(radius * 0.34f, radius * 2.4f)
            )
            drawRect(
                color = RocketCreamColor.copy(alpha = 0.72f),
                topLeft = Offset(center.x + radius * 0.32f, center.y - radius * 1.2f),
                size = Size(radius * 0.22f, radius * 2.4f)
            )
        }
    }
    drawCircle(
        color = InkOutlineColor,
        radius = radius,
        center = center,
        style = Stroke(width = 4.2f)
    )
}
