package com.aistudio.moviebox.rust.data

import android.content.Context
import com.aistudio.moviebox.rust.RustBridge
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

object DownloadStore {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var appContext: Context? = null
    private var pollingStarted = false

    private val _items = MutableStateFlow<List<SavedDownload>>(emptyList())
    val items: StateFlow<List<SavedDownload>> = _items.asStateFlow()

    fun init(context: Context) {
        if (appContext != null) return
        appContext = context.applicationContext
        loadFromPrefs()
        if (!pollingStarted) {
            pollingStarted = true
            scope.launch {
                while (true) {
                    syncFromRust()
                    delay(450L)
                }
            }
        }
    }

    fun enqueue(
        subjectId: String,
        title: String,
        posterUrl: String,
        stream: StreamItem
    ): SavedDownload {
        val ctx = requireNotNull(appContext) { "DownloadStore not initialized" }
        val dir = File(ctx.filesDir, "downloads").apply { mkdirs() }
        val safeName = title.replace(Regex("[^a-zA-Z0-9._-]"), "_").take(50)
        val ext = if (stream.format.equals("MKV", true)) "mkv" else "mp4"
        val id = "${subjectId}_${stream.resolutionValue}"
        val file = File(dir, "${id}_${safeName}.$ext")

        val item = SavedDownload(
            id = id,
            subjectId = subjectId,
            title = title,
            posterUrl = posterUrl,
            resolution = stream.resolution.ifBlank { "HD" },
            format = stream.format,
            url = stream.url,
            headers = stream.headers,
            filePath = file.absolutePath,
            state = "downloading",
            downloadedBytes = if (file.exists()) file.length() else 0L,
            totalBytes = stream.sizeBytes,
            speedBytesPerSec = 0L
        )
        val next = _items.value.filterNot { it.id == id } + item
        _items.value = next.sortedByDescending { it.state == "downloading" }
        saveToPrefs()
        RustBridge.startDownload(id, stream.url, file.absolutePath, stream.headers)
        return item
    }

    fun pause(id: String) {
        RustBridge.pauseDownload(id)
        _items.value = _items.value.map {
            if (it.id == id) it.copy(state = "paused", speedBytesPerSec = 0L) else it
        }
        saveToPrefs()
    }

    fun resume(item: SavedDownload) {
        _items.value = _items.value.map {
            if (it.id == item.id) it.copy(state = "downloading", error = "") else it
        }
        saveToPrefs()
        RustBridge.startDownload(item.id, item.url, item.filePath, item.headers)
    }

    fun delete(id: String) {
        val existing = _items.value.find { it.id == id }
        RustBridge.cancelDownload(id)
        existing?.filePath?.let { p -> runCatching { File(p).delete() } }
        _items.value = _items.value.filterNot { it.id == id }
        saveToPrefs()
    }

    private suspend fun syncFromRust() {
        val rustArr = runCatching { RustBridge.pollDownloads() }.getOrNull() ?: return
        if (rustArr.length() == 0) return
        val byId = mutableMapOf<String, JSONObject>()
        for (i in 0 until rustArr.length()) {
            val o = rustArr.optJSONObject(i) ?: continue
            byId[o.optString("id")] = o
        }
        var changed = false
        val updated = _items.value.map { item ->
            val r = byId[item.id] ?: return@map item
            val next = item.copy(
                state = r.optString("state", item.state),
                downloadedBytes = r.optLong("downloadedBytes", item.downloadedBytes),
                totalBytes = r.optLong("totalBytes", item.totalBytes).coerceAtLeast(item.totalBytes),
                speedBytesPerSec = r.optLong("speedBytesPerSec", 0L),
                error = r.optString("error", "")
            )
            if (next != item) changed = true
            next
        }
        if (changed) {
            _items.value = updated
            saveToPrefs()
        }
    }

    private fun saveToPrefs() {
        val ctx = appContext ?: return
        val arr = JSONArray()
        for (item in _items.value) {
            val hdr = JSONObject().apply { item.headers.forEach { (k, v) -> put(k, v) } }
            arr.put(
                JSONObject().apply {
                    put("id", item.id)
                    put("subjectId", item.subjectId)
                    put("title", item.title)
                    put("posterUrl", item.posterUrl)
                    put("resolution", item.resolution)
                    put("format", item.format)
                    put("url", item.url)
                    put("headers", hdr)
                    put("filePath", item.filePath)
                    put("state", item.state)
                    put("downloadedBytes", item.downloadedBytes)
                    put("totalBytes", item.totalBytes)
                    put("speedBytesPerSec", item.speedBytesPerSec)
                    put("error", item.error)
                }
            )
        }
        ctx.getSharedPreferences("rust_downloads", Context.MODE_PRIVATE)
            .edit()
            .putString("items", arr.toString())
            .apply()
    }

    private fun loadFromPrefs() {
        val ctx = appContext ?: return
        val raw = ctx.getSharedPreferences("rust_downloads", Context.MODE_PRIVATE)
            .getString("items", null) ?: return
        val arr = runCatching { JSONArray(raw) }.getOrNull() ?: return
        _items.value = buildList {
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val hdrObj = o.optJSONObject("headers") ?: JSONObject()
                val hdrs = mutableMapOf<String, String>()
                val keys = hdrObj.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    hdrs[k] = hdrObj.optString(k)
                }
                val savedState = o.optString("state", "paused")
                add(
                    SavedDownload(
                        id = o.optString("id"),
                        subjectId = o.optString("subjectId"),
                        title = o.optString("title"),
                        posterUrl = o.optString("posterUrl"),
                        resolution = o.optString("resolution"),
                        format = o.optString("format"),
                        url = o.optString("url"),
                        headers = hdrs,
                        filePath = o.optString("filePath"),
                        state = if (savedState == "downloading") "paused" else savedState,
                        downloadedBytes = o.optLong("downloadedBytes", 0L),
                        totalBytes = o.optLong("totalBytes", 0L),
                        speedBytesPerSec = 0L,
                        error = o.optString("error", "")
                    )
                )
            }
        }
    }
}
