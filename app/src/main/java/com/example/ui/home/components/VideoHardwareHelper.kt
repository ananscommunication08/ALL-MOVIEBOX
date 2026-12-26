package com.example.ui.home.components

import android.media.MediaCodecInfo
import android.media.MediaCodecList
import android.os.Build
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.mediacodec.MediaCodecInfo as Media3CodecInfo
import androidx.media3.exoplayer.mediacodec.MediaCodecSelector
import java.util.Locale

object VideoHardwareHelper {

    fun codecPriority(codecName: String): Int {
        val lower = codecName.lowercase(Locale.ROOT)
        return when {
            lower.contains("avc") || lower.contains("264") -> 0
            lower.contains("hevc") || lower.contains("265") || lower.contains("hvc") -> 2
            lower.contains("vp9") || lower.contains("av1") || lower.contains("av01") -> 3
            else -> 1
        }
    }

    fun isSoftwareDecoderName(decoderName: String?): Boolean {
        if (decoderName.isNullOrBlank()) return false
        val lower = decoderName.lowercase(Locale.ROOT)
        return lower.startsWith("c2.android.") ||
            lower.startsWith("omx.google.") ||
            lower.contains(".sw.") ||
            lower.contains("software") ||
            lower.contains("ffmpeg") ||
            lower.contains("libvpx") ||
            lower.contains("libdav1d")
    }

    private fun isSystemHardwareCodec(info: MediaCodecInfo): Boolean {
        if (info.isEncoder) return false
        val lowerName = info.name.lowercase(Locale.ROOT)
        if (isSoftwareDecoderName(lowerName)) return false
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            info.isHardwareAccelerated && !info.isSoftwareOnly
        } else {
            true
        }
    }

    private fun mimeTypesForCodecHint(codecHint: String): List<String> {
        val lower = codecHint.lowercase(Locale.ROOT)
        return when {
            lower.contains("hevc") || lower.contains("265") || lower.contains("hvc") ->
                listOf("video/hevc")
            lower.contains("av1") || lower.contains("av01") ->
                listOf("video/av01")
            lower.contains("vp9") ->
                listOf("video/x-vnd.on2.vp9")
            lower.contains("avc") || lower.contains("264") ->
                listOf("video/avc")
            else ->
                listOf("video/avc", "video/hevc")
        }
    }

    @Volatile
    private var cachedRegularCodecs: Array<MediaCodecInfo>? = null

    private fun getRegularCodecs(): Array<MediaCodecInfo> {
        cachedRegularCodecs?.let { return it }
        return try {
            val list = MediaCodecList(MediaCodecList.REGULAR_CODECS).codecInfos
            cachedRegularCodecs = list
            list
        } catch (_: Throwable) {
            emptyArray()
        }
    }

    fun isOemHardwareDecoderName(decoderName: String?): Boolean {
        if (decoderName.isNullOrBlank()) return false
        val lower = decoderName.lowercase(Locale.ROOT)
        return lower.contains("qti") ||
            lower.contains("qualcomm") ||
            lower.contains("mtk") ||
            lower.contains("mediatek") ||
            lower.contains("exynos") ||
            lower.contains("samsung") ||
            lower.contains("hisilicon") ||
            lower.contains("kirin") ||
            lower.contains("unisoc") ||
            lower.contains("sprd") ||
            lower.contains("amlogic") ||
            lower.contains("realtek") ||
            lower.contains("broadcom") ||
            lower.contains("nvidia")
    }

    /**
     * Checks whether this device exposes a real hardware MediaCodec decoder
     * capable of decoding the requested short-side height (e.g. 1440, 2160, 4320).
     * When codecHint is unknown/blank, requires hardware support for both AVC and HEVC
     * so unknown 4K HEVC streams never slip through on AVC-only 4K chipsets.
     */
    fun isHardwareHeightSupported(shortSideHeight: Int, codecHint: String = ""): Boolean {
        if (shortSideHeight <= 1080) return true
        val width = ((shortSideHeight * 16) / 9).coerceAtLeast(shortSideHeight)
        val targetMimes = mimeTypesForCodecHint(codecHint)
        val codecs = getRegularCodecs()
        if (codecs.isEmpty()) return true
        for (targetMime in targetMimes) {
            var mimeSupported = false
            for (info in codecs) {
                if (!isSystemHardwareCodec(info)) continue
                for (mime in info.supportedTypes) {
                    if (!mime.equals(targetMime, ignoreCase = true)) continue
                    try {
                        val caps = info.getCapabilitiesForType(mime).videoCapabilities ?: continue
                        if ((caps.isSizeSupported(width, shortSideHeight) &&
                                caps.areSizeAndRateSupported(width, shortSideHeight, 30.0)) ||
                            (caps.isSizeSupported(shortSideHeight, width) &&
                                caps.areSizeAndRateSupported(shortSideHeight, width, 30.0))
                        ) {
                            mimeSupported = true
                            break
                        }
                    } catch (_: Throwable) {}
                }
                if (mimeSupported) break
            }
            if (!mimeSupported) return false
        }
        return true
    }

    /**
     * Explicitly sorts OEM hardware MediaCodec decoders ahead of generic hardware wrappers,
     * and keeps CPU software decoders strictly last so >1080p playback never silently stalls.
     */
    @OptIn(UnstableApi::class)
    fun buildHardwareFirstCodecSelector(): MediaCodecSelector {
        return MediaCodecSelector { mimeType, requiresSecureDecoder, requiresTunnelingDecoder ->
            val defaultList = MediaCodecSelector.DEFAULT.getDecoderInfos(
                mimeType,
                requiresSecureDecoder,
                requiresTunnelingDecoder
            )
            if (mimeType == null || !mimeType.startsWith("video/") || defaultList.size <= 1) {
                return@MediaCodecSelector defaultList
            }
            val oemHardware = ArrayList<Media3CodecInfo>(defaultList.size)
            val otherHardware = ArrayList<Media3CodecInfo>(defaultList.size)
            val softwareRest = ArrayList<Media3CodecInfo>(defaultList.size)
            for (info in defaultList) {
                val isSoftware = info.softwareOnly ||
                    !info.hardwareAccelerated ||
                    isSoftwareDecoderName(info.name)
                if (isSoftware) {
                    softwareRest.add(info)
                } else if (isOemHardwareDecoderName(info.name)) {
                    oemHardware.add(info)
                } else {
                    otherHardware.add(info)
                }
            }
            if (oemHardware.isEmpty() && otherHardware.isEmpty()) {
                defaultList
            } else {
                val combined = ArrayList<Media3CodecInfo>(defaultList.size)
                combined.addAll(oemHardware)
                combined.addAll(otherHardware)
                combined.addAll(softwareRest)
                combined
            }
        }
    }
}
