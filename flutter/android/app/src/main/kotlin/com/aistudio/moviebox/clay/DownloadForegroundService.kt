package com.aistudio.moviebox.clay

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import javax.crypto.Cipher
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec

data class NativeEpisodeTarget(
    val seasonNumber: Int,
    val episodeNumber: Int,
    var directUrl: String = "",
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("seasonNumber", seasonNumber)
        put("episodeNumber", episodeNumber)
        put("directUrl", directUrl)
    }

    fun toMap(): Map<String, Any?> = mapOf(
        "seasonNumber" to seasonNumber,
        "episodeNumber" to episodeNumber,
        "directUrl" to directUrl,
    )

    companion object {
        fun fromJson(obj: JSONObject): NativeEpisodeTarget = NativeEpisodeTarget(
            seasonNumber = obj.optInt("seasonNumber", 1),
            episodeNumber = obj.optInt("episodeNumber", 1),
            directUrl = obj.optString("directUrl", ""),
        )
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
    private val executor = Executors.newFixedThreadPool(2)
    private val pausedOrRemovedIds = ConcurrentHashMap.newKeySet<String>()
    private val activeConnections = ConcurrentHashMap<String, HttpURLConnection>()
    private lateinit var notificationManager: NotificationManager
    private var lastNotificationUpdateMs: Long = 0L

    override fun onCreate() {
        super.onCreate()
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
                        val incoming = mutableMapOf<String, String>()
                        for (i in 0 until arr.length()) {
                            val o = arr.optJSONObject(i) ?: continue
                            val se = o.optInt("seasonNumber", 1)
                            val ep = o.optInt("episodeNumber", 1)
                            val url = o.optString("directUrl", "")
                            if (url.isNotEmpty()) {
                                incoming["$se:$ep"] = url
                            }
                        }
                        if (incoming.isNotEmpty()) {
                            synchronized(lock) {
                                ensureLoadedLocked(this)
                                val task = persistedTasks.firstOrNull { it.id == taskId }
                                if (task != null) {
                                    task.episodes.forEach { target ->
                                        val u = incoming["${target.seasonNumber}:${target.episodeNumber}"]
                                        if (!u.isNullOrEmpty()) {
                                            target.directUrl = u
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
                    try {
                        activeConnections.remove(taskId)?.disconnect()
                    } catch (_: Exception) {}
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
                    try {
                        activeConnections.remove(taskId)?.disconnect()
                    } catch (_: Exception) {}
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
                                File(p).delete()
                            } catch (_: Exception) {}
                        }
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
                if (url.isEmpty()) {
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
            for (i in startIdx until totalEps) {
                if (pausedOrRemovedIds.contains(task.id)) return

                // Wait up to 60s if episode URLs are resolving in background batches.
                var streamUrl = ""
                for (attempt in 0..240) {
                    if (pausedOrRemovedIds.contains(task.id)) return
                    synchronized(lock) {
                        streamUrl = task.episodes[i].directUrl.trim()
                    }
                    if (streamUrl.isNotEmpty() && !isLoopbackUrl(streamUrl)) break
                    Thread.sleep(250L)
                }
                if (streamUrl.isEmpty() || isLoopbackUrl(streamUrl)) {
                    throw IllegalStateException("Episode ${task.episodes[i].episodeNumber} stream unavailable")
                }

                val epTarget = task.episodes[i]
                val outFile = if (task.allInOne) {
                    File(dir, "${task.id}_all_in_one.mp4")
                } else {
                    File(dir, "${task.id}_S${epTarget.seasonNumber}E${epTarget.episodeNumber}.mp4")
                }

                downloadSingleUrl(
                    task = task,
                    url = streamUrl,
                    targetFile = outFile,
                    append = task.allInOne && i > 0,
                    onFraction = { epFrac ->
                        synchronized(lock) {
                            task.progress = ((i + epFrac) / totalEps.toDouble()).coerceIn(0.0, 1.0)
                        }
                        onTaskProgressUpdated(forceNotify = false)
                    }
                )

                if (pausedOrRemovedIds.contains(task.id)) return
                synchronized(lock) {
                    if (!task.savedFilePaths.contains(outFile.absolutePath)) {
                        task.savedFilePaths.add(outFile.absolutePath)
                    }
                    task.completedEpisodes = i + 1
                    task.progress = (task.completedEpisodes.toDouble() / totalEps.toDouble()).coerceIn(0.0, 1.0)
                    writeIndexLocked(this)
                }
                onTaskProgressUpdated(forceNotify = true)
            }

            synchronized(lock) {
                task.progress = 1.0
                task.status = "completed"
                writeIndexLocked(this)
            }
            onTaskFinished(task, succeeded = true)
        } catch (e: Exception) {
            if (pausedOrRemovedIds.contains(task.id)) return
            synchronized(lock) {
                task.status = "failed"
                task.errorMessage = "Download failed"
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

    private fun effectiveHeaders(task: NativeDownloadTask): Map<String, String> {
        if (task.headers.isNotEmpty()) return task.headers
        return when (task.serverId) {
            "server1", "server_1" -> mapOf(
                "Referer" to "https://h5-api.aoneroom.com/",
                "Origin" to "https://h5-api.aoneroom.com",
                "User-Agent" to "Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36"
            )
            "server3", "server_3" -> mapOf(
                "Referer" to "https://lok-lok.cc/",
                "Origin" to "https://lok-lok.cc",
                "User-Agent" to "Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36"
            )
            "server4", "server_4", "server5", "server_5" -> mapOf(
                "User-Agent" to "okhttp/4.12.0",
                "Accept" to "*/*"
            )
            else -> mapOf(
                "User-Agent" to "Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36"
            )
        }
    }

    private fun downloadSingleUrl(
        task: NativeDownloadTask,
        url: String,
        targetFile: File,
        append: Boolean,
        onFraction: (Double) -> Unit,
    ) {
        if (isLoopbackUrl(url)) {
            throw IllegalStateException("Localhost proxy URL not valid for background download")
        }
        if (url.lowercase().contains("m3u8")) {
            downloadHlsAsMp4(task, url, targetFile, append, onFraction)
            return
        }

        val headers = effectiveHeaders(task)
        var existingBytes = if (!append && targetFile.exists()) targetFile.length() else 0L
        var useAppend = append

        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 15000
            readTimeout = 20000
            instanceFollowRedirects = true
            headers.forEach { (k, v) -> setRequestProperty(k, v) }
            if (existingBytes > 0L) {
                setRequestProperty("Range", "bytes=$existingBytes-")
            }
        }
        activeConnections[task.id] = conn

        try {
            val code = conn.responseCode
            if (code !in 200..399) {
                throw IllegalStateException("HTTP $code")
            }
            val ct = (conn.contentType ?: "").lowercase()
            if (ct.contains("mpegurl") || ct.contains("m3u")) {
                activeConnections.remove(task.id)
                try { conn.disconnect() } catch (_: Exception) {}
                downloadHlsAsMp4(task, url, targetFile, append, onFraction)
                return
            }

            if (existingBytes > 0L && code == HttpURLConnection.HTTP_PARTIAL) {
                useAppend = true
            } else if (!append) {
                existingBytes = 0L
                useAppend = false
            }

            val contentLen = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                conn.contentLengthLong
            } else {
                conn.contentLength.toLong()
            }
            val totalLen = when {
                code == HttpURLConnection.HTTP_PARTIAL && contentLen > 0L -> existingBytes + contentLen
                contentLen > 0L -> contentLen
                else -> 0L
            }
            if (!task.isMultiEpisode && totalLen > 0L) {
                synchronized(lock) {
                    task.totalBytes = totalLen
                }
            }

            var received = existingBytes
            var lastPersistBytes = received
            var lastEmitMs = 0L
            val buf = ByteArray(64 * 1024)

            BufferedInputStream(conn.inputStream, 64 * 1024).use { input ->
                FileOutputStream(targetFile, useAppend).use { out ->
                    while (!pausedOrRemovedIds.contains(task.id)) {
                        val read = input.read(buf)
                        if (read == -1) break
                        out.write(buf, 0, read)
                        received += read
                        if (!task.isMultiEpisode) {
                            synchronized(lock) {
                                task.downloadedBytes = received
                            }
                        }
                        val now = System.currentTimeMillis()
                        if (now - lastEmitMs >= 300L) {
                            lastEmitMs = now
                            if (received - lastPersistBytes >= 512 * 1024) {
                                lastPersistBytes = received
                                synchronized(lock) {
                                    writeIndexLocked(this)
                                }
                            }
                            if (totalLen > 0L) {
                                onFraction((received.toDouble() / totalLen.toDouble()).coerceIn(0.0, 0.99))
                            } else {
                                onFraction(0.25)
                            }
                        }
                    }
                    out.flush()
                }
            }
            if (!task.isMultiEpisode && !pausedOrRemovedIds.contains(task.id) && received > 0L) {
                synchronized(lock) {
                    task.totalBytes = received
                    task.downloadedBytes = received
                }
            }
        } finally {
            activeConnections.remove(task.id)
            try {
                conn.disconnect()
            } catch (_: Exception) {}
        }
    }

    private fun fetchText(taskId: String, uriStr: String, headers: Map<String, String>): String {
        val conn = (URL(uriStr).openConnection() as HttpURLConnection).apply {
            connectTimeout = 12000
            readTimeout = 15000
            instanceFollowRedirects = true
            headers.forEach { (k, v) -> setRequestProperty(k, v) }
        }
        activeConnections[taskId] = conn
        return try {
            val code = conn.responseCode
            if (code !in 200..399) {
                throw IllegalStateException("HTTP $code")
            }
            conn.inputStream.bufferedReader().use { it.readText() }
        } finally {
            activeConnections.remove(taskId)
            try {
                conn.disconnect()
            } catch (_: Exception) {}
        }
    }

    private fun resolvePlaylistUri(baseUriStr: String, ref: String): String {
        val base = URI(baseUriStr)
        val resolved = if (ref.startsWith("http://") || ref.startsWith("https://")) {
            URI(ref)
        } else {
            base.resolve(ref)
        }
        return if (!base.rawQuery.isNullOrEmpty() && resolved.rawQuery.isNullOrEmpty()) {
            URI(
                resolved.scheme,
                resolved.authority,
                resolved.path,
                base.rawQuery,
                resolved.fragment
            ).toString()
        } else {
            resolved.toString()
        }
    }

    private fun normalizeHlsResolution(rawW: Int, rawH: Int): Int {
        val minDim = minOf(rawW, rawH)
        return when {
            minDim >= 1000 -> 1080
            minDim >= 650 -> 720
            minDim >= 440 -> 480
            minDim >= 300 -> 360
            else -> minDim
        }
    }

    private fun fetchBytesWithRetry(
        taskId: String,
        uriStr: String,
        headers: Map<String, String>,
        maxAttempts: Int = 3,
    ): ByteArray {
        var lastError: Exception? = null
        for (attempt in 1..maxAttempts) {
            if (pausedOrRemovedIds.contains(taskId)) {
                throw IllegalStateException("Paused or removed")
            }
            val conn = (URL(uriStr).openConnection() as HttpURLConnection).apply {
                connectTimeout = 12000
                readTimeout = 18000
                instanceFollowRedirects = true
                headers.forEach { (k, v) -> setRequestProperty(k, v) }
            }
            activeConnections[taskId] = conn
            try {
                val code = conn.responseCode
                if (code !in 200..399) {
                    throw IllegalStateException("HTTP $code")
                }
                return conn.inputStream.use { it.readBytes() }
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
                    conn.disconnect()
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

    private data class HlsSegmentSpec(
        val url: String,
        val keyMethod: String,
        val keyUri: String?,
        val explicitIv: ByteArray?,
        val mediaSeqIndex: Long,
    )

    private fun downloadHlsAsMp4(
        task: NativeDownloadTask,
        playlistUrl: String,
        targetFile: File,
        append: Boolean,
        onFraction: (Double) -> Unit,
    ) {
        val headers = effectiveHeaders(task)
        var activeUrl = playlistUrl
        var body = fetchText(task.id, activeUrl, headers)
        var selectedBw = 0L

        var depth = 0
        while (body.contains("#EXT-X-STREAM-INF") && depth < 3) {
            depth++
            val resMatch = Regex("\\d+").find(task.resolution)?.value?.toIntOrNull() ?: 720
            var bestUrl: String? = null
            var bestScore = Int.MAX_VALUE
            var bestBw = 0L
            var curRes = 0
            var curBw = 0L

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
                } else if (line.isNotEmpty() && !line.startsWith("#")) {
                    val cand = resolvePlaylistUri(activeUrl, line)
                    val diff = if (curRes > 0) kotlin.math.abs(curRes - resMatch) else 5000
                    if (bestUrl == null || diff < bestScore || (diff == bestScore && curBw > bestBw)) {
                        bestScore = diff
                        bestBw = curBw
                        bestUrl = cand
                    }
                    curRes = 0
                    curBw = 0L
                }
            }
            if (bestUrl == null || bestUrl == activeUrl) break
            activeUrl = bestUrl
            selectedBw = bestBw
            body = fetchText(task.id, activeUrl, headers)
        }

        val segments = mutableListOf<HlsSegmentSpec>()
        var totalSeconds = 0.0
        var mediaSequence = 0L
        var segCounter = 0L
        var activeKeyMethod = "NONE"
        var activeKeyUri: String? = null
        var activeExplicitIv: ByteArray? = null

        for (rawLine in body.lineSequence()) {
            val line = rawLine.trim()
            if (line.startsWith("#EXT-X-MEDIA-SEQUENCE:")) {
                mediaSequence = line.removePrefix("#EXT-X-MEDIA-SEQUENCE:").trim().toLongOrNull() ?: 0L
            } else if (line.startsWith("#EXT-X-KEY:")) {
                val methodM = Regex("METHOD=([^,\\s]+)").find(line)
                activeKeyMethod = methodM?.groupValues?.get(1)?.uppercase() ?: "NONE"
                val uriM = Regex("URI=\"([^\"]+)\"").find(line)
                val rawKeyUri = uriM?.groupValues?.get(1) ?: ""
                activeKeyUri = if (rawKeyUri.isNotEmpty()) resolvePlaylistUri(activeUrl, rawKeyUri) else null
                val ivM = Regex("IV=([^,\\s]+)").find(line)
                activeExplicitIv = parseHexIv(ivM?.groupValues?.get(1))
            } else if (line.startsWith("#EXT-X-MAP:")) {
                val m = Regex("URI=\"([^\"]+)\"").find(line)
                val rawMap = m?.groupValues?.get(1) ?: ""
                if (rawMap.isNotEmpty()) {
                    segments.add(
                        HlsSegmentSpec(
                            url = resolvePlaylistUri(activeUrl, rawMap),
                            keyMethod = activeKeyMethod,
                            keyUri = activeKeyUri,
                            explicitIv = activeExplicitIv,
                            mediaSeqIndex = mediaSequence + segCounter,
                        )
                    )
                }
            } else if (line.startsWith("#EXTINF:")) {
                val durStr = line.removePrefix("#EXTINF:").substringBefore(',').trim()
                totalSeconds += durStr.toDoubleOrNull() ?: 0.0
            } else if (line.isNotEmpty() && !line.startsWith("#")) {
                segments.add(
                    HlsSegmentSpec(
                        url = resolvePlaylistUri(activeUrl, line),
                        keyMethod = activeKeyMethod,
                        keyUri = activeKeyUri,
                        explicitIv = activeExplicitIv,
                        mediaSeqIndex = mediaSequence + segCounter,
                    )
                )
                segCounter++
            }
        }

        if (segments.isEmpty()) {
            throw IllegalStateException("Empty HLS playlist")
        }

        if (!task.isMultiEpisode && task.totalBytes <= 0L && totalSeconds > 0.0) {
            val bw = if (selectedBw > 0L) selectedBw else 1_200_000L
            synchronized(lock) {
                task.totalBytes = ((totalSeconds * bw) / 8.0).toLong()
            }
        }

        val keyCache = mutableMapOf<String, ByteArray>()
        var received = 0L
        FileOutputStream(targetFile, append).use { out ->
            for (idx in segments.indices) {
                if (pausedOrRemovedIds.contains(task.id)) break
                val seg = segments[idx]
                var data = fetchBytesWithRetry(task.id, seg.url, headers)
                if (seg.keyMethod == "AES-128" && !seg.keyUri.isNullOrEmpty()) {
                    val keyBytes = keyCache[seg.keyUri] ?: fetchBytesWithRetry(task.id, seg.keyUri, headers).also {
                        keyCache[seg.keyUri] = it
                    }
                    val iv = seg.explicitIv ?: sequenceIv(seg.mediaSeqIndex)
                    val cipher = Cipher.getInstance("AES/CBC/PKCS5Padding")
                    cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(keyBytes, "AES"), IvParameterSpec(iv))
                    data = cipher.doFinal(data)
                }
                out.write(data)
                received += data.size
                if (!task.isMultiEpisode) {
                    synchronized(lock) {
                        task.downloadedBytes = received
                    }
                }
                onFraction(((idx + 1).toDouble() / segments.size.toDouble()).coerceIn(0.0, 0.99))
            }
            out.flush()
        }
        if (!task.isMultiEpisode && !pausedOrRemovedIds.contains(task.id) && received > 0L) {
            synchronized(lock) {
                task.totalBytes = received
                task.downloadedBytes = received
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
