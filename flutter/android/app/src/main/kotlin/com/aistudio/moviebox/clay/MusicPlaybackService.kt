package com.aistudio.moviebox.clay

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.SharedPreferences
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaMetadata
import android.media.MediaPlayer
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.net.Uri
import android.net.wifi.WifiManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executors
import javax.crypto.Cipher
import javax.crypto.spec.SecretKeySpec

data class NativeTrack(
    val id: String,
    val title: String,
    val artist: String,
    val album: String,
    val durationSec: Int,
    val imageUrl: String,
    val encryptedMediaUrl: String,
    val streamUrl: String,
    val language: String,
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("title", title)
        put("artist", artist)
        put("album", album)
        put("durationSec", durationSec)
        put("imageUrl", imageUrl)
        put("encryptedMediaUrl", encryptedMediaUrl)
        put("streamUrl", streamUrl)
        put("language", language)
    }

    fun toMap(): Map<String, Any?> = mapOf(
        "id" to id,
        "title" to title,
        "artist" to artist,
        "album" to album,
        "durationSec" to durationSec,
        "imageUrl" to imageUrl,
        "encryptedMediaUrl" to encryptedMediaUrl,
        "streamUrl" to streamUrl,
        "language" to language,
    )

    companion object {
        fun fromJson(obj: JSONObject): NativeTrack = NativeTrack(
            id = obj.optString("id", ""),
            title = obj.optString("title", ""),
            artist = obj.optString("artist", ""),
            album = obj.optString("album", ""),
            durationSec = obj.optInt("durationSec", 0),
            imageUrl = obj.optString("imageUrl", ""),
            encryptedMediaUrl = obj.optString("encryptedMediaUrl", ""),
            streamUrl = obj.optString("streamUrl", ""),
            language = obj.optString("language", "hindi"),
        )
    }
}

class MusicPlaybackService : Service() {
    companion object {
        const val CHANNEL_ID = "moviebox_music_playback"
        const val NOTIFICATION_ID = 4101

        const val ACTION_PLAY_QUEUE = "com.aistudio.moviebox.clay.music.PLAY_QUEUE"
        const val ACTION_APPEND_QUEUE = "com.aistudio.moviebox.clay.music.APPEND_QUEUE"
        const val ACTION_PLAY_AT = "com.aistudio.moviebox.clay.music.PLAY_AT"
        const val ACTION_TOGGLE_PLAY = "com.aistudio.moviebox.clay.music.TOGGLE_PLAY"
        const val ACTION_PLAY = "com.aistudio.moviebox.clay.music.PLAY"
        const val ACTION_PAUSE = "com.aistudio.moviebox.clay.music.PAUSE"
        const val ACTION_NEXT = "com.aistudio.moviebox.clay.music.NEXT"
        const val ACTION_PREV = "com.aistudio.moviebox.clay.music.PREV"
        const val ACTION_SEEK = "com.aistudio.moviebox.clay.music.SEEK"
        const val ACTION_SET_SHUFFLE = "com.aistudio.moviebox.clay.music.SET_SHUFFLE"
        const val ACTION_SET_REPEAT = "com.aistudio.moviebox.clay.music.SET_REPEAT"
        const val ACTION_STOP_DISMISS = "com.aistudio.moviebox.clay.music.STOP_DISMISS"
        const val ACTION_OPEN_PLAYER = "com.aistudio.moviebox.clay.OPEN_MUSIC_PLAYER"

        const val EXTRA_TRACKS_JSON = "tracks_json"
        const val EXTRA_INDEX = "index"
        const val EXTRA_POSITION_MS = "position_ms"
        const val EXTRA_FLAG = "flag"

        private const val PREFS_NAME = "moviebox_music_prefs"
        private const val KEY_TRACKS = "tracks_json"
        private const val KEY_INDEX = "current_index"
        private const val KEY_POSITION_MS = "position_ms"
        private const val KEY_SHUFFLE = "shuffle"
        private const val KEY_REPEAT_ONE = "repeat_one"
        private const val KEY_WAS_PLAYING = "was_playing"

        @Volatile
        var stateListener: ((Map<String, Any?>) -> Unit)? = null

        @Volatile
        var latestSnapshot: Map<String, Any?> = emptyMap()
            private set

        @Volatile
        private var instance: MusicPlaybackService? = null

        fun currentInstance(): MusicPlaybackService? = instance
    }

    private val mainHandler = Handler(Looper.getMainLooper())
    private val bgExecutor = Executors.newSingleThreadExecutor()

