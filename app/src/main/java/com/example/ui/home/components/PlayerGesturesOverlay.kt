package com.example.ui.home.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.BrightnessHigh
import androidx.compose.material.icons.filled.BrightnessLow
import androidx.compose.material.icons.filled.BrightnessMedium
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.FastRewind
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.ClayPalette
import com.example.ui.theme.ClayTheme
import com.example.ui.theme.clayCoralOrb

enum class PlayerGestureType {
    NONE,
    SWIPE_SEEK,
    SWIPE_BRIGHTNESS,
    SWIPE_VOLUME
}

data class PlayerSeekHudState(
    val targetMs: Long,
    val durationMs: Long,
    val deltaMs: Long,
    val isForward: Boolean
)

data class PlayerDoubleTapFeedback(
    val isRight: Boolean, // true = +10 sec, false = -10 sec
    val totalSeconds: Int = 10,
    val timestamp: Long = System.currentTimeMillis()
)

fun formatGestureTime(millis: Long): String {
    if (millis <= 0L) return "00:00"
    val totalSeconds = (millis / 1000).toInt()
    val seconds = totalSeconds % 60
    val minutes = (totalSeconds / 60) % 60
    val hours = totalSeconds / 3600
    return if (hours > 0) {
        String.format("%d:%02d:%02d", hours, minutes, seconds)
    } else {
        String.format("%02d:%02d", minutes, seconds)
    }
}

/**
 * Claymorphism Gesture Overlay HUD matching Flutter _buildGestureHudOverlay.
 */
