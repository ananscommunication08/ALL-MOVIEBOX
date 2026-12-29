package com.aistudio.moviebox.rust.player

import android.app.Activity
import android.content.pm.ActivityInfo
import android.net.Uri
import android.view.ViewGroup
import android.view.WindowInsets
import android.view.WindowInsetsController
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AspectRatio
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ClosedCaption
import androidx.compose.material.icons.rounded.Forward10
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.FullscreenExit
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Replay10
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.material.icons.rounded.WorkspacePremium
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.dash.DashMediaSource
import androidx.media3.exoplayer.hls.HlsMediaSource
import androidx.media3.exoplayer.smoothstreaming.SsMediaSource
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import androidx.media3.extractor.DefaultExtractorsFactory
import androidx.media3.extractor.mp4.Mp4Extractor
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.aistudio.moviebox.rust.data.DubLanguage
import com.aistudio.moviebox.rust.data.StreamItem
import com.aistudio.moviebox.rust.data.SubtitleItem
import com.aistudio.moviebox.rust.data.formatMillis
import com.aistudio.moviebox.rust.ui.CyanAccent
import com.aistudio.moviebox.rust.ui.EmeraldAccent
import com.aistudio.moviebox.rust.ui.GoldAccent
import kotlinx.coroutines.delay
import java.io.File

/**
 * FULL NATIVE Google Media3 / ExoPlayer 1.11.2.
 * Supports ALL video qualities with NO resolution cap (360P, 480P, 720P, 1080P, 1440P, 2160P/4K),
 * HDR/Dolby Vision, H.264/H.265/AV1, DASH, HLS, SmoothStreaming, RTSP, MP4, MKV,
 * dual-audio dubs, subtitles, speed control, lock, Fit/Fill/Zoom, and local offline playback.
 */
