package com.aistudio.moviebox.clayplayer;

import android.content.Context;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import io.flutter.plugin.common.StandardMessageCodec;
import io.flutter.plugin.platform.PlatformView;
import io.flutter.plugin.platform.PlatformViewFactory;
import java.util.Map;

final class ClaySurfaceViewFactory extends PlatformViewFactory {
    interface PlayerLookup {
        @Nullable
        ClayExoInstance findById(long playerId);
    }

    private final PlayerLookup playerLookup;

    ClaySurfaceViewFactory(@NonNull PlayerLookup playerLookup) {
        super(StandardMessageCodec.INSTANCE);
        this.playerLookup = playerLookup;
    }

    @NonNull
    @Override
    public PlatformView create(@NonNull Context context, int viewId, @Nullable Object args) {
        long playerId = -1L;
        if (args instanceof Map<?, ?> map) {
            Object rawId = map.get("playerId");
            if (rawId instanceof Number num) {
                playerId = num.longValue();
            }
        }
        ClayExoInstance instance = playerLookup.findById(playerId);
        return new ClaySurfacePlatformView(context, instance);
    }
}
