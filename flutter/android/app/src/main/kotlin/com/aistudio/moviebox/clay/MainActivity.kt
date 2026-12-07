package com.aistudio.moviebox.clay

import android.content.Context
import android.media.AudioManager
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.WindowManager
import io.flutter.embedding.android.FlutterActivity
import io.flutter.embedding.engine.FlutterEngine
import io.flutter.plugin.common.MethodChannel
import kotlin.math.round

class MainActivity : FlutterActivity() {
    companion object {
        private const val DEVICE_CONTROLS_CHANNEL =
            "com.aistudio.moviebox.clay/device_controls"
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            window.attributes.layoutInDisplayCutoutMode =
                WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            window.attributes.layoutInDisplayCutoutMode =
                WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
        }
    }

    override fun configureFlutterEngine(flutterEngine: FlutterEngine) {
        super.configureFlutterEngine(flutterEngine)
        MethodChannel(
            flutterEngine.dartExecutor.binaryMessenger,
            DEVICE_CONTROLS_CHANNEL
        ).setMethodCallHandler { call, result ->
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
                    val am =
                        getSystemService(Context.AUDIO_SERVICE) as AudioManager
                    val max =
                        am.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
                            .coerceAtLeast(1)
                    val cur = am.getStreamVolume(AudioManager.STREAM_MUSIC)
                    result.success(cur.toDouble() / max.toDouble())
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

                else -> result.notImplemented()
            }
        }
    }
}
