package com.example.ui.music

import android.view.KeyEvent
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode as AnimRepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.data.model.RepeatMode
import com.example.data.music.MusicDownloadManager
import com.example.data.music.MusicPlayerManager
import com.example.ui.theme.ClayContainer
import com.example.ui.theme.ClayPalette
import com.example.ui.theme.ClayPillChip
import com.example.ui.theme.ClayTheme
import com.example.ui.theme.clayCoralOrb
import com.example.ui.theme.clayPlayerWhiteTile
import com.example.ui.theme.clayPuffy

private val GlowPrimary = Color(0xFFFF2E93)
private val GlowSecondary = Color(0xFF00D2FF)

private val WaveformBarHeights = listOf(
    0.22f, 0.34f, 0.60f, 0.42f, 0.78f, 0.50f, 0.88f, 0.48f, 0.66f, 0.94f,
    0.58f, 0.82f, 0.44f, 0.72f, 0.56f, 0.36f, 0.64f, 0.85f, 0.48f, 0.76f,
    0.52f, 0.90f, 0.62f, 0.42f, 0.78f, 0.55f, 0.84f, 0.46f, 0.70f, 0.92f,
    0.58f, 0.74f, 0.44f, 0.66f, 0.50f, 0.82f, 0.38f, 0.60f, 0.46f, 0.28f
)

