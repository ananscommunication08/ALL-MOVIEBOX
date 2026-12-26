package com.aistudio.moviebox.clayplayer;

import android.content.Context;
import android.media.MediaCodec;
import android.media.MediaCodecList;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.view.SurfaceView;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.OptIn;
import androidx.media3.common.AudioAttributes;
import androidx.media3.common.C;
import androidx.media3.common.Format;
import androidx.media3.common.MediaItem;
import androidx.media3.common.PlaybackException;
import androidx.media3.common.Player;
import androidx.media3.common.Tracks;
import androidx.media3.common.VideoSize;
import androidx.media3.common.util.UnstableApi;
import androidx.media3.datasource.DataSource;
import androidx.media3.datasource.DefaultDataSource;
import androidx.media3.datasource.DefaultHttpDataSource;
import androidx.media3.exoplayer.DefaultLoadControl;
import androidx.media3.exoplayer.DefaultRenderersFactory;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.media3.exoplayer.analytics.AnalyticsListener;
import androidx.media3.exoplayer.mediacodec.MediaCodecInfo;
import androidx.media3.exoplayer.mediacodec.MediaCodecSelector;
import androidx.media3.exoplayer.source.MediaSource;
import androidx.media3.exoplayer.source.ProgressiveMediaSource;
import androidx.media3.exoplayer.dash.DashMediaSource;
import androidx.media3.exoplayer.hls.HlsMediaSource;
import androidx.media3.exoplayer.smoothstreaming.SsMediaSource;
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector;
import androidx.media3.extractor.DefaultExtractorsFactory;
import androidx.media3.extractor.mp4.Mp4Extractor;
import io.flutter.plugin.common.BinaryMessenger;
import io.flutter.plugin.common.EventChannel;
import io.flutter.view.TextureRegistry;
import java.io.File;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

@OptIn(markerClass = UnstableApi.class)
final class ClayExoInstance implements EventChannel.StreamHandler, Player.Listener {
    private static final String DEFAULT_USER_AGENT =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 "
                    + "(KHTML, like Gecko) Chrome/152.0.0.0 Safari/537.36";

    private final Context context;
    private final long playerId;
    private final boolean usePlatformView;
    private final ExoPlayer exoPlayer;
    private final DefaultTrackSelector trackSelector;
    private final EventChannel eventChannel;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final MediaSource mediaSource;
    private final List<Map<String, Object>> pendingEvents = new ArrayList<>();
    @NonNull
    private final Runnable keepScreenOnChangedCallback;

    @Nullable
    private TextureRegistry.SurfaceProducer surfaceProducer;
    @Nullable
    private SurfaceView attachedSurfaceView;
    @Nullable
    private EventChannel.EventSink eventSink;

    private boolean isDisposed = false;
    private boolean isPrepared = false;
    private boolean initializedSent = false;
    private boolean isAdaptiveStream = false;
    private boolean hardwareLagReported = false;
    private int activeVideoShortSide = 0;
    private int cumulativeDroppedFrames = 0;
    private long cumulativeDropElapsedMs = 0L;
    private long cumulativeProcessingOffsetUs = 0L;
    private int cumulativeProcessingFrames = 0;
    private String activeVideoDecoderName = "";
    private List<Integer> lastEmittedVideoTracks = new ArrayList<>();

    private final Runnable progressTicker = new Runnable() {
        @Override
        public void run() {
            if (isDisposed) {
                return;
            }
            emitPlaybackState();
            if (exoPlayer.isPlaying() || exoPlayer.getPlaybackState() == Player.STATE_BUFFERING) {
                mainHandler.postDelayed(this, 250L);
            }
        }
    };

