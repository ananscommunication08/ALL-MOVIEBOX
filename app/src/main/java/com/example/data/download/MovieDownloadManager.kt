package com.example.data.download

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.util.Log
import android.util.Xml
import org.xmlpull.v1.XmlPullParser
import java.io.StringReader
import java.nio.ByteBuffer
import kotlin.math.ceil
import com.example.data.api.FreeReelsApiClient
import com.example.data.api.LookrApiClient
import com.example.data.api.MovieBoxApiClient
import com.example.data.api.StoryTvApiClient
import com.example.data.api.VskitShortsApiClient
import com.example.data.model.DownloadedSongItem
import com.example.data.model.MovieItem
import com.example.data.model.SaavnSongItem
import com.example.data.music.MusicDownloadManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.ConnectionPool
import okhttp3.Dispatcher
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.RandomAccessFile
import java.net.URI
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicReference

private const val TAG = "MovieDownloadManager"
private const val DOWNLOAD_USER_AGENT =
    "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/152.0.0.0 Safari/537.36"
private const val REFERER_MOVIEBOX = "https://movieboxph.org/"
private const val ORIGIN_MOVIEBOX = "https://movieboxph.org"
private const val REFERER_VSKIT = "https://vskit.online/"
private const val ORIGIN_VSKIT = "https://vskit.online"

enum class DownloadTaskMediaType {
    MOVIE,
    EPISODES,
    SHORTS,
    MUSIC
}

data class EpisodeDownloadRequest(
    val seasonNumber: Int,
    val episodeNumber: Int,
    val url: String = "",
    val expectedBytes: Long = 0L
)

data class DownloadTaskUi(
    val groupId: String,
    val movieId: String,
    val title: String,
    val subtitle: String = "",
    val coverUrl: String,
    val backdropUrl: String,
    val quality: String,
    val mediaType: DownloadTaskMediaType,
    val source: String = "",
    val detailPath: String = "",
    val subjectType: Int = 1,
    val isShort: Boolean = false,
    val isSeries: Boolean = false,
    val dubLabel: String = "",
    val status: DownloadStatus,
    val progress: Float,
    val downloadedBytes: Long,
    val totalBytes: Long,
    val speedFormatted: String,
    val totalCount: Int,
    val completedCount: Int,
    val seasonNumber: Int = 0,
    val firstEpisodeNumber: Int = 0,
    val createdAt: Long = 0L,
    val errorMessage: String? = null,
    val musicSong: DownloadedSongItem? = null,
    val episodes: List<DownloadItem> = emptyList()
)

