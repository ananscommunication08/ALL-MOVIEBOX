package com.aistudio.moviebox.clay

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.util.Xml
import org.json.JSONArray
import org.json.JSONObject
import org.xmlpull.v1.XmlPullParser
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.RandomAccessFile
import java.io.StringReader
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.nio.ByteBuffer
import java.util.concurrent.Callable
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import javax.crypto.Cipher
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec
import kotlin.math.ceil

data class NativeEpisodeTarget(
    val seasonNumber: Int,
    val episodeNumber: Int,
    var directUrl: String = "",
    var headers: Map<String, String> = emptyMap(),
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("seasonNumber", seasonNumber)
        put("episodeNumber", episodeNumber)
        put("directUrl", directUrl)
        put("headers", JSONObject().apply {
            headers.forEach { (k, v) -> put(k, v) }
        })
    }

    fun toMap(): Map<String, Any?> = mapOf(
        "seasonNumber" to seasonNumber,
        "episodeNumber" to episodeNumber,
        "directUrl" to directUrl,
        "headers" to headers,
    )

    companion object {
        fun fromJson(obj: JSONObject): NativeEpisodeTarget {
            val hdrObj = obj.optJSONObject("headers")
            val hdrMap = mutableMapOf<String, String>()
            if (hdrObj != null) {
                val keys = hdrObj.keys()
                while (keys.hasNext()) {
                    val k = keys.next().trim()
                    val v = hdrObj.optString(k, "").trim()
                    if (k.isNotEmpty() && v.isNotEmpty()) hdrMap[k] = v
                }
            }
            return NativeEpisodeTarget(
                seasonNumber = obj.optInt("seasonNumber", 1),
                episodeNumber = obj.optInt("episodeNumber", 1),
                directUrl = obj.optString("directUrl", ""),
                headers = hdrMap,
            )
        }
    }
}

data class NativeDownloadTask(
    val id: String,
    val title: String,
    val serverId: String,
    val subjectId: String,
    val detailPath: String,
    val resolution: String,
    val posterUrl: String,
    val directUrl: String,
    val headers: Map<String, String>,
    val isSeries: Boolean,
    val isShort: Boolean = false,
    val allInOne: Boolean,
    val episodes: MutableList<NativeEpisodeTarget>,
    var totalBytes: Long = 0L,
    var downloadedBytes: Long = 0L,
    var completedEpisodes: Int = 0,
    var progress: Double = 0.0,
    var status: String = "queued",
    var errorMessage: String = "",
    val savedFilePaths: MutableList<String> = mutableListOf(),
) {
    val isMultiEpisode: Boolean
        get() = isSeries && episodes.isNotEmpty()

    val totalEpisodes: Int
        get() = episodes.size

    val percent: Int
        get() = (progress.coerceIn(0.0, 1.0) * 100.0).toInt()

    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("title", title)
        put("serverId", serverId)
        put("subjectId", subjectId)
        put("detailPath", detailPath)
        put("resolution", resolution)
        put("posterUrl", posterUrl)
        put("directUrl", directUrl)
        put("headers", JSONObject().apply {
            headers.forEach { (k, v) -> put(k, v) }
        })
        put("isSeries", isSeries)
        put("isShort", isShort)
        put("allInOne", allInOne)
        put("episodes", JSONArray().apply {
            episodes.forEach { put(it.toJson()) }
        })
        put("totalBytes", totalBytes)
        put("downloadedBytes", downloadedBytes)
        put("completedEpisodes", completedEpisodes)
        put("progress", progress)
        put("status", status)
        put("errorMessage", errorMessage)
        put("savedFilePaths", JSONArray().apply {
            savedFilePaths.forEach { put(it) }
        })
    }

    fun toMap(): Map<String, Any?> = mapOf(
        "id" to id,
        "title" to title,
        "serverId" to serverId,
        "subjectId" to subjectId,
        "detailPath" to detailPath,
        "resolution" to resolution,
        "posterUrl" to posterUrl,
        "directUrl" to directUrl,
        "headers" to headers,
        "isSeries" to isSeries,
        "isShort" to isShort,
        "allInOne" to allInOne,
        "episodes" to episodes.map { it.toMap() },
        "totalBytes" to totalBytes,
        "downloadedBytes" to downloadedBytes,
        "completedEpisodes" to completedEpisodes,
        "progress" to progress,
        "status" to status,
        "errorMessage" to errorMessage,
        "savedFilePaths" to savedFilePaths.toList(),
    )

    companion object {
        fun fromJson(obj: JSONObject): NativeDownloadTask {
            val hdrObj = obj.optJSONObject("headers")
            val hdrMap = mutableMapOf<String, String>()
            if (hdrObj != null) {
                val keys = hdrObj.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    hdrMap[k] = hdrObj.optString(k, "")
                }
            }
            val epArr = obj.optJSONArray("episodes")
            val epList = mutableListOf<NativeEpisodeTarget>()
            if (epArr != null) {
                for (i in 0 until epArr.length()) {
                    val eObj = epArr.optJSONObject(i) ?: continue
                    epList.add(NativeEpisodeTarget.fromJson(eObj))
                }
            }
            val savedArr = obj.optJSONArray("savedFilePaths")
            val savedList = mutableListOf<String>()
            if (savedArr != null) {
                for (i in 0 until savedArr.length()) {
                    val p = savedArr.optString(i, "")
                    if (p.isNotEmpty()) savedList.add(p)
                }
            }
            return NativeDownloadTask(
                id = obj.optString("id", ""),
                title = obj.optString("title", ""),
                serverId = obj.optString("serverId", "server1"),
                subjectId = obj.optString("subjectId", ""),
                detailPath = obj.optString("detailPath", ""),
                resolution = obj.optString("resolution", "720p"),
                posterUrl = obj.optString("posterUrl", ""),
                directUrl = obj.optString("directUrl", ""),
                headers = hdrMap,
                isSeries = obj.optBoolean("isSeries", false),
                isShort = obj.optBoolean("isShort", false),
                allInOne = obj.optBoolean("allInOne", false),
                episodes = epList,
                totalBytes = obj.optLong("totalBytes", 0L),
                downloadedBytes = obj.optLong("downloadedBytes", 0L),
                completedEpisodes = obj.optInt("completedEpisodes", 0),
                progress = obj.optDouble("progress", 0.0),
                status = obj.optString("status", "queued"),
                errorMessage = obj.optString("errorMessage", ""),
                savedFilePaths = savedList,
            )
        }
    }
}

class DownloadForegroundService : Service() {
    companion object {
        const val CHANNEL_PROGRESS_ID = "moviebox_downloads_progress"
        const val CHANNEL_STATUS_ID = "moviebox_downloads_status"
        const val NOTIFICATION_PROGRESS_ID = 4201
        private const val INDEX_FILE_NAME = "moviebox_downloads_index.json"
        private const val DOWNLOAD_DIR_NAME = "moviebox_downloads"

        const val ACTION_ENQUEUE = "com.aistudio.moviebox.clay.download.ENQUEUE"
        const val ACTION_UPDATE_URLS = "com.aistudio.moviebox.clay.download.UPDATE_URLS"
        const val ACTION_PAUSE = "com.aistudio.moviebox.clay.download.PAUSE"
        const val ACTION_RESUME = "com.aistudio.moviebox.clay.download.RESUME"
        const val ACTION_REMOVE = "com.aistudio.moviebox.clay.download.REMOVE"
        const val ACTION_OPEN_DOWNLOADS = "com.aistudio.moviebox.clay.OPEN_DOWNLOADS"

        const val EXTRA_TASK_JSON = "task_json"
        const val EXTRA_TASK_ID = "task_id"
        const val EXTRA_EPISODES_JSON = "episodes_json"
        private const val UNAVAILABLE_URL_SENTINEL = "__UNAVAILABLE__"

        @Volatile
        var tasksListener: ((List<Map<String, Any?>>) -> Unit)? = null

        private val lock = Any()
        private val persistedTasks = mutableListOf<NativeDownloadTask>()
        private var loadedFromDisk = false

        fun readTasksSnapshot(context: Context): List<Map<String, Any?>> {
            synchronized(lock) {
                ensureLoadedLocked(context)
                return persistedTasks.map { it.toMap() }
            }
        }

        private fun ensureLoadedLocked(context: Context) {
            if (loadedFromDisk) return
            loadedFromDisk = true
            persistedTasks.clear()
            val idxFile = File(context.filesDir, INDEX_FILE_NAME)
            if (!idxFile.exists()) return
            try {
                val raw = idxFile.readText(Charsets.UTF_8)
                val arr = JSONArray(raw)
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val task = NativeDownloadTask.fromJson(obj)
                    if (task.status == "downloading" || task.status == "queued") {
                        task.status = "paused"
                    }
                    if (task.status == "completed" && task.totalBytes <= 0L && task.savedFilePaths.isNotEmpty()) {
                        var sum = 0L
                        for (p in task.savedFilePaths) {
                            try {
                                val f = File(p)
                                if (f.exists()) sum += f.length()
                            } catch (_: Exception) {}
                        }
                        if (sum > 0L) {
                            task.totalBytes = sum
                            task.downloadedBytes = sum
                        }
                    }
                    if (task.id.isNotEmpty()) {
                        persistedTasks.add(task)
                    }
                }
            } catch (_: Exception) {}
        }