    ClayExoInstance(
            @NonNull Context context,
            @NonNull BinaryMessenger messenger,
            @NonNull TextureRegistry textureRegistry,
            long playerId,
            @NonNull String url,
            @NonNull String formatHint,
            @NonNull Map<String, String> headers,
            boolean usePlatformView,
            boolean preferSoftwareDecoder,
            int preferredMaxHeight,
            @NonNull Runnable keepScreenOnChangedCallback) {
        this.context = context.getApplicationContext();
        this.playerId = playerId;
        this.usePlatformView = usePlatformView;
        this.keepScreenOnChangedCallback = keepScreenOnChangedCallback;

        String lowerFmt = formatHint.toLowerCase(Locale.ROOT);
        String lowerUrl = url.toLowerCase(Locale.ROOT);
        this.isAdaptiveStream = lowerFmt.contains("dash")
                || lowerFmt.contains("hls")
                || lowerFmt.contains("smooth")
                || lowerUrl.contains(".mpd")
                || lowerUrl.contains(".m3u8")
                || lowerUrl.contains(".ism");

        DefaultRenderersFactory renderersFactory = new DefaultRenderersFactory(this.context)
                .setEnableDecoderFallback(true)
                .forceEnableMediaCodecAsynchronousQueueing()
                .setAllowedVideoJoiningTimeMs(5_000L)
                .setExtensionRendererMode(DefaultRenderersFactory.EXTENSION_RENDERER_MODE_OFF)
                .setMediaCodecSelector(buildCodecSelector(preferSoftwareDecoder));

        this.trackSelector = new DefaultTrackSelector(this.context);
        DefaultTrackSelector.Parameters.Builder paramsBuilder = this.trackSelector.buildUponParameters()
                .setMaxVideoFrameRate(Integer.MAX_VALUE)
                .setMaxVideoBitrate(Integer.MAX_VALUE)
                .setExceedVideoConstraintsIfNecessary(true)
                .setExceedRendererCapabilitiesIfNecessary(true);
        int cappedMaxHeight = this.isAdaptiveStream
                ? ((preferredMaxHeight > 0 && preferredMaxHeight <= 1080) ? preferredMaxHeight : 1080)
                : preferredMaxHeight;
        if (cappedMaxHeight > 0) {
            int maxBox = maxBoxSizeForShortSide(cappedMaxHeight);
            paramsBuilder
                    .setMaxVideoSize(maxBox, maxBox)
                    .setMinVideoSize(0, 0);
        } else {
            paramsBuilder
                    .setMaxVideoSize(Integer.MAX_VALUE, Integer.MAX_VALUE)
                    .setMinVideoSize(0, 0);
        }
        this.trackSelector.setParameters(paramsBuilder.build());

        DefaultLoadControl loadControl = new DefaultLoadControl.Builder()
                .setBufferDurationsMs(
                        15_000, // minBufferMs for smooth high-bitrate >1080p playback
                        50_000, // maxBufferMs
                        1_000,  // bufferForPlaybackMs (fast play start)
                        2_500   // bufferForPlaybackAfterRebufferMs
                )
                .setTargetBufferBytes(128 * 1024 * 1024)
                .setBackBuffer(10_000, true)
                .setPrioritizeTimeOverSizeThresholds(false)
                .build();

        AudioAttributes audioAttributes = new AudioAttributes.Builder()
                .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
                .setUsage(C.USAGE_MEDIA)
                .build();

        this.exoPlayer = new ExoPlayer.Builder(this.context, renderersFactory)
                .setTrackSelector(this.trackSelector)
                .setLoadControl(loadControl)
                .setAudioAttributes(audioAttributes, true)
                .setVideoScalingMode(C.VIDEO_SCALING_MODE_SCALE_TO_FIT)
                .setVideoChangeFrameRateStrategy(C.VIDEO_CHANGE_FRAME_RATE_STRATEGY_ONLY_IF_SEAMLESS)
                .setHandleAudioBecomingNoisy(true)
                .setWakeMode(C.WAKE_MODE_NETWORK)
                .build();
        this.exoPlayer.setPlayWhenReady(false);

        if (!usePlatformView) {
            this.surfaceProducer = textureRegistry.createSurfaceProducer();
            this.surfaceProducer.setCallback(new TextureRegistry.SurfaceProducer.Callback() {
                @Override
                public void onSurfaceAvailable() {
                    if (!isDisposed && surfaceProducer != null) {
                        exoPlayer.setVideoSurface(surfaceProducer.getSurface());
                    }
                }

                @Override
                public void onSurfaceCleanup() {
                    if (!isDisposed) {
                        exoPlayer.clearVideoSurface();
                    }
                }
            });
            this.exoPlayer.setVideoSurface(this.surfaceProducer.getSurface());
        }

        this.exoPlayer.addListener(this);
        this.exoPlayer.addAnalyticsListener(new AnalyticsListener() {
            @Override
            public void onVideoDecoderInitialized(
                    @NonNull EventTime eventTime,
                    @NonNull String decoderName,
                    long initializedTimestampMs,
                    long initializationDurationMs) {
                if (isDisposed) {
                    return;
                }
                activeVideoDecoderName = decoderName;
                if (isSoftwareDecoderName(decoderName) && activeVideoShortSide > 1080) {
                    emitHardwareLag("software_decoder", decoderName);
                }
            }

            @Override
            public void onDroppedVideoFrames(
                    @NonNull EventTime eventTime,
                    int droppedFrames,
                    long elapsedMs) {
                if (isDisposed || droppedFrames <= 0) {
                    return;
                }
                Format fmt = exoPlayer.getVideoFormat();
                if (fmt != null && fmt.width > 0 && fmt.height > 0) {
                    activeVideoShortSide = Math.min(fmt.width, fmt.height);
                }
                long safeElapsed = Math.max(1L, elapsedMs);
                double instantDropRateFps = (droppedFrames * 1000.0) / safeElapsed;
                cumulativeDroppedFrames += droppedFrames;
                cumulativeDropElapsedMs += safeElapsed;
                double cumulativeDropRateFps =
                        (cumulativeDroppedFrames * 1000.0) / Math.max(1L, cumulativeDropElapsedMs);
                if (activeVideoShortSide > 1080
                        && ((droppedFrames >= 5 && instantDropRateFps >= 3.5)
                            || (cumulativeDroppedFrames >= 10 && cumulativeDropRateFps >= 3.5))) {
                    cumulativeDroppedFrames = 0;
                    cumulativeDropElapsedMs = 0L;
                    emitHardwareLag("dropped_frames", activeVideoDecoderName);
                } else if (cumulativeDropElapsedMs > 8_000L) {
                    cumulativeDroppedFrames = 0;
                    cumulativeDropElapsedMs = 0L;
                }
            }

            @Override
            public void onVideoFrameProcessingOffset(
                    @NonNull EventTime eventTime,
                    long totalProcessingOffsetUs,
                    int frameCount) {
                if (isDisposed || frameCount <= 0) {
                    return;
                }
                Format fmt = exoPlayer.getVideoFormat();
                if (fmt != null && fmt.width > 0 && fmt.height > 0) {
                    activeVideoShortSide = Math.min(fmt.width, fmt.height);
                }
                if (activeVideoShortSide <= 1080) {
                    cumulativeProcessingOffsetUs = 0L;
                    cumulativeProcessingFrames = 0;
                    return;
                }
                cumulativeProcessingOffsetUs += Math.max(0L, totalProcessingOffsetUs);
                cumulativeProcessingFrames += frameCount;
                if (cumulativeProcessingFrames >= 8) {
                    long avgUs = cumulativeProcessingOffsetUs / cumulativeProcessingFrames;
                    cumulativeProcessingOffsetUs = 0L;
                    cumulativeProcessingFrames = 0;
                    // > 38ms average decode/render offset means device cannot sustain 25-30fps >1080p smoothly.
                    if (avgUs > 38_000L) {
                        emitHardwareLag("slow_decoder", activeVideoDecoderName);
                    }
                }
            }
        });
        this.mediaSource = buildMediaSource(url, formatHint, headers);

        this.eventChannel = new EventChannel(
                messenger,
                "com.aistudio.moviebox.clayplayer/events_" + playerId);
        this.eventChannel.setStreamHandler(this);
    }