class MovieDownloadManager private constructor(private val context: Context) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val db = AppDatabase.getDatabase(context)
    private val dao = db.downloadDao()

    private val okHttpClient = OkHttpClient.Builder()
        .dispatcher(Dispatcher().apply {
            maxRequests = 96
            maxRequestsPerHost = 32
        })
        .connectionPool(ConnectionPool(32, 5, TimeUnit.MINUTES))
        .retryOnConnectionFailure(true)
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    private val musicManager by lazy { MusicDownloadManager.getInstance(context) }

    private val activeJobs = ConcurrentHashMap<String, Job>()
    private val groupWorkerJobs = ConcurrentHashMap<String, Job>()
    private val pausedItemIds = ConcurrentHashMap.newKeySet<String>()
    private val pausedGroupIds = ConcurrentHashMap.newKeySet<String>()

    private val _downloads = MutableStateFlow<List<DownloadItem>>(emptyList())
    val downloads: StateFlow<List<DownloadItem>> = _downloads.asStateFlow()

    val groupedTasks: StateFlow<List<DownloadTaskUi>> = combine(
        _downloads,
        musicManager.downloadedSongs,
        musicManager.activeDownloads,
        musicManager.activeSongMeta
    ) { items, songs, activeMusic, activeMusicMeta ->
        buildGroupedTasks(items, songs, activeMusic, activeMusicMeta)
    }.stateIn(scope, SharingStarted.Eagerly, emptyList())

    init {
        // Observe downloads from database
        scope.launch {
            dao.getAllDownloads().collect { list ->
                _downloads.value = list
            }
        }
        // Scan completed downloads into phone Gallery on startup
        scope.launch {
            delay(2000)
            try {
                val completed = dao.getCompletedDownloads()
                for (item in completed) {
                    val targetFile = File(item.localFilePath)
                    if (targetFile.exists() && targetFile.length() > 0) {
                        exportVideoToGallery(targetFile, item)
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "Failed scanning existing downloads to gallery: ${e.message}")
            }
        }
    }

    /**
     * Start or queue a download for a movie, series episode, or short video
     */
    fun startDownload(
        movie: MovieItem,
        quality: String,
        downloadUrl: String,
        dubLabel: String = "",
        seasonNumber: Int = 0,
        episodeNumber: Int = 0,
        isSeries: Boolean = false
    ) {
        val safeMovieId = movie.id.replace(Regex("[^a-zA-Z0-9_-]"), "_").ifBlank { "media_${System.currentTimeMillis()}" }
        val safeQuality = quality.filter { it.isLetterOrDigit() }.ifBlank { "720p" }
        val downloadId = if (isSeries && (seasonNumber > 0 || episodeNumber > 0)) {
            "${safeMovieId}_s${seasonNumber}e${episodeNumber}_${safeQuality}"
        } else {
            "${safeMovieId}_${safeQuality}"
        }

        pausedItemIds.remove(downloadId)

        scope.launch {
            val existing = dao.getDownloadById(downloadId)
            if (existing != null && existing.status == DownloadStatus.COMPLETED) {
                val targetFile = File(existing.localFilePath)
                if (targetFile.exists() && targetFile.length() > 0) {
                    return@launch
                }
            }

            val moviesDir = context.getExternalFilesDir(Environment.DIRECTORY_MOVIES)
                ?: File(context.filesDir, "movies")
            if (!moviesDir.exists()) {
                moviesDir.mkdirs()
            }

            val safeFileName = if (isSeries && (seasonNumber > 0 || episodeNumber > 0)) {
                "${safeMovieId}_s${seasonNumber}e${episodeNumber}_${safeQuality}.mp4"
            } else {
                "${safeMovieId}_${safeQuality}.mp4"
            }
            val targetFile = File(moviesDir, safeFileName)
            val tempFile = File(moviesDir, "$safeFileName.download")

            val item = DownloadItem(
                id = downloadId,
                movieId = movie.id,
                title = movie.title,
                coverUrl = movie.coverUrl,
                backdropUrl = movie.backdropUrl,
                quality = quality,
                downloadUrl = downloadUrl.trim(),
                localFilePath = targetFile.absolutePath,
                totalBytes = 0L,
                downloadedBytes = 0L,
                progress = 0f,
                speedFormatted = "Starting...",
                status = DownloadStatus.DOWNLOADING,
                errorMessage = null,
                dubLabel = dubLabel,
                seasonNumber = seasonNumber,
                episodeNumber = episodeNumber,
                isSeries = isSeries,
                createdAt = System.currentTimeMillis(),
                taskGroupId = downloadId,
                source = movie.source,
                detailPath = movie.detailPath,
                subjectType = movie.subjectType,
                isShort = movie.isShort || movie.isShortsContent,
                groupTotalCount = 1,
                displayTitle = if (isSeries && seasonNumber > 0 && episodeNumber > 0) {
                    "${movie.title} • S$seasonNumber E$episodeNumber"
                } else {
                    movie.title
                }
            )

            dao.insertOrUpdate(item)
            DownloadForegroundService.start(context)
            launchDownloadJob(item, tempFile, targetFile)
        }
    }

    /**
     * Queue a grouped movie, shorts, or multi-episode series download (matches Flutter DownloadManager).
     */
    fun startBatchGroupedDownload(
        movie: MovieItem,
        quality: String,
        dubLabel: String = "",
        source: String = movie.source,
        detailPath: String = movie.detailPath,
        subjectType: Int = movie.subjectType,
        isShort: Boolean = movie.isShort || movie.isShortsContent,
        isSeries: Boolean = movie.isSeries,
        displayTitle: String = movie.title,
        groupId: String,
        episodes: List<EpisodeDownloadRequest>
    ) {
        if (episodes.isEmpty()) return
        val safeMovieId = movie.id.replace(Regex("[^a-zA-Z0-9_-]"), "_").ifBlank { "media_${System.currentTimeMillis()}" }
        val safeQuality = quality.filter { it.isLetterOrDigit() }.ifBlank { "720p" }
        val cleanGroupId = groupId.ifBlank { "${safeMovieId}_${safeQuality}_${System.currentTimeMillis()}" }
        pausedGroupIds.remove(cleanGroupId)

        scope.launch {
            val moviesDir = context.getExternalFilesDir(Environment.DIRECTORY_MOVIES)
                ?: File(context.filesDir, "movies")
            if (!moviesDir.exists()) moviesDir.mkdirs()

            val now = System.currentTimeMillis()
            val totalCount = episodes.size
            val sortedEpisodes = episodes.sortedWith(compareBy({ it.seasonNumber }, { it.episodeNumber }))

            for ((idx, epReq) in sortedEpisodes.withIndex()) {
                val downloadId = if (isSeries || sortedEpisodes.size > 1 || epReq.seasonNumber > 0 || epReq.episodeNumber > 0) {
                    "${cleanGroupId}_s${epReq.seasonNumber}e${epReq.episodeNumber}"
                } else {
                    cleanGroupId
                }
                pausedItemIds.remove(downloadId)

                val existing = dao.getDownloadById(downloadId)
                if (existing != null && existing.status == DownloadStatus.COMPLETED && File(existing.localFilePath).let { it.exists() && it.length() > 0 }) {
                    dao.update(
                        existing.copy(
                            taskGroupId = cleanGroupId,
                            groupTotalCount = totalCount,
                            displayTitle = displayTitle,
                            source = source,
                            detailPath = detailPath,
                            subjectType = subjectType,
                            isShort = isShort
                        )
                    )
                    continue
                }

                val safeFileName = if (isSeries || sortedEpisodes.size > 1 || epReq.seasonNumber > 0 || epReq.episodeNumber > 0) {
                    "${safeMovieId}_s${epReq.seasonNumber}e${epReq.episodeNumber}_${safeQuality}.mp4"
                } else {
                    "${safeMovieId}_${safeQuality}.mp4"
                }
                val targetFile = File(moviesDir, safeFileName)

                val item = DownloadItem(
                    id = downloadId,
                    movieId = movie.id,
                    title = movie.title,
                    coverUrl = movie.coverUrl,
                    backdropUrl = movie.backdropUrl,
                    quality = quality,
                    downloadUrl = epReq.url.trim(),
                    localFilePath = targetFile.absolutePath,
                    totalBytes = epReq.expectedBytes.coerceAtLeast(0L),
                    downloadedBytes = 0L,
                    progress = 0f,
                    speedFormatted = "",
                    status = DownloadStatus.PENDING,
                    errorMessage = null,
                    dubLabel = dubLabel,
                    seasonNumber = epReq.seasonNumber,
                    episodeNumber = epReq.episodeNumber,
                    isSeries = isSeries || sortedEpisodes.size > 1,
                    createdAt = now + idx,
                    taskGroupId = cleanGroupId,
                    source = source,
                    detailPath = detailPath,
                    subjectType = subjectType,
                    isShort = isShort,
                    groupTotalCount = totalCount,
                    completedAt = 0L,
                    displayTitle = displayTitle
                )
                dao.insertOrUpdate(item)
            }

            DownloadForegroundService.start(context)
            launchGroupWorker(cleanGroupId)
        }
    }

    fun pauseGroup(groupId: String) {
        if (groupId.startsWith("music_")) return
        pausedGroupIds.add(groupId)
        groupWorkerJobs.remove(groupId)?.cancel()

        scope.launch {
            val groupItems = dao.getDownloadsByGroupId(groupId).ifEmpty {
                listOfNotNull(dao.getDownloadById(groupId))
            }
            for (item in groupItems) {
                pausedItemIds.add(item.id)
                activeJobs.remove(item.id)?.cancel()
                if (item.status != DownloadStatus.COMPLETED) {
                    val tempFile = File("${item.localFilePath}.download")
                    val currentBytes = if (tempFile.exists()) tempFile.length() else item.downloadedBytes
                    val progress = if (item.totalBytes > 0) {
                        (currentBytes.toFloat() / item.totalBytes).coerceIn(0f, 1f)
                    } else {
                        item.progress
                    }
                    dao.update(
                        item.copy(
                            status = DownloadStatus.PAUSED,
                            speedFormatted = "",
                            errorMessage = null,
                            downloadedBytes = currentBytes,
                            progress = progress
                        )
                    )
                }
            }
        }
    }

    fun resumeGroup(groupId: String) {
        if (groupId.startsWith("music_")) return
        pausedGroupIds.remove(groupId)
        scope.launch {
            val groupItems = dao.getDownloadsByGroupId(groupId)
            if (groupItems.isEmpty()) {
                resumeDownload(groupId)
                return@launch
            }
            if (groupItems.size == 1 && groupItems.first().id.contains("_all_in_one_")) {
                resumeDownload(groupItems.first().id)
                return@launch
            }
            for (item in groupItems) {
                pausedItemIds.remove(item.id)
                if (item.status == DownloadStatus.PAUSED || item.status == DownloadStatus.FAILED) {
                    dao.update(
                        item.copy(
                            status = DownloadStatus.PENDING,
                            speedFormatted = "",
                            errorMessage = null
                        )
                    )
                }
            }
            DownloadForegroundService.start(context)
            launchGroupWorker(groupId)
        }
    }

    fun deleteGroup(groupId: String) {
        if (groupId.startsWith("music_active_")) {
            musicManager.deleteDownloadedSong(groupId.removePrefix("music_active_"))
            return
        }
        if (groupId.startsWith("music_")) {
            musicManager.deleteDownloadedSong(groupId.removePrefix("music_"))
            return
        }
        pausedGroupIds.add(groupId)
        groupWorkerJobs.remove(groupId)?.cancel()
        scope.launch {
            val groupItems = dao.getDownloadsByGroupId(groupId).ifEmpty {
                listOfNotNull(dao.getDownloadById(groupId))
            }
            for (item in groupItems) {
                pausedItemIds.remove(item.id)
                activeJobs.remove(item.id)?.cancel()
                deleteItemFiles(item)
            }
            dao.deleteByGroupId(groupId)
            dao.deleteById(groupId)
        }
    }

    suspend fun getCompletedEpisodesForGroup(groupId: String, movieId: String): List<DownloadItem> = withContext(Dispatchers.IO) {
        val byGroup = if (groupId.isNotBlank()) dao.getDownloadsByGroupId(groupId) else emptyList()
        val list = byGroup.ifEmpty {
            if (movieId.isNotBlank()) dao.getDownloadsForMovie(movieId) else emptyList()
        }
        list.filter {
            it.status == DownloadStatus.COMPLETED &&
                it.localFilePath.isNotBlank() &&
                File(it.localFilePath).let { f -> f.exists() && f.length() > 0L }
        }.sortedWith(compareBy({ it.seasonNumber }, { it.episodeNumber }))
    }

    private val probedByteSizeCache = ConcurrentHashMap<String, Long>()
    private val minValidMediaBytes = 65_536L

    private fun parseIso8601DurationSeconds(raw: String): Double {
        val m = Regex("""^P(?:(\d+)D)?(?:T(?:(\d+)H)?(?:(\d+)M)?(?:([\d.]+)S)?)?$""", RegexOption.IGNORE_CASE)
            .find(raw.trim()) ?: return 0.0
        val days = m.groupValues[1].toDoubleOrNull() ?: 0.0
        val hours = m.groupValues[2].toDoubleOrNull() ?: 0.0
        val mins = m.groupValues[3].toDoubleOrNull() ?: 0.0
        val secs = m.groupValues[4].toDoubleOrNull() ?: 0.0
        return days * 86400.0 + hours * 3600.0 + mins * 60.0 + secs
    }

    private fun fallbackBitrateForResolution(resolution: Int): Long = when {
        resolution >= 4320 -> 16_000_000L
        resolution >= 2160 -> 8_500_000L
        resolution >= 1440 -> 4_500_000L
        resolution >= 1080 -> 2_000_000L
        resolution >= 720 -> 1_150_000L
        resolution >= 540 -> 750_000L
        resolution >= 480 -> 600_000L
        else -> 400_000L
    }

    suspend fun probeStreamByteSize(
        url: String,
        bandwidth: Long = 0L,
        resolution: Int = 720,
        durationSec: Long = 0L,
        headers: Map<String, String> = emptyMap()
    ): Long = withContext(Dispatchers.IO) {
        val trimmed = url.trim()
        if (trimmed.isBlank()) return@withContext 0L
        val cacheKey = "$trimmed|$resolution"
        probedByteSizeCache[cacheKey]?.let { if (it >= minValidMediaBytes) return@withContext it }
        try {
            if (trimmed.contains(".mpd", ignoreCase = true)) {
                val mpdText = fetchTextWithFallback(trimmed, headers)
                var totalDurationSec = if (durationSec > 0L) durationSec.toDouble() else 0.0
                var matchedVideoBw = 0L
                var nearestVideoBw = 0L
                var nearestDiff = Int.MAX_VALUE
                var audioBw = 0L
                if (!mpdText.isNullOrBlank()) {
                    val durRaw = Regex("""mediaPresentationDuration="([^"]+)"""", RegexOption.IGNORE_CASE)
                        .find(mpdText)?.groupValues?.get(1).orEmpty()
                    if (durRaw.isNotBlank()) {
                        val parsedDur = parseIso8601DurationSeconds(durRaw)
                        if (parsedDur > 0.0) totalDurationSec = parsedDur
                    }
                    val adaptRegex = Regex("""<AdaptationSet\b[^>]*>[\s\S]*?</AdaptationSet>""", RegexOption.IGNORE_CASE)
                    val repRegex = Regex("""<Representation\b([^>]*)/?>""", RegexOption.IGNORE_CASE)
                    val bwRegex = Regex("""\bbandwidth="(\d+)"""", RegexOption.IGNORE_CASE)
                    val hRegex = Regex("""\bheight="(\d+)"""", RegexOption.IGNORE_CASE)
                    val wRegex = Regex("""\bwidth="(\d+)"""", RegexOption.IGNORE_CASE)
                    adaptRegex.findAll(mpdText).forEach { am ->
                        val block = am.value
                        val lowerBlock = block.lowercase()
                        val isAudio = lowerBlock.contains("audio") && !lowerBlock.contains("video/")
                        repRegex.findAll(block).forEach { rm ->
                            val attrs = rm.groupValues[1]
                            val bw = bwRegex.find(attrs)?.groupValues?.get(1)?.toLongOrNull() ?: 0L
                            if (bw <= 0L) return@forEach
                            if (isAudio) {
                                if (audioBw == 0L || bw < audioBw) audioBw = bw
                                return@forEach
                            }
                            val h = hRegex.find(attrs)?.groupValues?.get(1)?.toIntOrNull() ?: 0
                            val w = wRegex.find(attrs)?.groupValues?.get(1)?.toIntOrNull() ?: 0
                            val shortSide = if (w > 0 && h > 0) minOf(w, h) else h
                            if (shortSide <= 0) return@forEach
                            if (resolution > 0 && shortSide == resolution && bw > matchedVideoBw) {
                                matchedVideoBw = bw
                            }
                            val diff = kotlin.math.abs(shortSide - resolution)
                            if (diff < nearestDiff || (diff == nearestDiff && bw > nearestVideoBw)) {
                                nearestDiff = diff
                                nearestVideoBw = bw
                            }
                        }
                    }
                    if (matchedVideoBw == 0L && nearestVideoBw == 0L) {
                        repRegex.findAll(mpdText).forEach { rm ->
                            val attrs = rm.groupValues[1]
                            val bw = bwRegex.find(attrs)?.groupValues?.get(1)?.toLongOrNull() ?: 0L
                            val h = hRegex.find(attrs)?.groupValues?.get(1)?.toIntOrNull() ?: 0
                            val w = wRegex.find(attrs)?.groupValues?.get(1)?.toIntOrNull() ?: 0
                            if (bw <= 0L || h <= 0) return@forEach
                            val shortSide = if (w > 0) minOf(w, h) else h
                            if (resolution > 0 && shortSide == resolution && bw > matchedVideoBw) {
                                matchedVideoBw = bw
                            }
                            val diff = kotlin.math.abs(shortSide - resolution)
                            if (diff < nearestDiff || (diff == nearestDiff && bw > nearestVideoBw)) {
                                nearestDiff = diff
                                nearestVideoBw = bw
                            }
                        }
                    }
                }
                val totalBps = when {
                    matchedVideoBw > 0L -> matchedVideoBw + audioBw
                    nearestVideoBw > 0L && nearestDiff <= 120 -> nearestVideoBw + audioBw
                    else -> fallbackBitrateForResolution(resolution)
                }
                val est = if (totalDurationSec > 0.0) ((totalDurationSec * totalBps) / 8.0).toLong() else 0L
                if (est >= minValidMediaBytes) {
                    probedByteSizeCache[cacheKey] = est
                    return@withContext est
                }
                return@withContext 0L
            }

            if (isHlsUrl(trimmed)) {
                val masterText = fetchTextWithFallback(trimmed, headers)
                if (masterText.isNullOrBlank()) {
                    if (durationSec > 0L) {
                        val est = ((durationSec * fallbackBitrateForResolution(resolution)) / 8.0).toLong()
                        if (est >= minValidMediaBytes) {
                            probedByteSizeCache[cacheKey] = est
                            return@withContext est
                        }
                    }
                    return@withContext 0L
                }
                var mediaUrl = trimmed
                var mediaContent = masterText
                var resolvedBw = bandwidth

                if (masterText.contains("#EXT-X-STREAM-INF")) {
                    val lines = masterText.lines()
                    var chosenUri: String? = null
                    var chosenBw = 0L
                    var fallbackUri: String? = null
                    var fallbackBw = 0L
                    var idx = 0
                    while (idx < lines.size) {
                        val line = lines[idx].trim()
                        if (line.startsWith("#EXT-X-STREAM-INF")) {
                            val bw = Regex("BANDWIDTH=(\\d+)").find(line)?.groupValues?.get(1)?.toLongOrNull() ?: 0L
                            val res = Regex("RESOLUTION=\\d+x(\\d+)").find(line)?.groupValues?.get(1)?.toIntOrNull() ?: 0
                            var nextUri = ""
                            var j = idx + 1
                            while (j < lines.size) {
                                val cand = lines[j].trim()
                                if (cand.isNotBlank() && !cand.startsWith("#")) {
                                    nextUri = cand
                                    break
                                }
                                j++
                            }
                            if (nextUri.isNotBlank()) {
                                if (bw >= fallbackBw) {
                                    fallbackBw = bw
                                    fallbackUri = nextUri
                                }
                                if (resolution > 0 && res == resolution) {
                                    chosenUri = nextUri
                                    chosenBw = bw
                                }
                            }
                        }
                        idx++
                    }
                    val targetRel = chosenUri ?: fallbackUri
                    val targetBw = if (chosenBw > 0L) chosenBw else fallbackBw
                    if (targetBw > 0L) resolvedBw = targetBw
                    if (!targetRel.isNullOrBlank()) {
                        mediaUrl = resolveUrl(trimmed, targetRel)
                        mediaContent = fetchTextWithFallback(mediaUrl, headers) ?: mediaContent
                    }
                }

                var totalDurationSec = 0.0
                val segments = mutableListOf<String>()
                mediaContent.lines().forEach { raw ->
                    val line = raw.trim()
                    if (line.startsWith("#EXTINF:")) {
                        val durStr = line.removePrefix("#EXTINF:").substringBefore(",").trim()
                        totalDurationSec += durStr.toDoubleOrNull() ?: 0.0
                    } else if (line.isNotBlank() && !line.startsWith("#")) {
                        segments.add(resolveUrl(mediaUrl, line))
                    }
                }
                if (totalDurationSec <= 0.0 && durationSec > 0L) {
                    totalDurationSec = durationSec.toDouble()
                }

                if (totalDurationSec > 0.0 && resolvedBw > 0L) {
                    val est = ((totalDurationSec * resolvedBw) / 8.0).toLong()
                    if (est >= minValidMediaBytes) {
                        probedByteSizeCache[cacheKey] = est
                        return@withContext est
                    }
                }
                if (segments.isNotEmpty()) {
                    val segLen = probeDirectContentLength(segments.first(), headers)
                    if (segLen > 0L) {
                        val est = segLen * segments.size
                        if (est >= minValidMediaBytes) {
                            probedByteSizeCache[cacheKey] = est
                            return@withContext est
                        }
                    }
                }
                if (totalDurationSec > 0.0) {
                    val est = ((totalDurationSec * fallbackBitrateForResolution(resolution)) / 8.0).toLong()
                    if (est >= minValidMediaBytes) {
                        probedByteSizeCache[cacheKey] = est
                        return@withContext est
                    }
                }
                return@withContext 0L
            }

            val directLen = probeDirectContentLength(trimmed, headers)
            if (directLen >= minValidMediaBytes) {
                probedByteSizeCache[cacheKey] = directLen
                return@withContext directLen
            }
            if (durationSec > 0L) {
                val est = ((durationSec * fallbackBitrateForResolution(resolution)) / 8.0).toLong()
                if (est >= minValidMediaBytes) {
                    probedByteSizeCache[cacheKey] = est
                    return@withContext est
                }
            }
            return@withContext 0L
        } catch (_: Exception) {
            if (durationSec > 0L) {
                val est = ((durationSec * fallbackBitrateForResolution(resolution)) / 8.0).toLong()
                if (est >= minValidMediaBytes) return@withContext est
            }
            return@withContext 0L
        }
    }

    private fun fetchTextWithFallback(url: String, extraHeaders: Map<String, String>): String? {
        val resp = executeWithHeaderFallback(url, 0L, extraHeaders)
        return try {
            if (resp.isSuccessful) resp.body?.string() else null
        } finally {
            resp.close()
        }
    }

    private fun probeDirectContentLength(url: String, extraHeaders: Map<String, String>): Long {
        val isMovieBox = url.contains("moviebox") || url.contains("box") || url.contains("freshext")
        val isVskit = url.contains("vskit.online") || url.contains("msacdn")
        val referer = extraHeaders["Referer"] ?: extraHeaders["referer"]
            ?: when {
                isVskit -> REFERER_VSKIT
                isMovieBox -> REFERER_MOVIEBOX
                else -> null
            }
        val origin = extraHeaders["Origin"] ?: extraHeaders["origin"]
            ?: when {
                isVskit -> ORIGIN_VSKIT
                isMovieBox -> ORIGIN_MOVIEBOX
                else -> null
            }

        try {
            val headBuilder = Request.Builder()
                .url(url)
                .head()
                .addHeader("User-Agent", DOWNLOAD_USER_AGENT)
                .addHeader("Accept", "*/*")
            extraHeaders.forEach { (k, v) -> headBuilder.header(k, v) }
            if (referer != null) headBuilder.header("Referer", referer)
            if (origin != null) headBuilder.header("Origin", origin)
            okHttpClient.newCall(headBuilder.build()).execute().use { resp ->
                if (resp.isSuccessful) {
                    val len = resp.header("Content-Length")?.toLongOrNull() ?: 0L
                    if (len >= minValidMediaBytes) return len
                }
            }
        } catch (_: Exception) {}

        try {
            val rangeBuilder = Request.Builder()
                .url(url)
                .get()
                .addHeader("User-Agent", DOWNLOAD_USER_AGENT)
                .addHeader("Accept", "*/*")
                .addHeader("Range", "bytes=0-0")
            extraHeaders.forEach { (k, v) -> rangeBuilder.header(k, v) }
            if (referer != null) rangeBuilder.header("Referer", referer)
            if (origin != null) rangeBuilder.header("Origin", origin)
            okHttpClient.newCall(rangeBuilder.build()).execute().use { resp ->
                if (resp.isSuccessful || resp.code == 206) {
                    val contentRange = resp.header("Content-Range") ?: ""
                    val total = Regex("bytes\\s+\\d+-\\d+/(\\d+)").find(contentRange)?.groupValues?.get(1)?.toLongOrNull() ?: 0L
                    if (total >= minValidMediaBytes) return total
                }
            }
        } catch (_: Exception) {}

        return 0L
    }

    private fun launchGroupWorker(groupId: String) {
        groupWorkerJobs[groupId]?.cancel()
        val job = scope.launch {
            try {
                while (isActive && !pausedGroupIds.contains(groupId)) {
                    val groupItems = dao.getDownloadsByGroupId(groupId)
                        .sortedWith(compareBy({ it.seasonNumber }, { it.episodeNumber }))
                    val nextItem = groupItems.firstOrNull {
                        it.status == DownloadStatus.PENDING || it.status == DownloadStatus.DOWNLOADING
                    } ?: break

                    if (pausedGroupIds.contains(groupId) || pausedItemIds.contains(nextItem.id)) break

                    val working = nextItem.copy(
                        status = DownloadStatus.DOWNLOADING,
                        speedFormatted = nextItem.speedFormatted.ifBlank { "Starting..." },
                        errorMessage = null
                    )
                    dao.update(working)

                    val targetFile = File(working.localFilePath)
                    targetFile.parentFile?.mkdirs()
                    val tempFile = File("${working.localFilePath}.download")

                    executeDownloadForItem(working, tempFile, targetFile)

                    if (pausedGroupIds.contains(groupId) || pausedItemIds.contains(nextItem.id)) break
                    val refreshed = dao.getDownloadById(nextItem.id)
                    if (refreshed?.status == DownloadStatus.FAILED || refreshed?.status == DownloadStatus.PAUSED) {
                        if (refreshed.status == DownloadStatus.FAILED) {
                            // Continue or stop based on whether remaining episodes can still resolve
                            continue
                        }
                        break
                    }
                }
            } finally {
                groupWorkerJobs.remove(groupId)
            }
        }
        groupWorkerJobs[groupId] = job
    }

    private fun deleteItemFiles(item: DownloadItem) {
        try {
            val file = File(item.localFilePath)
            if (file.exists()) file.delete()
            val temp = File("${item.localFilePath}.download")
            if (temp.exists()) temp.delete()

            val displayName = if (file.name.endsWith(".mp4", ignoreCase = true)) file.name else "${file.nameWithoutExtension}.mp4"
            try {
                context.contentResolver.delete(
                    MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
                    "${MediaStore.Video.Media.DISPLAY_NAME} = ?",
                    arrayOf(displayName)
                )
            } catch (_: Exception) {}

            try {
                val publicFile = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MOVIES), "MovieBox/$displayName")
                if (publicFile.exists()) {
                    publicFile.delete()
                    MediaScannerConnection.scanFile(context, arrayOf(publicFile.absolutePath), arrayOf("video/mp4"), null)
                }
            } catch (_: Exception) {}
        } catch (_: Exception) {}
    }

    private fun buildGroupedTasks(
        items: List<DownloadItem>,
        songs: List<DownloadedSongItem>,
        activeMusic: Map<String, Int>,
        activeMusicMeta: Map<String, SaavnSongItem>
    ): List<DownloadTaskUi> {
        val tasks = mutableListOf<DownloadTaskUi>()

        val videoGroups = items.groupBy { it.taskGroupId.ifBlank { it.id } }
        for ((groupId, rawList) in videoGroups) {
            val sorted = rawList.sortedWith(compareBy({ it.seasonNumber }, { it.episodeNumber }))
            val first = sorted.first()
            val totalCount = maxOf(first.groupTotalCount, sorted.size)
            val completedCount = sorted.count { it.status == DownloadStatus.COMPLETED }
            val activeItem = sorted.firstOrNull { it.status == DownloadStatus.DOWNLOADING }
            val allDone = sorted.isNotEmpty() && completedCount == sorted.size && sorted.size >= totalCount &&
                sorted.all { it.status == DownloadStatus.COMPLETED }

            val groupStatus = when {
                allDone -> DownloadStatus.COMPLETED
                pausedGroupIds.contains(groupId) -> DownloadStatus.PAUSED
                activeItem != null -> DownloadStatus.DOWNLOADING
                sorted.any { it.status == DownloadStatus.PAUSED } -> DownloadStatus.PAUSED
                sorted.any { it.status == DownloadStatus.PENDING } -> DownloadStatus.PENDING
                else -> DownloadStatus.FAILED
            }

            var downloadedBytes = 0L
            var totalBytes = 0L
            for (ep in sorted) {
                val epDownloaded = if (ep.status == DownloadStatus.COMPLETED && ep.downloadedBytes <= 0L) {
                    File(ep.localFilePath).let { if (it.exists()) it.length() else 0L }
                } else {
                    ep.downloadedBytes
                }
                downloadedBytes += epDownloaded
                totalBytes += maxOf(ep.totalBytes, epDownloaded)
            }

            val groupProgress = when {
                allDone -> 1f
                totalCount > 1 -> ((completedCount + (activeItem?.progress ?: 0f)) / totalCount.toFloat()).coerceIn(0f, 1f)
                else -> (activeItem?.progress ?: first.progress).coerceIn(0f, 1f)
            }

            val mediaType = when {
                first.isShort || first.subjectType == 7 -> DownloadTaskMediaType.SHORTS
                totalCount > 1 || first.isSeries -> DownloadTaskMediaType.EPISODES
                else -> DownloadTaskMediaType.MOVIE
            }

            val title = first.displayTitle.ifBlank {
                if (totalCount == 1 && first.isSeries && first.seasonNumber > 0 && first.episodeNumber > 0) {
                    "${first.title} • S${first.seasonNumber} E${first.episodeNumber}"
                } else {
                    first.title
                }
            }

            tasks.add(
                DownloadTaskUi(
                    groupId = groupId,
                    movieId = first.movieId,
                    title = title,
                    subtitle = first.dubLabel,
                    coverUrl = first.coverUrl,
                    backdropUrl = first.backdropUrl,
                    quality = first.quality,
                    mediaType = mediaType,
                    source = first.source,
                    detailPath = first.detailPath,
                    subjectType = first.subjectType,
                    isShort = first.isShort,
                    isSeries = first.isSeries,
                    dubLabel = first.dubLabel,
                    status = groupStatus,
                    progress = groupProgress,
                    downloadedBytes = downloadedBytes,
                    totalBytes = totalBytes,
                    speedFormatted = activeItem?.speedFormatted.orEmpty(),
                    totalCount = totalCount,
                    completedCount = completedCount,
                    seasonNumber = first.seasonNumber,
                    firstEpisodeNumber = first.episodeNumber,
                    createdAt = sorted.maxOfOrNull { it.createdAt } ?: first.createdAt,
                    errorMessage = sorted.firstOrNull { !it.errorMessage.isNullOrBlank() }?.errorMessage,
                    episodes = sorted
                )
            )
        }

        val completedSongIds = songs.map { it.id }.toSet()
        for ((songId, pct) in activeMusic) {
            if (completedSongIds.contains(songId)) continue
            val meta = activeMusicMeta[songId]
            tasks.add(
                DownloadTaskUi(
                    groupId = "music_active_$songId",
                    movieId = songId,
                    title = meta?.title?.ifBlank { "Downloading Song" } ?: "Downloading Song",
                    subtitle = meta?.artist?.ifBlank { meta.subtitle }.orEmpty(),
                    coverUrl = meta?.image.orEmpty(),
                    backdropUrl = meta?.image.orEmpty(),
                    quality = "320kbps",
                    mediaType = DownloadTaskMediaType.MUSIC,
                    status = DownloadStatus.DOWNLOADING,
                    progress = (pct / 100f).coerceIn(0f, 1f),
                    downloadedBytes = 0L,
                    totalBytes = 0L,
                    speedFormatted = "$pct%",
                    totalCount = 1,
                    completedCount = 0,
                    createdAt = System.currentTimeMillis()
                )
            )
        }

        for (song in songs) {
            tasks.add(
                DownloadTaskUi(
                    groupId = "music_${song.id}",
                    movieId = song.id,
                    title = song.title,
                    subtitle = song.artist,
                    coverUrl = song.coverUrl,
                    backdropUrl = song.coverUrl,
                    quality = "${song.bitrateKbps}kbps",
                    mediaType = DownloadTaskMediaType.MUSIC,
                    status = DownloadStatus.COMPLETED,
                    progress = 1f,
                    downloadedBytes = song.fileSizeBytes,
                    totalBytes = song.fileSizeBytes,
                    speedFormatted = "",
                    totalCount = 1,
                    completedCount = 1,
                    createdAt = song.downloadedAt,
                    musicSong = song
                )
            )
        }

        return tasks.sortedByDescending { it.createdAt }
    }

    /**
     * Start or queue an "All-in-One" download for shorts, merging all episodes serial-wise
     * into a single continuous video file.
     */
    fun startMergeDownload(
        movie: MovieItem,
        quality: String,
        dubLabel: String = "Original",
        episodes: List<Pair<Int, Int>>,
        firstStreamUrl: String = ""
    ) {
        val safeMovieId = movie.id.replace(Regex("[^a-zA-Z0-9_-]"), "_").ifBlank { "shorts_${System.currentTimeMillis()}" }
        val safeQuality = quality.filter { it.isLetterOrDigit() }.ifBlank { "720p" }
        val sortedEps = episodes.sortedWith(compareBy({ it.first }, { it.second })).ifEmpty {
            listOf(1 to 1)
        }
        val totalEpisodes = sortedEps.size
        val epRangeLabel = if (totalEpisodes > 1) {
            "Ep ${sortedEps.first().second}-${sortedEps.last().second}"
        } else {
            "Ep ${sortedEps.first().second}"
        }
        val downloadId = "${safeMovieId}_all_in_one_${safeQuality}"

        pausedItemIds.remove(downloadId)

        scope.launch {
            val existing = dao.getDownloadById(downloadId)
            if (existing != null && existing.status == DownloadStatus.COMPLETED) {
                val targetFile = File(existing.localFilePath)
                if (targetFile.exists() && targetFile.length() > 0) {
                    return@launch
                }
            }

            val moviesDir = context.getExternalFilesDir(Environment.DIRECTORY_MOVIES)
                ?: File(context.filesDir, "movies")
            if (!moviesDir.exists()) {
                moviesDir.mkdirs()
            }

            val safeFileName = "${safeMovieId}_All_In_One_${safeQuality}.mp4"
            val targetFile = File(moviesDir, safeFileName)
            val tempFile = File(moviesDir, "$safeFileName.download")

            val item = DownloadItem(
                id = downloadId,
                movieId = movie.id,
                title = "${movie.title} [All-in-One $epRangeLabel]",
                coverUrl = movie.coverUrl,
                backdropUrl = movie.backdropUrl,
                quality = quality,
                downloadUrl = firstStreamUrl.trim(),
                localFilePath = targetFile.absolutePath,
                totalBytes = 0L,
                downloadedBytes = 0L,
                progress = 0f,
                speedFormatted = "Preparing All-in-One download...",
                status = DownloadStatus.DOWNLOADING,
                errorMessage = null,
                dubLabel = dubLabel,
                seasonNumber = sortedEps.first().first,
                episodeNumber = sortedEps.first().second,
                isSeries = true,
                createdAt = System.currentTimeMillis()
            )

            dao.insertOrUpdate(item)
            DownloadForegroundService.start(context)
            launchMergeDownloadJob(item, sortedEps, tempFile, targetFile, firstStreamUrl)
        }
    }

    /**
     * Pause an ongoing download without showing failed or error.
     */
    fun pauseDownload(id: String) {
        pausedItemIds.add(id)
        val job = activeJobs.remove(id)
        job?.cancel()

        scope.launch {
            val item = dao.getDownloadById(id) ?: return@launch
            if (item.status == DownloadStatus.COMPLETED) return@launch

            val tempFile = File("${item.localFilePath}.download")
            val currentBytes = getTrueDownloadedBytes(tempFile, item.downloadedBytes)
            val progress = if (item.totalBytes > 0) {
                (currentBytes.toFloat() / item.totalBytes).coerceIn(0f, 1f)
            } else {
                item.progress
            }

            val updated = item.copy(
                status = DownloadStatus.PAUSED,
                speedFormatted = "",
                errorMessage = null,
                downloadedBytes = currentBytes,
                progress = progress
            )
            dao.update(updated)
        }
    }

    /**
     * Resume a paused or failed download
     */
    fun resumeDownload(id: String) {
        pausedItemIds.remove(id)
        scope.launch {
            val item = dao.getDownloadById(id) ?: return@launch
            if (item.status == DownloadStatus.DOWNLOADING && activeJobs.containsKey(id)) return@launch

            val targetFile = File(item.localFilePath)
            val tempFile = File("${item.localFilePath}.download")
            targetFile.parentFile?.mkdirs()

            val downloadedSoFar = getTrueDownloadedBytes(tempFile, item.downloadedBytes)
            val progress = if (item.totalBytes > 0) {
                (downloadedSoFar.toFloat() / item.totalBytes).coerceIn(0f, 1f)
            } else {
                item.progress
            }

            val updated = item.copy(
                status = DownloadStatus.DOWNLOADING,
                downloadedBytes = downloadedSoFar,
                progress = progress,
                speedFormatted = "Resuming...",
                errorMessage = null
            )
            dao.update(updated)
            DownloadForegroundService.start(context)

            if (item.id.contains("_all_in_one_")) {
                val epMatch = Regex("Ep (\\d+)-(\\d+)").find(item.title)
                val startEp = epMatch?.groupValues?.get(1)?.toIntOrNull() ?: 1
                val endEp = epMatch?.groupValues?.get(2)?.toIntOrNull() ?: item.episodeNumber.coerceAtLeast(1)
                val epList = (startEp..endEp).map { item.seasonNumber to it }
                launchMergeDownloadJob(updated, epList, tempFile, targetFile, item.downloadUrl)
            } else {
                launchDownloadJob(updated, tempFile, targetFile)
            }
        }
    }

    /**
     * Cancel and delete a download
     */
    fun deleteDownload(id: String) {
        pausedItemIds.remove(id)
        activeJobs[id]?.cancel()
        activeJobs.remove(id)

        scope.launch {
            val item = dao.getDownloadById(id)
            if (item != null) {
                try {
                    val file = File(item.localFilePath)
                    if (file.exists()) file.delete()
                    val temp = File("${item.localFilePath}.download")
                    if (temp.exists()) temp.delete()
                    File("${temp.absolutePath}.parts").delete()
                    File("${temp.absolutePath}.parts.tmp").delete()
                    val stableKey = item.id.hashCode().toUInt().toString(16)
                    file.parentFile?.let { p ->
                        File(p, "${file.nameWithoutExtension}_${stableKey}_hls_tmp").deleteRecursively()
                        File(p, "${file.nameWithoutExtension}_${stableKey}_dash_tmp").deleteRecursively()
                    }

                    val displayName = if (file.name.endsWith(".mp4", ignoreCase = true)) file.name else "${file.nameWithoutExtension}.mp4"
                    try {
                        context.contentResolver.delete(
                            MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
                            "${MediaStore.Video.Media.DISPLAY_NAME} = ?",
                            arrayOf(displayName)
                        )
                    } catch (_: Exception) {}

                    try {
                        val publicFile = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MOVIES), "MovieBox/$displayName")
                        if (publicFile.exists()) {
                            publicFile.delete()
                            MediaScannerConnection.scanFile(context, arrayOf(publicFile.absolutePath), arrayOf("video/mp4"), null)
                        }
                    } catch (_: Exception) {}
                } catch (_: Exception) {}
            }
            dao.deleteById(id)
        }
    }

    /**
     * Guarantee that paused state is saved into Room DB with NO error message.
     */
    private suspend fun ensurePausedState(id: String, tempFile: File? = null) {
        val dbItem = dao.getDownloadById(id) ?: return
        if (dbItem.status == DownloadStatus.COMPLETED) return
        val downloaded = if (tempFile != null) getTrueDownloadedBytes(tempFile, dbItem.downloadedBytes) else dbItem.downloadedBytes
        val progress = if (dbItem.totalBytes > 0) {
            (downloaded.toFloat() / dbItem.totalBytes).coerceIn(0f, 1f)
        } else {
            dbItem.progress
        }
        dao.update(
            dbItem.copy(
                status = DownloadStatus.PAUSED,
                downloadedBytes = downloaded,
                progress = progress,
                speedFormatted = "",
                errorMessage = null
            )
        )
    }

    /**
     * Self-healing: resolves a fresh signed stream URL from API for movies, episodes, or shorts.
     */
    private suspend fun resolveFreshStreamUrl(item: DownloadItem): String? {
        return resolveFreshStream(item)?.url
    }

    private data class ResolvedDownloadStream(
        val url: String,
        val headers: Map<String, String> = emptyMap()
    )

    private fun isDashUrl(url: String): Boolean {
        val lower = url.lowercase()
        return lower.contains(".mpd") || lower.contains("/dash/") || lower.contains("format=dash")
    }

    private suspend fun resolveFreshStream(item: DownloadItem): ResolvedDownloadStream? {
        val resolved = resolveEpisodeStream(
            movieId = item.movieId,
            title = item.title,
            seasonNumber = item.seasonNumber,
            episodeNumber = item.episodeNumber,
            quality = item.quality,
            source = item.source,
            detailPath = item.detailPath,
            isShortFlag = item.isShort || item.subjectType == 7
        )
        if (resolved != null && resolved.url.isNotBlank()) return resolved
        if (item.downloadUrl.isNotBlank()) {
            return ResolvedDownloadStream(item.downloadUrl)
        }
        return null
    }

    private suspend fun resolveEpisodeStreamUrl(
        movieId: String,
        title: String,
        seasonNumber: Int,
        episodeNumber: Int,
        quality: String,
        source: String = "",
        detailPath: String = "",
        isShortFlag: Boolean = false
    ): String? {
        return resolveEpisodeStream(
            movieId = movieId,
            title = title,
            seasonNumber = seasonNumber,
            episodeNumber = episodeNumber,
            quality = quality,
            source = source,
            detailPath = detailPath,
            isShortFlag = isShortFlag
        )?.url
    }

    private suspend fun resolveEpisodeStream(
        movieId: String,
        title: String,
        seasonNumber: Int,
        episodeNumber: Int,
        quality: String,
        source: String = "",
        detailPath: String = "",
        isShortFlag: Boolean = false
    ): ResolvedDownloadStream? {
        try {
            val targetDigits = quality.filter { it.isDigit() }

            // 1. FreeReels shorts
            if (movieId.startsWith("freereels_") || source.equals("freereels", ignoreCase = true)) {
                val cleanId = movieId.removePrefix("freereels_")
                val eps = FreeReelsApiClient.fetchEpisodes(cleanId)
                val targetEp = eps.find { it.index == episodeNumber }
                    ?: eps.getOrNull((episodeNumber - 1).coerceAtLeast(0))
                    ?: eps.firstOrNull()
                val res = targetEp?.playableUrl?.ifBlank { null }
                if (!res.isNullOrBlank()) return ResolvedDownloadStream(res)
            }

            // 2. Lookr movies/series
            if (movieId.startsWith("lookr_") || source.equals("lookr", ignoreCase = true)) {
                val cleanId = movieId.removePrefix("lookr_")
                val streams = LookrApiClient.fetchStreams(
                    subjectId = cleanId,
                    detailPath = detailPath,
                    se = seasonNumber,
                    ep = episodeNumber
                ).filter { it.url.isNotBlank() && (extractHeightDigits(it.resolution).toIntOrNull() ?: 0) <= 1080 }
                if (streams.isNotEmpty()) {
                    val nonDash = streams.filter { !isDashUrl(it.url) }
                    val pool = nonDash.ifEmpty { streams }
                    val match = pool.firstOrNull { extractHeightDigits(it.resolution) == targetDigits }
                        ?: pool.firstOrNull { it.format.equals("MP4", ignoreCase = true) }
                        ?: pool.first()
                    return ResolvedDownloadStream(match.url, match.headers)
                }
            }

            // 3. Vskit shorts
            if (movieId.startsWith("vskit_") || source.equals("vskit", ignoreCase = true)) {
                val cleanId = movieId.removePrefix("vskit_")
                val eps = VskitShortsApiClient.fetchShortsEpisodes(cleanId)
                val targetEp = eps.find { it.ep == episodeNumber } ?: eps.firstOrNull()
                if (targetEp != null) {
                    val matching = targetEp.streams.find { it.resolution.contains(targetDigits) }
                        ?: targetEp.streams.firstOrNull()
                    val res = matching?.url?.ifBlank { null } ?: targetEp.videoUrl.ifBlank { null }
                    if (!res.isNullOrBlank()) return ResolvedDownloadStream(res)
                }
            }

            // 4. Story TV drama/short
            val isStoryTv = movieId.startsWith("storytv_") || movieId.startsWith("story_") || source.equals("storytv", ignoreCase = true)
            if (isStoryTv) {
                val cleanId = movieId.removePrefix("storytv_").removePrefix("story_")
                val streamUrl = StoryTvApiClient.fetchEpisodeStream(cleanId, episodeNumber)
                if (!streamUrl.isNullOrBlank()) {
                    if (streamUrl.contains(".m3u8", ignoreCase = true)) {
                        val qualities = StoryTvApiClient.fetchHlsStreamQualities(streamUrl)
                        val matched = qualities.find { extractHeightDigits(it.resolution) == targetDigits }
                            ?: qualities.firstOrNull()
                        val resolved = matched?.url?.ifBlank { null } ?: streamUrl
                        return ResolvedDownloadStream(resolved)
                    }
                    return ResolvedDownloadStream(streamUrl)
                }
            }

            // 4b. KukuTV short drama
            val isKukuTv = movieId.startsWith("kukutv_") || source.equals("kukutv", ignoreCase = true)
            if (isKukuTv) {
                val slug = com.example.data.api.KukuTvApiClient.cleanShowSlug(
                    detailPath.ifBlank { movieId }
                )
                val streamUrl = com.example.data.api.KukuTvApiClient.fetchEpisodeStream(slug, episodeNumber)
                if (!streamUrl.isNullOrBlank()) {
                    if (streamUrl.contains(".m3u8", ignoreCase = true)) {
                        val qualities = com.example.data.api.KukuTvApiClient.fetchHlsStreamQualities(streamUrl)
                        val matched = qualities.find { extractHeightDigits(it.resolution) == targetDigits }
                            ?: qualities.firstOrNull()
                        val resolved = matched?.url?.ifBlank { null } ?: streamUrl
                        return ResolvedDownloadStream(resolved)
                    }
                    return ResolvedDownloadStream(streamUrl)
                }
            }

            // 5. MovieBox movie, series episode, or short
            val isShortItem = isShortFlag || ((!isStoryTv && !isKukuTv && !movieId.startsWith("vskit_")) && title.contains("Short", ignoreCase = true))
            val result = MovieBoxApiClient.fetchPlayStreams(
                context = context,
                subjectId = movieId,
                detailPath = detailPath,
                isShort = isShortItem,
                season = seasonNumber,
                episode = episodeNumber
            )
            val validStreams = result.streams.filter {
                it.url.isNotBlank() && (extractHeightDigits(it.resolution).toIntOrNull() ?: 0) <= 1080
            }
            if (validStreams.isNotEmpty()) {
                val nonDash = validStreams.filter { !isDashUrl(it.url) }
                val pool = nonDash.ifEmpty { validStreams }
                val match = pool.firstOrNull { extractHeightDigits(it.resolution) == targetDigits }
                    ?: pool.firstOrNull { it.format.equals("MP4", ignoreCase = true) }
                    ?: pool.first()
                return ResolvedDownloadStream(match.url, match.headers)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed resolving episode stream for $movieId ep $episodeNumber: ${e.message}")
        }
        return null
    }

    private fun extractHeightDigits(res: String): String {
        return res.split(",").firstOrNull()?.filter { it.isDigit() } ?: ""
    }

    /**
     * Downloads multiple episodes sequentially and merges them into a single local continuous MP4 video.
     */
    private fun launchMergeDownloadJob(
        initialItem: DownloadItem,
        sortedEps: List<Pair<Int, Int>>,
        tempFile: File,
        targetFile: File,
        firstStreamUrl: String
    ) {
        pausedItemIds.remove(initialItem.id)
        activeJobs[initialItem.id]?.cancel()

        val job = scope.launch {
            var currentItem = initialItem
            val totalEps = sortedEps.size

            var downloadedBytes = if (tempFile.exists()) tempFile.length() else 0L
            var lastSpeedSampleTime = System.currentTimeMillis()
            var bytesAtLastSample = downloadedBytes
            var lastDbUpdateTime = System.currentTimeMillis()
            var currentSpeedStr = "0 KB/s"

            try {
                FileOutputStream(tempFile, downloadedBytes > 0).use { output ->
                    for ((index, epPair) in sortedEps.withIndex()) {
                        val (sNum, epNum) = epPair

                        if (pausedItemIds.contains(currentItem.id) || !isActive) {
                            output.flush()
                            ensurePausedState(currentItem.id, tempFile)
                            return@launch
                        }

                        val baseProgress = index.toFloat() / totalEps
                        dao.update(
                            currentItem.copy(
                                progress = baseProgress,
                                speedFormatted = "Ep $epNum of $totalEps ($currentSpeedStr)"
                            )
                        )

                        // 1. Resolve episode stream URL + headers
                        val resolvedEp = if (index == 0 && firstStreamUrl.isNotBlank() && !isDashUrl(firstStreamUrl)) {
                            ResolvedDownloadStream(firstStreamUrl)
                        } else {
                            resolveEpisodeStream(
                                movieId = currentItem.movieId,
                                title = currentItem.title,
                                seasonNumber = sNum,
                                episodeNumber = epNum,
                                quality = currentItem.quality,
                                source = currentItem.source,
                                detailPath = currentItem.detailPath,
                                isShortFlag = currentItem.isShort || currentItem.subjectType == 7
                            )
                        }
                        val epUrl = resolvedEp?.url
                        val epHeaders = resolvedEp?.headers.orEmpty()

                        if (epUrl.isNullOrBlank()) {
                            Log.w(TAG, "All-in-One: stream URL not found for episode $epNum")
                            continue
                        }

                        // 2. Download segments (if HLS) or direct stream
                        if (isHlsUrl(epUrl)) {
                            val segmentUrls = extractHlsSegmentUrls(epUrl, currentItem.quality)
                            val totalSegs = segmentUrls.size
                            for ((segIdx, segUrl) in segmentUrls.withIndex()) {
                                if (pausedItemIds.contains(currentItem.id) || !isActive) {
                                    output.flush()
                                    ensurePausedState(currentItem.id, tempFile)
                                    return@launch
                                }

                                val segResp = executeWithHeaderFallback(segUrl, 0L)
                                if (segResp.isSuccessful && segResp.body != null) {
                                    val bytes = segResp.body!!.bytes()
                                    output.write(bytes)
                                    downloadedBytes += bytes.size
                                    segResp.close()
                                } else {
                                    segResp.close()
                                    delay(300)
                                    if (pausedItemIds.contains(currentItem.id) || !isActive) {
                                        output.flush()
                                        ensurePausedState(currentItem.id, tempFile)
                                        return@launch
                                    }
                                    val retryResp = executeWithHeaderFallback(segUrl, 0L)
                                    if (retryResp.isSuccessful && retryResp.body != null) {
                                        val bytes = retryResp.body!!.bytes()
                                        output.write(bytes)
                                        downloadedBytes += bytes.size
                                    }
                                    retryResp.close()
                                }

                                val now = System.currentTimeMillis()
                                if (now - lastSpeedSampleTime >= 800) {
                                    val bytesDelta = downloadedBytes - bytesAtLastSample
                                    val timeSec = (now - lastSpeedSampleTime) / 1000.0
                                    if (timeSec > 0) {
                                        val speed = (bytesDelta / timeSec).toLong()
                                        currentSpeedStr = formatSpeed(speed)
                                    }
                                    lastSpeedSampleTime = now
                                    bytesAtLastSample = downloadedBytes
                                }

                                if (now - lastDbUpdateTime >= 1000 || segIdx == totalSegs - 1) {
                                    val segProgressInEp = if (totalSegs > 0) (segIdx.toFloat() / totalSegs) else 0f
                                    val overallProgress = (index + segProgressInEp) / totalEps
                                    dao.update(
                                        currentItem.copy(
                                            downloadedBytes = downloadedBytes,
                                            progress = overallProgress.coerceIn(0f, 0.99f),
                                            speedFormatted = "Ep $epNum of $totalEps ($currentSpeedStr)"
                                        )
                                    )
                                    lastDbUpdateTime = now
                                }
                            }
                        } else {
                            // Direct stream (MP4)
                            val directResp = executeWithHeaderFallback(epUrl, 0L, epHeaders)
                            if (directResp.isSuccessful && directResp.body != null) {
                                val input = directResp.body!!.byteStream()
                                val buffer = ByteArray(64 * 1024)
                                var read = input.read(buffer)
                                while (read != -1) {
                                    if (pausedItemIds.contains(currentItem.id) || !isActive) {
                                        output.flush()
                                        input.close()
                                        directResp.close()
                                        ensurePausedState(currentItem.id, tempFile)
                                        return@launch
                                    }
                                    output.write(buffer, 0, read)
                                    downloadedBytes += read

                                    val now = System.currentTimeMillis()
                                    if (now - lastSpeedSampleTime >= 800) {
                                        val bytesDelta = downloadedBytes - bytesAtLastSample
                                        val timeSec = (now - lastSpeedSampleTime) / 1000.0
                                        if (timeSec > 0) {
                                            val speed = (bytesDelta / timeSec).toLong()
                                            currentSpeedStr = formatSpeed(speed)
                                        }
                                        lastSpeedSampleTime = now
                                        bytesAtLastSample = downloadedBytes
                                    }

                                    if (now - lastDbUpdateTime >= 1000) {
                                        val overallProgress = (index + 0.5f) / totalEps
                                        dao.update(
                                            currentItem.copy(
                                                downloadedBytes = downloadedBytes,
                                                progress = overallProgress.coerceIn(0f, 0.99f),
                                                speedFormatted = "Ep $epNum of $totalEps ($currentSpeedStr)"
                                            )
                                        )
                                        lastDbUpdateTime = now
                                    }

                                    read = input.read(buffer)
                                }
                                input.close()
                                directResp.close()
                            } else {
                                directResp.close()
                            }
                        }
                    }
                    output.flush()
                }
            } catch (e: Throwable) {
                if (e is CancellationException || pausedItemIds.contains(currentItem.id) || !isActive) {
                    ensurePausedState(currentItem.id, tempFile)
                    return@launch
                }
                Log.e(TAG, "All-in-One download error: ${e.message}", e)
                dao.update(
                    currentItem.copy(
                        status = DownloadStatus.FAILED,
                        errorMessage = e.localizedMessage ?: "Merge download error",
                        speedFormatted = ""
                    )
                )
                return@launch
            } finally {
                activeJobs.remove(initialItem.id)
            }

            if (pausedItemIds.contains(currentItem.id) || !isActive) {
                ensurePausedState(currentItem.id, tempFile)
                return@launch
            }

            // Finish download: rename tempFile to targetFile
            if (targetFile.exists()) targetFile.delete()
            val success = tempFile.renameTo(targetFile)
            val finalPath = if (success) targetFile.absolutePath else tempFile.absolutePath

            val completedItem = currentItem.copy(
                downloadedBytes = downloadedBytes,
                totalBytes = downloadedBytes,
                progress = 1.0f,
                speedFormatted = "",
                localFilePath = finalPath,
                status = DownloadStatus.COMPLETED,
                errorMessage = null
            )
            dao.update(completedItem)

            // Export to phone Gallery
            exportVideoToGallery(File(finalPath), completedItem)
        }

        activeJobs[initialItem.id] = job
    }

    private suspend fun extractHlsSegmentUrls(hlsUrl: String, targetQuality: String): List<String> {
        val resp = executeWithHeaderFallback(hlsUrl, 0L)
        if (!resp.isSuccessful || resp.body == null) {
            resp.close()
            return emptyList()
        }
        val playlistText = resp.body!!.string()
        resp.close()

        var mediaPlaylistUrl = hlsUrl
        var mediaPlaylistContent = playlistText

        if (playlistText.contains("#EXT-X-STREAM-INF")) {
            val targetDigits = targetQuality.filter { it.isDigit() }
            val lines = playlistText.lines()
            var selectedUri: String? = null
            var highestBandwidthUri: String? = null
            var maxBandwidth = 0L

            var i = 0
            while (i < lines.size) {
                val line = lines[i].trim()
                if (line.startsWith("#EXT-X-STREAM-INF")) {
                    val bwMatch = Regex("BANDWIDTH=(\\d+)").find(line)
                    val bw = bwMatch?.groupValues?.get(1)?.toLongOrNull() ?: 0L
                    val resMatch = Regex("RESOLUTION=(\\d+x\\d+)").find(line)?.value ?: ""

                    var nextLine = ""
                    var j = i + 1
                    while (j < lines.size) {
                        val candidate = lines[j].trim()
                        if (candidate.isNotBlank() && !candidate.startsWith("#")) {
                            nextLine = candidate
                            break
                        }
                        j++
                    }

                    if (nextLine.isNotBlank()) {
                        if (bw > maxBandwidth) {
                            maxBandwidth = bw
                            highestBandwidthUri = nextLine
                        }
                        if (targetDigits.isNotBlank() && (line.contains(targetDigits) || resMatch.contains(targetDigits))) {
                            selectedUri = nextLine
                            break
                        }
                    }
                }
                i++
            }

            val chosenVariant = selectedUri ?: highestBandwidthUri
            if (!chosenVariant.isNullOrBlank()) {
                mediaPlaylistUrl = resolveUrl(hlsUrl, chosenVariant)
                val variantResp = executeWithHeaderFallback(mediaPlaylistUrl, 0L)
                if (variantResp.isSuccessful && variantResp.body != null) {
                    mediaPlaylistContent = variantResp.body!!.string()
                    variantResp.close()
                } else {
                    variantResp.close()
                }
            }
        }

        val segmentUrls = mutableListOf<String>()
        mediaPlaylistContent.lines().forEach { rawLine ->
            val line = rawLine.trim()
            if (line.isNotBlank() && !line.startsWith("#")) {
                segmentUrls.add(resolveUrl(mediaPlaylistUrl, line))
            }
        }
        return segmentUrls
    }

    private fun launchDownloadJob(
        initialItem: DownloadItem,
        tempFile: File,
        targetFile: File
    ) {
        pausedItemIds.remove(initialItem.id)
        activeJobs[initialItem.id]?.cancel()

        val job = scope.launch {
            try {
                executeDownloadForItem(initialItem, tempFile, targetFile)
            } finally {
                activeJobs.remove(initialItem.id)
            }
        }
        activeJobs[initialItem.id] = job
    }

    private suspend fun executeDownloadForItem(
        initialItem: DownloadItem,
        tempFile: File,
        targetFile: File
    ) {
        var currentItem = initialItem
        var currentUrl = currentItem.downloadUrl.trim()
        var currentHeaders: Map<String, String> = emptyMap()

        // 1. Resolve stream URL (and headers) if blank, DASH manifest, or MovieBox/Lookr stream that may need Cookie
        val needsFreshResolve = currentUrl.isBlank() ||
            isDashUrl(currentUrl) ||
            currentItem.source.equals("lookr", ignoreCase = true) ||
            currentItem.source.equals("moviebox", ignoreCase = true) ||
            currentItem.movieId.startsWith("lookr_") ||
            currentUrl.contains("hakunaymatata.com", ignoreCase = true) ||
            currentUrl.contains("aoneroom.com", ignoreCase = true)
        if (needsFreshResolve) {
            val fresh = resolveFreshStream(currentItem)
            if (fresh != null && fresh.url.isNotBlank()) {
                currentUrl = fresh.url
                currentHeaders = fresh.headers
                currentItem = currentItem.copy(downloadUrl = currentUrl)
                dao.update(currentItem)
            } else if (currentUrl.isBlank()) {
                if (pausedItemIds.contains(currentItem.id) || !currentCoroutineContext().isActive) {
                    ensurePausedState(currentItem.id, tempFile)
                    return
                }
                dao.update(
                    currentItem.copy(
                        status = DownloadStatus.FAILED,
                        errorMessage = "Stream URL unavailable",
                        speedFormatted = ""
                    )
                )
                return
            }
        }

        if (pausedItemIds.contains(currentItem.id) || !currentCoroutineContext().isActive) {
            ensurePausedState(currentItem.id, tempFile)
            return
        }

        // 1b. Check if URL is DASH (.mpd)
        if (isDashUrl(currentUrl)) {
            try {
                downloadDashStream(currentItem, currentUrl, tempFile, targetFile, currentHeaders)
            } catch (e: Throwable) {
                if (e is CancellationException || pausedItemIds.contains(currentItem.id) || !currentCoroutineContext().isActive) {
                    ensurePausedState(currentItem.id, tempFile)
                    return
                }
                val latest = dao.getDownloadById(currentItem.id)
                if (latest != null && latest.status == DownloadStatus.DOWNLOADING && !pausedItemIds.contains(currentItem.id) && currentCoroutineContext().isActive) {
                    dao.update(
                        latest.copy(
                            status = DownloadStatus.FAILED,
                            errorMessage = e.localizedMessage?.take(72) ?: "DASH download error",
                            speedFormatted = ""
                        )
                    )
                }
            }
            return
        }

        // 2. Check if URL is HLS (.m3u8)
        if (isHlsUrl(currentUrl)) {
            try {
                downloadHlsStream(currentItem, currentUrl, tempFile, targetFile, extraHeaders = currentHeaders)
            } catch (e: Throwable) {
                if (e is CancellationException || pausedItemIds.contains(currentItem.id) || !currentCoroutineContext().isActive) {
                    Log.d(TAG, "HLS download paused cleanly for ${currentItem.id}")
                    ensurePausedState(currentItem.id, tempFile)
                    return
                }
                val currentDb = dao.getDownloadById(currentItem.id)
                if (currentDb?.status == DownloadStatus.PAUSED || pausedItemIds.contains(currentItem.id)) {
                    ensurePausedState(currentItem.id, tempFile)
                    return
                }
                Log.e(TAG, "HLS download error: ${e.message}", e)
                val fresh = resolveFreshStream(currentItem)
                val freshUrl = fresh?.url
                if (!freshUrl.isNullOrBlank() && freshUrl != currentUrl) {
                    try {
                        if (pausedItemIds.contains(currentItem.id) || !currentCoroutineContext().isActive) {
                            ensurePausedState(currentItem.id, tempFile)
                            return
                        }
                        currentItem = currentItem.copy(downloadUrl = freshUrl)
                        dao.update(currentItem)
                        if (isDashUrl(freshUrl)) {
                            downloadDashStream(currentItem, freshUrl, tempFile, targetFile, fresh.headers)
                        } else if (isHlsUrl(freshUrl)) {
                            downloadHlsStream(currentItem, freshUrl, tempFile, targetFile, extraHeaders = fresh.headers)
                        } else {
                            downloadDirectStream(currentItem, freshUrl, tempFile, targetFile, fresh.headers)
                        }
                        return
                    } catch (e2: Throwable) {
                        if (e2 is CancellationException || pausedItemIds.contains(currentItem.id) || !currentCoroutineContext().isActive) {
                            ensurePausedState(currentItem.id, tempFile)
                            return
                        }
                        Log.e(TAG, "HLS retry error: ${e2.message}", e2)
                    }
                }
                val latest = dao.getDownloadById(currentItem.id)
                if (latest != null && latest.status == DownloadStatus.DOWNLOADING && !pausedItemIds.contains(currentItem.id) && currentCoroutineContext().isActive) {
                    dao.update(
                        latest.copy(
                            status = DownloadStatus.FAILED,
                            errorMessage = e.localizedMessage?.take(72) ?: "HLS download error",
                            speedFormatted = ""
                        )
                    )
                }
            }
            return
        }

        // 3. Direct download (MP4 / WebM / etc.)
        try {
            downloadDirectStream(currentItem, currentUrl, tempFile, targetFile, currentHeaders)
        } catch (e: Throwable) {
            if (e is CancellationException || pausedItemIds.contains(currentItem.id) || !currentCoroutineContext().isActive) {
                Log.d(TAG, "Direct download paused cleanly for ${currentItem.id}")
                ensurePausedState(currentItem.id, tempFile)
                return
            }
            val currentDb = dao.getDownloadById(currentItem.id)
            if (currentDb?.status == DownloadStatus.PAUSED || pausedItemIds.contains(currentItem.id)) {
                ensurePausedState(currentItem.id, tempFile)
                return
            }
            Log.e(TAG, "Direct download error: ${e.message}", e)
            val fresh = resolveFreshStream(currentItem)
            val freshUrl = fresh?.url
            if (!freshUrl.isNullOrBlank()) {
                try {
                    if (pausedItemIds.contains(currentItem.id) || !currentCoroutineContext().isActive) {
                        ensurePausedState(currentItem.id, tempFile)
                        return
                    }
                    currentItem = currentItem.copy(downloadUrl = freshUrl)
                    dao.update(currentItem)
                    if (isDashUrl(freshUrl)) {
                        downloadDashStream(currentItem, freshUrl, tempFile, targetFile, fresh.headers)
                    } else if (isHlsUrl(freshUrl)) {
                        downloadHlsStream(currentItem, freshUrl, tempFile, targetFile, extraHeaders = fresh.headers)
                    } else {
                        downloadDirectStream(currentItem, freshUrl, tempFile, targetFile, fresh.headers)
                    }
                    return
                } catch (e2: Throwable) {
                    if (e2 is CancellationException || pausedItemIds.contains(currentItem.id) || !currentCoroutineContext().isActive) {
                        ensurePausedState(currentItem.id, tempFile)
                        return
                    }
                    Log.e(TAG, "Direct retry error: ${e2.message}", e2)
                }
            }
            val latest = dao.getDownloadById(currentItem.id)
            if (latest != null && latest.status == DownloadStatus.DOWNLOADING && !pausedItemIds.contains(currentItem.id) && currentCoroutineContext().isActive) {
                dao.update(
                    latest.copy(
                        status = DownloadStatus.FAILED,
                        errorMessage = e.localizedMessage ?: "Download error",
                        speedFormatted = ""
                    )
                )
            }
        }
    }

    private fun isHlsUrl(url: String): Boolean {
        val lower = url.lowercase()
        return lower.contains(".m3u8") || lower.contains("/hls/") || lower.contains("format=hls")
    }

    /**
     * Executes HTTP GET with multi-tiered headers:
     * Tier 1: movieboxph.org
     * Tier 2: vskit.online
     * Tier 3: No referer/origin
     */
    private fun executeWithHeaderFallback(
        url: String,
        existingBytes: Long = 0L,
        extraHeaders: Map<String, String> = emptyMap()
    ): Response {
        val isVskitOnly = url.contains("vskit.online") || url.contains("msacdn")
        val isMovieBox = url.contains("moviebox") || url.contains("box") || url.contains("freshext")
        val isKukuTvUrl = url.contains("kukurlx.ixadrama.in", ignoreCase = true)
        val isHakunayUrl = url.contains("hakunaymatata.com", ignoreCase = true) ||
            url.contains("aoneroom.com", ignoreCase = true)
        val isStoryTvOrCdn = (!isMovieBox && !isVskitOnly) || isHakunayUrl

        fun buildRequest(referer: String?, origin: String?, includeRange: Boolean): Request {
            val ua = when {
                isKukuTvUrl -> com.example.data.api.KukuTvApiClient.USER_AGENT
                isHakunayUrl -> "okhttp/4.12.0"
                else -> DOWNLOAD_USER_AGENT
            }
            val b = Request.Builder()
                .url(url)
                .addHeader("User-Agent", ua)
                .addHeader("Accept", "*/*")
            extraHeaders.forEach { (k, v) ->
                if (!isHakunayUrl || (!k.equals("Referer", ignoreCase = true) && !k.equals("Origin", ignoreCase = true))) {
                    b.header(k, v)
                }
            }
            if (referer != null) b.header("Referer", referer)
            if (origin != null) b.header("Origin", origin)
            if (includeRange && existingBytes > 0) {
                b.addHeader("Range", "bytes=$existingBytes-")
            }
            return b.build()
        }

        // For Story TV, KukuTV, hakunaymatata/aoneroom, or general CDN URLs, attempt direct request without referer/origin first
        if (isStoryTvOrCdn) {
            val respDirect = okHttpClient.newCall(buildRequest(null, null, existingBytes > 0)).execute()
            if (respDirect.isSuccessful) return respDirect
            if (existingBytes > 0 && (respDirect.code == 416 || respDirect.code == 400)) {
                respDirect.close()
                val respNoRange = okHttpClient.newCall(buildRequest(null, null, false)).execute()
                if (respNoRange.isSuccessful) return respNoRange
                respNoRange.close()
            } else {
                respDirect.close()
            }

            // Also try with ktor-client User-Agent preserving cookies
            val ktorReq = Request.Builder()
                .url(url)
                .addHeader("User-Agent", "ktor-client")
                .addHeader("Accept", "*/*")
                .apply {
                    extraHeaders.forEach { (k, v) ->
                        if (k.equals("Cookie", ignoreCase = true)) header(k, v)
                    }
                    if (existingBytes > 0) addHeader("Range", "bytes=$existingBytes-")
                }
                .build()
            val ktorResp = okHttpClient.newCall(ktorReq).execute()
            if (ktorResp.isSuccessful) return ktorResp
            if (isHakunayUrl) {
                return ktorResp
            }
            ktorResp.close()
        }

        // Decide Tier 1 referer for MovieBox or Vskit
        val primaryReferer = if (isVskitOnly) REFERER_VSKIT else REFERER_MOVIEBOX
        val primaryOrigin = if (isVskitOnly) ORIGIN_VSKIT else ORIGIN_MOVIEBOX

        // 1. Try Primary
        val resp1 = okHttpClient.newCall(buildRequest(primaryReferer, primaryOrigin, true)).execute()
        if (resp1.isSuccessful) return resp1

        // If Range was rejected (416/400)
        if (existingBytes > 0 && (resp1.code == 416 || resp1.code == 400)) {
            resp1.close()
            val respRangeReset = okHttpClient.newCall(buildRequest(primaryReferer, primaryOrigin, false)).execute()
            if (respRangeReset.isSuccessful) return respRangeReset
            respRangeReset.close()
        } else {
            resp1.close()
        }

        // 2. Try Secondary (Opposite domain)
        val secondaryReferer = if (primaryReferer == REFERER_MOVIEBOX) REFERER_VSKIT else REFERER_MOVIEBOX
        val secondaryOrigin = if (primaryOrigin == ORIGIN_MOVIEBOX) ORIGIN_VSKIT else ORIGIN_MOVIEBOX
        val resp2 = okHttpClient.newCall(buildRequest(secondaryReferer, secondaryOrigin, existingBytes > 0)).execute()
        if (resp2.isSuccessful) return resp2
        resp2.close()

        // 3. Try with NO referer/origin (direct CDN pull)
        val resp3 = okHttpClient.newCall(buildRequest(null, null, existingBytes > 0)).execute()
        if (resp3.isSuccessful) return resp3

        // 4. Try with NO referer/origin and NO range
        if (existingBytes > 0) {
            resp3.close()
            return okHttpClient.newCall(buildRequest(null, null, false)).execute()
        }

        return resp3
    }

    private suspend fun downloadDirectStream(
        item: DownloadItem,
        url: String,
        tempFile: File,
        targetFile: File,
        extraHeaders: Map<String, String> = emptyMap()
    ) {
        var existingBytes = if (tempFile.exists()) tempFile.length() else 0L

        val partsMeta = File("${tempFile.absolutePath}.parts")
        // Fast path: 16-connection work-stealing parallel HTTP Range download with exact resume (.parts sidecar)
        if (partsMeta.exists() || existingBytes == 0L) {
            val speedSampleAt = AtomicLong(System.currentTimeMillis())
            val bytesAtSample = AtomicLong(readParallelCompletedBytes(partsMeta) ?: 0L)
            var currentSpeed = "0 KB/s"
            val fastBytes = tryParallelRangeDownload(
                itemId = item.id,
                url = url,
                extraHeaders = extraHeaders,
                outFile = tempFile,
                onProgress = { got, total ->
                    val now = System.currentTimeMillis()
                    val prevT = speedSampleAt.get()
                    if (now - prevT >= 550L && speedSampleAt.compareAndSet(prevT, now)) {
                        val prevB = bytesAtSample.getAndSet(got)
                        val secs = (now - prevT) / 1000.0
                        if (secs > 0.0 && got >= prevB) currentSpeed = formatSpeed(((got - prevB) / secs).toLong())
                    }
                    val progress = if (total > 0L) (got.toFloat() / total).coerceIn(0f, 0.99f) else 0f
                    dao.update(
                        item.copy(
                            downloadedBytes = got,
                            totalBytes = total,
                            progress = progress,
                            speedFormatted = currentSpeed,
                            status = DownloadStatus.DOWNLOADING,
                            errorMessage = null
                        )
                    )
                }
            )
            if (pausedItemIds.contains(item.id) || !currentCoroutineContext().isActive) {
                ensurePausedState(item.id, tempFile)
                return
            }
            if (fastBytes != null && fastBytes > 0L) {
                if (targetFile.exists()) targetFile.delete()
                val renamed = tempFile.renameTo(targetFile)
                val finalPath = if (renamed) targetFile.absolutePath else tempFile.absolutePath
                val completedItem = item.copy(
                    downloadedBytes = fastBytes,
                    totalBytes = fastBytes,
                    progress = 1.0f,
                    speedFormatted = "",
                    localFilePath = finalPath,
                    status = DownloadStatus.COMPLETED,
                    completedAt = System.currentTimeMillis(),
                    errorMessage = null
                )
                dao.update(completedItem)
                exportVideoToGallery(File(finalPath), completedItem)
                return
            }
            if (partsMeta.exists()) {
                throw IllegalStateException("Download interrupted — tap Resume to continue")
            }
            existingBytes = if (tempFile.exists()) tempFile.length() else 0L
        }

        val response = executeWithHeaderFallback(url, existingBytes, extraHeaders)
        if (!response.isSuccessful || response.body == null) {
            val code = response.code
            response.close()
            if (pausedItemIds.contains(item.id) || !currentCoroutineContext().isActive) {
                ensurePausedState(item.id, tempFile)
                return
            }
            throw IllegalStateException("Server returned HTTP $code")
        }

        val contentType = response.header("Content-Type")?.lowercase() ?: ""
        if (contentType.contains("text/html")) {
            response.close()
            throw IllegalStateException("Unsupported content type: $contentType")
        }
        if (contentType.contains("dash+xml")) {
            val bodyString = response.body?.string() ?: ""
            response.close()
            downloadDashStream(item, url, tempFile, targetFile, extraHeaders, initialContent = bodyString)
            return
        }
        if (contentType.contains("mpegurl") || contentType.contains("application/x-mpegurl")) {
            val bodyString = response.body?.string() ?: ""
            response.close()
            downloadHlsStream(item, url, tempFile, targetFile, initialContent = bodyString, extraHeaders = extraHeaders)
            return
        }

        val isPartial = (response.code == 206)
        val resumeOffset = if (isPartial) existingBytes else 0L
        if (!isPartial && existingBytes > 0) {
            tempFile.delete()
        }

        val body = response.body!!
        val totalLength = if (isPartial) {
            resumeOffset + body.contentLength()
        } else {
            body.contentLength().takeIf { it > 0 } ?: (item.totalBytes.takeIf { it > 0 } ?: 0L)
        }

        processBodyStream(item, body, tempFile, targetFile, resumeOffset, totalLength)
    }

    private fun computeParallelPartSize(totalLen: Long): Long = when {
        totalLen <= 24L * 1024 * 1024 -> 512L * 1024
        totalLen <= 128L * 1024 * 1024 -> 1L * 1024 * 1024
        totalLen <= 1024L * 1024 * 1024 -> 2L * 1024 * 1024
        else -> 4L * 1024 * 1024
    }

    private fun readParallelCompletedBytes(metaFile: File): Long? {
        if (!metaFile.exists()) return null
        return try {
            val lines = metaFile.readLines(Charsets.UTF_8)
            if (lines.size < 2) return null
            val hdr = lines[0].split(":")
            if (hdr.size < 3) return null
            val totalLen = hdr[0].toLongOrNull() ?: return null
            val partSize = hdr[1].toLongOrNull() ?: return null
            val partCount = hdr[2].toIntOrNull() ?: return null
            val bits = lines[1].trim()
            if (totalLen <= 0L || partSize <= 0L || partCount <= 0 || bits.length < partCount) return null
            var bytes = 0L
            for (i in 0 until partCount) {
                if (bits[i] == '1') {
                    val start = i.toLong() * partSize
                    val end = minOf(totalLen - 1L, start + partSize - 1L)
                    bytes += (end - start + 1L)
                }
            }
            bytes
        } catch (_: Exception) {
            null
        }
    }

    private fun getTrueDownloadedBytes(tempFile: File, fallback: Long): Long {
        val meta = File("${tempFile.absolutePath}.parts")
        val fromMeta = readParallelCompletedBytes(meta)
        if (fromMeta != null) return fromMeta
        return if (tempFile.exists()) tempFile.length() else fallback
    }

    private fun writeParallelMeta(metaFile: File, totalLen: Long, partSize: Long, done: BooleanArray) {
        try {
            val sb = StringBuilder(done.size + 48)
            sb.append(totalLen).append(':').append(partSize).append(':').append(done.size).append('\n')
            for (b in done) sb.append(if (b) '1' else '0')
            val tmp = File("${metaFile.absolutePath}.tmp")
            tmp.writeText(sb.toString(), Charsets.UTF_8)
            if (!tmp.renameTo(metaFile)) {
                metaFile.writeText(sb.toString(), Charsets.UTF_8)
                tmp.delete()
            }
        } catch (_: Exception) {}
    }

    private suspend fun tryParallelRangeDownload(
        itemId: String,
        url: String,
        extraHeaders: Map<String, String>,
        outFile: File,
        onProgress: suspend (Long, Long) -> Unit
    ): Long? {
        val metaFile = File("${outFile.absolutePath}.parts")
        if (!metaFile.exists() && outFile.exists() && outFile.length() > 0L) {
            return null
        }

        var totalLen = -1L
        var resolvedUrl = url
        try {
            val probeHdrs = extraHeaders + ("Range" to "bytes=0-0")
            val probeResp = executeWithHeaderFallback(url, 0L, probeHdrs)
            try {
                val ct = probeResp.header("Content-Type")?.lowercase().orEmpty()
                if (ct.contains("dash+xml") || ct.contains("mpegurl") || ct.contains("m3u") || ct.contains("text/html")) {
                    return null
                }
                if (probeResp.code != 206) return null
                val cr = probeResp.header("Content-Range").orEmpty()
                val slash = cr.lastIndexOf('/')
                if (slash < 0 || slash >= cr.length - 1) return null
                totalLen = cr.substring(slash + 1).trim().toLongOrNull() ?: return null
                if (totalLen < 1L * 1024 * 1024) return null
                resolvedUrl = probeResp.request.url.toString()
            } finally {
                probeResp.close()
            }
        } catch (_: Exception) {
            return null
        }

        val parent = outFile.parentFile
        if (parent != null && !parent.exists()) parent.mkdirs()

        var partSize = computeParallelPartSize(totalLen)
        var partCount = ((totalLen + partSize - 1L) / partSize).toInt()
        var done = BooleanArray(partCount)
        var resumed = false

        if (metaFile.exists() && outFile.exists() && outFile.length() == totalLen) {
            try {
                val lines = metaFile.readLines(Charsets.UTF_8)
                if (lines.size >= 2) {
                    val hdr = lines[0].split(":")
                    if (hdr.size >= 3) {
                        val savedTotal = hdr[0].toLongOrNull() ?: -1L
                        val savedPartSize = hdr[1].toLongOrNull() ?: -1L
                        val savedCount = hdr[2].toIntOrNull() ?: -1
                        val bits = lines[1].trim()
                        if (savedTotal == totalLen && savedPartSize > 0L && savedCount > 0 && bits.length >= savedCount) {
                            partSize = savedPartSize
                            partCount = savedCount
                            done = BooleanArray(partCount) { i -> bits[i] == '1' }
                            resumed = true
                        }
                    }
                }
            } catch (_: Exception) {}
        }

        val pendingQueue = ConcurrentLinkedQueue<Int>()
        var initialDoneBytes = 0L
        for (i in 0 until partCount) {
            if (done[i]) {
                val s = i.toLong() * partSize
                val e = minOf(totalLen - 1L, s + partSize - 1L)
                initialDoneBytes += (e - s + 1L)
            } else {
                pendingQueue.add(i)
            }
        }
        if (pendingQueue.isEmpty()) {
            try { metaFile.delete() } catch (_: Exception) {}
            onProgress(totalLen, totalLen)
            return totalLen
        }

        val downloaded = AtomicLong(initialDoneBytes)
        val lastEmitMs = AtomicLong(0L)
        val metaLock = Any()
        val anyFailed = AtomicBoolean(false)
        var raf: RandomAccessFile? = null
        return try {
            if (!resumed) {
                if (outFile.exists()) outFile.delete()
                raf = RandomAccessFile(outFile, "rw")
                raf.setLength(totalLen)
                writeParallelMeta(metaFile, totalLen, partSize, done)
            } else {
                raf = RandomAccessFile(outFile, "rw")
                onProgress(initialDoneBytes, totalLen)
            }
            val channel = raf.channel
            class InFlightPart(
                val idx: Int,
                val start: Long,
                val end: Long,
                val partLen: Long,
            ) {
                val primaryPos = AtomicLong(start)
                val maxWritten = AtomicLong(0L)
                val startedAtMs = System.currentTimeMillis()
                val lastHedgeAtMs = AtomicLong(startedAtMs)
                val hedgeCount = AtomicInteger(0)
                val activeWorkers = AtomicInteger(1)
                val completed = AtomicBoolean(false)
                val responses = ConcurrentHashMap.newKeySet<Response>()

                fun addProgressUpTo(bytesFromStart: Long, globalDownloaded: AtomicLong): Long {
                    val clamped = bytesFromStart.coerceIn(0L, partLen)
                    while (true) {
                        val prev = maxWritten.get()
                        if (clamped <= prev) return globalDownloaded.get()
                        if (maxWritten.compareAndSet(prev, clamped)) {
                            return globalDownloaded.addAndGet(clamped - prev)
                        }
                    }
                }

                fun abortAll() {
                    responses.forEach { r ->
                        try { r.close() } catch (_: Exception) {}
                    }
                    responses.clear()
                }
            }

            val inFlight = ConcurrentHashMap<Int, InFlightPart>()
            val workerCount = minOf(16, maxOf(pendingQueue.size, 3))

            coroutineScope {
                (0 until workerCount).map {
                    async(Dispatchers.IO) {
                        val buf = ByteArray(256 * 1024)
                        while (isActive && !pausedItemIds.contains(itemId)) {
                            var isHedge = false
                            var part: InFlightPart? = null
                            val queuedIdx = pendingQueue.poll()
                            if (queuedIdx != null) {
                                val s = queuedIdx.toLong() * partSize
                                val e = minOf(totalLen - 1L, s + partSize - 1L)
                                part = InFlightPart(queuedIdx, s, e, e - s + 1L)
                                inFlight[queuedIdx] = part
                            } else {
                                if (inFlight.isEmpty()) break
                                val now = System.currentTimeMillis()
                                var best: InFlightPart? = null
                                var bestRemaining = -1L
                                for (cand in inFlight.values) {
                                    if (cand.completed.get()) continue
                                    val rem = cand.end - cand.primaryPos.get() + 1L
                                    if (rem < 128L * 1024) continue
                                    if (cand.hedgeCount.get() >= 2) continue
                                    val sinceHedge = now - cand.lastHedgeAtMs.get()
                                    val age = now - cand.startedAtMs
                                    if (age >= 350L && sinceHedge >= 400L && rem > bestRemaining) {
                                        bestRemaining = rem
                                        best = cand
                                    }
                                }
                                if (best != null) {
                                    val prevHedge = best.lastHedgeAtMs.get()
                                    if (best.lastHedgeAtMs.compareAndSet(prevHedge, now)) {
                                        val hc = best.hedgeCount.incrementAndGet()
                                        if (hc <= 2 && !best.completed.get()) {
                                            best.activeWorkers.incrementAndGet()
                                            part = best
                                            isHedge = true
                                        }
                                    }
                                }
                                if (part == null) {
                                    if (inFlight.isEmpty()) break
                                    delay(70L)
                                    continue
                                }
                            }

                            val active = part
                            val start = active.start
                            val end = active.end
                            // Hedges start strictly at primary's contiguous flushed offset so zero gaps are possible
                            var pos = if (isHedge) active.primaryPos.get().coerceIn(start, end) else start
                            var partOk = false
                            val maxAttempts = if (isHedge) 1 else 4
                            for (attempt in 1..maxAttempts) {
                                if (pausedItemIds.contains(itemId) || !isActive || active.completed.get()) break
                                if (pos > end) {
                                    partOk = true
                                    break
                                }
                                val rangeHdrs = extraHeaders + ("Range" to "bytes=$pos-$end")
                                val resp = executeWithHeaderFallback(resolvedUrl, 0L, rangeHdrs)
                                try {
                                    if (active.completed.get() || pausedItemIds.contains(itemId) || !isActive) {
                                        break
                                    }
                                    active.responses.add(resp)
                                    if (resp.code != 206 && !(resp.code == 200 && pos == 0L && end == totalLen - 1L)) {
                                        throw IllegalStateException("Range HTTP ${resp.code}")
                                    }
                                    val body = resp.body ?: throw IllegalStateException("Empty body")
                                    BufferedInputStream(body.byteStream(), 256 * 1024).use { inp ->
                                        while (isActive && !pausedItemIds.contains(itemId) && !active.completed.get() && pos <= end) {
                                            val maxRead = minOf(buf.size.toLong(), end - pos + 1L).toInt()
                                            val n = inp.read(buf, 0, maxRead)
                                            if (n == -1) break
                                            val bb = ByteBuffer.wrap(buf, 0, n)
                                            var off = pos
                                            while (bb.hasRemaining()) {
                                                off += channel.write(bb, off)
                                            }
                                            pos += n
                                            if (!isHedge) {
                                                active.primaryPos.set(pos)
                                            }
                                            val got = active.addProgressUpTo(pos - start, downloaded)
                                            val now = System.currentTimeMillis()
                                            val prev = lastEmitMs.get()
                                            if (now - prev >= 450L && lastEmitMs.compareAndSet(prev, now)) {
                                                onProgress(got.coerceAtMost(totalLen), totalLen)
                                            }
                                        }
                                    }
                                    if (pos > end) {
                                        partOk = true
                                        break
                                    }
                                } catch (ce: CancellationException) {
                                    throw ce
                                } catch (_: Exception) {
                                    if (!isHedge && attempt < maxAttempts && !active.completed.get() && !pausedItemIds.contains(itemId)) {
                                        delay(200L * attempt)
                                    }
                                } finally {
                                    active.responses.remove(resp)
                                    try { resp.close() } catch (_: Exception) {}
                                }
                            }
                            if (partOk) {
                                if (active.completed.compareAndSet(false, true)) {
                                    inFlight.remove(active.idx)
                                    active.abortAll()
                                    val got = active.addProgressUpTo(active.partLen, downloaded)
                                    synchronized(metaLock) {
                                        done[active.idx] = true
                                        writeParallelMeta(metaFile, totalLen, partSize, done)
                                    }
                                    val now = System.currentTimeMillis()
                                    val prev = lastEmitMs.get()
                                    if (now - prev >= 450L && lastEmitMs.compareAndSet(prev, now)) {
                                        onProgress(got.coerceAtMost(totalLen), totalLen)
                                    }
                                }
                            } else if (!active.completed.get()) {
                                val left = active.activeWorkers.decrementAndGet()
                                if (pausedItemIds.contains(itemId) || !isActive) break
                                if (left <= 0 && !active.completed.get()) {
                                    inFlight.remove(active.idx)
                                    anyFailed.set(true)
                                    break
                                }
                            }
                        }
                    }
                }.awaitAll()
            }

            if (pausedItemIds.contains(itemId) || !currentCoroutineContext().isActive) {
                return readParallelCompletedBytes(metaFile) ?: downloaded.get()
            }
            if (anyFailed.get() || done.any { !it }) {
                // Keep partial file and .parts sidecar so Resume / Retry picks up from exact %!
                null
            } else {
                try { metaFile.delete() } catch (_: Exception) {}
                onProgress(totalLen, totalLen)
                totalLen
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: Exception) {
            null
        } finally {
            try { raf?.close() } catch (_: Exception) {}
        }
    }

    private suspend fun processBodyStream(
        item: DownloadItem,
        body: okhttp3.ResponseBody,
        tempFile: File,
        targetFile: File,
        initialDownloadedBytes: Long,
        totalBytesEstimated: Long
    ) {
        val append = (initialDownloadedBytes > 0)
        var downloaded = initialDownloadedBytes
        var total = totalBytesEstimated

        var lastSpeedSampleTime = System.currentTimeMillis()
        var bytesAtLastSample = downloaded
        var lastDbUpdateTime = System.currentTimeMillis()
        var currentSpeedStr = "0 KB/s"

        try {
            BufferedInputStream(body.byteStream(), 256 * 1024).use { input ->
                BufferedOutputStream(FileOutputStream(tempFile, append), 256 * 1024).use { output ->
                    val buffer = ByteArray(256 * 1024)
                    var bytesRead: Int

                    while (input.read(buffer).also { bytesRead = it } != -1) {
                        if (pausedItemIds.contains(item.id) || !currentCoroutineContext().isActive) {
                            output.flush()
                            ensurePausedState(item.id, tempFile)
                            return
                        }

                        output.write(buffer, 0, bytesRead)
                        downloaded += bytesRead

                        if (total <= 0 && body.contentLength() > 0) {
                            total = body.contentLength()
                        }

                        val now = System.currentTimeMillis()
                        // Update speed every 700ms
                        if (now - lastSpeedSampleTime >= 700) {
                            val bytesDelta = downloaded - bytesAtLastSample
                            val timeSeconds = (now - lastSpeedSampleTime) / 1000.0
                            if (timeSeconds > 0) {
                                val speedBytesPerSec = (bytesDelta / timeSeconds).toLong()
                                currentSpeedStr = formatSpeed(speedBytesPerSec)
                            }
                            lastSpeedSampleTime = now
                            bytesAtLastSample = downloaded
                        }

                        // Update DB every 900ms
                        if (now - lastDbUpdateTime >= 900) {
                            if (pausedItemIds.contains(item.id) || !currentCoroutineContext().isActive) {
                                output.flush()
                                ensurePausedState(item.id, tempFile)
                                return
                            }
                            val progress = if (total > 0) (downloaded.toFloat() / total).coerceIn(0f, 1f) else 0f
                            dao.update(
                                item.copy(
                                    downloadedBytes = downloaded,
                                    totalBytes = total,
                                    progress = progress,
                                    speedFormatted = currentSpeedStr,
                                    status = DownloadStatus.DOWNLOADING,
                                    errorMessage = null
                                )
                            )
                            lastDbUpdateTime = now
                        }
                    }
                    output.flush()
                }
            }
        } catch (e: Throwable) {
            if (e is CancellationException || pausedItemIds.contains(item.id) || !currentCoroutineContext().isActive) {
                ensurePausedState(item.id, tempFile)
                return
            }
            throw e
        }

        if (pausedItemIds.contains(item.id) || !currentCoroutineContext().isActive) {
            ensurePausedState(item.id, tempFile)
            return
        }

        // Rename temp to target
        if (targetFile.exists()) targetFile.delete()
        val success = tempFile.renameTo(targetFile)
        val finalPath = if (success) targetFile.absolutePath else tempFile.absolutePath

        val completedItem = item.copy(
            downloadedBytes = downloaded,
            totalBytes = if (total > 0) total else downloaded,
            progress = 1.0f,
            speedFormatted = "",
            localFilePath = finalPath,
            status = DownloadStatus.COMPLETED,
            completedAt = System.currentTimeMillis(),
            errorMessage = null
        )
        dao.update(completedItem)

        // Export to phone Gallery so it shows up in user's Gallery app immediately!
        exportVideoToGallery(File(finalPath), completedItem)
    }

    /**
     * Complete HLS download handler:
     * - Fetches playlist
     * - Resolves master/variant playlist
     * - Extracts all segment URIs
     * - Downloads and appends media segments into tempFile
     * - Marks as COMPLETED
     */
    private suspend fun downloadHlsStream(
        item: DownloadItem,
        hlsUrl: String,
        tempFile: File,
        targetFile: File,
        initialContent: String? = null,
        extraHeaders: Map<String, String> = emptyMap()
    ) {
        val playlistText = if (!initialContent.isNullOrBlank()) {
            initialContent
        } else {
            val resp = executeWithHeaderFallback(hlsUrl, 0L, extraHeaders)
            if (!resp.isSuccessful || resp.body == null) {
                val code = resp.code
                resp.close()
                throw IllegalStateException("Failed to load HLS playlist: HTTP $code")
            }
            val text = resp.body!!.string()
            resp.close()
            text
        }

        var mediaPlaylistUrl = hlsUrl
        var mediaPlaylistContent = playlistText

        // Check if Master Playlist
        if (playlistText.contains("#EXT-X-STREAM-INF")) {
            val targetDigits = item.quality.filter { it.isDigit() }
            val lines = playlistText.lines()
            var selectedUri: String? = null
            var highestBandwidthUri: String? = null
            var maxBandwidth = 0L

            var i = 0
            while (i < lines.size) {
                val line = lines[i].trim()
                if (line.startsWith("#EXT-X-STREAM-INF")) {
                    val bandwidthMatch = Regex("BANDWIDTH=(\\d+)").find(line)
                    val bw = bandwidthMatch?.groupValues?.get(1)?.toLongOrNull() ?: 0L
                    val resMatch = Regex("RESOLUTION=(\\d+x\\d+)").find(line)?.value ?: ""

                    var nextLine = ""
                    var j = i + 1
                    while (j < lines.size) {
                        val candidate = lines[j].trim()
                        if (candidate.isNotBlank() && !candidate.startsWith("#")) {
                            nextLine = candidate
                            break
                        }
                        j++
                    }

                    if (nextLine.isNotBlank()) {
                        if (bw > maxBandwidth) {
                            maxBandwidth = bw
                            highestBandwidthUri = nextLine
                        }
                        if (targetDigits.isNotBlank() && (line.contains(targetDigits) || resMatch.contains(targetDigits))) {
                            selectedUri = nextLine
                            break
                        }
                    }
                }
                i++
            }

            val chosenVariant = selectedUri ?: highestBandwidthUri
            if (!chosenVariant.isNullOrBlank()) {
                mediaPlaylistUrl = resolveUrl(hlsUrl, chosenVariant)
                val resp = executeWithHeaderFallback(mediaPlaylistUrl, 0L, extraHeaders)
                if (resp.isSuccessful && resp.body != null) {
                    mediaPlaylistContent = resp.body!!.string()
                    resp.close()
                } else {
                    resp.close()
                }
            }
        }

        // Parse media segments
        val segmentUrls = mutableListOf<String>()
        mediaPlaylistContent.lines().forEach { rawLine ->
            val line = rawLine.trim()
            if (line.isNotBlank() && !line.startsWith("#")) {
                segmentUrls.add(resolveUrl(mediaPlaylistUrl, line))
            }
        }

        if (segmentUrls.isEmpty()) {
            if (pausedItemIds.contains(item.id) || !currentCoroutineContext().isActive) {
                ensurePausedState(item.id, tempFile)
                return
            }
            throw IllegalStateException("No media segments found in HLS playlist")
        }

        val totalSegments = segmentUrls.size
        val stableKey = item.id.hashCode().toUInt().toString(16)
        val segDir = File(targetFile.parentFile, "${targetFile.nameWithoutExtension}_${stableKey}_hls_tmp")
        if (!segDir.exists()) segDir.mkdirs()

        val downloadedAtomic = AtomicLong(0L)
        val completedCount = AtomicInteger(0)
        val speedSampleAt = AtomicLong(System.currentTimeMillis())
        val bytesAtSample = AtomicLong(0L)
        val lastDbUpdateAt = AtomicLong(0L)
        var currentSpeedStr = "0 KB/s"
        val pendingQueue = ConcurrentLinkedQueue<Int>()

        for (idx in segmentUrls.indices) {
            val f = File(segDir, "s_%05d.bin".format(idx))
            if (f.exists() && f.length() > 0L) {
                downloadedAtomic.addAndGet(f.length())
                completedCount.incrementAndGet()
            } else {
                pendingQueue.add(idx)
            }
        }
        bytesAtSample.set(downloadedAtomic.get())

        val firstError = AtomicReference<Throwable?>(null)
        var hlsSucceeded = false
        try {
            val inFlight = ConcurrentHashMap<Int, LongArray>() // idx -> [startedAtMs, lastHedgeAtMs, hedgeCount, activeWorkers]
            val completedFlags = Array(totalSegments) { i ->
                val f = File(segDir, "s_%05d.bin".format(i))
                AtomicBoolean(f.exists() && f.length() > 0L)
            }
            val workerCount = minOf(16, maxOf(pendingQueue.size, if (pendingQueue.isNotEmpty()) 2 else 0))
            if (workerCount > 0) {
                coroutineScope {
                    (0 until workerCount).map {
                        async(Dispatchers.IO) {
                            while (isActive && !pausedItemIds.contains(item.id) && firstError.get() == null) {
                                var isHedge = false
                                var hedgeTag = 0
                                var activeIdx = -1
                                val queuedIdx = pendingQueue.poll()
                                if (queuedIdx != null) {
                                    val now = System.currentTimeMillis()
                                    inFlight[queuedIdx] = longArrayOf(now, now, 0L, 1L)
                                    activeIdx = queuedIdx
                                } else {
                                    if (inFlight.isEmpty()) break
                                    val now = System.currentTimeMillis()
                                    var bestIdx = -1
                                    var bestAge = -1L
                                    for ((candIdx, meta) in inFlight.entries) {
                                        if (completedFlags[candIdx].get()) continue
                                        synchronized(meta) {
                                            val age = now - meta[0]
                                            val sinceHedge = now - meta[1]
                                            if (meta[2] < 2L && age >= 500L && sinceHedge >= 450L && age > bestAge) {
                                                bestAge = age
                                                bestIdx = candIdx
                                            }
                                        }
                                    }
                                    if (bestIdx >= 0) {
                                        val meta = inFlight[bestIdx]
                                        if (meta != null) {
                                            synchronized(meta) {
                                                if (!completedFlags[bestIdx].get() && meta[2] < 2L) {
                                                    meta[2] += 1L
                                                    meta[3] += 1L
                                                    meta[1] = now
                                                    hedgeTag = meta[2].toInt()
                                                    activeIdx = bestIdx
                                                    isHedge = true
                                                }
                                            }
                                        }
                                    }
                                    if (activeIdx < 0) {
                                        if (inFlight.isEmpty()) break
                                        delay(80L)
                                        continue
                                    }
                                }

                                val dest = File(segDir, "s_%05d.bin".format(activeIdx))
                                if (completedFlags[activeIdx].get() || (dest.exists() && dest.length() > 0L)) {
                                    if (completedFlags[activeIdx].compareAndSet(false, true)) {
                                        downloadedAtomic.addAndGet(dest.length())
                                        completedCount.incrementAndGet()
                                    }
                                    inFlight.remove(activeIdx)
                                    continue
                                }
                                var data: ByteArray? = null
                                var segErr: Throwable? = null
                                try {
                                    val maxAttempts = if (isHedge) 1 else 4
                                    for (attempt in 1..maxAttempts) {
                                        if (pausedItemIds.contains(item.id) || !isActive || completedFlags[activeIdx].get()) break
                                        try {
                                            val segResp = executeWithHeaderFallback(segmentUrls[activeIdx], 0L, extraHeaders)
                                            try {
                                                if (segResp.isSuccessful && segResp.body != null) {
                                                    data = segResp.body!!.bytes()
                                                    break
                                                }
                                            } finally {
                                                segResp.close()
                                            }
                                        } catch (ce: CancellationException) {
                                            throw ce
                                        } catch (e: Throwable) {
                                            segErr = e
                                        }
                                        if (attempt < maxAttempts && !pausedItemIds.contains(item.id) && !completedFlags[activeIdx].get()) delay(200L * attempt)
                                    }
                                    if (pausedItemIds.contains(item.id) || !isActive) break
                                    val segBytes = data
                                    if (segBytes == null || segBytes.isEmpty()) {
                                        segErr = segErr ?: IllegalStateException("Segment $activeIdx failed")
                                    } else if (completedFlags[activeIdx].compareAndSet(false, true)) {
                                        inFlight.remove(activeIdx)
                                        segErr = null
                                        val tmp = File(segDir, "s_%05d_h$hedgeTag.tmp".format(activeIdx))
                                        tmp.writeBytes(segBytes)
                                        if (!tmp.renameTo(dest)) {
                                            dest.writeBytes(segBytes)
                                            tmp.delete()
                                        }
                                        val got = downloadedAtomic.addAndGet(segBytes.size.toLong())
                                        val done = completedCount.incrementAndGet()
                                        val now = System.currentTimeMillis()
                                        val prevS = speedSampleAt.get()
                                        if (now - prevS >= 550L && speedSampleAt.compareAndSet(prevS, now)) {
                                            val prevB = bytesAtSample.getAndSet(got)
                                            val secs = (now - prevS) / 1000.0
                                            if (secs > 0.0 && got >= prevB) {
                                                currentSpeedStr = formatSpeed(((got - prevB) / secs).toLong())
                                            }
                                        }
                                        val prevDb = lastDbUpdateAt.get()
                                        if (done >= totalSegments || (now - prevDb >= 600L && lastDbUpdateAt.compareAndSet(prevDb, now))) {
                                            val progress = (done.toFloat() / totalSegments).coerceIn(0f, 0.99f)
                                            val estTotal = if (progress > 0f) (got / progress).toLong() else 0L
                                            dao.update(
                                                item.copy(
                                                    downloadedBytes = got,
                                                    totalBytes = estTotal,
                                                    progress = progress,
                                                    speedFormatted = currentSpeedStr,
                                                    status = DownloadStatus.DOWNLOADING,
                                                    errorMessage = null
                                                )
                                            )
                                        }
                                    }
                                } finally {
                                    val meta = inFlight[activeIdx]
                                    if (meta != null && !completedFlags[activeIdx].get()) {
                                        var left = 0L
                                        synchronized(meta) {
                                            meta[3] -= 1L
                                            left = meta[3]
                                        }
                                        if (left <= 0L && !completedFlags[activeIdx].get()) {
                                            inFlight.remove(activeIdx)
                                            if (!pausedItemIds.contains(item.id) && isActive && segErr != null) {
                                                firstError.compareAndSet(null, segErr)
                                            }
                                        }
                                    }
                                }
                                if (firstError.get() != null) break
                            }
                        }
                    }.awaitAll()
                }
            }

            if (pausedItemIds.contains(item.id) || !currentCoroutineContext().isActive) {
                val cur = downloadedAtomic.get()
                val progress = (completedCount.get().toFloat() / totalSegments).coerceIn(0f, 0.99f)
                dao.update(item.copy(status = DownloadStatus.PAUSED, downloadedBytes = cur, progress = progress, speedFormatted = "", errorMessage = null))
                return
            }
            firstError.get()?.let { throw it }

            var downloadedBytes = 0L
            val copyBuf = ByteArray(256 * 1024)
            BufferedOutputStream(FileOutputStream(tempFile, false), 256 * 1024).use { output ->
                for (idx in segmentUrls.indices) {
                    val f = File(segDir, "s_%05d.bin".format(idx))
                    if (f.exists() && f.length() > 0L) {
                        BufferedInputStream(f.inputStream(), 256 * 1024).use { inp ->
                            while (true) {
                                val n = inp.read(copyBuf)
                                if (n == -1) break
                                output.write(copyBuf, 0, n)
                                downloadedBytes += n
                            }
                        }
                    }
                }
                output.flush()
            }

            if (targetFile.exists()) targetFile.delete()
            val success = tempFile.renameTo(targetFile)
            val finalPath = if (success) targetFile.absolutePath else tempFile.absolutePath
            hlsSucceeded = true

            val completedItem = item.copy(
                downloadedBytes = downloadedBytes,
                totalBytes = downloadedBytes,
                progress = 1.0f,
                speedFormatted = "",
                localFilePath = finalPath,
                status = DownloadStatus.COMPLETED,
                completedAt = System.currentTimeMillis(),
                errorMessage = null
            )
            dao.update(completedItem)
            exportVideoToGallery(File(finalPath), completedItem)
        } catch (e: Throwable) {
            if (e is CancellationException || pausedItemIds.contains(item.id) || !currentCoroutineContext().isActive) {
                val cur = downloadedAtomic.get()
                val progress = (completedCount.get().toFloat() / totalSegments).coerceIn(0f, 0.99f)
                dao.update(item.copy(status = DownloadStatus.PAUSED, downloadedBytes = cur, progress = progress, speedFormatted = "", errorMessage = null))
                return
            }
            throw e
        } finally {
            if (hlsSucceeded) {
                try { segDir.deleteRecursively() } catch (_: Exception) {}
            }
        }
    }

    private data class DashTimelineItem(val t: Long, val d: Long, val r: Long)

    private data class DashTpl(
        var initialization: String = "",
        var media: String = "",
        var startNumber: Long = 1L,
        var timescale: Long = 1L,
        var duration: Long = 0L,
        var timeline: MutableList<DashTimelineItem> = mutableListOf()
    ) {
        fun copyTpl() = DashTpl(initialization, media, startNumber, timescale, duration, timeline.toMutableList())
    }

    private data class DashSeg(val url: String, val rangeStart: Long = -1L, val rangeEnd: Long = -1L)

    private data class DashLst(
        var initUrl: String = "",
        var initStart: Long = -1L,
        var initEnd: Long = -1L,
        var segments: MutableList<DashSeg> = mutableListOf()
    ) {
        fun copyLst() = DashLst(initUrl, initStart, initEnd, segments.toMutableList())
    }

    private data class DashRep(
        val id: String,
        val mimeType: String,
        val codecs: String,
        val width: Int,
        val height: Int,
        val bandwidth: Long,
        val baseUrl: String,
        val template: DashTpl?,
        val list: DashLst?,
        val singleFile: Boolean
    )

    private fun parseIsoSeconds(raw: String?): Double {
        if (raw.isNullOrBlank()) return 0.0
        val m = Regex("P(?:(\\d+)D)?(?:T(?:(\\d+)H)?(?:(\\d+)M)?(?:([0-9.]+)S)?)?")
            .find(raw.trim().uppercase()) ?: return 0.0
        val d = m.groupValues[1].toDoubleOrNull() ?: 0.0
        val h = m.groupValues[2].toDoubleOrNull() ?: 0.0
        val mn = m.groupValues[3].toDoubleOrNull() ?: 0.0
        val s = m.groupValues[4].toDoubleOrNull() ?: 0.0
        return d * 86400.0 + h * 3600.0 + mn * 60.0 + s
    }

    private fun parseDashRange(raw: String?): Pair<Long, Long> {
        if (raw.isNullOrBlank()) return -1L to -1L
        val parts = raw.trim().split("-")
        if (parts.size != 2) return -1L to -1L
        val s = parts[0].trim().toLongOrNull() ?: return -1L to -1L
        val e = parts[1].trim().toLongOrNull() ?: return -1L to -1L
        return if (s >= 0L && e >= s) s to e else -1L to -1L
    }

    private fun expandDashTpl(tpl: String, id: String, bw: Long, num: Long, time: Long): String {
        var out = tpl.replace("\$\$", "__DOLLAR__")
            .replace("\$RepresentationID\$", id)
            .replace("\$Bandwidth\$", bw.toString())
            .replace("\$Time\$", time.toString())
        out = Regex("\\\$Number%0?(\\d+)d\\\$").replace(out) { m ->
            val w = m.groupValues[1].toIntOrNull() ?: 1
            num.toString().padStart(w, '0')
        }
        return out.replace("\$Number\$", num.toString()).replace("__DOLLAR__", "\$")
    }

    private suspend fun downloadDashBytes(
        url: String,
        headers: Map<String, String>,
        rangeStart: Long = -1L,
        rangeEnd: Long = -1L
    ): ByteArray {
        val hasRange = rangeStart >= 0L && rangeEnd >= rangeStart
        val hdrs = if (hasRange) headers + ("Range" to "bytes=$rangeStart-$rangeEnd") else headers
        var lastErr: Exception? = null
        for (attempt in 1..3) {
            val resp = executeWithHeaderFallback(url, 0L, hdrs)
            try {
                if (!resp.isSuccessful || resp.body == null) {
                    throw IllegalStateException("HTTP ${resp.code}")
                }
                val raw = resp.body!!.bytes()
                if (hasRange && resp.code == 200 && raw.size > (rangeEnd - rangeStart + 1)) {
                    val from = rangeStart.toInt().coerceIn(0, raw.size)
                    val to = (rangeEnd.toInt() + 1).coerceIn(from, raw.size)
                    return raw.copyOfRange(from, to)
                }
                return raw
            } catch (e: Exception) {
                lastErr = e
                if (attempt < 3) delay(350)
            } finally {
                resp.close()
            }
        }
        throw (lastErr ?: IllegalStateException("DASH segment download failed"))
    }

    private suspend fun downloadDashRepFile(
        item: DownloadItem,
        rep: DashRep,
        durationSec: Double,
        headers: Map<String, String>,
        outFile: File,
        onProgress: suspend (Float, Long) -> Unit
    ): Long {
        if (rep.singleFile) {
            val doneMarker = File("${outFile.absolutePath}.done")
            val partsMeta = File("${outFile.absolutePath}.parts")
            if (outFile.exists() && outFile.length() > 0L && !partsMeta.exists() && doneMarker.exists()) {
                val len = outFile.length()
                onProgress(1f, len)
                return len
            }
            val fastBytes = tryParallelRangeDownload(
                itemId = item.id,
                url = rep.baseUrl,
                extraHeaders = headers,
                outFile = outFile,
                onProgress = { got, total ->
                    val f = if (total > 0L) (got.toFloat() / total).coerceIn(0f, 1f) else 0.35f
                    onProgress(f, got)
                }
            )
            if (fastBytes != null && fastBytes > 0L) {
                if (!pausedItemIds.contains(item.id) && currentCoroutineContext().isActive) {
                    try { doneMarker.writeText("ok") } catch (_: Exception) {}
                }
                return fastBytes
            }
            if (pausedItemIds.contains(item.id) || !currentCoroutineContext().isActive) {
                return readParallelCompletedBytes(partsMeta) ?: 0L
            }
            if (partsMeta.exists()) {
                throw IllegalStateException("Download interrupted — tap Resume to continue")
            }

            var written = 0L
            val resp = executeWithHeaderFallback(rep.baseUrl, 0L, headers)
            try {
                if (!resp.isSuccessful || resp.body == null) {
                    throw IllegalStateException("HTTP ${resp.code}")
                }
                val total = resp.body!!.contentLength().coerceAtLeast(0L)
                BufferedInputStream(resp.body!!.byteStream(), 256 * 1024).use { inp ->
                    BufferedOutputStream(FileOutputStream(outFile, false), 256 * 1024).use { out ->
                        val buf = ByteArray(256 * 1024)
                        var lastEmit = 0L
                        while (currentCoroutineContext().isActive && !pausedItemIds.contains(item.id)) {
                            val n = inp.read(buf)
                            if (n == -1) break
                            out.write(buf, 0, n)
                            written += n
                            val now = System.currentTimeMillis()
                            if (now - lastEmit >= 500L) {
                                lastEmit = now
                                val f = if (total > 0L) (written.toFloat() / total).coerceIn(0f, 1f) else 0.35f
                                onProgress(f, written)
                            }
                        }
                        out.flush()
                    }
                }
            } finally {
                resp.close()
            }
            return written
        }

        val segs = mutableListOf<DashSeg>()
        var initSeg: DashSeg? = null
        val tpl = rep.template
        if (tpl != null && tpl.media.isNotEmpty()) {
            if (tpl.initialization.isNotEmpty()) {
                initSeg = DashSeg(resolveUrl(rep.baseUrl, expandDashTpl(tpl.initialization, rep.id, rep.bandwidth, tpl.startNumber, 0L)))
            }
            if (tpl.timeline.isNotEmpty()) {
                var num = tpl.startNumber
                var t = 0L
                for (entry in tpl.timeline) {
                    if (entry.t >= 0L) t = entry.t
                    val repeats = when {
                        entry.r >= 0L -> entry.r + 1L
                        durationSec > 0.0 && entry.d > 0L -> {
                            val rem = ((durationSec * tpl.timescale).toLong() - t).coerceAtLeast(0L)
                            ((rem + entry.d - 1L) / entry.d).coerceAtLeast(1L)
                        }
                        else -> 1L
                    }
                    for (ri in 0 until repeats) {
                        if (segs.size >= 20000) break
                        segs.add(DashSeg(resolveUrl(rep.baseUrl, expandDashTpl(tpl.media, rep.id, rep.bandwidth, num, t))))
                        t += entry.d
                        num++
                    }
                }
            } else if (tpl.duration > 0L && durationSec > 0.0) {
                val total = ceil((durationSec * tpl.timescale) / tpl.duration.toDouble()).toInt().coerceIn(1, 20000)
                for (i in 0 until total) {
                    val num = tpl.startNumber + i
                    val t = i.toLong() * tpl.duration
                    segs.add(DashSeg(resolveUrl(rep.baseUrl, expandDashTpl(tpl.media, rep.id, rep.bandwidth, num, t))))
                }
            }
        } else if (rep.list != null && rep.list.segments.isNotEmpty()) {
            if (rep.list.initUrl.isNotEmpty()) initSeg = DashSeg(rep.list.initUrl, rep.list.initStart, rep.list.initEnd)
            segs.addAll(rep.list.segments)
        }
        if (segs.isEmpty()) throw IllegalStateException("No DASH segments found")

        val doneMarker = File("${outFile.absolutePath}.done")
        if (outFile.exists() && outFile.length() > 0L && doneMarker.exists()) {
            val len = outFile.length()
            onProgress(1f, len)
            return len
        }
        val segDir = File(outFile.parentFile, "${outFile.nameWithoutExtension}_segs")
        if (!segDir.exists()) segDir.mkdirs()

        val downloadedAtomic = AtomicLong(0L)
        val completedCount = AtomicInteger(0)
        val lastEmitMs = AtomicLong(0L)
        val firstError = AtomicReference<Throwable?>(null)
        val pendingQueue = ConcurrentLinkedQueue<Int>()

        val initFile = File(segDir, "init.bin")
        if (initSeg != null && (!initFile.exists() || initFile.length() == 0L)) {
            val b = downloadDashBytes(initSeg.url, headers, initSeg.rangeStart, initSeg.rangeEnd)
            initFile.writeBytes(b)
        }
        if (initFile.exists()) downloadedAtomic.addAndGet(initFile.length())

        for (idx in segs.indices) {
            val f = File(segDir, "d_%05d.bin".format(idx))
            if (f.exists() && f.length() > 0L) {
                downloadedAtomic.addAndGet(f.length())
                completedCount.incrementAndGet()
            } else {
                pendingQueue.add(idx)
            }
        }
        if (completedCount.get() > 0) {
            onProgress((completedCount.get().toFloat() / segs.size.toFloat()).coerceIn(0f, 1f), downloadedAtomic.get())
        }

        val inFlight = ConcurrentHashMap<Int, LongArray>() // idx -> [startedAtMs, lastHedgeAtMs, hedgeCount, activeWorkers]
        val completedFlags = Array(segs.size) { i ->
            val f = File(segDir, "d_%05d.bin".format(i))
            AtomicBoolean(f.exists() && f.length() > 0L)
        }
        val workerCount = minOf(16, maxOf(pendingQueue.size, if (pendingQueue.isNotEmpty()) 2 else 0))
        if (workerCount > 0) {
            coroutineScope {
                (0 until workerCount).map {
                    async(Dispatchers.IO) {
                        while (isActive && !pausedItemIds.contains(item.id) && firstError.get() == null) {
                            var isHedge = false
                            var hedgeTag = 0
                            var activeIdx = -1
                            val queuedIdx = pendingQueue.poll()
                            if (queuedIdx != null) {
                                val now = System.currentTimeMillis()
                                inFlight[queuedIdx] = longArrayOf(now, now, 0L, 1L)
                                activeIdx = queuedIdx
                            } else {
                                if (inFlight.isEmpty()) break
                                val now = System.currentTimeMillis()
                                var bestIdx = -1
                                var bestAge = -1L
                                for ((candIdx, meta) in inFlight.entries) {
                                    if (completedFlags[candIdx].get()) continue
                                    synchronized(meta) {
                                        val age = now - meta[0]
                                        val sinceHedge = now - meta[1]
                                        if (meta[2] < 2L && age >= 500L && sinceHedge >= 450L && age > bestAge) {
                                            bestAge = age
                                            bestIdx = candIdx
                                        }
                                    }
                                }
                                if (bestIdx >= 0) {
                                    val meta = inFlight[bestIdx]
                                    if (meta != null) {
                                        synchronized(meta) {
                                            if (!completedFlags[bestIdx].get() && meta[2] < 2L) {
                                                meta[2] += 1L
                                                meta[3] += 1L
                                                meta[1] = now
                                                hedgeTag = meta[2].toInt()
                                                activeIdx = bestIdx
                                                isHedge = true
                                            }
                                        }
                                    }
                                }
                                if (activeIdx < 0) {
                                    if (inFlight.isEmpty()) break
                                    delay(80L)
                                    continue
                                }
                            }

                            val seg = segs[activeIdx]
                            val dest = File(segDir, "d_%05d.bin".format(activeIdx))
                            if (completedFlags[activeIdx].get() || (dest.exists() && dest.length() > 0L)) {
                                if (completedFlags[activeIdx].compareAndSet(false, true)) {
                                    downloadedAtomic.addAndGet(dest.length())
                                    completedCount.incrementAndGet()
                                }
                                inFlight.remove(activeIdx)
                                continue
                            }
                            var segErr: Throwable? = null
                            try {
                                val data = downloadDashBytes(seg.url, headers, seg.rangeStart, seg.rangeEnd)
                                if (pausedItemIds.contains(item.id) || !isActive) break
                                if (completedFlags[activeIdx].compareAndSet(false, true)) {
                                    inFlight.remove(activeIdx)
                                    val tmp = File(segDir, "d_%05d_h$hedgeTag.tmp".format(activeIdx))
                                    tmp.writeBytes(data)
                                    if (!tmp.renameTo(dest)) {
                                        dest.writeBytes(data)
                                        tmp.delete()
                                    }
                                    val got = downloadedAtomic.addAndGet(data.size.toLong())
                                    val done = completedCount.incrementAndGet()
                                    val now = System.currentTimeMillis()
                                    val prev = lastEmitMs.get()
                                    if (done >= segs.size || (now - prev >= 450L && lastEmitMs.compareAndSet(prev, now))) {
                                        onProgress((done.toFloat() / segs.size.toFloat()).coerceIn(0f, 1f), got)
                                    }
                                }
                            } catch (ce: CancellationException) {
                                throw ce
                            } catch (e: Throwable) {
                                segErr = e
                            } finally {
                                val meta = inFlight[activeIdx]
                                if (meta != null && !completedFlags[activeIdx].get()) {
                                    var left = 0L
                                    synchronized(meta) {
                                        meta[3] -= 1L
                                        left = meta[3]
                                    }
                                    if (left <= 0L && !completedFlags[activeIdx].get()) {
                                        inFlight.remove(activeIdx)
                                        if (!pausedItemIds.contains(item.id) && isActive && segErr != null) {
                                            firstError.compareAndSet(null, segErr)
                                        }
                                    }
                                }
                            }
                            if (firstError.get() != null) break
                        }
                    }
                }.awaitAll()
            }
        }
        if (pausedItemIds.contains(item.id) || !currentCoroutineContext().isActive) {
            return downloadedAtomic.get()
        }
        firstError.get()?.let { throw it }

        var written = 0L
        val copyBuf = ByteArray(256 * 1024)
        BufferedOutputStream(FileOutputStream(outFile, false), 256 * 1024).use { out ->
            if (initFile.exists() && initFile.length() > 0L) {
                BufferedInputStream(initFile.inputStream(), 256 * 1024).use { inp ->
                    while (true) {
                        val n = inp.read(copyBuf)
                        if (n == -1) break
                        out.write(copyBuf, 0, n)
                        written += n
                    }
                }
            }
            for (idx in segs.indices) {
                val f = File(segDir, "d_%05d.bin".format(idx))
                if (f.exists() && f.length() > 0L) {
                    BufferedInputStream(f.inputStream(), 256 * 1024).use { inp ->
                        while (true) {
                            val n = inp.read(copyBuf)
                            if (n == -1) break
                            out.write(copyBuf, 0, n)
                            written += n
                        }
                    }
                }
            }
            out.flush()
        }
        val finalLen = if (outFile.exists() && outFile.length() > 0L) outFile.length() else written
        if (!pausedItemIds.contains(item.id) && currentCoroutineContext().isActive && finalLen > 0L) {
            try { doneMarker.writeText("ok") } catch (_: Exception) {}
        }
        return finalLen
    }

    private fun probeFirstMinPtsUs(file: File, prefix: String): Long {
        val probe = MediaExtractor()
        return try {
            probe.setDataSource(file.absolutePath)
            var track = -1
            for (t in 0 until probe.trackCount) {
                val mime = probe.getTrackFormat(t).getString(MediaFormat.KEY_MIME) ?: ""
                if (mime.startsWith(prefix)) {
                    track = t
                    break
                }
            }
            if (track < 0) return 0L
            probe.selectTrack(track)
            var minPts = Long.MAX_VALUE
            var seen = 0
            while (seen < 32) {
                val idx = probe.sampleTrackIndex
                if (idx < 0) break
                if (idx == track) {
                    val t = probe.sampleTime
                    if (t >= 0L && t < minPts) minPts = t
                    seen++
                }
                if (!probe.advance()) break
            }
            if (minPts == Long.MAX_VALUE) 0L else minPts
        } catch (_: Exception) {
            0L
        } finally {
            try { probe.release() } catch (_: Exception) {}
        }
    }

    /**
     * Timestamp-interleaved single-pass MP4 muxer for DASH video.bin (+ optional audio.bin).
     * Opens each MediaExtractor only once and interleaves samples by PTS so Android MediaMuxer
     * finishes muxer.stop() in seconds instead of stalling on 2GB+ movies while preserving
     * genuine H.264/H.265 B-frame presentation timestamps.
     */
    private suspend fun remuxInterleavedDashFiles(
        itemId: String,
        videoFile: File,
        audioFile: File?,
        targetFile: File,
        onProgress: suspend (Float) -> Unit
    ): Boolean {
        val tmpOut = File(targetFile.parentFile, "${targetFile.name}.remux.tmp.mp4")
        if (tmpOut.exists()) tmpOut.delete()

        val vEx = MediaExtractor()
        val hasSeparateAudio = audioFile != null && audioFile.exists() && audioFile.length() > 0L
        val actualAudioFile = if (hasSeparateAudio) audioFile else videoFile
        var aEx: MediaExtractor? = null
        var muxer: MediaMuxer? = null
        var muxerStarted = false
        try {
            vEx.setDataSource(videoFile.absolutePath)
            var vSrc = -1
            var vFmt: MediaFormat? = null
            for (t in 0 until vEx.trackCount) {
                val fmt = vEx.getTrackFormat(t)
                if ((fmt.getString(MediaFormat.KEY_MIME) ?: "").startsWith("video/")) {
                    vSrc = t
                    vFmt = fmt
                    break
                }
            }
            if (vSrc < 0 || vFmt == null) return false
            vEx.selectTrack(vSrc)

            var aSrc = -1
            var aFmt: MediaFormat? = null
            if (actualAudioFile != null && actualAudioFile.exists() && actualAudioFile.length() > 0L) {
                val candidateAEx = MediaExtractor()
                try {
                    candidateAEx.setDataSource(actualAudioFile.absolutePath)
                    for (t in 0 until candidateAEx.trackCount) {
                        val fmt = candidateAEx.getTrackFormat(t)
                        if ((fmt.getString(MediaFormat.KEY_MIME) ?: "").startsWith("audio/")) {
                            aSrc = t
                            aFmt = fmt
                            break
                        }
                    }
                    if (aSrc >= 0) {
                        candidateAEx.selectTrack(aSrc)
                        aEx = candidateAEx
                    } else {
                        try { candidateAEx.release() } catch (_: Exception) {}
                    }
                } catch (_: Exception) {
                    try { candidateAEx.release() } catch (_: Exception) {}
                }
            }

            muxer = MediaMuxer(tmpOut.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            val vMux = muxer.addTrack(vFmt)
            val aMux = if (aSrc >= 0 && aFmt != null) {
                try { muxer.addTrack(aFmt) } catch (_: Exception) { -1 }
            } else {
                -1
            }
            muxer.start()
            muxerStarted = true

            val totalBytes = (videoFile.length() + (if (aMux >= 0 && hasSeparateAudio && audioFile != null) audioFile.length() else 0L)).coerceAtLeast(1L)
            var processedBytes = 0L
            var lastEmitMs = 0L
            var buf = ByteBuffer.allocateDirect(4 * 1024 * 1024)
            val info = MediaCodec.BufferInfo()

            var vDone = false
            var aDone = (aMux < 0 || aEx == null)
            val vMinPts = probeFirstMinPtsUs(videoFile, "video/")
            val aMinPts = if (!aDone && actualAudioFile != null) probeFirstMinPtsUs(actualAudioFile, "audio/") else 0L
            val shareAnchor = !vDone && !aDone && kotlin.math.abs(vMinPts - aMinPts) < 10_000_000L
            val vAnchorUs = if (shareAnchor) minOf(vMinPts, aMinPts) else vMinPts
            val aAnchorUs = if (shareAnchor) minOf(vMinPts, aMinPts) else aMinPts

            var lastRawVPts = vMinPts
            var lastRawAPts = aMinPts
            var vPts = if (vEx.sampleTrackIndex >= 0) {
                val t = vEx.sampleTime
                if (t >= 0L) {
                    lastRawVPts = t
                    t
                } else {
                    lastRawVPts
                }
            } else {
                Long.MAX_VALUE
            }
            if (vPts == Long.MAX_VALUE) vDone = true

            var aPts = if (!aDone && aEx != null && aEx.sampleTrackIndex >= 0) {
                val t = aEx.sampleTime
                if (t >= 0L) {
                    lastRawAPts = t
                    t
                } else {
                    lastRawAPts
                }
            } else {
                Long.MAX_VALUE
            }
            if (aPts == Long.MAX_VALUE) aDone = true

            var lastAPts = -1L

            while (!pausedItemIds.contains(itemId) && currentCoroutineContext().isActive && (!vDone || !aDone)) {
                val pickVideo = !vDone && (aDone || (vPts - vAnchorUs) <= (aPts - aAnchorUs))
                if (pickVideo) {
                    val needed = vEx.sampleSize.toInt()
                    if (needed > buf.capacity()) buf = ByteBuffer.allocateDirect(needed + 131072)
                    buf.clear()
                    val size = vEx.readSampleData(buf, 0)
                    if (size < 0) {
                        vDone = true
                    } else {
                        // Preserve genuine H.264/H.265 B-frame PTS ordering (do NOT force monotonic +1us).
                        val pts = (vPts - vAnchorUs).coerceAtLeast(0L)
                        info.offset = 0
                        info.size = size
                        info.presentationTimeUs = pts
                        info.flags = if ((vEx.sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC) != 0) MediaCodec.BUFFER_FLAG_KEY_FRAME else 0
                        muxer.writeSampleData(vMux, buf, info)
                        processedBytes += size
                        if (!vEx.advance() || vEx.sampleTrackIndex < 0) {
                            vDone = true
                            vPts = Long.MAX_VALUE
                        } else {
                            val nextT = vEx.sampleTime
                            if (nextT >= 0L) {
                                lastRawVPts = nextT
                                vPts = nextT
                            } else {
                                vPts = lastRawVPts
                            }
                        }
                    }
                } else if (aEx != null) {
                    val needed = aEx.sampleSize.toInt()
                    if (needed > buf.capacity()) buf = ByteBuffer.allocateDirect(needed + 131072)
                    buf.clear()
                    val size = aEx.readSampleData(buf, 0)
                    if (size < 0) {
                        aDone = true
                    } else {
                        var pts = (aPts - aAnchorUs).coerceAtLeast(0L)
                        if (pts <= lastAPts) pts = lastAPts + 1L
                        lastAPts = pts
                        info.offset = 0
                        info.size = size
                        info.presentationTimeUs = pts
                        info.flags = if ((aEx.sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC) != 0) MediaCodec.BUFFER_FLAG_KEY_FRAME else 0
                        muxer.writeSampleData(aMux, buf, info)
                        processedBytes += size
                        if (!aEx.advance() || aEx.sampleTrackIndex < 0) {
                            aDone = true
                            aPts = Long.MAX_VALUE
                        } else {
                            val nextT = aEx.sampleTime
                            if (nextT >= 0L) {
                                lastRawAPts = nextT
                                aPts = nextT
                            } else {
                                aPts = lastRawAPts
                            }
                        }
                    }
                } else {
                    aDone = true
                }

                val now = System.currentTimeMillis()
                if (now - lastEmitMs >= 250L) {
                    lastEmitMs = now
                    onProgress((processedBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f))
                }
            }

            if (pausedItemIds.contains(itemId) || !currentCoroutineContext().isActive) {
                try { if (muxerStarted) muxer.stop() } catch (_: Exception) {}
                muxerStarted = false
                if (tmpOut.exists()) tmpOut.delete()
                return false
            }

            muxer.stop()
            muxerStarted = false
            muxer.release()
            muxer = null

            onProgress(1f)
            if (tmpOut.exists() && tmpOut.length() > 0L) {
                if (targetFile.exists()) targetFile.delete()
                if (!tmpOut.renameTo(targetFile)) {
                    tmpOut.copyTo(targetFile, overwrite = true)
                    tmpOut.delete()
                }
                return true
            }
            return false
        } finally {
            try { vEx.release() } catch (_: Exception) {}
            try { aEx?.release() } catch (_: Exception) {}
            try { if (muxerStarted) muxer?.stop() } catch (_: Exception) {}
            try { muxer?.release() } catch (_: Exception) {}
            if (tmpOut.exists() && !pausedItemIds.contains(itemId)) {
                try { tmpOut.delete() } catch (_: Exception) {}
            }
        }
    }

    private suspend fun downloadDashStream(
        item: DownloadItem,
        mpdUrl: String,
        tempFile: File,
        targetFile: File,
        extraHeaders: Map<String, String> = emptyMap(),
        initialContent: String? = null
    ) {
        val xmlText = if (!initialContent.isNullOrBlank()) {
            initialContent
        } else {
            val resp = executeWithHeaderFallback(mpdUrl, 0L, extraHeaders)
            try {
                if (!resp.isSuccessful || resp.body == null) {
                    throw IllegalStateException("DASH manifest HTTP ${resp.code}")
                }
                resp.body!!.string()
            } finally {
                resp.close()
            }
        }
        if (!xmlText.contains("<MPD", ignoreCase = true)) {
            throw IllegalStateException("Invalid DASH manifest")
        }

        val parser = Xml.newPullParser()
        parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
        parser.setInput(StringReader(xmlText))
        var mpdBase = mpdUrl
        var periodBase = ""
        var adaptBase = ""
        var repBase = ""
        var mpdDur = 0.0
        var periodDur = 0.0
        var inPeriod = false
        var periodDone = false
        var inAdapt = false
        var inRep = false
        var inBase = false
        var inTimeline = false
        var baseTarget = 0
        var aType = ""
        var aMime = ""
        var aCodecs = ""
        var aW = 0
        var aH = 0
        var rId = ""
        var rMime = ""
        var rCodecs = ""
        var rW = 0
        var rH = 0
        var rBw = 0L
        var pTpl: DashTpl? = null
        var aTpl: DashTpl? = null
        var rTpl: DashTpl? = null
        var pLst: DashLst? = null
        var aLst: DashLst? = null
        var rLst: DashLst? = null
        val videos = mutableListOf<DashRep>()
        val audios = mutableListOf<DashRep>()

        fun activeBase(): String {
            var c = mpdBase
            if (periodBase.isNotEmpty()) c = resolveUrl(c, periodBase)
            if (adaptBase.isNotEmpty()) c = resolveUrl(c, adaptBase)
            if (repBase.isNotEmpty()) c = resolveUrl(c, repBase)
            return c
        }
        fun activeTpl() = when { inRep -> rTpl; inAdapt -> aTpl; inPeriod -> pTpl; else -> null }
        fun activeLst() = when { inRep -> rLst; inAdapt -> aLst; inPeriod -> pLst; else -> null }

        var ev = parser.eventType
        while (ev != XmlPullParser.END_DOCUMENT) {
            when (ev) {
                XmlPullParser.START_TAG -> {
                    when (parser.name.substringAfter(':')) {
                        "MPD" -> mpdDur = parseIsoSeconds(parser.getAttributeValue(null, "mediaPresentationDuration"))
                        "Period" -> if (!periodDone) {
                            inPeriod = true; periodBase = ""; pTpl = null; pLst = null
                            periodDur = parseIsoSeconds(parser.getAttributeValue(null, "duration"))
                        }
                        "AdaptationSet" -> if (inPeriod && !periodDone) {
                            inAdapt = true; adaptBase = ""
                            aType = parser.getAttributeValue(null, "contentType").orEmpty().lowercase()
                            aMime = parser.getAttributeValue(null, "mimeType").orEmpty().lowercase()
                            aCodecs = parser.getAttributeValue(null, "codecs").orEmpty().lowercase()
                            aW = parser.getAttributeValue(null, "width")?.toIntOrNull() ?: 0
                            aH = parser.getAttributeValue(null, "height")?.toIntOrNull() ?: 0
                            aTpl = pTpl?.copyTpl(); aLst = pLst?.copyLst()
                        }
                        "Representation" -> if (inAdapt && !periodDone) {
                            inRep = true; repBase = ""
                            rId = parser.getAttributeValue(null, "id").orEmpty()
                            rMime = parser.getAttributeValue(null, "mimeType").orEmpty().lowercase()
                            rCodecs = parser.getAttributeValue(null, "codecs").orEmpty().lowercase()
                            rW = parser.getAttributeValue(null, "width")?.toIntOrNull() ?: aW
                            rH = parser.getAttributeValue(null, "height")?.toIntOrNull() ?: aH
                            rBw = parser.getAttributeValue(null, "bandwidth")?.toLongOrNull() ?: 0L
                            rTpl = aTpl?.copyTpl(); rLst = aLst?.copyLst()
                        }
                        "BaseURL" -> if (!periodDone) {
                            inBase = true
                            baseTarget = when { inRep -> 3; inAdapt -> 2; inPeriod -> 1; else -> 0 }
                        }
                        "SegmentTemplate" -> if (!periodDone) {
                            val tpl = (activeTpl() ?: DashTpl()).copyTpl()
                            parser.getAttributeValue(null, "initialization")?.let { tpl.initialization = it }
                            parser.getAttributeValue(null, "media")?.let { tpl.media = it }
                            parser.getAttributeValue(null, "startNumber")?.toLongOrNull()?.let { tpl.startNumber = it }
                            parser.getAttributeValue(null, "timescale")?.toLongOrNull()?.takeIf { it > 0L }?.let { tpl.timescale = it }
                            parser.getAttributeValue(null, "duration")?.toLongOrNull()?.let { tpl.duration = it }
                            when { inRep -> rTpl = tpl; inAdapt -> aTpl = tpl; inPeriod -> pTpl = tpl }
                        }
                        "SegmentTimeline" -> if (!periodDone) { inTimeline = true; activeTpl()?.timeline?.clear() }
                        "S" -> if (inTimeline && !periodDone) {
                            val tpl = activeTpl()
                            val d = parser.getAttributeValue(null, "d")?.toLongOrNull() ?: 0L
                            if (tpl != null && d > 0L) {
                                tpl.timeline.add(
                                    DashTimelineItem(
                                        parser.getAttributeValue(null, "t")?.toLongOrNull() ?: -1L,
                                        d,
                                        parser.getAttributeValue(null, "r")?.toLongOrNull() ?: 0L
                                    )
                                )
                            }
                        }
                        "SegmentList" -> if (!periodDone) {
                            val lst = (activeLst() ?: DashLst()).copyLst()
                            when { inRep -> rLst = lst; inAdapt -> aLst = lst; inPeriod -> pLst = lst }
                        }
                        "Initialization" -> if (!periodDone) {
                            val lst = activeLst()
                            val src = parser.getAttributeValue(null, "sourceURL").orEmpty()
                            val (rs, re) = parseDashRange(parser.getAttributeValue(null, "range"))
                            if (lst != null) {
                                if (src.isNotEmpty()) lst.initUrl = resolveUrl(activeBase(), src)
                                lst.initStart = rs; lst.initEnd = re
                            }
                        }
                        "SegmentURL" -> if (!periodDone) {
                            val lst = activeLst()
                            if (lst != null) {
                                val media = parser.getAttributeValue(null, "media").orEmpty()
                                val (rs, re) = parseDashRange(parser.getAttributeValue(null, "mediaRange"))
                                lst.segments.add(DashSeg(if (media.isNotEmpty()) resolveUrl(activeBase(), media) else activeBase(), rs, re))
                            }
                        }
                    }
                }
                XmlPullParser.TEXT -> if (inBase && !periodDone) {
                    val txt = parser.text?.trim().orEmpty()
                    if (txt.isNotEmpty()) {
                        when (baseTarget) {
                            0 -> mpdBase = resolveUrl(mpdUrl, txt)
                            1 -> periodBase = txt
                            2 -> adaptBase = txt
                            3 -> repBase = txt
                        }
                    }
                }
                XmlPullParser.END_TAG -> when (parser.name.substringAfter(':')) {
                    "BaseURL" -> inBase = false
                    "SegmentTimeline" -> inTimeline = false
                    "Representation" -> if (inRep) {
                        val effMime = rMime.ifEmpty { aMime }
                        val effCodecs = rCodecs.ifEmpty { aCodecs }
                        val isV = aType == "video" || effMime.startsWith("video/") || (aType.isEmpty() && effMime.isEmpty() && (rW > 0 || rH > 0))
                        val isA = !isV && (aType == "audio" || effMime.startsWith("audio/") || effCodecs.contains("mp4a") || effCodecs.contains("aac"))
                        val base = activeBase()
                        val hasTpl = rTpl != null && rTpl.media.isNotEmpty()
                        val hasLst = rLst != null && rLst.segments.isNotEmpty()
                        val single = !hasTpl && !hasLst && base.startsWith("http")
                        if (hasTpl || hasLst || single) {
                            val rep = DashRep(rId, effMime, effCodecs, rW, rH, rBw, base, if (hasTpl) rTpl?.copyTpl() else null, if (hasLst) rLst?.copyLst() else null, single)
                            if (isV) videos.add(rep) else if (isA) audios.add(rep)
                        }
                        inRep = false; repBase = ""; rTpl = null; rLst = null
                    }
                    "AdaptationSet" -> if (inAdapt) { inAdapt = false; adaptBase = ""; aTpl = null; aLst = null }
                    "Period" -> if (inPeriod) { inPeriod = false; periodDone = true }
                }
            }
            ev = parser.next()
        }

        if (videos.isEmpty()) throw IllegalStateException("No DASH video track found")
        val targetRes = item.quality.filter { it.isDigit() }.toIntOrNull() ?: 1080
        fun shortSide(r: DashRep) = if (r.width > 0 && r.height > 0) minOf(r.width, r.height) else maxOf(r.width, r.height)
        val vPool = videos.filter { shortSide(it) <= 1080 }.ifEmpty { videos }
        val selV = vPool.sortedWith(
            compareBy<DashRep>(
                { kotlin.math.abs(shortSide(it) - targetRes) },
                { if (it.codecs.contains("avc") || it.codecs.contains("264")) 0 else 1 },
                { -it.bandwidth }
            )
        ).first()
        val selA = audios.sortedWith(
            compareBy<DashRep>(
                { if (it.codecs.contains("mp4a") || it.codecs.contains("aac") || it.mimeType.contains("mp4")) 0 else 1 },
                { -it.bandwidth }
            )
        ).firstOrNull()

        val durSec = if (periodDur > 0.0) periodDur else mpdDur
        val stableKey = item.id.hashCode().toUInt().toString(16)
        val tmpDir = File(targetFile.parentFile, "${targetFile.nameWithoutExtension}_${stableKey}_dash_tmp")
        if (!tmpDir.exists()) tmpDir.mkdirs()
        var dashSucceeded = false
        try {
            val totalBw = selV.bandwidth + (selA?.bandwidth ?: 0L)
            val videoSpan = when {
                selA == null -> 0.94f
                totalBw > 0L && selV.bandwidth > 0L -> (selV.bandwidth.toFloat() / totalBw.toFloat() * 0.94f).coerceIn(0.75f, 0.91f)
                else -> 0.84f
            }
            val audioSpan = (0.94f - videoSpan).coerceAtLeast(0.03f)

            val vFile = File(tmpDir, "video.bin")
            val vBytes = downloadDashRepFile(item, selV, durSec, extraHeaders, vFile) { frac, got ->
                val p = (frac * videoSpan).coerceIn(0f, 0.94f)
                dao.update(item.copy(downloadedBytes = got, totalBytes = if (p > 0f) (got / p).toLong() else 0L, progress = p, status = DownloadStatus.DOWNLOADING, errorMessage = null))
            }
            if (pausedItemIds.contains(item.id) || !currentCoroutineContext().isActive) {
                ensurePausedState(item.id, tempFile)
                return
            }
            // Free raw video segment files now that video.bin is assembled and marked .done
            try { File(tmpDir, "video_segs").deleteRecursively() } catch (_: Exception) {}

            var aFile: File? = null
            var totalBytes = vBytes
            if (selA != null) {
                val af = File(tmpDir, "audio.bin")
                val aBytes = downloadDashRepFile(item, selA, durSec, extraHeaders, af) { frac, got ->
                    val p = (videoSpan + frac * audioSpan).coerceIn(0f, 0.94f)
                    dao.update(item.copy(downloadedBytes = vBytes + got, totalBytes = if (p > 0f) ((vBytes + got) / p).toLong() else 0L, progress = p, status = DownloadStatus.DOWNLOADING, errorMessage = null))
                }
                if (af.exists() && af.length() > 0L) aFile = af
                totalBytes += aBytes
                if (!pausedItemIds.contains(item.id) && currentCoroutineContext().isActive) {
                    try { File(tmpDir, "audio_segs").deleteRecursively() } catch (_: Exception) {}
                }
            }
            if (pausedItemIds.contains(item.id) || !currentCoroutineContext().isActive) {
                ensurePausedState(item.id, tempFile)
                return
            }

            // Snap totals and show live Finalizing progress during interleaved MP4 merge
            dao.update(
                item.copy(
                    downloadedBytes = totalBytes,
                    totalBytes = totalBytes,
                    progress = 0.95f,
                    speedFormatted = "Finalizing...",
                    status = DownloadStatus.DOWNLOADING,
                    errorMessage = null
                )
            )
            if (targetFile.exists()) targetFile.delete()
            val muxOk = try {
                remuxInterleavedDashFiles(
                    itemId = item.id,
                    videoFile = vFile,
                    audioFile = aFile,
                    targetFile = targetFile
                ) { muxFrac ->
                    dao.update(
                        item.copy(
                            downloadedBytes = totalBytes,
                            totalBytes = totalBytes,
                            progress = (0.95f + muxFrac * 0.049f).coerceIn(0.95f, 0.999f),
                            speedFormatted = "Finalizing...",
                            status = DownloadStatus.DOWNLOADING,
                            errorMessage = null
                        )
                    )
                }
            } catch (muxErr: Exception) {
                if (aFile != null && !pausedItemIds.contains(item.id) && currentCoroutineContext().isActive) {
                    // Retry video-only if audio codec is unsupported by Android MediaMuxer
                    remuxInterleavedDashFiles(
                        itemId = item.id,
                        videoFile = vFile,
                        audioFile = null,
                        targetFile = targetFile
                    ) { muxFrac ->
                        dao.update(
                            item.copy(
                                downloadedBytes = totalBytes,
                                totalBytes = totalBytes,
                                progress = (0.95f + muxFrac * 0.049f).coerceIn(0.95f, 0.999f),
                                speedFormatted = "Finalizing...",
                                status = DownloadStatus.DOWNLOADING,
                                errorMessage = null
                            )
                        )
                    }
                } else {
                    throw muxErr
                }
            }
            if (pausedItemIds.contains(item.id) || !currentCoroutineContext().isActive) {
                ensurePausedState(item.id, tempFile)
                return
            }
            if (!muxOk && vFile.exists() && vFile.length() > 0L) {
                vFile.copyTo(targetFile, overwrite = true)
            }

            val finalSize = if (targetFile.exists() && targetFile.length() > 0L) targetFile.length() else totalBytes
            dashSucceeded = true
            val completedItem = item.copy(
                downloadedBytes = finalSize,
                totalBytes = finalSize,
                progress = 1.0f,
                speedFormatted = "",
                localFilePath = targetFile.absolutePath,
                status = DownloadStatus.COMPLETED,
                completedAt = System.currentTimeMillis(),
                errorMessage = null
            )
            dao.update(completedItem)
            exportVideoToGallery(targetFile, completedItem)
        } finally {
            // Only remove tmpDir once final MP4 completed; keep segments/parts on pause/failure for instant resume!
            if (dashSucceeded) {
                try { tmpDir.deleteRecursively() } catch (_: Exception) {}
            }
        }
    }

    private fun resolveUrl(baseUrl: String, relativeOrAbsolute: String): String {
        val trimmed = relativeOrAbsolute.trim()
        if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) {
            return trimmed
        }
        return try {
            URI(baseUrl).resolve(trimmed).toString()
        } catch (_: Exception) {
            val lastSlash = baseUrl.lastIndexOf('/')
            if (lastSlash != -1) {
                baseUrl.substring(0, lastSlash + 1) + trimmed
            } else {
                trimmed
            }
        }
    }

    /**
     * Exports a downloaded video into the Android MediaStore and public Movies directory,
     * ensuring it shows up directly in the user's phone Gallery and Photos app.
     */
    private fun exportVideoToGallery(videoFile: File, item: DownloadItem) {
        if (!videoFile.exists() || videoFile.length() <= 0L) return

        scope.launch(Dispatchers.IO) {
            try {
                val resolver = context.contentResolver
                val cleanTitle = item.title.ifBlank { videoFile.nameWithoutExtension }
                val displayName = if (videoFile.name.endsWith(".mp4", ignoreCase = true)) {
                    videoFile.name
                } else {
                    "${videoFile.nameWithoutExtension}.mp4"
                }

                // 1. Insert into MediaStore (Android 10+ and standard MediaStore)
                val videoCollection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
                } else {
                    MediaStore.Video.Media.EXTERNAL_CONTENT_URI
                }

                var alreadyInMediaStore = false
                try {
                    val projection = arrayOf(MediaStore.Video.Media._ID)
                    val selection = "${MediaStore.Video.Media.DISPLAY_NAME} = ?"
                    val args = arrayOf(displayName)
                    resolver.query(videoCollection, projection, selection, args, null)?.use { cursor ->
                        if (cursor.count > 0) {
                            alreadyInMediaStore = true
                        }
                    }
                } catch (_: Exception) {}

                if (!alreadyInMediaStore) {
                    val contentValues = ContentValues().apply {
                        put(MediaStore.Video.Media.DISPLAY_NAME, displayName)
                        put(MediaStore.Video.Media.TITLE, cleanTitle)
                        put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
                        put(MediaStore.Video.Media.DATE_ADDED, System.currentTimeMillis() / 1000)
                        put(MediaStore.Video.Media.DATE_MODIFIED, System.currentTimeMillis() / 1000)
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                            put(MediaStore.Video.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MOVIES}/MovieBox")
                            put(MediaStore.Video.Media.IS_PENDING, 1)
                        } else {
                            val publicDir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MOVIES), "MovieBox")
                            if (!publicDir.exists()) publicDir.mkdirs()
                            val publicFile = File(publicDir, displayName)
                            put(MediaStore.Video.Media.DATA, publicFile.absolutePath)
                        }
                    }

                    val insertedUri = resolver.insert(videoCollection, contentValues)
                    if (insertedUri != null) {
                        try {
                            resolver.openOutputStream(insertedUri)?.use { out ->
                                videoFile.inputStream().use { input ->
                                    input.copyTo(out)
                                }
                                out.flush()
                            }

                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                                contentValues.clear()
                                contentValues.put(MediaStore.Video.Media.IS_PENDING, 0)
                                resolver.update(insertedUri, contentValues, null, null)
                            }
                            Log.d(TAG, "Video successfully saved to MediaStore gallery: $insertedUri")
                        } catch (e: Exception) {
                            Log.e(TAG, "Failed writing video stream to MediaStore URI: ${e.message}")
                        }
                    }
                }

                // 2. Also copy to public Movies/MovieBox folder if direct filesystem write is permitted
                try {
                    val publicMoviesDir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MOVIES), "MovieBox")
                    if (!publicMoviesDir.exists()) {
                        publicMoviesDir.mkdirs()
                    }
                    val publicFile = File(publicMoviesDir, displayName)
                    if (!publicFile.exists() || publicFile.length() != videoFile.length()) {
                        videoFile.copyTo(publicFile, overwrite = true)
                    }
                    MediaScannerConnection.scanFile(
                        context,
                        arrayOf(publicFile.absolutePath, videoFile.absolutePath),
                        arrayOf("video/mp4", "video/mp4")
                    ) { path, uri ->
                        Log.d(TAG, "MediaScanner scanned $path -> $uri")
                    }
                } catch (_: Exception) {
                    MediaScannerConnection.scanFile(
                        context,
                        arrayOf(videoFile.absolutePath),
                        arrayOf("video/mp4"),
                        null
                    )
                }

                // 3. Broadcast Media Scanner intent
                try {
                    val mediaScanIntent = Intent(Intent.ACTION_MEDIA_SCANNER_SCAN_FILE).apply {
                        data = Uri.fromFile(videoFile)
                    }
                    context.sendBroadcast(mediaScanIntent)
                } catch (_: Exception) {}

            } catch (e: Exception) {
                Log.e(TAG, "exportVideoToGallery error: ${e.message}", e)
            }
        }
    }

    companion object {
        @Volatile
        private var INSTANCE: MovieDownloadManager? = null

        fun getInstance(context: Context): MovieDownloadManager {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: MovieDownloadManager(context.applicationContext).also { INSTANCE = it }
            }
        }

        fun formatSpeed(bytesPerSec: Long): String {
            return when {
                bytesPerSec >= 1024 * 1024 -> String.format(java.util.Locale.US, "%.1f MB/s", bytesPerSec / (1024.0 * 1024.0))
                bytesPerSec >= 1024 -> String.format(java.util.Locale.US, "%d KB/s", bytesPerSec / 1024)
                bytesPerSec > 0 -> "$bytesPerSec B/s"
                else -> "0 KB/s"
            }
        }

        fun formatBytes(bytes: Long): String {
            return when {
                bytes >= 1024 * 1024 * 1024 -> String.format(java.util.Locale.US, "%.2f GB", bytes / (1024.0 * 1024.0 * 1024.0))
                bytes >= 1024 * 1024 -> String.format(java.util.Locale.US, "%.1f MB", bytes / (1024.0 * 1024.0))
                bytes >= 1024 -> String.format(java.util.Locale.US, "%d KB", bytes / 1024)
                bytes > 0 -> "$bytes B"
                else -> "0 MB"
            }
        }
    }
}
