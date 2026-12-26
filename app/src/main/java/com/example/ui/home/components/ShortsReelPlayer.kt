package com.example.ui.home.components

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.ActivityInfo
import android.os.Build
import android.view.View
import android.view.WindowInsets
import android.view.WindowInsetsController
import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.FormatListBulleted
import androidx.compose.material.icons.filled.AspectRatio
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.Download
import androidx.compose.foundation.focusable
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.testTag
import android.view.KeyEvent
import androidx.compose.ui.layout.ContentScale
import coil.compose.AsyncImage
import com.example.data.api.VskitShortsApiClient
import com.example.data.api.LookrApiClient
import com.example.data.model.VskitEpisodeItem
import android.widget.Toast
import android.util.Log
import androidx.compose.runtime.mutableStateListOf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import android.net.Uri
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
import androidx.media3.extractor.DefaultExtractorsFactory
import androidx.media3.extractor.mp4.Mp4Extractor
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.text.TextStyle
import com.example.data.api.MovieBoxApiClient
import com.example.data.download.MovieDownloadManager
import com.example.data.model.MovieItem
import com.example.data.model.MovieStream
import com.example.data.model.SubjectDetailResult
import com.example.ui.theme.ClayPalette
import com.example.ui.theme.ClayTheme
import com.example.ui.theme.NunitoFontFamily
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private const val FALLBACK_SHORT_STREAM =
    "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/ForBiggerBlazes.mp4"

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

private fun formatShortTime(millis: Long): String {
    if (millis <= 0L) return "00:00"
    val totalSeconds = (millis / 1000).toInt()
    val seconds = totalSeconds % 60
    val minutes = (totalSeconds / 60) % 60
    return String.format("%02d:%02d", minutes, seconds)
}