    long getPlayerId() {
        return playerId;
    }

    long getTextureId() {
        return surfaceProducer != null ? surfaceProducer.id() : -1L;
    }

    void prepare() {
        if (isDisposed || isPrepared) {
            return;
        }
        isPrepared = true;
        exoPlayer.setMediaSource(mediaSource);
        exoPlayer.prepare();
    }

    void play() {
        if (isDisposed) {
            return;
        }
        exoPlayer.setPlayWhenReady(true);
        exoPlayer.play();
        notifyKeepScreenOnChanged();
        scheduleTicker();
        emitPlaybackState();
    }

    void pause() {
        if (isDisposed) {
            return;
        }
        exoPlayer.pause();
        mainHandler.removeCallbacks(progressTicker);
        notifyKeepScreenOnChanged();
        emitPlaybackState();
    }

    void seekTo(long positionMs) {
        if (isDisposed) {
            return;
        }
        exoPlayer.seekTo(Math.max(0L, positionMs));
        emitPlaybackState();
    }

    void setVolume(double volume) {
        if (isDisposed) {
            return;
        }
        float clamped = (float) Math.max(0.0, Math.min(1.0, volume));
        exoPlayer.setVolume(clamped);
    }

    void setPlaybackSpeed(double speed) {
        if (isDisposed) {
            return;
        }
        float clamped = (float) Math.max(0.25, Math.min(4.0, speed));
        exoPlayer.setPlaybackSpeed(clamped);
    }

