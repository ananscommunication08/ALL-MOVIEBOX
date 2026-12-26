package com.example.ui.home.components

import android.app.Activity
import android.app.PictureInPictureParams
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.ActivityInfo
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.util.Rational
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.widget.FrameLayout
import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.ui.draw.scale
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.FormatListBulleted
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.AspectRatio
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PictureInPictureAlt
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Shadow
import coil.compose.AsyncImage
import com.example.ui.theme.ClayPalette
import com.example.ui.theme.ClayTheme
import com.example.ui.theme.NunitoFontFamily
import com.example.ui.theme.clayPuffy
import com.example.util.DeviceUtils
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.focusable
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import android.view.KeyEvent
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.Tracks
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.analytics.AnalyticsListener
import androidx.media3.exoplayer.dash.DashMediaSource
import androidx.media3.exoplayer.hls.HlsMediaSource
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import androidx.media3.extractor.DefaultExtractorsFactory
import androidx.media3.extractor.mp4.Mp4Extractor
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import android.widget.Toast
import com.example.data.api.MovieBoxApiClient

import com.example.data.download.MovieDownloadManager
import com.example.data.model.DubLanguage
import com.example.data.model.MovieItem
import com.example.data.model.MovieStream
import com.example.data.model.SeasonInfo
import com.example.data.model.StreamPlayResult
import com.example.data.model.SubjectDetailResult
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs

@Composable
fun TvPlayerControlButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: androidx.compose.ui.unit.Dp = 44.dp,
    iconSize: androidx.compose.ui.unit.Dp = 24.dp,
    isPrimary: Boolean = false,
    focusRequester: FocusRequester? = null
) {
    var isFocused by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(
        targetValue = if (isFocused) 1.25f else 1.0f,
        animationSpec = tween(120),
        label = "tv_btn_scale"
    )

    Box(
        modifier = modifier
            .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
            .size(size)
            .scale(scale)
            .onFocusChanged { isFocused = it.isFocused }
            .focusable()
            .clickable(onClick = onClick)
            .onKeyEvent { keyEvent ->
                if (keyEvent.type == KeyEventType.KeyDown &&
                    (keyEvent.nativeKeyEvent.keyCode == KeyEvent.KEYCODE_DPAD_CENTER ||
                     keyEvent.nativeKeyEvent.keyCode == KeyEvent.KEYCODE_ENTER ||
                     keyEvent.nativeKeyEvent.keyCode == KeyEvent.KEYCODE_NUMPAD_ENTER)) {
                    onClick()
                    true
                } else false
            }
            .background(
                color = when {
                    isFocused && isPrimary -> Color.White
                    isFocused -> Color.White.copy(alpha = 0.35f)
                    isPrimary -> Color.White
                    else -> Color.Black.copy(alpha = 0.5f)
                },
                shape = CircleShape
            )
            .border(
                width = if (isFocused) 3.5.dp else 1.dp,
                color = when {
                    isFocused && isPrimary -> Color(0xFFE50914)
                    isFocused -> Color.White
                    else -> Color.White.copy(alpha = 0.2f)
                },
                shape = CircleShape
            ),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = when {
                isPrimary -> Color.Black
                else -> Color.White
            },
            modifier = Modifier.size(iconSize)
        )
    }
}

@Composable
fun Modifier.tvControlFocusable(
    shape: androidx.compose.ui.graphics.Shape = CircleShape,
    borderColor: Color = Color.White
): Modifier = composed {
    var isFocused by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(
        targetValue = if (isFocused) 1.22f else 1f,
        animationSpec = tween(durationMillis = 120),
        label = "tv_ctrl_scale"
    )
    this
        .scale(scale)
        .onFocusChanged { isFocused = it.isFocused }
        .focusable()
        .then(
            if (isFocused) {
                Modifier
                    .border(3.dp, borderColor, shape)
                    .background(Color.White.copy(alpha = 0.35f), shape)
            } else {
                Modifier
            }
        )
}

private const val FALLBACK_STREAM =
    "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/ForBiggerBlazes.mp4"

private const val STREAM_USER_AGENT =
    "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/152.0.0.0 Safari/537.36"
private const val STREAM_REFERER = "https://movieboxph.org/"
private const val STREAM_ORIGIN = "https://movieboxph.org"

private fun Context.findActivity(): Activity? {
    var context = this
    while (context is ContextWrapper) {
        if (context is Activity) return context
        context = context.baseContext
    }
    return null
}

private fun hideSystemUI(activity: Activity) = com.example.ui.theme.hideSystemUI(activity)

private fun showSystemUI(activity: Activity) = com.example.ui.theme.showSystemUI(activity)

