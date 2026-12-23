package com.aistudio.moviebox.clay

import android.Manifest
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.KeyEvent
import android.view.WindowManager
import io.flutter.embedding.android.FlutterActivity
import io.flutter.embedding.engine.FlutterEngine
import io.flutter.plugin.common.MethodChannel
import kotlin.math.round

class MainActivity : FlutterActivity() {
    companion object {
        private const val DEVICE_CONTROLS_CHANNEL =
            "com.aistudio.moviebox.clay/device_controls"
        private const val MUSIC_SERVICE_CHANNEL =
            "com.aistudio.moviebox.clay/music_service"
        private const val DOWNLOAD_SERVICE_CHANNEL =
            "com.aistudio.moviebox.clay/download_service"
        private const val REQ_POST_NOTIFICATIONS = 9001
        private const val VOLUME_CHANGED_ACTION = "android.media.VOLUME_CHANGED_ACTION"
    }

    private var deviceChannel: MethodChannel? = null
    private var musicChannel: MethodChannel? = null
    private var downloadChannel: MethodChannel? = null
    private val mainHandler = Handler(Looper.getMainLooper())
    private var volumeReceiverRegistered = false
    private var pendingNavigationAction: String? = null

    private val volumeReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action != VOLUME_CHANGED_ACTION) return
            val streamType = intent.getIntExtra("android.media.EXTRA_VOLUME_STREAM_TYPE", -1)
            if (streamType == -1 || streamType == AudioManager.STREAM_MUSIC) {
                notifySystemVolumeToFlutter()
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            window.setDecorFitsSystemWindows(false)
        }
        val lp = window.attributes
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            lp.layoutInDisplayCutoutMode =
                WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            lp.layoutInDisplayCutoutMode =
                WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
        }
        window.attributes = lp
        requestNotificationPermissionIfNeeded()
        captureIntentNavigationAction(intent)
    }

    override fun onStart() {
        super.onStart()
        registerVolumeReceiver()
    }

    override fun onStop() {
        unregisterVolumeReceiver()
        super.onStop()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        captureIntentNavigationAction(intent)
        dispatchPendingNavigationIfReady()
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        val code = event.keyCode
        if (code == KeyEvent.KEYCODE_VOLUME_UP ||
            code == KeyEvent.KEYCODE_VOLUME_DOWN ||
            code == KeyEvent.KEYCODE_VOLUME_MUTE
        ) {
            mainHandler.postDelayed({
                notifySystemVolumeToFlutter()
            }, 35L)
        }
        return super.dispatchKeyEvent(event)
    }

    override fun configureFlutterEngine(flutterEngine: FlutterEngine) {
        super.configureFlutterEngine(flutterEngine)
        val messenger = flutterEngine.dartExecutor.binaryMessenger

        deviceChannel = MethodChannel(messenger, DEVICE_CONTROLS_CHANNEL).apply {
            setMethodCallHandler { call, result ->
                when (call.method) {
                    "getBrightness" -> {
                        val lp = window.attributes
                        var b = lp.screenBrightness
                        if (b < 0f) {
                            val sys = try {
                                Settings.System.getInt(
                                    contentResolver,
                                    Settings.System.SCREEN_BRIGHTNESS,
                                    128
                                )
                            } catch (_: Exception) {
                                128
                            }
                            b = (sys / 255f).coerceIn(0.05f, 1.0f)
                        }
                        result.success(b.toDouble())
                    }

                    "setBrightness" -> {
                        val value = (call.argument<Double>("value") ?: 0.5)
                            .toFloat()
                            .coerceIn(0.01f, 1.0f)
                        val lp = window.attributes
                        lp.screenBrightness = value
                        window.attributes = lp
                        result.success(true)
                    }

                    "getVolume" -> {
                        result.success(readCurrentStreamVolumeFraction())
                    }

                    "setVolume" -> {
                        val am =
                            getSystemService(Context.AUDIO_SERVICE) as AudioManager
                        val max =
                            am.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
                                .coerceAtLeast(1)
                        val value =
                            (call.argument<Double>("value") ?: 0.5).coerceIn(0.0, 1.0)
                        val target = round(value * max).toInt().coerceIn(0, max)
                        am.setStreamVolume(AudioManager.STREAM_MUSIC, target, 0)
                        result.success(true)
                    }

                    "moveTaskToBack" -> {
                        moveTaskToBack(true)
                        result.success(true)
                    }

                    "consumePendingNavigation" -> {
                        val action = pendingNavigationAction
                        pendingNavigationAction = null
                        result.success(action)
                    }

                    "openExternalUrl" -> {
                        val url = call.argument<String>("url")?.trim().orEmpty()
                        if (url.isEmpty()) {
                            result.success(false)
                        } else {
                            val opened = try {
                                val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                                    flags = Intent.FLAG_ACTIVITY_NEW_TASK
                                }
                                startActivity(intent)
                                true
                            } catch (_: Exception) {
                                false
                            }
                            result.success(opened)
                        }
                    }

                    else -> result.notImplemented()
                }
            }
        }

        musicChannel = MethodChannel(messenger, MUSIC_SERVICE_CHANNEL).apply {
            setMethodCallHandler { call, result ->
                when (call.method) {
                    "playQueue" -> {
                        val tracksJson = call.argument<String>("tracksJson") ?: "[]"
                        val index = call.argument<Int>("index") ?: 0
                        startMusicService(
                            MusicPlaybackService.ACTION_PLAY_QUEUE,
                            foreground = true
                        ) {
                            putExtra(MusicPlaybackService.EXTRA_TRACKS_JSON, tracksJson)
                            putExtra(MusicPlaybackService.EXTRA_INDEX, index)
                        }
                        result.success(true)
                    }

                    "appendQueue" -> {
                        val tracksJson = call.argument<String>("tracksJson") ?: "[]"
                        startMusicService(
                            MusicPlaybackService.ACTION_APPEND_QUEUE,
                            foreground = false
                        ) {
                            putExtra(MusicPlaybackService.EXTRA_TRACKS_JSON, tracksJson)
                        }
                        result.success(true)
                    }

                    "playTrackAt" -> {
                        val index = call.argument<Int>("index") ?: 0
                        startMusicService(
                            MusicPlaybackService.ACTION_PLAY_AT,
                            foreground = true
                        ) {
                            putExtra(MusicPlaybackService.EXTRA_INDEX, index)
                        }
                        result.success(true)
                    }

                    "togglePlayPause" -> {
                        val isActive = MusicPlaybackService.latestSnapshot["isActive"] == true
                        startMusicService(
                            MusicPlaybackService.ACTION_TOGGLE_PLAY,
                            foreground = isActive
                        )
                        result.success(true)
                    }

                    "playNext" -> {
                        val isActive = MusicPlaybackService.latestSnapshot["isActive"] == true
                        startMusicService(
                            MusicPlaybackService.ACTION_NEXT,
                            foreground = isActive
                        )
                        result.success(true)
                    }

                    "playPrevious" -> {
                        val isActive = MusicPlaybackService.latestSnapshot["isActive"] == true
                        startMusicService(
                            MusicPlaybackService.ACTION_PREV,
                            foreground = isActive
                        )
                        result.success(true)
                    }

                    "seekTo" -> {
                        val posMs = (call.argument<Number>("positionMs") ?: 0).toLong()
                        startMusicService(
                            MusicPlaybackService.ACTION_SEEK,
                            foreground = false
                        ) {
                            putExtra(MusicPlaybackService.EXTRA_POSITION_MS, posMs)
                        }
                        result.success(true)
                    }

                    "setShuffle" -> {
                        val flag = call.argument<Boolean>("value") ?: false
                        startMusicService(
                            MusicPlaybackService.ACTION_SET_SHUFFLE,
                            foreground = false
                        ) {
                            putExtra(MusicPlaybackService.EXTRA_FLAG, flag)
                        }
                        result.success(true)
                    }

                    "setRepeatOne" -> {
                        val flag = call.argument<Boolean>("value") ?: false
                        startMusicService(
                            MusicPlaybackService.ACTION_SET_REPEAT,
                            foreground = false
                        ) {
                            putExtra(MusicPlaybackService.EXTRA_FLAG, flag)
                        }
                        result.success(true)
                    }

                    "stopAndDismiss" -> {
                        startMusicService(
                            MusicPlaybackService.ACTION_STOP_DISMISS,
                            foreground = false
                        )
                        result.success(true)
                    }

                    "getState" -> {
                        result.success(MusicPlaybackService.latestSnapshot)
                    }

                    else -> result.notImplemented()
                }
            }
        }

        MusicPlaybackService.stateListener = { snapshot ->
            mainHandler.post {
                musicChannel?.invokeMethod("onPlaybackStateChanged", snapshot)
            }
        }

        downloadChannel = MethodChannel(messenger, DOWNLOAD_SERVICE_CHANNEL).apply {
            setMethodCallHandler { call, result ->
                when (call.method) {
                    "enqueueTask" -> {
                        val taskJson = call.argument<String>("taskJson") ?: "{}"
                        startDownloadService(
                            DownloadForegroundService.ACTION_ENQUEUE,
                            foreground = true
                        ) {
                            putExtra(DownloadForegroundService.EXTRA_TASK_JSON, taskJson)
                        }
                        result.success(true)
                    }

                    "updateEpisodeUrls" -> {
                        val taskId = call.argument<String>("taskId") ?: ""
                        val episodesJson = call.argument<String>("episodesJson") ?: "[]"
                        startDownloadService(
                            DownloadForegroundService.ACTION_UPDATE_URLS,
                            foreground = false
                        ) {
                            putExtra(DownloadForegroundService.EXTRA_TASK_ID, taskId)
                            putExtra(DownloadForegroundService.EXTRA_EPISODES_JSON, episodesJson)
                        }
                        result.success(true)
                    }

                    "pauseTask" -> {
                        val taskId = call.argument<String>("taskId") ?: ""
                        startDownloadService(
                            DownloadForegroundService.ACTION_PAUSE,
                            foreground = false
                        ) {
                            putExtra(DownloadForegroundService.EXTRA_TASK_ID, taskId)
                        }
                        result.success(true)
                    }

                    "resumeTask" -> {
                        val taskId = call.argument<String>("taskId") ?: ""
                        startDownloadService(
                            DownloadForegroundService.ACTION_RESUME,
                            foreground = true
                        ) {
                            putExtra(DownloadForegroundService.EXTRA_TASK_ID, taskId)
                        }
                        result.success(true)
                    }

                    "removeTask" -> {
                        val taskId = call.argument<String>("taskId") ?: ""
                        startDownloadService(
                            DownloadForegroundService.ACTION_REMOVE,
                            foreground = false
                        ) {
                            putExtra(DownloadForegroundService.EXTRA_TASK_ID, taskId)
                        }
                        result.success(true)
                    }

                    "getTasks" -> {
                        result.success(DownloadForegroundService.readTasksSnapshot(this@MainActivity))
                    }

                    else -> result.notImplemented()
                }
            }
        }

        DownloadForegroundService.tasksListener = { tasks ->
            mainHandler.post {
                downloadChannel?.invokeMethod("onTasksChanged", tasks)
            }
        }

        dispatchPendingNavigationIfReady()
    }

    private fun requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) !=
                PackageManager.PERMISSION_GRANTED
            ) {
                requestPermissions(
                    arrayOf(Manifest.permission.POST_NOTIFICATIONS),
                    REQ_POST_NOTIFICATIONS
                )
            }
        }
    }

    private fun captureIntentNavigationAction(intent: Intent?) {
        when (intent?.action) {
            MusicPlaybackService.ACTION_OPEN_PLAYER -> {
                pendingNavigationAction = "openMusicPlayer"
            }
            DownloadForegroundService.ACTION_OPEN_DOWNLOADS -> {
                pendingNavigationAction = "openDownloads"
            }
        }
    }

    private fun dispatchPendingNavigationIfReady() {
        val action = pendingNavigationAction ?: return
        val ch = deviceChannel ?: return
        pendingNavigationAction = null
        mainHandler.post {
            ch.invokeMethod("onNavigateIntent", action)
        }
    }

    private fun readCurrentStreamVolumeFraction(): Double {
        val am = getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
        val cur = am.getStreamVolume(AudioManager.STREAM_MUSIC)
        return cur.toDouble() / max.toDouble()
    }

    private fun notifySystemVolumeToFlutter() {
        val fraction = readCurrentStreamVolumeFraction()
        mainHandler.post {
            deviceChannel?.invokeMethod("onSystemVolumeChanged", fraction)
        }
    }

    private fun registerVolumeReceiver() {
        if (volumeReceiverRegistered) return
        val filter = IntentFilter(VOLUME_CHANGED_ACTION)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(volumeReceiver, filter, Context.RECEIVER_EXPORTED)
        } else {
            registerReceiver(volumeReceiver, filter)
        }
        volumeReceiverRegistered = true
    }

    private fun unregisterVolumeReceiver() {
        if (!volumeReceiverRegistered) return
        try {
            unregisterReceiver(volumeReceiver)
        } catch (_: Exception) {}
        volumeReceiverRegistered = false
    }

    private fun startMusicService(
        action: String,
        foreground: Boolean,
        configure: Intent.() -> Unit = {},
    ) {
        val intent = Intent(this, MusicPlaybackService::class.java).apply {
            this.action = action
            configure()
        }
        try {
            if (foreground && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                startForegroundService(intent)
            } else {
                startService(intent)
            }
        } catch (_: Exception) {}
    }

    private fun startDownloadService(
        action: String,
        foreground: Boolean,
        configure: Intent.() -> Unit = {},
    ) {
        val intent = Intent(this, DownloadForegroundService::class.java).apply {
            this.action = action
            configure()
        }
        try {
            if (foreground && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                startForegroundService(intent)
            } else {
                startService(intent)
            }
        } catch (_: Exception) {}
    }
}