    private static int maxBoxSizeForShortSide(int shortSide) {
        if (shortSide >= 1000) return 2160; // Allows 1920x1080 & 1080x1920, blocks 1440p/4K/8K
        if (shortSide >= 700) return 1400;  // Allows 1280x720 & 720x1280
        if (shortSide >= 500) return 1024;  // Allows 960x540 & 540x960
        if (shortSide >= 440) return 900;   // Allows 854x480 & 480x854
        if (shortSide >= 300) return 680;   // Allows 640x360 & 360x640
        return Math.max(480, shortSide * 2);
    }

    void setPreferredVideoHeight(int maxHeight) {
        if (isDisposed) {
            return;
        }
        DefaultTrackSelector.Parameters.Builder builder = trackSelector.buildUponParameters()
                .setMaxVideoFrameRate(Integer.MAX_VALUE)
                .setMaxVideoBitrate(Integer.MAX_VALUE)
                .setExceedVideoConstraintsIfNecessary(true)
                .setExceedRendererCapabilitiesIfNecessary(true);
        int cappedMaxHeight = this.isAdaptiveStream
                ? ((maxHeight > 0 && maxHeight <= 1080) ? maxHeight : 1080)
                : maxHeight;
        if (cappedMaxHeight > 0) {
            int maxBox = maxBoxSizeForShortSide(cappedMaxHeight);
            builder
                    .setMaxVideoSize(maxBox, maxBox)
                    .setMinVideoSize(0, 0);
        } else {
            builder
                    .setMaxVideoSize(Integer.MAX_VALUE, Integer.MAX_VALUE)
                    .setMinVideoSize(0, 0);
        }
        trackSelector.setParameters(builder.build());
    }

    void attachSurfaceView(@NonNull SurfaceView surfaceView) {
        if (isDisposed) {
            return;
        }
        this.attachedSurfaceView = surfaceView;
        exoPlayer.setVideoSurfaceView(surfaceView);
    }

    void detachSurfaceView(@NonNull SurfaceView surfaceView) {
        if (this.attachedSurfaceView == surfaceView) {
            this.attachedSurfaceView = null;
            if (!isDisposed) {
                exoPlayer.clearVideoSurfaceView(surfaceView);
            }
        }
    }

    void dispose() {
        if (isDisposed) {
            return;
        }
        isDisposed = true;
        mainHandler.removeCallbacks(progressTicker);
        exoPlayer.removeListener(this);
        if (attachedSurfaceView != null) {
            exoPlayer.clearVideoSurfaceView(attachedSurfaceView);
            attachedSurfaceView = null;
        }
        exoPlayer.clearVideoSurface();
        exoPlayer.release();
        if (surfaceProducer != null) {
            surfaceProducer.release();
            surfaceProducer = null;
        }
        eventChannel.setStreamHandler(null);
        eventSink = null;
        pendingEvents.clear();
        notifyKeepScreenOnChanged();
    }

    boolean shouldKeepScreenOn() {
        if (isDisposed) {
            return false;
        }
        int state = exoPlayer.getPlaybackState();
        return exoPlayer.isPlaying()
                || (exoPlayer.getPlayWhenReady()
                    && (state == Player.STATE_BUFFERING || state == Player.STATE_READY));
    }

    private void notifyKeepScreenOnChanged() {
        keepScreenOnChangedCallback.run();
    }

    @Override
    public void onListen(Object arguments, EventChannel.EventSink events) {
        this.eventSink = events;
        if (!pendingEvents.isEmpty()) {
            List<Map<String, Object>> copy = new ArrayList<>(pendingEvents);
            pendingEvents.clear();
            for (Map<String, Object> evt : copy) {
                events.success(evt);
            }
        }
    }

    @Override
    public void onCancel(Object arguments) {
        this.eventSink = null;
    }

    @Override
    public void onPlaybackStateChanged(int playbackState) {
        if (isDisposed) {
            return;
        }
        if (playbackState == Player.STATE_READY && !initializedSent) {
            initializedSent = true;
            emitInitializedEvent();
        }
        if (playbackState == Player.STATE_BUFFERING || exoPlayer.isPlaying()) {
            scheduleTicker();
        } else {
            mainHandler.removeCallbacks(progressTicker);
        }
        notifyKeepScreenOnChanged();
        emitPlaybackState();
    }