@OptIn(UnstableApi::class)
private fun buildShortMediaSource(
    context: Context,
    streamUrl: String,
    format: String,
    customHeaders: Map<String, String> = emptyMap()
): MediaSource {
    val isLocal = streamUrl.startsWith("/") || streamUrl.startsWith("file:")
    val uri = if (streamUrl.startsWith("/")) Uri.fromFile(java.io.File(streamUrl)) else Uri.parse(streamUrl)

    val isStoryTv = streamUrl.contains("storytv.asia", ignoreCase = true)
    val isKukuTv = streamUrl.contains("kukurlx.ixadrama.in", ignoreCase = true) ||
        customHeaders["User-Agent"]?.contains("kukufm", ignoreCase = true) == true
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
    } else if (isKukuTv) {
        com.example.data.api.KukuTvApiClient.STREAM_HEADERS
    } else if (isStoryTv) {
        mapOf(
            "User-Agent" to "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/152.0.0.0 Safari/537.36",
            "Accept" to "*/*"
        )
    } else {
        mapOf(
            "Referer" to "https://movieboxph.org/",
            "Origin" to "https://movieboxph.org",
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
        ?: if (isHakunayCdn) "okhttp/4.12.0" else "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/152.0.0.0 Safari/537.36"

    val httpDataSourceFactory = DefaultHttpDataSource.Factory()
        .setUserAgent(userAgent)
        .setDefaultRequestProperties(requestHeaders)
        .setAllowCrossProtocolRedirects(true)
        .setConnectTimeoutMs(15_000)
        .setReadTimeoutMs(20_000)

    val dataSourceFactory = DefaultDataSource.Factory(context, httpDataSourceFactory)
    val mediaItem = MediaItem.fromUri(uri)
    val upper = format.uppercase()
    return when {
        !isLocal && (upper.contains("M3U8") || upper.contains("HLS") || streamUrl.contains(".m3u8")) -> {
            HlsMediaSource.Factory(dataSourceFactory)
                .setAllowChunklessPreparation(true)
                .createMediaSource(mediaItem)
        }
        !isLocal && (upper.contains("MPD") || upper.contains("DASH") || streamUrl.contains(".mpd")) -> {
            DashMediaSource.Factory(dataSourceFactory)
                .createMediaSource(mediaItem)
        }
        else -> {
            val extractorsFactory = DefaultExtractorsFactory()
                .setMp4ExtractorFlags(Mp4Extractor.FLAG_WORKAROUND_IGNORE_EDIT_LISTS)
            ProgressiveMediaSource.Factory(dataSourceFactory, extractorsFactory)
                .createMediaSource(mediaItem)
        }
    }
}

private val LANGUAGE_MAP = mapOf(
    "en" to "English",
    "eng" to "English",
    "hi" to "Hindi",
    "hin" to "Hindi",
    "es" to "Spanish",
    "spa" to "Spanish",
    "fr" to "French",
    "fra" to "French",
    "fre" to "French",
    "de" to "German",
    "deu" to "German",
    "ger" to "German",
    "it" to "Italian",
    "ita" to "Italian",
    "pt" to "Portuguese",
    "por" to "Portuguese",
    "ru" to "Russian",
    "rus" to "Russian",
    "ja" to "Japanese",
    "jpn" to "Japanese",
    "ko" to "Korean",
    "kor" to "Korean",
    "zh" to "Chinese",
    "chi" to "Chinese",
    "zho" to "Chinese",
    "cmn" to "Mandarin",
    "yue" to "Cantonese",
    "ta" to "Tamil",
    "tam" to "Tamil",
    "te" to "Telugu",
    "tel" to "Telugu",
    "th" to "Thai",
    "tha" to "Thai",
    "vi" to "Vietnamese",
    "vie" to "Vietnamese",
    "id" to "Indonesian",
    "ind" to "Indonesian",
    "tr" to "Turkish",
    "tur" to "Turkish",
    "ar" to "Arabic",
    "ara" to "Arabic",
    "fil" to "Filipino",
    "tl" to "Tagalog"
)

private fun resolveDubLabel(lanName: String, lanCode: String, isOriginal: Boolean): String {
    val cleanName = lanName.trim()
    val cleanCode = lanCode.trim().lowercase()
    val mapped = LANGUAGE_MAP[cleanCode] ?: LANGUAGE_MAP[cleanName.lowercase()]
    val base = when {
        cleanName.isNotBlank() && cleanName.length > 2 -> cleanName
        mapped != null -> mapped
        cleanCode.isNotBlank() -> cleanCode.uppercase()
        else -> "Original"
    }
    return if (isOriginal) {
        if (base.contains("Original", ignoreCase = true)) base else "$base (Original)"
    } else {
        if (base.contains("Dub", ignoreCase = true)) base else "$base Dub"
    }
}

private fun formatResolutionDisplay(cleanRes: String): String {
    val clean = cleanRes.trim().replace("x", "×").replace("X", "×")
    if (clean.contains("×")) {
        return clean
    }
    val num = clean.filter { it.isDigit() }
    return when (num) {
        "2160" -> "3840 × 2160"
        "1440" -> "2560 × 1440"
        "1080" -> "1920 × 1080"
        "720" -> "1280 × 720"
        "480" -> "854 × 480"
        "360" -> "640 × 360"
        else -> if (num.isNotBlank()) "${num}p" else cleanRes
    }
}

private fun extractResolutionHeight(resText: String): String {
    val clean = resText.trim().replace("x", "×").replace("X", "×")
    if (clean.contains("×")) {
        val parts = clean.split("×").mapNotNull { it.trim().filter { c -> c.isDigit() }.toIntOrNull() }
        val shortSide = parts.minOrNull() ?: 0
        return shortSide.toString()
    }
    return clean.filter { it.isDigit() }
}

private fun getSavedQualityPreference(context: Context): String {
    return try {
        val sp = context.getSharedPreferences("player_settings_pref", Context.MODE_PRIVATE)
        sp.getString("saved_video_quality", "1920 × 1080") ?: "1920 × 1080"
    } catch (_: Exception) {
        "1920 × 1080"
    }
}

private fun saveQualityPreference(context: Context, quality: String) {
    try {
        val sp = context.getSharedPreferences("player_settings_pref", Context.MODE_PRIVATE)
        sp.edit().putString("saved_video_quality", quality).apply()
    } catch (_: Exception) {}
}

data class CachedShortStream(
    val streamUrl: String,
    val format: String,
    val streams: List<MovieStream>,
    val qualities: List<String>,
    val selectedQuality: String,
    val headers: Map<String, String> = emptyMap()
)

data class ReelEpisodeItem(
    val id: String,
    val movie: MovieItem,
    val season: Int,
    val episode: Int,
    val episodeFormatted: String,
    val title: String,
    val subtitle: String,
    val description: String,
    val directStreamUrl: String = "",
    val directStreams: List<MovieStream> = emptyList(),
    val defaultResolution: String = ""
)

/**
 * Dedicated Fullscreen Shorts Reel Player:
 * - Fullscreen stays strictly in portrait (no landscape)
 * - Vertical reel layout with manual swipe up/down to change episodes/shorts
 * - Auto-plays next episode with smooth reel scroll animation when current episode ends
 * - Setting button (gear icon) visible on top bar and side action bar
 * - Opens Quality & Audio Settings modal dialog (scrollable, accessible OK/Cancel)
 * - Sleek normal seekbar for seeking
 * - Top back/close button to return to detail view
 */
@OptIn(UnstableApi::class)
@Composable
fun ShortsReelPlayer(
    movie: MovieItem,
    episodes: List<String> = emptyList(),
    currentEpisode: String = "01",
    selectedSeason: Int = 1,
    playlist: List<MovieItem> = emptyList(),
    initialIndex: Int = -1,
    downloadedEpisodes: List<com.example.data.download.DownloadItem> = emptyList(),
    onOpenDownloadPicker: ((MovieItem, List<com.example.data.model.SeasonInfo>, List<Int>, Int, com.example.data.model.DubLanguage?) -> Unit)? = null,
    onClose: () -> Unit,
    onEpisodeChanged: (String) -> Unit = {},
    onMovieChanged: (MovieItem) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val isTv = remember { com.example.util.DeviceUtils.isAndroidTv(context) }
    val activity = remember { context.findActivity() }
    val scope = rememberCoroutineScope()

    // Fetch Subject Detail or Vskit Episodes for movie
    var detailedInfo by remember(movie.id, movie.detailPath) {
        mutableStateOf<SubjectDetailResult?>(null)
    }
    var vskitEpisodes by remember(movie.id) {
        mutableStateOf<List<VskitEpisodeItem>>(emptyList())
    }
    var storyTvEpisodes by remember(movie.id) {
        mutableStateOf<List<com.example.data.api.StoryTvEpisodeItem>>(emptyList())
    }
    var freeReelsEpisodes by remember(movie.id) {
        mutableStateOf<List<com.example.data.model.FreeReelsEpisodeItem>>(emptyList())
    }
    var kukuTvEpisodes by remember(movie.id) {
        mutableStateOf<List<com.example.data.api.KukuTvEpisodeItem>>(emptyList())
    }
    var kukuTvTotalEpisodes by remember(movie.id) {
        mutableStateOf(movie.totalEpisodes)
    }
    var currentDubs by remember(movie.id, detailedInfo) {
        mutableStateOf(detailedInfo?.dubs?.ifEmpty { null } ?: movie.dubs)
    }
    var activePlayingStreamUrl by remember { mutableStateOf("") }
    val isInitialYouTube = remember(movie.source) { movie.source.equals("youtube", ignoreCase = true) }
    var useYouTubeWebEmbed by remember(movie.id) { mutableStateOf(isInitialYouTube) }
    var ytShortSeekRequestMs by remember { mutableLongStateOf(-1L) }

    LaunchedEffect(movie.id, movie.detailPath, movie.isVskitServer, movie.isStoryTvServer, movie.isFreeReelsServer, movie.isKukuTvServer, movie.source) {
        val isFreeReels = movie.isFreeReelsServer || movie.source.equals("freereels", ignoreCase = true)
        val isStoryTv = movie.isStoryTvServer || movie.source.equals("storytv", ignoreCase = true)
        val isKukuTv = movie.isKukuTvServer || movie.source.equals("kukutv", ignoreCase = true)
        val isVskit = movie.isVskitServer || movie.source.equals("vskit", ignoreCase = true) ||
            movie.uploadBy.equals("ShortsTV", ignoreCase = true) || movie.customHeaders.containsKey("X-Site-Domain")
        val subjectId = movie.id.ifBlank { movie.detailPath }

        if (isKukuTv) {
            val kukuSlug = com.example.data.api.KukuTvApiClient.cleanShowSlug(
                movie.detailPath.ifBlank { subjectId }
            )
            launch(Dispatchers.IO) {
                try {
                    val detailRes = com.example.data.api.KukuTvApiClient.fetchShowDetail(kukuSlug)
                    if (detailRes != null) {
                        withContext(Dispatchers.Main) {
                            detailedInfo = detailRes
                            val detailEps = detailRes.seasons.firstOrNull()?.maxEp ?: 0
                            if (detailEps > kukuTvTotalEpisodes) {
                                kukuTvTotalEpisodes = detailEps
                            }
                        }
                    }
                } catch (_: Exception) {}
            }
            launch(Dispatchers.IO) {
                try {
                    val res = com.example.data.api.KukuTvApiClient.fetchEpisodes(kukuSlug, maxInitialPages = 3)
                    val targetEp = currentEpisode.toIntOrNull() ?: 1
                    val targetPage = ((targetEp - 1).coerceAtLeast(0) / 10) + 1
                    val extraPageEps = if (targetPage > 3) {
                        com.example.data.api.KukuTvApiClient.fetchEpisodesPage(kukuSlug, targetPage).episodes
                    } else {
                        emptyList()
                    }
                    val combined = (res.episodes + extraPageEps).distinctBy { it.index }.sortedBy { it.index }
                    withContext(Dispatchers.Main) {
                        if (res.totalEpisodes > 0) {
                            kukuTvTotalEpisodes = maxOf(kukuTvTotalEpisodes, res.totalEpisodes)
                        }
                        if (combined.isNotEmpty()) {
                            kukuTvEpisodes = combined
                        }
                    }
                } catch (e: Exception) {
                    android.util.Log.e("ShortsReelPlayer", "Error loading KukuTV episodes", e)
                }
            }
        } else if (isFreeReels) {
            launch(Dispatchers.IO) {
                try {
                    val eps = com.example.data.api.FreeReelsApiClient.fetchEpisodes(subjectId)
                    if (eps.isNotEmpty()) {
                        withContext(Dispatchers.Main) {
                            freeReelsEpisodes = eps
                        }
                    }
                } catch (e: Exception) {
                    android.util.Log.e("ShortsReelPlayer", "Error loading FreeReels episodes", e)
                }
            }
        } else if (isStoryTv) {
            val cleanSubjId = subjectId.filter { it.isDigit() }.ifBlank { subjectId }
            launch(Dispatchers.IO) {
                try {
                    val (count, list) = com.example.data.api.StoryTvApiClient.fetchEpisodeList(cleanSubjId)
                    val total = if (count > 0) count else list.size.coerceAtLeast(movie.totalEpisodes).coerceAtLeast(1)
                    if (list.isNotEmpty()) {
                        withContext(Dispatchers.Main) {
                            storyTvEpisodes = list.map { ep ->
                                if (ep.index == 1 && movie.directUrl.isNotBlank()) {
                                    ep.copy(url = movie.directUrl)
                                } else ep
                            }
                        }
                    }
                    val targetEp = currentEpisode.toIntOrNull() ?: 1
                    val initialCursor = (targetEp - 1).coerceAtLeast(0)
                    val initialMeta = com.example.data.api.StoryTvApiClient.fetchEpisodeMetadata(cleanSubjId, cursor = initialCursor)
                    if (initialMeta.isNotEmpty()) {
                        withContext(Dispatchers.Main) {
                            val current = storyTvEpisodes
                            val baseList = if (current.isNotEmpty()) current else initialMeta
                            storyTvEpisodes = baseList.map { ep ->
                                val meta = initialMeta.find { it.index == ep.index }
                                if (meta != null && meta.url.isNotBlank()) {
                                    ep.copy(url = meta.url, thumb = meta.thumb)
                                } else ep
                            }
                        }
                    }

                    // Fetch current episode batch and next batch
                    val nextCursor = initialCursor + 5
                    if (nextCursor < total) {
                        val nextBatch = com.example.data.api.StoryTvApiClient.fetchEpisodeMetadata(cleanSubjId, cursor = nextCursor)
                        if (nextBatch.isNotEmpty()) {
                            withContext(Dispatchers.Main) {
                                val current = storyTvEpisodes
                                storyTvEpisodes = current.map { ep ->
                                    val meta = nextBatch.find { it.index == ep.index }
                                    if (meta != null && meta.url.isNotBlank() && ep.url.isBlank()) {
                                        ep.copy(url = meta.url, thumb = meta.thumb)
                                    } else ep
                                }
                            }
                        }
                    }
                } catch (e: Exception) {
                    android.util.Log.e("ShortsReelPlayer", "Error loading Story TV episodes", e)
                }
            }
        } else if (isVskit) {
            launch(Dispatchers.IO) {
                try {
                    val eps = VskitShortsApiClient.fetchShortsEpisodes(subjectId)
                    if (eps.isNotEmpty()) {
                        withContext(Dispatchers.Main) {
                            vskitEpisodes = eps
                        }
                    }
                } catch (e: Exception) {
                    android.util.Log.e("ShortsReelPlayer", "Error loading Vskit episodes", e)
                }
            }
        } else if (movie.source.equals("youtube", ignoreCase = true)) {
            val res = com.example.data.api.YouTubeApiClient.fetchVideoDetail(
                videoId = subjectId
            )
            if (res != null) {
                detailedInfo = res
            }
        } else if (movie.source.equals("lookr", ignoreCase = true)) {
            val res = LookrApiClient.fetchSubjectDetail(
                detailPath = movie.detailPath,
                subjectId = movie.id
            )
            if (res != null) {
                detailedInfo = res
                if (res.dubs.isNotEmpty()) {
                    currentDubs = res.dubs
                }
            }
        } else if (movie.id.isNotBlank() || movie.detailPath.isNotBlank()) {
            val res = MovieBoxApiClient.fetchSubjectDetail(
                context = context,
                detailPath = movie.detailPath,
                fallbackSubjectId = movie.id
            )
            if (res != null) {
                detailedInfo = res
                if (res.dubs.isNotEmpty()) {
                    currentDubs = res.dubs
                }
            }
        }
    }

    // Resolve episodes of this short drama:
    val targetEpNumber = remember(currentEpisode, initialIndex) {
        val fromStr = currentEpisode.toIntOrNull() ?: 0
        if (fromStr > 0) fromStr else if (initialIndex >= 0) initialIndex + 1 else 1
    }

    val resolvedEpisodes = remember(episodes, detailedInfo, vskitEpisodes, storyTvEpisodes, freeReelsEpisodes, kukuTvEpisodes, kukuTvTotalEpisodes, movie.corner, movie.totalEpisodes, targetEpNumber, downloadedEpisodes) {
        if (downloadedEpisodes.isNotEmpty()) {
            downloadedEpisodes
                .map { it.episodeNumber.coerceAtLeast(1) }
                .distinct()
                .sorted()
                .map { String.format("%02d", it) }
        } else if (movie.isKukuTvServer || movie.source.equals("kukutv", ignoreCase = true)) {
            val maxFromList = kukuTvEpisodes.maxOfOrNull { it.index } ?: 0
            val count = maxOf(kukuTvTotalEpisodes, movie.totalEpisodes, maxFromList, targetEpNumber, 1)
            (1..count).map { String.format("%02d", it) }
        } else if (freeReelsEpisodes.isNotEmpty()) {
            freeReelsEpisodes.map { String.format("%02d", it.index) }
        } else if (storyTvEpisodes.isNotEmpty()) {
            storyTvEpisodes.map { String.format("%02d", it.index) }
        } else if (vskitEpisodes.isNotEmpty()) {
            vskitEpisodes.map { String.format("%02d", it.ep) }
        } else if (episodes.size > 1 || (episodes.size == 1 && (episodes.first().toIntOrNull() ?: 0) > 1)) {
            episodes
        } else {
            val seasonMatch = detailedInfo?.seasons?.find { it.seasonNumber == selectedSeason }
                ?: detailedInfo?.seasons?.firstOrNull()
            val explicitEps = seasonMatch?.episodeNumbers?.filter { it > 0 }?.distinct()?.sorted().orEmpty()
            if (explicitEps.isNotEmpty()) {
                explicitEps.map { String.format("%02d", it) }
            } else {
                val fromDetail = seasonMatch?.maxEp
                    ?: detailedInfo?.seasons?.maxOfOrNull { it.maxEp }
                    ?: detailedInfo?.seasons?.firstOrNull()?.maxEp
                if (fromDetail != null && fromDetail > 1) {
                    val maxEp = maxOf(fromDetail, targetEpNumber)
                    (1..maxEp).map { String.format("%02d", it) }
                } else if (movie.totalEpisodes > 1) {
                    val maxEp = maxOf(movie.totalEpisodes, targetEpNumber)
                    (1..maxEp).map { String.format("%02d", it) }
                } else {
                    val cornerEp = Regex("""(\d+)\s*(?:EP|ep|Episodes|Ep)""").find(movie.corner)?.groupValues?.get(1)?.toIntOrNull()
                        ?: Regex("""(\d+)""").find(movie.corner)?.groupValues?.get(1)?.toIntOrNull()
                        ?: Regex("""(\d+)""").find(detailedInfo?.corner ?: "")?.groupValues?.get(1)?.toIntOrNull()
                    if (cornerEp != null && cornerEp in 2..500) {
                        val epCount = maxOf(cornerEp, targetEpNumber)
                        (1..epCount).map { String.format("%02d", it) }
                    } else if (targetEpNumber > 0) {
                        listOf(String.format("%02d", targetEpNumber))
                    } else {
                        listOf("01")
                    }
                }
            }
        }
    }

    val isYouTubeShorts = remember(movie, playlist) {
        movie.source.equals("youtube", ignoreCase = true)
    }

    val youtubePlaylistItems = remember(movie, playlist) {
        val shortsFromPlaylist = playlist.filter { it.source.equals("youtube", ignoreCase = true) }
        if (shortsFromPlaylist.isNotEmpty()) {
            if (shortsFromPlaylist.any { it.id == movie.id }) {
                shortsFromPlaylist
            } else {
                listOf(movie) + shortsFromPlaylist
            }
        } else {
            listOf(movie)
        }
    }

    // Build the reel episode items:
    // Each reel page is an EPISODE of this short drama (or a YouTube Short in the playlist)!
    val reelItems = remember(movie, detailedInfo, isYouTubeShorts, youtubePlaylistItems, resolvedEpisodes, vskitEpisodes, storyTvEpisodes, freeReelsEpisodes, kukuTvEpisodes, selectedSeason) {
        if (isYouTubeShorts) {
            youtubePlaylistItems.mapIndexed { index, ytItem ->
                val epNum = index + 1
                ReelEpisodeItem(
                    id = "yt_short_${ytItem.id}_$index",
                    movie = ytItem,
                    season = 1,
                    episode = epNum,
                    episodeFormatted = String.format("%02d", epNum),
                    title = ytItem.title,
                    subtitle = ytItem.uploadBy.ifBlank { "YouTube Shorts" },
                    description = ytItem.description,
                    directStreamUrl = ytItem.directUrl,
                    directStreams = emptyList(),
                    defaultResolution = "1080"
                )
            }
        } else {
            resolvedEpisodes.mapIndexed { index, epStr ->
                val epNum = epStr.toIntOrNull() ?: (index + 1)
                val vskitItem = vskitEpisodes.find { it.ep == epNum }
                val storyTvItem = storyTvEpisodes.find { it.index == epNum }
                val freeReelsItem = freeReelsEpisodes.find { it.index == epNum }
                val kukuTvItem = kukuTvEpisodes.find { it.index == epNum }
                val isStory = movie.isStoryTvServer || movie.source.equals("storytv", ignoreCase = true)
                val isFreeReels = movie.isFreeReelsServer || movie.source.equals("freereels", ignoreCase = true)
                val isKukuTv = movie.isKukuTvServer || movie.source.equals("kukutv", ignoreCase = true)
                val directStream = if (isKukuTv) {
                    kukuTvItem?.hlsUrl?.ifBlank { null } ?: if (epNum == 1) movie.directUrl else ""
                } else if (isFreeReels) {
                    freeReelsItem?.playableUrl?.ifBlank { null } ?: if (epNum == 1) movie.directUrl else ""
                } else if (isStory) {
                    storyTvItem?.url?.ifBlank { null } ?: if (epNum == 1) movie.directUrl else ""
                } else {
                    vskitItem?.videoUrl ?: ""
                }
                val sub = kukuTvItem?.title?.ifBlank { null }
                    ?: freeReelsItem?.name?.ifBlank { null }
                    ?: storyTvItem?.title?.ifBlank { "Episode $epNum" }
                    ?: "Episode $epNum"
                ReelEpisodeItem(
                    id = "${movie.id}_s${selectedSeason}_ep_${epNum}",
                    movie = movie,
                    season = if (selectedSeason > 0) selectedSeason else 1,
                    episode = epNum,
                    episodeFormatted = epStr,
                    title = movie.title.ifBlank { detailedInfo?.title.orEmpty() },
                    subtitle = sub,
                    description = detailedInfo?.description?.ifBlank { movie.description } ?: movie.description,
                    directStreamUrl = directStream,
                    directStreams = vskitItem?.streams ?: emptyList(),
                    defaultResolution = vskitItem?.resolution ?: "720"
                )
            }
        }
    }

    val safeList = remember(reelItems) {
        if (reelItems.isEmpty()) {
            listOf(
                ReelEpisodeItem(
                    id = "empty",
                    movie = movie,
                    season = 1,
                    episode = 1,
                    episodeFormatted = "01",
                    title = movie.title.ifBlank { "Short Video" },
                    subtitle = "Episode 1",
                    description = ""
                )
            )
        } else reelItems
    }

    val computedInitialIndex = remember(safeList, isYouTubeShorts, movie.id, targetEpNumber, initialIndex) {
        if (isYouTubeShorts) {
            val byMovieId = safeList.indexOfFirst { it.movie.id == movie.id }
            if (byMovieId >= 0) byMovieId else 0
        } else {
            val byEp = safeList.indexOfFirst { it.episode == targetEpNumber }
            if (byEp >= 0) {
                byEp
            } else if (initialIndex in safeList.indices && initialIndex > 0) {
                initialIndex
            } else {
                (targetEpNumber - 1).coerceIn(0, (safeList.size - 1).coerceAtLeast(0))
            }
        }
    }

    val pagerState = rememberPagerState(
        initialPage = computedInitialIndex,
        pageCount = { safeList.size }
    )

    var hasLockedInitialEpisode by remember(movie.id, targetEpNumber) { mutableStateOf(false) }
    LaunchedEffect(safeList, targetEpNumber) {
        if (!hasLockedInitialEpisode && targetEpNumber > 1 && safeList.isNotEmpty()) {
            val targetIdx = safeList.indexOfFirst { it.episode == targetEpNumber }
            if (targetIdx >= 0 && pagerState.currentPage != targetIdx) {
                pagerState.scrollToPage(targetIdx)
            }
            if (freeReelsEpisodes.isNotEmpty() || storyTvEpisodes.isNotEmpty() || vskitEpisodes.isNotEmpty() || detailedInfo != null) {
                hasLockedInitialEpisode = true
            }
        }
    }

    // Enforce Orientation and Hide System UI while in Shorts Fullscreen
    // CRITICAL: On TV keep in Landscape (16:9). On Mobile keep in Portrait (9:16) and restore Portrait on exit!
    val isTvDevice = remember { com.example.util.DeviceUtils.isAndroidTv(context) }

    DisposableEffect(isTvDevice) {
        activity?.runOnUiThread {
            try {
                if (isTvDevice) {
                    activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                } else {
                    activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                }
            } catch (_: Exception) {}
            hideSystemUI(activity)
        }
        onDispose {
            activity?.runOnUiThread {
                try {
                    if (isTvDevice) {
                        activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                    } else {
                        activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                    }
                } catch (_: Exception) {}
                showSystemUI(activity)
            }
        }
    }

    // Single ExoPlayer instance for optimal resource usage
    val exoPlayer = remember {
        val renderersFactory = DefaultRenderersFactory(context).apply {
            setEnableDecoderFallback(true)
            forceEnableMediaCodecAsynchronousQueueing()
            setAllowedVideoJoiningTimeMs(5_000L)
            setExtensionRendererMode(DefaultRenderersFactory.EXTENSION_RENDERER_MODE_OFF)
            setMediaCodecSelector(VideoHardwareHelper.buildHardwareFirstCodecSelector())
        }
        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(
                12_000, // minBufferMs
                35_000, // maxBufferMs
                800,    // bufferForPlaybackMs (fast start for vertical reels)
                1_800   // bufferForPlaybackAfterRebufferMs
            )
            .setTargetBufferBytes(64 * 1024 * 1024)
            .setBackBuffer(5_000, true)
            .setPrioritizeTimeOverSizeThresholds(false)
            .build()
        ExoPlayer.Builder(context, renderersFactory)
            .setLoadControl(loadControl)
            .setVideoChangeFrameRateStrategy(C.VIDEO_CHANGE_FRAME_RATE_STRATEGY_ONLY_IF_SEAMLESS)
            .build()
            .apply {
                playWhenReady = true
                repeatMode = Player.REPEAT_MODE_OFF
            }
    }

    var isPlaying by remember { mutableStateOf(true) }
    var isBuffering by remember { mutableStateOf(true) }
    var isFetchingStream by remember { mutableStateOf(false) }
    var streamUnavailableError by remember { mutableStateOf<String?>(null) }
    var isMuted by remember { mutableStateOf(false) }
    var isLocked by remember { mutableStateOf(false) }
    var showChooseEpisodeModal by remember { mutableStateOf(false) }
    var showAspectSheet by remember { mutableStateOf(false) }
    var showDownloadDialog by remember { mutableStateOf(false) }
    val streamCache = remember { mutableMapOf<String, CachedShortStream>() }
    var userManualQualityOverride by remember { mutableStateOf<String?>(null) }
    var aspectMode by remember { mutableStateOf(VideoAspectMode.FIT) }
    val resizeMode = if (isTvDevice) {
        AspectRatioFrameLayout.RESIZE_MODE_FIT
    } else {
        when (aspectMode) {
            VideoAspectMode.FIT -> AspectRatioFrameLayout.RESIZE_MODE_FIT
            VideoAspectMode.FILL, VideoAspectMode.ZOOM -> AspectRatioFrameLayout.RESIZE_MODE_ZOOM
            VideoAspectMode.STRETCH, VideoAspectMode.RATIO_16_9, VideoAspectMode.RATIO_4_3 -> AspectRatioFrameLayout.RESIZE_MODE_FILL
        }
    }
    var currentPositionMs by remember { mutableLongStateOf(0L) }
    var durationMs by remember { mutableLongStateOf(0L) }
    var isSeeking by remember { mutableStateOf(false) }
    var showPlayPauseIndicator by remember { mutableStateOf(false) }

    val playerFocusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        try {
            playerFocusRequester.requestFocus()
        } catch (_: Exception) {}
    }

    // Safe exit ensuring TV screen orientation is maintained in landscape and mobile in portrait
    fun handleClose() {
        if (isTvDevice) {
            try {
                activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            } catch (_: Exception) {}
        } else {
            try {
                activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
            } catch (_: Exception) {}
        }
        onClose()
    }

    // Settings Modal State (Quality & Audio selection)
    var showSettingsDialog by remember { mutableStateOf(false) }
    var selectedQuality by remember { mutableStateOf("") }
    var availableVideoQualities by remember { mutableStateOf<List<String>>(emptyList()) }
    var currentEpisodeStreams by remember { mutableStateOf<List<MovieStream>>(emptyList()) }
    val internalAudioTracks = remember { mutableStateListOf<PlayerAudioTrack>() }

    // Intercept back button
    BackHandler {
        when {
            showChooseEpisodeModal -> showChooseEpisodeModal = false
            showAspectSheet -> showAspectSheet = false
            showDownloadDialog -> showDownloadDialog = false
            showSettingsDialog -> showSettingsDialog = false
            isLocked -> isLocked = false
            else -> handleClose()
        }
    }

    val availableAudioTracks = remember(currentDubs, internalAudioTracks) {
        val list = mutableListOf<PlayerAudioTrack>()
        if (currentDubs.isNotEmpty()) {
            for (dub in currentDubs) {
                val label = resolveDubLabel(dub.lanName, dub.lanCode, dub.original)
                val safeSubjId = dub.subjectId.ifBlank { dub.lanCode.ifBlank { dub.lanName } }
                val effectiveSubjId = dub.subjectId.ifBlank {
                    if (dub.original) movie.id else ""
                }
                list.add(
                    PlayerAudioTrack(
                        id = "dub_${safeSubjId}_${dub.lanCode}",
                        label = label,
                        isDub = true,
                        dubSubjectId = effectiveSubjId,
                        dubDetailPath = dub.detailPath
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
            val defaultLabel = if (movie.corner.isNotBlank() && (movie.corner.contains("Dub", ignoreCase = true) || movie.corner.contains("Eng", ignoreCase = true) || movie.corner.contains("Hin", ignoreCase = true))) {
                "${movie.corner} (Original)"
            } else {
                "Original Audio"
            }
            list.add(PlayerAudioTrack(id = "auto", label = defaultLabel))
        }
        list
    }
    var currentAudioTrackId by remember { mutableStateOf("auto") }

    // Auto-hide controls state for Shorts Player (blocked on TV devices)
    var areControlsVisible by remember { mutableStateOf(!isTv) }

    // Toggle Play/Pause helper
    fun togglePlayPause() {
        if (useYouTubeWebEmbed) {
            isPlaying = !isPlaying
            showPlayPauseIndicator = true
            if (!isPlaying && !isTv) areControlsVisible = true
            return
        }
        if (exoPlayer.isPlaying) {
            exoPlayer.pause()
            isPlaying = false
            showPlayPauseIndicator = true
            if (!isTv) areControlsVisible = true
        } else {
            if (exoPlayer.playbackState == Player.STATE_ENDED) {
                exoPlayer.seekTo(0)
            }
            exoPlayer.play()
            isPlaying = true
            showPlayPauseIndicator = true
        }
    }

    // Auto-dismiss play/pause flash indicator
    LaunchedEffect(showPlayPauseIndicator) {
        if (showPlayPauseIndicator) {
            delay(800)
            showPlayPauseIndicator = false
        }
    }

    // Auto-hide controls after 3.5 seconds during playback (mobile only)
    LaunchedEffect(
        areControlsVisible,
        isPlaying,
        isSeeking,
        showSettingsDialog,
        showAspectSheet,
        showChooseEpisodeModal,
        showDownloadDialog
    ) {
        if (!isTv &&
            areControlsVisible &&
            isPlaying &&
            !isSeeking &&
            !showSettingsDialog &&
            !showAspectSheet &&
            !showChooseEpisodeModal &&
            !showDownloadDialog
        ) {
            delay(3500)
            areControlsVisible = false
        }
    }

    // Always reveal controls briefly on episode swipe (mobile only)
    LaunchedEffect(pagerState.currentPage) {
        if (!isTv) {
            areControlsVisible = true
        }
    }

    // Function to extract audio tracks from exoPlayer
    fun updateAudioTracks() {
        val tracks = mutableListOf<PlayerAudioTrack>()
        val currentTracks = exoPlayer.currentTracks
        for (i in 0 until currentTracks.groups.size) {
            val group = currentTracks.groups[i]
            if (group.type == C.TRACK_TYPE_AUDIO) {
                for (j in 0 until group.length) {
                    val format = group.getTrackFormat(j)
                    val lang = format.language?.lowercase() ?: ""
                    val mapped = LANGUAGE_MAP[lang]
                    val label = when {
                        !format.label.isNullOrBlank() -> format.label!!
                        mapped != null -> "$mapped (Audio)"
                        lang.isNotBlank() -> "${lang.uppercase()} (Audio)"
                        else -> "Track ${j + 1}"
                    }
                    tracks.add(
                        PlayerAudioTrack(
                            id = "${i}_${j}",
                            label = label,
                            groupIndex = i,
                            trackIndex = j
                        )
                    )
                }
            }
        }
        internalAudioTracks.clear()
        internalAudioTracks.addAll(tracks)
    }

    // Notify active short / episode change to caller
    LaunchedEffect(pagerState) {
        snapshotFlow { pagerState.currentPage }.collect { page ->
            if (page in safeList.indices) {
                val item = safeList[page]
                onEpisodeChanged(item.episodeFormatted)
                onMovieChanged(item.movie)
            }
        }
    }

    fun saveShortsHistory(curItem: ReelEpisodeItem, posMs: Long, durMs: Long) {
        val epNum = if (curItem.episode > 0) curItem.episode else (pagerState.currentPage + 1)
        val effectiveMovieId = curItem.movie.id.ifBlank {
            detailedInfo?.subjectId?.takeIf { it.isNotBlank() }
                ?: curItem.movie.detailPath.ifBlank { curItem.movie.title }
        }
        if (effectiveMovieId.isBlank() && curItem.movie.title.isBlank()) return
        val pct = if (durMs > 0L && posMs > 0L) {
            ((posMs.toFloat() / durMs.toFloat()) * 100).toInt().coerceIn(1, 100)
        } else {
            5
        }
        com.example.data.repository.WatchHistoryManager.recordProgress(
            com.example.data.model.WatchHistoryItem(
                id = "${effectiveMovieId}_shorts",
                movieId = curItem.movie.id.ifBlank { effectiveMovieId },
                title = curItem.movie.title.ifBlank { detailedInfo?.title ?: "Short Drama" },
                season = 0,
                episode = epNum,
                isSeries = true,
                coverUrl = curItem.movie.coverUrl.ifBlank { detailedInfo?.coverUrl ?: "" },
                backdropUrl = curItem.movie.backdropUrl.ifBlank { detailedInfo?.backdropUrl ?: "" },
                durationMs = durMs.coerceAtLeast(0L),
                durationFormatted = if (durMs > 0L) formatShortTime(durMs) else "",
                lastPositionMs = posMs.coerceAtLeast(0L),
                progressPercent = pct,
                source = curItem.movie.source,
                detailPath = curItem.movie.detailPath.ifBlank { detailedInfo?.detailPath ?: "" },
                subjectType = if (curItem.movie.subjectType > 1) curItem.movie.subjectType else 7,
                genre = curItem.movie.genre.ifBlank { detailedInfo?.genre ?: "" },
                isShortsPlayer = true
            )
        )
    }

    // ExoPlayer Listener: handles buffering, readiness, error, audio tracks, and AUTO-PLAY NEXT WITH SCROLL ANIMATION
    DisposableEffect(exoPlayer) {
        val listener = object : Player.Listener {
            override fun onPlaybackStateChanged(state: Int) {
                when (state) {
                    Player.STATE_BUFFERING -> {
                        isBuffering = true
                    }
                    Player.STATE_READY -> {
                        isBuffering = false
                        val dur = exoPlayer.duration
                        if (dur > 0) {
                            durationMs = dur
                        }
                        updateAudioTracks()
                        val curItem = safeList.getOrNull(pagerState.currentPage)
                        if (curItem != null) {
                            saveShortsHistory(curItem, exoPlayer.currentPosition.coerceAtLeast(0L), durationMs)
                        }
                    }
                    Player.STATE_ENDED -> {
                        isBuffering = false
                        // Auto-play next episode with smooth reel scroll!
                        scope.launch {
                            val nextIndex = pagerState.currentPage + 1
                            if (nextIndex < safeList.size) {
                                pagerState.animateScrollToPage(nextIndex)
                            } else {
                                // Last episode completed: pause shorts player, matching MovieBox's player behavior
                                isPlaying = false
                                exoPlayer.pause()
                                areControlsVisible = true
                            }
                        }
                    }
                    Player.STATE_IDLE -> {
                        isBuffering = false
                    }
                }
            }

            override fun onTracksChanged(tracks: Tracks) {
                updateAudioTracks()
            }

            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
            }

            override fun onPlayerError(error: PlaybackException) {
                isBuffering = false
                scope.launch {
                    val curItem = safeList.getOrNull(pagerState.currentPage)
                    if (curItem != null && curItem.movie.source.equals("youtube", ignoreCase = true)) {
                        useYouTubeWebEmbed = true
                        exoPlayer.stop()
                        return@launch
                    }
                    if (curItem != null && (curItem.movie.isStoryTvServer || curItem.movie.source.equals("storytv", ignoreCase = true))) {
                        val cleanId = curItem.movie.id.filter { it.isDigit() }
                            .ifBlank { curItem.movie.detailPath.filter { it.isDigit() } }
                            .ifBlank { curItem.movie.id }
                        val freshUrl = withContext(Dispatchers.IO) {
                            com.example.data.api.StoryTvApiClient.fetchEpisodeStream(cleanId, curItem.episode, forceRefresh = true)
                        }
                        if (!freshUrl.isNullOrBlank()) {
                            val newSource = buildShortMediaSource(context, freshUrl, "HLS")
                            exoPlayer.setMediaSource(newSource)
                            exoPlayer.prepare()
                            exoPlayer.play()
                            return@launch
                        }
                    }
                    if (curItem != null && (curItem.movie.isKukuTvServer || curItem.movie.source.equals("kukutv", ignoreCase = true))) {
                        val slug = com.example.data.api.KukuTvApiClient.cleanShowSlug(
                            curItem.movie.detailPath.ifBlank { curItem.movie.id }
                        )
                        val freshUrl = withContext(Dispatchers.IO) {
                            com.example.data.api.KukuTvApiClient.fetchEpisodeStream(slug, curItem.episode, forceRefresh = true)
                        }
                        if (!freshUrl.isNullOrBlank()) {
                            val newSource = buildShortMediaSource(
                                context,
                                freshUrl,
                                "HLS",
                                com.example.data.api.KukuTvApiClient.STREAM_HEADERS
                            )
                            exoPlayer.setMediaSource(newSource)
                            exoPlayer.prepare()
                            exoPlayer.play()
                            return@launch
                        }
                    }
                    if (curItem != null && curItem.movie.source.equals("lookr", ignoreCase = true)) {
                        isBuffering = false
                        isPlaying = false
                        streamUnavailableError = "Stream not available"
                        exoPlayer.stop()
                        exoPlayer.clearMediaItems()
                        return@launch
                    }
                    try {
                        val fallback = buildShortMediaSource(context, FALLBACK_SHORT_STREAM, "MP4")
                        exoPlayer.setMediaSource(fallback)
                        exoPlayer.prepare()
                        exoPlayer.play()
                    } catch (_: Exception) {}
                }
            }
        }
        var activeDecoderName = ""
        var activeShortSideHeight = 0
        var cumulativeDroppedFrames = 0
        var cumulativeDropElapsedMs = 0L
        var didCapAdaptiveHeight = false

        fun handleLaggingHighRes() {
            if (didCapAdaptiveHeight || activeShortSideHeight <= 1080) return
            didCapAdaptiveHeight = true
            exoPlayer.trackSelectionParameters = exoPlayer.trackSelectionParameters
                .buildUpon()
                .setMaxVideoSize(2160, 2160)
                .setMinVideoSize(0, 0)
                .build()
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
                if (activeShortSideHeight > 1080 &&
                    VideoHardwareHelper.isSoftwareDecoderName(decoderName)
                ) {
                    handleLaggingHighRes()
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
                    ((droppedFrames >= 8 && instantDropRateFps >= 5.0) ||
                        (cumulativeDroppedFrames >= 14 && cumulativeDropRateFps >= 5.0))
                ) {
                    cumulativeDroppedFrames = 0
                    cumulativeDropElapsedMs = 0L
                    handleLaggingHighRes()
                } else if (cumulativeDropElapsedMs > 10_000L) {
                    cumulativeDroppedFrames = 0
                    cumulativeDropElapsedMs = 0L
                }
            }
        }

        exoPlayer.addListener(listener)
        exoPlayer.addAnalyticsListener(analyticsListener)
        onDispose {
            val curItem = safeList.getOrNull(pagerState.currentPage)
            if (curItem != null) {
                val pos = exoPlayer.currentPosition.coerceAtLeast(currentPositionMs)
                val dur = exoPlayer.duration.coerceAtLeast(durationMs)
                saveShortsHistory(curItem, pos, dur)
            }
            exoPlayer.removeAnalyticsListener(analyticsListener)
            exoPlayer.removeListener(listener)
            exoPlayer.release()
        }
    }

    // Progress updater loop
    LaunchedEffect(isPlaying, pagerState.currentPage, useYouTubeWebEmbed) {
        var lastSavedSec = -1L
        while (isPlaying && !useYouTubeWebEmbed) {
            if (!isSeeking) {
                val pos = exoPlayer.currentPosition.coerceAtLeast(0L)
                currentPositionMs = pos
                val liveDur = exoPlayer.duration
                if (liveDur > 0) {
                    durationMs = liveDur
                }
                if (durationMs > 0 && currentPositionMs > durationMs) {
                    durationMs = currentPositionMs
                }
                if (currentPositionMs > 500L) {
                    val sec = currentPositionMs / 2500L
                    if (sec != lastSavedSec) {
                        lastSavedSec = sec
                        val curItem = safeList.getOrNull(pagerState.currentPage)
                        if (curItem != null) {
                            saveShortsHistory(curItem, currentPositionMs, durationMs)
                        }
                    }
                }
            }
            delay(500)
        }
    }

    // Background pre-fetching for next episodes and previous episode
    LaunchedEffect(pagerState.currentPage, safeList) {
        val next1 = pagerState.currentPage + 1
        val next2 = pagerState.currentPage + 2
        val next3 = pagerState.currentPage + 3
        val prevIndex = pagerState.currentPage - 1
        val itemsToPrefetch = listOfNotNull(
            safeList.getOrNull(next1),
            safeList.getOrNull(next2),
            safeList.getOrNull(next3),
            safeList.getOrNull(prevIndex)
        )
        itemsToPrefetch.forEach { item ->
            val cacheKey = "${item.movie.id}_${item.season}_${item.episode}"
            if (!streamCache.containsKey(cacheKey)) {
                launch(Dispatchers.IO) {
                    try {
                        val isFreeReelsItem = item.movie.isFreeReelsServer || item.movie.source.equals("freereels", ignoreCase = true)
                        val isStoryItem = item.movie.isStoryTvServer || item.movie.source.equals("storytv", ignoreCase = true)
                        val isKukuItem = item.movie.isKukuTvServer || item.movie.source.equals("kukutv", ignoreCase = true)
                        val isVskitItem = item.movie.isVskitServer ||
                            item.movie.source.equals("vskit", ignoreCase = true) ||
                            item.movie.uploadBy.equals("ShortsTV", ignoreCase = true) ||
                            item.directStreams.isNotEmpty()

                        if (isKukuItem) {
                            val slug = com.example.data.api.KukuTvApiClient.cleanShowSlug(
                                item.movie.detailPath.ifBlank { item.movie.id }
                            )
                            val kukuMatch = kukuTvEpisodes.find { it.index == item.episode }
                            val epUrl = kukuMatch?.hlsUrl?.ifBlank { null }
                                ?: com.example.data.api.KukuTvApiClient.fetchEpisodeStream(slug, item.episode)
                            if (!epUrl.isNullOrBlank()) {
                                val qualities = listOf(
                                    MovieStream("kuku_1080", "1080 × 1920", "HLS", epUrl),
                                    MovieStream("kuku_720", "720 × 1280", "HLS", epUrl),
                                    MovieStream("kuku_540", "540 × 960", "HLS", epUrl),
                                    MovieStream("kuku_360", "360 × 640", "HLS", epUrl)
                                )
                                val qualityLabels = qualities.map { formatResolutionDisplay(it.resolution) }.distinct()
                                streamCache[cacheKey] = CachedShortStream(
                                    streamUrl = epUrl,
                                    format = "HLS",
                                    streams = qualities,
                                    qualities = qualityLabels,
                                    selectedQuality = qualityLabels.firstOrNull() ?: "1080 × 1920"
                                )
                            }
                        } else if (isFreeReelsItem) {
                            val freeMatch = freeReelsEpisodes.find { it.index == item.episode }
                            val epUrl = freeMatch?.playableUrl?.ifBlank { null }
                            if (!epUrl.isNullOrBlank()) {
                                val fmt = if (epUrl.contains(".m3u8")) "HLS" else "MP4"
                                val qualities = listOf(
                                    MovieStream("free_1080", "1080 × 1920", fmt, epUrl),
                                    MovieStream("free_720", "720 × 1280", fmt, epUrl),
                                    MovieStream("free_480", "480 × 854", fmt, epUrl),
                                    MovieStream("free_360", "360 × 640", fmt, epUrl)
                                )
                                streamCache[cacheKey] = CachedShortStream(
                                    streamUrl = epUrl,
                                    format = fmt,
                                    streams = qualities,
                                    qualities = listOf("1080 × 1920", "720 × 1280", "480 × 854", "360 × 640"),
                                    selectedQuality = "1080 × 1920"
                                )
                            }
                        } else if (isStoryItem) {
                            val cleanSubjId = item.movie.id.filter { it.isDigit() }
                                .ifBlank { item.movie.detailPath.filter { it.isDigit() } }
                                .ifBlank { item.movie.id }
                            val storyMatch = storyTvEpisodes.find { it.index == item.episode }
                            val epUrl = storyMatch?.url?.ifBlank { null }
                                ?: com.example.data.api.StoryTvApiClient.fetchEpisodeStream(cleanSubjId, item.episode)
                            if (!epUrl.isNullOrBlank()) {
                                val qualities = listOf(
                                    MovieStream("story_1080", "1080 × 1920", "HLS", epUrl),
                                    MovieStream("story_720", "720 × 1280", "HLS", epUrl),
                                    MovieStream("story_480", "480 × 854", "HLS", epUrl),
                                    MovieStream("story_360", "360 × 640", "HLS", epUrl)
                                )
                                streamCache[cacheKey] = CachedShortStream(
                                    streamUrl = epUrl,
                                    format = "HLS",
                                    streams = qualities,
                                    qualities = listOf("1080 × 1920", "720 × 1280", "480 × 854", "360 × 640"),
                                    selectedQuality = "1080 × 1920"
                                )
                            }
                        } else {
                            val streams = if (item.directStreams.isNotEmpty()) {
                                item.directStreams.filter { it.url.isNotBlank() }
                            } else if (isVskitItem) {
                                val eps = VskitShortsApiClient.fetchShortsEpisodes(item.movie.id)
                                val match = eps.find { it.ep == item.episode }
                                if (match != null && match.streams.isNotEmpty()) {
                                    match.streams.filter { it.url.isNotBlank() }
                                } else if (match != null && match.videoUrl.isNotBlank()) {
                                    val cleanRes = match.resolution.split(",").firstOrNull()?.filter { it.isDigit() }?.ifBlank { "720" } ?: "720"
                                    val fmt = if (match.videoUrl.contains(".m3u8")) "HLS" else "MP4"
                                    listOf(MovieStream(id = "vskit_${match.ep}", resolution = cleanRes, format = fmt, url = match.videoUrl))
                                } else emptyList()
                            } else if (item.movie.source.equals("youtube", ignoreCase = true)) {
                                val ytRes = com.example.data.api.YouTubeApiClient.fetchPlayStreams(
                                    videoId = item.movie.id.ifBlank { item.movie.detailPath }
                                )
                                ytRes.streams.filter { it.url.isNotBlank() }
                            } else if (item.movie.source.equals("lookr", ignoreCase = true)) {
                                val lookrStreams = com.example.data.api.LookrApiClient.fetchStreams(
                                    subjectId = item.movie.id,
                                    detailPath = item.movie.detailPath,
                                    se = item.season,
                                    ep = item.episode
                                )
                                lookrStreams.filter { it.url.isNotBlank() }
                            } else {
                                val res = MovieBoxApiClient.fetchPlayStreams(
                                    context = context,
                                    subjectId = item.movie.id,
                                    detailPath = item.movie.detailPath,
                                    isShort = true,
                                    season = item.season,
                                    episode = item.episode,
                                    customHeaders = item.movie.customHeaders
                                )
                                res.streams.filter { it.url.isNotBlank() }
                            }

                            if (streams.isNotEmpty()) {
                                val highest = streams.maxByOrNull { extractResolutionHeight(it.resolution).toIntOrNull() ?: 0 } ?: streams.firstOrNull()
                                val qualities = streams.map { formatResolutionDisplay(it.resolution) }.distinct().sortedByDescending { extractResolutionHeight(it).toIntOrNull() ?: 0 }
                                val bestQuality = highest?.let { formatResolutionDisplay(it.resolution) } ?: qualities.firstOrNull() ?: "1280 × 720"
                                if (highest != null && highest.url.isNotBlank()) {
                                    streamCache[cacheKey] = CachedShortStream(highest.url, highest.format, streams, qualities, bestQuality, highest.headers)
                                }
                            }
                        }
                    } catch (_: Exception) {}
                }
            }
        }
    }

    // Fetch and load stream whenever pager page changes or episode lists arrive
    LaunchedEffect(pagerState.currentPage, safeList.size) {
        val currentItem = safeList.getOrNull(pagerState.currentPage) ?: return@LaunchedEffect
        isBuffering = true
        isFetchingStream = true
        streamUnavailableError = null
        currentPositionMs = 0L
        val freeMatchInitial = freeReelsEpisodes.find { it.index == currentItem.episode }
        durationMs = if (freeMatchInitial != null && freeMatchInitial.duration > 0) freeMatchInitial.duration * 1000L else 0L

        // Direct next/previous episode load: stop & clear previous media immediately
        exoPlayer.stop()
        exoPlayer.clearMediaItems()

        val activeDub = availableAudioTracks.find { it.id == currentAudioTrackId && it.isDub }
        val targetSubjectId = activeDub?.dubSubjectId?.takeIf { it.isNotBlank() }
            ?: detailedInfo?.subjectId?.takeIf { it.isNotBlank() }
            ?: currentItem.movie.id
        val targetDetailPath = activeDub?.dubDetailPath?.takeIf { it.isNotBlank() }
            ?: detailedInfo?.detailPath?.takeIf { it.isNotBlank() }
            ?: currentItem.movie.detailPath

        val isVskit = currentItem.movie.isVskitServer ||
            currentItem.movie.source.equals("vskit", ignoreCase = true) ||
            currentItem.movie.uploadBy.equals("ShortsTV", ignoreCase = true) ||
            currentItem.movie.customHeaders.containsKey("X-Site-Domain") ||
            vskitEpisodes.isNotEmpty() ||
            currentItem.directStreams.isNotEmpty()

        val isStoryTvCurrent = currentItem.movie.isStoryTvServer ||
            currentItem.movie.source.equals("storytv", ignoreCase = true)
        val isKukuTvCurrent = currentItem.movie.isKukuTvServer ||
            currentItem.movie.source.equals("kukutv", ignoreCase = true)
        val cacheKey = "${targetSubjectId}_${currentItem.season}_${currentItem.episode}"
        val cached = streamCache[cacheKey]

        val streamUrl: String
        val format: String
        var streamHeaders: Map<String, String> = emptyMap()

        val offlineShortMatch = if (downloadedEpisodes.isEmpty()) {
            null
        } else {
            downloadedEpisodes.firstOrNull {
                it.episodeNumber.coerceAtLeast(1) == currentItem.episode && it.localFilePath.isNotBlank()
            } ?: downloadedEpisodes.firstOrNull { it.localFilePath.isNotBlank() }
        }

        if (offlineShortMatch != null) {
            val localPath = offlineShortMatch.localFilePath
            val localStream = MovieStream("offline_${offlineShortMatch.episodeNumber}", "1080", "MP4", localPath)
            currentEpisodeStreams = listOf(localStream)
            availableVideoQualities = listOf("1080 × 1920")
            selectedQuality = "1080 × 1920"
            streamUrl = localPath
            format = "MP4"
            activePlayingStreamUrl = localPath
            isFetchingStream = false
        } else if (!isStoryTvCurrent && cached != null && cached.streamUrl.isNotBlank()) {
            currentEpisodeStreams = cached.streams
            availableVideoQualities = cached.qualities
            if (userManualQualityOverride != null && cached.qualities.contains(userManualQualityOverride)) {
                selectedQuality = userManualQualityOverride!!
                val digits = extractResolutionHeight(userManualQualityOverride!!)
                val match = cached.streams.firstOrNull { extractResolutionHeight(it.resolution) == digits }
                streamUrl = match?.url ?: cached.streamUrl
                format = match?.format ?: cached.format
                streamHeaders = match?.headers ?: cached.headers
            } else {
                selectedQuality = cached.selectedQuality
                streamUrl = cached.streamUrl
                format = cached.format
                streamHeaders = cached.headers
            }
            isFetchingStream = false
        } else if (isKukuTvCurrent) {
            val kukuSlug = com.example.data.api.KukuTvApiClient.cleanShowSlug(
                currentItem.movie.detailPath.ifBlank { currentItem.movie.id }
            )
            var kukuMatch = kukuTvEpisodes.find { it.index == currentItem.episode }
            var rawStreamUrl = kukuMatch?.hlsUrl?.ifBlank { null }.orEmpty()
            if (kukuMatch != null && kukuMatch.durationSec > 0) {
                durationMs = kukuMatch.durationSec * 1000L
            }
            if (rawStreamUrl.isBlank()) {
                val targetPage = ((currentItem.episode - 1).coerceAtLeast(0) / 10) + 1
                val pageResult = withContext(Dispatchers.IO) {
                    com.example.data.api.KukuTvApiClient.fetchEpisodesPage(kukuSlug, page = targetPage)
                }
                if (pageResult.episodes.isNotEmpty()) {
                    val merged = (kukuTvEpisodes + pageResult.episodes).distinctBy { it.index }.sortedBy { it.index }
                    kukuTvEpisodes = merged
                    if (pageResult.totalEpisodes > kukuTvTotalEpisodes) {
                        kukuTvTotalEpisodes = pageResult.totalEpisodes
                    }
                    kukuMatch = merged.find { it.index == currentItem.episode }
                    rawStreamUrl = kukuMatch?.hlsUrl.orEmpty()
                    if (kukuMatch != null && kukuMatch.durationSec > 0) {
                        durationMs = kukuMatch.durationSec * 1000L
                    }
                }
            }
            if (rawStreamUrl.isBlank()) {
                rawStreamUrl = withContext(Dispatchers.IO) {
                    com.example.data.api.KukuTvApiClient.fetchEpisodeStream(kukuSlug, currentItem.episode, forceRefresh = true)
                }.orEmpty()
            }
            if (rawStreamUrl.isBlank()) {
                rawStreamUrl = FALLBACK_SHORT_STREAM
            }

            // Start HLS master playback IMMEDIATELY (ABR) without blocking on a second master.m3u8 round-trip.
            val defaultKukuQualities = listOf(
                MovieStream("kuku_1080", "1080 × 1920", "HLS", rawStreamUrl),
                MovieStream("kuku_720", "720 × 1280", "HLS", rawStreamUrl),
                MovieStream("kuku_540", "540 × 960", "HLS", rawStreamUrl),
                MovieStream("kuku_360", "360 × 640", "HLS", rawStreamUrl)
            )
            val qualityLabels = defaultKukuQualities.map { formatResolutionDisplay(it.resolution) }.distinct()
            currentEpisodeStreams = defaultKukuQualities
            availableVideoQualities = qualityLabels

            val bestQuality = qualityLabels.firstOrNull() ?: "1080 × 1920"
            val targetQuality = if (userManualQualityOverride != null && qualityLabels.contains(userManualQualityOverride)) {
                userManualQualityOverride!!
            } else {
                bestQuality
            }
            selectedQuality = targetQuality

            streamUrl = rawStreamUrl
            format = if (streamUrl.contains(".m3u8", ignoreCase = true)) "HLS" else "MP4"
            if (streamUrl.isNotBlank() && streamUrl != FALLBACK_SHORT_STREAM) {
                activePlayingStreamUrl = streamUrl
                streamCache[cacheKey] = CachedShortStream(
                    streamUrl = rawStreamUrl,
                    format = format,
                    streams = defaultKukuQualities,
                    qualities = qualityLabels,
                    selectedQuality = targetQuality
                )
                // Populate exact variant URLs in the background for manual quality switching
                launch(Dispatchers.IO) {
                    val parsedQualities = com.example.data.api.KukuTvApiClient.fetchHlsStreamQualities(rawStreamUrl)
                    if (parsedQualities.isNotEmpty()) {
                        val labels = parsedQualities.map { formatResolutionDisplay(it.resolution) }.distinct()
                        withContext(Dispatchers.Main) {
                            streamCache[cacheKey] = CachedShortStream(
                                streamUrl = rawStreamUrl,
                                format = "HLS",
                                streams = parsedQualities,
                                qualities = labels,
                                selectedQuality = if (userManualQualityOverride != null && labels.contains(userManualQualityOverride)) {
                                    userManualQualityOverride!!
                                } else {
                                    labels.firstOrNull() ?: "1080 × 1920"
                                }
                            )
                            if (activePlayingStreamUrl == rawStreamUrl) {
                                currentEpisodeStreams = parsedQualities
                                availableVideoQualities = labels
                            }
                        }
                    }
                }
            }
            isFetchingStream = false
        } else if (currentItem.movie.isFreeReelsServer || currentItem.movie.source.equals("freereels", ignoreCase = true)) {
            // FREE REELS DIRECT STREAM & HIGH QUALITY PARSER
            var rawStreamUrl = ""
            var freeMatch = freeReelsEpisodes.find { it.index == currentItem.episode }
            if (freeMatch != null && freeMatch.playableUrl.isNotBlank()) {
                rawStreamUrl = freeMatch.playableUrl
                if (freeMatch.duration > 0) {
                    durationMs = freeMatch.duration * 1000L
                }
            }
            // CRITICAL FIX: Synchronously wait for Episode 1 (or any missing episode) from network before falling back
            if (rawStreamUrl.isBlank()) {
                val sId = currentItem.movie.id.ifBlank { currentItem.movie.detailPath }
                try {
                    val fetchedList = withContext(Dispatchers.IO) {
                        com.example.data.api.FreeReelsApiClient.fetchEpisodes(sId)
                    }
                    if (fetchedList.isNotEmpty()) {
                        val sorted = fetchedList.sortedBy { it.index }
                        freeReelsEpisodes = sorted
                        freeMatch = sorted.find { it.index == currentItem.episode }
                        if (freeMatch != null && freeMatch.playableUrl.isNotBlank()) {
                            rawStreamUrl = freeMatch.playableUrl
                            if (freeMatch.duration > 0) {
                                durationMs = freeMatch.duration * 1000L
                            }
                        }
                    }
                } catch (_: Exception) {}
            }
            // Only allow directUrl fallback strictly for Episode 1 if index is actually 1
            if (rawStreamUrl.isBlank() && currentItem.episode == 1 && currentItem.movie.directUrl.isNotBlank()) {
                rawStreamUrl = currentItem.movie.directUrl
            }
            if (rawStreamUrl.isBlank()) {
                rawStreamUrl = FALLBACK_SHORT_STREAM
            }

            val fmt = if (rawStreamUrl.contains(".m3u8")) "HLS" else "MP4"
            val freeQualities = listOf(
                MovieStream("free_1080", "1080 × 1920", fmt, rawStreamUrl),
                MovieStream("free_720", "720 × 1280", fmt, rawStreamUrl),
                MovieStream("free_480", "480 × 854", fmt, rawStreamUrl),
                MovieStream("free_360", "360 × 640", fmt, rawStreamUrl)
            )
            currentEpisodeStreams = freeQualities
            availableVideoQualities = listOf("1080 × 1920", "720 × 1280", "480 × 854", "360 × 640")

            val bestQuality = "1080 × 1920"
            val targetQuality = if (userManualQualityOverride != null && availableVideoQualities.contains(userManualQualityOverride)) {
                userManualQualityOverride!!
            } else {
                bestQuality
            }
            selectedQuality = targetQuality
            streamUrl = rawStreamUrl
            format = fmt

            if (streamUrl.isNotBlank() && streamUrl != FALLBACK_SHORT_STREAM) {
                streamCache[cacheKey] = CachedShortStream(
                    streamUrl = streamUrl,
                    format = format,
                    streams = freeQualities,
                    qualities = availableVideoQualities,
                    selectedQuality = targetQuality
                )
            }
            isFetchingStream = false
        } else if (currentItem.movie.isStoryTvServer || currentItem.movie.source.equals("storytv", ignoreCase = true)) {
            // STORY TV: Cursor updates immediately whenever episode changes (cursor = ep - 1)
            var rawStreamUrl = ""
            val cleanSubjId = currentItem.movie.id.filter { it.isDigit() }
                .ifBlank { currentItem.movie.detailPath.filter { it.isDigit() } }
                .ifBlank { currentItem.movie.id }

            val dynamicCursor = (currentItem.episode - 1).coerceAtLeast(0)
            val batch = withContext(Dispatchers.IO) {
                com.example.data.api.StoryTvApiClient.fetchEpisodeMetadata(cleanSubjId, cursor = dynamicCursor)
            }
            if (batch.isNotEmpty()) {
                val batchMap = batch.associateBy { it.index }
                storyTvEpisodes = storyTvEpisodes.map { ep ->
                    val m = batchMap[ep.index]
                    if (m != null && m.url.isNotBlank()) ep.copy(url = m.url) else ep
                }
                rawStreamUrl = batchMap[currentItem.episode]?.url ?: ""
            }

            if (rawStreamUrl.isBlank()) {
                val fetched = withContext(Dispatchers.IO) {
                    com.example.data.api.StoryTvApiClient.fetchEpisodeStream(cleanSubjId, currentItem.episode, forceRefresh = true)
                }
                if (!fetched.isNullOrBlank()) {
                    rawStreamUrl = fetched
                    storyTvEpisodes = storyTvEpisodes.map { ep ->
                        if (ep.index == currentItem.episode) ep.copy(url = fetched) else ep
                    }
                }
            }

            if (rawStreamUrl.isBlank()) {
                val storyMatch = storyTvEpisodes.find { it.index == currentItem.episode }
                if (storyMatch != null && storyMatch.url.isNotBlank()) {
                    rawStreamUrl = storyMatch.url
                }
            }

            // Asynchronously prefetch next batch from updated episode cursor
            val curCursor = (currentItem.episode - 1).coerceAtLeast(0)
            scope.launch(Dispatchers.IO) {
                val nextCursor = curCursor + 5
                try {
                    val nBatch = com.example.data.api.StoryTvApiClient.fetchEpisodeMetadata(cleanSubjId, cursor = nextCursor)
                    if (nBatch.isNotEmpty()) {
                        val nMap = nBatch.associateBy { it.index }
                        withContext(Dispatchers.Main) {
                            storyTvEpisodes = storyTvEpisodes.map { ep ->
                                val m = nMap[ep.index]
                                if (m != null && m.url.isNotBlank()) ep.copy(url = m.url) else ep
                            }
                        }
                    }
                } catch (_: Exception) {}
            }

            // Only allow directUrl fallback strictly for Episode 1 (never for Episode 2+)
            if (rawStreamUrl.isBlank() && currentItem.episode == 1) {
                rawStreamUrl = currentItem.movie.directUrl
            }
            if (rawStreamUrl.isBlank()) {
                rawStreamUrl = FALLBACK_SHORT_STREAM
            }

            // Standard Story TV Qualities according to app format (0000 × 0000)
            val storyQualities = listOf(
                MovieStream("story_1080", "1080 × 1920", "HLS", rawStreamUrl),
                MovieStream("story_720", "720 × 1280", "HLS", rawStreamUrl),
                MovieStream("story_480", "480 × 854", "HLS", rawStreamUrl),
                MovieStream("story_360", "360 × 640", "HLS", rawStreamUrl)
            )
            currentEpisodeStreams = storyQualities
            availableVideoQualities = listOf("1080 × 1920", "720 × 1280", "480 × 854", "360 × 640")

            // Default to HIGH quality (first in sorted descending list)
            val bestQuality = "1080 × 1920"
            val targetQuality = if (userManualQualityOverride != null && availableVideoQualities.contains(userManualQualityOverride)) {
                userManualQualityOverride!!
            } else {
                bestQuality
            }
            selectedQuality = targetQuality

            // For Story TV, the master playlist contains video and audio.
            // Direct playback of rawStreamUrl (master.m3u8) ensures instant start & full audio/video sync.
            streamUrl = rawStreamUrl
            format = "HLS"

            if (streamUrl.isNotBlank() && streamUrl != FALLBACK_SHORT_STREAM) {
                streamCache[cacheKey] = CachedShortStream(
                    streamUrl = streamUrl,
                    format = format,
                    streams = storyQualities,
                    qualities = availableVideoQualities,
                    selectedQuality = targetQuality
                )
            }
            isFetchingStream = false
        } else if (isVskit && activeDub == null) {
            val resolvedStreams = mutableListOf<MovieStream>()

            // 1. First attempt to use pre-fetched or immediately fetched vskit episodes
            var vskitMatch = vskitEpisodes.find { it.ep == currentItem.episode }
            if (vskitMatch == null && vskitEpisodes.isEmpty()) {
                val eps = withContext(Dispatchers.IO) {
                    VskitShortsApiClient.fetchShortsEpisodes(targetSubjectId)
                }
                if (eps.isNotEmpty()) {
                    vskitEpisodes = eps
                    vskitMatch = eps.find { it.ep == currentItem.episode } ?: eps.firstOrNull()
                }
            }

            if (vskitMatch != null) {
                if (vskitMatch.streams.isNotEmpty()) {
                    resolvedStreams.addAll(vskitMatch.streams.filter { it.url.isNotBlank() })
                } else if (vskitMatch.videoUrl.isNotBlank()) {
                    val cleanRes = vskitMatch.resolution.split(",").firstOrNull()?.filter { it.isDigit() }?.ifBlank { "720" } ?: "720"
                    val fmt = if (vskitMatch.videoUrl.contains(".m3u8")) "HLS" else "MP4"
                    resolvedStreams.add(MovieStream(id = "vskit_${vskitMatch.ep}", resolution = cleanRes, format = fmt, url = vskitMatch.videoUrl))
                }
            } else if (currentItem.directStreams.isNotEmpty()) {
                resolvedStreams.addAll(currentItem.directStreams.filter { it.url.isNotBlank() })
            }

            // 2. Play API with custom headers fallback (if direct VSKit stream wasn't found)
            if (resolvedStreams.isEmpty() && !targetDetailPath.startsWith("http")) {
                val vskitPlayResult = MovieBoxApiClient.fetchPlayStreams(
                    context = context,
                    subjectId = targetSubjectId,
                    detailPath = targetDetailPath,
                    isShort = true,
                    season = currentItem.season,
                    episode = currentItem.episode,
                    customHeaders = currentItem.movie.customHeaders
                )
                if (vskitPlayResult.streams.isNotEmpty()) {
                    resolvedStreams.addAll(vskitPlayResult.streams.filter { it.url.isNotBlank() })
                }
            }

            // 3. Fall back to VskitShortsApiClient.fetchShortsEpisodes
            if (resolvedStreams.isEmpty()) {
                val eps = if (vskitEpisodes.isNotEmpty()) vskitEpisodes else VskitShortsApiClient.fetchShortsEpisodes(currentItem.movie.id)
                val match = eps.find { it.ep == currentItem.episode } ?: eps.firstOrNull()
                if (match != null) {
                    if (match.streams.isNotEmpty()) {
                        resolvedStreams.addAll(match.streams.filter { it.url.isNotBlank() })
                    } else if (match.videoUrl.isNotBlank()) {
                        val cleanRes = match.resolution.split(",").firstOrNull()?.filter { it.isDigit() }?.ifBlank { "720" } ?: "720"
                        val fmt = if (match.videoUrl.contains(".m3u8")) "HLS" else "MP4"
                        resolvedStreams.add(MovieStream(id = "vskit_${match.ep}", resolution = cleanRes, format = fmt, url = match.videoUrl))
                    }
                }
            }

            // 4. Fall back to direct stream url if available
            if (resolvedStreams.isEmpty() && currentItem.directStreamUrl.isNotBlank()) {
                val cleanRes = currentItem.defaultResolution.split(",").firstOrNull()?.filter { it.isDigit() }?.ifBlank { "720" } ?: "720"
                val fmt = if (currentItem.directStreamUrl.contains(".m3u8")) "HLS" else "MP4"
                resolvedStreams.add(MovieStream(id = "direct_${currentItem.episode}", resolution = cleanRes, format = fmt, url = currentItem.directStreamUrl))
            }

            currentEpisodeStreams = resolvedStreams

            // VSKIT: ONLY show the FETCHED qualities from resources!
            val streamQualities = resolvedStreams
                .filter { it.url.isNotBlank() }
                .map { s ->
                    val clean = s.resolution.split(",").firstOrNull()?.filter { it.isDigit() } ?: ""
                    formatResolutionDisplay(clean)
                }
                .distinct()
                .sortedByDescending { q ->
                    extractResolutionHeight(q).toIntOrNull() ?: 0
                }

            availableVideoQualities = streamQualities

            // Requirement: Highest fetched quality is default selected
            val sortedVskitStreams = resolvedStreams.sortedWith(
                compareByDescending<MovieStream> {
                    extractResolutionHeight(it.resolution).toIntOrNull() ?: 0
                }.thenBy {
                    VideoHardwareHelper.codecPriority(it.codecName)
                }
            )
            val highestStream = sortedVskitStreams.firstOrNull { s ->
                val h = extractResolutionHeight(s.resolution).toIntOrNull() ?: 0
                h <= 1080 || VideoHardwareHelper.isHardwareHeightSupported(h, s.codecName)
            } ?: sortedVskitStreams.firstOrNull()

            val highestQualityDisplay = highestStream?.let { s ->
                val clean = s.resolution.split(",").firstOrNull()?.filter { it.isDigit() } ?: ""
                formatResolutionDisplay(clean)
            } ?: availableVideoQualities.firstOrNull() ?: "1280 × 720"

            val chosenStream: MovieStream?
            if (userManualQualityOverride != null && availableVideoQualities.contains(userManualQualityOverride)) {
                val targetDigits = extractResolutionHeight(userManualQualityOverride!!)
                chosenStream = resolvedStreams.firstOrNull { extractResolutionHeight(it.resolution) == targetDigits } ?: highestStream
                selectedQuality = userManualQualityOverride!!
            } else {
                chosenStream = highestStream
                selectedQuality = highestQualityDisplay
            }

            streamUrl = chosenStream?.url?.ifBlank { null } ?: currentItem.directStreamUrl.ifBlank { null } ?: FALLBACK_SHORT_STREAM
            format = chosenStream?.format ?: if (streamUrl.contains(".m3u8")) "HLS" else "MP4"

            if (streamUrl != FALLBACK_SHORT_STREAM) {
                streamCache[cacheKey] = CachedShortStream(streamUrl, format, currentEpisodeStreams, availableVideoQualities, selectedQuality)
            }
            isFetchingStream = false
        } else {
            // MOVIEBOX / LOOKR / YOUTUBE / NON-VSKIT
            val streamResult = if (currentItem.movie.source.equals("youtube", ignoreCase = true)) {
                com.example.data.api.YouTubeApiClient.fetchPlayStreams(
                    videoId = currentItem.movie.id.ifBlank { currentItem.movie.detailPath }
                )
            } else if (currentItem.movie.source.equals("lookr", ignoreCase = true)) {
                val lookrStreams = com.example.data.api.LookrApiClient.fetchStreams(
                    subjectId = targetSubjectId,
                    detailPath = targetDetailPath,
                    se = currentItem.season,
                    ep = currentItem.episode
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
                    isShort = true,
                    season = currentItem.season,
                    episode = currentItem.episode,
                    customHeaders = currentItem.movie.customHeaders
                )
            }
            val resolvedStreams = streamResult.streams.filter { it.url.isNotBlank() }
            currentEpisodeStreams = resolvedStreams

            // MOVIEBOX: show fetched resource qualities
            val streamQualities = resolvedStreams
                .map { s ->
                    val clean = s.resolution.split(",").firstOrNull()?.filter { it.isDigit() } ?: ""
                    formatResolutionDisplay(clean)
                }
                .distinct()
                .sortedByDescending { q ->
                    extractResolutionHeight(q).toIntOrNull() ?: 0
                }

            availableVideoQualities = streamQualities

            // Requirement: MovieBox also defaults to highest fetched quality!
            val sortedStreams = resolvedStreams.sortedWith(
                compareByDescending<MovieStream> {
                    extractResolutionHeight(it.resolution).toIntOrNull() ?: 0
                }.thenBy {
                    if (it.format.equals("MP4", ignoreCase = true)) 0 else 1
                }.thenBy {
                    VideoHardwareHelper.codecPriority(it.codecName)
                }
            )
            val highestStream = sortedStreams.firstOrNull { s ->
                val h = extractResolutionHeight(s.resolution).toIntOrNull() ?: 0
                h <= 1080 || VideoHardwareHelper.isHardwareHeightSupported(h, s.codecName)
            } ?: sortedStreams.firstOrNull() ?: streamResult.defaultStream ?: resolvedStreams.firstOrNull()

            val highestQualityDisplay = highestStream?.let { s ->
                val clean = s.resolution.split(",").firstOrNull()?.filter { it.isDigit() } ?: ""
                formatResolutionDisplay(clean)
            } ?: availableVideoQualities.firstOrNull() ?: "1280 × 720"

            val chosenStream: MovieStream?
            if (userManualQualityOverride != null && availableVideoQualities.contains(userManualQualityOverride)) {
                val targetDigits = extractResolutionHeight(userManualQualityOverride!!)
                chosenStream = resolvedStreams.firstOrNull { extractResolutionHeight(it.resolution) == targetDigits } ?: highestStream
                selectedQuality = userManualQualityOverride!!
            } else {
                chosenStream = highestStream
                selectedQuality = highestQualityDisplay
            }

            val isLookrItem = currentItem.movie.source.equals("lookr", ignoreCase = true)
            val ep1Fallback = if (!isLookrItem && currentItem.episode == 1) currentItem.movie.directUrl.ifBlank { null } else null
            val candidateUrl = chosenStream?.url?.ifBlank { null }
                ?: (if (!isLookrItem) currentItem.directStreamUrl.ifBlank { null } else null)
                ?: ep1Fallback
            if (candidateUrl.isNullOrBlank() && currentItem.movie.source.equals("youtube", ignoreCase = true)) {
                streamUrl = ""
                format = "YT_EMBED"
            } else if (candidateUrl.isNullOrBlank() && isLookrItem) {
                streamUrl = ""
                format = "MP4"
                streamUnavailableError = "Stream not available"
                isBuffering = false
                isPlaying = false
            } else {
                streamUrl = candidateUrl ?: FALLBACK_SHORT_STREAM
                format = chosenStream?.format ?: if (streamUrl.contains(".m3u8")) "HLS" else "MP4"
                streamHeaders = chosenStream?.headers.orEmpty()
            }
            if (streamUrl.isNotBlank() && streamUrl != FALLBACK_SHORT_STREAM) {
                activePlayingStreamUrl = streamUrl
            }

            if (streamUrl.isNotBlank() && streamUrl != FALLBACK_SHORT_STREAM) {
                streamCache[cacheKey] = CachedShortStream(streamUrl, format, currentEpisodeStreams, availableVideoQualities, selectedQuality, streamHeaders)
            }
            isFetchingStream = false
        }

        if (currentItem.movie.source.equals("youtube", ignoreCase = true) && (streamUrl.isBlank() || format == "YT_EMBED")) {
            useYouTubeWebEmbed = true
            isPlaying = true
            isBuffering = true
            saveShortsHistory(currentItem, 0L, durationMs)
        } else if (streamUrl.isBlank() && currentItem.movie.source.equals("lookr", ignoreCase = true)) {
            useYouTubeWebEmbed = false
            isBuffering = false
            isPlaying = false
            streamUnavailableError = "Stream not available"
            exoPlayer.stop()
            exoPlayer.clearMediaItems()
        } else {
            useYouTubeWebEmbed = false
            val effectiveShortHeaders = when {
                currentItem.movie.source.equals("youtube", ignoreCase = true) -> {
                    com.example.data.api.YouTubeApiClient.YOUTUBE_VIDEO_HEADERS
                }
                currentItem.movie.source.equals("lookr", ignoreCase = true) -> {
                    com.example.data.api.LookrApiClient.LOOKR_VIDEO_HEADERS
                }
                currentItem.movie.isKukuTvServer || currentItem.movie.source.equals("kukutv", ignoreCase = true) -> {
                    com.example.data.api.KukuTvApiClient.STREAM_HEADERS
                }
                else -> {
                    currentItem.movie.customHeaders
                }
            }
            try {
                val mediaSource = buildShortMediaSource(context, streamUrl, format, effectiveShortHeaders + streamHeaders)
                exoPlayer.setMediaSource(mediaSource)
                exoPlayer.prepare()
                exoPlayer.play()
                saveShortsHistory(currentItem, 0L, durationMs)
            } catch (_: Exception) {
                if (currentItem.movie.source.equals("lookr", ignoreCase = true)) {
                    isBuffering = false
                    isPlaying = false
                    streamUnavailableError = "Stream not available"
                    exoPlayer.stop()
                    exoPlayer.clearMediaItems()
                } else {
                    val fallback = buildShortMediaSource(context, FALLBACK_SHORT_STREAM, "MP4")
                    exoPlayer.setMediaSource(fallback)
                    exoPlayer.prepare()
                    exoPlayer.play()
                    saveShortsHistory(currentItem, 0L, durationMs)
                }
            }
        }

        val activeDigits = extractResolutionHeight(selectedQuality)
        if (activeDigits.isNotBlank()) {
            val dim = (activeDigits.toIntOrNull() ?: 1080).coerceAtMost(1080)
            val longSide = when {
                dim >= 1000 -> 2160
                dim >= 700 -> 1400
                dim >= 500 -> 1024
                dim >= 440 -> 900
                dim >= 300 -> 680
                else -> maxOf(480, dim * 2)
            }
            try {
                exoPlayer.trackSelectionParameters = exoPlayer.trackSelectionParameters
                    .buildUpon()
                    .setMaxVideoSize(longSide, longSide)
                    .setMinVideoSize(0, 0)
                    .build()
            } catch (_: Exception) {}
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black)
            .focusRequester(playerFocusRequester)
            .focusable()
            .onKeyEvent { keyEvent ->
                if (keyEvent.type == KeyEventType.KeyDown) {
                    when (keyEvent.nativeKeyEvent.keyCode) {
                        KeyEvent.KEYCODE_DPAD_CENTER,
                        KeyEvent.KEYCODE_ENTER,
                        KeyEvent.KEYCODE_NUMPAD_ENTER,
                        KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE,
                        KeyEvent.KEYCODE_MEDIA_PLAY,
                        KeyEvent.KEYCODE_MEDIA_PAUSE -> {
                            togglePlayPause()
                            true
                        }
                        KeyEvent.KEYCODE_DPAD_LEFT,
                        KeyEvent.KEYCODE_MEDIA_REWIND,
                        KeyEvent.KEYCODE_MEDIA_PREVIOUS -> {
                            val basePos = if (useYouTubeWebEmbed) currentPositionMs else exoPlayer.currentPosition
                            val newPos = (basePos - 10000L).coerceAtLeast(0L)
                            if (useYouTubeWebEmbed) ytShortSeekRequestMs = newPos else exoPlayer.seekTo(newPos)
                            currentPositionMs = newPos
                            if (!isTv) areControlsVisible = true
                            true
                        }
                        KeyEvent.KEYCODE_DPAD_RIGHT,
                        KeyEvent.KEYCODE_MEDIA_FAST_FORWARD,
                        KeyEvent.KEYCODE_MEDIA_NEXT -> {
                            val maxDur = if (durationMs > 0) durationMs else exoPlayer.duration
                            val basePos = if (useYouTubeWebEmbed) currentPositionMs else exoPlayer.currentPosition
                            val newPos = (basePos + 10000L).coerceAtMost(if (maxDur > 0) maxDur else Long.MAX_VALUE)
                            if (useYouTubeWebEmbed) ytShortSeekRequestMs = newPos else exoPlayer.seekTo(newPos)
                            currentPositionMs = newPos
                            if (!isTv) areControlsVisible = true
                            true
                        }
                        KeyEvent.KEYCODE_DPAD_DOWN -> {
                            scope.launch {
                                val next = pagerState.currentPage + 1
                                if (next < safeList.size) {
                                    pagerState.animateScrollToPage(next)
                                }
                            }
                            if (!isTv) areControlsVisible = true
                            true
                        }
                        KeyEvent.KEYCODE_DPAD_UP -> {
                            scope.launch {
                                val prev = pagerState.currentPage - 1
                                if (prev >= 0) {
                                    pagerState.animateScrollToPage(prev)
                                }
                            }
                            if (!isTv) areControlsVisible = true
                            true
                        }
                        KeyEvent.KEYCODE_BACK -> {
                            handleClose()
                            true
                        }
                        else -> false
                    }
                } else false
            }
    ) {
        // Vertical Pager for Shorts & Episodes (Manual swipe up / down changes episode/short with reel physics)
        VerticalPager(
            state = pagerState,
            userScrollEnabled = !isLocked,
            modifier = Modifier.fillMaxSize(),
            key = { index -> safeList.getOrNull(index)?.id ?: index }
        ) { page ->
            val shortItem = safeList.getOrNull(page) ?: return@VerticalPager

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) {
                        if (!isTv) {
                            areControlsVisible = !areControlsVisible
                        } else if (!isLocked) {
                            togglePlayPause()
                        }
                    }
            ) {
                // Video Surface (Only attached to active page)
                if (page == pagerState.currentPage) {
                    val videoSurfaceModifier = when {
                        isTvDevice -> Modifier.fillMaxSize()
                        aspectMode == VideoAspectMode.RATIO_16_9 -> Modifier.fillMaxWidth().aspectRatio(16f / 9f)
                        aspectMode == VideoAspectMode.RATIO_4_3 -> Modifier.fillMaxWidth().aspectRatio(4f / 3f)
                        aspectMode == VideoAspectMode.ZOOM -> Modifier.fillMaxSize().graphicsLayer(scaleX = 1.24f, scaleY = 1.24f)
                        else -> Modifier.fillMaxSize()
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .clipToBounds(),
                        contentAlignment = Alignment.Center
                    ) {
                        if (useYouTubeWebEmbed && shortItem.movie.source.equals("youtube", ignoreCase = true)) {
                            YouTubeWebPlayerSurface(
                                videoId = shortItem.movie.id.ifBlank { shortItem.movie.detailPath },
                                isPlaying = isPlaying,
                                isMuted = isMuted,
                                seekRequestMs = ytShortSeekRequestMs,
                                onReady = { durMs ->
                                    isBuffering = false
                                    isFetchingStream = false
                                    if (durMs > 0L) durationMs = durMs
                                },
                                onProgress = { curMs, durMs ->
                                    if (!isSeeking) {
                                        currentPositionMs = curMs
                                        if (durMs > 0L) durationMs = durMs
                                    }
                                },
                                onBufferingChanged = { buf ->
                                    isBuffering = buf
                                },
                                onStatePlayingChanged = { playing ->
                                    isPlaying = playing
                                },
                                onEnded = {
                                    scope.launch {
                                        val nextIndex = pagerState.currentPage + 1
                                        if (nextIndex < safeList.size) {
                                            pagerState.animateScrollToPage(nextIndex)
                                        } else {
                                            isPlaying = false
                                            areControlsVisible = true
                                        }
                                    }
                                },
                                modifier = videoSurfaceModifier
                            )
                        } else {
                            AndroidView(
                                factory = { ctx ->
                                    PlayerView(ctx).apply {
                                        player = exoPlayer
                                        useController = false
                                        setShutterBackgroundColor(android.graphics.Color.BLACK)
                                        this.resizeMode = resizeMode
                                        keepScreenOn = true
                                    }
                                },
                                update = { pv ->
                                    pv.player = exoPlayer
                                    pv.resizeMode = resizeMode
                                },
                                modifier = videoSurfaceModifier
                            )
                        }
                    }
                }

                // Centered Buffering Spinner
                if (page == pagerState.currentPage && (isBuffering || isFetchingStream)) {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(48.dp),
                            color = ClayPalette.CoralPink,
                            strokeWidth = 3.4.dp
                        )
                    }
                } else if (page == pagerState.currentPage && streamUnavailableError != null) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black.copy(alpha = 0.65f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = Color(0xFF1F1B2E).copy(alpha = 0.95f),
                            shadowElevation = 8.dp
                        ) {
                            Text(
                                text = streamUnavailableError ?: "Stream not available",
                                color = Color.White,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 18.dp, vertical = 12.dp)
                            )
                        }
                    }
                }

                // Crisp Center Play / Pause Icon matching Flutter Shorts overlay
                AnimatedVisibility(
                    visible = page == pagerState.currentPage && !isFetchingStream && streamUnavailableError == null && (
                        if (!isTv) areControlsVisible && !isLocked
                        else (showPlayPauseIndicator || !isPlaying)
                    ),
                    enter = scaleIn() + fadeIn(),
                    exit = scaleOut() + fadeOut(),
                    modifier = Modifier.align(Alignment.Center)
                ) {
                    Box(
                        modifier = Modifier
                            .size(68.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null
                            ) {
                                togglePlayPause()
                                if (!isTv) areControlsVisible = true
                            }
                            .testTag("shorts_center_play_pause"),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                            contentDescription = if (isPlaying) "Pause" else "Play",
                            tint = Color.White,
                            modifier = Modifier.size(56.dp)
                        )
                    }
                }

                // Vertically Centered Right Action Rail (Flutter parity: Settings, Download, Aspect, Episodes)
                AnimatedVisibility(
                    visible = !isTv && areControlsVisible && !isLocked,
                    enter = fadeIn(),
                    exit = fadeOut(),
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .padding(end = 10.dp)
                ) {
                    val labelStyle = TextStyle(
                        fontFamily = NunitoFontFamily,
                        color = Color.White,
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Bold,
                        shadow = Shadow(color = Color.Black.copy(alpha = 0.55f), blurRadius = 4f)
                    )
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        // Settings
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { showSettingsDialog = true }
                                .padding(horizontal = 6.dp, vertical = 4.dp)
                                .testTag("shorts_action_settings")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Settings,
                                contentDescription = "Settings",
                                tint = Color.White,
                                modifier = Modifier.size(27.dp)
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(text = "Settings", style = labelStyle)
                        }

                        // Download
                        if (downloadedEpisodes.isEmpty()) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable {
                                        val currentItem = safeList.getOrNull(pagerState.currentPage)
                                        val activeItemMovie = currentItem?.movie ?: movie
                                        if (!isTv && onOpenDownloadPicker != null) {
                                            activity?.let { showSystemUI(it) }
                                            val epSeason = (currentItem?.season ?: selectedSeason).coerceAtLeast(1)
                                            val epNums = safeList.map { it.episode }.distinct().ifEmpty { listOf(currentItem?.episode ?: 1) }
                                            val activeDub = availableAudioTracks.firstOrNull { it.id == currentAudioTrackId }?.dub
                                            val existingSeason = detailedInfo?.seasons?.find { it.seasonNumber == epSeason }
                                            val seasonsArg = listOf(
                                                existingSeason?.copy(
                                                    maxEp = maxOf(existingSeason.maxEp, epNums.maxOrNull() ?: 1),
                                                    episodeNumbers = if (existingSeason.episodeNumbers.isNotEmpty()) existingSeason.episodeNumbers else epNums
                                                ) ?: com.example.data.model.SeasonInfo(
                                                    seasonNumber = epSeason,
                                                    maxEp = epNums.maxOrNull() ?: epNums.size,
                                                    episodeNumbers = epNums
                                                )
                                            )
                                            onOpenDownloadPicker(activeItemMovie, seasonsArg, epNums, epSeason, activeDub)
                                        } else {
                                            showDownloadDialog = true
                                        }
                                    }
                                    .padding(horizontal = 6.dp, vertical = 4.dp)
                                    .testTag("shorts_action_download")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Download,
                                    contentDescription = "Download",
                                    tint = Color.White,
                                    modifier = Modifier.size(27.dp)
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(text = "Download", style = labelStyle)
                            }
                        }

                        // Aspect
                        val aspectActive = aspectMode != VideoAspectMode.FIT
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { showAspectSheet = true }
                                .padding(horizontal = 6.dp, vertical = 4.dp)
                                .testTag("shorts_action_aspect")
                        ) {
                            Icon(
                                imageVector = Icons.Default.AspectRatio,
                                contentDescription = "Aspect",
                                tint = if (aspectActive) ClayPalette.CoralPink else Color.White,
                                modifier = Modifier.size(27.dp)
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(text = "Aspect", style = labelStyle)
                        }

                        // Episodes
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { showChooseEpisodeModal = true }
                                .padding(horizontal = 6.dp, vertical = 4.dp)
                                .testTag("shorts_action_episodes")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.FormatListBulleted,
                                contentDescription = "Episodes",
                                tint = Color.White,
                                modifier = Modifier.size(27.dp)
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(text = "Episodes", style = labelStyle)
                        }
                    }
                }

                // Floating Unlock Button when Screen is Locked (blocked on TV)
                AnimatedVisibility(
                    visible = !isTv && isLocked && areControlsVisible,
                    enter = fadeIn(),
                    exit = fadeOut(),
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .statusBarsPadding()
                        .padding(14.dp)
                ) {
                    IconButton(
                        onClick = {
                            isLocked = false
                            areControlsVisible = true
                        },
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.LockOpen,
                            contentDescription = "Unlock Screen",
                            tint = ClayPalette.CoralPink,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }

                // Bottom Overlay: Info + ClayThinSeekBar + Time Labels (NO dark gradient scrim, matching Flutter)
                AnimatedVisibility(
                    visible = !isTv && areControlsVisible && !isLocked,
                    enter = fadeIn(),
                    exit = fadeOut(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.BottomCenter)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .padding(start = 16.dp, end = 16.dp, bottom = 20.dp)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(end = 68.dp, bottom = 4.dp)
                        ) {
                            Text(
                                text = shortItem.title,
                                fontFamily = NunitoFontFamily,
                                color = Color.White,
                                fontSize = 17.sp,
                                fontWeight = FontWeight.ExtraBold,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                style = TextStyle(
                                    shadow = Shadow(color = Color.Black.copy(alpha = 0.54f), blurRadius = 6f)
                                )
                            )

                            Spacer(modifier = Modifier.height(3.dp))

                            val epNumber = shortItem.episode
                            val totalEpCount = safeList.size
                            val epSubtitle = if (totalEpCount > 1) {
                                "Episode $epNumber of $totalEpCount"
                            } else {
                                "Episode $epNumber"
                            }
                            Text(
                                text = epSubtitle,
                                fontFamily = NunitoFontFamily,
                                color = Color.White.copy(alpha = 0.9f),
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                style = TextStyle(
                                    shadow = Shadow(color = Color.Black.copy(alpha = 0.54f), blurRadius = 4f)
                                )
                            )

                            val detailSynopsis = (detailedInfo?.description?.ifBlank { null }
                                ?: shortItem.description.ifBlank { null }
                                ?: shortItem.movie.description.ifBlank { null }
                                ?: "").trim()
                            if (detailSynopsis.isNotEmpty()) {
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = detailSynopsis,
                                    fontFamily = NunitoFontFamily,
                                    color = Color.White.copy(alpha = 0.88f),
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    style = TextStyle(
                                        shadow = Shadow(color = Color.Black.copy(alpha = 0.54f), blurRadius = 4f)
                                    )
                                )
                            }
                        }

                        val safeTotalDuration = if (durationMs > 0) durationMs.coerceAtLeast(currentPositionMs) else currentPositionMs
                        val safePlayPosition = currentPositionMs.coerceAtMost(if (safeTotalDuration > 0) safeTotalDuration else Long.MAX_VALUE)

                        ClayThinSeekBar(
                            positionMs = safePlayPosition,
                            durationMs = safeTotalDuration,
                            compact = false,
                            onSeek = { targetMs ->
                                if (useYouTubeWebEmbed) {
                                    ytShortSeekRequestMs = targetMs
                                } else {
                                    exoPlayer.seekTo(targetMs)
                                }
                                currentPositionMs = targetMs
                            },
                            onSeekingChange = { seeking, targetMs ->
                                isSeeking = seeking
                                if (seeking) {
                                    currentPositionMs = targetMs
                                }
                            },
                            modifier = Modifier.fillMaxWidth()
                        )

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 6.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            val timeStyle = TextStyle(
                                fontFamily = NunitoFontFamily,
                                color = Color.White,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold,
                                shadow = Shadow(color = Color.Black.copy(alpha = 0.54f), blurRadius = 4f)
                            )
                            Text(
                                text = formatShortTime(safePlayPosition),
                                style = timeStyle
                            )
                            Text(
                                text = formatShortTime(safeTotalDuration),
                                style = timeStyle
                            )
                        }
                    }
                }
            }
        }

        // Shared helpers for Quality & Audio selection across TV Dialog and Mobile Clay Sheet
        val applyVideoQualitySelection: (String) -> Unit = { newQuality ->
            selectedQuality = newQuality
            userManualQualityOverride = newQuality
            saveQualityPreference(context, newQuality)
            val digits = extractResolutionHeight(newQuality)
            val currentItem = safeList.getOrNull(pagerState.currentPage)
            val matchedStream = if (digits.isNotBlank()) {
                currentEpisodeStreams.firstOrNull { s ->
                    val clean = extractResolutionHeight(s.resolution)
                    clean == digits || clean.contains(digits) || digits.contains(clean)
                }
            } else null
            val targetStream = matchedStream ?: currentEpisodeStreams.firstOrNull()
            if (targetStream != null && targetStream.url.isNotBlank()) {
                val currentPos = exoPlayer.currentPosition
                if (currentItem != null) {
                    val activeDub = availableAudioTracks.find { it.id == currentAudioTrackId && it.isDub }
                    val targetSubjId = activeDub?.dubSubjectId?.takeIf { it.isNotBlank() } ?: currentItem.movie.id
                    val cKey = "${targetSubjId}_${currentItem.season}_${currentItem.episode}"
                    streamCache[cKey] = CachedShortStream(targetStream.url, targetStream.format, currentEpisodeStreams, availableVideoQualities, newQuality, targetStream.headers)
                }
                val shortHeaders = when {
                    currentItem?.movie?.source.equals("youtube", ignoreCase = true) -> {
                        com.example.data.api.YouTubeApiClient.YOUTUBE_VIDEO_HEADERS
                    }
                    currentItem?.movie?.source.equals("lookr", ignoreCase = true) -> {
                        com.example.data.api.LookrApiClient.LOOKR_VIDEO_HEADERS
                    }
                    currentItem?.movie?.isKukuTvServer == true || currentItem?.movie?.source.equals("kukutv", ignoreCase = true) -> {
                        com.example.data.api.KukuTvApiClient.STREAM_HEADERS
                    }
                    else -> {
                        currentItem?.movie?.customHeaders ?: emptyMap()
                    }
                }
                val mediaSource = buildShortMediaSource(context, targetStream.url, targetStream.format, shortHeaders + targetStream.headers)
                exoPlayer.setMediaSource(mediaSource)
                exoPlayer.prepare()
                if (currentPos > 0) exoPlayer.seekTo(currentPos)
                exoPlayer.play()
            }
            val dim = (digits.toIntOrNull() ?: 1080).coerceAtMost(1080)
            val longSide = when {
                dim >= 1000 -> 2160
                dim >= 700 -> 1400
                dim >= 500 -> 1024
                dim >= 440 -> 900
                dim >= 300 -> 680
                else -> maxOf(480, dim * 2)
            }
            try {
                exoPlayer.trackSelectionParameters = exoPlayer.trackSelectionParameters
                    .buildUpon()
                    .setMaxVideoSize(longSide, longSide)
                    .setMinVideoSize(0, 0)
                    .build()
            } catch (_: Exception) {}
        }

        val applyAudioTrackSelection: (PlayerAudioTrack) -> Unit = { selectedAudio ->
            currentAudioTrackId = selectedAudio.id
            if (selectedAudio.isDub) {
                val effectiveSubjId = selectedAudio.dubSubjectId.ifBlank {
                    if (selectedAudio.label.contains("Original", ignoreCase = true)) movie.id else ""
                }
                if (effectiveSubjId.isNotBlank() || selectedAudio.dubDetailPath.isNotBlank()) {
                    scope.launch(Dispatchers.IO) {
                        try {
                            val currentItem = safeList.getOrNull(pagerState.currentPage)
                            val currentSeason = currentItem?.season ?: 1
                            val currentEp = currentItem?.episode ?: 1
                            val currentPos = exoPlayer.currentPosition

                            val dubResult = if (currentItem?.movie?.source.equals("lookr", ignoreCase = true)) {
                                val lookrStreams = com.example.data.api.LookrApiClient.fetchStreams(
                                    subjectId = effectiveSubjId,
                                    detailPath = selectedAudio.dubDetailPath,
                                    se = currentSeason,
                                    ep = currentEp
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
                                    isShort = true,
                                    season = currentSeason,
                                    episode = currentEp
                                )
                            }
                            val validStreams = dubResult.streams.filter { it.url.isNotBlank() }
                            val digits = extractResolutionHeight(selectedQuality)
                            val matched = validStreams.firstOrNull { s ->
                                val clean = s.resolution.split(",").firstOrNull()?.filter { it.isDigit() } ?: ""
                                digits.isNotBlank() && (clean.contains(digits) || digits.contains(clean))
                            } ?: dubResult.defaultStream?.takeIf { it.url.isNotBlank() } ?: validStreams.firstOrNull()

                            if (matched != null && matched.url.isNotBlank()) {
                                currentEpisodeStreams = validStreams
                                val cacheKey = "${effectiveSubjId}_${currentSeason}_${currentEp}"
                                val dubQualities = validStreams.map { formatResolutionDisplay(it.resolution) }.distinct().sortedByDescending { extractResolutionHeight(it).toIntOrNull() ?: 0 }
                                val matchedQuality = formatResolutionDisplay(matched.resolution)
                                streamCache[cacheKey] = CachedShortStream(matched.url, matched.format, validStreams, dubQualities, matchedQuality, matched.headers)
                                val dubHeaders = if (currentItem?.movie?.source.equals("lookr", ignoreCase = true)) {
                                    com.example.data.api.LookrApiClient.LOOKR_VIDEO_HEADERS
                                } else {
                                    currentItem?.movie?.customHeaders ?: emptyMap()
                                }
                                withContext(Dispatchers.Main) {
                                    val mediaSource = buildShortMediaSource(context, matched.url, matched.format, dubHeaders + matched.headers)
                                    exoPlayer.setMediaSource(mediaSource)
                                    exoPlayer.prepare()
                                    if (currentPos > 0) exoPlayer.seekTo(currentPos)
                                    exoPlayer.play()
                                }
                            } else {
                                withContext(Dispatchers.Main) {
                                    Toast.makeText(context, "Dub stream not available for this episode", Toast.LENGTH_SHORT).show()
                                }
                            }
                        } catch (e: Exception) {
                            Log.e("ShortsReelPlayer", "Error loading dub stream", e)
                        }
                    }
                }
            } else if (selectedAudio.groupIndex >= 0) {
                try {
                    val trackGroup = exoPlayer.currentTracks.groups[selectedAudio.groupIndex]
                    exoPlayer.trackSelectionParameters = exoPlayer.trackSelectionParameters
                        .buildUpon()
                        .setOverrideForType(
                            TrackSelectionOverride(
                                trackGroup.mediaTrackGroup,
                                listOf(selectedAudio.trackIndex)
                            )
                        )
                        .build()
                } catch (_: Exception) {}
            }
        }

        // TV SETTINGS MODAL DIALOG (Preserved for Android TV D-Pad UX)
        if (isTv && showSettingsDialog) {
            VideoAudioSettingsDialog(
                show = showSettingsDialog,
                onDismissRequest = { showSettingsDialog = false },
                videoResolutionOptions = availableVideoQualities,
                currentVideoQuality = selectedQuality,
                onVideoQualitySelected = applyVideoQualitySelection,
                availableAudioTracks = availableAudioTracks,
                currentAudioTrackId = currentAudioTrackId,
                onAudioTrackSelected = applyAudioTrackSelection
            )
        }

        // MOBILE FLOATING CLAY SETTINGS SHEET
        if (!isTv && showSettingsDialog) {
            val streamOptions = remember(currentEpisodeStreams) {
                currentEpisodeStreams
                    .filter { it.url.isNotBlank() && extractResolutionHeight(it.resolution).isNotBlank() }
                    .sortedByDescending { extractResolutionHeight(it.resolution).toIntOrNull() ?: 0 }
                    .distinctBy { extractResolutionHeight(it.resolution) }
            }
            val qualityLabels = remember(streamOptions, availableVideoQualities) {
                if (streamOptions.isNotEmpty()) {
                    streamOptions.map { "${extractResolutionHeight(it.resolution)}p" }
                } else {
                    availableVideoQualities.mapNotNull { q ->
                        val h = extractResolutionHeight(q).toIntOrNull()
                        if (h != null && h > 0) "${h}p" else null
                    }
                }
            }
            val activeQualityDigits = extractResolutionHeight(selectedQuality)
            val selectedQualityIdx = remember(qualityLabels, activeQualityDigits, selectedQuality) {
                qualityLabels.indexOfFirst { lbl ->
                    val d = lbl.filter { it.isDigit() }
                    (activeQualityDigits.isNotBlank() && d == activeQualityDigits) || lbl.equals(selectedQuality, ignoreCase = true)
                }.coerceAtLeast(0)
            }
            val dubLabels = remember(availableAudioTracks) {
                availableAudioTracks.map { it.label }.ifEmpty { listOf("Original Audio") }
            }
            val selectedDubIdx = remember(availableAudioTracks, currentAudioTrackId) {
                availableAudioTracks.indexOfFirst { it.id == currentAudioTrackId }.coerceAtLeast(0)
            }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.48f))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) { showSettingsDialog = false },
                contentAlignment = Alignment.BottomCenter
            ) {
                ClayShortsSettingsSheet(
                    qualityLabels = qualityLabels,
                    selectedQualityIndex = selectedQualityIdx,
                    onSelectQualityIndex = { idx ->
                        val chosenLabel = qualityLabels.getOrNull(idx)
                        val mappedDisplay = if (chosenLabel != null) {
                            availableVideoQualities.firstOrNull {
                                extractResolutionHeight(it) == chosenLabel.filter { ch -> ch.isDigit() }
                            } ?: chosenLabel
                        } else selectedQuality
                        applyVideoQualitySelection(mappedDisplay)
                    },
                    dubLabels = dubLabels,
                    selectedDubIndex = selectedDubIdx,
                    onSelectDubIndex = { idx ->
                        availableAudioTracks.getOrNull(idx)?.let { applyAudioTrackSelection(it) }
                    },
                    onDismiss = { showSettingsDialog = false }
                )
            }
        }

        // MOBILE FLOATING CLAY ASPECT RATIO SHEET
        if (!isTv && showAspectSheet) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.48f))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) { showAspectSheet = false },
                contentAlignment = Alignment.BottomCenter
            ) {
                ClayShortsAspectSheet(
                    activeMode = aspectMode,
                    onSelectMode = { mode ->
                        aspectMode = mode
                        showAspectSheet = false
                    },
                    onDismiss = { showAspectSheet = false }
                )
            }
        }

        // CHOOSE EPISODE FLOATING CLAY SHEET (Flutter parity: Lavender floating card, 44x5 handle, ClayEpisodesPickerContent)
        if (showChooseEpisodeModal) {
            val clay = ClayTheme.colors
            val sheetBg = if (clay.isDark) clay.surfaceElevated else ClayPalette.PlayerLavender
            val handleColor = if (clay.isDark) clay.textMuted.copy(alpha = 0.45f) else Color(0xFFB7AEDF)
            val episodeNums = remember(safeList) { safeList.map { it.episode } }
            val currentEpNum = safeList.getOrNull(pagerState.currentPage)?.episode ?: 1

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.48f))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) { showChooseEpisodeModal = false },
                contentAlignment = Alignment.BottomCenter
            ) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = sheetBg,
                    shadowElevation = 20.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(start = 12.dp, end = 12.dp, bottom = 16.dp)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) {}
                        .testTag("shorts_episodes_sheet")
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 14.dp, end = 14.dp, top = 10.dp, bottom = 14.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Box(
                            modifier = Modifier
                                .width(44.dp)
                                .height(5.dp)
                                .clip(RoundedCornerShape(999.dp))
                                .background(handleColor)
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        ClayEpisodesPickerContent(
                            seasons = emptyList(),
                            selectedSeason = 1,
                            onSelectSeason = {},
                            episodeNumbers = episodeNums,
                            selectedEpisode = currentEpNum,
                            crossAxisCount = 5,
                            pageSize = 25,
                            onSelectEpisode = { epNum ->
                                val targetIdx = safeList.indexOfFirst { it.episode == epNum }
                                if (targetIdx >= 0) {
                                    scope.launch { pagerState.scrollToPage(targetIdx) }
                                }
                                showChooseEpisodeModal = false
                            }
                        )
                    }
                }
            }
        }

        // DOWNLOAD QUALITY & EPISODE DIALOG
        if (showDownloadDialog) {
            val currentItem = safeList.getOrNull(pagerState.currentPage)
            val activeDub = availableAudioTracks.find { it.id == currentAudioTrackId }
            val activeItemMovie = currentItem?.movie ?: movie
            val epSeason = (currentItem?.season ?: selectedSeason).coerceAtLeast(1)
            val epNumber = currentItem?.episode ?: 1
            DownloadQualityDialog(
                show = true,
                movieTitle = activeItemMovie.title.ifBlank { movie.title },
                currentDubLabel = activeDub?.label ?: "",
                availableStreams = currentEpisodeStreams,
                isSeriesOrShorts = true,
                availableSeasons = listOf(epSeason),
                seasonEpisodesMap = mapOf(epSeason to safeList.map { it.episode }.distinct()),
                currentSeason = epSeason,
                currentEpisode = epNumber,
                isShortsPlayer = true,
                onDismissRequest = { showDownloadDialog = false },
                onDownloadConfirmed = { quality, downloadUrl ->
                    val finalUrl = downloadUrl.ifBlank {
                        activePlayingStreamUrl.ifBlank { currentItem?.directStreamUrl ?: "" }
                    }
                    MovieDownloadManager.getInstance(context).startDownload(
                        movie = activeItemMovie,
                        quality = quality,
                        downloadUrl = finalUrl,
                        dubLabel = activeDub?.label ?: "",
                        seasonNumber = epSeason,
                        episodeNumber = epNumber,
                        isSeries = true
                    )
                    Toast.makeText(
                        context,
                        "Download started: ${activeItemMovie.title} Ep $epNumber ($quality)",
                        Toast.LENGTH_SHORT
                    ).show()
                },
                onBatchDownloadConfirmed = { quality, downloadUrl, selectedEps ->
                    val dm = MovieDownloadManager.getInstance(context)
                    selectedEps.forEach { (sNum, epNum) ->
                        val finalUrl = if (sNum == epSeason && epNum == epNumber) {
                            downloadUrl.ifBlank {
                                activePlayingStreamUrl.ifBlank { currentItem?.directStreamUrl ?: "" }
                            }
                        } else ""
                        dm.startDownload(
                            movie = activeItemMovie,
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
                        "Download started: ${activeItemMovie.title} Ep ${selectedEps.firstOrNull()?.second ?: epNumber} ($quality)"
                    }
                    Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                }
            )
        }
    }
}
