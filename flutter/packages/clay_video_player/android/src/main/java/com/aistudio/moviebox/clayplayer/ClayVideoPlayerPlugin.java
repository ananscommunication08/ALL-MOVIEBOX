package com.aistudio.moviebox.clayplayer;

import android.app.Activity;
import android.content.Context;
import android.util.LongSparseArray;
import android.view.Window;
import android.view.WindowManager;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import io.flutter.embedding.engine.plugins.FlutterPlugin;
import io.flutter.embedding.engine.plugins.activity.ActivityAware;
import io.flutter.embedding.engine.plugins.activity.ActivityPluginBinding;
import io.flutter.plugin.common.BinaryMessenger;
import io.flutter.plugin.common.MethodCall;
import io.flutter.plugin.common.MethodChannel;
import io.flutter.view.TextureRegistry;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;

public final class ClayVideoPlayerPlugin
        implements FlutterPlugin, ActivityAware, MethodChannel.MethodCallHandler {
    private static final String CHANNEL_NAME = "com.aistudio.moviebox.clayplayer/methods";
    private static final String SURFACE_VIEW_TYPE = "com.aistudio.moviebox.clayplayer/surface_view";

    private final LongSparseArray<ClayExoInstance> players = new LongSparseArray<>();
    private final AtomicLong nextPlayerId = new AtomicLong(1L);

    private Context applicationContext;
    private BinaryMessenger binaryMessenger;
    private TextureRegistry textureRegistry;
    private MethodChannel methodChannel;
    @Nullable
    private Activity activity;

    @Override
    public void onAttachedToEngine(@NonNull FlutterPluginBinding binding) {
        this.applicationContext = binding.getApplicationContext();
        this.binaryMessenger = binding.getBinaryMessenger();
        this.textureRegistry = binding.getTextureRegistry();
        this.methodChannel = new MethodChannel(binaryMessenger, CHANNEL_NAME);
        this.methodChannel.setMethodCallHandler(this);
        binding.getPlatformViewRegistry().registerViewFactory(
                SURFACE_VIEW_TYPE,
                new ClaySurfaceViewFactory(players::get));
    }

    @Override
    public void onDetachedFromEngine(@NonNull FlutterPluginBinding binding) {
        for (int i = 0; i < players.size(); i++) {
            ClayExoInstance instance = players.valueAt(i);
            if (instance != null) {
                instance.dispose();
            }
        }
        players.clear();
        clearKeepScreenOnFlag(activity);
        activity = null;
        if (methodChannel != null) {
            methodChannel.setMethodCallHandler(null);
            methodChannel = null;
        }
        applicationContext = null;
        binaryMessenger = null;
        textureRegistry = null;
    }

    @Override
    public void onAttachedToActivity(@NonNull ActivityPluginBinding binding) {
        activity = binding.getActivity();
        updateKeepScreenOnFlag();
    }

    @Override
    public void onDetachedFromActivityForConfigChanges() {
        clearKeepScreenOnFlag(activity);
        activity = null;
    }

    @Override
    public void onReattachedToActivityForConfigChanges(@NonNull ActivityPluginBinding binding) {
        activity = binding.getActivity();
        updateKeepScreenOnFlag();
    }

    @Override
    public void onDetachedFromActivity() {
        clearKeepScreenOnFlag(activity);
        activity = null;
    }

    @Override
    public void onMethodCall(@NonNull MethodCall call, @NonNull MethodChannel.Result result) {
        switch (call.method) {
            case "create": {
                handleCreate(call, result);
                break;
            }
            case "prepare": {
                ClayExoInstance instance = findInstance(call);
                if (instance == null) {
                    result.error("NO_PLAYER", "Player instance not found", null);
                    return;
                }
                instance.prepare();
                result.success(null);
                break;
            }
            case "play": {
                ClayExoInstance instance = findInstance(call);
                if (instance != null) {
                    instance.play();
                }
                result.success(null);
                break;
            }
            case "pause": {
                ClayExoInstance instance = findInstance(call);
                if (instance != null) {
                    instance.pause();
                }
                result.success(null);
                break;
            }
            case "seekTo": {
                ClayExoInstance instance = findInstance(call);
                Number pos = call.argument("positionMs");
                if (instance != null && pos != null) {
                    instance.seekTo(pos.longValue());
                }
                result.success(null);
                break;
            }
            case "setVolume": {
                ClayExoInstance instance = findInstance(call);
                Number vol = call.argument("volume");
                if (instance != null && vol != null) {
                    instance.setVolume(vol.doubleValue());
                }
                result.success(null);
                break;
            }
            case "setPlaybackSpeed": {
                ClayExoInstance instance = findInstance(call);
                Number spd = call.argument("speed");
                if (instance != null && spd != null) {
                    instance.setPlaybackSpeed(spd.doubleValue());
                }
                result.success(null);
                break;
            }
            case "setMaxVideoHeight": {
                ClayExoInstance instance = findInstance(call);
                Number h = call.argument("maxHeight");
                if (instance != null && h != null) {
                    instance.setPreferredVideoHeight(h.intValue());
                }
                result.success(null);
                break;
            }
            case "dispose": {
                Number rawId = call.argument("playerId");
                if (rawId != null) {
                    long playerId = rawId.longValue();
                    ClayExoInstance instance = players.get(playerId);
                    if (instance != null) {
                        players.remove(playerId);
                        instance.dispose();
                        updateKeepScreenOnFlag();
                    }
                }
                result.success(null);
                break;
            }
            default:
                result.notImplemented();
                break;
        }
    }

    private void handleCreate(@NonNull MethodCall call, @NonNull MethodChannel.Result result) {
        if (applicationContext == null || binaryMessenger == null || textureRegistry == null) {
            result.error("DETACHED", "Plugin is not attached to engine", null);
            return;
        }
        String url = call.argument("url");
        if (url == null || url.trim().isEmpty()) {
            result.error("INVALID_URL", "Video URL cannot be empty", null);
            return;
        }
        String formatHint = call.argument("formatHint");
        if (formatHint == null) {
            formatHint = "";
        }
        Boolean usePlatformViewArg = call.argument("usePlatformView");
        boolean usePlatformView = Boolean.TRUE.equals(usePlatformViewArg);
        Boolean preferSoftwareArg = call.argument("preferSoftwareDecoder");
        boolean preferSoftwareDecoder = Boolean.TRUE.equals(preferSoftwareArg);
        Number preferredMaxHeightArg = call.argument("preferredMaxHeight");
        int preferredMaxHeight = preferredMaxHeightArg != null ? preferredMaxHeightArg.intValue() : 0;

        Map<String, String> headers = new HashMap<>();
        Object rawHeaders = call.argument("headers");
        if (rawHeaders instanceof Map<?, ?> map) {
            for (Map.Entry<?, ?> entry : map.entrySet()) {
                if (entry.getKey() != null && entry.getValue() != null) {
                    headers.put(entry.getKey().toString(), entry.getValue().toString());
                }
            }
        }

        long playerId = nextPlayerId.getAndIncrement();
        ClayExoInstance instance = new ClayExoInstance(
                applicationContext,
                binaryMessenger,
                textureRegistry,
                playerId,
                url.trim(),
                formatHint,
                headers,
                usePlatformView,
                preferSoftwareDecoder,
                preferredMaxHeight,
                this::updateKeepScreenOnFlag);
        players.put(playerId, instance);

        Map<String, Object> response = new HashMap<>();
        response.put("playerId", playerId);
        response.put("textureId", instance.getTextureId());
        result.success(response);
    }

    private void updateKeepScreenOnFlag() {
        Activity targetActivity = activity;
        if (targetActivity == null) {
            return;
        }
        boolean keepOn = false;
        for (int i = 0; i < players.size(); i++) {
            ClayExoInstance instance = players.valueAt(i);
            if (instance != null && instance.shouldKeepScreenOn()) {
                keepOn = true;
                break;
            }
        }
        final boolean enable = keepOn;
        targetActivity.runOnUiThread(() -> {
            Window window = targetActivity.getWindow();
            if (window == null) {
                return;
            }
            if (enable) {
                window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
            } else {
                window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
            }
        });
    }

    private static void clearKeepScreenOnFlag(@Nullable Activity targetActivity) {
        if (targetActivity == null) {
            return;
        }
        targetActivity.runOnUiThread(() -> {
            Window window = targetActivity.getWindow();
            if (window != null) {
                window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
            }
        });
    }

    private ClayExoInstance findInstance(@NonNull MethodCall call) {
        Number rawId = call.argument("playerId");
        if (rawId == null) {
            return null;
        }
        return players.get(rawId.longValue());
    }
}