    @Override
    public void onIsPlayingChanged(boolean isPlaying) {
        if (isDisposed) {
            return;
        }
        if (isPlaying) {
            scheduleTicker();
        } else {
            mainHandler.removeCallbacks(progressTicker);
        }
        notifyKeepScreenOnChanged();
        emitPlaybackState();
    }

    @Override
    public void onVideoSizeChanged(@NonNull VideoSize videoSize) {
        if (isDisposed) {
            return;
        }
        int effW = effectiveWidth(videoSize);
        int effH = effectiveHeight(videoSize);
        if (effW > 0 && effH > 0) {
            activeVideoShortSide = Math.min(effW, effH);
            if (activeVideoShortSide > 1080) {
                if (isSoftwareDecoderName(activeVideoDecoderName)) {
                    emitHardwareLag("software_decoder", activeVideoDecoderName);
                } else if (!isHardwareHeightSupported(activeVideoShortSide)) {
                    emitHardwareLag("unsupported_hardware", activeVideoDecoderName);
                }
            }
        }
        if (!usePlatformView && surfaceProducer != null && effW > 0 && effH > 0) {
            applyCappedTextureSize(effW, effH);
        }
        if (initializedSent && effW > 0 && effH > 0) {
            Map<String, Object> evt = new HashMap<>();
            evt.put("event", "videoSize");
            evt.put("width", effW);
            evt.put("height", effH);
            sendEvent(evt);
        }
    }

    @Override
    public void onTracksChanged(@NonNull Tracks tracks) {
        if (isDisposed || !initializedSent) {
            return;
        }
        List<Integer> heights = extractVideoTrackHeights(tracks);
        if (!heights.isEmpty() && !heights.equals(lastEmittedVideoTracks)) {
            lastEmittedVideoTracks = new ArrayList<>(heights);
            Map<String, Object> evt = new HashMap<>();
            evt.put("event", "videoTracks");
            evt.put("heights", heights);
            sendEvent(evt);
        }
    }

    @Override
    public void onPlayerError(@NonNull PlaybackException error) {
        if (isDisposed) {
            return;
        }
        mainHandler.removeCallbacks(progressTicker);
        notifyKeepScreenOnChanged();
        boolean isDecoderError = isDecoderFailure(error);
        Map<String, Object> evt = new HashMap<>();
        evt.put("event", "error");
        evt.put("errorCode", error.errorCode);
        evt.put("errorCodeName", error.getErrorCodeName());
        evt.put("message", error.getMessage() != null ? error.getMessage() : error.getErrorCodeName());
        evt.put("isDecoderError", isDecoderError);
        sendEvent(evt);
    }

    private void scheduleTicker() {
        mainHandler.removeCallbacks(progressTicker);
        mainHandler.postDelayed(progressTicker, 250L);
    }

    private void emitInitializedEvent() {
        VideoSize videoSize = exoPlayer.getVideoSize();
        int effW = effectiveWidth(videoSize);
        int effH = effectiveHeight(videoSize);

        boolean hasVideoTrack = false;
        boolean hasSelectedVideoTrack = false;
        int fallbackW = 0;
        int fallbackH = 0;

        Tracks tracks = exoPlayer.getCurrentTracks();
        for (Tracks.Group group : tracks.getGroups()) {
            if (group.getType() == C.TRACK_TYPE_VIDEO && group.length > 0) {
                hasVideoTrack = true;
                if (group.isSelected()) {
                    hasSelectedVideoTrack = true;
                }
                for (int i = 0; i < group.length; i++) {
                    Format fmt = group.getTrackFormat(i);
                    if (fmt.width > 0 && fmt.height > 0 && fallbackW == 0) {
                        int rot = fmt.rotationDegrees;
                        if (rot == 90 || rot == 270) {
                            fallbackW = fmt.height;
                            fallbackH = fmt.width;
                        } else {
                            fallbackW = fmt.width;
                            fallbackH = fmt.height;
                        }
                    }
                }
            }
        }

        if ((effW <= 0 || effH <= 0) && hasSelectedVideoTrack && fallbackW > 0 && fallbackH > 0) {
            effW = fallbackW;
            effH = fallbackH;
        }

        if (effW > 0 && effH > 0) {
            activeVideoShortSide = Math.min(effW, effH);
        }

        if (!usePlatformView && surfaceProducer != null && effW > 0 && effH > 0) {
            applyCappedTextureSize(effW, effH);
        }

        List<Integer> videoHeights = extractVideoTrackHeights(tracks);
        lastEmittedVideoTracks = new ArrayList<>(videoHeights);

        long rawDuration = exoPlayer.getDuration();
        long durationMs = rawDuration == C.TIME_UNSET ? 0L : Math.max(0L, rawDuration);

        Map<String, Object> evt = new HashMap<>();
        evt.put("event", "initialized");
        evt.put("width", effW);
        evt.put("height", effH);
        evt.put("durationMs", durationMs);
        evt.put("hasVideoTrack", hasVideoTrack);
        evt.put("hasSelectedVideoTrack", hasSelectedVideoTrack);
        evt.put("videoTracks", videoHeights);
        sendEvent(evt);
        if (activeVideoShortSide > 1080) {
            if (isSoftwareDecoderName(activeVideoDecoderName)) {
                emitHardwareLag("software_decoder", activeVideoDecoderName);
            } else if (!isHardwareHeightSupported(activeVideoShortSide)) {
                emitHardwareLag("unsupported_hardware", activeVideoDecoderName);
            }
        }
    }

