package com.winlator.cmod;

import com.winlator.cmod.widget.XServerRendererView;
import com.winlator.cmod.renderer.ViewTransformation;

import java.lang.ref.WeakReference;

/** Увеличивает только игровую поверхность. Экранные кнопки остаются на месте. */
final class DgrViewport {
    private static final float MAX_SCALE = 3f;
    private static final float SNAP_SCALE = 1.03f;
    private static final float MIN_SPAN = 8f;

    private WeakReference<XServerRendererView> target = new WeakReference<>(null);
    private int width;
    private int height;
    private int surfaceWidth;
    private int surfaceHeight;
    private float sceneWidth;
    private float sceneHeight;
    private float zoom = 1f;
    private float offsetX;
    private float offsetY;
    private float focusX;
    private float focusY;
    private float span;
    private float gestureScale = 1f;
    private boolean pinching;

    void attach(XServerRendererView surface, int width, int height) {
        int sw = surface != null ? surface.getWidth() : 0;
        int sh = surface != null ? surface.getHeight() : 0;
        if (target.get() == surface && this.width == width && this.height == height
                && surfaceWidth == sw && surfaceHeight == sh) {
            return;
        }
        reset();
        target = new WeakReference<>(surface);
        this.width = width;
        this.height = height;
        surfaceWidth = sw;
        surfaceHeight = sh;
        if (surface != null && sw > 0 && sh > 0) {
            // Центр поверхности совпадает с центром слоя управления даже при разной ширине слоёв.
            surface.setPivotX(sw * 0.5f);
            surface.setPivotY(sh * 0.5f);
        }
    }

    private void readSceneSize(XServerRendererView surface) {
        sceneWidth = surfaceWidth;
        sceneHeight = surfaceHeight;
        ViewTransformation transform = surface.viewTransformation;
        if (surface.isFullscreen() || transform == null) {
            return;
        }
        int w = transform.viewWidth;
        int h = transform.viewHeight;
        if (w > 0 && h > 0 && w <= surfaceWidth && h <= surfaceHeight) {
            sceneWidth = w;
            sceneHeight = h;
        }
    }

    void begin(float x0, float y0, float x1, float y1) {
        XServerRendererView surface = target.get();
        if (surface == null || width <= 0 || height <= 0 || surfaceWidth <= 0 || surfaceHeight <= 0) {
            end();
            return;
        }
        readSceneSize(surface);
        pinching = true;
        gestureScale = zoom;
        span = (float) Math.hypot(x1 - x0, y1 - y0);
        focusX = (x0 + x1) * 0.5f;
        focusY = (y0 + y1) * 0.5f;
    }

    void move(float x0, float y0, float x1, float y1) {
        if (!pinching) {
            return;
        }
        float distance = (float) Math.hypot(x1 - x0, y1 - y0);
        float x = (x0 + x1) * 0.5f;
        float y = (y0 + y1) * 0.5f;
        if (span >= MIN_SPAN) {
            // Накапливаем и малые движения пальцев внутри зоны возврата к 1×.
            gestureScale = Math.max(1f, Math.min(MAX_SCALE, gestureScale * distance / span));
            float next = gestureScale <= SNAP_SCALE ? 1f : gestureScale;
            float ratio = next / zoom;
            float cx = width * 0.5f;
            float cy = height * 0.5f;
            float dx = x - cx - (focusX - cx - offsetX) * ratio;
            float dy = y - cy - (focusY - cy - offsetY) * ratio;
            zoom = next;
            offsetX = clampOffset(dx, sceneWidth, width);
            offsetY = clampOffset(dy, sceneHeight, height);
            apply();
        }
        span = distance;
        focusX = x;
        focusY = y;
    }

    private float clampOffset(float value, float scene, int screen) {
        if (zoom == 1f) {
            return 0f;
        }
        float limit = Math.max(0f, (scene * zoom - screen) * 0.5f);
        return Math.max(-limit, Math.min(limit, value));
    }

    void end() {
        pinching = false;
        span = 0f;
    }

    void reset() {
        end();
        gestureScale = 1f;
        zoom = 1f;
        offsetX = 0f;
        offsetY = 0f;
        apply();
    }

    private void apply() {
        XServerRendererView surface = target.get();
        if (surface != null) {
            surface.setScaleX(zoom);
            surface.setScaleY(zoom);
            surface.setTranslationX(offsetX);
            surface.setTranslationY(offsetY);
        }
    }

    float scale() {
        return zoom;
    }

    float mapX(float x) {
        float center = width * 0.5f;
        return center + (x - center - offsetX) / zoom;
    }

    float mapY(float y) {
        float center = height * 0.5f;
        return center + (y - center - offsetY) / zoom;
    }
}