    private var mediaPlayer: MediaPlayer? = null
    private lateinit var mediaSession: MediaSession
    private lateinit var notificationManager: NotificationManager
    private lateinit var audioManager: AudioManager
    private lateinit var prefs: SharedPreferences
    private var audioFocusRequest: AudioFocusRequest? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var wifiLock: WifiManager.WifiLock? = null
    private var noisyReceiverRegistered = false

    private var tracks: MutableList<NativeTrack> = mutableListOf()
    private var currentIndex: Int = 0
    private var isBuffering: Boolean = false
    private var isPrepared: Boolean = false
    private var isPlayingState: Boolean = false
    private var shuffle: Boolean = false
    private var repeatOne: Boolean = false
    private var errorMessage: String? = null
    private var cachedDurationMs: Long = 0L
    private var lastArtworkUrl: String = ""
    private var cachedArtworkBitmap: Bitmap? = null
    private var playGeneration: Int = 0
    private var resumeOnFocusGain: Boolean = false
    private var pendingSeekMs: Long = 0L
    private var streamRetryCount: Int = 0
    private var lastPersistTickMs: Long = 0L

    private val noisyReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == AudioManager.ACTION_AUDIO_BECOMING_NOISY && isPlayingState) {
                resumeOnFocusGain = false
                pauseInternal()
            }
        }
    }

    private val focusChangeListener = AudioManager.OnAudioFocusChangeListener { focusChange ->
        when (focusChange) {
            AudioManager.AUDIOFOCUS_LOSS -> {
                resumeOnFocusGain = false
                pauseInternal()
            }
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> {
                resumeOnFocusGain = isPlayingState
                pauseInternal()
            }
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> {
                try {
                    mediaPlayer?.setVolume(0.25f, 0.25f)
                } catch (_: Exception) {}
            }
            AudioManager.AUDIOFOCUS_GAIN -> {
                try {
                    mediaPlayer?.setVolume(1.0f, 1.0f)
                } catch (_: Exception) {}
                if (resumeOnFocusGain) {
                    resumeOnFocusGain = false
                    resumeInternal()
                }
            }
        }
    }

    private val progressRunnable = object : Runnable {
        override fun run() {
            if (tracks.isNotEmpty()) {
                val mp = mediaPlayer
                if (mp != null && isPrepared) {
                    isPlayingState = try {
                        mp.isPlaying
                    } catch (_: Exception) {
                        false
                    }
                }
                emitSnapshot(updateNotification = false)
                val now = System.currentTimeMillis()
                if (now - lastPersistTickMs >= 5000L) {
                    lastPersistTickMs = now
                    persistState()
                }
                if (isPlayingState || isBuffering) {
                    mainHandler.postDelayed(this, 450L)
                }
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        instance = this
        notificationManager =
            getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        audioManager = getSystemService(Context.AUDIO_SERVICE) as AudioManager
        prefs = getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        initPowerLocks()
        ensureChannel()
        initMediaSession()
        registerNoisyReceiver()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent == null) {
            if (tracks.isEmpty()) {
                val (restoredPos, wasPlaying) = restorePersistedState()
                if (tracks.isNotEmpty()) {
                    promoteToForeground(buildNotification())
                    fetchArtworkIfNeeded(tracks[currentIndex].imageUrl)
                    if (wasPlaying) {
                        playTrackAt(currentIndex, startPositionMs = restoredPos)
                    } else {
                        pendingSeekMs = restoredPos
                        emitSnapshot(updateNotification = true)
                    }
                    return START_STICKY
                }
            }
            stopAndDismiss()
            return START_NOT_STICKY
        }

        when (intent.action) {
            ACTION_PLAY_QUEUE -> {
                val json = intent.getStringExtra(EXTRA_TRACKS_JSON) ?: "[]"
                val idx = intent.getIntExtra(EXTRA_INDEX, 0)
                setQueueAndPlay(parseTracks(json), idx)
            }
            ACTION_APPEND_QUEUE -> {
                val json = intent.getStringExtra(EXTRA_TRACKS_JSON) ?: "[]"
                appendTracks(parseTracks(json))
            }
            ACTION_PLAY_AT -> {
                val idx = intent.getIntExtra(EXTRA_INDEX, 0)
                playTrackAt(idx)
            }
            ACTION_TOGGLE_PLAY -> togglePlayPause()
            ACTION_PLAY -> resumeInternal()
            ACTION_PAUSE -> pauseInternal()
            ACTION_NEXT -> playNext()
            ACTION_PREV -> playPrevious()
            ACTION_SEEK -> {
                val posMs = intent.getLongExtra(EXTRA_POSITION_MS, 0L)
                seekTo(posMs)
            }
            ACTION_SET_SHUFFLE -> {
                shuffle = intent.getBooleanExtra(EXTRA_FLAG, false)
                persistState()
                emitSnapshot(updateNotification = false)
            }
            ACTION_SET_REPEAT -> {
                repeatOne = intent.getBooleanExtra(EXTRA_FLAG, false)
                persistState()
                emitSnapshot(updateNotification = false)
            }
            ACTION_STOP_DISMISS -> {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && tracks.isEmpty()) {
                    promoteToForeground(buildNotification())
                }
                stopAndDismiss()
                return START_NOT_STICKY
            }
        }
        if (tracks.isNotEmpty()) {
            promoteToForeground(buildNotification())
        } else {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                promoteToForeground(buildNotification())
            }
            stopSelf()
            return START_NOT_STICKY
        }
        return START_STICKY
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        persistState()
        // Keep music playing seamlessly in background notification + lockscreen
        // even when the user removes the app from Recents.
        if (tracks.isNotEmpty()) {
            promoteToForeground(buildNotification())
        } else {
            stopAndDismiss()
        }
    }

    override fun onDestroy() {
        persistState()
        mainHandler.removeCallbacks(progressRunnable)
        unregisterNoisyReceiver()
        releasePlayer()
        releasePowerLocks()
        abandonAudioFocus()
        if (::mediaSession.isInitialized) {
            mediaSession.isActive = false
            mediaSession.release()
        }
        instance = null
        super.onDestroy()
    }

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val existing = notificationManager.getNotificationChannel(CHANNEL_ID)
            if (existing == null) {
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    "Music Player",
                    NotificationManager.IMPORTANCE_LOW
                ).apply {
                    description = "Background audio playback controls"
                    lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                    setShowBadge(false)
                }
                notificationManager.createNotificationChannel(channel)
            }
        }
    }

    private fun initMediaSession() {
        mediaSession = MediaSession(this, "MovieBoxMusicSession")
        mediaSession.setCallback(object : MediaSession.Callback() {
            override fun onPlay() {
                resumeInternal()
            }

            override fun onPause() {
                pauseInternal()
            }

            override fun onSkipToNext() {
                playNext()
            }

            override fun onSkipToPrevious() {
                playPrevious()
            }

            override fun onSeekTo(pos: Long) {
                seekTo(pos)
            }

            override fun onStop() {
                stopAndDismiss()
            }
        })
        mediaSession.isActive = true
    }

    private fun parseTracks(rawJson: String): List<NativeTrack> {
        return try {
            val arr = JSONArray(rawJson)
            val list = mutableListOf<NativeTrack>()
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val t = NativeTrack.fromJson(obj)
                if (t.title.isNotEmpty()) list.add(t)
            }
            list
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun setQueueAndPlay(newTracks: List<NativeTrack>, index: Int) {
        if (newTracks.isEmpty()) return
        tracks = newTracks.toMutableList()
        currentIndex = index.coerceIn(0, tracks.size - 1)
        playTrackAt(currentIndex)
    }

    private fun appendTracks(moreTracks: List<NativeTrack>) {
        if (moreTracks.isEmpty()) return
        val seenIds = tracks.mapNotNull { it.id.takeIf { id -> id.isNotEmpty() } }.toMutableSet()
        var added = false
        for (t in moreTracks) {
            if (t.id.isEmpty() || seenIds.add(t.id)) {
                tracks.add(t)
                added = true
            }
        }
        if (added) {
            persistState()
            emitSnapshot(updateNotification = false)
        }
    }

    private fun playTrackAt(index: Int, startPositionMs: Long = 0L, resetRetry: Boolean = true) {
        if (index < 0 || index >= tracks.size) return
        val gen = ++playGeneration
        currentIndex = index
        isBuffering = true
        isPrepared = false
        isPlayingState = false
        errorMessage = null
        pendingSeekMs = startPositionMs
        if (resetRetry) {
            streamRetryCount = 0
        }

        val track = tracks[index]
        cachedDurationMs = (track.durationSec.coerceAtLeast(0) * 1000L)
        releasePlayer()
        updatePowerLocks(keepActive = true)
        persistState(forcePlaying = true)

        promoteToForeground(buildNotification())
        fetchArtworkIfNeeded(track.imageUrl)
        emitSnapshot(updateNotification = true)

        bgExecutor.execute {
            val resolvedUrl = resolvePlayableUrl(track)
            mainHandler.post {
                if (gen != playGeneration) return@post
                if (resolvedUrl.isEmpty()) {
                    isBuffering = false
                    updatePowerLocks(keepActive = false)
                    errorMessage = "Stream unavailable for this song"
                    persistState()
                    emitSnapshot(updateNotification = true)
                    return@post
                }
                if (track.streamUrl != resolvedUrl) {
                    tracks[index] = track.copy(streamUrl = resolvedUrl)
                    persistState(forcePlaying = true)
                }
                startMediaPlayer(resolvedUrl, gen)
            }
        }
    }

    private fun startMediaPlayer(urlOrPath: String, gen: Int) {
        try {
            requestAudioFocus()
            updatePowerLocks(keepActive = true)
            val mp = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build()
                )
                setWakeMode(applicationContext, PowerManager.PARTIAL_WAKE_LOCK)
                val localFile = File(urlOrPath)
                if (localFile.exists()) {
                    setDataSource(localFile.absolutePath)
                } else {
                    setDataSource(urlOrPath)
                }
                setOnPreparedListener { preparedMp ->
                    if (gen != playGeneration) {
                        try {
                            preparedMp.release()
                        } catch (_: Exception) {}
                        return@setOnPreparedListener
                    }
                    isPrepared = true
                    isBuffering = false
                    streamRetryCount = 0
                    cachedDurationMs = preparedMp.duration.coerceAtLeast(0).toLong()
                    val seekTarget = pendingSeekMs
                    pendingSeekMs = 0L
                    if (seekTarget > 0L && cachedDurationMs > 0L) {
                        try {
                            preparedMp.seekTo(seekTarget.coerceIn(0L, cachedDurationMs).toInt())
                        } catch (_: Exception) {}
                    }
                    preparedMp.start()
                    isPlayingState = true
                    updatePowerLocks(keepActive = true)
                    persistState()
                    emitSnapshot(updateNotification = true)
                    startTicker()
                }
                setOnCompletionListener {
                    if (gen != playGeneration) return@setOnCompletionListener
                    if (repeatOne) {
                        try {
                            it.seekTo(0)
                            it.start()
                            isPlayingState = true
                            updatePowerLocks(keepActive = true)
                            emitSnapshot(updateNotification = true)
                        } catch (_: Exception) {}
                    } else {
                        playNext()
                    }
                }
                setOnErrorListener { _, _, _ ->
                    if (gen != playGeneration) return@setOnErrorListener true
                    val currentUrl = tracks.getOrNull(currentIndex)?.streamUrl?.trim().orEmpty()
                    val isLocalSource = currentUrl.isNotEmpty() &&
                        !currentUrl.startsWith("http://") &&
                        !currentUrl.startsWith("https://")
                    if (isLocalSource) {
                        isBuffering = false
                        isPlayingState = false
                        updatePowerLocks(keepActive = false)
                        errorMessage = "Could not play downloaded audio file"
                        persistState()
                        emitSnapshot(updateNotification = true)
                        return@setOnErrorListener true
                    }
                    val resumeAt = currentPositionMs().coerceAtLeast(pendingSeekMs)
                    if (streamRetryCount < 2 && tracks.isNotEmpty()) {
                        streamRetryCount++
                        isBuffering = true
                        isPlayingState = false
                        pendingSeekMs = resumeAt
                        releasePlayer()
                        emitSnapshot(updateNotification = true)
                        mainHandler.postDelayed({
                            if (gen == playGeneration && tracks.isNotEmpty()) {
                                val track = tracks[currentIndex]
                                tracks[currentIndex] = track.copy(streamUrl = "")
                                playTrackAt(
                                    currentIndex,
                                    startPositionMs = resumeAt,
                                    resetRetry = false
                                )
                            }
                        }, 1200L)
                        return@setOnErrorListener true
                    }
                    isBuffering = false
                    isPlayingState = false
                    updatePowerLocks(keepActive = false)
                    errorMessage = "Could not play audio stream"
                    persistState()
                    emitSnapshot(updateNotification = true)
                    true
                }
                prepareAsync()
            }
            mediaPlayer = mp
        } catch (_: Exception) {
            if (gen == playGeneration) {
                isBuffering = false
                isPlayingState = false
                updatePowerLocks(keepActive = false)
                errorMessage = "Could not play audio stream"
                emitSnapshot(updateNotification = true)
            }
        }
    }

    private fun resolvePlayableUrl(track: NativeTrack): String {
        if (track.streamUrl.isNotEmpty()) {
            val localFile = File(track.streamUrl)
            if (localFile.exists() || track.streamUrl.startsWith("http")) {
                return track.streamUrl
            }
        }
        if (track.encryptedMediaUrl.isNotEmpty()) {
            decryptSaavnUrl(track.encryptedMediaUrl)?.let { return it }
        }
        if (track.id.isEmpty()) return ""
        return try {
            val apiUrl =
                "https://www.jiosaavn.com/api.php?__call=song.getDetails&pids=${track.id}&cc=in&ctx=web6dot0&api_version=4&_format=json&_marker=0"
            val conn = (URL(apiUrl).openConnection() as HttpURLConnection).apply {
                connectTimeout = 8000
                readTimeout = 8000
                setRequestProperty("User-Agent", "Mozilla/5.0")
            }
            if (conn.responseCode == 200) {
                val body = conn.inputStream.bufferedReader().use { it.readText() }
                conn.disconnect()
                val root = JSONObject(body)
                val obj = root.optJSONObject(track.id)
                    ?: root.optJSONArray("songs")?.optJSONObject(0)
                val more = obj?.optJSONObject("more_info")
                val enc = more?.optString("encrypted_media_url", "")
                    ?.takeIf { it.isNotEmpty() }
                    ?: obj?.optString("encrypted_media_url", "")
                    ?: ""
                if (enc.isNotEmpty()) {
                    decryptSaavnUrl(enc) ?: ""
                } else ""
            } else {
                conn.disconnect()
                ""
            }
        } catch (_: Exception) {
            ""
        }
    }

    private fun decryptSaavnUrl(encrypted: String): String? {
        val trimmed = encrypted.trim()
        if (trimmed.isEmpty()) return null
        return try {
            val cipherBytes = Base64.decode(trimmed, Base64.DEFAULT)
            val keySpec = SecretKeySpec("38346591".toByteArray(Charsets.UTF_8), "DES")
            val cipher = Cipher.getInstance("DES/ECB/PKCS5Padding")
            cipher.init(Cipher.DECRYPT_MODE, keySpec)
            var url = String(cipher.doFinal(cipherBytes), Charsets.UTF_8).trim()
            url = url.replace(Regex("_\\d+\\.mp4"), "_320.mp4")
                .replace(Regex("_\\d+\\.m4a"), "_320.m4a")
            if (url.startsWith("http://")) {
                url = url.replaceFirst("http://", "https://")
            }
            url
        } catch (_: Exception) {
            null
        }
    }

    private fun fetchArtworkIfNeeded(url: String) {
        if (url.isEmpty() || url == lastArtworkUrl) return
        lastArtworkUrl = url
        bgExecutor.execute {
            try {
                if (!url.startsWith("http://") && !url.startsWith("https://")) {
                    val bmp = when {
                        url.startsWith("content://") ->
                            contentResolver.openInputStream(Uri.parse(url))?.use {
                                BitmapFactory.decodeStream(it)
                            }
                        url.startsWith("file://") -> {
                            val filePath = Uri.parse(url).path
                            if (!filePath.isNullOrEmpty() && File(filePath).exists()) {
                                BitmapFactory.decodeFile(filePath)
                            } else null
                        }
                        File(url).exists() -> BitmapFactory.decodeFile(url)
                        else -> null
                    }
                    if (bmp != null) {
                        mainHandler.post {
                            if (lastArtworkUrl == url && tracks.isNotEmpty()) {
                                cachedArtworkBitmap = bmp
                                emitSnapshot(updateNotification = true)
                            }
                        }
                    }
                    return@execute
                }
                val conn = (URL(url).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 7000
                    readTimeout = 7000
                }
                if (conn.responseCode in 200..299) {
                    val bmp = conn.inputStream.use { BitmapFactory.decodeStream(it) }
                    conn.disconnect()
                    if (bmp != null) {
                        mainHandler.post {
                            if (lastArtworkUrl == url && tracks.isNotEmpty()) {
                                cachedArtworkBitmap = bmp
                                emitSnapshot(updateNotification = true)
                            }
                        }
                    }
                } else {
                    conn.disconnect()
                }
            } catch (_: Exception) {}
        }
    }

    private fun togglePlayPause() {
        if (tracks.isEmpty()) return
        if (isPlayingState) {
            pauseInternal()
        } else {
            resumeInternal()
        }
    }

    private fun resumeInternal() {
        val mp = mediaPlayer
        if (mp == null || !isPrepared) {
            if (tracks.isNotEmpty() && !isBuffering) {
                playTrackAt(currentIndex, startPositionMs = pendingSeekMs)
            }
            return
        }
        requestAudioFocus()
        updatePowerLocks(keepActive = true)
        try {
            mp.start()
            isPlayingState = true
            startTicker()
            persistState()
            emitSnapshot(updateNotification = true)
        } catch (_: Exception) {}
    }

    private fun pauseInternal() {
        val mp = mediaPlayer
        if (mp != null && isPrepared) {
            try {
                pendingSeekMs = mp.currentPosition.coerceAtLeast(0).toLong()
                if (mp.isPlaying) mp.pause()
            } catch (_: Exception) {}
        }
        isPlayingState = false
        updatePowerLocks(keepActive = false)
        mainHandler.removeCallbacks(progressRunnable)
        persistState()
        emitSnapshot(updateNotification = true)
    }

    private fun playNext() {
        if (tracks.isEmpty()) return
        if (shuffle && tracks.size > 1) {
            val candidate = (currentIndex + 3) % tracks.size
            val next = if (candidate == currentIndex) (currentIndex + 1) % tracks.size else candidate
            playTrackAt(next)
            return
        }
        if (currentIndex + 1 < tracks.size) {
            playTrackAt(currentIndex + 1)
        } else if (tracks.size > 1) {
            playTrackAt(0)
        }
    }

    private fun playPrevious() {
        if (tracks.isEmpty()) return
        val pos = currentPositionMs()
        if (pos > 3500L && isPrepared) {
            seekTo(0L)
            return
        }
        if (currentIndex > 0) {
            playTrackAt(currentIndex - 1)
        } else {
            seekTo(0L)
        }
    }

    private fun seekTo(positionMs: Long) {
        val mp = mediaPlayer
        if (mp != null && isPrepared) {
            val safe = positionMs.coerceIn(0L, cachedDurationMs.coerceAtLeast(1L)).toInt()
            try {
                mp.seekTo(safe)
                pendingSeekMs = safe.toLong()
            } catch (_: Exception) {}
            persistState()
            emitSnapshot(updateNotification = true)
        }
    }

    private fun stopAndDismiss() {
        playGeneration++
        mainHandler.removeCallbacks(progressRunnable)
        releasePlayer()
        releasePowerLocks()
        abandonAudioFocus()
        tracks.clear()
        currentIndex = 0
        isBuffering = false
        isPrepared = false
        isPlayingState = false
        pendingSeekMs = 0L
        streamRetryCount = 0
        errorMessage = null
        cachedDurationMs = 0L
        lastArtworkUrl = ""
        cachedArtworkBitmap = null
        clearPersistedState()
        latestSnapshot = mapOf("isActive" to false)
        stateListener?.invoke(latestSnapshot)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            stopForeground(STOP_FOREGROUND_REMOVE)
        } else {
            @Suppress("DEPRECATION")
            stopForeground(true)
        }
        stopSelf()
    }

    private fun releasePlayer() {
        val old = mediaPlayer
        mediaPlayer = null
        isPrepared = false
        if (old != null) {
            try {
                old.reset()
            } catch (_: Exception) {}
            try {
                old.release()
            } catch (_: Exception) {}
        }
    }

    private fun startTicker() {
        mainHandler.removeCallbacks(progressRunnable)
        mainHandler.post(progressRunnable)
    }

    private fun currentPositionMs(): Long {
        val mp = mediaPlayer ?: return 0L
        if (!isPrepared) return 0L
        return try {
            mp.currentPosition.coerceAtLeast(0).toLong()
        } catch (_: Exception) {
            0L
        }
    }

    private fun requestAudioFocus() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val req = audioFocusRequest ?: AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build()
                )
                .setOnAudioFocusChangeListener(focusChangeListener)
                .build()
                .also { audioFocusRequest = it }
            audioManager.requestAudioFocus(req)
        } else {
            @Suppress("DEPRECATION")
            audioManager.requestAudioFocus(
                focusChangeListener,
                AudioManager.STREAM_MUSIC,
                AudioManager.AUDIOFOCUS_GAIN
            )
        }
    }

    private fun abandonAudioFocus() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            audioFocusRequest?.let { audioManager.abandonAudioFocusRequest(it) }
        } else {
            @Suppress("DEPRECATION")
            audioManager.abandonAudioFocus(focusChangeListener)
        }
    }

    private fun emitSnapshot(updateNotification: Boolean) {
        val posMs = currentPositionMs()
        val durMs = if (isPrepared) {
            try {
                mediaPlayer?.duration?.coerceAtLeast(0)?.toLong() ?: cachedDurationMs
            } catch (_: Exception) {
                cachedDurationMs
            }
        } else {
            cachedDurationMs
        }
        cachedDurationMs = durMs

        val active = tracks.isNotEmpty()
        val currentTrack = tracks.getOrNull(currentIndex)
        if (active && currentTrack != null) {
            updateMediaSessionState(currentTrack, posMs, durMs)
            if (updateNotification) {
                promoteToForeground(buildNotification())
            }
        }

        val snap = mapOf(
            "isActive" to active,
            "currentIndex" to currentIndex,
            "isPlaying" to isPlayingState,
            "isBuffering" to isBuffering,
            "shuffle" to shuffle,
            "repeatOne" to repeatOne,
            "positionMs" to posMs,
            "durationMs" to durMs,
            "errorMessage" to errorMessage,
            "tracks" to tracks.map { it.toMap() },
        )
        latestSnapshot = snap
        stateListener?.invoke(snap)
    }

    private fun updateMediaSessionState(
        track: NativeTrack,
        posMs: Long,
        durMs: Long,
    ) {
        if (!::mediaSession.isInitialized) return
        val actions = PlaybackState.ACTION_PLAY or
            PlaybackState.ACTION_PAUSE or
            PlaybackState.ACTION_PLAY_PAUSE or
            PlaybackState.ACTION_SKIP_TO_PREVIOUS or
            PlaybackState.ACTION_SKIP_TO_NEXT or
            PlaybackState.ACTION_SEEK_TO or
            PlaybackState.ACTION_STOP

        val stateCode = when {
            isBuffering -> PlaybackState.STATE_BUFFERING
            isPlayingState -> PlaybackState.STATE_PLAYING
            else -> PlaybackState.STATE_PAUSED
        }
        val state = PlaybackState.Builder()
            .setActions(actions)
            .setState(stateCode, posMs, if (isPlayingState) 1.0f else 0.0f)
            .build()
        mediaSession.setPlaybackState(state)

        val metaBuilder = MediaMetadata.Builder()
            .putString(MediaMetadata.METADATA_KEY_TITLE, track.title)
            .putString(
                MediaMetadata.METADATA_KEY_ARTIST,
                track.artist.ifEmpty { "MovieBox Music" }
            )
            .putString(
                MediaMetadata.METADATA_KEY_ALBUM,
                track.album.ifEmpty { "JioSaavn" }
            )
            .putLong(MediaMetadata.METADATA_KEY_DURATION, durMs)
        cachedArtworkBitmap?.let { bmp ->
            metaBuilder.putBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART, bmp)
            metaBuilder.putBitmap(MediaMetadata.METADATA_KEY_ART, bmp)
        }
        mediaSession.setMetadata(metaBuilder.build())
    }

    private fun promoteToForeground(notification: Notification) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun buildNotification(): Notification {
        val track = tracks.getOrNull(currentIndex)
        val openIntent = Intent(this, MainActivity::class.java).apply {
            action = ACTION_OPEN_PLAYER
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val contentPi = PendingIntent.getActivity(
            this,
            100,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val prevAction = Notification.Action.Builder(
            android.R.drawable.ic_media_previous,
            "Previous",
            servicePendingIntent(ACTION_PREV, 101)
        ).build()

        val playPauseAction = Notification.Action.Builder(
            if (isPlayingState) android.R.drawable.ic_media_pause else android.R.drawable.ic_media_play,
            if (isPlayingState) "Pause" else "Play",
            servicePendingIntent(ACTION_TOGGLE_PLAY, 102)
        ).build()

        val nextAction = Notification.Action.Builder(
            android.R.drawable.ic_media_next,
            "Next",
            servicePendingIntent(ACTION_NEXT, 103)
        ).build()

        val closeAction = Notification.Action.Builder(
            android.R.drawable.ic_menu_close_clear_cancel,
            "Close",
            servicePendingIntent(ACTION_STOP_DISMISS, 104)
        ).build()

        val builder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Notification.Builder(this, CHANNEL_ID)
        } else {
            @Suppress("DEPRECATION")
            Notification.Builder(this)
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            builder.setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_IMMEDIATE)
        }
        builder.setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(track?.title ?: "MovieBox Music")
            .setContentText(
                track?.artist?.takeIf { it.isNotEmpty() } ?: "Now Playing"
            )
            .setContentIntent(contentPi)
            .setCategory(Notification.CATEGORY_TRANSPORT)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .setOngoing(tracks.isNotEmpty())
            .setOnlyAlertOnce(true)
            .setDeleteIntent(servicePendingIntent(ACTION_STOP_DISMISS, 105))
            .addAction(prevAction)
            .addAction(playPauseAction)
            .addAction(nextAction)
            .addAction(closeAction)
            .setStyle(
                Notification.MediaStyle()
                    .setMediaSession(mediaSession.sessionToken)
                    .setShowActionsInCompactView(0, 1, 2)
            )

        cachedArtworkBitmap?.let { builder.setLargeIcon(it) }
        return builder.build()
    }

    private fun initPowerLocks() {
        try {
            val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
            wakeLock = pm.newWakeLock(
                PowerManager.PARTIAL_WAKE_LOCK,
                "MovieBox::MusicPlaybackWakeLock"
            ).apply {
                setReferenceCounted(false)
            }
        } catch (_: Exception) {}
        try {
            val wm = applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
            val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                WifiManager.WIFI_MODE_FULL_LOW_LATENCY
            } else {
                @Suppress("DEPRECATION")
                WifiManager.WIFI_MODE_FULL_HIGH_PERF
            }
            wifiLock = wm.createWifiLock(mode, "MovieBox::MusicWifiLock").apply {
                setReferenceCounted(false)
            }
        } catch (_: Exception) {}
    }

    private fun updatePowerLocks(keepActive: Boolean) {
        if (keepActive) {
            try {
                wakeLock?.let { wl ->
                    if (!wl.isHeld) wl.acquire(4 * 60 * 60 * 1000L)
                }
            } catch (_: Exception) {}
            try {
                wifiLock?.let { wfl ->
                    if (!wfl.isHeld) wfl.acquire()
                }
            } catch (_: Exception) {}
        } else {
            releasePowerLocks()
        }
    }

    private fun releasePowerLocks() {
        try {
            wakeLock?.let { wl ->
                if (wl.isHeld) wl.release()
            }
        } catch (_: Exception) {}
        try {
            wifiLock?.let { wfl ->
                if (wfl.isHeld) wfl.release()
            }
        } catch (_: Exception) {}
    }

    private fun registerNoisyReceiver() {
        if (noisyReceiverRegistered) return
        try {
            val filter = IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                registerReceiver(noisyReceiver, filter, Context.RECEIVER_EXPORTED)
            } else {
                registerReceiver(noisyReceiver, filter)
            }
            noisyReceiverRegistered = true
        } catch (_: Exception) {}
    }

    private fun unregisterNoisyReceiver() {
        if (!noisyReceiverRegistered) return
        try {
            unregisterReceiver(noisyReceiver)
        } catch (_: Exception) {}
        noisyReceiverRegistered = false
    }

    private fun persistState(forcePlaying: Boolean = false) {
        if (!::prefs.isInitialized) return
        try {
            if (tracks.isEmpty()) {
                clearPersistedState()
                return
            }
            val arr = JSONArray()
            for (t in tracks) {
                arr.put(t.toJson())
            }
            val pos = currentPositionMs().coerceAtLeast(pendingSeekMs)
            prefs.edit()
                .putString(KEY_TRACKS, arr.toString())
                .putInt(KEY_INDEX, currentIndex.coerceIn(0, tracks.size - 1))
                .putLong(KEY_POSITION_MS, pos)
                .putBoolean(KEY_SHUFFLE, shuffle)
                .putBoolean(KEY_REPEAT_ONE, repeatOne)
                .putBoolean(KEY_WAS_PLAYING, forcePlaying || isPlayingState || isBuffering)
                .apply()
        } catch (_: Exception) {}
    }

    private fun restorePersistedState(): Pair<Long, Boolean> {
        if (!::prefs.isInitialized) return 0L to false
        return try {
            val raw = prefs.getString(KEY_TRACKS, "") ?: ""
            if (raw.isEmpty()) return 0L to false
            val restored = parseTracks(raw)
            if (restored.isEmpty()) return 0L to false
            tracks = restored.toMutableList()
            currentIndex = prefs.getInt(KEY_INDEX, 0).coerceIn(0, tracks.size - 1)
            shuffle = prefs.getBoolean(KEY_SHUFFLE, false)
            repeatOne = prefs.getBoolean(KEY_REPEAT_ONE, false)
            val pos = prefs.getLong(KEY_POSITION_MS, 0L).coerceAtLeast(0L)
            val wasPlaying = prefs.getBoolean(KEY_WAS_PLAYING, false)
            cachedDurationMs = (tracks[currentIndex].durationSec.coerceAtLeast(0) * 1000L)
            pos to wasPlaying
        } catch (_: Exception) {
            0L to false
        }
    }

    private fun clearPersistedState() {
        if (!::prefs.isInitialized) return
        try {
            prefs.edit()
                .remove(KEY_TRACKS)
                .remove(KEY_INDEX)
                .remove(KEY_POSITION_MS)
                .remove(KEY_WAS_PLAYING)
                .apply()
        } catch (_: Exception) {}
    }

    private fun servicePendingIntent(action: String, requestCode: Int): PendingIntent {
        val intent = Intent(this, MusicPlaybackService::class.java).apply {
            this.action = action
        }
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            PendingIntent.getForegroundService(
                this,
                requestCode,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        } else {
            PendingIntent.getService(
                this,
                requestCode,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }
    }
}