    private void emitHardwareLag(@NonNull String reason, @NonNull String decoderName) {
        if (isDisposed || hardwareLagReported) {
            return;
        }
        hardwareLagReported = true;
        Map<String, Object> evt = new HashMap<>();
        evt.put("event", "hardwareLag");
        evt.put("reason", reason);
        evt.put("decoderName", decoderName);
        sendEvent(evt);
    }

    private static boolean isSoftwareDecoderName(@Nullable String decoderName) {
        if (decoderName == null || decoderName.isEmpty()) {
            return false;
        }
        String lower = decoderName.toLowerCase(Locale.ROOT);
        return lower.startsWith("c2.android.")
                || lower.startsWith("omx.google.")
                || lower.contains(".sw.")
                || lower.contains("software")
                || lower.contains("ffmpeg")
                || lower.contains("libvpx")
                || lower.contains("libdav1d");
    }

    private static boolean isOemHardwareDecoderName(@Nullable String decoderName) {
        if (decoderName == null || decoderName.isEmpty()) {
            return false;
        }
        String lower = decoderName.toLowerCase(Locale.ROOT);
        return lower.contains("qti")
                || lower.contains("qualcomm")
                || lower.contains("mtk")
                || lower.contains("mediatek")
                || lower.contains("exynos")
                || lower.contains("samsung")
                || lower.contains("hisilicon")
                || lower.contains("kirin")
                || lower.contains("unisoc")
                || lower.contains("sprd")
                || lower.contains("amlogic")
                || lower.contains("realtek")
                || lower.contains("broadcom")
                || lower.contains("nvidia");
    }

    private static boolean isHardwareHeightSupported(int shortSideHeight) {
        if (shortSideHeight <= 1080) {
            return true;
        }
        int width = Math.max(shortSideHeight, (shortSideHeight * 16) / 9);
        android.media.MediaCodecInfo[] codecs;
        try {
            codecs = new MediaCodecList(MediaCodecList.REGULAR_CODECS).getCodecInfos();
        } catch (Throwable ignored) {
            return true;
        }
        if (codecs == null || codecs.length == 0) {
            return true;
        }
        String[] targetMimes = {"video/avc", "video/hevc"};
        for (String targetMime : targetMimes) {
            boolean mimeSupported = false;
            for (android.media.MediaCodecInfo info : codecs) {
                if (info.isEncoder()) {
                    continue;
                }
                if (isSoftwareDecoderName(info.getName())) {
                    continue;
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    if (!info.isHardwareAccelerated() || info.isSoftwareOnly()) {
                        continue;
                    }
                }
                for (String mime : info.getSupportedTypes()) {
                    if (!targetMime.equalsIgnoreCase(mime)) {
                        continue;
                    }
                    try {
                        android.media.MediaCodecInfo.VideoCapabilities caps =
                                info.getCapabilitiesForType(mime).getVideoCapabilities();
                        if (caps == null) {
                            continue;
                        }
                        if ((caps.isSizeSupported(width, shortSideHeight)
                                    && caps.areSizeAndRateSupported(width, shortSideHeight, 30.0))
                                || (caps.isSizeSupported(shortSideHeight, width)
                                    && caps.areSizeAndRateSupported(shortSideHeight, width, 30.0))) {
                            mimeSupported = true;
                            break;
                        }
                    } catch (Throwable ignored) {}
                }
                if (mimeSupported) {
                    break;
                }
            }
            if (!mimeSupported) {
                return false;
            }
        }
        return true;
    }