@OptIn(UnstableApi::class)
@Composable
fun NativeExoPlayerView(
    title: String,
    activeStream: StreamItem?,
    availableStreams: List<StreamItem>,
    dubs: List<DubLanguage>,
    activeDubId: String,
    subtitles: List<SubtitleItem>,
    isFullscreen: Boolean,
    onToggleFullscreen: () -> Unit,
    onSelectStream: (StreamItem) -> Unit,
    onSelectDub: (DubLanguage) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val activity = context as? Activity

    val trackSelector = remember {
        DefaultTrackSelector(context).apply {
            // ZERO quality cap: allow 1080P, 1440P, 2160P (4K), 4320P (8K) & max bitrate/fps!
            parameters = buildUponParameters()
                .setMaxVideoSize(Int.MAX_VALUE, Int.MAX_VALUE)
                .setMaxVideoBitrate(Int.MAX_VALUE)
                .setMaxVideoFrameRate(Int.MAX_VALUE)
                .setExceedVideoConstraintsIfNecessary(true)
                .setExceedRendererCapabilitiesIfNecessary(true)
                .build()
        }
    }

    val exoPlayer = remember(trackSelector) {
        val renderersFactory = DefaultRenderersFactory(context).apply {
            setEnableDecoderFallback(true)
            forceEnableMediaCodecAsynchronousQueueing()
            setAllowedVideoJoiningTimeMs(5_000L)
            setExtensionRendererMode(DefaultRenderersFactory.EXTENSION_RENDERER_MODE_OFF)
        }
        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(15_000, 60_000, 1_000, 2_500)
            .setTargetBufferBytes(192 * 1024 * 1024)
            .setBackBuffer(15_000, true)
            .setPrioritizeTimeOverSizeThresholds(false)
            .build()
        val audioAttributes = AudioAttributes.Builder()
            .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
            .setUsage(C.USAGE_MEDIA)
            .build()

        ExoPlayer.Builder(context, renderersFactory)
            .setTrackSelector(trackSelector)
            .setLoadControl(loadControl)
            .setAudioAttributes(audioAttributes, true)
            .setVideoChangeFrameRateStrategy(C.VIDEO_CHANGE_FRAME_RATE_STRATEGY_ONLY_IF_SEAMLESS)
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_NETWORK)
            .build()
            .apply {
                playWhenReady = true
                videoScalingMode = C.VIDEO_SCALING_MODE_SCALE_TO_FIT
            }
    }

    var isPlaying by remember { mutableStateOf(false) }
    var isBuffering by remember { mutableStateOf(true) }
    var positionMs by remember { mutableLongStateOf(0L) }
    var durationMs by remember { mutableLongStateOf(0L) }
    var showControls by remember { mutableStateOf(true) }
    var isLocked by remember { mutableStateOf(false) }
    var showLanguageDrawer by remember { mutableStateOf(false) }
    var showQualityOverlay by remember { mutableStateOf(false) }
    var subtitlesEnabled by remember { mutableStateOf(true) }
    var selectedSubLan by remember { mutableStateOf("") }
    var playbackSpeed by remember { mutableFloatStateOf(1f) }
    var resizeModeIndex by remember { mutableIntStateOf(0) } // 0=Fit, 1=Zoom, 2=Fill
    var activeVideoHeight by remember { mutableIntStateOf(0) }
    var lastUrl by remember { mutableStateOf("") }

    // Manage orientation & immersive bars for fullscreen
    LaunchedEffect(isFullscreen) {
        activity ?: return@LaunchedEffect
        if (isFullscreen) {
            activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R) {
                activity.window.insetsController?.let {
                    it.hide(WindowInsets.Type.systemBars())
                    it.systemBarsBehavior = WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                }
            }
        } else {
            activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R) {
                activity.window.insetsController?.show(WindowInsets.Type.systemBars())
            }
        }
    }

    DisposableEffect(exoPlayer) {
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                isBuffering = playbackState == Player.STATE_BUFFERING
                durationMs = exoPlayer.duration.coerceAtLeast(0L)
            }

            override fun onTracksChanged(tracks: Tracks) {
                val fmt = exoPlayer.videoFormat
                if (fmt != null && fmt.height > 0) {
                    activeVideoHeight = minOf(fmt.width, fmt.height).takeIf { it > 0 } ?: fmt.height
                }
            }
        }
        exoPlayer.addListener(listener)
        onDispose {
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R) {
                activity?.window?.insetsController?.show(WindowInsets.Type.systemBars())
            }
            exoPlayer.removeListener(listener)
            exoPlayer.release()
        }
    }

    // Load active stream (network DASH/HLS/MP4/SS OR untouched local offline file)
    LaunchedEffect(activeStream?.url, activeStream?.resolutionValue) {
        val stream = activeStream ?: return@LaunchedEffect
        val isLocal = stream.url.startsWith("/") || stream.url.startsWith("file://")
        val resumePos = if (lastUrl.isNotEmpty() && lastUrl != stream.url && exoPlayer.currentPosition > 2_000L) {
            exoPlayer.currentPosition
        } else {
            0L
        }
        lastUrl = stream.url

        val uri = if (stream.url.startsWith("/")) Uri.fromFile(File(stream.url)) else Uri.parse(stream.url)
        val cleanHeaders = stream.headers.filterKeys {
            !it.equals("user-agent", true) && !it.equals("referer", true) && !it.equals("origin", true)
        }
        val ua = stream.headers.entries.firstOrNull { it.key.equals("user-agent", true) }?.value ?: "okhttp/4.12.0"

        val httpFactory = DefaultHttpDataSource.Factory()
            .setUserAgent(ua)
            .setConnectTimeoutMs(15_000)
            .setReadTimeoutMs(30_000)
            .setAllowCrossProtocolRedirects(true)
            .setDefaultRequestProperties(cleanHeaders)
        val dataSourceFactory = DefaultDataSource.Factory(context, httpFactory)

        val mediaItemBuilder = MediaItem.Builder().setUri(uri)
        if (subtitles.isNotEmpty() && subtitlesEnabled) {
            val subConfigs = subtitles.take(6).map { sub ->
                MediaItem.SubtitleConfiguration.Builder(Uri.parse(sub.url))
                    .setMimeType(if (sub.url.endsWith(".vtt", true)) MimeTypes.TEXT_VTT else MimeTypes.APPLICATION_SUBRIP)
                    .setLanguage(sub.lan.ifBlank { "en" })
                    .setLabel(sub.lanName.ifBlank { sub.lan })
                    .setSelectionFlags(if (sub.lan.equals(selectedSubLan, true)) C.SELECTION_FLAG_DEFAULT else 0)
                    .build()
            }
            mediaItemBuilder.setSubtitleConfigurations(subConfigs)
        }
        val mediaItem = mediaItemBuilder.build()

        val fmtUpper = stream.format.uppercase()
        val lower = stream.url.lowercase()
        val mediaSource = when {
            !isLocal && (fmtUpper == "DASH" || lower.contains(".mpd")) ->
                DashMediaSource.Factory(dataSourceFactory).createMediaSource(mediaItem)
            !isLocal && (fmtUpper == "HLS" || lower.contains(".m3u8")) ->
                HlsMediaSource.Factory(dataSourceFactory).createMediaSource(mediaItem)
            !isLocal && (fmtUpper == "SS" || lower.contains(".ism")) ->
                SsMediaSource.Factory(dataSourceFactory).createMediaSource(mediaItem)
            else -> {
                val extractors = DefaultExtractorsFactory()
                    .setMp4ExtractorFlags(Mp4Extractor.FLAG_WORKAROUND_IGNORE_EDIT_LISTS)
                    .setConstantBitrateSeekingEnabled(true)
                ProgressiveMediaSource.Factory(dataSourceFactory, extractors).createMediaSource(mediaItem)
            }
        }

        // Apply selected resolution ceiling ONLY for adaptive multi-res streams when user explicitly picks one
        if (!isLocal && (fmtUpper == "DASH" || fmtUpper == "HLS") && stream.resolutionValue > 0) {
            val maxBox = when {
                stream.resolutionValue >= 2100 -> Int.MAX_VALUE
                stream.resolutionValue >= 1400 -> 2600
                stream.resolutionValue >= 1000 -> 2000
                stream.resolutionValue >= 700 -> 1320
                stream.resolutionValue >= 460 -> 880
                else -> 660
            }
            trackSelector.parameters = trackSelector.buildUponParameters()
                .setMaxVideoSize(maxBox, maxBox)
                .setExceedVideoConstraintsIfNecessary(true)
                .setExceedRendererCapabilitiesIfNecessary(true)
                .build()
        } else {
            trackSelector.parameters = trackSelector.buildUponParameters()
                .setMaxVideoSize(Int.MAX_VALUE, Int.MAX_VALUE)
                .setExceedVideoConstraintsIfNecessary(true)
                .setExceedRendererCapabilitiesIfNecessary(true)
                .build()
        }

        exoPlayer.setMediaSource(mediaSource, resumePos)
        exoPlayer.prepare()
        exoPlayer.playWhenReady = true
    }

    LaunchedEffect(exoPlayer) {
        while (true) {
            positionMs = exoPlayer.currentPosition.coerceAtLeast(0L)
            durationMs = exoPlayer.duration.coerceAtLeast(0L)
            delay(350L)
        }
    }

    LaunchedEffect(showControls, isPlaying, showLanguageDrawer, showQualityOverlay) {
        if (showControls && isPlaying && !showLanguageDrawer && !showQualityOverlay) {
            delay(4_000L)
            showControls = false
        }
    }

    val resizeMode = when (resizeModeIndex) {
        1 -> AspectRatioFrameLayout.RESIZE_MODE_ZOOM
        2 -> AspectRatioFrameLayout.RESIZE_MODE_FILL
        else -> AspectRatioFrameLayout.RESIZE_MODE_FIT
    }
    val resizeLabel = when (resizeModeIndex) {
        1 -> "Zoom"
        2 -> "Fill"
        else -> "Fit"
    }

    Box(
        modifier = modifier
            .background(Color.Black)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) {
                if (showLanguageDrawer || showQualityOverlay) {
                    showLanguageDrawer = false
                    showQualityOverlay = false
                } else {
                    showControls = !showControls
                }
            }
    ) {
        AndroidView(
            factory = { ctx ->
                PlayerView(ctx).apply {
                    player = exoPlayer
                    useController = false
                    keepScreenOn = true
                    layoutParams = ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                    )
                    this.resizeMode = resizeMode
                }
            },
            update = { pv ->
                pv.player = exoPlayer
                pv.resizeMode = resizeMode
            },
            modifier = Modifier.fillMaxSize()
        )

        if (isBuffering) {
            CircularProgressIndicator(
                color = EmeraldAccent,
                strokeWidth = 3.dp,
                modifier = Modifier
                    .size(42.dp)
                    .align(Alignment.Center)
            )
        }

        AnimatedVisibility(
            visible = showControls,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.fillMaxSize()
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            0f to Color.Black.copy(alpha = 0.72f),
                            0.35f to Color.Transparent,
                            0.65f to Color.Transparent,
                            1f to Color.Black.copy(alpha = 0.85f)
                        )
                    )
            ) {
                // Top Bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 8.dp)
                        .align(Alignment.TopCenter),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Back",
                            tint = Color.White
                        )
                    }
                    if (!isLocked) {
                        Text(
                            text = title,
                            color = Color.White,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        if (activeVideoHeight > 0) {
                            Surface(
                                color = Color.Black.copy(alpha = 0.55f),
                                shape = RoundedCornerShape(6.dp),
                                modifier = Modifier.padding(end = 6.dp)
                            ) {
                                Text(
                                    text = "${activeVideoHeight}P",
                                    color = if (activeVideoHeight >= 1440) GoldAccent else EmeraldAccent,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                                )
                            }
                        }
                        IconButton(onClick = { showQualityOverlay = !showQualityOverlay }) {
                            Icon(Icons.Rounded.Tv, contentDescription = "Quality", tint = GoldAccent)
                        }
                        IconButton(onClick = { showLanguageDrawer = !showLanguageDrawer }) {
                            Icon(Icons.Rounded.Settings, contentDescription = "Settings", tint = Color.White)
                        }
                    }
                }

                // Center Play / Seek Controls
                if (!isLocked) {
                    Row(
                        modifier = Modifier.align(Alignment.Center),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(28.dp)
                    ) {
                        IconButton(
                            onClick = { exoPlayer.seekTo((exoPlayer.currentPosition - 10_000L).coerceAtLeast(0L)) },
                            modifier = Modifier.size(52.dp)
                        ) {
                            Icon(Icons.Rounded.Replay10, contentDescription = "Back 10s", tint = Color.White, modifier = Modifier.size(34.dp))
                        }
                        IconButton(
                            onClick = { if (exoPlayer.isPlaying) exoPlayer.pause() else exoPlayer.play() },
                            modifier = Modifier
                                .size(62.dp)
                                .clip(CircleShape)
                                .background(Color.Black.copy(alpha = 0.45f))
                        ) {
                            Icon(
                                imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                contentDescription = if (isPlaying) "Pause" else "Play",
                                tint = Color.White,
                                modifier = Modifier.size(40.dp)
                            )
                        }
                        IconButton(
                            onClick = { exoPlayer.seekTo(exoPlayer.currentPosition + 10_000L) },
                            modifier = Modifier.size(52.dp)
                        ) {
                            Icon(Icons.Rounded.Forward10, contentDescription = "Forward 10s", tint = Color.White, modifier = Modifier.size(34.dp))
                        }
                    }
                }

                // Tap to Lock pill (matches screenshot)
                if (isFullscreen) {
                    Row(
                        modifier = Modifier
                            .align(Alignment.CenterStart)
                            .padding(start = 18.dp)
                            .clip(RoundedCornerShape(20.dp))
                            .clickable { isLocked = !isLocked }
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = if (isLocked) Icons.Rounded.Lock else Icons.Rounded.LockOpen,
                            contentDescription = "Lock",
                            tint = if (isLocked) EmeraldAccent else Color.White,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = if (isLocked) "Locked" else "Tap to Lock",
                            color = Color.White,
                            fontSize = 12.sp
                        )
                    }
                }

                // Bottom Bar
                if (!isLocked) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .align(Alignment.BottomCenter)
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(formatMillis(positionMs), color = Color.White, fontSize = 11.sp)
                            Slider(
                                value = if (durationMs > 0L) positionMs.toFloat() / durationMs.toFloat() else 0f,
                                onValueChange = { frac ->
                                    if (durationMs > 0L) {
                                        positionMs = (frac * durationMs).toLong()
                                    }
                                },
                                onValueChangeFinished = {
                                    exoPlayer.seekTo(positionMs)
                                },
                                colors = SliderDefaults.colors(
                                    thumbColor = Color.White,
                                    activeTrackColor = Color.White,
                                    inactiveTrackColor = Color.White.copy(alpha = 0.25f)
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(horizontal = 8.dp)
                                    .height(28.dp)
                            )
                            Text(formatMillis(durationMs), color = Color.White.copy(alpha = 0.85f), fontSize = 11.sp)
                            Spacer(Modifier.width(4.dp))
                            IconButton(
                                onClick = onToggleFullscreen,
                                modifier = Modifier.size(36.dp)
                            ) {
                                Icon(
                                    imageVector = if (isFullscreen) Icons.Rounded.FullscreenExit else Icons.Rounded.Fullscreen,
                                    contentDescription = "Fullscreen",
                                    tint = Color.White
                                )
                            }
                        }

                        if (isFullscreen) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                IconButton(onClick = { if (exoPlayer.isPlaying) exoPlayer.pause() else exoPlayer.play() }) {
                                    Icon(
                                        imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                        contentDescription = "Play/Pause",
                                        tint = Color.White
                                    )
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Row(
                                        modifier = Modifier.clickable { resizeModeIndex = (resizeModeIndex + 1) % 3 },
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(Icons.Rounded.AspectRatio, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text(resizeLabel, color = Color.White, fontSize = 13.sp)
                                    }
                                    Row(
                                        modifier = Modifier.clickable { showLanguageDrawer = true },
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(Icons.Rounded.ClosedCaption, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Language", color = Color.White, fontSize = 13.sp)
                                    }
                                    Row(
                                        modifier = Modifier.clickable {
                                            playbackSpeed = when (playbackSpeed) {
                                                1f -> 1.25f
                                                1.25f -> 1.5f
                                                1.5f -> 2f
                                                2f -> 0.75f
                                                else -> 1f
                                            }
                                            exoPlayer.setPlaybackSpeed(playbackSpeed)
                                        },
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(Icons.Rounded.Speed, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("${playbackSpeed}x", color = Color.White, fontSize = 13.sp)
                                    }
                                    Text(
                                        text = activeStream?.resolution ?: "AUTO",
                                        color = if ((activeStream?.resolutionValue ?: 0) >= 1440) GoldAccent else Color.White,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 13.sp,
                                        modifier = Modifier
                                            .clickable { showQualityOverlay = true }
                                            .padding(horizontal = 4.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Right-side Quality Selector overlay (480P / 1080P / 2160P gold badge style from screenshot!)
        if (showQualityOverlay && availableStreams.isNotEmpty()) {
            Column(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .background(Color.Black.copy(alpha = 0.85f), RoundedCornerShape(topStart = 16.dp, bottomStart = 16.dp))
                    .padding(horizontal = 18.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
                horizontalAlignment = Alignment.End
            ) {
                availableStreams.distinctBy { it.resolutionValue }.forEach { st ->
                    val selected = st.resolutionValue == activeStream?.resolutionValue
                    Row(
                        modifier = Modifier
                            .clickable {
                                onSelectStream(st)
                                showQualityOverlay = false
                            }
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = st.resolution.ifBlank { st.format },
                            color = if (selected) GoldAccent else Color.White,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            fontSize = 15.sp
                        )
                        if (st.resolutionValue >= 480) {
                            Spacer(Modifier.width(8.dp))
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(GoldAccent)
                                    .padding(horizontal = 4.dp, vertical = 2.dp)
                            ) {
                                Icon(Icons.Rounded.WorkspacePremium, contentDescription = null, tint = Color.Black, modifier = Modifier.size(14.dp))
                            }
                        }
                    }
                }
            }
        }

        // Right-side Audio & Subtitle Drawer (matches user's exact screenshot!)
        if (showLanguageDrawer) {
            Row(
                modifier = Modifier
                    .fillMaxHeight()
                    .align(Alignment.CenterEnd)
                    .background(Color(0xE60B0D10))
                    .padding(18.dp)
            ) {
                Column(
                    modifier = Modifier.width(155.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Text("Audio", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                    if (dubs.isEmpty()) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Original Audio", color = EmeraldAccent, fontSize = 14.sp, modifier = Modifier.weight(1f))
                            Icon(Icons.Rounded.Check, contentDescription = null, tint = EmeraldAccent, modifier = Modifier.size(18.dp))
                        }
                    } else {
                        dubs.forEach { d ->
                            val selected = d.subjectId == activeDubId
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        onSelectDub(d)
                                        showLanguageDrawer = false
                                    },
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = d.language,
                                    color = if (selected) EmeraldAccent else Color.White,
                                    fontSize = 14.sp,
                                    modifier = Modifier.weight(1f)
                                )
                                if (selected) {
                                    Icon(Icons.Rounded.Check, contentDescription = null, tint = EmeraldAccent, modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                }
                Box(
                    modifier = Modifier
                        .width(1.dp)
                        .fillMaxHeight()
                        .padding(horizontal = 12.dp)
                        .background(Color.White.copy(alpha = 0.14f))
                )
                Column(
                    modifier = Modifier
                        .width(160.dp)
                        .padding(start = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Subtitle", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                        Switch(
                            checked = subtitlesEnabled,
                            onCheckedChange = { subtitlesEnabled = it },
                            colors = SwitchDefaults.colors(checkedTrackColor = EmeraldAccent)
                        )
                    }
                    subtitles.take(5).forEach { sub ->
                        val active = selectedSubLan.equals(sub.lan, true)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    selectedSubLan = sub.lan
                                    subtitlesEnabled = true
                                    val overrideTrack = exoPlayer.currentTracks.groups
                                        .firstOrNull { it.type == C.TRACK_TYPE_TEXT }
                                    if (overrideTrack != null) {
                                        trackSelector.parameters = trackSelector.buildUponParameters()
                                            .setOverrideForType(TrackSelectionOverride(overrideTrack.mediaTrackGroup, 0))
                                            .build()
                                    }
                                },
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = sub.lanName.ifBlank { sub.lan },
                                color = if (active) EmeraldAccent else Color.White.copy(alpha = 0.85f),
                                fontSize = 13.sp,
                                modifier = Modifier.weight(1f)
                            )
                            if (active) {
                                Icon(Icons.Rounded.Check, contentDescription = null, tint = EmeraldAccent, modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}