        private fun writeIndexLocked(context: Context) {
            try {
                val arr = JSONArray()
                persistedTasks.forEach { arr.put(it.toJson()) }
                val idxFile = File(context.filesDir, INDEX_FILE_NAME)
                val tmpFile = File(context.filesDir, "$INDEX_FILE_NAME.tmp")
                tmpFile.writeText(arr.toString(), Charsets.UTF_8)
                if (!tmpFile.renameTo(idxFile)) {
                    idxFile.writeText(arr.toString(), Charsets.UTF_8)
                    tmpFile.delete()
                }
            } catch (_: Exception) {}
        }
    }

    private val mainHandler = Handler(Looper.getMainLooper())
    private val executor = Executors.newFixedThreadPool(4)
    private val segmentExecutor = Executors.newFixedThreadPool(16)
    private val pausedOrRemovedIds = ConcurrentHashMap.newKeySet<String>()
    private val activeConnections = ConcurrentHashMap<String, HttpURLConnection>()
    private val taskConnections = ConcurrentHashMap<String, MutableSet<HttpURLConnection>>()
    private lateinit var notificationManager: NotificationManager
    private var lastNotificationUpdateMs: Long = 0L

    private fun registerConn(taskId: String, conn: HttpURLConnection) {
        activeConnections[taskId] = conn
        val set = taskConnections.getOrPut(taskId) { ConcurrentHashMap.newKeySet() }
        set.add(conn)
    }

    private fun unregisterConn(taskId: String, conn: HttpURLConnection?) {
        if (conn == null) return
        taskConnections[taskId]?.remove(conn)
        if (activeConnections[taskId] === conn) {
            activeConnections.remove(taskId)
        }
    }

    private fun abortTaskConnections(taskId: String) {
        try { activeConnections.remove(taskId)?.disconnect() } catch (_: Exception) {}
        taskConnections.remove(taskId)?.forEach { c ->
            try { c.disconnect() } catch (_: Exception) {}
        }
    }

    override fun onCreate() {
        super.onCreate()
        try {
            System.setProperty("http.keepAlive", "true")
            System.setProperty("http.maxConnections", "32")
        } catch (_: Exception) {}
        notificationManager =
            getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        ensureChannels()
        synchronized(lock) {
            ensureLoadedLocked(this)
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_ENQUEUE -> {
                val raw = intent.getStringExtra(EXTRA_TASK_JSON)
                if (!raw.isNullOrEmpty()) {
                    try {
                        val task = NativeDownloadTask.fromJson(JSONObject(raw))
                        if (task.id.isNotEmpty()) {
                            synchronized(lock) {
                                ensureLoadedLocked(this)
                                persistedTasks.removeAll { it.id == task.id }
                                task.status = "downloading"
                                persistedTasks.add(0, task)
                                writeIndexLocked(this)
                            }
                            pausedOrRemovedIds.remove(task.id)
                            promoteToForeground(buildProgressNotification())
                            emitTasksSnapshot()
                            submitTask(task.id)
                        }
                    } catch (_: Exception) {}
                }
            }

            ACTION_UPDATE_URLS -> {
                val taskId = intent.getStringExtra(EXTRA_TASK_ID) ?: ""
                val epRaw = intent.getStringExtra(EXTRA_EPISODES_JSON) ?: "[]"
                if (taskId.isNotEmpty()) {
                    try {
                        val arr = JSONArray(epRaw)
                        val incoming = mutableMapOf<String, Pair<String, Map<String, String>>>()
                        for (i in 0 until arr.length()) {
                            val o = arr.optJSONObject(i) ?: continue
                            val se = o.optInt("seasonNumber", 1)
                            val ep = o.optInt("episodeNumber", 1)
                            val url = o.optString("directUrl", "")
                            val hdrObj = o.optJSONObject("headers")
                            val hdrMap = mutableMapOf<String, String>()
                            if (hdrObj != null) {
                                val keys = hdrObj.keys()
                                while (keys.hasNext()) {
                                    val k = keys.next().trim()
                                    val v = hdrObj.optString(k, "").trim()
                                    if (k.isNotEmpty() && v.isNotEmpty()) hdrMap[k] = v
                                }
                            }
                            if (url.isNotEmpty()) {
                                incoming["$se:$ep"] = url to hdrMap
                            }
                        }
                        if (incoming.isNotEmpty()) {
                            synchronized(lock) {
                                ensureLoadedLocked(this)
                                val task = persistedTasks.firstOrNull { it.id == taskId }
                                if (task != null) {
                                    task.episodes.forEach { target ->
                                        val entry = incoming["${target.seasonNumber}:${target.episodeNumber}"]
                                        if (entry != null && entry.first.isNotEmpty()) {
                                            target.directUrl = entry.first
                                            if (entry.second.isNotEmpty()) {
                                                target.headers = entry.second
                                            }
                                        }
                                    }
                                    writeIndexLocked(this)
                                }
                            }
                        }
                    } catch (_: Exception) {}
                }
            }

            ACTION_PAUSE -> {
                val taskId = intent.getStringExtra(EXTRA_TASK_ID) ?: ""
                if (taskId.isNotEmpty()) {
                    pausedOrRemovedIds.add(taskId)
                    abortTaskConnections(taskId)
                    synchronized(lock) {
                        ensureLoadedLocked(this)
                        persistedTasks.firstOrNull { it.id == taskId }?.let {
                            if (it.status != "completed") {
                                it.status = "paused"
                                writeIndexLocked(this)
                            }
                        }
                    }
                    emitTasksSnapshot()
                    refreshForegroundState()
                }
            }

            ACTION_RESUME -> {
                val taskId = intent.getStringExtra(EXTRA_TASK_ID) ?: ""
                if (taskId.isNotEmpty()) {
                    pausedOrRemovedIds.remove(taskId)
                    var shouldStart = false
                    synchronized(lock) {
                        ensureLoadedLocked(this)
                        persistedTasks.firstOrNull { it.id == taskId }?.let {
                            if (it.status != "completed") {
                                it.status = "downloading"
                                it.errorMessage = ""
                                writeIndexLocked(this)
                                shouldStart = true
                            }
                        }
                    }
                    if (shouldStart) {
                        promoteToForeground(buildProgressNotification())
                        emitTasksSnapshot()
                        submitTask(taskId)
                    }
                }
            }

            ACTION_REMOVE -> {
                val taskId = intent.getStringExtra(EXTRA_TASK_ID) ?: ""
                if (taskId.isNotEmpty()) {
                    pausedOrRemovedIds.add(taskId)
                    abortTaskConnections(taskId)
                    val pathsToDelete = mutableListOf<String>()
                    synchronized(lock) {
                        ensureLoadedLocked(this)
                        val removed = persistedTasks.firstOrNull { it.id == taskId }
                        if (removed != null) {
                            pathsToDelete.addAll(removed.savedFilePaths)
                            persistedTasks.removeAll { it.id == taskId }
                            writeIndexLocked(this)
                        }
                    }
                    executor.execute {
                        pathsToDelete.forEach { p ->
                            try {
                                val f = File(p)
                                f.delete()
                                File("${f.absolutePath}.parts").delete()
                                File("${f.absolutePath}.parts.tmp").delete()
                            } catch (_: Exception) {}
                        }
                        try {
                            val dir = File(filesDir, DOWNLOAD_DIR_NAME)
                            dir.listFiles()?.forEach { child ->
                                if (child.name.startsWith("${taskId}_")) {
                                    if (child.isDirectory) child.deleteRecursively() else child.delete()
                                }
                            }
                        } catch (_: Exception) {}
                    }
                    emitTasksSnapshot()
                    refreshForegroundState()
                }
            }
        }
        return START_STICKY
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        // Keep downloads active cleanly when user removes the app from Recents.
        val hasActive = synchronized(lock) {
            persistedTasks.any { it.status == "downloading" || it.status == "queued" }
        }
        if (hasActive) {
            promoteToForeground(buildProgressNotification())
        }
    }

    override fun onDestroy() {
        executor.shutdownNow()
        segmentExecutor.shutdownNow()
        super.onDestroy()
    }

    private fun ensureChannels() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        if (notificationManager.getNotificationChannel(CHANNEL_PROGRESS_ID) == null) {
            val ch = NotificationChannel(
                CHANNEL_PROGRESS_ID,
                "Active Downloads",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Ongoing movie, series, and music downloads"
                setShowBadge(false)
            }
            notificationManager.createNotificationChannel(ch)
        }
        if (notificationManager.getNotificationChannel(CHANNEL_STATUS_ID) == null) {
            val ch = NotificationChannel(
                CHANNEL_STATUS_ID,
                "Download Status",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "Notifications when downloads finish or fail"
            }
            notificationManager.createNotificationChannel(ch)
        }
    }

    private fun downloadDirectory(): File {
        val dir = File(filesDir, DOWNLOAD_DIR_NAME)
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    private fun findTask(taskId: String): NativeDownloadTask? {
        synchronized(lock) {
            return persistedTasks.firstOrNull { it.id == taskId }
        }
    }

    private fun submitTask(taskId: String) {
        executor.execute {
            runTask(taskId)
        }
    }

    private fun runTask(taskId: String) {
        val task = findTask(taskId) ?: return
        try {
            val dir = downloadDirectory()
            if (!task.isMultiEpisode) {
                val url = task.directUrl.trim()
                if (url.isEmpty() || url == UNAVAILABLE_URL_SENTINEL || isLoopbackUrl(url)) {
                    throw IllegalStateException("Stream unavailable")
                }
                val safeName = task.title
                    .replace(Regex("[^a-zA-Z0-9._-]"), "_")
                    .take(80)
                val ext = if (task.serverId == "server6") "m4a" else "mp4"
                val outFile = File(dir, "${task.id}_$safeName.$ext")
                downloadSingleUrl(
                    task = task,
                    url = url,
                    targetFile = outFile,
                    append = false,
                    extraHeaders = task.headers,
                    onFraction = { frac ->
                        synchronized(lock) {
                            task.progress = frac
                        }
                        onTaskProgressUpdated(forceNotify = false)
                    }
                )
                if (pausedOrRemovedIds.contains(task.id)) return
                synchronized(lock) {
                    if (!task.savedFilePaths.contains(outFile.absolutePath)) {
                        task.savedFilePaths.add(outFile.absolutePath)
                    }
                    task.progress = 1.0
                    task.status = "completed"
                    writeIndexLocked(this)
                }
                onTaskFinished(task, succeeded = true)
                return
            }

            val totalEps = task.episodes.size
            val startIdx = task.completedEpisodes.coerceIn(0, totalEps)
            val allInOneParts = mutableListOf<File>()
            var accumulatedBytes = 0L
            if (startIdx > 0) {
                for (prev in 0 until startIdx) {
                    val prevFile = if (task.allInOne) {
                        File(dir, "${task.id}_part_$prev.mp4")
                    } else {
                        val epTargetPrev = task.episodes[prev]
                        File(dir, "${task.id}_S${epTargetPrev.seasonNumber}E${epTargetPrev.episodeNumber}.mp4")
                    }
                    if (prevFile.exists() && prevFile.length() > 0L) {
                        if (task.allInOne) allInOneParts.add(prevFile)
                        accumulatedBytes += prevFile.length()
                    }
                }
            }
            for (i in startIdx until totalEps) {
                if (pausedOrRemovedIds.contains(task.id)) return

                // Wait up to 30s if episode URLs are resolving in background batches.
                var streamUrl = ""
                var streamHeaders: Map<String, String> = emptyMap()
                for (attempt in 0..120) {
                    if (pausedOrRemovedIds.contains(task.id)) return
                    synchronized(lock) {
                        streamUrl = task.episodes[i].directUrl.trim()
                        streamHeaders = task.episodes[i].headers
                    }
                    if (streamUrl == UNAVAILABLE_URL_SENTINEL) break
                    if (streamUrl.isNotEmpty() && !isLoopbackUrl(streamUrl)) break
                    Thread.sleep(250L)
                }
                if (streamUrl.isEmpty() || streamUrl == UNAVAILABLE_URL_SENTINEL || isLoopbackUrl(streamUrl)) {
                    throw IllegalStateException("Episode ${task.episodes[i].episodeNumber} stream unavailable")
                }

                val epTarget = task.episodes[i]
                val outFile = if (task.allInOne) {
                    File(dir, "${task.id}_part_$i.mp4")
                } else {
                    File(dir, "${task.id}_S${epTarget.seasonNumber}E${epTarget.episodeNumber}.mp4")
                }

                val epWritten = downloadSingleUrl(
                    task = task,
                    url = streamUrl,
                    targetFile = outFile,
                    append = false,
                    extraHeaders = streamHeaders,
                    baseBytes = accumulatedBytes,
                    completedEpIndex = i,
                    totalEpisodesCount = totalEps,
                    onFraction = { epFrac ->
                        synchronized(lock) {
                            val overall = if (task.allInOne) {
                                ((i + epFrac) / totalEps.toDouble()) * 0.94
                            } else {
                                (i + epFrac) / totalEps.toDouble()
                            }
                            task.progress = overall.coerceIn(0.0, 0.99)
                        }
                        onTaskProgressUpdated(forceNotify = false)
                    }
                )
                accumulatedBytes += if (outFile.exists() && outFile.length() > 0L) outFile.length() else epWritten

                if (pausedOrRemovedIds.contains(task.id)) return
                if (task.allInOne) {
                    allInOneParts.add(outFile)
                    synchronized(lock) {
                        task.completedEpisodes = i + 1
                        task.downloadedBytes = accumulatedBytes
                        task.progress = ((task.completedEpisodes.toDouble() / totalEps.toDouble()) * 0.94).coerceIn(0.0, 0.94)
                        writeIndexLocked(this)
                    }
                } else {
                    synchronized(lock) {
                        if (!task.savedFilePaths.contains(outFile.absolutePath)) {
                            task.savedFilePaths.add(outFile.absolutePath)
                        }
                        task.completedEpisodes = i + 1
                        task.downloadedBytes = accumulatedBytes
                        if (i == totalEps - 1) {
                            task.totalBytes = accumulatedBytes
                        }
                        task.progress = (task.completedEpisodes.toDouble() / totalEps.toDouble()).coerceIn(0.0, 1.0)
                        writeIndexLocked(this)
                    }
                }
                onTaskProgressUpdated(forceNotify = true)
            }

            if (task.allInOne && allInOneParts.isNotEmpty()) {
                val mergedOut = File(dir, "${task.id}_all_in_one.mp4")
                remuxPartFilesToMp4(task.id, allInOneParts, mergedOut)
                allInOneParts.forEach { part ->
                    try { part.delete() } catch (_: Exception) {}
                }
                val finalMergedLen = if (mergedOut.exists() && mergedOut.length() > 0L) mergedOut.length() else accumulatedBytes
                synchronized(lock) {
                    task.savedFilePaths.clear()
                    task.savedFilePaths.add(mergedOut.absolutePath)
                    if (finalMergedLen > 0L) {
                        task.totalBytes = finalMergedLen
                        task.downloadedBytes = finalMergedLen
                    }
                }
            }

            synchronized(lock) {
                task.progress = 1.0
                if (!task.allInOne && accumulatedBytes > 0L) {
                    task.downloadedBytes = accumulatedBytes
                    task.totalBytes = accumulatedBytes
                }
                task.status = "completed"
                writeIndexLocked(this)
            }
            onTaskFinished(task, succeeded = true)
        } catch (e: Exception) {
            if (pausedOrRemovedIds.contains(task.id)) return
            val shortMsg = e.message?.trim()?.takeIf { it.isNotEmpty() && it.length <= 72 } ?: "Download failed"
            synchronized(lock) {
                task.status = "failed"
                task.errorMessage = shortMsg
                writeIndexLocked(this)
            }
            onTaskFinished(task, succeeded = false)
        } finally {
            activeConnections.remove(task.id)
        }
    }

    private fun isLoopbackUrl(url: String): Boolean {
        val lower = url.trim().lowercase()
        return lower.startsWith("http://127.0.0.1") || lower.startsWith("http://localhost")
    }

    private fun isDashUrl(url: String): Boolean {
        val lower = url.trim().lowercase()
        return lower.contains(".mpd") || lower.contains("/dash/") || lower.contains("format=dash")
    }

    private fun effectiveHeaders(task: NativeDownloadTask): Map<String, String> {
        if (task.headers.isNotEmpty()) return task.headers
        return when (task.serverId) {
            "server1", "server_1", "server3", "server_3" -> mapOf(
                "User-Agent" to "okhttp/4.12.0",
                "Accept" to "*/*"
            )
            "server4", "server_4", "server5", "server_5" -> mapOf(
                "User-Agent" to "okhttp/4.12.0",
                "Accept" to "*/*"
            )
            "server7", "server_7" -> mapOf(
                "User-Agent" to "kukufm-android-reels/6.0.6",
                "Accept" to "*/*"
            )
            else -> mapOf(
                "User-Agent" to "Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36"
            )
        }
    }

    private fun sanitizeHeadersForUrl(
        url: String,
        baseHeaders: Map<String, String>,
        extraHeaders: Map<String, String> = emptyMap(),
        forceMinimal: Boolean = false,
        overrideUserAgent: String? = null,
    ): Map<String, String> {
        val lowerUrl = url.lowercase()
        val isHakunayOrAone = lowerUrl.contains("hakunaymatata.com") ||
            lowerUrl.contains("aoneroom.com") ||
            lowerUrl.contains("vskit.online")
        val merged = linkedMapOf<String, String>()
        baseHeaders.forEach { (k, v) ->
            if (k.isNotBlank() && v.isNotBlank()) merged[k.trim()] = v.trim()
        }
        extraHeaders.forEach { (k, v) ->
            if (k.isNotBlank() && v.isNotBlank()) {
                merged.keys.removeAll { it.equals(k.trim(), ignoreCase = true) }
                merged[k.trim()] = v.trim()
            }
        }
        val out = linkedMapOf<String, String>()
        if (forceMinimal) {
            val cookie = merged.entries.firstOrNull { it.key.equals("cookie", ignoreCase = true) }?.value
            out["User-Agent"] = overrideUserAgent ?: "okhttp/4.12.0"
            out["Accept"] = "*/*"
            if (!cookie.isNullOrBlank()) out["Cookie"] = cookie
            return out
        }
        merged.forEach { (k, v) ->
            val lk = k.lowercase()
            if (isHakunayOrAone && (lk == "referer" || lk == "origin" || lk == "x-source" || lk == "user-agent")) {
                return@forEach
            }
            if (lk == "range") return@forEach
            out[k] = v
        }
        if (overrideUserAgent != null) {
            out.keys.removeAll { it.equals("user-agent", ignoreCase = true) }
            out["User-Agent"] = overrideUserAgent
        } else if (isHakunayOrAone) {
            out["User-Agent"] = "okhttp/4.12.0"
        } else if (out.keys.none { it.equals("user-agent", ignoreCase = true) }) {
            out["User-Agent"] = "okhttp/4.12.0"
        }
        if (out.keys.none { it.equals("accept", ignoreCase = true) }) {
            out["Accept"] = "*/*"
        }
        return out
    }

    private fun openConnectionFollowingRedirects(
        startUrl: String,
        baseHeaders: Map<String, String>,
        extraHeaders: Map<String, String> = emptyMap(),
        rangeHeader: String? = null,
        connectTimeoutMs: Int = 15000,
        readTimeoutMs: Int = 25000,
        forceMinimalHeaders: Boolean = false,
        overrideUserAgent: String? = null,
    ): Pair<String, HttpURLConnection> {
        var currentUrl = startUrl
        var cookieJar = extraHeaders.entries.firstOrNull { it.key.equals("cookie", ignoreCase = true) }?.value
            ?: baseHeaders.entries.firstOrNull { it.key.equals("cookie", ignoreCase = true) }?.value
            ?: ""
        for (hop in 0..6) {
            val hdrs = sanitizeHeadersForUrl(
                url = currentUrl,
                baseHeaders = baseHeaders,
                extraHeaders = if (cookieJar.isNotBlank()) extraHeaders + ("Cookie" to cookieJar) else extraHeaders,
                forceMinimal = forceMinimalHeaders,
                overrideUserAgent = overrideUserAgent,
            )
            val conn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                connectTimeout = connectTimeoutMs
                readTimeout = readTimeoutMs
                instanceFollowRedirects = false
                hdrs.forEach { (k, v) -> setRequestProperty(k, v) }
                if (!rangeHeader.isNullOrBlank()) {
                    setRequestProperty("Range", rangeHeader)
                }
            }
            val code = conn.responseCode
            if (code == 301 || code == 302 || code == 303 || code == 307 || code == 308) {
                val loc = conn.getHeaderField("Location")?.trim().orEmpty()
                val setCookies = conn.headerFields.entries
                    .firstOrNull { it.key?.equals("set-cookie", ignoreCase = true) == true }
                    ?.value
                    .orEmpty()
                if (setCookies.isNotEmpty()) {
                    val additions = setCookies.mapNotNull { sc -> sc.substringBefore(';').trim().takeIf { it.isNotEmpty() } }
                    if (additions.isNotEmpty()) {
                        cookieJar = if (cookieJar.isBlank()) additions.joinToString("; ")
                        else "$cookieJar; ${additions.joinToString("; ")}"
                    }
                }
                conn.disconnect()
                if (loc.isEmpty()) {
                    throw IllegalStateException("HTTP $code without Location header")
                }
                currentUrl = URI(currentUrl).resolve(loc).toString()
                continue
            }
            return currentUrl to conn
        }
        throw IllegalStateException("Too many redirects")
    }

    private fun updateTaskByteProgress(
        task: NativeDownloadTask,
        baseBytes: Long,
        currentReceived: Long,
        currentTotalOrEstimate: Long,
        completedEpIndex: Int,
        totalEpisodesCount: Int,
    ) {
        synchronized(lock) {
            val totalDown = baseBytes + currentReceived
            task.downloadedBytes = totalDown
            if (!task.isMultiEpisode || totalEpisodesCount <= 1) {
                if (currentTotalOrEstimate > 0L) {
                    task.totalBytes = maxOf(totalDown, currentTotalOrEstimate)
                } else if (totalDown > task.totalBytes) {
                    task.totalBytes = totalDown
                }
            } else {
                val remainingEps = (totalEpisodesCount - completedEpIndex - 1).coerceAtLeast(0)
                val currentContrib = maxOf(currentReceived, currentTotalOrEstimate)
                val estPerRemaining = if (completedEpIndex > 0) {
                    baseBytes / completedEpIndex
                } else {
                    currentContrib
                }
                val estTotal = baseBytes + currentContrib + (estPerRemaining * remainingEps)
                if (estTotal > 0L) {
                    task.totalBytes = maxOf(totalDown, estTotal)
                }
            }
        }
    }

    private fun downloadSingleUrl(
        task: NativeDownloadTask,
        url: String,
        targetFile: File,
        append: Boolean,
        extraHeaders: Map<String, String> = emptyMap(),
        baseBytes: Long = 0L,
        completedEpIndex: Int = 0,
        totalEpisodesCount: Int = 1,
        onFraction: (Double) -> Unit,
    ): Long {
        if (isLoopbackUrl(url)) {
            throw IllegalStateException("Localhost proxy URL not valid for background download")
        }
        if (isDashUrl(url)) {
            return downloadDashAsMp4(
                task = task,
                mpdUrl = url,
                targetFile = targetFile,
                extraHeaders = extraHeaders,
                baseBytes = baseBytes,
                completedEpIndex = completedEpIndex,
                totalEpisodesCount = totalEpisodesCount,
                onFraction = onFraction,
            )
        }
        if (url.lowercase().contains("m3u8")) {
            return downloadHlsAsMp4(
                task = task,
                playlistUrl = url,
                targetFile = targetFile,
                extraHeaders = extraHeaders,
                baseBytes = baseBytes,
                completedEpIndex = completedEpIndex,
                totalEpisodesCount = totalEpisodesCount,
                onFraction = onFraction,
            )
        }

        val baseHeaders = effectiveHeaders(task)
        var existingBytes = if (!append && targetFile.exists()) targetFile.length() else 0L
        var expectedTotalLen = 0L
        var received = existingBytes
        var lastPersistBytes = received
        var lastEmitMs = 0L
        var forceMinimal = false
        var overrideUa: String? = null
        var disableRange = false

        val partsMetaFile = File("${targetFile.absolutePath}.parts")
        // Fast path: 16-connection work-stealing parallel HTTP Range download with exact resume (.parts sidecar)
        if (!append && (partsMetaFile.exists() || existingBytes == 0L)) {
            val fastBytes = tryParallelRangeDownload(
                taskId = task.id,
                startUrl = url,
                baseHeaders = baseHeaders,
                extraHeaders = extraHeaders,
                targetFile = targetFile,
                onProgress = { got, total ->
                    updateTaskByteProgress(
                        task = task,
                        baseBytes = baseBytes,
                        currentReceived = got,
                        currentTotalOrEstimate = total,
                        completedEpIndex = completedEpIndex,
                        totalEpisodesCount = totalEpisodesCount,
                    )
                    if (total > 0L) {
                        onFraction((got.toDouble() / total.toDouble()).coerceIn(0.0, 0.99))
                    }
                },
            )
            if (fastBytes != null && fastBytes > 0L) {
                if (!pausedOrRemovedIds.contains(task.id)) {
                    updateTaskByteProgress(
                        task = task,
                        baseBytes = baseBytes,
                        currentReceived = fastBytes,
                        currentTotalOrEstimate = fastBytes,
                        completedEpIndex = completedEpIndex,
                        totalEpisodesCount = totalEpisodesCount,
                    )
                }
                return fastBytes
            }
            if (pausedOrRemovedIds.contains(task.id)) {
                return readParallelCompletedBytes(partsMetaFile) ?: 0L
            }
            // If parallel state exists on disk, don't corrupt it by falling back to linear append
            if (partsMetaFile.exists()) {
                throw IllegalStateException("Download interrupted — tap Resume to continue")
            }
            existingBytes = if (!append && targetFile.exists()) targetFile.length() else 0L
            received = existingBytes
        }

        for (attempt in 1..5) {
            if (pausedOrRemovedIds.contains(task.id)) return received

            val rangeHeader = if (!disableRange && existingBytes > 0L) "bytes=$existingBytes-" else null
            var conn: HttpURLConnection? = null
            var streamError: Exception? = null
            try {
                val (resolvedUrl, openedConn) = openConnectionFollowingRedirects(
                    startUrl = url,
                    baseHeaders = baseHeaders,
                    extraHeaders = extraHeaders,
                    rangeHeader = rangeHeader,
                    connectTimeoutMs = 15000,
                    readTimeoutMs = 25000,
                    forceMinimalHeaders = forceMinimal,
                    overrideUserAgent = overrideUa,
                )
                conn = openedConn
                registerConn(task.id, openedConn)

                val code = openedConn.responseCode
                if ((code == 416 || code == 400) && existingBytes > 0L) {
                    if (code == 416 && expectedTotalLen > 0L && existingBytes >= expectedTotalLen) {
                        received = existingBytes
                        break
                    }
                    try { targetFile.delete() } catch (_: Exception) {}
                    existingBytes = 0L
                    received = 0L
                    disableRange = true
                    throw IllegalStateException("HTTP $code range reset")
                }
                if (code == 428 || code == 429 || code == 403) {
                    if (!forceMinimal) {
                        forceMinimal = true
                    } else if (overrideUa == null) {
                        overrideUa = "ktor-client"
                    }
                    throw IllegalStateException("HTTP $code")
                }
                if (code !in 200..399) {
                    throw IllegalStateException("HTTP $code")
                }
                val ct = (openedConn.contentType ?: "").lowercase()
                if (ct.contains("text/html")) {
                    throw IllegalStateException("Unsupported content type: $ct")
                }
                if (ct.contains("dash+xml")) {
                    unregisterConn(task.id, openedConn)
                    try { openedConn.disconnect() } catch (_: Exception) {}
                    conn = null
                    return downloadDashAsMp4(
                        task = task,
                        mpdUrl = resolvedUrl,
                        targetFile = targetFile,
                        extraHeaders = extraHeaders,
                        baseBytes = baseBytes,
                        completedEpIndex = completedEpIndex,
                        totalEpisodesCount = totalEpisodesCount,
                        onFraction = onFraction,
                    )
                }
                if (ct.contains("mpegurl") || ct.contains("m3u")) {
                    unregisterConn(task.id, openedConn)
                    try { openedConn.disconnect() } catch (_: Exception) {}
                    conn = null
                    return downloadHlsAsMp4(
                        task = task,
                        playlistUrl = resolvedUrl,
                        targetFile = targetFile,
                        extraHeaders = extraHeaders,
                        baseBytes = baseBytes,
                        completedEpIndex = completedEpIndex,
                        totalEpisodesCount = totalEpisodesCount,
                        onFraction = onFraction,
                    )
                }

                val useAppend = if (existingBytes > 0L && code == HttpURLConnection.HTTP_PARTIAL) {
                    true
                } else {
                    if (!append) {
                        existingBytes = 0L
                        received = 0L
                    }
                    append
                }

                val contentLen = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                    openedConn.contentLengthLong
                } else {
                    openedConn.contentLength.toLong()
                }
                val totalLen = when {
                    code == HttpURLConnection.HTTP_PARTIAL && contentLen > 0L -> existingBytes + contentLen
                    contentLen > 0L -> contentLen
                    else -> expectedTotalLen
                }
                if (totalLen > 0L) expectedTotalLen = totalLen
                if (expectedTotalLen > 0L) {
                    updateTaskByteProgress(
                        task = task,
                        baseBytes = baseBytes,
                        currentReceived = received,
                        currentTotalOrEstimate = expectedTotalLen,
                        completedEpIndex = completedEpIndex,
                        totalEpisodesCount = totalEpisodesCount,
                    )
                }

                val buf = ByteArray(256 * 1024)
                BufferedInputStream(openedConn.inputStream, 256 * 1024).use { input ->
                    BufferedOutputStream(FileOutputStream(targetFile, useAppend), 256 * 1024).use { out ->
                        while (!pausedOrRemovedIds.contains(task.id)) {
                            val read = input.read(buf)
                            if (read == -1) break
                            out.write(buf, 0, read)
                            received += read
                            val now = System.currentTimeMillis()
                            if (now - lastEmitMs >= 250L) {
                                lastEmitMs = now
                                updateTaskByteProgress(
                                    task = task,
                                    baseBytes = baseBytes,
                                    currentReceived = received,
                                    currentTotalOrEstimate = expectedTotalLen,
                                    completedEpIndex = completedEpIndex,
                                    totalEpisodesCount = totalEpisodesCount,
                                )
                                if (received - lastPersistBytes >= 2L * 1024 * 1024) {
                                    lastPersistBytes = received
                                    synchronized(lock) {
                                        writeIndexLocked(this)
                                    }
                                }
                                if (expectedTotalLen > 0L) {
                                    onFraction((received.toDouble() / expectedTotalLen.toDouble()).coerceIn(0.0, 0.99))
                                } else {
                                    onFraction(0.25)
                                }
                            }
                        }
                        out.flush()
                    }
                }
            } catch (e: Exception) {
                streamError = e
            } finally {
                unregisterConn(task.id, conn)
                try { conn?.disconnect() } catch (_: Exception) {}
            }

            if (pausedOrRemovedIds.contains(task.id)) return received
            val isComplete = expectedTotalLen <= 0L || received >= expectedTotalLen
            if (streamError == null && isComplete) {
                break
            }
            existingBytes = if (targetFile.exists()) targetFile.length() else received
            received = existingBytes
            if (attempt < 5) {
                try { Thread.sleep(450L) } catch (_: InterruptedException) {}
            } else {
                throw (streamError ?: IllegalStateException("Incomplete download ($received / $expectedTotalLen bytes)"))
            }
        }

        if (!pausedOrRemovedIds.contains(task.id) && received > 0L) {
            updateTaskByteProgress(
                task = task,
                baseBytes = baseBytes,
                currentReceived = received,
                currentTotalOrEstimate = received,
                completedEpIndex = completedEpIndex,
                totalEpisodesCount = totalEpisodesCount,
            )
        }
        return if (targetFile.exists() && targetFile.length() > 0L) targetFile.length() else received
    }

    private fun fetchText(
        taskId: String,
        uriStr: String,
        headers: Map<String, String>,
        maxAttempts: Int = 3,
    ): String {
        var lastError: Exception? = null
        var forceMinimal = false
        var overrideUa: String? = null
        for (attempt in 1..maxAttempts) {
            if (pausedOrRemovedIds.contains(taskId)) {
                throw IllegalStateException("Paused or removed")
            }
            var conn: HttpURLConnection? = null
            try {
                val (_, opened) = openConnectionFollowingRedirects(
                    startUrl = uriStr,
                    baseHeaders = headers,
                    connectTimeoutMs = 12000,
                    readTimeoutMs = 18000,
                    forceMinimalHeaders = forceMinimal,
                    overrideUserAgent = overrideUa,
                )
                conn = opened
                activeConnections[taskId] = opened
                val code = opened.responseCode
                if (code == 403 || code == 428 || code == 429) {
                    if (!forceMinimal) forceMinimal = true
                    else if (overrideUa == null) overrideUa = "ktor-client"
                    throw IllegalStateException("HTTP $code")
                }
                if (code !in 200..399) {
                    throw IllegalStateException("HTTP $code")
                }
                return opened.inputStream.bufferedReader().use { it.readText() }
            } catch (e: Exception) {
                lastError = e
                if (attempt < maxAttempts && !pausedOrRemovedIds.contains(taskId)) {
                    try { Thread.sleep(350L) } catch (_: InterruptedException) {}
                }
            } finally {
                activeConnections.remove(taskId)
                try { conn?.disconnect() } catch (_: Exception) {}
            }
        }
        throw (lastError ?: IllegalStateException("Failed to fetch playlist"))
    }

    private fun resolvePlaylistUri(baseUriStr: String, ref: String): String {
        val cleanRef = ref.trim()
        val base = URI(baseUriStr)
        val resolved = if (cleanRef.startsWith("http://") || cleanRef.startsWith("https://")) {
            URI(cleanRef)
        } else {
            base.resolve(cleanRef)
        }
        val rawQuery = base.rawQuery
        if (!rawQuery.isNullOrEmpty() && resolved.rawQuery.isNullOrEmpty()) {
            val s = resolved.toString()
            val hashIdx = s.indexOf('#')
            return if (hashIdx >= 0) {
                "${s.substring(0, hashIdx)}?$rawQuery${s.substring(hashIdx)}"
            } else {
                "$s?$rawQuery"
            }
        }
        return resolved.toString()
    }

    private fun normalizeHlsResolution(rawW: Int, rawH: Int): Int {
        val minDim = minOf(rawW, rawH)
        return when {
            minDim >= 1000 -> 1080
            minDim >= 650 -> 720
            minDim >= 500 -> 540
            minDim >= 440 -> 480
            minDim >= 300 -> 360
            else -> minDim
        }
    }

    private fun fetchBytesWithRetry(
        taskId: String,
        uriStr: String,
        headers: Map<String, String>,
        rangeStart: Long = -1L,
        rangeEnd: Long = -1L,
        maxAttempts: Int = 3,
    ): ByteArray {
        var lastError: Exception? = null
        val hasRange = rangeStart >= 0L && rangeEnd >= rangeStart
        var forceMinimal = false
        var overrideUa: String? = null
        for (attempt in 1..maxAttempts) {
            if (pausedOrRemovedIds.contains(taskId)) {
                throw IllegalStateException("Paused or removed")
            }
            var conn: HttpURLConnection? = null
            try {
                val (_, opened) = openConnectionFollowingRedirects(
                    startUrl = uriStr,
                    baseHeaders = headers,
                    rangeHeader = if (hasRange) "bytes=$rangeStart-$rangeEnd" else null,
                    connectTimeoutMs = 12000,
                    readTimeoutMs = 20000,
                    forceMinimalHeaders = forceMinimal,
                    overrideUserAgent = overrideUa,
                )
                conn = opened
                activeConnections[taskId] = opened
                val code = opened.responseCode
                if (code == 403 || code == 428 || code == 429) {
                    if (!forceMinimal) forceMinimal = true
                    else if (overrideUa == null) overrideUa = "ktor-client"
                    throw IllegalStateException("HTTP $code")
                }
                if (code !in 200..399) {
                    throw IllegalStateException("HTTP $code")
                }
                val expectedLen = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                    opened.contentLengthLong
                } else {
                    opened.contentLength.toLong()
                }
                val raw = opened.inputStream.use { it.readBytes() }
                if (!hasRange && expectedLen > 0L && raw.size.toLong() < expectedLen) {
                    throw IllegalStateException("Truncated segment (${raw.size}/$expectedLen bytes)")
                }
                if (hasRange && code == HttpURLConnection.HTTP_OK && raw.size > (rangeEnd - rangeStart + 1)) {
                    val from = rangeStart.toInt().coerceIn(0, raw.size)
                    val to = (rangeEnd.toInt() + 1).coerceIn(from, raw.size)
                    return raw.copyOfRange(from, to)
                }
                return raw
            } catch (e: Exception) {
                lastError = e
                if (attempt < maxAttempts && !pausedOrRemovedIds.contains(taskId)) {
                    try {
                        Thread.sleep(350L)
                    } catch (_: InterruptedException) {}
                }
            } finally {
                activeConnections.remove(taskId)
                try {
                    conn?.disconnect()
                } catch (_: Exception) {}
            }
        }
        throw (lastError ?: IllegalStateException("Network request failed"))
    }

    private fun parseHexIv(rawIv: String?): ByteArray? {
        if (rawIv.isNullOrBlank()) return null
        val clean = rawIv.trim().removePrefix("0x").removePrefix("0X")
        if (clean.isEmpty()) return null
        val padded = clean.padStart(32, '0').takeLast(32)
        return try {
            ByteArray(16) { i ->
                padded.substring(i * 2, i * 2 + 2).toInt(16).toByte()
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun sequenceIv(seqNum: Long): ByteArray {
        val iv = ByteArray(16)
        var v = seqNum
        for (i in 15 downTo 8) {
            iv[i] = (v and 0xFFL).toByte()
            v = v ushr 8
        }
        return iv
    }

    private fun parseByteRangeAttr(raw: String, fallbackOffset: Long): Pair<Long, Long>? {
        val clean = raw.trim().removeSurrounding("\"")
        val parts = clean.split('@')
        val len = parts.getOrNull(0)?.toLongOrNull() ?: return null
        if (len <= 0L) return null
        val offset = parts.getOrNull(1)?.toLongOrNull() ?: fallbackOffset.coerceAtLeast(0L)
        return offset to (offset + len - 1L)
    }

    private data class HlsAudioMedia(
        val groupId: String,
        val uri: String,
        val isDefault: Boolean,
        val isAutoSelect: Boolean,
    )

    private data class HlsSegmentSpec(
        val url: String,
        val keyMethod: String,
        val keyUri: String?,
        val explicitIv: ByteArray?,
        val mediaSeqIndex: Long,
        val discontinuityGroup: Int,
        val initMapUrl: String? = null,
        val initMapRangeStart: Long = -1L,
        val initMapRangeEnd: Long = -1L,
        val rangeStart: Long = -1L,
        val rangeEnd: Long = -1L,
    )

    private data class ParsedMediaPlaylist(
        val segments: List<HlsSegmentSpec>,
        val totalSeconds: Double,
    )

    private fun parseHlsMediaPlaylist(
        playlistUrl: String,
        body: String,
    ): ParsedMediaPlaylist {
        val segments = mutableListOf<HlsSegmentSpec>()
        var totalSeconds = 0.0
        var mediaSequence = 0L
        var segCounter = 0L
        var activeKeyMethod = "NONE"
        var activeKeyUri: String? = null
        var activeExplicitIv: ByteArray? = null
        var discontinuityGroup = 0
        var hasSegmentsInGroup = false
        var activeInitUrl: String? = null
        var activeInitRangeStart = -1L
        var activeInitRangeEnd = -1L
        var nextByteRangeStart = 0L
        var pendingRangeStart = -1L
        var pendingRangeEnd = -1L

        for (rawLine in body.lineSequence()) {
            val line = rawLine.trim()
            if (line.startsWith("#EXT-X-MEDIA-SEQUENCE:")) {
                mediaSequence = line.removePrefix("#EXT-X-MEDIA-SEQUENCE:").trim().toLongOrNull() ?: 0L
            } else if (line.startsWith("#EXT-X-DISCONTINUITY")) {
                if (hasSegmentsInGroup) {
                    discontinuityGroup++
                    hasSegmentsInGroup = false
                }
            } else if (line.startsWith("#EXT-X-KEY:")) {
                val methodM = Regex("METHOD=([^,\\s]+)").find(line)
                activeKeyMethod = methodM?.groupValues?.get(1)?.uppercase() ?: "NONE"
                val uriM = Regex("URI=\"([^\"]+)\"").find(line)
                val rawKeyUri = uriM?.groupValues?.get(1) ?: ""
                activeKeyUri = if (rawKeyUri.isNotEmpty()) resolvePlaylistUri(playlistUrl, rawKeyUri) else null
                val ivM = Regex("IV=([^,\\s]+)").find(line)
                activeExplicitIv = parseHexIv(ivM?.groupValues?.get(1))
            } else if (line.startsWith("#EXT-X-MAP:")) {
                val m = Regex("URI=\"([^\"]+)\"").find(line)
                val rawMap = m?.groupValues?.get(1) ?: ""
                if (rawMap.isNotEmpty()) {
                    if (hasSegmentsInGroup) {
                        discontinuityGroup++
                        hasSegmentsInGroup = false
                    }
                    activeInitUrl = resolvePlaylistUri(playlistUrl, rawMap)
                    val brM = Regex("BYTERANGE=\"([^\"]+)\"").find(line)
                    val brPair = brM?.groupValues?.get(1)?.let { parseByteRangeAttr(it, 0L) }
                    activeInitRangeStart = brPair?.first ?: -1L
                    activeInitRangeEnd = brPair?.second ?: -1L
                }
            } else if (line.startsWith("#EXT-X-BYTERANGE:")) {
                val brPair = parseByteRangeAttr(line.removePrefix("#EXT-X-BYTERANGE:"), nextByteRangeStart)
                if (brPair != null) {
                    pendingRangeStart = brPair.first
                    pendingRangeEnd = brPair.second
                    nextByteRangeStart = brPair.second + 1L
                }
            } else if (line.startsWith("#EXTINF:")) {
                val durStr = line.removePrefix("#EXTINF:").substringBefore(',').trim()
                totalSeconds += durStr.toDoubleOrNull() ?: 0.0
            } else if (line.isNotEmpty() && !line.startsWith("#")) {
                segments.add(
                    HlsSegmentSpec(
                        url = resolvePlaylistUri(playlistUrl, line),
                        keyMethod = activeKeyMethod,
                        keyUri = activeKeyUri,
                        explicitIv = activeExplicitIv,
                        mediaSeqIndex = mediaSequence + segCounter,
                        discontinuityGroup = discontinuityGroup,
                        initMapUrl = activeInitUrl,
                        initMapRangeStart = activeInitRangeStart,
                        initMapRangeEnd = activeInitRangeEnd,
                        rangeStart = pendingRangeStart,
                        rangeEnd = pendingRangeEnd,
                    )
                )
                hasSegmentsInGroup = true
                pendingRangeStart = -1L
                pendingRangeEnd = -1L
                segCounter++
            }
        }
        return ParsedMediaPlaylist(segments, totalSeconds)
    }

    private fun downloadSegmentsAsChunks(
        task: NativeDownloadTask,
        segments: List<HlsSegmentSpec>,
        headers: Map<String, String>,
        tempDir: File,
        prefix: String,
        progressBase: Double,
        progressSpan: Double,
        onProgress: (Double, Long) -> Unit,
    ): Pair<List<File>, Long> {
        if (segments.isEmpty()) return emptyList<File>() to 0L
        val segDir = File(tempDir, "${prefix}_segs")
        if (!segDir.exists()) segDir.mkdirs()

        val keyCache = ConcurrentHashMap<String, ByteArray>()
        val initCache = ConcurrentHashMap<String, ByteArray>()
        val downloadedBytes = AtomicLong(0L)
        val completedCount = AtomicInteger(0)
        val lastEmitMs = AtomicLong(0L)
        val firstError = java.util.concurrent.atomic.AtomicReference<Exception?>(null)
        val pendingQueue = ConcurrentLinkedQueue<Int>()

        // Resume support: skip already-downloaded segment files on disk
        for (idx in segments.indices) {
            val f = File(segDir, "s_%05d.bin".format(idx))
            if (f.exists() && f.length() > 0L) {
                downloadedBytes.addAndGet(f.length())
                completedCount.incrementAndGet()
            } else {
                pendingQueue.add(idx)
            }
        }
        val initialDone = completedCount.get()
        if (initialDone > 0) {
            val frac = progressBase + ((initialDone.toDouble() / segments.size.toDouble()) * progressSpan)
            onProgress(frac.coerceIn(0.0, 0.99), downloadedBytes.get())
        }

        // Continuous sliding window + tail speculative hedge racing (keeps speed flat through 80-100%)
        val inFlight = ConcurrentHashMap<Int, LongArray>() // idx -> [startedAtMs, lastHedgeAtMs, hedgeCount, activeWorkers]
        val completedFlags = Array(segments.size) { i ->
            val f = File(segDir, "s_%05d.bin".format(i))
            AtomicBoolean(f.exists() && f.length() > 0L)
        }
        val workerCount = minOf(16, maxOf(pendingQueue.size, if (pendingQueue.isNotEmpty()) 2 else 0))
        if (workerCount > 0) {
            val futures = (0 until workerCount).map {
                segmentExecutor.submit(Callable {
                    while (!pausedOrRemovedIds.contains(task.id) && firstError.get() == null) {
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
                                try { Thread.sleep(80L) } catch (_: InterruptedException) {}
                                continue
                            }
                        }

                        val seg = segments[activeIdx]
                        val dest = File(segDir, "s_%05d.bin".format(activeIdx))
                        if (completedFlags[activeIdx].get() || (dest.exists() && dest.length() > 0L)) {
                            if (completedFlags[activeIdx].compareAndSet(false, true)) {
                                downloadedBytes.addAndGet(dest.length())
                                completedCount.incrementAndGet()
                            }
                            inFlight.remove(activeIdx)
                            continue
                        }
                        var segErr: Exception? = null
                        try {
                            var data = fetchBytesWithRetry(
                                taskId = task.id,
                                uriStr = seg.url,
                                headers = headers,
                                rangeStart = seg.rangeStart,
                                rangeEnd = seg.rangeEnd,
                            )
                            if (pausedOrRemovedIds.contains(task.id)) break
                            if (completedFlags[activeIdx].get()) {
                                inFlight.remove(activeIdx)
                                continue
                            }
                            if (seg.keyMethod == "AES-128" && !seg.keyUri.isNullOrEmpty()) {
                                val keyBytes = keyCache[seg.keyUri]
                                    ?: fetchBytesWithRetry(task.id, seg.keyUri, headers).also {
                                        keyCache[seg.keyUri] = it
                                    }
                                val iv = seg.explicitIv ?: sequenceIv(seg.mediaSeqIndex)
                                val cipher = Cipher.getInstance("AES/CBC/PKCS5Padding")
                                cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(keyBytes, "AES"), IvParameterSpec(iv))
                                data = cipher.doFinal(data)
                            }
                            if (pausedOrRemovedIds.contains(task.id)) break
                            if (completedFlags[activeIdx].compareAndSet(false, true)) {
                                inFlight.remove(activeIdx)
                                val tmp = File(segDir, "s_%05d_h$hedgeTag.tmp".format(activeIdx))
                                tmp.writeBytes(data)
                                if (!tmp.renameTo(dest)) {
                                    dest.writeBytes(data)
                                    tmp.delete()
                                }
                                val got = downloadedBytes.addAndGet(data.size.toLong())
                                val done = completedCount.incrementAndGet()
                                val now = System.currentTimeMillis()
                                val prev = lastEmitMs.get()
                                if (done >= segments.size || (now - prev >= 200L && lastEmitMs.compareAndSet(prev, now))) {
                                    val frac = progressBase + ((done.toDouble() / segments.size.toDouble()) * progressSpan)
                                    onProgress(frac.coerceIn(0.0, 0.99), got)
                                }
                            }
                        } catch (e: Exception) {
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
                                    if (!pausedOrRemovedIds.contains(task.id) && segErr != null) {
                                        firstError.compareAndSet(null, segErr)
                                    }
                                }
                            }
                        }
                        if (segErr != null && firstError.get() != null) break
                    }
                    true
                })
            }
            for (f in futures) {
                try { f.get() } catch (_: Exception) {}
            }
        }

        if (pausedOrRemovedIds.contains(task.id)) {
            return emptyList<File>() to downloadedBytes.get()
        }
        firstError.get()?.let { throw it }

        // Assemble cached segments strictly in exact original order
        val chunkFiles = mutableListOf<File>()
        var currentGroup = -1
        var currentOut: BufferedOutputStream? = null
        var received = 0L
        val copyBuf = ByteArray(256 * 1024)
        try {
            for (idx in segments.indices) {
                if (pausedOrRemovedIds.contains(task.id)) break
                val seg = segments[idx]
                if (seg.discontinuityGroup != currentGroup || currentOut == null) {
                    currentOut?.flush()
                    currentOut?.close()
                    currentGroup = seg.discontinuityGroup
                    val chunkFile = File(tempDir, "${prefix}_$currentGroup.bin")
                    chunkFiles.add(chunkFile)
                    currentOut = BufferedOutputStream(FileOutputStream(chunkFile, false), 256 * 1024)

                    val mapUrl = seg.initMapUrl
                    if (!mapUrl.isNullOrEmpty()) {
                        val mapKey = "$mapUrl|${seg.initMapRangeStart}|${seg.initMapRangeEnd}"
                        val mapBytes = initCache[mapKey] ?: fetchBytesWithRetry(
                            taskId = task.id,
                            uriStr = mapUrl,
                            headers = headers,
                            rangeStart = seg.initMapRangeStart,
                            rangeEnd = seg.initMapRangeEnd,
                        ).also { initCache[mapKey] = it }
                        currentOut?.write(mapBytes)
                        received += mapBytes.size
                    }
                }
                val segFile = File(segDir, "s_%05d.bin".format(idx))
                if (segFile.exists() && segFile.length() > 0L) {
                    BufferedInputStream(segFile.inputStream(), 256 * 1024).use { inp ->
                        while (true) {
                            val n = inp.read(copyBuf)
                            if (n == -1) break
                            currentOut?.write(copyBuf, 0, n)
                            received += n
                        }
                    }
                }
            }
            currentOut?.flush()
        } finally {
            try { currentOut?.close() } catch (_: Exception) {}
        }
        return chunkFiles to received
    }

    private fun probeFirstMinPtsUs(chunk: File, prefix: String): Long {
        val probe = MediaExtractor()
        return try {
            probe.setDataSource(chunk.absolutePath)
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

    private fun copyTrackChunksToMuxer(
        taskId: String,
        chunkFiles: List<File>,
        muxer: MediaMuxer,
        muxTrackIndex: Int,
        selectAudioInsteadOfVideo: Boolean,
        initialAnchorUs: Long? = null,
        onBytesAdvanced: ((Long) -> Unit)? = null,
    ) {
        var buf = ByteBuffer.allocateDirect(4 * 1024 * 1024)
        val info = MediaCodec.BufferInfo()
        var runningMaxPtsUs = 0L
        var isFirstWrittenChunk = true
        var lastReportMs = 0L
        var approxProcessed = 0L

        for (chunk in chunkFiles) {
            if (pausedOrRemovedIds.contains(taskId)) break
            val prefix = if (selectAudioInsteadOfVideo) "audio/" else "video/"
            val minPtsUs = if (chunkFiles.size == 1) 0L else probeFirstMinPtsUs(chunk, prefix)
            val extractor = MediaExtractor()
            try {
                extractor.setDataSource(chunk.absolutePath)
                var srcTrack = -1
                for (t in 0 until extractor.trackCount) {
                    val fmt = extractor.getTrackFormat(t)
                    val mime = fmt.getString(MediaFormat.KEY_MIME) ?: ""
                    if (mime.startsWith(prefix)) {
                        srcTrack = t
                        break
                    }
                }
                if (srcTrack < 0) continue
                extractor.selectTrack(srcTrack)

                var chunkOffsetUs = if (isFirstWrittenChunk) {
                    if (initialAnchorUs != null) -initialAnchorUs else -minPtsUs
                } else {
                    (runningMaxPtsUs + 33_333L) - minPtsUs
                }
                var offsetResolved = !isFirstWrittenChunk || initialAnchorUs != null || chunkFiles.size > 1
                isFirstWrittenChunk = false

                var chunkMaxWrittenUs = runningMaxPtsUs
                while (!pausedOrRemovedIds.contains(taskId)) {
                    val idx = extractor.sampleTrackIndex
                    if (idx < 0) break
                    if (idx == srcTrack) {
                        val needed = extractor.sampleSize.toInt()
                        if (needed > buf.capacity()) {
                            buf = ByteBuffer.allocateDirect(needed + 131072)
                        }
                        buf.clear()
                        val sampleSize = extractor.readSampleData(buf, 0)
                        if (sampleSize < 0) break
                        val rawPts = extractor.sampleTime
                        if (!offsetResolved && rawPts >= 0L) {
                            chunkOffsetUs = -rawPts
                            offsetResolved = true
                        }
                        val shifted = (if (rawPts >= 0L) rawPts + chunkOffsetUs else runningMaxPtsUs)
                            .coerceAtLeast(0L)
                        info.offset = 0
                        info.size = sampleSize
                        info.presentationTimeUs = shifted
                        info.flags =
                            if ((extractor.sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC) != 0) {
                                MediaCodec.BUFFER_FLAG_KEY_FRAME
                            } else {
                                0
                            }
                        muxer.writeSampleData(muxTrackIndex, buf, info)
                        if (shifted > chunkMaxWrittenUs) chunkMaxWrittenUs = shifted
                        approxProcessed += sampleSize
                        if (onBytesAdvanced != null) {
                            val now = System.currentTimeMillis()
                            if (now - lastReportMs >= 250L) {
                                lastReportMs = now
                                onBytesAdvanced(approxProcessed)
                            }
                        }
                    }
                    if (!extractor.advance()) break
                }
                runningMaxPtsUs = chunkMaxWrittenUs
            } finally {
                try { extractor.release() } catch (_: Exception) {}
            }
        }
        onBytesAdvanced?.invoke(approxProcessed)
    }

    private fun inspectTrackFormat(file: File, prefix: String): MediaFormat? {
        val extractor = MediaExtractor()
        return try {
            extractor.setDataSource(file.absolutePath)
            for (t in 0 until extractor.trackCount) {
                val fmt = extractor.getTrackFormat(t)
                val mime = fmt.getString(MediaFormat.KEY_MIME) ?: ""
                if (mime.startsWith(prefix)) {
                    return fmt
                }
            }
            null
        } catch (_: Exception) {
            null
        } finally {
            try { extractor.release() } catch (_: Exception) {}
        }
    }

    private fun isMpegTsFile(file: File): Boolean {
        return try {
            val packetSize = 188
            val checks = 5
            val len = file.length()
            if (len < packetSize * 3L) return false
            val toRead = minOf(len, (packetSize * checks).toLong()).toInt()
            val header = ByteArray(toRead)
            file.inputStream().use { inp ->
                var total = 0
                while (total < toRead) {
                    val n = inp.read(header, total, toRead - total)
                    if (n <= 0) break
                    total += n
                }
                if (total < packetSize * 3) return false
                var offset = 0
                var matched = 0
                while (offset < total) {
                    if ((header[offset].toInt() and 0xFF) != 0x47) return false
                    matched++
                    offset += packetSize
                }
                matched >= 3
            }
        } catch (_: Exception) {
            false
        }
    }

    /**
     * Timestamp-interleaved single-pass MP4 muxer for single video.bin + audio.bin files.
     * Avoids redundant MediaExtractor scans and prevents Android MediaMuxer from stalling
     * on muxer.stop() when 2GB+ of video precedes audio.
     */
    private fun remuxInterleavedSingleFiles(
        taskId: String,
        videoFile: File,
        audioFile: File?,
        targetFile: File,
        onProgress: ((Double) -> Unit)? = null,
    ): Boolean {
        val tmpOut = File(targetFile.parentFile, "${targetFile.name}.remux.tmp.mp4")
        if (tmpOut.exists()) tmpOut.delete()

        val hasSeparateAudio = audioFile != null && audioFile.exists() && audioFile.length() > 0L
        val actualAudioFile = if (hasSeparateAudio) audioFile else videoFile
        val vEx = MediaExtractor()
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
            var vPts = if (!vDone && vEx.sampleTrackIndex >= 0) {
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

            while (!pausedOrRemovedIds.contains(taskId) && (!vDone || !aDone)) {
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

                if (onProgress != null) {
                    val now = System.currentTimeMillis()
                    if (now - lastEmitMs >= 250L) {
                        lastEmitMs = now
                        onProgress((processedBytes.toDouble() / totalBytes.toDouble()).coerceIn(0.0, 1.0))
                    }
                }
            }

            if (pausedOrRemovedIds.contains(taskId)) {
                try { if (muxerStarted) muxer.stop() } catch (_: Exception) {}
                muxerStarted = false
                if (tmpOut.exists()) tmpOut.delete()
                return false
            }
            muxer.stop()
            muxerStarted = false
            muxer.release()
            muxer = null

            onProgress?.invoke(1.0)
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
            if (tmpOut.exists() && !pausedOrRemovedIds.contains(taskId)) {
                try { tmpOut.delete() } catch (_: Exception) {}
            }
        }
    }

    private fun remuxChunksToMp4(
        taskId: String,
        videoChunks: List<File>,
        audioChunks: List<File>,
        targetFile: File,
        onProgress: ((Double) -> Unit)? = null,
    ) {
        if (videoChunks.isEmpty()) throw IllegalStateException("No video chunks")

        // Single-chunk muxed MPEG-TS (e.g., KukuTV HLS VOD) already carries intact
        // H.264 B-frame PTS/DTS ordering and ADTS-AAC sync. Android MediaMuxer drops
        // DTS and writes separate track anchors, corrupting B-frame playback/sync.
        // Preserving the raw MPEG-TS bytes losslessly lets Media3 TsExtractor play it cleanly.
        if (audioChunks.isEmpty() && videoChunks.size == 1 && isMpegTsFile(videoChunks.first())) {
            val src = videoChunks.first()
            if (targetFile.exists()) targetFile.delete()
            if (!src.renameTo(targetFile)) {
                src.copyTo(targetFile, overwrite = true)
                src.delete()
            }
            onProgress?.invoke(1.0)
            return
        }

        // Fast path for single video.bin (+ optional audio.bin): interleaved single-pass muxer
        if (videoChunks.size == 1 && audioChunks.size <= 1) {
            val ok = try {
                remuxInterleavedSingleFiles(
                    taskId = taskId,
                    videoFile = videoChunks.first(),
                    audioFile = audioChunks.firstOrNull(),
                    targetFile = targetFile,
                    onProgress = onProgress,
                )
            } catch (e: Exception) {
                if (audioChunks.isNotEmpty()) throw e
                false
            }
            if (ok || pausedOrRemovedIds.contains(taskId)) return
        }

        val tmpOut = File(targetFile.parentFile, "${targetFile.name}.remux.tmp.mp4")
        if (tmpOut.exists()) tmpOut.delete()

        val videoFmt = inspectTrackFormat(videoChunks.first(), "video/")
        val audioFmt = if (audioChunks.isNotEmpty()) {
            inspectTrackFormat(audioChunks.first(), "audio/")
        } else {
            inspectTrackFormat(videoChunks.first(), "audio/")
        }

        if (videoFmt == null && audioFmt == null) {
            // Fallback raw copy if container cannot be parsed by MediaExtractor
            BufferedOutputStream(FileOutputStream(tmpOut, false), 256 * 1024).use { out ->
                videoChunks.forEach { chunk ->
                    BufferedInputStream(chunk.inputStream(), 256 * 1024).use { inp -> inp.copyTo(out) }
                }
            }
            if (targetFile.exists()) targetFile.delete()
            if (!tmpOut.renameTo(targetFile)) {
                tmpOut.copyTo(targetFile, overwrite = true)
                tmpOut.delete()
            }
            onProgress?.invoke(1.0)
            return
        }

        val totalInputBytes = (videoChunks.sumOf { it.length() } + audioChunks.sumOf { it.length() }).coerceAtLeast(1L)
        var videoProcessed = 0L

        var remuxSucceeded = false
        val muxer = MediaMuxer(tmpOut.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        var muxerStarted = false
        try {
            val muxVideoTrack = if (videoFmt != null) muxer.addTrack(videoFmt) else -1
            val muxAudioTrack = if (audioFmt != null) muxer.addTrack(audioFmt) else -1
            if (muxVideoTrack < 0 && muxAudioTrack < 0) {
                throw IllegalStateException("No compatible tracks for MP4 muxing")
            }
            muxer.start()
            muxerStarted = true

            val audioSrcChunks = if (audioChunks.isNotEmpty()) audioChunks else videoChunks
            val sharedAnchorUs: Long? = if (muxVideoTrack >= 0 && muxAudioTrack >= 0 && videoChunks.size > 1) {
                val vMin = probeFirstMinPtsUs(videoChunks.first(), "video/")
                val aMin = probeFirstMinPtsUs(audioSrcChunks.first(), "audio/")
                if (vMin > 0L && aMin > 0L && kotlin.math.abs(vMin - aMin) < 10_000_000L) {
                    minOf(vMin, aMin)
                } else {
                    null
                }
            } else {
                null
            }

            if (muxVideoTrack >= 0) {
                copyTrackChunksToMuxer(
                    taskId = taskId,
                    chunkFiles = videoChunks,
                    muxer = muxer,
                    muxTrackIndex = muxVideoTrack,
                    selectAudioInsteadOfVideo = false,
                    initialAnchorUs = sharedAnchorUs,
                    onBytesAdvanced = { b ->
                        videoProcessed = b
                        onProgress?.invoke((b.toDouble() / totalInputBytes.toDouble()).coerceIn(0.0, 0.99))
                    },
                )
            }
            if (muxAudioTrack >= 0 && !pausedOrRemovedIds.contains(taskId)) {
                copyTrackChunksToMuxer(
                    taskId = taskId,
                    chunkFiles = audioSrcChunks,
                    muxer = muxer,
                    muxTrackIndex = muxAudioTrack,
                    selectAudioInsteadOfVideo = true,
                    initialAnchorUs = sharedAnchorUs,
                    onBytesAdvanced = { b ->
                        onProgress?.invoke(((videoProcessed + b).toDouble() / totalInputBytes.toDouble()).coerceIn(0.0, 1.0))
                    },
                )
            }
            remuxSucceeded = !pausedOrRemovedIds.contains(taskId)
        } catch (e: Exception) {
            if (audioChunks.isEmpty()) {
                // Fallback to raw concatenation only when no external audio split exists
                try { if (muxerStarted) muxer.stop() } catch (_: Exception) {}
                try { muxer.release() } catch (_: Exception) {}
                if (tmpOut.exists()) tmpOut.delete()
                BufferedOutputStream(FileOutputStream(tmpOut, false), 256 * 1024).use { out ->
                    videoChunks.forEach { chunk ->
                        BufferedInputStream(chunk.inputStream(), 256 * 1024).use { inp -> inp.copyTo(out) }
                    }
                }
                remuxSucceeded = true
                if (targetFile.exists()) targetFile.delete()
                if (!tmpOut.renameTo(targetFile)) {
                    tmpOut.copyTo(targetFile, overwrite = true)
                    tmpOut.delete()
                }
                onProgress?.invoke(1.0)
                return
            }
            throw e
        } finally {
            try { if (muxerStarted) muxer.stop() } catch (_: Exception) {}
            try { muxer.release() } catch (_: Exception) {}
        }

        if (remuxSucceeded && tmpOut.exists() && tmpOut.length() > 0L) {
            if (targetFile.exists()) targetFile.delete()
            if (!tmpOut.renameTo(targetFile)) {
                tmpOut.copyTo(targetFile, overwrite = true)
                tmpOut.delete()
            }
            onProgress?.invoke(1.0)
        } else {
            if (tmpOut.exists()) tmpOut.delete()
        }
    }

    private fun remuxPartFilesToMp4(
        taskId: String,
        partFiles: List<File>,
        mergedOut: File,
    ) {
        if (partFiles.size == 1) {
            val single = partFiles.first()
            if (mergedOut.exists()) mergedOut.delete()
            if (!single.renameTo(mergedOut)) {
                single.copyTo(mergedOut, overwrite = true)
                single.delete()
            }
            return
        }
        remuxChunksToMp4(
            taskId = taskId,
            videoChunks = partFiles,
            audioChunks = emptyList(),
            targetFile = mergedOut,
        )
    }

    private fun downloadHlsAsMp4(
        task: NativeDownloadTask,
        playlistUrl: String,
        targetFile: File,
        extraHeaders: Map<String, String> = emptyMap(),
        baseBytes: Long = 0L,
        completedEpIndex: Int = 0,
        totalEpisodesCount: Int = 1,
        onFraction: (Double) -> Unit,
    ): Long {
        val headers = sanitizeHeadersForUrl(playlistUrl, effectiveHeaders(task), extraHeaders)
        var activeUrl = playlistUrl
        var body = fetchText(task.id, activeUrl, headers)
        var selectedBw = 0L
        var selectedAudioUrl: String? = null

        var depth = 0
        while (body.contains("#EXT-X-STREAM-INF") && depth < 3) {
            depth++
            val audioMedias = mutableListOf<HlsAudioMedia>()
            for (rawLine in body.lineSequence()) {
                val line = rawLine.trim()
                if (line.startsWith("#EXT-X-MEDIA:") && line.contains("TYPE=AUDIO")) {
                    val gid = Regex("GROUP-ID=\"([^\"]+)\"").find(line)?.groupValues?.get(1) ?: ""
                    val uriRaw = Regex("URI=\"([^\"]+)\"").find(line)?.groupValues?.get(1) ?: ""
                    if (uriRaw.isNotEmpty()) {
                        audioMedias.add(
                            HlsAudioMedia(
                                groupId = gid,
                                uri = resolvePlaylistUri(activeUrl, uriRaw),
                                isDefault = line.contains("DEFAULT=YES"),
                                isAutoSelect = line.contains("AUTOSELECT=YES"),
                            )
                        )
                    }
                }
            }

            val lowerRes = task.resolution.trim().lowercase()
            val preferHighest = lowerRes.isEmpty() ||
                lowerRes == "auto" ||
                lowerRes == "best" ||
                lowerRes == "highest"
            val resMatch = Regex("\\d+").find(task.resolution)?.value?.toIntOrNull() ?: 1080
            var bestUrl: String? = null
            var bestScore = if (preferHighest) -1 else Int.MAX_VALUE
            var bestBw = 0L
            var bestAudioGroup: String? = null
            var curRes = 0
            var curBw = 0L
            var curAudioGroup: String? = null

            for (rawLine in body.lineSequence()) {
                val line = rawLine.trim()
                if (line.startsWith("#EXT-X-STREAM-INF:")) {
                    val rm = Regex("RESOLUTION=(\\d+)[xX×](\\d+)").find(line)
                    curRes = if (rm != null) {
                        val w = rm.groupValues[1].toIntOrNull() ?: 0
                        val h = rm.groupValues[2].toIntOrNull() ?: 0
                        normalizeHlsResolution(w, h)
                    } else 0
                    val bm = Regex("BANDWIDTH=(\\d+)").find(line)
                    curBw = bm?.groupValues?.get(1)?.toLongOrNull() ?: 0L
                    curAudioGroup = Regex("AUDIO=\"([^\"]+)\"").find(line)?.groupValues?.get(1)
                } else if (line.isNotEmpty() && !line.startsWith("#")) {
                    val cand = resolvePlaylistUri(activeUrl, line)
                    if (preferHighest) {
                        if (bestUrl == null || curRes > bestScore || (curRes == bestScore && curBw > bestBw)) {
                            bestScore = curRes
                            bestBw = curBw
                            bestUrl = cand
                            bestAudioGroup = curAudioGroup
                        }
                    } else {
                        val diff = if (curRes > 0) kotlin.math.abs(curRes - resMatch) else 5000
                        if (bestUrl == null || diff < bestScore || (diff == bestScore && curBw > bestBw)) {
                            bestScore = diff
                            bestBw = curBw
                            bestUrl = cand
                            bestAudioGroup = curAudioGroup
                        }
                    }
                    curRes = 0
                    curBw = 0L
                    curAudioGroup = null
                }
            }

            if (selectedAudioUrl == null && audioMedias.isNotEmpty()) {
                val matchingGroup = if (!bestAudioGroup.isNullOrEmpty()) {
                    audioMedias.filter { it.groupId == bestAudioGroup }
                } else {
                    audioMedias
                }
                val pool = matchingGroup.ifEmpty { audioMedias }
                selectedAudioUrl = (pool.firstOrNull { it.isDefault }
                    ?: pool.firstOrNull { it.isAutoSelect }
                    ?: pool.firstOrNull())?.uri
            }

            if (bestUrl == null || bestUrl == activeUrl) break
            activeUrl = bestUrl
            selectedBw = bestBw
            body = fetchText(task.id, activeUrl, headers)
        }

        val parsedVideo = parseHlsMediaPlaylist(activeUrl, body)
        if (parsedVideo.segments.isEmpty()) {
            throw IllegalStateException("Empty HLS playlist")
        }

        var parsedAudio: ParsedMediaPlaylist? = null
        if (!selectedAudioUrl.isNullOrEmpty()) {
            try {
                val audioBody = fetchText(task.id, selectedAudioUrl, headers)
                val p = parseHlsMediaPlaylist(selectedAudioUrl, audioBody)
                if (p.segments.isNotEmpty()) parsedAudio = p
            } catch (_: Exception) {}
        }

        val estEpBytes = if (parsedVideo.totalSeconds > 0.0) {
            val bw = if (selectedBw > 0L) selectedBw else 1_200_000L
            ((parsedVideo.totalSeconds * bw) / 8.0).toLong()
        } else 0L
        if (estEpBytes > 0L) {
            updateTaskByteProgress(
                task = task,
                baseBytes = baseBytes,
                currentReceived = 0L,
                currentTotalOrEstimate = estEpBytes,
                completedEpIndex = completedEpIndex,
                totalEpisodesCount = totalEpisodesCount,
            )
        }

        // Stable temp directory keyed by task + target name so pause/fail keeps all downloaded segments
        val stableKey = task.id.hashCode().toUInt().toString(16)
        val tempDir = File(targetFile.parentFile, "${task.id}_${targetFile.nameWithoutExtension}_${stableKey}_hls_tmp")
        if (!tempDir.exists()) tempDir.mkdirs()

        var succeeded = false
        try {
            val videoSpan = if (parsedAudio != null) 0.78 else 0.92
            val (videoChunks, videoBytes) = downloadSegmentsAsChunks(
                task = task,
                segments = parsedVideo.segments,
                headers = headers,
                tempDir = tempDir,
                prefix = "v",
                progressBase = 0.0,
                progressSpan = videoSpan,
                onProgress = { frac, bytes ->
                    updateTaskByteProgress(
                        task = task,
                        baseBytes = baseBytes,
                        currentReceived = bytes,
                        currentTotalOrEstimate = estEpBytes,
                        completedEpIndex = completedEpIndex,
                        totalEpisodesCount = totalEpisodesCount,
                    )
                    onFraction(frac)
                },
            )
            if (pausedOrRemovedIds.contains(task.id)) return videoBytes

            var audioChunks: List<File> = emptyList()
            var totalBytesDownloaded = videoBytes
            if (parsedAudio != null) {
                val (aChunks, audioBytes) = downloadSegmentsAsChunks(
                    task = task,
                    segments = parsedAudio.segments,
                    headers = headers,
                    tempDir = tempDir,
                    prefix = "a",
                    progressBase = 0.78,
                    progressSpan = 0.16,
                    onProgress = { frac, bytes ->
                        updateTaskByteProgress(
                            task = task,
                            baseBytes = baseBytes,
                            currentReceived = videoBytes + bytes,
                            currentTotalOrEstimate = estEpBytes,
                            completedEpIndex = completedEpIndex,
                            totalEpisodesCount = totalEpisodesCount,
                        )
                        onFraction(frac)
                    },
                )
                audioChunks = aChunks
                totalBytesDownloaded += audioBytes
            }
            if (pausedOrRemovedIds.contains(task.id)) return totalBytesDownloaded

            updateTaskByteProgress(
                task = task,
                baseBytes = baseBytes,
                currentReceived = totalBytesDownloaded,
                currentTotalOrEstimate = totalBytesDownloaded,
                completedEpIndex = completedEpIndex,
                totalEpisodesCount = totalEpisodesCount,
            )
            onFraction(0.95)
            remuxChunksToMp4(
                taskId = task.id,
                videoChunks = videoChunks,
                audioChunks = audioChunks,
                targetFile = targetFile,
                onProgress = { muxFrac ->
                    onFraction((0.95 + muxFrac * 0.049).coerceIn(0.95, 0.999))
                },
            )

            val finalSize = if (targetFile.exists() && targetFile.length() > 0L) targetFile.length() else totalBytesDownloaded
            if (!pausedOrRemovedIds.contains(task.id) && finalSize > 0L) {
                succeeded = true
                updateTaskByteProgress(
                    task = task,
                    baseBytes = baseBytes,
                    currentReceived = finalSize,
                    currentTotalOrEstimate = finalSize,
                    completedEpIndex = completedEpIndex,
                    totalEpisodesCount = totalEpisodesCount,
                )
            }
            return finalSize
        } finally {
            // Only remove tempDir once remuxing finished; keep segments on pause/failure for instant resume!
            if (succeeded) {
                try { tempDir.deleteRecursively() } catch (_: Exception) {}
            }
        }
    }

    private data class DashTimelineEntry(
        val t: Long,
        val d: Long,
        val r: Long,
    )

    private data class DashSegmentTemplate(
        var initialization: String = "",
        var media: String = "",
        var startNumber: Long = 1L,
        var timescale: Long = 1L,
        var duration: Long = 0L,
        var timeline: MutableList<DashTimelineEntry> = mutableListOf(),
    ) {
        fun copyTemplate(): DashSegmentTemplate = DashSegmentTemplate(
            initialization = initialization,
            media = media,
            startNumber = startNumber,
            timescale = timescale,
            duration = duration,
            timeline = timeline.toMutableList(),
        )
    }

    private data class DashSegmentRef(
        val url: String,
        val rangeStart: Long = -1L,
        val rangeEnd: Long = -1L,
    )

    private data class DashSegmentList(
        var initUrl: String = "",
        var initRangeStart: Long = -1L,
        var initRangeEnd: Long = -1L,
        var segments: MutableList<DashSegmentRef> = mutableListOf(),
    ) {
        fun copyList(): DashSegmentList = DashSegmentList(
            initUrl = initUrl,
            initRangeStart = initRangeStart,
            initRangeEnd = initRangeEnd,
            segments = segments.toMutableList(),
        )
    }

    private data class DashRepresentation(
        val id: String,
        val isVideo: Boolean,
        val mimeType: String,
        val codecs: String,
        val width: Int,
        val height: Int,
        val bandwidth: Long,
        val baseUrl: String,
        val template: DashSegmentTemplate?,
        val list: DashSegmentList?,
        val hasSingleFileBase: Boolean,
    )

    private data class ParsedDashMpd(
        val durationSeconds: Double,
        val videos: List<DashRepresentation>,
        val audios: List<DashRepresentation>,
    )

    private fun parseIsoDurationSeconds(raw: String?): Double {
        if (raw.isNullOrBlank()) return 0.0
        val match = Regex("P(?:(\\d+)D)?(?:T(?:(\\d+)H)?(?:(\\d+)M)?(?:([0-9.]+)S)?)?")
            .find(raw.trim().uppercase()) ?: return 0.0
        val days = match.groupValues[1].toDoubleOrNull() ?: 0.0
        val hours = match.groupValues[2].toDoubleOrNull() ?: 0.0
        val mins = match.groupValues[3].toDoubleOrNull() ?: 0.0
        val secs = match.groupValues[4].toDoubleOrNull() ?: 0.0
        return days * 86400.0 + hours * 3600.0 + mins * 60.0 + secs
    }

    private fun parseByteRangePair(raw: String?): Pair<Long, Long> {
        if (raw.isNullOrBlank()) return -1L to -1L
        val parts = raw.trim().split("-")
        if (parts.size != 2) return -1L to -1L
        val s = parts[0].trim().toLongOrNull() ?: return -1L to -1L
        val e = parts[1].trim().toLongOrNull() ?: return -1L to -1L
        return if (s >= 0L && e >= s) s to e else -1L to -1L
    }

    private fun resolveDashUrl(baseUrl: String, ref: String): String {
        val clean = ref.trim()
        if (clean.isEmpty()) return baseUrl
        return if (clean.startsWith("http://") || clean.startsWith("https://")) {
            clean
        } else {
            resolvePlaylistUri(baseUrl, clean)
        }
    }

    private fun expandDashTemplate(
        templateStr: String,
        repId: String,
        bandwidth: Long,
        number: Long,
        time: Long,
    ): String {
        var out = templateStr
            .replace("\$\$", "__DOLLAR_ESC__")
            .replace("\$RepresentationID\$", repId)
            .replace("\$Bandwidth\$", bandwidth.toString())
            .replace("\$Time\$", time.toString())
        val numFmtRegex = Regex("\\\$Number%0?(\\d+)d\\\$")
        out = numFmtRegex.replace(out) { m ->
            val width = m.groupValues[1].toIntOrNull() ?: 1
            number.toString().padStart(width, '0')
        }
        out = out.replace("\$Number\$", number.toString())
        return out.replace("__DOLLAR_ESC__", "\$")
    }

    private fun parseDashMpd(mpdUrl: String, xmlText: String): ParsedDashMpd {
        val parser = Xml.newPullParser()
        parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
        parser.setInput(StringReader(xmlText))

        var mpdBaseUrl = mpdUrl
        var periodBaseUrl = ""
        var adaptBaseUrl = ""
        var repBaseUrl = ""

        var periodDurationSec = 0.0
        var mpdDurationSec = 0.0

        var inPeriod = false
        var periodDone = false
        var inAdapt = false
        var inRep = false
        var inBaseUrl = false
        var inTimeline = false
        var baseUrlTarget = 0 // 0=mpd, 1=period, 2=adapt, 3=rep

        var adaptContentType = ""
        var adaptMimeType = ""
        var adaptCodecs = ""
        var adaptWidth = 0
        var adaptHeight = 0

        var repId = ""
        var repMimeType = ""
        var repCodecs = ""
        var repWidth = 0
        var repHeight = 0
        var repBandwidth = 0L

        var periodTemplate: DashSegmentTemplate? = null
        var adaptTemplate: DashSegmentTemplate? = null
        var repTemplate: DashSegmentTemplate? = null

        var periodList: DashSegmentList? = null
        var adaptList: DashSegmentList? = null
        var repList: DashSegmentList? = null

        val videos = mutableListOf<DashRepresentation>()
        val audios = mutableListOf<DashRepresentation>()

        fun activeTemplate(): DashSegmentTemplate? = when {
            inRep -> repTemplate
            inAdapt -> adaptTemplate
            inPeriod -> periodTemplate
            else -> null
        }

        fun activeList(): DashSegmentList? = when {
            inRep -> repList
            inAdapt -> adaptList
            inPeriod -> periodList
            else -> null
        }

        fun activeBaseUrl(): String {
            var cur = mpdBaseUrl
            if (periodBaseUrl.isNotEmpty()) cur = resolveDashUrl(cur, periodBaseUrl)
            if (adaptBaseUrl.isNotEmpty()) cur = resolveDashUrl(cur, adaptBaseUrl)
            if (repBaseUrl.isNotEmpty()) cur = resolveDashUrl(cur, repBaseUrl)
            return cur
        }

        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> {
                    val tag = parser.name.substringAfter(':')
                    when (tag) {
                        "MPD" -> {
                            mpdDurationSec = parseIsoDurationSeconds(
                                parser.getAttributeValue(null, "mediaPresentationDuration")
                            )
                        }
                        "Period" -> {
                            if (!periodDone) {
                                inPeriod = true
                                periodBaseUrl = ""
                                periodTemplate = null
                                periodList = null
                                periodDurationSec = parseIsoDurationSeconds(
                                    parser.getAttributeValue(null, "duration")
                                )
                            }
                        }
                        "AdaptationSet" -> if (inPeriod && !periodDone) {
                            inAdapt = true
                            adaptBaseUrl = ""
                            adaptContentType = parser.getAttributeValue(null, "contentType").orEmpty().lowercase()
                            adaptMimeType = parser.getAttributeValue(null, "mimeType").orEmpty().lowercase()
                            adaptCodecs = parser.getAttributeValue(null, "codecs").orEmpty().lowercase()
                            adaptWidth = parser.getAttributeValue(null, "width")?.toIntOrNull() ?: 0
                            adaptHeight = parser.getAttributeValue(null, "height")?.toIntOrNull() ?: 0
                            adaptTemplate = periodTemplate?.copyTemplate()
                            adaptList = periodList?.copyList()
                        }
                        "Representation" -> if (inAdapt && !periodDone) {
                            inRep = true
                            repBaseUrl = ""
                            repId = parser.getAttributeValue(null, "id").orEmpty()
                            repMimeType = parser.getAttributeValue(null, "mimeType").orEmpty().lowercase()
                            repCodecs = parser.getAttributeValue(null, "codecs").orEmpty().lowercase()
                            repWidth = parser.getAttributeValue(null, "width")?.toIntOrNull() ?: adaptWidth
                            repHeight = parser.getAttributeValue(null, "height")?.toIntOrNull() ?: adaptHeight
                            repBandwidth = parser.getAttributeValue(null, "bandwidth")?.toLongOrNull() ?: 0L
                            repTemplate = adaptTemplate?.copyTemplate()
                            repList = adaptList?.copyList()
                        }
                        "BaseURL" -> if (!periodDone) {
                            inBaseUrl = true
                            baseUrlTarget = when {
                                inRep -> 3
                                inAdapt -> 2
                                inPeriod -> 1
                                else -> 0
                            }
                        }
                        "SegmentTemplate" -> if (!periodDone) {
                            val tpl = (activeTemplate() ?: DashSegmentTemplate()).copyTemplate()
                            parser.getAttributeValue(null, "initialization")?.let { tpl.initialization = it }
                            parser.getAttributeValue(null, "media")?.let { tpl.media = it }
                            parser.getAttributeValue(null, "startNumber")?.toLongOrNull()?.let { tpl.startNumber = it }
                            parser.getAttributeValue(null, "timescale")?.toLongOrNull()?.takeIf { it > 0L }?.let { tpl.timescale = it }
                            parser.getAttributeValue(null, "duration")?.toLongOrNull()?.let { tpl.duration = it }
                            when {
                                inRep -> repTemplate = tpl
                                inAdapt -> adaptTemplate = tpl
                                inPeriod -> periodTemplate = tpl
                            }
                        }
                        "SegmentTimeline" -> if (!periodDone) {
                            inTimeline = true
                            activeTemplate()?.timeline?.clear()
                        }
                        "S" -> if (inTimeline && !periodDone) {
                            val tpl = activeTemplate()
                            if (tpl != null) {
                                val t = parser.getAttributeValue(null, "t")?.toLongOrNull() ?: -1L
                                val d = parser.getAttributeValue(null, "d")?.toLongOrNull() ?: 0L
                                val r = parser.getAttributeValue(null, "r")?.toLongOrNull() ?: 0L
                                if (d > 0L) {
                                    tpl.timeline.add(DashTimelineEntry(t, d, r))
                                }
                            }
                        }
                        "SegmentList" -> if (!periodDone) {
                            val lst = (activeList() ?: DashSegmentList()).copyList()
                            when {
                                inRep -> repList = lst
                                inAdapt -> adaptList = lst
                                inPeriod -> periodList = lst
                            }
                        }
                        "Initialization" -> if (!periodDone) {
                            val lst = activeList()
                            val src = parser.getAttributeValue(null, "sourceURL").orEmpty()
                            val (rs, re) = parseByteRangePair(parser.getAttributeValue(null, "range"))
                            if (lst != null) {
                                if (src.isNotEmpty()) lst.initUrl = resolveDashUrl(activeBaseUrl(), src)
                                lst.initRangeStart = rs
                                lst.initRangeEnd = re
                            }
                        }
                        "SegmentURL" -> if (!periodDone) {
                            val lst = activeList()
                            if (lst != null) {
                                val media = parser.getAttributeValue(null, "media").orEmpty()
                                val (rs, re) = parseByteRangePair(parser.getAttributeValue(null, "mediaRange"))
                                val segUrl = if (media.isNotEmpty()) {
                                    resolveDashUrl(activeBaseUrl(), media)
                                } else {
                                    activeBaseUrl()
                                }
                                lst.segments.add(DashSegmentRef(segUrl, rs, re))
                            }
                        }
                    }
                }
                XmlPullParser.TEXT -> {
                    if (inBaseUrl && !periodDone) {
                        val txt = parser.text?.trim().orEmpty()
                        if (txt.isNotEmpty()) {
                            when (baseUrlTarget) {
                                0 -> mpdBaseUrl = resolveDashUrl(mpdUrl, txt)
                                1 -> periodBaseUrl = txt
                                2 -> adaptBaseUrl = txt
                                3 -> repBaseUrl = txt
                            }
                        }
                    }
                }
                XmlPullParser.END_TAG -> {
                    val tag = parser.name.substringAfter(':')
                    when (tag) {
                        "BaseURL" -> inBaseUrl = false
                        "SegmentTimeline" -> inTimeline = false
                        "Representation" -> if (inRep) {
                            val effectiveMime = repMimeType.ifEmpty { adaptMimeType }
                            val effectiveCodecs = repCodecs.ifEmpty { adaptCodecs }
                            val isVideo = adaptContentType == "video" ||
                                effectiveMime.startsWith("video/") ||
                                (adaptContentType.isEmpty() && effectiveMime.isEmpty() && (repWidth > 0 || repHeight > 0))
                            val isAudio = !isVideo && (
                                adaptContentType == "audio" ||
                                    effectiveMime.startsWith("audio/") ||
                                    effectiveCodecs.contains("mp4a") ||
                                    effectiveCodecs.contains("opus") ||
                                    effectiveCodecs.contains("aac")
                                )
                            val base = activeBaseUrl()
                            val curTpl = repTemplate
                            val curLst = repList
                            val hasSegTemplate = curTpl != null && curTpl.media.isNotEmpty()
                            val hasSegList = curLst != null && curLst.segments.isNotEmpty()
                            val hasSingleFile = !hasSegTemplate && !hasSegList && base.startsWith("http")
                            if (hasSegTemplate || hasSegList || hasSingleFile) {
                                val rep = DashRepresentation(
                                    id = repId,
                                    isVideo = isVideo,
                                    mimeType = effectiveMime,
                                    codecs = effectiveCodecs,
                                    width = repWidth,
                                    height = repHeight,
                                    bandwidth = repBandwidth,
                                    baseUrl = base,
                                    template = if (hasSegTemplate) curTpl?.copyTemplate() else null,
                                    list = if (hasSegList) curLst?.copyList() else null,
                                    hasSingleFileBase = hasSingleFile,
                                )
                                if (isVideo) videos.add(rep)
                                else if (isAudio) audios.add(rep)
                            }
                            inRep = false
                            repBaseUrl = ""
                            repTemplate = null
                            repList = null
                        }
                        "AdaptationSet" -> if (inAdapt) {
                            inAdapt = false
                            adaptBaseUrl = ""
                            adaptTemplate = null
                            adaptList = null
                        }
                        "Period" -> if (inPeriod) {
                            inPeriod = false
                            periodDone = true
                        }
                    }
                }
            }
            event = parser.next()
        }

        val totalDur = if (periodDurationSec > 0.0) periodDurationSec else mpdDurationSec
        return ParsedDashMpd(totalDur, videos, audios)
    }

    private fun buildDashSegmentPlan(
        rep: DashRepresentation,
        durationSeconds: Double,
    ): Pair<DashSegmentRef?, List<DashSegmentRef>> {
        val tpl = rep.template
        if (tpl != null && tpl.media.isNotEmpty()) {
            val initRef = if (tpl.initialization.isNotEmpty()) {
                val initExpanded = expandDashTemplate(
                    tpl.initialization, rep.id, rep.bandwidth, tpl.startNumber, 0L
                )
                DashSegmentRef(resolveDashUrl(rep.baseUrl, initExpanded))
            } else {
                null
            }
            val segs = mutableListOf<DashSegmentRef>()
            if (tpl.timeline.isNotEmpty()) {
                var num = tpl.startNumber
                var curTime = 0L
                var count = 0
                for (entry in tpl.timeline) {
                    if (entry.t >= 0L) curTime = entry.t
                    val repeats = when {
                        entry.r >= 0L -> entry.r + 1L
                        durationSeconds > 0.0 && entry.d > 0L -> {
                            val totalTicks = (durationSeconds * tpl.timescale).toLong()
                            val remaining = (totalTicks - curTime).coerceAtLeast(0L)
                            ((remaining + entry.d - 1L) / entry.d).coerceAtLeast(1L)
                        }
                        else -> 1L
                    }
                    for (ri in 0 until repeats) {
                        if (count >= 20000) break
                        val mediaExpanded = expandDashTemplate(
                            tpl.media, rep.id, rep.bandwidth, num, curTime
                        )
                        segs.add(DashSegmentRef(resolveDashUrl(rep.baseUrl, mediaExpanded)))
                        curTime += entry.d
                        num++
                        count++
                    }
                    if (count >= 20000) break
                }
            } else if (tpl.duration > 0L && durationSeconds > 0.0) {
                val totalSegs = ceil((durationSeconds * tpl.timescale) / tpl.duration.toDouble())
                    .toInt()
                    .coerceIn(1, 20000)
                for (i in 0 until totalSegs) {
                    val num = tpl.startNumber + i
                    val time = i.toLong() * tpl.duration
                    val mediaExpanded = expandDashTemplate(
                        tpl.media, rep.id, rep.bandwidth, num, time
                    )
                    segs.add(DashSegmentRef(resolveDashUrl(rep.baseUrl, mediaExpanded)))
                }
            }
            return initRef to segs
        }

        val lst = rep.list
        if (lst != null && lst.segments.isNotEmpty()) {
            val initRef = if (lst.initUrl.isNotEmpty()) {
                DashSegmentRef(lst.initUrl, lst.initRangeStart, lst.initRangeEnd)
            } else {
                null
            }
            return initRef to lst.segments
        }

        return null to emptyList()
    }

    private fun parseContentRangeTotal(contentRange: String?): Long {
        if (contentRange.isNullOrBlank()) return -1L
        val slash = contentRange.lastIndexOf('/')
        if (slash < 0 || slash >= contentRange.length - 1) return -1L
        val raw = contentRange.substring(slash + 1).trim()
        return if (raw == "*") -1L else raw.toLongOrNull() ?: -1L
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

    /**
     * Multi-connection dynamic work-stealing HTTP Range downloader (up to 16 concurrent workers)
     * with small 1-4 MB chunks (eliminates 60-80% tail slowdown) and persistent .parts sidecar
     * state (true pause/resume & fail/retry without ever restarting from 0%).
     */
    private fun tryParallelRangeDownload(
        taskId: String,
        startUrl: String,
        baseHeaders: Map<String, String>,
        extraHeaders: Map<String, String>,
        targetFile: File,
        onProgress: (Long, Long) -> Unit,
    ): Long? {
        val metaFile = File("${targetFile.absolutePath}.parts")
        // If an older linear partial file exists without .parts state, let single-stream resume handle it
        if (!metaFile.exists() && targetFile.exists() && targetFile.length() > 0L) {
            return null
        }

        var resolvedUrl = startUrl
        var totalLen = -1L
        var useMinimal = false
        var useUa: String? = null
        var probeOk = false

        for (pAttempt in 1..2) {
            if (pausedOrRemovedIds.contains(taskId)) return readParallelCompletedBytes(metaFile) ?: 0L
            var probeConn: HttpURLConnection? = null
            try {
                val (finalUrl, opened) = openConnectionFollowingRedirects(
                    startUrl = startUrl,
                    baseHeaders = baseHeaders,
                    extraHeaders = extraHeaders,
                    rangeHeader = "bytes=0-0",
                    connectTimeoutMs = 12000,
                    readTimeoutMs = 15000,
                    forceMinimalHeaders = useMinimal,
                    overrideUserAgent = useUa,
                )
                probeConn = opened
                registerConn(taskId, opened)
                val code = opened.responseCode
                if (code == 403 || code == 428 || code == 429) {
                    if (!useMinimal) useMinimal = true else useUa = "ktor-client"
                    continue
                }
                val ct = (opened.contentType ?: "").lowercase()
                if (ct.contains("dash+xml") || ct.contains("mpegurl") || ct.contains("m3u") || ct.contains("text/html")) {
                    return null
                }
                if (code == HttpURLConnection.HTTP_PARTIAL) {
                    totalLen = parseContentRangeTotal(opened.getHeaderField("Content-Range"))
                    if (totalLen >= 1L * 1024 * 1024) {
                        resolvedUrl = finalUrl
                        probeOk = true
                    }
                }
                break
            } catch (_: Exception) {
                return null
            } finally {
                unregisterConn(taskId, probeConn)
                try { probeConn?.disconnect() } catch (_: Exception) {}
            }
        }

        if (!probeOk || totalLen < 1L * 1024 * 1024) return null

        val parent = targetFile.parentFile
        if (parent != null && !parent.exists()) parent.mkdirs()

        // Load existing .parts state for exact resume, or initialize fresh chunk map
        var partSize = computeParallelPartSize(totalLen)
        var partCount = ((totalLen + partSize - 1L) / partSize).toInt()
        var done = BooleanArray(partCount)
        var resumed = false

        if (metaFile.exists() && targetFile.exists() && targetFile.length() == totalLen) {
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
        var raf: RandomAccessFile? = null
        try {
            if (!resumed) {
                if (targetFile.exists()) targetFile.delete()
                raf = RandomAccessFile(targetFile, "rw")
                raf.setLength(totalLen)
                writeParallelMeta(metaFile, totalLen, partSize, done)
            } else {
                raf = RandomAccessFile(targetFile, "rw")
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
                val conns = ConcurrentHashMap.newKeySet<HttpURLConnection>()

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
                    conns.forEach { c ->
                        try { c.disconnect() } catch (_: Exception) {}
                    }
                    conns.clear()
                }
            }

            val inFlight = ConcurrentHashMap<Int, InFlightPart>()
            val workerCount = minOf(16, maxOf(pendingQueue.size, 3))
            val anyFailed = AtomicBoolean(false)
            val futures = (0 until workerCount).map {
                segmentExecutor.submit(Callable {
                    var minHdr = useMinimal
                    var uaHdr = useUa
                    val buf = ByteArray(256 * 1024)
                    while (!pausedOrRemovedIds.contains(taskId)) {
                        var isHedge = false
                        var part: InFlightPart? = null
                        val queuedIdx = pendingQueue.poll()
                        if (queuedIdx != null) {
                            val s = queuedIdx.toLong() * partSize
                            val e = minOf(totalLen - 1L, s + partSize - 1L)
                            part = InFlightPart(queuedIdx, s, e, e - s + 1L)
                            inFlight[queuedIdx] = part
                        } else {
                            // Tail work-stealing hedge: idle workers race the slowest remaining chunks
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
                                try { Thread.sleep(70L) } catch (_: InterruptedException) {}
                                continue
                            }
                        }

                        val active = part
                        val start = active.start
                        val end = active.end
                        // Hedges start strictly at primary's contiguous flushed offset so zero gaps are ever possible
                        var pos = if (isHedge) active.primaryPos.get().coerceIn(start, end) else start
                        var partOk = false
                        val maxAttempts = if (isHedge) 1 else 4
                        for (attempt in 1..maxAttempts) {
                            if (pausedOrRemovedIds.contains(taskId) || active.completed.get()) break
                            if (pos > end) {
                                partOk = true
                                break
                            }
                            var conn: HttpURLConnection? = null
                            try {
                                val (_, opened) = openConnectionFollowingRedirects(
                                    startUrl = resolvedUrl,
                                    baseHeaders = baseHeaders,
                                    extraHeaders = extraHeaders,
                                    rangeHeader = "bytes=$pos-$end",
                                    connectTimeoutMs = 10000,
                                    readTimeoutMs = 12000,
                                    forceMinimalHeaders = minHdr,
                                    overrideUserAgent = uaHdr,
                                )
                                conn = opened
                                if (active.completed.get() || pausedOrRemovedIds.contains(taskId)) {
                                    try { opened.disconnect() } catch (_: Exception) {}
                                    break
                                }
                                active.conns.add(opened)
                                registerConn(taskId, opened)
                                val code = opened.responseCode
                                if (code == 403 || code == 428 || code == 429) {
                                    if (!minHdr) minHdr = true else uaHdr = "ktor-client"
                                    throw IllegalStateException("HTTP $code")
                                }
                                if (code != HttpURLConnection.HTTP_PARTIAL && !(code == HttpURLConnection.HTTP_OK && pos == 0L && end == totalLen - 1L)) {
                                    throw IllegalStateException("Range HTTP $code")
                                }
                                BufferedInputStream(opened.inputStream, 256 * 1024).use { inp ->
                                    while (!pausedOrRemovedIds.contains(taskId) && !active.completed.get() && pos <= end) {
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
                                        if (now - prev >= 180L && lastEmitMs.compareAndSet(prev, now)) {
                                            onProgress(got.coerceAtMost(totalLen), totalLen)
                                        }
                                    }
                                }
                                if (pos > end) {
                                    partOk = true
                                    break
                                }
                            } catch (_: Exception) {
                                if (!isHedge && attempt < maxAttempts && !active.completed.get() && !pausedOrRemovedIds.contains(taskId)) {
                                    try { Thread.sleep(200L * attempt) } catch (_: InterruptedException) {}
                                }
                            } finally {
                                if (conn != null) active.conns.remove(conn)
                                unregisterConn(taskId, conn)
                                try { conn?.disconnect() } catch (_: Exception) {}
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
                                if (now - prev >= 180L && lastEmitMs.compareAndSet(prev, now)) {
                                    onProgress(got.coerceAtMost(totalLen), totalLen)
                                }
                            }
                        } else if (!active.completed.get()) {
                            val left = active.activeWorkers.decrementAndGet()
                            if (pausedOrRemovedIds.contains(taskId)) break
                            if (left <= 0 && !active.completed.get()) {
                                inFlight.remove(active.idx)
                                anyFailed.set(true)
                                break
                            }
                        }
                    }
                    true
                })
            }

            for (f in futures) {
                try { f.get() } catch (_: Exception) { anyFailed.set(true) }
            }

            val allDone = done.all { it }
            if (pausedOrRemovedIds.contains(taskId)) {
                return readParallelCompletedBytes(metaFile) ?: downloaded.get()
            }
            if (anyFailed.get() || !allDone) {
                // Keep targetFile and .parts intact so Resume / Retry picks up from exact %!
                return null
            }
            try { metaFile.delete() } catch (_: Exception) {}
            onProgress(totalLen, totalLen)
            return totalLen
        } catch (_: Exception) {
            // Keep partial state on disk if .parts already has progress
            return null
        } finally {
            try { raf?.close() } catch (_: Exception) {}
        }
    }

    private fun streamRemoteFileToDisk(
        taskId: String,
        url: String,
        headers: Map<String, String>,
        outFile: File,
        onBytes: (Long, Long) -> Unit,
    ): Long {
        val partsMeta = File("${outFile.absolutePath}.parts")
        if (outFile.exists() && outFile.length() > 0L && !partsMeta.exists() && File("${outFile.absolutePath}.done").exists()) {
            val len = outFile.length()
            onBytes(len, len)
            return len
        }
        val fastBytes = tryParallelRangeDownload(
            taskId = taskId,
            startUrl = url,
            baseHeaders = headers,
            extraHeaders = emptyMap(),
            targetFile = outFile,
            onProgress = onBytes,
        )
        if (fastBytes != null && fastBytes > 0L) {
            if (!pausedOrRemovedIds.contains(taskId)) {
                try { File("${outFile.absolutePath}.done").writeText("ok") } catch (_: Exception) {}
            }
            return fastBytes
        }
        if (pausedOrRemovedIds.contains(taskId)) return readParallelCompletedBytes(partsMeta) ?: 0L
        if (partsMeta.exists()) {
            throw IllegalStateException("Download interrupted — tap Resume to continue")
        }

        var existingBytes = if (outFile.exists()) outFile.length() else 0L
        var expectedTotalLen = 0L
        var received = existingBytes
        var forceMinimal = false
        var overrideUa: String? = null
        var disableRange = false

        for (attempt in 1..5) {
            if (pausedOrRemovedIds.contains(taskId)) return received
            val rangeHeader = if (!disableRange && existingBytes > 0L) "bytes=$existingBytes-" else null
            var conn: HttpURLConnection? = null
            var streamError: Exception? = null
            try {
                val (_, opened) = openConnectionFollowingRedirects(
                    startUrl = url,
                    baseHeaders = headers,
                    rangeHeader = rangeHeader,
                    connectTimeoutMs = 15000,
                    readTimeoutMs = 25000,
                    forceMinimalHeaders = forceMinimal,
                    overrideUserAgent = overrideUa,
                )
                conn = opened
                registerConn(taskId, opened)
                val code = opened.responseCode
                if ((code == 416 || code == 400) && existingBytes > 0L) {
                    if (code == 416 && expectedTotalLen > 0L && existingBytes >= expectedTotalLen) {
                        return existingBytes
                    }
                    try { outFile.delete() } catch (_: Exception) {}
                    existingBytes = 0L
                    received = 0L
                    disableRange = true
                    throw IllegalStateException("HTTP $code range reset")
                }
                if (code == 403 || code == 428 || code == 429) {
                    if (!forceMinimal) forceMinimal = true
                    else if (overrideUa == null) overrideUa = "ktor-client"
                    throw IllegalStateException("HTTP $code")
                }
                if (code !in 200..399) {
                    throw IllegalStateException("HTTP $code")
                }
                val useAppend = existingBytes > 0L && code == HttpURLConnection.HTTP_PARTIAL
                if (!useAppend) {
                    existingBytes = 0L
                    received = 0L
                }
                val contentLen = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                    opened.contentLengthLong
                } else {
                    opened.contentLength.toLong()
                }
                val totalLen = when {
                    code == HttpURLConnection.HTTP_PARTIAL && contentLen > 0L -> existingBytes + contentLen
                    contentLen > 0L -> contentLen
                    else -> expectedTotalLen
                }
                if (totalLen > 0L) expectedTotalLen = totalLen
                val buf = ByteArray(256 * 1024)
                var lastEmit = 0L
                BufferedInputStream(opened.inputStream, 256 * 1024).use { inp ->
                    BufferedOutputStream(FileOutputStream(outFile, useAppend), 256 * 1024).use { out ->
                        while (!pausedOrRemovedIds.contains(taskId)) {
                            val n = inp.read(buf)
                            if (n == -1) break
                            out.write(buf, 0, n)
                            received += n
                            val now = System.currentTimeMillis()
                            if (now - lastEmit >= 220L) {
                                lastEmit = now
                                onBytes(received, expectedTotalLen)
                            }
                        }
                        out.flush()
                    }
                }
                onBytes(received, expectedTotalLen)
            } catch (e: Exception) {
                streamError = e
            } finally {
                unregisterConn(taskId, conn)
                try { conn?.disconnect() } catch (_: Exception) {}
            }
            if (pausedOrRemovedIds.contains(taskId)) return received
            val isDone = expectedTotalLen <= 0L || received >= expectedTotalLen
            if (streamError == null && isDone && received > 0L) return received
            existingBytes = if (outFile.exists()) outFile.length() else received
            received = existingBytes
            if (attempt < 5) {
                try { Thread.sleep(350L) } catch (_: InterruptedException) {}
            } else {
                throw (streamError ?: IllegalStateException("Incomplete DASH stream"))
            }
        }
        return if (outFile.exists()) outFile.length() else received
    }

    private fun downloadDashRepToFile(
        task: NativeDownloadTask,
        rep: DashRepresentation,
        durationSeconds: Double,
        headers: Map<String, String>,
        outFile: File,
        onProgress: (Double, Long, Long) -> Unit,
    ): Long {
        if (rep.hasSingleFileBase) {
            return streamRemoteFileToDisk(
                taskId = task.id,
                url = rep.baseUrl,
                headers = headers,
                outFile = outFile,
                onBytes = { got, total ->
                    val frac = if (total > 0L) (got.toDouble() / total.toDouble()).coerceIn(0.0, 1.0) else 0.35
                    onProgress(frac, got, total)
                },
            )
        }
        val doneMarker = File("${outFile.absolutePath}.done")
        if (outFile.exists() && outFile.length() > 0L && doneMarker.exists()) {
            val len = outFile.length()
            onProgress(1.0, len, len)
            return len
        }
        val (initRef, segs) = buildDashSegmentPlan(rep, durationSeconds)
        if (segs.isEmpty()) {
            throw IllegalStateException("No DASH segments found")
        }
        val segDir = File(outFile.parentFile, "${outFile.nameWithoutExtension}_segs")
        if (!segDir.exists()) segDir.mkdirs()

        val downloadedBytes = AtomicLong(0L)
        val completedCount = AtomicInteger(0)
        val lastEmitMs = AtomicLong(0L)
        val firstError = java.util.concurrent.atomic.AtomicReference<Exception?>(null)
        val pendingQueue = ConcurrentLinkedQueue<Int>()

        val initFile = File(segDir, "init.bin")
        if (initRef != null && (!initFile.exists() || initFile.length() == 0L)) {
            val initBytes = fetchBytesWithRetry(
                taskId = task.id,
                uriStr = initRef.url,
                headers = headers,
                rangeStart = initRef.rangeStart,
                rangeEnd = initRef.rangeEnd,
            )
            initFile.writeBytes(initBytes)
        }
        if (initFile.exists()) downloadedBytes.addAndGet(initFile.length())

        for (idx in segs.indices) {
            val f = File(segDir, "d_%05d.bin".format(idx))
            if (f.exists() && f.length() > 0L) {
                downloadedBytes.addAndGet(f.length())
                completedCount.incrementAndGet()
            } else {
                pendingQueue.add(idx)
            }
        }
        val initDone = completedCount.get()
        if (initDone > 0) {
            val frac = initDone.toDouble() / segs.size.toDouble()
            val cur = downloadedBytes.get()
            val estTotal = if (frac > 0.0) (cur / frac).toLong() else 0L
            onProgress(frac.coerceIn(0.0, 1.0), cur, estTotal)
        }

        // Continuous sliding window + tail speculative hedge racing (keeps speed flat through 80-100%)
        val inFlight = ConcurrentHashMap<Int, LongArray>() // idx -> [startedAtMs, lastHedgeAtMs, hedgeCount, activeWorkers]
        val completedFlags = Array(segs.size) { i ->
            val f = File(segDir, "d_%05d.bin".format(i))
            AtomicBoolean(f.exists() && f.length() > 0L)
        }
        val workerCount = minOf(16, maxOf(pendingQueue.size, if (pendingQueue.isNotEmpty()) 2 else 0))
        if (workerCount > 0) {
            val futures = (0 until workerCount).map {
                segmentExecutor.submit(Callable {
                    while (!pausedOrRemovedIds.contains(task.id) && firstError.get() == null) {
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
                                try { Thread.sleep(80L) } catch (_: InterruptedException) {}
                                continue
                            }
                        }

                        val seg = segs[activeIdx]
                        val dest = File(segDir, "d_%05d.bin".format(activeIdx))
                        if (completedFlags[activeIdx].get() || (dest.exists() && dest.length() > 0L)) {
                            if (completedFlags[activeIdx].compareAndSet(false, true)) {
                                downloadedBytes.addAndGet(dest.length())
                                completedCount.incrementAndGet()
                            }
                            inFlight.remove(activeIdx)
                            continue
                        }
                        var segErr: Exception? = null
                        try {
                            val data = fetchBytesWithRetry(
                                taskId = task.id,
                                uriStr = seg.url,
                                headers = headers,
                                rangeStart = seg.rangeStart,
                                rangeEnd = seg.rangeEnd,
                            )
                            if (pausedOrRemovedIds.contains(task.id)) break
                            if (completedFlags[activeIdx].compareAndSet(false, true)) {
                                inFlight.remove(activeIdx)
                                val tmp = File(segDir, "d_%05d_h$hedgeTag.tmp".format(activeIdx))
                                tmp.writeBytes(data)
                                if (!tmp.renameTo(dest)) {
                                    dest.writeBytes(data)
                                    tmp.delete()
                                }
                                val got = downloadedBytes.addAndGet(data.size.toLong())
                                val done = completedCount.incrementAndGet()
                                val now = System.currentTimeMillis()
                                val prev = lastEmitMs.get()
                                if (done >= segs.size || (now - prev >= 200L && lastEmitMs.compareAndSet(prev, now))) {
                                    val frac = done.toDouble() / segs.size.toDouble()
                                    val estTotal = if (frac > 0.0) (got / frac).toLong() else 0L
                                    onProgress(frac.coerceIn(0.0, 1.0), got, estTotal)
                                }
                            }
                        } catch (e: Exception) {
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
                                    if (!pausedOrRemovedIds.contains(task.id) && segErr != null) {
                                        firstError.compareAndSet(null, segErr)
                                    }
                                }
                            }
                        }
                        if (segErr != null && firstError.get() != null) break
                    }
                    true
                })
            }
            for (f in futures) {
                try { f.get() } catch (_: Exception) {}
            }
        }
        if (pausedOrRemovedIds.contains(task.id)) return downloadedBytes.get()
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
                if (pausedOrRemovedIds.contains(task.id)) break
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
        if (!pausedOrRemovedIds.contains(task.id) && finalLen > 0L) {
            try { doneMarker.writeText("ok") } catch (_: Exception) {}
        }
        return finalLen
    }

    private fun downloadDashAsMp4(
        task: NativeDownloadTask,
        mpdUrl: String,
        targetFile: File,
        extraHeaders: Map<String, String> = emptyMap(),
        baseBytes: Long = 0L,
        completedEpIndex: Int = 0,
        totalEpisodesCount: Int = 1,
        onFraction: (Double) -> Unit,
    ): Long {
        val headers = sanitizeHeadersForUrl(mpdUrl, effectiveHeaders(task), extraHeaders)
        val xmlText = fetchText(task.id, mpdUrl, headers)
        if (!xmlText.contains("<MPD", ignoreCase = true)) {
            throw IllegalStateException("Invalid DASH manifest")
        }
        val parsed = parseDashMpd(mpdUrl, xmlText)
        if (parsed.videos.isEmpty()) {
            throw IllegalStateException("No DASH video track found")
        }

        val lowerRes = task.resolution.trim().lowercase()
        val preferHighest = lowerRes.isEmpty() || lowerRes == "auto" || lowerRes == "best" || lowerRes == "highest"
        val targetRes = Regex("\\d+").find(task.resolution)?.value?.toIntOrNull() ?: 1080

        fun shortSideOf(r: DashRepresentation): Int = when {
            r.width > 0 && r.height > 0 -> normalizeHlsResolution(r.width, r.height)
            r.height > 0 -> r.height
            r.width > 0 -> r.width
            else -> 0
        }

        fun videoCodecRank(codecs: String): Int {
            val c = codecs.lowercase()
            return when {
                c.contains("avc") || c.contains("264") -> 0
                c.contains("hev") || c.contains("hvc") || c.contains("265") -> 1
                else -> 2
            }
        }

        val cappedVideos = parsed.videos.filter {
            val s = shortSideOf(it)
            s == 0 || s <= 1080
        }.ifEmpty { parsed.videos }

        val selectedVideo = cappedVideos.sortedWith(
            compareBy<DashRepresentation>(
                { r ->
                    val s = shortSideOf(r)
                    if (preferHighest) -s else kotlin.math.abs(s - targetRes)
                },
                { r -> videoCodecRank(r.codecs) },
                { r -> -r.bandwidth },
            )
        ).first()

        val selectedAudio = parsed.audios.sortedWith(
            compareBy<DashRepresentation>(
                { r ->
                    val c = r.codecs.lowercase()
                    val m = r.mimeType.lowercase()
                    when {
                        c.contains("mp4a") || c.contains("aac") || m.contains("mp4") -> 0
                        else -> 1
                    }
                },
                { r -> -r.bandwidth },
            )
        ).firstOrNull()

        val stableKey = task.id.hashCode().toUInt().toString(16)
        val tempDir = File(targetFile.parentFile, "${task.id}_${targetFile.nameWithoutExtension}_${stableKey}_dash_tmp")
        if (!tempDir.exists()) tempDir.mkdirs()

        var succeeded = false
        try {
            val videoFile = File(tempDir, "video.bin")
            val totalBw = selectedVideo.bandwidth + (selectedAudio?.bandwidth ?: 0L)
            val videoSpan = when {
                selectedAudio == null -> 0.94
                totalBw > 0L && selectedVideo.bandwidth > 0L -> (selectedVideo.bandwidth.toDouble() / totalBw.toDouble() * 0.94).coerceIn(0.75, 0.91)
                else -> 0.84
            }
            val audioSpan = (0.94 - videoSpan).coerceAtLeast(0.03)
            var estTotalBytes = 0L
            if (parsed.durationSeconds > 0.0 && totalBw > 0L) {
                estTotalBytes = ((totalBw / 8.0) * parsed.durationSeconds).toLong()
            }

            val videoBytes = downloadDashRepToFile(
                task = task,
                rep = selectedVideo,
                durationSeconds = parsed.durationSeconds,
                headers = headers,
                outFile = videoFile,
                onProgress = { frac, got, est ->
                    val trackEst = if (estTotalBytes > 0L) maxOf(estTotalBytes, got) else est
                    updateTaskByteProgress(
                        task = task,
                        baseBytes = baseBytes,
                        currentReceived = got,
                        currentTotalOrEstimate = trackEst,
                        completedEpIndex = completedEpIndex,
                        totalEpisodesCount = totalEpisodesCount,
                    )
                    onFraction((frac * videoSpan).coerceIn(0.0, 0.94))
                },
            )
            if (pausedOrRemovedIds.contains(task.id)) return videoBytes

            // Free raw video segment files now that video.bin is assembled (prevents flash write slowdown during mux)
            try { File(tempDir, "video_segs").deleteRecursively() } catch (_: Exception) {}

            var audioFile: File? = null
            var totalBytes = videoBytes
            if (selectedAudio != null) {
                val af = File(tempDir, "audio.bin")
                val audioBytes = downloadDashRepToFile(
                    task = task,
                    rep = selectedAudio,
                    durationSeconds = parsed.durationSeconds,
                    headers = headers,
                    outFile = af,
                    onProgress = { frac, got, est ->
                        val trackEst = if (estTotalBytes > 0L) maxOf(estTotalBytes, videoBytes + got) else (videoBytes + est)
                        updateTaskByteProgress(
                            task = task,
                            baseBytes = baseBytes,
                            currentReceived = videoBytes + got,
                            currentTotalOrEstimate = trackEst,
                            completedEpIndex = completedEpIndex,
                            totalEpisodesCount = totalEpisodesCount,
                        )
                        onFraction((videoSpan + frac * audioSpan).coerceIn(0.0, 0.94))
                    },
                )
                if (af.exists() && af.length() > 0L) {
                    audioFile = af
                }
                totalBytes += audioBytes
                try { File(tempDir, "audio_segs").deleteRecursively() } catch (_: Exception) {}
            }
            if (pausedOrRemovedIds.contains(task.id)) return totalBytes

            // Snap downloaded/total bytes before merging so UI shows Finalizing video... cleanly
            updateTaskByteProgress(
                task = task,
                baseBytes = baseBytes,
                currentReceived = totalBytes,
                currentTotalOrEstimate = totalBytes,
                completedEpIndex = completedEpIndex,
                totalEpisodesCount = totalEpisodesCount,
            )
            onFraction(0.95)
            val muxAudioChunks = if (audioFile != null) listOf(audioFile) else emptyList()
            try {
                remuxChunksToMp4(
                    taskId = task.id,
                    videoChunks = listOf(videoFile),
                    audioChunks = muxAudioChunks,
                    targetFile = targetFile,
                    onProgress = { muxFrac ->
                        onFraction((0.95 + muxFrac * 0.049).coerceIn(0.95, 0.999))
                    },
                )
            } catch (muxErr: Exception) {
                if (muxAudioChunks.isNotEmpty()) {
                    // Retry video-only if audio codec is unsupported by Android MediaMuxer (e.g., AC-3/EC-3)
                    remuxChunksToMp4(
                        taskId = task.id,
                        videoChunks = listOf(videoFile),
                        audioChunks = emptyList(),
                        targetFile = targetFile,
                        onProgress = { muxFrac ->
                            onFraction((0.95 + muxFrac * 0.049).coerceIn(0.95, 0.999))
                        },
                    )
                } else {
                    throw muxErr
                }
            }

            val finalSize = if (targetFile.exists() && targetFile.length() > 0L) targetFile.length() else totalBytes
            if (!pausedOrRemovedIds.contains(task.id) && finalSize > 0L) {
                succeeded = true
                updateTaskByteProgress(
                    task = task,
                    baseBytes = baseBytes,
                    currentReceived = finalSize,
                    currentTotalOrEstimate = finalSize,
                    completedEpIndex = completedEpIndex,
                    totalEpisodesCount = totalEpisodesCount,
                )
            }
            return finalSize
        } finally {
            // Only remove tempDir once remuxing finished; keep segments/parts on pause/failure for instant resume!
            if (succeeded) {
                try { tempDir.deleteRecursively() } catch (_: Exception) {}
            }
        }
    }

    private fun onTaskProgressUpdated(forceNotify: Boolean) {
        val now = System.currentTimeMillis()
        if (forceNotify || now - lastNotificationUpdateMs >= 450L) {
            lastNotificationUpdateMs = now
            emitTasksSnapshot()
            notificationManager.notify(NOTIFICATION_PROGRESS_ID, buildProgressNotification())
        }
    }

    private fun onTaskFinished(task: NativeDownloadTask, succeeded: Boolean) {
        emitTasksSnapshot()
        postStatusNotification(task, succeeded)
        refreshForegroundState()
    }

    private fun refreshForegroundState() {
        val hasActive = synchronized(lock) {
            persistedTasks.any { it.status == "downloading" || it.status == "queued" }
        }
        if (hasActive) {
            promoteToForeground(buildProgressNotification())
        } else {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                stopForeground(STOP_FOREGROUND_REMOVE)
            } else {
                @Suppress("DEPRECATION")
                stopForeground(true)
            }
            stopSelf()
        }
    }

    private fun emitTasksSnapshot() {
        val snap = synchronized(lock) {
            persistedTasks.map { it.toMap() }
        }
        mainHandler.post {
            tasksListener?.invoke(snap)
        }
    }

    private fun openDownloadsPendingIntent(reqCode: Int): PendingIntent {
        val openIntent = Intent(this, MainActivity::class.java).apply {
            action = ACTION_OPEN_DOWNLOADS
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        return PendingIntent.getActivity(
            this,
            reqCode,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun promoteToForeground(notification: Notification) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                NOTIFICATION_PROGRESS_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
            )
        } else {
            startForeground(NOTIFICATION_PROGRESS_ID, notification)
        }
    }

    private fun buildProgressNotification(): Notification {
        val active = synchronized(lock) {
            persistedTasks.filter { it.status == "downloading" || it.status == "queued" }
        }
        val first = active.firstOrNull()
        val count = active.size
        val title = when {
            count > 1 -> "Downloading $count items"
            first != null -> "Downloading ${first.title}"
            else -> "MovieBox Downloads"
        }
        val pct = first?.percent ?: 0
        val sub = when {
            first != null && first.isMultiEpisode ->
                "${first.completedEpisodes}/${first.totalEpisodes} episodes • $pct%"
            first != null -> "$pct% • ${first.resolution}"
            else -> "Preparing..."
        }

        val builder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Notification.Builder(this, CHANNEL_PROGRESS_ID)
        } else {
            @Suppress("DEPRECATION")
            Notification.Builder(this)
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            builder.setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_IMMEDIATE)
        }
        return builder
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle(title)
            .setContentText(sub)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setProgress(100, pct, pct <= 0)
            .setContentIntent(openDownloadsPendingIntent(201))
            .build()
    }

    private fun postStatusNotification(task: NativeDownloadTask, succeeded: Boolean) {
        val builder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Notification.Builder(this, CHANNEL_STATUS_ID)
        } else {
            @Suppress("DEPRECATION")
            Notification.Builder(this)
        }
        val notifId = 4300 + (task.id.hashCode() and 0x0FFF)
        val n = builder
            .setSmallIcon(
                if (succeeded) android.R.drawable.stat_sys_download_done
                else android.R.drawable.stat_notify_error
            )
            .setContentTitle(if (succeeded) "Download complete" else "Download failed")
            .setContentText(task.title)
            .setAutoCancel(true)
            .setContentIntent(openDownloadsPendingIntent(notifId))
            .build()
        notificationManager.notify(notifId, n)
    }
}