    private void applyCappedTextureSize(int width, int height) {
        if (surfaceProducer == null || width <= 0 || height <= 0) {
            return;
        }
        int maxSide = Math.max(width, height) > 1920 ? 1280 : 1920;
        int w = width;
        int h = height;
        int longSide = Math.max(w, h);
        if (longSide > maxSide) {
            double scale = (double) maxSide / (double) longSide;
            w = Math.max(1, (int) Math.round(w * scale));
            h = Math.max(1, (int) Math.round(h * scale));
        }
        surfaceProducer.setSize(w, h);
    }

    @NonNull
    private static List<Integer> extractVideoTrackHeights(@NonNull Tracks tracks) {
        java.util.TreeSet<Integer> unique = new java.util.TreeSet<>(java.util.Collections.reverseOrder());
        for (Tracks.Group group : tracks.getGroups()) {
            if (group.getType() != C.TRACK_TYPE_VIDEO) {
                continue;
            }
            for (int i = 0; i < group.length; i++) {
                Format fmt = group.getTrackFormat(i);
                int w = fmt.width;
                int h = fmt.height;
                if (w > 0 && h > 0) {
                    int shortSide = Math.min(w, h);
                    if (shortSide >= 144 && shortSide <= 1080) {
                        unique.add(shortSide);
                    }
                }
            }
        }
        return new ArrayList<>(unique);
    }

    private void emitPlaybackState() {
        long rawDuration = exoPlayer.getDuration();
        long durationMs = rawDuration == C.TIME_UNSET ? 0L : Math.max(0L, rawDuration);
        long positionMs = Math.max(0L, exoPlayer.getCurrentPosition());
        int state = exoPlayer.getPlaybackState();

        Map<String, Object> evt = new HashMap<>();
        evt.put("event", "state");
        evt.put("positionMs", positionMs);
        evt.put("durationMs", durationMs);
        evt.put("isPlaying", exoPlayer.isPlaying());
        evt.put("isBuffering", state == Player.STATE_BUFFERING);
        evt.put("hasEnded", state == Player.STATE_ENDED);
        evt.put("keepScreenOn", shouldKeepScreenOn());
        sendEvent(evt);
    }

    private void sendEvent(@NonNull Map<String, Object> evt) {
        if (isDisposed) {
            return;
        }
        if (eventSink != null) {
            eventSink.success(evt);
        } else {
            pendingEvents.add(evt);
        }
    }

    private static int effectiveWidth(@NonNull VideoSize videoSize) {
        int rot = videoSize.unappliedRotationDegrees;
        return (rot == 90 || rot == 270) ? videoSize.height : videoSize.width;
    }

    private static int effectiveHeight(@NonNull VideoSize videoSize) {
        int rot = videoSize.unappliedRotationDegrees;
        return (rot == 90 || rot == 270) ? videoSize.width : videoSize.height;
    }

    private static boolean isDecoderFailure(@NonNull PlaybackException error) {
        int code = error.errorCode;
        if (code == PlaybackException.ERROR_CODE_DECODER_INIT_FAILED
                || code == PlaybackException.ERROR_CODE_DECODER_QUERY_FAILED
                || code == PlaybackException.ERROR_CODE_DECODING_FAILED
                || code == PlaybackException.ERROR_CODE_DECODING_FORMAT_EXCEEDS_CAPABILITIES
                || code == PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED
                || code == PlaybackException.ERROR_CODE_DECODING_RESOURCES_RECLAIMED) {
            return true;
        }
        Throwable cause = error.getCause();
        while (cause != null) {
            if (cause instanceof MediaCodec.CodecException) {
                return true;
            }
            String cls = cause.getClass().getName();
            if (cls.contains("Decoder") || cls.contains("MediaCodec")) {
                return true;
            }
            cause = cause.getCause();
        }
        return false;
    }

