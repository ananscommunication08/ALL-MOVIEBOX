package com.example.ui.music.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode as AnimRepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.data.music.MusicPlayerManager
import com.example.ui.theme.ClayContainer
import com.example.ui.theme.ClayPalette
import com.example.ui.theme.ClayTheme
import com.example.ui.theme.clayCoralOrb

@Composable
fun MiniMusicPlayer(
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val playerManager = remember { MusicPlayerManager.getInstance(context) }
    val clay = ClayTheme.colors

    val currentSong by playerManager.currentSong.collectAsState()
    val isPlayerOpen by playerManager.isPlayerOpen.collectAsState()
    val isSuppressed by playerManager.suppressMiniPlayer.collectAsState()
    val isPlaying by playerManager.isPlaying.collectAsState()
    val isBuffering by playerManager.isBuffering.collectAsState()
    val positionMs by playerManager.playbackPositionMs.collectAsState()
    val durationMs by playerManager.durationMs.collectAsState()

    val isVisible = currentSong != null && !isPlayerOpen && !isSuppressed

    AnimatedVisibility(
        visible = isVisible,
        enter = expandVertically(expandFrom = Alignment.Top) + fadeIn(),
        exit = shrinkVertically(shrinkTowards = Alignment.Top) + fadeOut(),
        modifier = modifier
    ) {
        val song = currentSong ?: return@AnimatedVisibility

        val infiniteTransition = rememberInfiniteTransition(label = "mini_vinyl")
        val rotation by infiniteTransition.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 10000, easing = LinearEasing),
                repeatMode = AnimRepeatMode.Restart
            ),
            label = "mini_rotation"
        )

        val cleanMiniTitle = song.title.replace(Regex("""\{.*?\}"""), "").replace("{", "").replace("}", "").trim().ifBlank { "Untitled" }
        val rawMiniArtist = song.artist.ifBlank { song.subtitle.ifBlank { song.album } }
            .replace(Regex("""\{.*?\}"""), "").replace("{", "").replace("}", "").trim()
        val cleanMiniArtist = if (rawMiniArtist.isBlank() || rawMiniArtist == "{}") "JioSaavn" else rawMiniArtist

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(clay.canvas)
                .statusBarsPadding()
                .padding(horizontal = 12.dp, vertical = 4.dp)
                .testTag("mini_music_player")
        ) {
            ClayContainer(
                radius = 8.dp,
                depth = 0.78f,
                color = clay.surfaceElevated,
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Left: 48dp circular rotating artwork disc with CoralPink border (matching Flutter)
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .border(1.5.dp, ClayPalette.CoralPink.copy(alpha = 0.68f), CircleShape)
                            .padding(2.dp)
                            .clickable { playerManager.openPlayer() },
                        contentAlignment = Alignment.Center
                    ) {
                        if (song.image.isNotBlank()) {
                            AsyncImage(
                                model = ImageRequest.Builder(LocalContext.current)
                                    .data(song.image)
                                    .crossfade(false)
                                    .build(),
                                contentDescription = cleanMiniTitle,
                                contentScale = ContentScale.FillBounds,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .clip(CircleShape)
                                    .then(if (isPlaying && !isBuffering) Modifier.rotate(rotation) else Modifier)
                            )
                        } else {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .clip(CircleShape)
                                    .background(clay.canvasDeep),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.MusicNote,
                                    contentDescription = cleanMiniTitle,
                                    tint = clay.textMuted,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.width(10.dp))

                    // Middle: Title, Artist & interactive thumb-free coral seekbar
                    Column(
                        modifier = Modifier.weight(1f)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { playerManager.openPlayer() }
                        ) {
                            Text(
                                text = cleanMiniTitle,
                                color = clay.textPrimary,
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.ExtraBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                lineHeight = 16.sp
                            )
                            Spacer(modifier = Modifier.height(1.dp))
                            Text(
                                text = cleanMiniArtist,
                                color = clay.textSecondary,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                lineHeight = 14.sp
                            )
                        }

                        Spacer(modifier = Modifier.height(4.dp))

                        val effectiveDur = if (durationMs > 0L) durationMs else (song.durationSec * 1000L)
                        val progress = if (effectiveDur > 0L) (positionMs.toFloat() / effectiveDur.toFloat()).coerceIn(0f, 1f) else 0f
                        var barWidthPx by remember { mutableStateOf(1f) }
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(10.dp)
                                .onSizeChanged { barWidthPx = it.width.toFloat().coerceAtLeast(1f) }
                                .pointerInput(effectiveDur) {
                                    detectTapGestures { offset ->
                                        if (effectiveDur > 0L) {
                                            val pct = (offset.x / barWidthPx).coerceIn(0f, 1f)
                                            playerManager.seekTo((effectiveDur * pct).toLong())
                                        }
                                    }
                                }
                                .pointerInput(effectiveDur) {
                                    detectHorizontalDragGestures { change, _ ->
                                        change.consume()
                                        if (effectiveDur > 0L) {
                                            val pct = (change.position.x / barWidthPx).coerceIn(0f, 1f)
                                            playerManager.seekTo((effectiveDur * pct).toLong())
                                        }
                                    }
                                },
                            contentAlignment = Alignment.CenterStart
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(3.dp)
                                    .clip(RoundedCornerShape(99.dp))
                                    .background(clay.canvasDeep)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth(progress)
                                        .height(3.dp)
                                        .clip(RoundedCornerShape(99.dp))
                                        .background(ClayPalette.CoralPinkDark)
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.width(8.dp))

                    // Right: CoralOrb Play/Pause + Clay Next + Clay Close buttons matching Flutter
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clayCoralOrb(radius = 999.dp)
                                .clickable { playerManager.togglePlayPause() }
                                .testTag("mini_player_play_pause"),
                            contentAlignment = Alignment.Center
                        ) {
                            if (isBuffering) {
                                CircularProgressIndicator(
                                    strokeWidth = 2.dp,
                                    color = ClayPalette.PlayerPlum,
                                    modifier = Modifier.size(15.dp)
                                )
                            } else {
                                Icon(
                                    imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                    contentDescription = if (isPlaying) "Pause" else "Play",
                                    tint = ClayPalette.PlayerPlum,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }

                        ClayContainer(
                            radius = 999.dp,
                            depth = 0.55f,
                            color = clay.surface,
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(32.dp)
                                .clickable { playerManager.playNext() }
                                .testTag("mini_player_next")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.SkipNext,
                                contentDescription = "Next",
                                tint = clay.textPrimary,
                                modifier = Modifier.size(19.dp)
                            )
                        }

                        ClayContainer(
                            radius = 999.dp,
                            depth = 0.55f,
                            color = clay.surface,
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(32.dp)
                                .clickable { playerManager.stop() }
                                .testTag("mini_player_close")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Close Mini Player",
                                tint = clay.textSecondary,
                                modifier = Modifier.size(17.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}