private fun formatTime(ms: Long): String {
    val totalSec = (ms / 1000).coerceAtLeast(0)
    val min = totalSec / 60
    val sec = totalSec % 60
    return "%d:%02d".format(min, sec)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FullScreenMusicPlayer(
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val clay = ClayTheme.colors
    val playerManager = remember { MusicPlayerManager.getInstance(context) }
    val downloadManager = remember { MusicDownloadManager.getInstance(context) }

    val isPlayerOpen by playerManager.isPlayerOpen.collectAsState()
    val currentSong by playerManager.currentSong.collectAsState()
    val isPlaying by playerManager.isPlaying.collectAsState()
    val positionMs by playerManager.playbackPositionMs.collectAsState()
    val durationMs by playerManager.durationMs.collectAsState()
    val queue by playerManager.queue.collectAsState()
    val queueIndex by playerManager.queueIndex.collectAsState()
    val repeatMode by playerManager.repeatMode.collectAsState()
    val isShuffle by playerManager.isShuffle.collectAsState()
    val currentBitrate by playerManager.currentBitrate.collectAsState()
    val isBuffering by playerManager.isBuffering.collectAsState()
    val currentLyrics by playerManager.currentLyrics.collectAsState()
    val isLoadingLyrics by playerManager.isLoadingLyrics.collectAsState()

    val activeDownloads by downloadManager.activeDownloads.collectAsState()
    val downloadedSongs by downloadManager.downloadedSongs.collectAsState()

    var showQualityDialog by remember { mutableStateOf(false) }
    var showLyricsSheet by remember { mutableStateOf(false) }
    var showQueueSheet by remember { mutableStateOf(false) }

    var lyricsDragAccum by remember { mutableFloatStateOf(0f) }

    if (!isPlayerOpen || currentSong == null) return

    val song = currentSong!!
    val isDownloaded = downloadedSongs.any { it.id == song.id }
    val downloadProgress = activeDownloads[song.id]
    val sheetBg = if (clay.isDark) clay.surfaceElevated else ClayPalette.PlayerLavender

    LaunchedEffect(song.id) {
        if (currentLyrics.isNullOrBlank()) {
            playerManager.fetchLyrics()
        }
    }

    BackHandler {
        when {
            showQualityDialog -> showQualityDialog = false
            showLyricsSheet -> showLyricsSheet = false
            showQueueSheet -> showQueueSheet = false
            else -> playerManager.closePlayer()
        }
    }

    val infiniteTransition = rememberInfiniteTransition(label = "player_vinyl")
    val rotation by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 12000, easing = LinearEasing),
            repeatMode = AnimRepeatMode.Restart
        ),
        label = "player_rotation"
    )

    val cleanSongTitle = song.title.replace(Regex("""\{.*?\}"""), "").replace("{", "").replace("}", "").trim().ifBlank { "Untitled" }
    val rawArtistStr = song.artist.ifBlank { song.subtitle.ifBlank { song.album } }
        .replace(Regex("""\{.*?\}"""), "").replace("{", "").replace("}", "").trim()
    val cleanSongArtist = if (rawArtistStr.isBlank() || rawArtistStr == "{}") "JioSaavn Music" else rawArtistStr

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(clay.canvas)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {}
            )
            .pointerInput(song.id) {
                detectVerticalDragGestures(
                    onDragStart = { lyricsDragAccum = 0f },
                    onVerticalDrag = { _, dragAmount -> lyricsDragAccum += dragAmount },
                    onDragEnd = {
                        if (lyricsDragAccum < -80f) {
                            playerManager.fetchLyrics()
                            showLyricsSheet = true
                        }
                    }
                )
            }
            .testTag("full_screen_music_player")
    ) {
        // 1. Blurred full-bleed artwork backdrop matching Flutter MusicPlayerScreen
        if (song.image.isNotBlank()) {
            AsyncImage(
                model = ImageRequest.Builder(context)
                    .data(song.image)
                    .crossfade(true)
                    .build(),
                contentDescription = null,
                contentScale = ContentScale.FillBounds,
                modifier = Modifier
                    .fillMaxSize()
                    .blur(12.dp)
            )
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.28f))
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // 2. Top Navigation Header (Collapse orb, "Playing", Quality pill)
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                ClayMusicCircleButton(
                    icon = Icons.Rounded.KeyboardArrowDown,
                    contentDescription = "Collapse Player",
                    size = 44.dp,
                    iconSize = 24.dp,
                    onClick = { playerManager.closePlayer() },
                    modifier = Modifier.testTag("player_collapse_bar")
                )

                Text(
                    text = "Playing",
                    style = TextStyle(
                        fontFamily = com.example.ui.theme.NunitoFontFamily,
                        color = Color.White,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = 0.2.sp,
                        shadow = Shadow(color = Color.Black.copy(alpha = 0.55f), blurRadius = 8f)
                    )
                )

                // Quality selector Clay pill
                Row(
                    modifier = Modifier
                        .height(36.dp)
                        .then(
                            if (clay.isDark) {
                                Modifier.clayPuffy(clay, color = clay.surfaceElevated, radius = 999.dp, depth = 0.8f)
                            } else {
                                Modifier.clayPlayerWhiteTile(radius = 999.dp)
                            }
                        )
                        .clickable { showQualityDialog = true }
                        .padding(horizontal = 11.dp)
                        .testTag("player_quality_badge"),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Tune,
                        contentDescription = "Audio Quality",
                        tint = if (clay.isDark) clay.textPrimary else ClayPalette.PlayerPlum,
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "${currentBitrate}k",
                        color = if (clay.isDark) clay.textPrimary else ClayPalette.PlayerPlum,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                }
            }

            Spacer(modifier = Modifier.weight(1.2f))

            // 3. Glowing Neon-Border Center Circular Disc matching Flutter
            Box(
                modifier = Modifier
                    .size(226.dp)
                    .shadow(
                        elevation = 24.dp,
                        shape = CircleShape,
                        ambientColor = GlowPrimary.copy(alpha = 0.52f),
                        spotColor = GlowSecondary.copy(alpha = 0.46f)
                    )
                    .clip(CircleShape)
                    .background(
                        Brush.sweepGradient(
                            colors = listOf(GlowPrimary, GlowSecondary, GlowPrimary)
                        )
                    )
                    .padding(3.5.dp),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(CircleShape)
                        .background(Color(0xFF1A1628)),
                    contentAlignment = Alignment.Center
                ) {
                    if (song.image.isNotBlank()) {
                        AsyncImage(
                            model = ImageRequest.Builder(context)
                                .data(song.image)
                                .crossfade(true)
                                .build(),
                            contentDescription = cleanSongTitle,
                            contentScale = ContentScale.FillBounds,
                            modifier = Modifier
                                .fillMaxSize()
                                .clip(CircleShape)
                                .then(if (isPlaying && !isBuffering) Modifier.rotate(rotation) else Modifier)
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.MusicNote,
                            contentDescription = cleanSongTitle,
                            tint = GlowSecondary,
                            modifier = Modifier.size(64.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(22.dp))

            // 4. Centered Song Title & Artist matching Flutter
            Text(
                text = cleanSongTitle,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
                style = TextStyle(
                    fontFamily = com.example.ui.theme.NunitoFontFamily,
                    color = Color.White,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = (-0.2).sp,
                    lineHeight = 27.sp,
                    shadow = Shadow(color = Color.Black.copy(alpha = 0.55f), blurRadius = 8f)
                )
            )
            if (cleanSongArtist.isNotBlank()) {
                Spacer(modifier = Modifier.height(5.dp))
                Text(
                    text = cleanSongArtist,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                    style = TextStyle(
                        fontFamily = com.example.ui.theme.NunitoFontFamily,
                        color = Color.White.copy(alpha = 0.88f),
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.Bold,
                        shadow = Shadow(color = Color.Black.copy(alpha = 0.55f), blurRadius = 6f)
                    )
                )
            }

            Spacer(modifier = Modifier.weight(1.2f))

            // 5. Row 1: Centered Shuffle & Repeat Clay Circle Buttons
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                ClayMusicCircleButton(
                    icon = Icons.Rounded.Shuffle,
                    contentDescription = "Shuffle",
                    size = 46.dp,
                    iconSize = 21.dp,
                    isActive = isShuffle,
                    onClick = { playerManager.toggleShuffle() }
                )
                Spacer(modifier = Modifier.width(44.dp))
                ClayMusicCircleButton(
                    icon = if (repeatMode == RepeatMode.ONE) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,
                    contentDescription = "Repeat",
                    size = 46.dp,
                    iconSize = 21.dp,
                    isActive = repeatMode != RepeatMode.OFF,
                    onClick = { playerManager.cycleRepeatMode() }
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            // 6. Row 2: Download / Prev / 68dp CoralOrb Play-Pause / Next / Queue
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (downloadProgress != null) {
                    Box(
                        modifier = Modifier
                            .size(46.dp)
                            .clayPlayerWhiteTile(radius = 999.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(
                            progress = { downloadProgress / 100f },
                            color = ClayPalette.CoralPinkDark,
                            strokeWidth = 2.5.dp,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                } else if (isDownloaded) {
                    ClayMusicCircleButton(
                        icon = Icons.Rounded.CheckCircle,
                        contentDescription = "Downloaded",
                        size = 46.dp,
                        iconSize = 21.dp,
                        isActive = true,
                        onClick = {
                            Toast.makeText(context, "Song downloaded for offline playback", Toast.LENGTH_SHORT).show()
                        },
                        modifier = Modifier.testTag("player_downloaded_icon")
                    )
                } else {
                    ClayMusicCircleButton(
                        icon = Icons.Rounded.Download,
                        contentDescription = "Download Song",
                        size = 46.dp,
                        iconSize = 21.dp,
                        onClick = {
                            Toast.makeText(context, "Starting download at ${currentBitrate}kbps...", Toast.LENGTH_SHORT).show()
                            downloadManager.downloadSong(song, currentBitrate) { success ->
                                Toast.makeText(
                                    context,
                                    if (success) "Downloaded: $cleanSongTitle" else "Download failed",
                                    Toast.LENGTH_SHORT
                                ).show()
                            }
                        },
                        modifier = Modifier.testTag("player_download_button")
                    )
                }

                ClayMusicCircleButton(
                    icon = Icons.Rounded.SkipPrevious,
                    contentDescription = "Previous",
                    size = 48.dp,
                    iconSize = 25.dp,
                    onClick = { playerManager.playPrevious() },
                    modifier = Modifier.testTag("player_prev")
                )

                // Center 68dp CoralOrb Play/Pause Button matching Flutter
                var isPlayFocused by remember { mutableStateOf(false) }
                val playScale by animateFloatAsState(if (isPlayFocused) 1.12f else 1f, label = "play_scale")
                Box(
                    modifier = Modifier
                        .scale(playScale)
                        .size(68.dp)
                        .clayCoralOrb(radius = 999.dp)
                        .border(
                            width = if (isPlayFocused) 3.dp else 0.dp,
                            color = if (isPlayFocused) Color.White else Color.Transparent,
                            shape = CircleShape
                        )
                        .onFocusChanged { isPlayFocused = it.isFocused }
                        .focusable()
                        .clickable {
                            if (!isBuffering) playerManager.togglePlayPause()
                        }
                        .testTag("player_play_pause"),
                    contentAlignment = Alignment.Center
                ) {
                    if (isBuffering) {
                        CircularProgressIndicator(
                            color = ClayPalette.PlayerPlum,
                            strokeWidth = 2.8.dp,
                            modifier = Modifier.size(28.dp)
                        )
                    } else {
                        Icon(
                            imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = if (isPlaying) "Pause" else "Play",
                            tint = ClayPalette.PlayerPlum,
                            modifier = Modifier.size(34.dp)
                        )
                    }
                }

                ClayMusicCircleButton(
                    icon = Icons.Rounded.SkipNext,
                    contentDescription = "Next",
                    size = 48.dp,
                    iconSize = 25.dp,
                    onClick = { playerManager.playNext() },
                    modifier = Modifier.testTag("player_next")
                )

                ClayMusicCircleButton(
                    icon = Icons.Rounded.QueueMusic,
                    contentDescription = "Queue",
                    size = 46.dp,
                    iconSize = 21.dp,
                    onClick = { showQueueSheet = true },
                    modifier = Modifier.testTag("player_queue_button")
                )
            }

            Spacer(modifier = Modifier.weight(0.8f))

            // 7. 40-Bar Waveform SeekBar & Timestamps matching Flutter _ClayWaveformSeekBar
            val effectiveDuration = if (durationMs > 0L) durationMs else (song.durationSec * 1000L)
            var isSeekFocused by remember { mutableStateOf(false) }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .onFocusChanged { isSeekFocused = it.isFocused }
                    .focusable()
                    .onKeyEvent { keyEvent ->
                        if (keyEvent.type == KeyEventType.KeyDown) {
                            when (keyEvent.nativeKeyEvent.keyCode) {
                                KeyEvent.KEYCODE_DPAD_LEFT -> {
                                    playerManager.seekTo((positionMs - 10000L).coerceAtLeast(0L))
                                    true
                                }
                                KeyEvent.KEYCODE_DPAD_RIGHT -> {
                                    val maxPos = if (effectiveDuration > 6000L) effectiveDuration - 2500L else effectiveDuration
                                    playerManager.seekTo((positionMs + 10000L).coerceAtMost(maxPos))
                                    true
                                }
                                else -> false
                            }
                        } else false
                    }
                    .border(
                        width = if (isSeekFocused) 2.dp else 0.dp,
                        color = if (isSeekFocused) ClayPalette.CoralPink else Color.Transparent,
                        shape = RoundedCornerShape(10.dp)
                    )
            ) {
                ClayWaveformSeekBar(
                    positionMs = positionMs,
                    durationMs = effectiveDuration,
                    activeColor = ClayPalette.CoralPink,
                    unplayedColor = Color.White.copy(alpha = 0.45f),
                    onSeek = { targetMs ->
                        val maxSeekable = if (effectiveDuration > 6000L) effectiveDuration - 2500L else effectiveDuration
                        playerManager.seekTo(targetMs.coerceIn(0L, maxSeekable.coerceAtLeast(0L)))
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("player_seekbar")
                )
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = formatTime(positionMs),
                        style = TextStyle(
                            fontFamily = com.example.ui.theme.NunitoFontFamily,
                            color = Color.White,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            shadow = Shadow(color = Color.Black.copy(alpha = 0.55f), blurRadius = 5f)
                        )
                    )
                    Text(
                        text = formatTime(effectiveDuration),
                        style = TextStyle(
                            fontFamily = com.example.ui.theme.NunitoFontFamily,
                            color = Color.White,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            shadow = Shadow(color = Color.Black.copy(alpha = 0.55f), blurRadius = 5f)
                        )
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // 8. "Swipe up for lyrics" pill matching Flutter
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(Color.Black.copy(alpha = 0.42f))
                    .clickable {
                        playerManager.fetchLyrics()
                        showLyricsSheet = true
                    }
                    .padding(horizontal = 14.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Rounded.KeyboardArrowUp,
                    contentDescription = "Lyrics",
                    tint = Color.White,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = "Swipe up for lyrics",
                    color = Color.White,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }

    // QUALITY SELECTOR DIALOG (Clay style)
    if (showQualityDialog) {
        val qualities = listOf(
            Triple("320", "320 kbps (High Quality HQ)", "Best audio fidelity with rich bass"),
            Triple("160", "160 kbps (Standard)", "Balanced sound with fast streaming"),
            Triple("96", "96 kbps (Data Saver)", "Saves mobile data on slow networks")
        )
        Dialog(onDismissRequest = { showQualityDialog = false }) {
            ClayContainer(
                radius = 18.dp,
                depth = 1.1f,
                color = sheetBg,
                contentPadding = PaddingValues(20.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp)
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = "Streaming & Download Quality",
                        color = clay.textPrimary,
                        fontSize = 16.5.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    qualities.forEach { (bitrate, label, desc) ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable {
                                    playerManager.setQuality(bitrate)
                                    showQualityDialog = false
                                }
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = (currentBitrate == bitrate),
                                onClick = {
                                    playerManager.setQuality(bitrate)
                                    showQualityDialog = false
                                },
                                colors = RadioButtonDefaults.colors(
                                    selectedColor = ClayPalette.CoralPinkDark,
                                    unselectedColor = clay.textMuted
                                )
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Column {
                                Text(
                                    text = label,
                                    color = clay.textPrimary,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.5.sp
                                )
                                Text(
                                    text = desc,
                                    color = clay.textSecondary,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    ClayPillChip(
                        label = "Close",
                        selected = true,
                        accentColor = ClayPalette.CoralPinkDark,
                        borderRadius = 10.dp,
                        expand = true,
                        onClick = { showQualityDialog = false },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
    }

    // LYRICS BOTTOM SHEET (Clay Lavender matching Flutter _openLyricsSheet)
    if (showLyricsSheet) {
        ModalBottomSheet(
            onDismissRequest = { showLyricsSheet = false },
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
                    radius = 18.dp,
                    depth = 1.15f,
                    color = sheetBg,
                    contentPadding = PaddingValues(start = 18.dp, top = 12.dp, end = 18.dp, bottom = 18.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .fillMaxHeight(0.68f)
                ) {
                    Column(
                        modifier = Modifier.fillMaxSize(),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Box(
                            modifier = Modifier
                                .size(width = 44.dp, height = 5.dp)
                                .clip(CircleShape)
                                .background(clay.textMuted.withAlpha(0.4f))
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = cleanSongTitle,
                            color = clay.textPrimary,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.Center
                        )
                        if (cleanSongArtist.isNotBlank()) {
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = cleanSongArtist,
                                color = clay.textSecondary,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                textAlign = TextAlign.Center
                            )
                        }
                        Spacer(modifier = Modifier.height(14.dp))

                        when {
                            isLoadingLyrics -> {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .weight(1f),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        CircularProgressIndicator(
                                            color = ClayPalette.CoralPinkDark,
                                            strokeWidth = 3.dp
                                        )
                                        Spacer(modifier = Modifier.height(12.dp))
                                        Text(
                                            text = "Finding lyrics for $cleanSongTitle...",
                                            color = clay.textSecondary,
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                }
                            }
                            currentLyrics.isNullOrBlank() || currentLyrics == "No lyrics available for this song." -> {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .weight(1f),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        Icon(
                                            imageVector = Icons.Rounded.Lyrics,
                                            contentDescription = null,
                                            tint = clay.textMuted,
                                            modifier = Modifier.size(46.dp)
                                        )
                                        Spacer(modifier = Modifier.height(12.dp))
                                        Text(
                                            text = "No lyrics found for this track.",
                                            color = clay.textSecondary,
                                            fontSize = 14.sp,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        Spacer(modifier = Modifier.height(16.dp))
                                        ClayPillChip(
                                            label = "Retry Search",
                                            selected = true,
                                            accentColor = ClayPalette.CoralPinkDark,
                                            borderRadius = 10.dp,
                                            onClick = { playerManager.fetchLyrics(force = true) }
                                        )
                                    }
                                }
                            }
                            else -> {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .weight(1f)
                                        .verticalScroll(rememberScrollState())
                                ) {
                                    Text(
                                        text = currentLyrics!!,
                                        color = clay.textPrimary,
                                        fontSize = 15.sp,
                                        lineHeight = 25.sp,
                                        fontWeight = FontWeight.Bold,
                                        textAlign = TextAlign.Center,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(bottom = 24.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // QUEUE BOTTOM SHEET (Clay Poster Grid matching Flutter _openQueueSheet)
    if (showQueueSheet) {
        ModalBottomSheet(
            onDismissRequest = { showQueueSheet = false },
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
                    radius = 18.dp,
                    depth = 1.15f,
                    color = sheetBg,
                    contentPadding = PaddingValues(start = 14.dp, top = 12.dp, end = 14.dp, bottom = 14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .fillMaxHeight(0.62f)
                ) {
                    Column(
                        modifier = Modifier.fillMaxSize(),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Box(
                            modifier = Modifier
                                .size(width = 44.dp, height = 5.dp)
                                .clip(CircleShape)
                                .background(clay.textMuted.withAlpha(0.4f))
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = "Up Next Queue (${queue.size})",
                            color = clay.textPrimary,
                            fontSize = 16.5.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                        Spacer(modifier = Modifier.height(12.dp))

                        LazyVerticalGrid(
                            columns = GridCells.Adaptive(minSize = 78.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f)
                        ) {
                            itemsIndexed(queue) { index, item ->
                                val isCurrent = (index == queueIndex)
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            playerManager.playSong(item, queue)
                                            showQueueSheet = false
                                        },
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .aspectRatio(1f)
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(clay.surfaceElevated),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        if (item.image.isNotBlank()) {
                                            AsyncImage(
                                                model = item.image,
                                                contentDescription = item.title,
                                                contentScale = ContentScale.FillBounds,
                                                modifier = Modifier.fillMaxSize()
                                            )
                                        } else {
                                            Icon(
                                                imageVector = Icons.Rounded.MusicNote,
                                                contentDescription = null,
                                                tint = clay.textMuted,
                                                modifier = Modifier.size(24.dp)
                                            )
                                        }

                                        if (isCurrent) {
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxSize()
                                                    .background(ClayPalette.CoralPink.copy(alpha = 0.35f)),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(30.dp)
                                                        .clayCoralOrb(radius = 999.dp),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Rounded.GraphicEq,
                                                        contentDescription = "Playing",
                                                        tint = ClayPalette.PlayerPlum,
                                                        modifier = Modifier.size(18.dp)
                                                    )
                                                }
                                            }
                                        }
                                    }
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = item.title,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                        textAlign = TextAlign.Center,
                                        color = if (isCurrent) ClayPalette.CoralPinkDark else clay.textPrimary,
                                        fontSize = 10.5.sp,
                                        fontWeight = if (isCurrent) FontWeight.ExtraBold else FontWeight.Bold,
                                        lineHeight = 13.sp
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
private fun ClayMusicCircleButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 46.dp,
    iconSize: Dp = 21.dp,
    isActive: Boolean = false
) {
    val clay = ClayTheme.colors
    var isFocused by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(if (isFocused) 1.08f else 1f, label = "music_btn_focus")

    Box(
        modifier = modifier
            .scale(scale)
            .size(size)
            .then(
                when {
                    isActive -> Modifier.clayCoralOrb(radius = 999.dp)
                    clay.isDark -> Modifier.clayPuffy(clay, color = clay.surfaceElevated, radius = 999.dp, depth = 0.85f)
                    else -> Modifier.clayPlayerWhiteTile(radius = 999.dp)
                }
            )
            .border(
                width = if (isFocused) 2.5.dp else 0.dp,
                color = if (isFocused) Color.White else Color.Transparent,
                shape = CircleShape
            )
            .onFocusChanged { isFocused = it.isFocused }
            .focusable()
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = if (isActive) ClayPalette.PlayerPlum else if (clay.isDark) clay.textPrimary else ClayPalette.PlayerPlum,
            modifier = Modifier.size(iconSize)
        )
    }
}

@Composable
private fun ClayWaveformSeekBar(
    positionMs: Long,
    durationMs: Long,
    activeColor: Color,
    unplayedColor: Color,
    onSeek: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    var widthPx by remember { mutableFloatStateOf(1f) }
    val fraction = if (durationMs > 0L) (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f) else 0f

    Box(
        modifier = modifier
            .height(44.dp)
            .onSizeChanged { widthPx = it.width.toFloat().coerceAtLeast(1f) }
            .pointerInput(durationMs) {
                detectTapGestures { offset ->
                    if (durationMs > 0L) {
                        val pct = (offset.x / widthPx).coerceIn(0f, 1f)
                        onSeek((durationMs * pct).toLong())
                    }
                }
            }
            .pointerInput(durationMs) {
                detectHorizontalDragGestures { change, _ ->
                    change.consume()
                    if (durationMs > 0L) {
                        val pct = (change.position.x / widthPx).coerceIn(0f, 1f)
                        onSeek((durationMs * pct).toLong())
                    }
                }
            }
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val count = WaveformBarHeights.size
            val barWidth = 3.6.dp.toPx()
            val step = if (count > 1) (size.width - barWidth) / (count - 1) else 0f
            val centerY = size.height / 2f
            val corner = CornerRadius(barWidth / 2f, barWidth / 2f)

            for (i in 0 until count) {
                val t = if (count > 1) i.toFloat() / (count - 1) else 0f
                val isPlayed = fraction > 0f && t <= fraction
                val h = size.height * 0.86f * WaveformBarHeights[i]
                val x = i * step
                drawRoundRect(
                    color = if (isPlayed) activeColor else unplayedColor,
                    topLeft = Offset(x, centerY - h / 2f),
                    size = Size(barWidth, h),
                    cornerRadius = corner
                )
            }
        }
    }
}

private fun Color.withAlpha(alpha: Float): Color = this.copy(alpha = alpha)