private fun formatTime(millis: Long): String {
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

@OptIn(UnstableApi::class)
private fun createMediaSource(
    context: Context,
    streamUrl: String,
    format: String,
    customHeaders: Map<String, String> = emptyMap()
): MediaSource {
    val isLocal = streamUrl.startsWith("/") || streamUrl.startsWith("file:")
    val uri = if (streamUrl.startsWith("/")) Uri.fromFile(java.io.File(streamUrl)) else Uri.parse(streamUrl)

    val isGoogleVideo = streamUrl.contains("googlevideo.com", ignoreCase = true) ||
        customHeaders["Origin"]?.contains("youtube.com", ignoreCase = true) == true
    val isHakunayCdn = streamUrl.contains("hakunaymatata.com", ignoreCase = true) ||
        streamUrl.contains("aoneroom.com", ignoreCase = true)
    val sanitizedCustomHeaders = if (isHakunayCdn) {
        customHeaders.filterKeys { k ->
            !k.equals("Referer", ignoreCase = true) &&
                !k.equals("Origin", ignoreCase = true)
        }
    } else {
        customHeaders
    }
    val defaultHeaders = if (isGoogleVideo || isHakunayCdn) {
        mapOf("Accept" to "*/*")
    } else {
        mapOf(
            "Referer" to STREAM_REFERER,
            "Origin" to STREAM_ORIGIN,
            "Accept" to "*/*"
        )
    }
    val requestHeaders = if (sanitizedCustomHeaders.isNotEmpty()) {
        defaultHeaders + sanitizedCustomHeaders
    } else {
        defaultHeaders
    }
    val userAgent = sanitizedCustomHeaders["User-Agent"]
        ?: sanitizedCustomHeaders["user-agent"]
        ?: if (isHakunayCdn) "okhttp/4.12.0" else STREAM_USER_AGENT

    val httpDataSourceFactory = DefaultHttpDataSource.Factory()
        .setUserAgent(userAgent)
        .setConnectTimeoutMs(15000)
        .setReadTimeoutMs(30000)
        .setAllowCrossProtocolRedirects(true)
        .setDefaultRequestProperties(requestHeaders)

    val dataSourceFactory = DefaultDataSource.Factory(context, httpDataSourceFactory)

    val mediaItem = MediaItem.Builder()
        .setUri(uri)
        .build()

    val lower = format.lowercase()
    val path = uri.path?.lowercase() ?: ""
    return when {
        !isLocal && (lower.contains("dash") || path.endsWith(".mpd")) -> {
            DashMediaSource.Factory(dataSourceFactory).createMediaSource(mediaItem)
        }
        !isLocal && (lower.contains("hls") || path.endsWith(".m3u8")) -> {
            HlsMediaSource.Factory(dataSourceFactory).createMediaSource(mediaItem)
        }
        else -> {
            val extractorsFactory = DefaultExtractorsFactory()
                .setMp4ExtractorFlags(Mp4Extractor.FLAG_WORKAROUND_IGNORE_EDIT_LISTS)
            ProgressiveMediaSource.Factory(dataSourceFactory, extractorsFactory).createMediaSource(mediaItem)
        }
    }
}

private data class AudioTrackItem(
    val id: String,
    val label: String,
    val groupIndex: Int = -1,
    val trackIndex: Int = -1,
    val isDub: Boolean = false,
    val dubSubjectId: String = "",
    val dubDetailPath: String = "",
    val lanCode: String = "",
    val isOriginal: Boolean = false,
    val dub: DubLanguage? = null
)

private val LANGUAGE_MAP = mapOf(
    "hi" to "Hindi", "hin" to "Hindi",
    "en" to "English", "eng" to "English",
    "ta" to "Tamil", "tam" to "Tamil",
    "te" to "Telugu", "tel" to "Telugu",
    "ml" to "Malayalam", "mal" to "Malayalam",
    "kn" to "Kannada", "kan" to "Kannada",
    "bn" to "Bengali", "ben" to "Bengali",
    "mr" to "Marathi", "mar" to "Marathi",
    "pa" to "Punjabi", "pan" to "Punjabi",
    "gu" to "Gujarati", "guj" to "Gujarati",
    "ur" to "Urdu", "urd" to "Urdu",
    "or" to "Odia", "ori" to "Odia",
    "bho" to "Bhojpuri",
    "ko" to "Korean", "kor" to "Korean",
    "ja" to "Japanese", "jpn" to "Japanese",
    "zh" to "Chinese", "zho" to "Chinese", "chi" to "Chinese",
    "es" to "Spanish", "spa" to "Spanish",
    "fr" to "French", "fra" to "French", "fre" to "French",
    "de" to "German", "deu" to "German", "ger" to "German",
    "ru" to "Russian", "rus" to "Russian",
    "pt" to "Portuguese", "por" to "Portuguese",
    "ar" to "Arabic", "ara" to "Arabic",
    "id" to "Indonesian", "ind" to "Indonesian",
    "th" to "Thai", "tha" to "Thai",
    "vi" to "Vietnamese", "vie" to "Vietnamese",
    "tr" to "Turkish", "tur" to "Turkish",
    "it" to "Italian", "ita" to "Italian"
)

private fun resolveDubLabel(lanName: String, lanCode: String, isOriginal: Boolean): String {
    val cleanName = lanName.trim()
    val code = lanCode.trim().lowercase()
    val mappedName = LANGUAGE_MAP[code]

    val baseName = when {
        cleanName.isNotBlank() && !cleanName.equals("Original", ignoreCase = true) && !cleanName.equals("null", ignoreCase = true) -> cleanName
        mappedName != null -> mappedName
        cleanName.isNotBlank() -> cleanName
        code.isNotBlank() -> code.uppercase()
        else -> "Original"
    }

    return if (isOriginal && !baseName.contains("Original", ignoreCase = true)) {
        "$baseName (Original)"
    } else {
        baseName
    }
}

private fun extractResolutionHeight(qualityStr: String): String {
    val lower = qualityStr.lowercase()
    return when {
        lower.contains("4320") || lower.contains("8k") || lower.contains("fuhd") -> "4320"
        lower.contains("2160") || lower.contains("4k") || lower.contains("uhd") -> "2160"
        lower.contains("1440") || lower.contains("2k") || lower.contains("qhd") -> "1440"
        lower.contains("1080") || lower.contains("fhd") -> "1080"
        lower.contains("720") -> "720"
        lower.contains("540") -> "540"
        lower.contains("480") -> "480"
        lower.contains("360") -> "360"
        lower.contains("240") -> "240"
        else -> {
            val dimMatch = Regex("""(\d+)\s*[xX×]\s*(\d+)""").find(qualityStr)
            if (dimMatch != null) {
                val w = dimMatch.groupValues[1].toIntOrNull() ?: 0
                val h = dimMatch.groupValues[2].toIntOrNull() ?: 0
                if (w > 0 && h > 0) return minOf(w, h).toString()
            }
            qualityStr.split("x", "×", "p", " ").lastOrNull { part ->
                part.filter { it.isDigit() }.isNotBlank()
            }?.filter { it.isDigit() } ?: qualityStr.filter { it.isDigit() }
        }
    }
}

private fun formatResolutionDisplay(heightStr: String): String {
    val clean = heightStr.filter { it.isDigit() }
    return when (clean) {
        "4320" -> "7680 × 4320"
        "2160" -> "3840 × 2160"
        "1440" -> "2560 × 1440"
        "1080" -> "1920 × 1080"
        "720" -> "1280 × 720"
        "540" -> "960 × 540"
        "480" -> "854 × 480"
        "360" -> "640 × 360"
        "240" -> "426 × 240"
        else -> if (clean.isNotBlank()) "${clean}p" else ""
    }
}

private fun findBestMatchingAudioTrack(
    availableAudioTracks: List<AudioTrackItem>,
    movie: MovieItem
): AudioTrackItem? {
    if (availableAudioTracks.isEmpty()) return null

    // 1. Direct match by dubSubjectId (exact match for clicked dub subject)
    if (movie.id.isNotBlank()) {
        val bySubj = availableAudioTracks.firstOrNull { it.isDub && it.dubSubjectId == movie.id }
        if (bySubj != null) return bySubj
    }

    // 2. Direct match by dubDetailPath
    if (movie.detailPath.isNotBlank()) {
        val byPath = availableAudioTracks.firstOrNull { it.isDub && it.dubDetailPath == movie.detailPath }
        if (byPath != null) return byPath
    }

    // 3. Search keywords across title, genre, corner, and description
    val searchTarget = "${movie.title} ${movie.genre} ${movie.corner} ${movie.description}".lowercase()

    val languageKeywords = listOf(
        "malayalam" to listOf("malayalam", "mal", "ml", "മലയാളം"),
        "kannada" to listOf("kannada", "kan", "kn", "ಕನ್ನಡ"),
        "telugu" to listOf("telugu", "tel", "te", "తెలుగు"),
        "tamil" to listOf("tamil", "tam", "ta", "தமிழ்"),
        "hindi" to listOf("hindi", "hin", "hi", "हिंदी"),
        "english" to listOf("english", "eng", "en"),
        "bengali" to listOf("bengali", "ben", "bn", "বাংলা"),
        "marathi" to listOf("marathi", "mar", "mr", "मराठी"),
        "punjabi" to listOf("punjabi", "pan", "pa", "ਪੰਜਾਬੀ"),
        "gujarati" to listOf("gujarati", "guj", "gu", "ગુજરાતી"),
        "urdu" to listOf("urdu", "urd", "ur"),
        "bhojpuri" to listOf("bhojpuri", "bho"),
        "odia" to listOf("odia", "oriya", "ori"),
        "korean" to listOf("korean", "kor", "ko"),
        "japanese" to listOf("japanese", "jpn", "ja"),
        "chinese" to listOf("chinese", "chi", "zho", "zh"),
        "spanish" to listOf("spanish", "spa", "es"),
        "french" to listOf("french", "fra", "fre", "fr"),
        "german" to listOf("german", "deu", "ger", "de"),
        "russian" to listOf("russian", "rus", "ru"),
        "portuguese" to listOf("portuguese", "por", "pt"),
        "arabic" to listOf("arabic", "ara", "ar"),
        "indonesian" to listOf("indonesian", "ind", "id"),
        "thai" to listOf("thai", "tha", "th"),
        "vietnamese" to listOf("vietnamese", "vie", "vi"),
        "turkish" to listOf("turkish", "tur", "tr"),
        "italian" to listOf("italian", "ita", "it")
    )

    for ((langName, aliases) in languageKeywords) {
        val matchesSearch = aliases.any { alias ->
            if (alias.length <= 2) {
                searchTarget.contains("($alias)") || searchTarget.contains("[$alias]") ||
                searchTarget.contains(" $alias ") || searchTarget.startsWith("$alias ") || searchTarget.endsWith(" $alias")
            } else {
                searchTarget.contains(alias)
            }
        }

        if (matchesSearch) {
            val matchingTrack = availableAudioTracks.firstOrNull { track ->
                track.label.contains(langName, ignoreCase = true) ||
                aliases.any { alias ->
                    track.label.contains(alias, ignoreCase = true) ||
                    track.lanCode.equals(alias, ignoreCase = true)
                }
            }
            if (matchingTrack != null) {
                return matchingTrack
            }
        }
    }

    // 4. Direct label match in title or genre
    val directLabelMatch = availableAudioTracks.firstOrNull { track ->
        track.label.isNotBlank() && track.label != "Default Audio" &&
        (movie.title.contains(track.label, ignoreCase = true) || movie.genre.contains(track.label, ignoreCase = true))
    }
    if (directLabelMatch != null) return directLabelMatch

    // 5. If corner indicates Dub, prefer the first dub
    if (movie.corner.contains("Dub", ignoreCase = true)) {
        val firstDub = availableAudioTracks.firstOrNull { it.isDub }
        if (firstDub != null) return firstDub
    }

    // 6. Original dub if present
    val originalTrack = availableAudioTracks.firstOrNull { it.isOriginal }
    if (originalTrack != null) return originalTrack

    // 7. Fallback to first dub track or first track
    return availableAudioTracks.firstOrNull { it.isDub } ?: availableAudioTracks.firstOrNull()
}

@Composable
fun NormalPlayerSeekBar(
    currentPositionMs: Long,
    durationMs: Long,
    onSeekTo: (Long) -> Unit,
    onSeekingChange: (Boolean, Long) -> Unit,
    modifier: Modifier = Modifier
) {
    var isDragging by remember { mutableStateOf(false) }
    var dragProgress by remember { mutableFloatStateOf(0f) }
    var isFocused by remember { mutableStateOf(false) }

    val actualProgress = if (durationMs > 0) {
        (currentPositionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
    } else 0f

    val displayProgress = if (isDragging) dragProgress else actualProgress

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .height(28.dp)
            .onFocusChanged { isFocused = it.isFocused }
            .focusable()
            .border(
                width = if (isFocused) 2.dp else 0.dp,
                color = if (isFocused) Color.White else Color.Transparent,
                shape = RoundedCornerShape(4.dp)
            )
            .onKeyEvent { keyEvent ->
                if (keyEvent.type == KeyEventType.KeyDown) {
                    when (keyEvent.nativeKeyEvent.keyCode) {
                        KeyEvent.KEYCODE_DPAD_LEFT -> {
                            val target = (currentPositionMs - 10000L).coerceAtLeast(0L)
                            onSeekTo(target)
                            true
                        }
                        KeyEvent.KEYCODE_DPAD_RIGHT -> {
                            val maxDur = if (durationMs > 0) durationMs else Long.MAX_VALUE
                            val target = (currentPositionMs + 10000L).coerceAtMost(maxDur)
                            onSeekTo(target)
                            true
                        }
                        else -> false
                    }
                } else false
            }
            .pointerInput(durationMs) {
                detectTapGestures { offset ->
                    if (size.width > 0 && durationMs > 0) {
                        val progress = (offset.x / size.width).coerceIn(0f, 1f)
                        val targetMs = (progress * durationMs).toLong()
                        onSeekTo(targetMs)
                    }
                }
            }
            .pointerInput(durationMs) {
                detectHorizontalDragGestures(
                    onDragStart = { offset ->
                        if (size.width > 0 && durationMs > 0) {
                            isDragging = true
                            dragProgress = (offset.x / size.width).coerceIn(0f, 1f)
                            onSeekingChange(true, (dragProgress * durationMs).toLong())
                        }
                    },
                    onDragEnd = {
                        if (durationMs > 0) {
                            val targetMs = (dragProgress * durationMs).toLong()
                            onSeekTo(targetMs)
                        }
                        isDragging = false
                        onSeekingChange(false, 0L)
                    },
                    onDragCancel = {
                        isDragging = false
                        onSeekingChange(false, 0L)
                    },
                    onHorizontalDrag = { change, _ ->
                        change.consume()
                        if (size.width > 0 && durationMs > 0) {
                            val newProgress = (change.position.x / size.width).coerceIn(0f, 1f)
                            dragProgress = newProgress
                            onSeekingChange(true, (newProgress * durationMs).toLong())
                        }
                    }
                )
            },
        contentAlignment = Alignment.CenterStart
    ) {
        val thumbRadius = if (isDragging || isFocused) 9.dp else 5.dp
        val trackHeight = if (isFocused) 5.dp else 3.dp
        val activeColor = if (isFocused) Color(0xFFE50914) else ClayPalette.CoralPink

        Canvas(modifier = Modifier.fillMaxSize()) {
            val centerY = size.height / 2f
            val progressX = (displayProgress * size.width).coerceIn(0f, size.width)

            // Inactive track (thin translucent line)
            drawLine(
                color = Color.White.copy(alpha = 0.35f),
                start = Offset(0f, centerY),
                end = Offset(size.width, centerY),
                strokeWidth = trackHeight.toPx(),
                cap = StrokeCap.Round
            )

            // Active track (coral pink on mobile, crimson when TV-focused)
            if (progressX > 0f) {
                drawLine(
                    color = activeColor,
                    start = Offset(0f, centerY),
                    end = Offset(progressX, centerY),
                    strokeWidth = trackHeight.toPx(),
                    cap = StrokeCap.Round
                )
            }

            // Circular thumb with glowing red ring when focused for TV remote
            if (isFocused) {
                drawCircle(
                    color = Color.White,
                    radius = (thumbRadius + 3.dp).toPx(),
                    center = Offset(progressX, centerY)
                )
            }
            drawCircle(
                color = activeColor,
                radius = thumbRadius.toPx(),
                center = Offset(progressX, centerY)
            )
        }
    }
}

/**
 * AndroidX Media3 (ExoPlayer 1.5.1) Player matching the user's authentic screenshots:
 * - Clean white controls, white circular play/pause button with black icon
 * - Top Bar: Back button, Title, Volume/Mute, Lock Screen toggle
 * - Bottom Controls: Aspect Ratio (Fit/Fill/Zoom), PiP, Rewind (<<), Play/Pause, Fast Forward (>>), Settings, Fullscreen
 * - Timeline: Current time (00:00) | Scrubber line | Total time (00:00)
 * - Settings Dialog: VIDEO and AUDIO tabs, None, Auto, Resolution radio list, CANCEL and OK buttons
 */
private enum class LandscapePanel { NONE, SETTINGS, ASPECT, EPISODES }

@OptIn(UnstableApi::class)
@Composable
fun DetailVideoPlayer(
    movie: MovieItem,
    isSeries: Boolean = true,
    selectedSeason: Int = 1,
    selectedEpisode: Int = 1,
    selectedQuality: String = "1080p",
    dubs: List<DubLanguage> = emptyList(),
    selectedDub: DubLanguage? = null,
    onDubSelected: ((DubLanguage) -> Unit)? = null,
    onDubsListUpdated: ((List<DubLanguage>) -> Unit)? = null,
    onQualitySelected: (String) -> Unit = {},
    onAvailableQualitiesChanged: (List<String>) -> Unit = {},
    onStreamResultFetched: (StreamPlayResult) -> Unit = {},
    isFullscreen: Boolean = false,
    onFullscreenChanged: (Boolean) -> Unit = {},
    onBackClick: (() -> Unit)? = null,
    isFromShortsPage: Boolean = false,
    isDownloaded: Boolean = false,
    isLastEpisodeOfLastSeason: Boolean = false,
    onPlayNext: (() -> Unit)? = null,
    hasPrevEpisode: Boolean = false,
    onPlayPrev: (() -> Unit)? = null,
    externalOpenDownloadTrigger: Int = 0,
    externalOpenEpisodesClick: (() -> Unit)? = null,
    onOpenDownloadPicker: ((MovieItem, List<SeasonInfo>, List<Int>, Int, DubLanguage?) -> Unit)? = null,
    onPlaybackEnded: (() -> Unit)? = null,
    availableSeasons: List<Int> = emptyList(),
    seasonsInfo: List<SeasonInfo> = emptyList(),
    onSubjectDetailUpdated: ((SubjectDetailResult) -> Unit)? = null,
    initialSeekMs: Long = 0L,
    onProgressUpdate: ((Long, Long) -> Unit)? = null,
    externalSeekTrigger: Pair<Int, Long>? = null,
    onSeasonEpisodeSelected: ((Int, Int) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val activity = remember { context.findActivity() }
    val scope = rememberCoroutineScope()

    val playerFocusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        try {
            playerFocusRequester.requestFocus()
        } catch (_: Exception) {}
    }

    var resolvedStreams by remember { mutableStateOf<List<MovieStream>>(emptyList()) }
    var activeStreamUrl by remember { mutableStateOf("") }
    var activeFormat by remember { mutableStateOf("MP4") }
    var activeStreamHeaders by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    var triedStreamUrls by remember { mutableStateOf<Set<String>>(emptySet()) }
    var isFetchingStream by remember { mutableStateOf(true) }
    var playbackError by remember { mutableStateOf<String?>(null) }
    var lastLoadedStreamKey by remember { mutableStateOf("") }
    val isNonShortsMovieBoxOrLookr = remember(movie.isStoryTvServer, movie.isFreeReelsServer, movie.isVskitServer, movie.subjectType) {
        !movie.isStoryTvServer && !movie.isFreeReelsServer && !movie.isVskitServer && movie.subjectType != 7
    }
    var isVideoPortrait by remember(movie.id, isFromShortsPage, isNonShortsMovieBoxOrLookr) {
        mutableStateOf(if (isNonShortsMovieBoxOrLookr) false else (isFromShortsPage || movie.isShort))
    }
    val isYouTubeMovie = remember(movie.source) { movie.source.equals("youtube", ignoreCase = true) }
    var useYouTubeWebEmbed by remember(movie.id, movie.detailPath) { mutableStateOf(isYouTubeMovie) }
    var ytWebSeekRequestMs by remember { mutableLongStateOf(-1L) }

    // Dub languages fetched from details
    var currentDubs by remember(movie.id, dubs) { mutableStateOf(if (dubs.isNotEmpty()) dubs else movie.dubs) }
    LaunchedEffect(dubs) {
        if (dubs.isNotEmpty()) {
            currentDubs = dubs
        }
    }
    var internalDetailedInfo by remember { mutableStateOf<SubjectDetailResult?>(null) }
    var internalAudioTracks by remember { mutableStateOf<List<AudioTrackItem>>(emptyList()) }

    // Fetch details to retrieve available dub languages if not pre-populated
    LaunchedEffect(movie.id, movie.detailPath, isDownloaded) {
        if (!isDownloaded && (movie.detailPath.isNotBlank() || movie.id.isNotBlank())) {
            try {
                val detail = if (movie.source.equals("youtube", ignoreCase = true)) {
                    com.example.data.api.YouTubeApiClient.fetchVideoDetail(
                        videoId = movie.id.ifBlank { movie.detailPath }
                    )
                } else if (movie.source.equals("lookr", ignoreCase = true)) {
                    com.example.data.api.LookrApiClient.fetchSubjectDetail(
                        detailPath = movie.detailPath,
                        subjectId = movie.id
                    )
                } else {
                    MovieBoxApiClient.fetchSubjectDetail(
                        context = context,
                        detailPath = movie.detailPath,
                        fallbackSubjectId = movie.id
                    )
                }
                if (detail != null) {
                    internalDetailedInfo = detail
                    if (detail.dubs.isNotEmpty()) {
                        currentDubs = detail.dubs
                        onDubsListUpdated?.invoke(detail.dubs)
                    }
                }
            } catch (_: Exception) {}
        }
    }

    // Resolved seasons & episodes mapping for batch download
    val resolvedSeasons = remember(availableSeasons, seasonsInfo, internalDetailedInfo, isSeries) {
        if (!isSeries) listOf(0)
        else {
            val list = when {
                availableSeasons.isNotEmpty() -> availableSeasons.filter { it > 0 }
                seasonsInfo.isNotEmpty() -> seasonsInfo.map { it.seasonNumber }.filter { it > 0 }
                internalDetailedInfo != null && internalDetailedInfo!!.seasons.isNotEmpty() ->
                    internalDetailedInfo!!.seasons.map { it.seasonNumber }.filter { it > 0 }
                else -> listOf(if (selectedSeason > 0) selectedSeason else 1)
            }
            if (list.isEmpty()) listOf(1) else list
        }
    }

    val resolvedSeasonEpisodesMap = remember(resolvedSeasons, seasonsInfo, internalDetailedInfo, isSeries) {
        if (!isSeries) emptyMap()
        else {
            val sInfoList = when {
                seasonsInfo.isNotEmpty() -> seasonsInfo
                internalDetailedInfo != null && internalDetailedInfo!!.seasons.isNotEmpty() ->
                    internalDetailedInfo!!.seasons
                else -> emptyList()
            }
            resolvedSeasons.associateWith { sNum ->
                val sObj = sInfoList.find { it.seasonNumber == sNum }
                sObj?.resolvedEpisodeNumbers ?: emptyList()
            }
        }
    }

    val isTv = remember { DeviceUtils.isAndroidTv(context) }

    // Fullscreen state - on TV directly opens in fullscreen
    var isFullscreenActive by remember { mutableStateOf(if (isTv) true else isFullscreen) }

    // Playback state
    var isPlaying by remember { mutableStateOf(true) }
    var isBuffering by remember { mutableStateOf(true) }
    var currentPositionMs by remember { mutableLongStateOf(0L) }
    var durationMs by remember { mutableLongStateOf(0L) }
    var controlsVisible by remember { mutableStateOf(!isTv) }
    val playControlFocusRequester = remember { FocusRequester() }

    // Lock screen state
    var isLocked by remember { mutableStateOf(false) }

    // Volume state
    var isMuted by remember { mutableStateOf(false) }

    // Audio Manager for volume gestures
    val audioManager = remember { context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager }

    // Gesture control states
    var activeGesture by remember { mutableStateOf(PlayerGestureType.NONE) }
    var seekGestureState by remember { mutableStateOf<PlayerSeekHudState?>(null) }
    var doubleTapFeedback by remember { mutableStateOf<PlayerDoubleTapFeedback?>(null) }
    var brightnessFraction by remember {
        val win = activity?.window
        val lp = win?.attributes
        val b = if (lp != null && lp.screenBrightness >= 0f) {
            lp.screenBrightness
        } else {
            try {
                val sysB = android.provider.Settings.System.getInt(
                    context.contentResolver,
                    android.provider.Settings.System.SCREEN_BRIGHTNESS,
                    128
                )
                (sysB / 255f).coerceIn(0.05f, 1f)
            } catch (_: Exception) { 0.5f }
        }
        mutableFloatStateOf(b)
    }
    var volumeFraction by remember {
        val maxVol = audioManager?.getStreamMaxVolume(AudioManager.STREAM_MUSIC)?.toFloat() ?: 15f
        val curVol = audioManager?.getStreamVolume(AudioManager.STREAM_MUSIC)?.toFloat() ?: 8f
        mutableFloatStateOf((curVol / maxVol).coerceIn(0f, 1f))
    }
    var isBrightnessHudVisible by remember { mutableStateOf(false) }
    var isVolumeHudVisible by remember { mutableStateOf(false) }

    // Drag tracking variables
    var dragStartX by remember { mutableFloatStateOf(0f) }
    var dragAccumulatedDx by remember { mutableFloatStateOf(0f) }
    var dragAccumulatedDy by remember { mutableFloatStateOf(0f) }
    var dragInitialSeekMs by remember { mutableLongStateOf(0L) }
    var dragInitialBrightness by remember { mutableFloatStateOf(0.5f) }
    var dragInitialVolumeIndex by remember { mutableIntStateOf(8) }

    // Aspect ratio resize mode (Fit / Fill / Stretch / Zoom / 16:9 / 4:3)
    var aspectMode by remember {
        mutableStateOf(if (isTv) VideoAspectMode.FIT else VideoAspectMode.STRETCH)
    }
    val resizeMode = when (aspectMode) {
        VideoAspectMode.FIT -> AspectRatioFrameLayout.RESIZE_MODE_FIT
        VideoAspectMode.FILL, VideoAspectMode.ZOOM -> AspectRatioFrameLayout.RESIZE_MODE_ZOOM
        VideoAspectMode.STRETCH, VideoAspectMode.RATIO_16_9, VideoAspectMode.RATIO_4_3 ->
            AspectRatioFrameLayout.RESIZE_MODE_FILL
    }
    var activePanel by remember { mutableStateOf(LandscapePanel.NONE) }
    var isFastSpeed by remember { mutableStateOf(false) }
    var playPauseHudLabel by remember { mutableStateOf<String?>(null) }

    // Settings modal dialog state (TV) & Download dialog state
    var showSettingsDialog by remember { mutableStateOf(false) }
    var showDownloadDialog by remember { mutableStateOf(false) }
    LaunchedEffect(externalOpenDownloadTrigger) {
        if (externalOpenDownloadTrigger > 0) {
            showDownloadDialog = true
        }
    }
    var settingsActiveTab by remember { mutableStateOf("VIDEO") } // "VIDEO" or "AUDIO"
    var tempSelectedVideoQuality by remember { mutableStateOf("1920 × 1080") }
    var currentActiveVideoQuality by remember { mutableStateOf("1920 × 1080") }
    var tempSelectedAudioTrackId by remember { mutableStateOf("auto") }
    var currentActiveAudioTrackId by remember { mutableStateOf("auto") }
    var lastActiveDubTrackId by remember { mutableStateOf("auto") }
    var noDubMessage by remember { mutableStateOf<String?>(null) }
    var hasTriggeredAutoPlayNext by remember { mutableStateOf(false) }

    // Auto-dismiss "No dub language available" notification
    LaunchedEffect(noDubMessage) {
        if (noDubMessage != null) {
            kotlinx.coroutines.delay(3500L)
            noDubMessage = null
        }
    }

    // Combine dubs and internal tracks into availableAudioTracks
    val availableAudioTracks = remember(currentDubs, internalAudioTracks) {
        val list = mutableListOf<AudioTrackItem>()
        if (currentDubs.isNotEmpty()) {
            for ((idx, dub) in currentDubs.withIndex()) {
                val label = resolveDubLabel(dub.lanName, dub.lanCode, dub.original)
                val safeSubjId = dub.subjectId.ifBlank { dub.lanCode.ifBlank { dub.lanName.ifBlank { "$idx" } } }
                val effectiveSubjId = dub.subjectId.ifBlank {
                    if (dub.original) movie.id else ""
                }
                list.add(
                    AudioTrackItem(
                        id = "dub_${safeSubjId}_${dub.lanCode.ifBlank { "$idx" }}",
                        label = label,
                        isDub = true,
                        dubSubjectId = effectiveSubjId,
                        dubDetailPath = dub.detailPath,
                        lanCode = dub.lanCode,
                        isOriginal = dub.original,
                        dub = dub
                    )
                )
            }
        }
        for (internal in internalAudioTracks) {
            if (internal.id != "auto" && internal.id != "default") {
                list.add(internal)
            }
        }
        if (list.isEmpty()) {
            list.add(AudioTrackItem("auto", "Default Audio"))
        }
        list
    }

    fun findTrackForDub(targetDub: DubLanguage?, tracks: List<AudioTrackItem>): AudioTrackItem? {
        if (targetDub == null) return null
        return tracks.firstOrNull { it.dub == targetDub }
            ?: tracks.firstOrNull { it.isDub && targetDub.subjectId.isNotBlank() && it.dubSubjectId == targetDub.subjectId }
            ?: tracks.firstOrNull { it.isDub && targetDub.detailPath.isNotBlank() && it.dubDetailPath == targetDub.detailPath }
            ?: tracks.firstOrNull { it.isDub && targetDub.lanCode.isNotBlank() && it.lanCode.equals(targetDub.lanCode, ignoreCase = true) && it.isOriginal == targetDub.original }
            ?: tracks.firstOrNull { it.isDub && targetDub.lanCode.isNotBlank() && it.lanCode.equals(targetDub.lanCode, ignoreCase = true) }
            ?: tracks.firstOrNull { it.isDub && targetDub.lanName.isNotBlank() && it.label.contains(targetDub.lanName, ignoreCase = true) }
    }

    // Ensure the correct audio track (e.g. Malayalam, Kannada, Hindi, Tamil, Telugu, etc.) is selected
    LaunchedEffect(availableAudioTracks, movie.id, movie.title, movie.genre, movie.corner) {
        if (availableAudioTracks.isNotEmpty()) {
            val isCurrentValid = availableAudioTracks.any { it.id == currentActiveAudioTrackId }
            val shouldSelect = !isCurrentValid ||
                currentActiveAudioTrackId == "auto" ||
                currentActiveAudioTrackId.isBlank() ||
                (!currentActiveAudioTrackId.startsWith("dub_") && availableAudioTracks.any { it.isDub })

            if (shouldSelect) {
                val targetFromProp = findTrackForDub(selectedDub, availableAudioTracks)
                val best = targetFromProp ?: findBestMatchingAudioTrack(availableAudioTracks, movie)
                if (best != null) {
                    currentActiveAudioTrackId = best.id
                    lastActiveDubTrackId = best.id
                    val matchingDub = best.dub ?: currentDubs.firstOrNull { d ->
                        (best.lanCode.isNotBlank() && d.lanCode.equals(best.lanCode, ignoreCase = true)) ||
                        (best.dubDetailPath.isNotBlank() && d.detailPath == best.dubDetailPath) ||
                        (best.dubSubjectId.isNotBlank() && d.subjectId == best.dubSubjectId)
                    }
                    if (matchingDub != null) {
                        onDubSelected?.invoke(matchingDub)
                    }
                }
            }
        }
    }

    // TrackSelector + ExoPlayer instance tuned for silky-smooth >1080p hardware playback
    val trackSelector = remember {
        DefaultTrackSelector(context).apply {
            parameters = buildUponParameters()
                .setMaxVideoSize(Int.MAX_VALUE, Int.MAX_VALUE)
                .setMaxVideoFrameRate(Int.MAX_VALUE)
                .setMaxVideoBitrate(Int.MAX_VALUE)
                .setExceedVideoConstraintsIfNecessary(true)
                .setExceedRendererCapabilitiesIfNecessary(true)
                .build()
        }
    }

    fun applyTrackHeightCap(streamFormat: String, streamUrl: String, resolutionStr: String) {
        val isAdaptive = streamFormat.equals("DASH", ignoreCase = true) ||
            streamFormat.equals("HLS", ignoreCase = true) ||
            streamUrl.contains(".mpd", ignoreCase = true) ||
            streamUrl.contains(".m3u8", ignoreCase = true)
        val height = extractResolutionHeight(resolutionStr).toIntOrNull() ?: 0
        val builder = trackSelector.buildUponParameters()
            .setMaxVideoFrameRate(Int.MAX_VALUE)
            .setMaxVideoBitrate(Int.MAX_VALUE)
            .setExceedVideoConstraintsIfNecessary(true)
            .setExceedRendererCapabilitiesIfNecessary(true)
        val cappedHeight = if (isAdaptive) {
            if (height in 1..1080) height else 1080
        } else {
            height
        }
        if (cappedHeight > 0) {
            val maxBox = when {
                cappedHeight >= 1000 -> 2160
                cappedHeight >= 700 -> 1400
                cappedHeight >= 500 -> 1024
                cappedHeight >= 440 -> 900
                cappedHeight >= 300 -> 680
                else -> maxOf(480, cappedHeight * 2)
            }
            builder
                .setMaxVideoSize(maxBox, maxBox)
                .setMinVideoSize(0, 0)
        } else {
            builder
                .setMaxVideoSize(Int.MAX_VALUE, Int.MAX_VALUE)
                .setMinVideoSize(0, 0)
        }
        trackSelector.setParameters(builder.build())
    }

    val exoPlayer = remember(trackSelector) {
        val renderersFactory = DefaultRenderersFactory(context).apply {
            setEnableDecoderFallback(true)
            forceEnableMediaCodecAsynchronousQueueing()
            setAllowedVideoJoiningTimeMs(5_000L)
            setExtensionRendererMode(DefaultRenderersFactory.EXTENSION_RENDERER_MODE_OFF)
            setMediaCodecSelector(VideoHardwareHelper.buildHardwareFirstCodecSelector())
        }
        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(
                15_000, // minBufferMs for smooth high-bitrate >1080p playback
                50_000, // maxBufferMs
                1_000,  // bufferForPlaybackMs (fast play start)
                2_500   // bufferForPlaybackAfterRebufferMs
            )
            .setTargetBufferBytes(128 * 1024 * 1024)
            .setBackBuffer(10_000, true)
            .setPrioritizeTimeOverSizeThresholds(false)
            .build()
        ExoPlayer.Builder(context, renderersFactory)
            .setTrackSelector(trackSelector)
            .setLoadControl(loadControl)
            .setVideoChangeFrameRateStrategy(C.VIDEO_CHANGE_FRAME_RATE_STRATEGY_ONLY_IF_SEAMLESS)
            .build()
            .apply {
                playWhenReady = true
                videoScalingMode = C.VIDEO_SCALING_MODE_SCALE_TO_FIT
            }
    }

    val currentIsSeries by rememberUpdatedState(isSeries)
    val currentIsLastEpisodeOfLastSeason by rememberUpdatedState(isLastEpisodeOfLastSeason)
    val currentOnPlaybackEnded by rememberUpdatedState(onPlaybackEnded)
    val currentOnPlayNext by rememberUpdatedState(onPlayNext)

    // Attach ExoPlayer Listener
    DisposableEffect(exoPlayer) {
        val hardwareLagHandledUrls = mutableSetOf<String>()
        var activeDecoderName = ""
        var activeShortSideHeight = 0
        var cumulativeDroppedFrames = 0
        var cumulativeDropElapsedMs = 0L
        var cumulativeProcessingOffsetUs = 0L
        var cumulativeProcessingFrames = 0

        fun switchAwayFromLaggingStream(reason: String) {
            val failedUrl = activeStreamUrl
            val effectiveShortSide = if (activeShortSideHeight > 0) {
                activeShortSideHeight
            } else {
                extractResolutionHeight(currentActiveVideoQuality).toIntOrNull() ?: 0
            }
            if (failedUrl.isBlank() || effectiveShortSide <= 1080) return
            if (!hardwareLagHandledUrls.add(failedUrl)) return
            val updatedTried = triedStreamUrls + failedUrl
            triedStreamUrls = updatedTried
            val candidates = resolvedStreams.filter { it.url.isNotBlank() && it.url !in updatedTried }
            if (candidates.isEmpty()) {
                // Single adaptive stream: cap track selector down to 1080p immediately.
                val isAdaptiveActive = activeFormat.equals("DASH", ignoreCase = true) ||
                    activeFormat.equals("HLS", ignoreCase = true) ||
                    failedUrl.contains(".mpd", ignoreCase = true) ||
                    failedUrl.contains(".m3u8", ignoreCase = true)
                if (isAdaptiveActive) {
                    applyTrackHeightCap(activeFormat, failedUrl, "1080")
                    Toast.makeText(context, "Switched to smooth 1080p playback", Toast.LENGTH_SHORT).show()
                }
                return
            }
            // Only retry same resolution if it is explicitly H.264/AVC (avoid jumping 4K MP4 -> lagging 4K DASH).
            val sameResAvcAlt = candidates.firstOrNull {
                (extractResolutionHeight(it.resolution).toIntOrNull() ?: 0) == activeShortSideHeight &&
                    (it.codecName.contains("avc", ignoreCase = true) || it.codecName.contains("264", ignoreCase = true))
            }
            val smoothLowerAlt = candidates
                .filter { (extractResolutionHeight(it.resolution).toIntOrNull() ?: 0) in 144..1080 }
                .maxByOrNull { extractResolutionHeight(it.resolution).toIntOrNull() ?: 0 }
            val adaptiveAlt = candidates.firstOrNull {
                it.format.equals("DASH", ignoreCase = true) || it.format.equals("HLS", ignoreCase = true)
            }
            val nextStream = sameResAvcAlt ?: smoothLowerAlt ?: adaptiveAlt ?: candidates.first()
            val isNextAdaptive = nextStream.format.equals("DASH", ignoreCase = true) ||
                nextStream.format.equals("HLS", ignoreCase = true) ||
                nextStream.url.contains(".mpd", ignoreCase = true) ||
                nextStream.url.contains(".m3u8", ignoreCase = true)
            val effectiveCapRes = if (sameResAvcAlt == null && isNextAdaptive) "1080" else nextStream.resolution
            val resumePos = exoPlayer.currentPosition.coerceAtLeast(0L)
            activeStreamHeaders = nextStream.headers
            activeFormat = nextStream.format
            activeStreamUrl = nextStream.url
            applyTrackHeightCap(nextStream.format, nextStream.url, effectiveCapRes)
            val nextRes = if (sameResAvcAlt == null && isNextAdaptive) "1080" else extractResolutionHeight(nextStream.resolution)
            val nextDisplay = formatResolutionDisplay(nextRes)
            currentActiveVideoQuality = nextDisplay
            tempSelectedVideoQuality = nextDisplay
            playbackError = null
            isBuffering = true
            Toast.makeText(context, "Switched to smooth hardware playback", Toast.LENGTH_SHORT).show()
            scope.launch {
                try {
                    val altHeaders = if (movie.source.equals("lookr", ignoreCase = true)) {
                        com.example.data.api.LookrApiClient.LOOKR_VIDEO_HEADERS + nextStream.headers
                    } else {
                        movie.customHeaders + nextStream.headers
                    }
                    val ms = createMediaSource(context, nextStream.url, nextStream.format, altHeaders)
                    exoPlayer.setMediaSource(ms)
                    exoPlayer.prepare()
                    if (resumePos > 0L) exoPlayer.seekTo(resumePos)
                    exoPlayer.play()
                } catch (_: Exception) {}
            }
        }

        val listener = object : Player.Listener {
            override fun onPlaybackStateChanged(state: Int) {
                when (state) {
                    Player.STATE_BUFFERING -> {
                        isBuffering = true
                        playbackError = null
                    }
                    Player.STATE_READY -> {
                        isBuffering = false
                        playbackError = null
                        durationMs = if (exoPlayer.duration > 0) exoPlayer.duration else 0L
                        hasTriggeredAutoPlayNext = false
                    }
                    Player.STATE_ENDED -> {
                        isBuffering = false
                        if (currentIsSeries && !currentIsLastEpisodeOfLastSeason && !hasTriggeredAutoPlayNext) {
                            hasTriggeredAutoPlayNext = true
                            isPlaying = false
                            currentOnPlaybackEnded?.invoke()
                        } else {
                            isPlaying = false
                            exoPlayer.pause()
                        }
                    }
                    Player.STATE_IDLE -> {
                        isBuffering = false
                    }
                }
            }

            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
            }

            override fun onVideoSizeChanged(videoSize: androidx.media3.common.VideoSize) {
                val rot = videoSize.unappliedRotationDegrees
                val effW = if (rot == 90 || rot == 270) videoSize.height else videoSize.width
                val effH = if (rot == 90 || rot == 270) videoSize.width else videoSize.height
                if (effW > 0 && effH > 0) {
                    isVideoPortrait = effH > effW
                    activeShortSideHeight = minOf(effW, effH)
                    if (activeShortSideHeight > 1080 &&
                        VideoHardwareHelper.isSoftwareDecoderName(activeDecoderName)
                    ) {
                        switchAwayFromLaggingStream("software_decoder")
                    }
                }
            }

            override fun onTracksChanged(tracks: Tracks) {
                val list = mutableListOf<AudioTrackItem>()
                val manifestHeights = sortedSetOf<Int>(compareByDescending { it })
                var selectedInternalTrackId: String? = null
                for ((groupIndex, group) in tracks.groups.withIndex()) {
                    if (group.type == C.TRACK_TYPE_VIDEO) {
                        for (trackIndex in 0 until group.length) {
                            val fmt = group.getTrackFormat(trackIndex)
                            if (fmt.width > 0 && fmt.height > 0) {
                                val shortSide = minOf(fmt.width, fmt.height)
                                if (shortSide in 144..1080) {
                                    manifestHeights.add(shortSide)
                                }
                            }
                        }
                    } else if (group.type == C.TRACK_TYPE_AUDIO) {
                        for (trackIndex in 0 until group.length) {
                            val format = group.getTrackFormat(trackIndex)
                            val langCode = format.language?.lowercase() ?: ""
                            val mappedLang = LANGUAGE_MAP[langCode]
                                ?: format.language?.uppercase()?.ifBlank { null }
                                ?: "Audio ${trackIndex + 1}"
                            val label = format.label ?: mappedLang
                            val trackId = "$groupIndex-$trackIndex"
                            list.add(
                                AudioTrackItem(
                                    id = trackId,
                                    label = label,
                                    groupIndex = groupIndex,
                                    trackIndex = trackIndex,
                                    lanCode = langCode
                                )
                            )
                            if (group.isTrackSelected(trackIndex)) {
                                selectedInternalTrackId = trackId
                            }
                        }
                    }
                }
                internalAudioTracks = list
                // Sync exact real qualities advertised by the active adaptive API manifest (DASH/HLS)
                val isAdaptiveActive = activeFormat.equals("DASH", ignoreCase = true) ||
                    activeFormat.equals("HLS", ignoreCase = true) ||
                    activeStreamUrl.contains(".mpd", ignoreCase = true) ||
                    activeStreamUrl.contains(".m3u8", ignoreCase = true)
                if (isAdaptiveActive && activeStreamUrl.isNotBlank() && manifestHeights.isNotEmpty()) {
                    val otherStreams = resolvedStreams.filter { it.url != activeStreamUrl }
                    val manifestStreams = manifestHeights.map { h ->
                        MovieStream(
                            id = "manifest_${h}p",
                            resolution = "${h}",
                            format = activeFormat.ifBlank {
                                if (activeStreamUrl.contains(".m3u8", ignoreCase = true)) "HLS" else "DASH"
                            },
                            url = activeStreamUrl,
                            headers = activeStreamHeaders
                        )
                    }
                    val merged = (otherStreams + manifestStreams)
                        .sortedWith(
                            compareByDescending<MovieStream> {
                                extractResolutionHeight(it.resolution).toIntOrNull() ?: 0
                            }.thenBy {
                                if (it.format.equals("MP4", ignoreCase = true)) 0 else 1
                            }.thenBy {
                                VideoHardwareHelper.codecPriority(it.codecName)
                            }
                        )
                    val seenRes = mutableSetOf<Int>()
                    val deduped = mutableListOf<MovieStream>()
                    for (s in merged) {
                        val r = extractResolutionHeight(s.resolution).toIntOrNull() ?: 0
                        if (r > 0) {
                            if (seenRes.add(r)) deduped.add(s)
                        } else {
                            deduped.add(s)
                        }
                    }
                    val curKeys = resolvedStreams.map { "${extractResolutionHeight(it.resolution)}_${it.url}" }
                    val newKeys = deduped.map { "${extractResolutionHeight(it.resolution)}_${it.url}" }
                    if (curKeys != newKeys) {
                        resolvedStreams = deduped
                        onAvailableQualitiesChanged(
                            deduped.mapNotNull { s ->
                                val h = extractResolutionHeight(s.resolution)
                                if (h.isBlank()) null else when {
                                    s.format.equals("DASH", ignoreCase = true) -> "${h}p (DASH)"
                                    s.format.equals("HLS", ignoreCase = true) -> "${h}p (HLS)"
                                    else -> "${h}p"
                                }
                            }.distinct()
                        )
                    }
                }
                // Do NOT overwrite with internal track if dub tracks exist or dub is already active
                if (selectedInternalTrackId != null && !currentActiveAudioTrackId.startsWith("dub_") && currentDubs.isEmpty()) {
                    currentActiveAudioTrackId = selectedInternalTrackId
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                isBuffering = false
                if (isYouTubeMovie) {
                    playbackError = null
                    useYouTubeWebEmbed = true
                    exoPlayer.stop()
                    return
                }
                // Try another real stream of the EXACT same episode/movie before failing
                // (e.g., if 1080p DASH HEVC fails to decode on device/emulator, try 720p/480p MP4).
                val failedUrl = activeStreamUrl
                val updatedTried = if (failedUrl.isNotBlank()) triedStreamUrls + failedUrl else triedStreamUrls
                triedStreamUrls = updatedTried
                val alternateStream = resolvedStreams.firstOrNull { candidate ->
                    candidate.url.isNotBlank() && candidate.url !in updatedTried
                }
                if (alternateStream != null) {
                    val resumePos = exoPlayer.currentPosition.coerceAtLeast(0L)
                    activeStreamHeaders = alternateStream.headers
                    activeFormat = alternateStream.format
                    activeStreamUrl = alternateStream.url
                    val altRes = extractResolutionHeight(alternateStream.resolution)
                    val altDisplay = formatResolutionDisplay(altRes)
                    currentActiveVideoQuality = altDisplay
                    tempSelectedVideoQuality = altDisplay
                    playbackError = null
                    isBuffering = true
                    scope.launch {
                        try {
                            val altHeaders = if (movie.source.equals("lookr", ignoreCase = true)) {
                                com.example.data.api.LookrApiClient.LOOKR_VIDEO_HEADERS + alternateStream.headers
                            } else {
                                movie.customHeaders + alternateStream.headers
                            }
                            val ms = createMediaSource(context, alternateStream.url, alternateStream.format, altHeaders)
                            exoPlayer.setMediaSource(ms)
                            exoPlayer.prepare()
                            if (resumePos > 0L) exoPlayer.seekTo(resumePos)
                            exoPlayer.play()
                        } catch (_: Exception) {}
                    }
                    return
                }
                if (movie.source.equals("lookr", ignoreCase = true)) {
                    playbackError = "Stream not available"
                    exoPlayer.stop()
                    exoPlayer.clearMediaItems()
                    return
                }
                playbackError = "Playback error: ${error.errorCodeName}"
                if (activeStreamUrl != FALLBACK_STREAM) {
                    scope.launch {
                        delay(500)
                        try {
                            val fallbackSource = createMediaSource(context, FALLBACK_STREAM, "MP4")
                            exoPlayer.setMediaSource(fallbackSource)
                            exoPlayer.prepare()
                            exoPlayer.play()
                        } catch (_: Exception) {}
                    }
                }
            }
        }
        val analyticsListener = object : AnalyticsListener {
            override fun onVideoDecoderInitialized(
                eventTime: AnalyticsListener.EventTime,
                decoderName: String,
                initializedTimestampMs: Long,
                initializationDurationMs: Long
            ) {
                activeDecoderName = decoderName
                val fmtHeight = exoPlayer.videoFormat?.let { f ->
                    if (f.width > 0 && f.height > 0) minOf(f.width, f.height) else 0
                } ?: 0
                if (fmtHeight > 0) activeShortSideHeight = fmtHeight
                if (activeShortSideHeight > 1080 && VideoHardwareHelper.isSoftwareDecoderName(decoderName)) {
                    switchAwayFromLaggingStream("software_decoder")
                }
            }

            override fun onDroppedVideoFrames(
                eventTime: AnalyticsListener.EventTime,
                droppedFrames: Int,
                elapsedMs: Long
            ) {
                if (droppedFrames <= 0) return
                val fmtHeight = exoPlayer.videoFormat?.let { f ->
                    if (f.width > 0 && f.height > 0) minOf(f.width, f.height) else 0
                } ?: 0
                if (fmtHeight > 0) activeShortSideHeight = fmtHeight
                val safeElapsed = elapsedMs.coerceAtLeast(1L)
                val instantDropRateFps = droppedFrames * 1000.0 / safeElapsed
                cumulativeDroppedFrames += droppedFrames
                cumulativeDropElapsedMs += safeElapsed
                val cumulativeDropRateFps = cumulativeDroppedFrames * 1000.0 / cumulativeDropElapsedMs.coerceAtLeast(1L)
                if (activeShortSideHeight > 1080 &&
                    ((droppedFrames >= 5 && instantDropRateFps >= 3.5) ||
                        (cumulativeDroppedFrames >= 10 && cumulativeDropRateFps >= 3.5))
                ) {
                    cumulativeDroppedFrames = 0
                    cumulativeDropElapsedMs = 0L
                    switchAwayFromLaggingStream("dropped_frames")
                } else if (cumulativeDropElapsedMs > 8_000L) {
                    cumulativeDroppedFrames = 0
                    cumulativeDropElapsedMs = 0L
                }
            }

            override fun onVideoFrameProcessingOffset(
                eventTime: AnalyticsListener.EventTime,
                totalProcessingOffsetUs: Long,
                frameCount: Int
            ) {
                if (frameCount <= 0) return
                val fmtHeight = exoPlayer.videoFormat?.let { f ->
                    if (f.width > 0 && f.height > 0) minOf(f.width, f.height) else 0
                } ?: 0
                if (fmtHeight > 0) activeShortSideHeight = fmtHeight
                if (activeShortSideHeight <= 1080) {
                    cumulativeProcessingOffsetUs = 0L
                    cumulativeProcessingFrames = 0
                    return
                }
                cumulativeProcessingOffsetUs += totalProcessingOffsetUs.coerceAtLeast(0L)
                cumulativeProcessingFrames += frameCount
                if (cumulativeProcessingFrames >= 8) {
                    val avgUs = cumulativeProcessingOffsetUs / cumulativeProcessingFrames
                    cumulativeProcessingOffsetUs = 0L
                    cumulativeProcessingFrames = 0
                    if (avgUs > 38_000L) {
                        switchAwayFromLaggingStream("slow_decoder")
                    }
                }
            }
        }

        exoPlayer.addListener(listener)
        exoPlayer.addAnalyticsListener(analyticsListener)
        onDispose {
            exoPlayer.removeAnalyticsListener(analyticsListener)
            exoPlayer.removeListener(listener)
            exoPlayer.release()
        }
    }

    // Timeline progress updater
    LaunchedEffect(isPlaying, useYouTubeWebEmbed) {
        while (isPlaying && !useYouTubeWebEmbed) {
            currentPositionMs = exoPlayer.currentPosition.coerceAtLeast(0L)
            if (exoPlayer.duration > 0) {
                durationMs = exoPlayer.duration
                // Auto-play next episode when stream finishes or reaches end in case STATE_ENDED event is delayed
                if (durationMs > 2000L && currentPositionMs >= durationMs - 400L) {
                    if (currentIsSeries && !currentIsLastEpisodeOfLastSeason && !hasTriggeredAutoPlayNext) {
                        hasTriggeredAutoPlayNext = true
                        isPlaying = false
                        currentOnPlaybackEnded?.invoke()
                    } else if (currentIsLastEpisodeOfLastSeason && currentPositionMs >= durationMs - 150L) {
                        isPlaying = false
                        exoPlayer.pause()
                    }
                }
            }
            delay(500)
        }
    }

    // Record watch history periodically while watching and when paused
    LaunchedEffect(isPlaying, selectedSeason, selectedEpisode, useYouTubeWebEmbed) {
        var lastRecordedSec = -1L
        while (isPlaying) {
            val cur = if (useYouTubeWebEmbed) currentPositionMs.coerceAtLeast(0L) else exoPlayer.currentPosition.coerceAtLeast(0L)
            val dur = if (useYouTubeWebEmbed) durationMs.coerceAtLeast(0L) else exoPlayer.duration.coerceAtLeast(0L)
            if (dur > 0L && cur > 1000L) {
                val secInterval = cur / 3000L
                if (secInterval != lastRecordedSec) {
                    lastRecordedSec = secInterval
                    val pct = ((cur.toFloat() / dur.toFloat()) * 100).toInt().coerceIn(1, 100)
                    val historyId = "${movie.id}_s${selectedSeason}_e${selectedEpisode}"
                    com.example.data.repository.WatchHistoryManager.recordProgress(
                        com.example.data.model.WatchHistoryItem(
                            id = historyId,
                            movieId = movie.id,
                            title = movie.title,
                            season = selectedSeason,
                            episode = selectedEpisode,
                            isSeries = isSeries,
                            coverUrl = movie.coverUrl.ifBlank { internalDetailedInfo?.coverUrl ?: "" },
                            backdropUrl = movie.backdropUrl.ifBlank { internalDetailedInfo?.backdropUrl ?: "" },
                            durationMs = dur,
                            durationFormatted = formatTime(dur),
                            lastPositionMs = cur,
                            progressPercent = pct,
                            source = movie.source,
                            detailPath = movie.detailPath.ifBlank { internalDetailedInfo?.detailPath ?: "" },
                            subjectType = if (isSeries && movie.subjectType <= 1) 2 else movie.subjectType,
                            genre = movie.genre,
                            isShortsPlayer = false
                        )
                    )
                }
            }
            delay(1000)
        }
    }

    // Sync progress to outer mini-player seam bar and handle external seam seek
    LaunchedEffect(currentPositionMs, durationMs) {
        onProgressUpdate?.invoke(currentPositionMs, durationMs)
    }

    LaunchedEffect(externalSeekTrigger?.first) {
        val trigger = externalSeekTrigger ?: return@LaunchedEffect
        val targetMs = trigger.second.coerceAtLeast(0L)
        if (useYouTubeWebEmbed) {
            ytWebSeekRequestMs = targetMs
        } else {
            exoPlayer.seekTo(targetMs)
        }
        currentPositionMs = targetMs
    }

    LaunchedEffect(playPauseHudLabel) {
        if (playPauseHudLabel != null) {
            delay(750L)
            playPauseHudLabel = null
        }
    }

    // Auto-hide controls after 8 seconds on TV (4s on mobile)
    LaunchedEffect(controlsVisible, isPlaying, isLocked, showSettingsDialog, activePanel, isBuffering, isFetchingStream) {
        if (controlsVisible && isPlaying && !isLocked && !showSettingsDialog && activePanel == LandscapePanel.NONE && !isBuffering && !isFetchingStream) {
            delay(if (isTv) 8000L else 4000L)
            controlsVisible = false
        }
    }

    // Keep controls visible when buffering starts on mobile so user sees the progress indicator around play button
    LaunchedEffect(isBuffering, isFetchingStream) {
        if (!isTv && (isBuffering || isFetchingStream) && !isLocked) {
            controlsVisible = true
        }
    }

    // Request focus on play button when controls become visible on TV
    LaunchedEffect(controlsVisible) {
        if (controlsVisible && isTv) {
            delay(120)
            try {
                playControlFocusRequester.requestFocus()
            } catch (_: Exception) {}
        } else if (!controlsVisible && isTv) {
            delay(80)
            try {
                playerFocusRequester.requestFocus()
            } catch (_: Exception) {}
        }
    }

    // Auto-dismiss double-tap feedback after 950ms
    LaunchedEffect(doubleTapFeedback) {
        if (doubleTapFeedback != null) {
            delay(950L)
            doubleTapFeedback = null
        }
    }

    // Auto-dismiss brightness HUD 1000ms after gesture ends
    LaunchedEffect(isBrightnessHudVisible, activeGesture) {
        if (isBrightnessHudVisible && activeGesture != PlayerGestureType.SWIPE_BRIGHTNESS) {
            delay(1000L)
            isBrightnessHudVisible = false
        }
    }

    // Auto-dismiss volume HUD 1000ms after gesture ends
    LaunchedEffect(isVolumeHudVisible, activeGesture) {
        if (isVolumeHudVisible && activeGesture != PlayerGestureType.SWIPE_VOLUME) {
            delay(1000L)
            isVolumeHudVisible = false
        }
    }

    // Auto-dismiss seek HUD 600ms after seek completes
    LaunchedEffect(seekGestureState, activeGesture) {
        if (seekGestureState != null && activeGesture != PlayerGestureType.SWIPE_SEEK) {
            delay(600L)
            seekGestureState = null
        }
    }

    fun exitFullscreen() {
        activePanel = LandscapePanel.NONE
        activity?.runOnUiThread {
            isFullscreenActive = false
            onFullscreenChanged(false)
            if (!isTv) {
                try {
                    activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                } catch (_: Exception) {}
                showSystemUI(activity)
            }
        }
    }

    fun enterFullscreen() {
        activePanel = LandscapePanel.NONE
        activity?.runOnUiThread {
            isFullscreenActive = true
            onFullscreenChanged(true)
            if (!isTv) {
                val currentVideoSize = exoPlayer.videoSize
                val rot = currentVideoSize.unappliedRotationDegrees
                val effW = if (rot == 90 || rot == 270) currentVideoSize.height else currentVideoSize.width
                val effH = if (rot == 90 || rot == 270) currentVideoSize.width else currentVideoSize.height
                val isPortrait = if (effW > 0 && effH > 0) {
                    effH > effW
                } else if (isNonShortsMovieBoxOrLookr) {
                    isVideoPortrait
                } else {
                    isVideoPortrait || isFromShortsPage || movie.isShort || movie.genre.contains("Short", ignoreCase = true)
                }

                try {
                    if (isPortrait) {
                        activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                    } else {
                        activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                    }
                } catch (_: Exception) {}
            } else {
                try {
                    activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                } catch (_: Exception) {}
            }
            hideSystemUI(activity)
        }
    }

    // Ensure system bars are always restored if DetailVideoPlayer leaves composition while fullscreen
    DisposableEffect(isTv, activity) {
        onDispose {
            if (!isTv && activity != null) {
                showSystemUI(activity)
            }
        }
    }

    // Sync fullscreen state
    LaunchedEffect(isFullscreen) {
        if (isFullscreen != isFullscreenActive) {
            isFullscreenActive = isFullscreen
            if (isFullscreen) {
                enterFullscreen()
            } else {
                exitFullscreen()
            }
        }
    }

    // Keep fullscreen orientation aligned if video aspect ratio is determined after playback starts (Mobile only)
    LaunchedEffect(isVideoPortrait, isFullscreenActive) {
        if (!isTv && isFullscreenActive && activity != null) {
            val targetOrientation = if (isVideoPortrait) {
                ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
            } else {
                ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            }
            try {
                if (activity.requestedOrientation != targetOrientation) {
                    activity.requestedOrientation = targetOrientation
                }
            } catch (_: Exception) {}
        }
    }

    // Back button handling in player
    BackHandler(enabled = activePanel != LandscapePanel.NONE || isLocked || isFullscreenActive) {
        if (activePanel != LandscapePanel.NONE) {
            activePanel = LandscapePanel.NONE
        } else if (isLocked) {
            isLocked = false
        } else if (isFullscreenActive) {
            exitFullscreen()
        }
    }

    // Fetch stream URLs
    LaunchedEffect(movie.id, movie.detailPath, movie.directUrl, isSeries, selectedSeason, selectedEpisode, isDownloaded, currentActiveAudioTrackId) {
        val activeDub = availableAudioTracks.find { it.id == currentActiveAudioTrackId && it.isDub }
        val targetSubjectId = activeDub?.dubSubjectId?.takeIf { it.isNotBlank() } ?: movie.id
        val targetDetailPath = activeDub?.dubDetailPath ?: movie.detailPath
        val currentKey = "${targetSubjectId}_${targetDetailPath}_${selectedSeason}_${selectedEpisode}_${movie.directUrl}"
        if (currentKey == lastLoadedStreamKey && activeStreamUrl.isNotBlank()) {
            return@LaunchedEffect
        }
        lastLoadedStreamKey = currentKey
        hasTriggeredAutoPlayNext = false
        isFetchingStream = true
        playbackError = null
        activeStreamUrl = ""
        activeStreamHeaders = emptyMap()
        triedStreamUrls = emptySet()
        exoPlayer.stop()

        if (isDownloaded || (!movie.source.equals("lookr", ignoreCase = true) && movie.directUrl.isNotBlank())) {
            activeStreamHeaders = emptyMap()
            activeStreamUrl = movie.directUrl
            activeFormat = "MP4"
            val stream = MovieStream(
                id = "direct",
                resolution = "1080",
                format = "MP4",
                url = movie.directUrl
            )
            resolvedStreams = listOf(stream)
            onStreamResultFetched(
                StreamPlayResult(
                    streams = listOf(stream),
                    hasResource = true,
                    defaultStream = stream,
                    rawJson = "{ \"direct\": true }",
                    requestUrl = movie.directUrl
                )
            )
            onAvailableQualitiesChanged(listOf("1080p"))
            currentActiveVideoQuality = "1920 × 1080"
            tempSelectedVideoQuality = "1920 × 1080"
            isFetchingStream = false
        } else {
            val result = if (movie.source.equals("youtube", ignoreCase = true)) {
                com.example.data.api.YouTubeApiClient.fetchPlayStreams(
                    videoId = targetSubjectId.ifBlank { targetDetailPath }
                )
            } else if (movie.source.equals("lookr", ignoreCase = true)) {
                val lookrStreams = com.example.data.api.LookrApiClient.fetchStreams(
                    subjectId = targetSubjectId,
                    detailPath = targetDetailPath,
                    se = if (isSeries) selectedSeason else 0,
                    ep = if (isSeries) selectedEpisode else 0
                )
                com.example.data.model.StreamPlayResult(
                    streams = lookrStreams,
                    hasResource = lookrStreams.isNotEmpty(),
                    defaultStream = lookrStreams.firstOrNull { it.resolution.contains("720") } ?: lookrStreams.firstOrNull()
                )
            } else {
                MovieBoxApiClient.fetchPlayStreams(
                    context = context,
                    subjectId = targetSubjectId,
                    detailPath = targetDetailPath,
                    isShort = movie.isShort,
                    season = if (isSeries) selectedSeason else 0,
                    episode = if (isSeries) selectedEpisode else 0
                )
            }
            onStreamResultFetched(result)
            val validStreams = result.streams.filter { s ->
                s.url.isNotBlank() && (extractResolutionHeight(s.resolution).toIntOrNull() ?: 0) <= 1080
            }
            resolvedStreams = validStreams
            val qualities = if (validStreams.isNotEmpty()) {
                val sorted = validStreams.sortedByDescending { s ->
                    extractResolutionHeight(s.resolution).toIntOrNull() ?: 0
                }
                sorted.mapNotNull { s ->
                    val clean = extractResolutionHeight(s.resolution)
                    if (clean.isBlank()) null else when {
                        s.format.equals("DASH", ignoreCase = true) -> "${clean}p (DASH)"
                        s.format.equals("HLS", ignoreCase = true) -> "${clean}p (HLS)"
                        else -> "${clean}p"
                    }
                }.distinct()
            } else {
                emptyList()
            }
            onAvailableQualitiesChanged(qualities)

            // Default choose highest quality stream supported by this device's real hardware decoder!
            val sortedBySmoothness = validStreams.sortedWith(
                compareByDescending<MovieStream> {
                    extractResolutionHeight(it.resolution).toIntOrNull() ?: 0
                }.thenBy {
                    if (it.format.equals("MP4", ignoreCase = true)) 0 else 1
                }.thenBy {
                    VideoHardwareHelper.codecPriority(it.codecName)
                }
            )
            val highestStream = sortedBySmoothness.firstOrNull { s ->
                val h = extractResolutionHeight(s.resolution).toIntOrNull() ?: 0
                h <= 1080 || VideoHardwareHelper.isHardwareHeightSupported(h, s.codecName)
            } ?: sortedBySmoothness.firstOrNull() ?: result.defaultStream ?: validStreams.firstOrNull()

            val targetRes = if (selectedQuality.isNotBlank() &&
                !selectedQuality.equals("Auto", ignoreCase = true) &&
                !selectedQuality.equals("None", ignoreCase = true)
            ) {
                extractResolutionHeight(selectedQuality)
            } else {
                extractResolutionHeight(highestStream?.resolution ?: "1080")
            }

            val matchedStream = sortedBySmoothness.firstOrNull { s ->
                extractResolutionHeight(s.resolution) == targetRes
            } ?: highestStream

            if (matchedStream != null && matchedStream.url.isNotBlank()) {
                useYouTubeWebEmbed = false
                activeStreamHeaders = matchedStream.headers
                activeFormat = matchedStream.format
                activeStreamUrl = matchedStream.url
                applyTrackHeightCap(matchedStream.format, matchedStream.url, matchedStream.resolution)
                val matchedRes = extractResolutionHeight(matchedStream.resolution)
                val displayOpt = formatResolutionDisplay(matchedRes)
                currentActiveVideoQuality = displayOpt
                tempSelectedVideoQuality = displayOpt
                onQualitySelected(displayOpt)
            } else if (isYouTubeMovie) {
                // Direct InnerTube stream was bot-gated; use official YouTube IFrame Player in WebView!
                useYouTubeWebEmbed = true
                activeStreamHeaders = emptyMap()
                activeStreamUrl = ""
                activeFormat = "YT_EMBED"
                currentActiveVideoQuality = "1920 × 1080"
                tempSelectedVideoQuality = "1920 × 1080"
                isBuffering = true
            } else if (movie.source.equals("lookr", ignoreCase = true)) {
                useYouTubeWebEmbed = false
                activeStreamHeaders = emptyMap()
                activeStreamUrl = ""
                activeFormat = "MP4"
                isBuffering = false
                isPlaying = false
                playbackError = "Stream not available"
                exoPlayer.stop()
                exoPlayer.clearMediaItems()
            } else {
                useYouTubeWebEmbed = false
                activeStreamHeaders = emptyMap()
                activeStreamUrl = FALLBACK_STREAM
                activeFormat = "MP4"
            }
            isFetchingStream = false
        }
    }

    val effectiveMediaHeaders = remember(movie) {
        when {
            movie.source.equals("youtube", ignoreCase = true) -> {
                com.example.data.api.YouTubeApiClient.YOUTUBE_VIDEO_HEADERS
            }
            movie.source.equals("lookr", ignoreCase = true) -> {
                com.example.data.api.LookrApiClient.LOOKR_VIDEO_HEADERS
            }
            else -> {
                movie.customHeaders
            }
        }
    }

    var pendingSeekPos by remember(movie.id) {
        mutableLongStateOf(if (initialSeekMs > 0L) initialSeekMs else -1L)
    }
    var lastEpisodeMarker by remember(movie.id) {
        mutableStateOf("${selectedSeason}_${selectedEpisode}")
    }
    LaunchedEffect(selectedSeason, selectedEpisode) {
        val currentEpMarker = "${selectedSeason}_${selectedEpisode}"
        if (currentEpMarker != lastEpisodeMarker) {
            lastEpisodeMarker = currentEpMarker
            // When user or auto-play changes episode/season, always start new episode from 00:00
            pendingSeekPos = -1L
            currentPositionMs = 0L
            exoPlayer.stop()
            exoPlayer.clearMediaItems()
        }
    }
    var lastMediaKey by remember { mutableStateOf("") }
    val activeDubForMedia = availableAudioTracks.find { it.id == currentActiveAudioTrackId && it.isDub }
    val effectiveSubjForMedia = activeDubForMedia?.dubSubjectId?.takeIf { it.isNotBlank() } ?: movie.id
    val effectivePathForMedia = activeDubForMedia?.dubDetailPath ?: movie.detailPath
    val currentMediaKey = "${effectiveSubjForMedia}_${effectivePathForMedia}_${selectedSeason}_${selectedEpisode}"

    LaunchedEffect(currentMediaKey) {
        hasTriggeredAutoPlayNext = false
    }

    // Load active stream into ExoPlayer seamlessly
    LaunchedEffect(activeStreamUrl) {
        if (activeStreamUrl.isNotBlank()) {
            val isNewMedia = (currentMediaKey != lastMediaKey)
            lastMediaKey = currentMediaKey
            val currentPos = if (isNewMedia) 0L else exoPlayer.currentPosition
            try {
                val mediaSource = createMediaSource(
                    context,
                    activeStreamUrl,
                    activeFormat,
                    effectiveMediaHeaders + activeStreamHeaders
                )
                if (pendingSeekPos >= 0L) {
                    val targetSeek = pendingSeekPos
                    pendingSeekPos = -1L
                    exoPlayer.setMediaSource(mediaSource, targetSeek)
                    exoPlayer.prepare()
                    exoPlayer.seekTo(targetSeek)
                } else if (isNewMedia) {
                    exoPlayer.setMediaSource(mediaSource, /* resetPosition = */ true)
                    exoPlayer.prepare()
                    exoPlayer.seekTo(0L)
                    currentPositionMs = 0L
                } else if (currentPos > 0) {
                    exoPlayer.setMediaSource(mediaSource, currentPos)
                    exoPlayer.prepare()
                    exoPlayer.seekTo(currentPos)
                } else {
                    exoPlayer.setMediaSource(mediaSource, /* resetPosition = */ true)
                    exoPlayer.prepare()
                }
                exoPlayer.playWhenReady = true
                exoPlayer.play()
                isPlaying = true
                playbackError = null
            } catch (e: Exception) {
                playbackError = e.message
            }
        }
    }

    // Apply quality selection (None & Auto removed, switches strictly between stream resolutions)
    fun applyQualityChange(qualityOption: String) {
        if (qualityOption.equals("None", ignoreCase = true) || qualityOption.equals("Auto", ignoreCase = true)) {
            return
        }
        currentActiveVideoQuality = qualityOption
        onQualitySelected(qualityOption)

        val targetHeight = extractResolutionHeight(qualityOption)
        val stream = resolvedStreams.firstOrNull { s ->
            extractResolutionHeight(s.resolution) == targetHeight
        } ?: resolvedStreams.maxByOrNull { s ->
            extractResolutionHeight(s.resolution).toIntOrNull() ?: 0
        } ?: resolvedStreams.firstOrNull()

        if (stream != null && stream.url.isNotBlank()) {
            val isAdaptive = stream.format.equals("DASH", ignoreCase = true) ||
                stream.format.equals("HLS", ignoreCase = true) ||
                stream.url.contains(".mpd", ignoreCase = true) ||
                stream.url.contains(".m3u8", ignoreCase = true)
            applyTrackHeightCap(stream.format, stream.url, stream.resolution)
            if (isAdaptive && stream.url == activeStreamUrl && exoPlayer.mediaItemCount > 0) {
                return
            }
            val curPos = exoPlayer.currentPosition
            activeStreamHeaders = stream.headers
            activeFormat = stream.format
            activeStreamUrl = stream.url
            try {
                val mediaSource = createMediaSource(
                    context,
                    stream.url,
                    stream.format,
                    effectiveMediaHeaders + stream.headers
                )
                exoPlayer.setMediaSource(mediaSource)
                exoPlayer.prepare()
                if (curPos > 0) exoPlayer.seekTo(curPos)
                exoPlayer.play()
            } catch (_: Exception) {}
        }
    }

    // Centralized function for switching dub language stream and audio
    fun switchDubPlayback(selectedAudio: AudioTrackItem, preservePos: Boolean = true) {
        val prevActiveTrackId = if (lastActiveDubTrackId != "auto" && availableAudioTracks.any { it.id == lastActiveDubTrackId }) {
            lastActiveDubTrackId
        } else {
            currentActiveAudioTrackId
        }

        fun onNoDubAvailable() {
            Toast.makeText(context, "No dub language available", Toast.LENGTH_SHORT).show()
            noDubMessage = "No dub language available"
            currentActiveAudioTrackId = prevActiveTrackId
            lastActiveDubTrackId = prevActiveTrackId
        }

        val effectiveSubjId = selectedAudio.dubSubjectId.ifBlank {
            if (movie.id.isNotBlank()) movie.id else ""
        }
        if (effectiveSubjId.isBlank() && selectedAudio.dubDetailPath.isBlank()) {
            onNoDubAvailable()
            return
        }

        scope.launch {
            val curPos = if (preservePos) exoPlayer.currentPosition else 0L
            pendingSeekPos = curPos
            isFetchingStream = true
            try {
                val dubResultDeferred = async {
                    if (movie.source.equals("lookr", ignoreCase = true)) {
                        val lookrStreams = com.example.data.api.LookrApiClient.fetchStreams(
                            subjectId = effectiveSubjId,
                            detailPath = selectedAudio.dubDetailPath,
                            se = if (isSeries) selectedSeason else 0,
                            ep = if (isSeries) selectedEpisode else 0
                        )
                        com.example.data.model.StreamPlayResult(
                            streams = lookrStreams,
                            hasResource = lookrStreams.isNotEmpty(),
                            defaultStream = lookrStreams.firstOrNull { it.resolution.contains("720") } ?: lookrStreams.firstOrNull()
                        )
                    } else {
                        MovieBoxApiClient.fetchPlayStreams(
                            context = context,
                            subjectId = effectiveSubjId,
                            detailPath = selectedAudio.dubDetailPath,
                            isShort = movie.isShort,
                            season = if (isSeries) selectedSeason else 0,
                            episode = if (isSeries) selectedEpisode else 0
                        )
                    }
                }

                val dubDetailDeferred = async {
                    if (movie.source.equals("lookr", ignoreCase = true)) {
                        com.example.data.api.LookrApiClient.fetchSubjectDetail(
                            detailPath = selectedAudio.dubDetailPath,
                            subjectId = effectiveSubjId
                        )
                    } else {
                        MovieBoxApiClient.fetchSubjectDetail(
                            context = context,
                            detailPath = selectedAudio.dubDetailPath,
                            fallbackSubjectId = effectiveSubjId
                        )
                    }
                }

                val dubResult = dubResultDeferred.await()
                val dubDetail = dubDetailDeferred.await()

                if (dubDetail != null) {
                    internalDetailedInfo = dubDetail
                    if (dubDetail.dubs.isNotEmpty()) {
                        currentDubs = dubDetail.dubs
                        onDubsListUpdated?.invoke(dubDetail.dubs)
                    }
                    onSubjectDetailUpdated?.invoke(dubDetail)
                }

                val validStreams = dubResult.streams.filter { it.url.isNotBlank() }
                if (validStreams.isNotEmpty()) {
                    val targetHeight = extractResolutionHeight(currentActiveVideoQuality)
                    val matched = validStreams.firstOrNull { s ->
                        extractResolutionHeight(s.resolution) == targetHeight
                    } ?: validStreams.maxByOrNull { s ->
                        extractResolutionHeight(s.resolution).toIntOrNull() ?: 0
                    } ?: dubResult.defaultStream?.takeIf { it.url.isNotBlank() } ?: validStreams.firstOrNull()

                    if (matched != null && matched.url.isNotBlank()) {
                        resolvedStreams = validStreams
                        lastActiveDubTrackId = selectedAudio.id
                        currentActiveAudioTrackId = selectedAudio.id
                        lastLoadedStreamKey = "${effectiveSubjId}_${selectedAudio.dubDetailPath}_${selectedSeason}_${selectedEpisode}"
                        lastMediaKey = lastLoadedStreamKey
                        val matchedRes = extractResolutionHeight(matched.resolution)
                        val displayOpt = formatResolutionDisplay(matchedRes)
                        currentActiveVideoQuality = displayOpt
                        tempSelectedVideoQuality = displayOpt
                        onQualitySelected(displayOpt)
                        activeStreamHeaders = matched.headers
                        activeFormat = matched.format
                        activeStreamUrl = matched.url
                        applyTrackHeightCap(matched.format, matched.url, matched.resolution)
                        val ms = createMediaSource(
                            context,
                            matched.url,
                            matched.format,
                            effectiveMediaHeaders + matched.headers
                        )
                        exoPlayer.setMediaSource(ms)
                        exoPlayer.prepare()
                        if (curPos > 0) {
                            exoPlayer.seekTo(curPos)
                        }
                        exoPlayer.play()

                        val matchingDub = selectedAudio.dub ?: currentDubs.firstOrNull { d ->
                            (selectedAudio.lanCode.isNotBlank() && d.lanCode.equals(selectedAudio.lanCode, ignoreCase = true)) ||
                            (selectedAudio.dubDetailPath.isNotBlank() && d.detailPath == selectedAudio.dubDetailPath) ||
                            (selectedAudio.dubSubjectId.isNotBlank() && d.subjectId == selectedAudio.dubSubjectId)
                        } ?: dubDetail?.dubs?.firstOrNull { d ->
                            (selectedAudio.lanCode.isNotBlank() && d.lanCode.equals(selectedAudio.lanCode, ignoreCase = true)) ||
                            (selectedAudio.dubDetailPath.isNotBlank() && d.detailPath == selectedAudio.dubDetailPath) ||
                            (selectedAudio.dubSubjectId.isNotBlank() && d.subjectId == selectedAudio.dubSubjectId)
                        }
                        if (matchingDub != null) {
                            onDubSelected?.invoke(matchingDub)
                        }
                    } else {
                        onNoDubAvailable()
                    }
                } else {
                    onNoDubAvailable()
                }
            } catch (_: Exception) {
                onNoDubAvailable()
            } finally {
                isFetchingStream = false
            }
        }
    }

    // React to external dub change (e.g. user clicked dub language chip)
    LaunchedEffect(selectedDub) {
        if (selectedDub != null) {
            val matchingTrack = findTrackForDub(selectedDub, availableAudioTracks)
                ?: AudioTrackItem(
                    id = "dub_${selectedDub.subjectId.ifBlank { selectedDub.lanCode.ifBlank { selectedDub.lanName } }}_${selectedDub.lanCode}",
                    label = resolveDubLabel(selectedDub.lanName, selectedDub.lanCode, selectedDub.original),
                    isDub = true,
                    dubSubjectId = selectedDub.subjectId.ifBlank { if (selectedDub.original) movie.id else "" },
                    dubDetailPath = selectedDub.detailPath,
                    lanCode = selectedDub.lanCode,
                    isOriginal = selectedDub.original,
                    dub = selectedDub
                )
            if (matchingTrack.id != currentActiveAudioTrackId) {
                switchDubPlayback(matchingTrack, preservePos = true)
            }
        }
    }

    // Format display resolution options strictly from real API streams (NO fake fallbacks)
    // Highest quality is listed first (4320p -> 2160p -> 1440p -> 1080p -> 720p...)
    val videoResolutionOptions = remember(resolvedStreams) {
        val list = mutableListOf<String>()
        if (resolvedStreams.isNotEmpty()) {
            val sortedStreams = resolvedStreams
                .filter { s ->
                    s.url.isNotBlank() && (extractResolutionHeight(s.resolution).toIntOrNull() ?: 0) <= 1080
                }
                .sortedByDescending { s ->
                    extractResolutionHeight(s.resolution).toIntOrNull() ?: 0
                }
            sortedStreams.forEach { s ->
                val clean = extractResolutionHeight(s.resolution)
                if (clean.isNotBlank()) {
                    val display = formatResolutionDisplay(clean)
                    if (display.isNotBlank() && !list.contains(display)) {
                        list.add(display)
                    }
                }
            }
        }
        list
    }

    fun performProgressiveTapSeek(isRight: Boolean) {
        val dur = if (durationMs > 0) durationMs else exoPlayer.duration.coerceAtLeast(0L)
        val basePos = if (useYouTubeWebEmbed) currentPositionMs else exoPlayer.currentPosition
        val delta = if (isRight) 10_000L else -10_000L
        val targetPos = (basePos + delta).coerceIn(0L, if (dur > 0) dur else Long.MAX_VALUE)
        if (useYouTubeWebEmbed) ytWebSeekRequestMs = targetPos else exoPlayer.seekTo(targetPos)
        currentPositionMs = targetPos
        val prev = doubleTapFeedback
        val nextSeconds = if (prev != null && prev.isRight == isRight) prev.totalSeconds + 10 else 10
        doubleTapFeedback = PlayerDoubleTapFeedback(
            isRight = isRight,
            totalSeconds = nextSeconds,
            timestamp = System.currentTimeMillis()
        )
    }

    var activeSeekFeedbackAtPress by remember { mutableStateOf<PlayerDoubleTapFeedback?>(null) }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(if (isFullscreenActive || isTv) Color.Black else Color(0xFF194B5A))
            .pointerInput(isLocked, activePanel) {
                detectTapGestures(
                    onPress = {
                        activeSeekFeedbackAtPress = doubleTapFeedback
                        try {
                            tryAwaitRelease()
                        } finally {
                            if (isFastSpeed) {
                                isFastSpeed = false
                                if (!useYouTubeWebEmbed) {
                                    exoPlayer.setPlaybackSpeed(1.0f)
                                }
                            }
                        }
                    },
                    onLongPress = {
                        if (!isLocked && activePanel == LandscapePanel.NONE && !isTv) {
                            isFastSpeed = true
                            if (!useYouTubeWebEmbed) {
                                exoPlayer.setPlaybackSpeed(2.0f)
                            }
                        }
                    },
                    onTap = { offset ->
                        if (activePanel != LandscapePanel.NONE) {
                            activePanel = LandscapePanel.NONE
                            return@detectTapGestures
                        }
                        val active = doubleTapFeedback ?: activeSeekFeedbackAtPress
                        val isRight = offset.x >= size.width / 2f
                        if (!isLocked && active != null && active.isRight == isRight) {
                            performProgressiveTapSeek(isRight)
                        } else {
                            doubleTapFeedback = null
                            controlsVisible = !controlsVisible
                        }
                    },
                    onDoubleTap = { offset ->
                        if (!isLocked && activePanel == LandscapePanel.NONE) {
                            val xFrac = if (size.width > 0) offset.x / size.width.toFloat() else 0.5f
                            if (xFrac in 0.35f..0.65f) {
                                val nextPlaying: Boolean
                                if (useYouTubeWebEmbed) {
                                    nextPlaying = !isPlaying
                                    isPlaying = nextPlaying
                                } else {
                                    if (exoPlayer.isPlaying) {
                                        exoPlayer.pause()
                                        nextPlaying = false
                                    } else {
                                        exoPlayer.play()
                                        nextPlaying = true
                                    }
                                }
                                playPauseHudLabel = if (nextPlaying) "Playing" else "Paused"
                            } else {
                                performProgressiveTapSeek(offset.x >= size.width / 2f)
                            }
                        }
                    }
                )
            }
            .pointerInput(isLocked, isFullscreenActive, activePanel) {
                if (isLocked || activePanel != LandscapePanel.NONE) return@pointerInput
                detectDragGestures(
                    onDragStart = { offset ->
                        if (isFastSpeed) {
                            isFastSpeed = false
                            if (!useYouTubeWebEmbed) exoPlayer.setPlaybackSpeed(1.0f)
                        }
                        dragStartX = offset.x
                        dragAccumulatedDx = 0f
                        dragAccumulatedDy = 0f
                        dragInitialSeekMs = exoPlayer.currentPosition.coerceAtLeast(0L)
                        activeGesture = PlayerGestureType.NONE

                        val win = activity?.window
                        val lp = win?.attributes
                        dragInitialBrightness = if (lp != null && lp.screenBrightness >= 0f) {
                            lp.screenBrightness
                        } else {
                            try {
                                val sysB = android.provider.Settings.System.getInt(
                                    context.contentResolver,
                                    android.provider.Settings.System.SCREEN_BRIGHTNESS,
                                    128
                                )
                                (sysB / 255f).coerceIn(0.05f, 1f)
                            } catch (_: Exception) { 0.5f }
                        }
                        dragInitialVolumeIndex = audioManager?.getStreamVolume(AudioManager.STREAM_MUSIC) ?: 8
                    },
                    onDrag = { change, dragAmount ->
                        change.consume()
                        dragAccumulatedDx += dragAmount.x
                        dragAccumulatedDy += dragAmount.y

                        if (activeGesture == PlayerGestureType.NONE) {
                            val touchSlop = 16f
                            if (abs(dragAccumulatedDx) > touchSlop || abs(dragAccumulatedDy) > touchSlop) {
                                activeGesture = if (abs(dragAccumulatedDx) > abs(dragAccumulatedDy)) {
                                    PlayerGestureType.SWIPE_SEEK
                                } else if (!isFullscreenActive && !isTv) {
                                    PlayerGestureType.NONE
                                } else {
                                    val xFrac = if (size.width > 0) dragStartX / size.width.toFloat() else 0.5f
                                    when {
                                        xFrac < 0.36f -> PlayerGestureType.SWIPE_BRIGHTNESS
                                        xFrac > 0.64f -> PlayerGestureType.SWIPE_VOLUME
                                        else -> PlayerGestureType.NONE
                                    }
                                }
                            }
                        }

                        when (activeGesture) {
                            PlayerGestureType.SWIPE_SEEK -> {
                                val videoDuration = if (durationMs > 0) durationMs else exoPlayer.duration.coerceAtLeast(0L)
                                val seekSpanMs = if (videoDuration > 0) {
                                    maxOf(60_000L, minOf(videoDuration, 300_000L))
                                } else 90_000L
                                val deltaFraction = (dragAccumulatedDx / size.width.toFloat()).coerceIn(-1.5f, 1.5f)
                                val deltaMs = (deltaFraction * seekSpanMs).toLong()
                                val targetMs = (dragInitialSeekMs + deltaMs).coerceIn(0L, if (videoDuration > 0) videoDuration else Long.MAX_VALUE)
                                seekGestureState = PlayerSeekHudState(
                                    targetMs = targetMs,
                                    durationMs = videoDuration,
                                    deltaMs = deltaMs,
                                    isForward = deltaMs >= 0
                                )
                            }
                            PlayerGestureType.SWIPE_BRIGHTNESS -> {
                                val deltaFraction = -dragAccumulatedDy / (size.height * 0.7f)
                                val newBrightness = (dragInitialBrightness + deltaFraction).coerceIn(0.01f, 1.0f)
                                activity?.window?.let { win ->
                                    val attrs = win.attributes
                                    attrs.screenBrightness = newBrightness
                                    win.attributes = attrs
                                }
                                brightnessFraction = newBrightness
                                isBrightnessHudVisible = true
                            }
                            PlayerGestureType.SWIPE_VOLUME -> {
                                val maxVol = audioManager?.getStreamMaxVolume(AudioManager.STREAM_MUSIC) ?: 15
                                val deltaFraction = -dragAccumulatedDy / (size.height * 0.7f)
                                val targetVol = (dragInitialVolumeIndex + (deltaFraction * maxVol).toInt()).coerceIn(0, maxVol)
                                audioManager?.setStreamVolume(AudioManager.STREAM_MUSIC, targetVol, 0)
                                volumeFraction = targetVol.toFloat() / maxVol.toFloat()
                                isVolumeHudVisible = true
                            }
                            PlayerGestureType.NONE -> {}
                        }
                    },
                    onDragEnd = {
                        if (activeGesture == PlayerGestureType.SWIPE_SEEK) {
                            seekGestureState?.let { state ->
                                if (useYouTubeWebEmbed) ytWebSeekRequestMs = state.targetMs else exoPlayer.seekTo(state.targetMs)
                                currentPositionMs = state.targetMs
                            }
                        } else if (!isTv && !isFullscreenActive && dragAccumulatedDy < -34.dp.toPx() && abs(dragAccumulatedDy) > abs(dragAccumulatedDx)) {
                            enterFullscreen()
                        } else if (!isTv && isFullscreenActive && activeGesture == PlayerGestureType.NONE) {
                            val xFrac = if (size.width > 0) dragStartX / size.width.toFloat() else 0.5f
                            if (xFrac in 0.36f..0.64f && dragAccumulatedDy > 44.dp.toPx()) {
                                exitFullscreen()
                            }
                        }
                        activeGesture = PlayerGestureType.NONE
                    },
                    onDragCancel = {
                        activeGesture = PlayerGestureType.NONE
                    }
                )
            }
            .testTag("detail_exoplayer_container")
            .then(
                if (!controlsVisible && isTv) {
                    Modifier
                        .focusRequester(playerFocusRequester)
                        .focusable()
                } else if (!isTv) {
                    Modifier
                        .focusRequester(playerFocusRequester)
                        .focusable()
                } else {
                    Modifier
                }
            )
            .onKeyEvent { keyEvent ->
                if (keyEvent.type == KeyEventType.KeyDown) {
                    if (isTv) {
                        if (!controlsVisible) {
                            // CONTROLS ARE HIDDEN (Normal TV playback):
                            // Left/Right: Fast rewind / Fast forward 10s directly without showing controls
                            // OK / DPAD_CENTER / ENTER: Makes controls visible for navigation
                            // UP / DOWN: Also reveals controls
                            // BACK: Exits player
                            when (keyEvent.nativeKeyEvent.keyCode) {
                                KeyEvent.KEYCODE_DPAD_CENTER,
                                KeyEvent.KEYCODE_ENTER,
                                KeyEvent.KEYCODE_NUMPAD_ENTER,
                                KeyEvent.KEYCODE_DPAD_UP,
                                KeyEvent.KEYCODE_DPAD_DOWN -> {
                                    controlsVisible = true
                                    true
                                }
                                KeyEvent.KEYCODE_DPAD_LEFT,
                                KeyEvent.KEYCODE_MEDIA_REWIND,
                                KeyEvent.KEYCODE_MEDIA_PREVIOUS -> {
                                    val basePos = if (useYouTubeWebEmbed) currentPositionMs else exoPlayer.currentPosition
                                    val newPos = (basePos - 10000L).coerceAtLeast(0L)
                                    if (useYouTubeWebEmbed) ytWebSeekRequestMs = newPos else exoPlayer.seekTo(newPos)
                                    currentPositionMs = newPos
                                    true
                                }
                                KeyEvent.KEYCODE_DPAD_RIGHT,
                                KeyEvent.KEYCODE_MEDIA_FAST_FORWARD,
                                KeyEvent.KEYCODE_MEDIA_NEXT -> {
                                    val maxDur = if (durationMs > 0) durationMs else exoPlayer.duration
                                    val basePos = if (useYouTubeWebEmbed) currentPositionMs else exoPlayer.currentPosition
                                    val newPos = (basePos + 10000L).coerceAtMost(if (maxDur > 0) maxDur else Long.MAX_VALUE)
                                    if (useYouTubeWebEmbed) ytWebSeekRequestMs = newPos else exoPlayer.seekTo(newPos)
                                    currentPositionMs = newPos
                                    true
                                }
                                KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE,
                                KeyEvent.KEYCODE_MEDIA_PLAY,
                                KeyEvent.KEYCODE_MEDIA_PAUSE -> {
                                    if (useYouTubeWebEmbed) {
                                        isPlaying = !isPlaying
                                    } else {
                                        if (isPlaying) exoPlayer.pause() else exoPlayer.play()
                                    }
                                    true
                                }
                                KeyEvent.KEYCODE_BACK -> {
                                    onBackClick?.invoke()
                                    true
                                }
                                else -> false
                            }
                        } else {
                            // CONTROLS ARE VISIBLE ON TV:
                            // Return false for D-pad navigation so focus subsystem moves between control buttons and OK activates them
                            when (keyEvent.nativeKeyEvent.keyCode) {
                                KeyEvent.KEYCODE_BACK -> {
                                    controlsVisible = false
                                    true
                                }
                                KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE -> {
                                    if (isPlaying) exoPlayer.pause() else exoPlayer.play()
                                    true
                                }
                                else -> false
                            }
                        }
                    } else {
                        // MOBILE DEVICE KEY EVENTS (Keyboard, hardware buttons, emulator):
                        when (keyEvent.nativeKeyEvent.keyCode) {
                            KeyEvent.KEYCODE_BACK -> {
                                if (isLocked) {
                                    isLocked = false
                                    true
                                } else if (isFullscreenActive) {
                                    exitFullscreen()
                                    true
                                } else {
                                    onBackClick?.invoke()
                                    true
                                }
                            }
                            KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE -> {
                                if (isPlaying) exoPlayer.pause() else exoPlayer.play()
                                true
                            }
                            else -> false
                        }
                    }
                } else false
            }
    ) {
        if (useYouTubeWebEmbed) {
            YouTubeWebPlayerSurface(
                videoId = movie.id.ifBlank { movie.detailPath },
                isPlaying = isPlaying,
                isMuted = isMuted,
                seekRequestMs = ytWebSeekRequestMs,
                onReady = { durMs ->
                    isBuffering = false
                    isFetchingStream = false
                    if (durMs > 0L) durationMs = durMs
                },
                onProgress = { curMs, durMs ->
                    currentPositionMs = curMs
                    if (durMs > 0L) durationMs = durMs
                },
                onBufferingChanged = { buf ->
                    isBuffering = buf
                },
                onStatePlayingChanged = { playing ->
                    isPlaying = playing
                },
                onEnded = {
                    isPlaying = false
                },
                modifier = Modifier.fillMaxSize()
            )
        } else {
            val backdropImg = movie.backdropUrl.ifBlank { movie.coverUrl }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clipToBounds(),
                contentAlignment = Alignment.Center
            ) {
                if ((isBuffering || isFetchingStream) && backdropImg.isNotBlank() && !isDownloaded) {
                    AsyncImage(
                        model = backdropImg,
                        contentDescription = null,
                        contentScale = ContentScale.FillBounds,
                        alpha = if (isFullscreenActive) 0.45f else 1.0f,
                        modifier = Modifier.fillMaxSize()
                    )
                }

                val surfaceModifier = when (aspectMode) {
                    VideoAspectMode.RATIO_16_9 -> Modifier.aspectRatio(16f / 9f)
                    VideoAspectMode.RATIO_4_3 -> Modifier.aspectRatio(4f / 3f)
                    VideoAspectMode.ZOOM -> Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            scaleX = 1.24f
                            scaleY = 1.24f
                        }
                    else -> Modifier.fillMaxSize()
                }

                AndroidView(
                    factory = { ctx ->
                        PlayerView(ctx).apply {
                            player = exoPlayer
                            useController = false
                            keepScreenOn = true
                            setShutterBackgroundColor(android.graphics.Color.BLACK)
                            this.resizeMode = resizeMode
                            layoutParams = FrameLayout.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.MATCH_PARENT
                            )
                        }
                    },
                    update = { playerView ->
                        if (playerView.player != exoPlayer) {
                            playerView.player = exoPlayer
                        }
                        if (playerView.resizeMode != resizeMode) {
                            playerView.resizeMode = resizeMode
                        }
                    },
                    modifier = surfaceModifier
                )
            }
        }

        // Episode auto-play loading indicator
        val clay = ClayTheme.colors
        val clayCardBg = if (clay.isDark) clay.surfaceElevated else ClayPalette.PlayerLavender
        val clayFg = if (clay.isDark) clay.textPrimary else ClayPalette.PlayerPlum

        if (isFetchingStream && isSeries && (isTv || isFullscreenActive)) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.55f)),
                contentAlignment = Alignment.Center
            ) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = clayCardBg.copy(alpha = 0.96f),
                    shadowElevation = 10.dp
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 14.dp)
                    ) {
                        CircularProgressIndicator(
                            color = ClayPalette.CoralPinkDark,
                            strokeWidth = 3.dp,
                            modifier = Modifier.size(22.dp)
                        )
                        Text(
                            text = "Loading Episode $selectedEpisode...",
                            color = clayFg,
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        } else if ((isBuffering || isFetchingStream) && (!controlsVisible || !isTv)) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator(
                    color = ClayPalette.CoralPink,
                    strokeWidth = 3.2.dp,
                    modifier = Modifier.size(44.dp)
                )
            }
        } else if (playbackError != null && movie.source.equals("lookr", ignoreCase = true) && !isFetchingStream) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.65f)),
                contentAlignment = Alignment.Center
            ) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = clayCardBg.copy(alpha = 0.96f),
                    shadowElevation = 8.dp
                ) {
                    Text(
                        text = playbackError ?: "Stream not available",
                        color = clayFg,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 12.dp)
                    )
                }
            }
        }

        // Gesture feedback HUD (Double tap to seek, 2x speed, Swipe to seek/brightness/volume)
        PlayerGesturesOverlay(
            doubleTapFeedback = doubleTapFeedback,
            seekState = seekGestureState,
            isBrightnessHudVisible = isBrightnessHudVisible,
            brightnessFraction = brightnessFraction,
            isVolumeHudVisible = isVolumeHudVisible,
            volumeFraction = volumeFraction,
            isFastSpeed = isFastSpeed,
            playPauseHudLabel = playPauseHudLabel
        )

        // Lock screen floating button (when screen is locked)
        if (isLocked) {
            AnimatedVisibility(
                visible = controlsVisible,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(16.dp)
            ) {
                IconButton(
                    onClick = {
                        isLocked = false
                        controlsVisible = true
                    },
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.LockOpen,
                        contentDescription = "Unlock",
                        tint = ClayPalette.CoralPink,
                        modifier = Modifier.size(24.dp)
                    )
                }
            }
        }

        // Full Controls Overlay (When unlocked)
        if (!isLocked) {
            if (!isTv && !isFullscreenActive) {
                // MOBILE PORTRAIT MINI-PLAYER OVERLAY (Matches Flutter _buildPortraitDetailScaffold)
                // Clean center Prev / Play-Pause / Next only — NO top bar, NO bottom inner seekbar
                AnimatedVisibility(
                    visible = controlsVisible && !isFetchingStream,
                    enter = fadeIn(),
                    exit = fadeOut(),
                    modifier = Modifier.fillMaxSize()
                ) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        Row(
                            modifier = Modifier.align(Alignment.Center),
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (isSeries) {
                                IconButton(
                                    onClick = { if (hasPrevEpisode) onPlayPrev?.invoke() },
                                    enabled = hasPrevEpisode,
                                    modifier = Modifier
                                        .size(48.dp)
                                        .testTag("mini_player_prev_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.SkipPrevious,
                                        contentDescription = "Previous Episode",
                                        tint = if (hasPrevEpisode) Color.White else Color.White.copy(alpha = 0.45f),
                                        modifier = Modifier.size(34.dp)
                                    )
                                }
                            }
                            IconButton(
                                onClick = {
                                    if (useYouTubeWebEmbed) {
                                        isPlaying = !isPlaying
                                    } else if (exoPlayer.isPlaying) {
                                        exoPlayer.pause()
                                    } else {
                                        exoPlayer.play()
                                    }
                                },
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("mini_player_play_pause_button")
                            ) {
                                Icon(
                                    imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                                    contentDescription = if (isPlaying) "Pause" else "Play",
                                    tint = Color.White,
                                    modifier = Modifier.size(34.dp)
                                )
                            }
                            if (isSeries) {
                                IconButton(
                                    onClick = { if (!isLastEpisodeOfLastSeason) onPlayNext?.invoke() },
                                    enabled = !isLastEpisodeOfLastSeason,
                                    modifier = Modifier
                                        .size(48.dp)
                                        .testTag("mini_player_next_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.SkipNext,
                                        contentDescription = "Next Episode",
                                        tint = if (!isLastEpisodeOfLastSeason) Color.White else Color.White.copy(alpha = 0.45f),
                                        modifier = Modifier.size(34.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            } else {
                AnimatedVisibility(
                    visible = controlsVisible || activePanel != LandscapePanel.NONE,
                    enter = fadeIn(),
                    exit = fadeOut(),
                    modifier = Modifier.fillMaxSize()
                ) {
                    if (!isTv) {
                        // MOBILE FULLSCREEN OVERLAY (Matches Flutter _buildLandscapePlayerOverlay)
                        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                            val isPortraitFs = isVideoPortrait || maxWidth < maxHeight
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .then(
                                        if (isPortraitFs) Modifier.statusBarsPadding().navigationBarsPadding()
                                        else Modifier
                                    )
                            ) {
                                // Top Bar: Title + Subtitle on left; Episodes, Lock, Aspect, Settings, Exit Fullscreen on right
                                // Strictly NO Back button and NO Download button (matching Flutter)
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .align(Alignment.TopCenter)
                                        .padding(
                                            start = 16.dp,
                                            end = 8.dp,
                                            top = if (isPortraitFs) 8.dp else 12.dp
                                        ),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = movie.title,
                                            color = Color.White,
                                            fontSize = 16.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            style = TextStyle(
                                                fontFamily = NunitoFontFamily,
                                                shadow = Shadow(color = Color.Black.copy(alpha = 0.55f), blurRadius = 5f)
                                            )
                                        )
                                        Text(
                                            text = if (isSeries) {
                                                if (isDownloaded) "S$selectedSeason • Ep $selectedEpisode • Offline"
                                                else "S$selectedSeason • Ep $selectedEpisode"
                                            } else {
                                                if (isDownloaded) "Movie • Offline" else "Movie"
                                            },
                                            color = Color.White.copy(alpha = 0.85f),
                                            fontSize = 12.5.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1
                                        )
                                    }

                                    if (isSeries) {
                                        IconButton(
                                            onClick = {
                                                activePanel = if (activePanel == LandscapePanel.EPISODES) {
                                                    LandscapePanel.NONE
                                                } else {
                                                    LandscapePanel.EPISODES
                                                }
                                            },
                                            modifier = Modifier
                                                .size(48.dp)
                                                .testTag("fs_episodes_button")
                                        ) {
                                            Icon(
                                                imageVector = Icons.AutoMirrored.Filled.FormatListBulleted,
                                                contentDescription = "Episodes",
                                                tint = if (activePanel == LandscapePanel.EPISODES) ClayPalette.CoralPink else Color.White,
                                                modifier = Modifier.size(24.dp)
                                            )
                                        }
                                    }

                                    IconButton(
                                        onClick = {
                                            activePanel = LandscapePanel.NONE
                                            isLocked = true
                                            controlsVisible = true
                                        },
                                        modifier = Modifier
                                            .size(48.dp)
                                            .testTag("fs_lock_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.LockOpen,
                                            contentDescription = "Lock Controls",
                                            tint = Color.White,
                                            modifier = Modifier.size(22.dp)
                                        )
                                    }

                                    IconButton(
                                        onClick = {
                                            activePanel = if (activePanel == LandscapePanel.ASPECT) {
                                                LandscapePanel.NONE
                                            } else {
                                                LandscapePanel.ASPECT
                                            }
                                        },
                                        modifier = Modifier
                                            .size(48.dp)
                                            .testTag("fs_aspect_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.AspectRatio,
                                            contentDescription = "Aspect Ratio",
                                            tint = if (activePanel == LandscapePanel.ASPECT) ClayPalette.CoralPink else Color.White,
                                            modifier = Modifier.size(22.dp)
                                        )
                                    }

                                    if (!isDownloaded) {
                                        IconButton(
                                            onClick = {
                                                activePanel = if (activePanel == LandscapePanel.SETTINGS) {
                                                    LandscapePanel.NONE
                                                } else {
                                                    LandscapePanel.SETTINGS
                                                }
                                            },
                                            modifier = Modifier
                                                .size(48.dp)
                                                .testTag("fs_settings_button")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Settings,
                                                contentDescription = "Settings",
                                                tint = if (activePanel == LandscapePanel.SETTINGS) ClayPalette.CoralPink else Color.White,
                                                modifier = Modifier.size(22.dp)
                                            )
                                        }
                                    }

                                    IconButton(
                                        onClick = { exitFullscreen() },
                                        modifier = Modifier
                                            .size(48.dp)
                                            .testTag("fs_exit_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.FullscreenExit,
                                            contentDescription = "Exit Fullscreen",
                                            tint = Color.White,
                                            modifier = Modifier.size(24.dp)
                                        )
                                    }
                                }

                                // Center Uniform 36dp White Controls (hidden when a bottom panel is open)
                                if (!isFetchingStream && activePanel == LandscapePanel.NONE) {
                                    Row(
                                        modifier = Modifier.align(Alignment.Center),
                                        horizontalArrangement = Arrangement.spacedBy(24.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        if (isSeries) {
                                            IconButton(
                                                onClick = { if (hasPrevEpisode) onPlayPrev?.invoke() },
                                                enabled = hasPrevEpisode,
                                                modifier = Modifier.size(48.dp)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Default.SkipPrevious,
                                                    contentDescription = "Previous Episode",
                                                    tint = if (hasPrevEpisode) Color.White else Color.White.copy(alpha = 0.45f),
                                                    modifier = Modifier.size(36.dp)
                                                )
                                            }
                                        }
                                        IconButton(
                                            onClick = {
                                                if (useYouTubeWebEmbed) {
                                                    isPlaying = !isPlaying
                                                } else if (exoPlayer.isPlaying) {
                                                    exoPlayer.pause()
                                                } else {
                                                    exoPlayer.play()
                                                }
                                            },
                                            modifier = Modifier.size(52.dp)
                                        ) {
                                            Icon(
                                                imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                                                contentDescription = if (isPlaying) "Pause" else "Play",
                                                tint = Color.White,
                                                modifier = Modifier.size(36.dp)
                                            )
                                        }
                                        if (isSeries) {
                                            IconButton(
                                                onClick = { if (!isLastEpisodeOfLastSeason) onPlayNext?.invoke() },
                                                enabled = !isLastEpisodeOfLastSeason,
                                                modifier = Modifier
                                                    .size(48.dp)
                                                    .testTag("player_top_play_next_button")
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Default.SkipNext,
                                                    contentDescription = "Next Episode",
                                                    tint = if (!isLastEpisodeOfLastSeason) Color.White else Color.White.copy(alpha = 0.45f),
                                                    modifier = Modifier.size(36.dp)
                                                )
                                            }
                                        }
                                    }
                                }

                                // Bottom: Single-Row Progress Bar (when no panel is open)
                                if (activePanel == LandscapePanel.NONE) {
                                    var isUserSeeking by remember { mutableStateOf(false) }
                                    var seekTargetMs by remember { mutableLongStateOf(0L) }
                                    val displayPosMs = if (isUserSeeking) seekTargetMs else currentPositionMs

                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .align(Alignment.BottomCenter)
                                            .padding(horizontal = 16.dp, vertical = 12.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = formatTime(displayPosMs),
                                            color = Color.White,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold,
                                            style = TextStyle(
                                                fontFamily = NunitoFontFamily,
                                                shadow = Shadow(color = Color.Black.copy(alpha = 0.55f), blurRadius = 4f)
                                            )
                                        )
                                        ClayThinSeekBar(
                                            positionMs = displayPosMs,
                                            durationMs = durationMs,
                                            onSeek = { targetMs ->
                                                if (useYouTubeWebEmbed) {
                                                    ytWebSeekRequestMs = targetMs
                                                    currentPositionMs = targetMs
                                                } else {
                                                    exoPlayer.seekTo(targetMs)
                                                }
                                            },
                                            onSeekingChange = { seeking, targetMs ->
                                                isUserSeeking = seeking
                                                if (seeking) seekTargetMs = targetMs
                                            },
                                            modifier = Modifier
                                                .weight(1f)
                                                .padding(horizontal = 10.dp)
                                        )
                                        Text(
                                            text = formatTime(durationMs),
                                            color = Color.White,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold,
                                            style = TextStyle(
                                                fontFamily = NunitoFontFamily,
                                                shadow = Shadow(color = Color.Black.copy(alpha = 0.55f), blurRadius = 4f)
                                            )
                                        )
                                    }
                                }

                                // Bottom Inline Clay Panels (Settings, Aspect Ratio, Episodes)
                                if (activePanel != LandscapePanel.NONE) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .clickable(
                                                interactionSource = remember { MutableInteractionSource() },
                                                indication = null
                                            ) {
                                                activePanel = LandscapePanel.NONE
                                            }
                                    ) {
                                        Box(modifier = Modifier.align(Alignment.BottomCenter)) {
                                            when (activePanel) {
                                                LandscapePanel.SETTINGS -> {
                                                    val qualityStreams = remember(resolvedStreams) {
                                                        resolvedStreams
                                                            .filter { it.url.isNotBlank() && extractResolutionHeight(it.resolution).isNotBlank() }
                                                            .sortedWith(
                                                                compareByDescending<MovieStream> {
                                                                    extractResolutionHeight(it.resolution).toIntOrNull() ?: 0
                                                                }.thenBy {
                                                                    if (it.format.equals("MP4", ignoreCase = true)) 0 else 1
                                                                }
                                                            )
                                                            .distinctBy { extractResolutionHeight(it.resolution) }
                                                    }
                                                    val qualityLabels = remember(qualityStreams, videoResolutionOptions) {
                                                        if (qualityStreams.isNotEmpty()) {
                                                            qualityStreams.map { "${extractResolutionHeight(it.resolution)}p" }
                                                        } else {
                                                            videoResolutionOptions.mapNotNull {
                                                                val h = extractResolutionHeight(it)
                                                                if (h.isNotBlank()) "${h}p" else null
                                                            }
                                                        }
                                                    }
                                                    val activeDigits = extractResolutionHeight(currentActiveVideoQuality)
                                                    val selQIdx = qualityStreams.indexOfFirst {
                                                        extractResolutionHeight(it.resolution) == activeDigits
                                                    }.takeIf { it >= 0 } ?: 0
                                                    val dubLabels = remember(availableAudioTracks) {
                                                        availableAudioTracks.map { it.label }
                                                    }
                                                    val selDubIdx = availableAudioTracks.indexOfFirst {
                                                        it.id == currentActiveAudioTrackId
                                                    }.coerceAtLeast(0)

                                                    ClayLandscapeSettingsPanel(
                                                        qualityLabels = qualityLabels,
                                                        selectedQualityIndex = selQIdx,
                                                        onSelectQualityIndex = { idx ->
                                                            if (idx in qualityStreams.indices) {
                                                                val chosen = qualityStreams[idx]
                                                                val h = extractResolutionHeight(chosen.resolution)
                                                                if (h.isNotBlank()) {
                                                                    applyQualityChange(formatResolutionDisplay(h))
                                                                }
                                                            }
                                                            activePanel = LandscapePanel.NONE
                                                        },
                                                        dubLabels = dubLabels,
                                                        selectedDubIndex = selDubIdx,
                                                        onSelectDubIndex = { idx ->
                                                            activePanel = LandscapePanel.NONE
                                                            val selectedAudio = availableAudioTracks.getOrNull(idx)
                                                            if (selectedAudio != null) {
                                                                if (selectedAudio.isDub) {
                                                                    switchDubPlayback(selectedAudio, preservePos = true)
                                                                } else if (selectedAudio.groupIndex >= 0) {
                                                                    try {
                                                                        val trackGroup = exoPlayer.currentTracks.groups[selectedAudio.groupIndex]
                                                                        exoPlayer.trackSelectionParameters = exoPlayer.trackSelectionParameters
                                                                            .buildUpon()
                                                                            .setOverrideForType(
                                                                                androidx.media3.common.TrackSelectionOverride(
                                                                                    trackGroup.mediaTrackGroup,
                                                                                    listOf(selectedAudio.trackIndex)
                                                                                )
                                                                            )
                                                                            .build()
                                                                        lastActiveDubTrackId = selectedAudio.id
                                                                        currentActiveAudioTrackId = selectedAudio.id
                                                                    } catch (_: Exception) {
                                                                        Toast.makeText(context, "Cannot select track", Toast.LENGTH_SHORT).show()
                                                                    }
                                                                } else {
                                                                    Toast.makeText(context, "No dub language available", Toast.LENGTH_SHORT).show()
                                                                }
                                                            }
                                                        }
                                                    )
                                                }

                                                LandscapePanel.ASPECT -> {
                                                    ClayLandscapeAspectPanel(
                                                        activeMode = aspectMode,
                                                        onSelectMode = { mode ->
                                                            aspectMode = mode
                                                            activePanel = LandscapePanel.NONE
                                                        }
                                                    )
                                                }

                                                LandscapePanel.EPISODES -> {
                                                    val panelBg = if (clay.isDark) clay.surfaceElevated else ClayPalette.PlayerLavender
                                                    val seasonsList = remember(resolvedSeasons, seasonsInfo, internalDetailedInfo) {
                                                        val sInfo = seasonsInfo.ifEmpty { internalDetailedInfo?.seasons.orEmpty() }
                                                        resolvedSeasons.map { sNum ->
                                                            sInfo.find { it.seasonNumber == sNum }
                                                                ?: SeasonInfo(seasonNumber = sNum, maxEp = 0)
                                                        }
                                                    }
                                                    val epNums = remember(resolvedSeasonEpisodesMap, selectedSeason) {
                                                        resolvedSeasonEpisodesMap[selectedSeason] ?: emptyList()
                                                    }
                                                    Box(
                                                        modifier = Modifier
                                                            .fillMaxWidth()
                                                            .padding(start = 12.dp, end = 12.dp, bottom = 10.dp)
                                                            .clip(RoundedCornerShape(10.dp))
                                                            .background(panelBg)
                                                            .clickable(enabled = false) {}
                                                            .padding(horizontal = 14.dp, vertical = 12.dp)
                                                    ) {
                                                        ClayEpisodesPickerContent(
                                                            seasons = seasonsList,
                                                            selectedSeason = selectedSeason,
                                                            onSelectSeason = { se ->
                                                                if (onSeasonEpisodeSelected != null) {
                                                                    val firstEp = resolvedSeasonEpisodesMap[se]?.firstOrNull() ?: 1
                                                                    onSeasonEpisodeSelected(se, firstEp)
                                                                }
                                                            },
                                                            episodeNumbers = epNums,
                                                            selectedEpisode = selectedEpisode,
                                                            onSelectEpisode = { ep ->
                                                                activePanel = LandscapePanel.NONE
                                                                onSeasonEpisodeSelected?.invoke(selectedSeason, ep)
                                                            },
                                                            crossAxisCount = if (isPortraitFs) 5 else 25,
                                                            pageSize = if (isPortraitFs) 25 else 50
                                                        )
                                                    }
                                                }

                                                LandscapePanel.NONE -> {}
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    } else {
                        // ANDROID TV CONTROLS OVERLAY (Preserved intact for D-pad focus & navigation)
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(Color.Transparent)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .align(Alignment.TopCenter)
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    modifier = Modifier.weight(1f),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    IconButton(
                                        onClick = {
                                            if (isFullscreenActive) {
                                                exitFullscreen()
                                            } else {
                                                onBackClick?.invoke()
                                            }
                                        },
                                        modifier = Modifier
                                            .size(36.dp)
                                            .tvControlFocusable()
                                            .testTag("player_back_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                            contentDescription = "Back",
                                            tint = Color.White,
                                            modifier = Modifier.size(24.dp)
                                        )
                                    }
                                    Spacer(Modifier.width(8.dp))
                                    Column(modifier = Modifier.weight(1f, fill = false)) {
                                        Text(
                                            text = movie.title,
                                            color = Color.White,
                                            fontSize = 15.sp,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1
                                        )
                                        if (isSeries && isFullscreenActive) {
                                            Text(
                                                text = "Season $selectedSeason • Episode $selectedEpisode",
                                                color = Color(0xFFA1A1AA),
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.Normal,
                                                maxLines = 1
                                            )
                                        }
                                    }
                                }

                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    val isStoryTv = movie.isStoryTvServer || movie.source.equals("storytv", ignoreCase = true)
                                    if (!isStoryTv && !isDownloaded) {
                                        IconButton(
                                            onClick = {
                                                if (!isTv && onOpenDownloadPicker != null) {
                                                    if (isFullscreenActive) {
                                                        exitFullscreen()
                                                    }
                                                    activity?.let { showSystemUI(it) }
                                                    val seasonsList = if (!isSeries) {
                                                        emptyList()
                                                    } else {
                                                        resolvedSeasons.map { sNum ->
                                                            seasonsInfo.find { it.seasonNumber == sNum }
                                                                ?: internalDetailedInfo?.seasons?.find { it.seasonNumber == sNum }
                                                                ?: SeasonInfo(
                                                                    seasonNumber = sNum,
                                                                    maxEp = resolvedSeasonEpisodesMap[sNum]?.maxOrNull() ?: 1,
                                                                    episodeNumbers = resolvedSeasonEpisodesMap[sNum].orEmpty()
                                                                )
                                                        }
                                                    }
                                                    val epNums = resolvedSeasonEpisodesMap[selectedSeason].orEmpty()
                                                    val activeDub = availableAudioTracks.firstOrNull { it.id == currentActiveAudioTrackId }?.dub ?: selectedDub
                                                    onOpenDownloadPicker(
                                                        movie,
                                                        seasonsList,
                                                        epNums,
                                                        selectedSeason,
                                                        activeDub
                                                    )
                                                } else {
                                                    showDownloadDialog = true
                                                }
                                            },
                                            modifier = Modifier
                                                .size(36.dp)
                                                .tvControlFocusable()
                                                .testTag("player_download_button")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Download,
                                                contentDescription = "Download Video",
                                                tint = Color.White,
                                                modifier = Modifier.size(24.dp)
                                            )
                                        }
                                    }
                                    if (isSeries && isFullscreenActive) {
                                        Spacer(Modifier.width(4.dp))
                                        IconButton(
                                            onClick = { onPlayNext?.invoke() },
                                            enabled = !isLastEpisodeOfLastSeason,
                                            modifier = Modifier
                                                .size(36.dp)
                                                .tvControlFocusable()
                                                .testTag("player_top_play_next_button")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.SkipNext,
                                                contentDescription = "Play Next Episode",
                                                tint = if (!isLastEpisodeOfLastSeason) Color.White else Color.White.copy(alpha = 0.4f),
                                                modifier = Modifier.size(26.dp)
                                            )
                                        }
                                    }
                                    Spacer(Modifier.width(4.dp))
                                    IconButton(
                                        onClick = {
                                            isMuted = !isMuted
                                            exoPlayer.volume = if (isMuted) 0f else 1f
                                        },
                                        modifier = Modifier
                                            .size(36.dp)
                                            .tvControlFocusable()
                                    ) {
                                        Icon(
                                            imageVector = if (isMuted) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp,
                                            contentDescription = if (isMuted) "Unmute" else "Mute",
                                            tint = Color.White,
                                            modifier = Modifier.size(24.dp)
                                        )
                                    }
                                    Spacer(Modifier.width(4.dp))
                                    IconButton(
                                        onClick = { isLocked = true },
                                        modifier = Modifier
                                            .size(36.dp)
                                            .tvControlFocusable()
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.LockOpen,
                                            contentDescription = "Lock Controls",
                                            tint = Color.White,
                                            modifier = Modifier.size(24.dp)
                                        )
                                    }
                                }
                            }

                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .align(Alignment.BottomCenter)
                                    .padding(bottom = 10.dp)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 6.dp),
                                    horizontalArrangement = Arrangement.SpaceEvenly,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    TvPlayerControlButton(
                                        icon = Icons.Default.AspectRatio,
                                        contentDescription = "Aspect Ratio",
                                        onClick = {
                                            aspectMode = when (aspectMode) {
                                                VideoAspectMode.FIT -> VideoAspectMode.STRETCH
                                                VideoAspectMode.STRETCH -> VideoAspectMode.FILL
                                                else -> VideoAspectMode.FIT
                                            }
                                        }
                                    )
                                    TvPlayerControlButton(
                                        icon = Icons.Default.PictureInPictureAlt,
                                        contentDescription = "Picture in Picture",
                                        onClick = { enterPipMode(context) }
                                    )
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier.size(64.dp)
                                    ) {
                                        if (isBuffering || isFetchingStream) {
                                            CircularProgressIndicator(
                                                color = Color.White,
                                                strokeWidth = 3.dp,
                                                modifier = Modifier.size(62.dp)
                                            )
                                        }
                                        TvPlayerControlButton(
                                            icon = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                                            contentDescription = if (isPlaying) "Pause" else "Play",
                                            isPrimary = true,
                                            size = 54.dp,
                                            iconSize = 32.dp,
                                            focusRequester = playControlFocusRequester,
                                            onClick = {
                                                if (useYouTubeWebEmbed) {
                                                    isPlaying = !isPlaying
                                                } else if (exoPlayer.isPlaying) {
                                                    exoPlayer.pause()
                                                } else {
                                                    exoPlayer.play()
                                                }
                                            }
                                        )
                                    }
                                    TvPlayerControlButton(
                                        icon = Icons.Default.Settings,
                                        contentDescription = "Settings",
                                        onClick = {
                                            tempSelectedVideoQuality = currentActiveVideoQuality
                                            tempSelectedAudioTrackId = currentActiveAudioTrackId
                                            settingsActiveTab = "VIDEO"
                                            showSettingsDialog = true
                                        }
                                    )
                                }

                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    var isUserSeeking by remember { mutableStateOf(false) }
                                    var seekTargetMs by remember { mutableLongStateOf(0L) }
                                    val displayPosMs = if (isUserSeeking) seekTargetMs else currentPositionMs

                                    Text(
                                        text = formatTime(displayPosMs),
                                        color = Color.White,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Normal
                                    )
                                    NormalPlayerSeekBar(
                                        currentPositionMs = currentPositionMs,
                                        durationMs = durationMs,
                                        onSeekTo = { targetMs ->
                                            if (useYouTubeWebEmbed) {
                                                ytWebSeekRequestMs = targetMs
                                                currentPositionMs = targetMs
                                            } else {
                                                exoPlayer.seekTo(targetMs)
                                            }
                                        },
                                        onSeekingChange = { seeking, targetMs ->
                                            isUserSeeking = seeking
                                            if (seeking) seekTargetMs = targetMs
                                        },
                                        modifier = Modifier
                                            .weight(1f)
                                            .padding(horizontal = 10.dp)
                                    )
                                    Text(
                                        text = formatTime(durationMs),
                                        color = Color.White,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Normal
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // "No dub language available" Notification Banner (Clay styled)
            AnimatedVisibility(
                visible = noDubMessage != null,
                enter = fadeIn() + slideInVertically { -it },
                exit = fadeOut() + slideOutVertically { -it },
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = if (isFullscreenActive) 56.dp else 16.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = clayCardBg.copy(alpha = 0.96f),
                    border = BorderStroke(1.dp, ClayPalette.CoralPinkDark),
                    shadowElevation = 8.dp
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Info,
                            contentDescription = null,
                            tint = ClayPalette.CoralPinkDark,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = noDubMessage ?: "",
                            color = clayFg,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }

        // SETTINGS MODAL DIALOG (TV devices only; mobile uses inline ClayLandscapeSettingsPanel)
        if (showSettingsDialog && isTv) {
            VideoAudioSettingsDialog(
                show = showSettingsDialog,
                onDismissRequest = { showSettingsDialog = false },
                videoResolutionOptions = videoResolutionOptions,
                currentVideoQuality = currentActiveVideoQuality,
                onVideoQualitySelected = { q ->
                    applyQualityChange(q)
                },
                availableAudioTracks = availableAudioTracks.map {
                    PlayerAudioTrack(
                        id = it.id,
                        label = it.label,
                        groupIndex = it.groupIndex,
                        trackIndex = it.trackIndex,
                        isDub = it.isDub,
                        dubSubjectId = it.dubSubjectId,
                        dubDetailPath = it.dubDetailPath,
                        lanCode = it.lanCode,
                        isOriginal = it.isOriginal,
                        dub = it.dub
                    )
                },
                currentAudioTrackId = currentActiveAudioTrackId,
                onAudioTrackSelected = { selectedAudio ->
                    if (selectedAudio.isDub) {
                        val trackItem = availableAudioTracks.firstOrNull { it.id == selectedAudio.id }
                            ?: AudioTrackItem(
                                id = selectedAudio.id,
                                label = selectedAudio.label,
                                isDub = true,
                                dubSubjectId = selectedAudio.dubSubjectId,
                                dubDetailPath = selectedAudio.dubDetailPath,
                                lanCode = selectedAudio.lanCode,
                                isOriginal = selectedAudio.isOriginal,
                                dub = selectedAudio.dub
                            )
                        switchDubPlayback(trackItem, preservePos = true)
                    } else if (selectedAudio.groupIndex >= 0) {
                        try {
                            val trackGroup = exoPlayer.currentTracks.groups[selectedAudio.groupIndex]
                            exoPlayer.trackSelectionParameters = exoPlayer.trackSelectionParameters
                                .buildUpon()
                                .setOverrideForType(
                                    androidx.media3.common.TrackSelectionOverride(
                                        trackGroup.mediaTrackGroup,
                                        listOf(selectedAudio.trackIndex)
                                    )
                                )
                                .build()
                            lastActiveDubTrackId = selectedAudio.id
                            currentActiveAudioTrackId = selectedAudio.id
                        } catch (_: Exception) {
                            Toast.makeText(context, "Cannot select track", Toast.LENGTH_SHORT).show()
                        }
                    } else {
                        Toast.makeText(context, "No dub language available", Toast.LENGTH_SHORT).show()
                    }
                }
            )
        }

        // DOWNLOAD QUALITY CHOOSE MODAL DIALOG
        if (showDownloadDialog) {
            val activeDub = availableAudioTracks.firstOrNull { it.id == currentActiveAudioTrackId }
            val effectiveMovie = if (activeDub != null && activeDub.isDub && activeDub.dubSubjectId.isNotBlank()) {
                movie.copy(
                    id = activeDub.dubSubjectId,
                    detailPath = activeDub.dubDetailPath.ifBlank { movie.detailPath }
                )
            } else {
                movie
            }

            DownloadQualityDialog(
                show = showDownloadDialog,
                movieTitle = movie.title,
                currentDubLabel = activeDub?.label ?: "",
                availableStreams = resolvedStreams,
                isSeriesOrShorts = isSeries,
                availableSeasons = resolvedSeasons,
                seasonEpisodesMap = resolvedSeasonEpisodesMap,
                currentSeason = if (isSeries) selectedSeason else 1,
                currentEpisode = if (isSeries) selectedEpisode else 1,
                onDismissRequest = { showDownloadDialog = false },
                onDownloadConfirmed = { quality, url ->
                    val finalUrl = url.ifBlank { activeStreamUrl }
                    val downloadManager = MovieDownloadManager.getInstance(context)
                    downloadManager.startDownload(
                        movie = effectiveMovie,
                        quality = quality,
                        downloadUrl = finalUrl,
                        dubLabel = activeDub?.label ?: "",
                        seasonNumber = if (isSeries) selectedSeason else 0,
                        episodeNumber = if (isSeries) selectedEpisode else 0,
                        isSeries = isSeries
                    )
                    val epSuffix = if (isSeries && (selectedSeason > 0 || selectedEpisode > 0)) {
                        " (S${selectedSeason.toString().padStart(2, '0')} E${selectedEpisode.toString().padStart(2, '0')})"
                    } else ""
                    Toast.makeText(
                        context,
                        "Download started: ${movie.title}$epSuffix ($quality)",
                        Toast.LENGTH_SHORT
                    ).show()
                },
                onBatchDownloadConfirmed = { quality, url, selectedEps ->
                    val downloadManager = MovieDownloadManager.getInstance(context)
                    selectedEps.forEach { (sNum, epNum) ->
                        val finalUrl = if (sNum == selectedSeason && epNum == selectedEpisode) {
                            url.ifBlank { activeStreamUrl }
                        } else ""
                        downloadManager.startDownload(
                            movie = effectiveMovie,
                            quality = quality,
                            downloadUrl = finalUrl,
                            dubLabel = activeDub?.label ?: "",
                            seasonNumber = sNum,
                            episodeNumber = epNum,
                            isSeries = true
                        )
                    }
                    val msg = if (selectedEps.size > 1) {
                        "Downloading ${selectedEps.size} episodes ($quality)"
                    } else {
                        val first = selectedEps.firstOrNull() ?: Pair(selectedSeason, selectedEpisode)
                        "Download started: ${movie.title} S${first.first.toString().padStart(2, '0')}E${first.second.toString().padStart(2, '0')} ($quality)"
                    }
                    Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                }
            )
        }
    }
}

private fun enterPipMode(context: Context) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        val activity = context.findActivity() ?: return
        try {
            val params = PictureInPictureParams.Builder()
                .setAspectRatio(Rational(16, 9))
                .build()
            activity.enterPictureInPictureMode(params)
        } catch (_: Exception) {
            try {
                activity.enterPictureInPictureMode()
            } catch (_: Exception) {}
        }
    }
}