    @NonNull
    private static MediaCodecSelector buildCodecSelector(boolean preferSoftwareDecoder) {
        return (mimeType, requiresSecureDecoder, requiresTunnelingDecoder) -> {
            List<MediaCodecInfo> defaultList = MediaCodecSelector.DEFAULT.getDecoderInfos(
                    mimeType, requiresSecureDecoder, requiresTunnelingDecoder);
            if (mimeType == null
                    || !mimeType.startsWith("video/")
                    || defaultList.size() <= 1) {
                return defaultList;
            }
            List<MediaCodecInfo> softwareList = new ArrayList<>(defaultList.size());
            List<MediaCodecInfo> oemHardwareList = new ArrayList<>(defaultList.size());
            List<MediaCodecInfo> otherHardwareList = new ArrayList<>(defaultList.size());
            for (MediaCodecInfo info : defaultList) {
                boolean isSoftware = info.softwareOnly
                        || !info.hardwareAccelerated
                        || isSoftwareDecoderName(info.name);
                if (isSoftware) {
                    softwareList.add(info);
                } else if (isOemHardwareDecoderName(info.name)) {
                    oemHardwareList.add(info);
                } else {
                    otherHardwareList.add(info);
                }
            }
            List<MediaCodecInfo> combined = new ArrayList<>(defaultList.size());
            if (preferSoftwareDecoder) {
                combined.addAll(softwareList);
                combined.addAll(oemHardwareList);
                combined.addAll(otherHardwareList);
            } else {
                combined.addAll(oemHardwareList);
                combined.addAll(otherHardwareList);
                combined.addAll(softwareList);
            }
            return combined;
        };
    }

    @NonNull
    private MediaSource buildMediaSource(
            @NonNull String url,
            @NonNull String formatHint,
            @NonNull Map<String, String> headers) {
        Uri uri = url.startsWith("/") ? Uri.fromFile(new File(url)) : Uri.parse(url);
        boolean isLocal = url.startsWith("/") || "file".equalsIgnoreCase(uri.getScheme());

        String userAgent = DEFAULT_USER_AGENT;
        Map<String, String> cleanHeaders = new HashMap<>();
        for (Map.Entry<String, String> entry : headers.entrySet()) {
            String key = entry.getKey();
            String value = entry.getValue();
            if (key == null || value == null) {
                continue;
            }
            if ("user-agent".equalsIgnoreCase(key)) {
                if (!value.trim().isEmpty()) {
                    userAgent = value.trim();
                }
            } else {
                cleanHeaders.put(key, value);
            }
        }
        if (!cleanHeaders.containsKey("Accept") && !cleanHeaders.containsKey("accept")) {
            cleanHeaders.put("Accept", "*/*");
        }

        DefaultHttpDataSource.Factory httpFactory = new DefaultHttpDataSource.Factory()
                .setUserAgent(userAgent)
                .setConnectTimeoutMs(15_000)
                .setReadTimeoutMs(30_000)
                .setAllowCrossProtocolRedirects(true)
                .setDefaultRequestProperties(cleanHeaders);

        DataSource.Factory dataSourceFactory = new DefaultDataSource.Factory(context, httpFactory);
        MediaItem mediaItem = new MediaItem.Builder().setUri(uri).build();

        String lowerFormat = formatHint.toLowerCase(Locale.ROOT);
        String path = uri.getPath() != null ? uri.getPath().toLowerCase(Locale.ROOT) : "";
        String lowerUrl = url.toLowerCase(Locale.ROOT);

        if (!isLocal && (lowerFormat.contains("dash")
                || path.endsWith(".mpd")
                || lowerUrl.contains(".mpd?"))) {
            return new DashMediaSource.Factory(dataSourceFactory).createMediaSource(mediaItem);
        }
        if (!isLocal && (lowerFormat.contains("hls")
                || path.endsWith(".m3u8")
                || lowerUrl.contains(".m3u8?"))) {
            return new HlsMediaSource.Factory(dataSourceFactory).createMediaSource(mediaItem);
        }
        if (!isLocal && (lowerFormat.contains("ss")
                || lowerFormat.contains("smooth")
                || path.endsWith(".ism")
                || path.endsWith(".isml"))) {
            return new SsMediaSource.Factory(dataSourceFactory).createMediaSource(mediaItem);
        }

        DefaultExtractorsFactory extractorsFactory = new DefaultExtractorsFactory()
                .setMp4ExtractorFlags(Mp4Extractor.FLAG_WORKAROUND_IGNORE_EDIT_LISTS)
                .setConstantBitrateSeekingEnabled(true);
        if (isLocal) {
            extractorsFactory.setTsExtractorTimestampSearchBytes(1_128_000);
        }
        return new ProgressiveMediaSource.Factory(dataSourceFactory, extractorsFactory)
                .createMediaSource(mediaItem);
    }
}