@Composable
fun PlayerGesturesOverlay(
    doubleTapFeedback: PlayerDoubleTapFeedback?,
    seekState: PlayerSeekHudState?,
    isBrightnessHudVisible: Boolean,
    brightnessFraction: Float,
    isVolumeHudVisible: Boolean,
    volumeFraction: Float,
    isFastSpeed: Boolean = false,
    playPauseHudLabel: String? = null,
    modifier: Modifier = Modifier
) {
    val clay = ClayTheme.colors
    val hudBg = if (clay.isDark) {
        clay.surfaceElevated.copy(alpha = 0.94f)
    } else {
        ClayPalette.PlayerLavender.copy(alpha = 0.94f)
    }
    val hudFg = if (clay.isDark) clay.textPrimary else ClayPalette.PlayerPlum
    val barColor = if (clay.isDark) ClayPalette.CoralPink else ClayPalette.CoralPinkDark
    val cardShape = RoundedCornerShape(14.dp)

    Box(
        modifier = modifier.fillMaxSize()
    ) {
        // 0. 2x Speed Pill (top-center)
        AnimatedVisibility(
            visible = isFastSpeed,
            enter = fadeIn() + scaleIn(initialScale = 0.9f),
            exit = fadeOut() + scaleOut(targetScale = 0.9f),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 16.dp)
        ) {
            Box(
                modifier = Modifier
                    .shadow(10.dp, cardShape)
                    .clip(cardShape)
                    .background(hudBg, cardShape)
                    .padding(horizontal = 14.dp, vertical = 10.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.FastForward,
                        contentDescription = "2x Speed",
                        tint = hudFg,
                        modifier = Modifier.size(22.dp)
                    )
                    Text(
                        text = "2x Speed",
                        color = hudFg,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                }
            }
        }

        // 0b. Double-tap center Play/Pause HUD
        AnimatedVisibility(
            visible = playPauseHudLabel != null && !isFastSpeed && seekState == null && doubleTapFeedback == null,
            enter = fadeIn() + scaleIn(initialScale = 0.9f),
            exit = fadeOut() + scaleOut(targetScale = 0.9f),
            modifier = Modifier.align(Alignment.Center)
        ) {
            playPauseHudLabel?.let { label ->
                Box(
                    modifier = Modifier
                        .shadow(10.dp, cardShape)
                        .clip(cardShape)
                        .background(hudBg, cardShape)
                        .padding(horizontal = 14.dp, vertical = 10.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(7.dp)
                    ) {
                        Icon(
                            imageVector = if (label.equals("Paused", ignoreCase = true)) Icons.Default.Pause else Icons.Default.PlayArrow,
                            contentDescription = label,
                            tint = hudFg,
                            modifier = Modifier.size(22.dp)
                        )
                        Text(
                            text = label,
                            color = hudFg,
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }
                }
            }
        }
        // 1. Multi-Tap Seek Feedback
        AnimatedVisibility(
            visible = doubleTapFeedback != null,
            enter = fadeIn() + scaleIn(initialScale = 0.85f),
            exit = fadeOut() + scaleOut(targetScale = 0.85f),
            modifier = Modifier.fillMaxSize()
        ) {
            doubleTapFeedback?.let { feedback ->
                Box(modifier = Modifier.fillMaxSize()) {
                    if (!feedback.isRight) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.CenterStart)
                                .padding(start = 24.dp)
                                .shadow(10.dp, cardShape)
                                .clip(cardShape)
                                .background(hudBg, cardShape)
                                .padding(horizontal = 16.dp, vertical = 10.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(7.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.FastRewind,
                                    contentDescription = "Rewind ${feedback.totalSeconds} seconds",
                                    tint = hudFg,
                                    modifier = Modifier.size(22.dp)
                                )
                                Text(
                                    text = "-${feedback.totalSeconds}s",
                                    color = hudFg,
                                    fontSize = 13.5.sp,
                                    fontWeight = FontWeight.ExtraBold
                                )
                            }
                        }
                    } else {
                        Box(
                            modifier = Modifier
                                .align(Alignment.CenterEnd)
                                .padding(end = 24.dp)
                                .shadow(10.dp, cardShape)
                                .clip(cardShape)
                                .background(hudBg, cardShape)
                                .padding(horizontal = 16.dp, vertical = 10.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(7.dp)
                            ) {
                                Text(
                                    text = "+${feedback.totalSeconds}s",
                                    color = hudFg,
                                    fontSize = 13.5.sp,
                                    fontWeight = FontWeight.ExtraBold
                                )
                                Icon(
                                    imageVector = Icons.Default.FastForward,
                                    contentDescription = "Forward ${feedback.totalSeconds} seconds",
                                    tint = hudFg,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        // 2. Swipe to Seek HUD
        AnimatedVisibility(
            visible = seekState != null,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.Center)
        ) {
            seekState?.let { state ->
                Box(
                    modifier = Modifier
                        .shadow(12.dp, cardShape)
                        .clip(cardShape)
                        .background(hudBg, cardShape)
                        .padding(horizontal = 16.dp, vertical = 12.dp)
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(7.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = if (state.isForward) Icons.Default.FastForward else Icons.Default.FastRewind,
                                contentDescription = if (state.isForward) "Seek Forward" else "Seek Backward",
                                tint = hudFg,
                                modifier = Modifier.size(22.dp)
                            )
                            val deltaSec = (state.deltaMs / 1000).toInt()
                            val deltaText = if (deltaSec >= 0) "+${deltaSec}s" else "${deltaSec}s"
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = Color.Transparent,
                                modifier = Modifier.clayCoralOrb(radius = 6.dp)
                            ) {
                                Text(
                                    text = deltaText,
                                    color = ClayPalette.PlayerPlum,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                )
                            }
                        }

                        Text(
                            text = "${formatGestureTime(state.targetMs)} / ${formatGestureTime(state.durationMs)}",
                            color = hudFg,
                            fontSize = 14.5.sp,
                            fontWeight = FontWeight.ExtraBold
                        )

                        if (state.durationMs > 0) {
                            val progressFraction = (state.targetMs.toFloat() / state.durationMs.toFloat()).coerceIn(0f, 1f)
                            Box(
                                modifier = Modifier
                                    .width(124.dp)
                                    .height(5.dp)
                                    .clip(RoundedCornerShape(99.dp))
                                    .background(hudFg.copy(alpha = 0.22f))
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth(progressFraction)
                                        .height(5.dp)
                                        .clip(RoundedCornerShape(99.dp))
                                        .background(barColor)
                                )
                            }
                        }
                    }
                }
            }
        }

        // 3. Brightness HUD
        AnimatedVisibility(
            visible = isBrightnessHudVisible && seekState == null,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.CenterStart)
                .padding(start = 24.dp)
        ) {
            val pct = (brightnessFraction * 100).toInt().coerceIn(0, 100)
            val icon = when {
                pct >= 66 -> Icons.Default.BrightnessHigh
                pct >= 33 -> Icons.Default.BrightnessMedium
                else -> Icons.Default.BrightnessLow
            }

            Box(
                modifier = Modifier
                    .shadow(12.dp, cardShape)
                    .clip(cardShape)
                    .background(hudBg, cardShape)
                    .padding(horizontal = 14.dp, vertical = 10.dp)
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(7.dp)
                    ) {
                        Icon(
                            imageVector = icon,
                            contentDescription = "Brightness",
                            tint = hudFg,
                            modifier = Modifier.size(22.dp)
                        )
                        Text(
                            text = "Brightness $pct%",
                            color = hudFg,
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }
                    Box(
                        modifier = Modifier
                            .width(112.dp)
                            .height(5.dp)
                            .clip(RoundedCornerShape(99.dp))
                            .background(hudFg.copy(alpha = 0.22f))
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(brightnessFraction.coerceIn(0f, 1f))
                                .height(5.dp)
                                .clip(RoundedCornerShape(99.dp))
                                .background(barColor)
                        )
                    }
                }
            }
        }

        // 4. Volume HUD
        AnimatedVisibility(
            visible = isVolumeHudVisible && seekState == null && !isBrightnessHudVisible,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .padding(end = 24.dp)
        ) {
            val pct = (volumeFraction * 100).toInt().coerceIn(0, 100)
            val icon = if (pct <= 0) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp

            Box(
                modifier = Modifier
                    .shadow(12.dp, cardShape)
                    .clip(cardShape)
                    .background(hudBg, cardShape)
                    .padding(horizontal = 14.dp, vertical = 10.dp)
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(7.dp)
                    ) {
                        Icon(
                            imageVector = icon,
                            contentDescription = "Volume",
                            tint = hudFg,
                            modifier = Modifier.size(22.dp)
                        )
                        Text(
                            text = "Volume $pct%",
                            color = hudFg,
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }
                    Box(
                        modifier = Modifier
                            .width(112.dp)
                            .height(5.dp)
                            .clip(RoundedCornerShape(99.dp))
                            .background(hudFg.copy(alpha = 0.22f))
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(volumeFraction.coerceIn(0f, 1f))
                                .height(5.dp)
                                .clip(RoundedCornerShape(99.dp))
                                .background(barColor)
                        )
                    }
                }
            }
        }
    }
}
