package com.aistudio.moviebox.clayplayer;

import android.content.Context;
import android.graphics.PixelFormat;
import android.view.SurfaceView;
import android.view.View;
import android.view.ViewGroup;
import androidx.annotation.NonNull;
import io.flutter.plugin.platform.PlatformView;

final class ClaySurfacePlatformView implements PlatformView {
    private final SurfaceView surfaceView;
    private final ClayExoInstance playerInstance;
    private boolean disposed = false;

    ClaySurfacePlatformView(
            @NonNull Context context,
            ClayExoInstance playerInstance) {
        this.playerInstance = playerInstance;
        this.surfaceView = new SurfaceView(context);
        this.surfaceView.getHolder().setFormat(PixelFormat.OPAQUE);
        this.surfaceView.setZOrderOnTop(false);
        this.surfaceView.setZOrderMediaOverlay(false);
        this.surfaceView.setLayoutParams(new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));
        if (playerInstance != null) {
            playerInstance.attachSurfaceView(this.surfaceView);
        }
    }

    @NonNull
    @Override
    public View getView() {
        return surfaceView;
    }

    @Override
    public void dispose() {
        if (disposed) {
            return;
        }
        disposed = true;
        if (playerInstance != null) {
            playerInstance.detachSurfaceView(surfaceView);
        }
    }
}
