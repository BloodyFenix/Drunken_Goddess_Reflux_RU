package com.winlator.cmod.widget;

import android.content.Context;
import android.view.SurfaceView;
import com.winlator.cmod.renderer.ViewTransformation;

public abstract class XServerRendererView extends SurfaceView {
    public ViewTransformation viewTransformation;

    protected XServerRendererView(Context context) {
        super(context);
    }

    public abstract boolean isFullscreen();
}
