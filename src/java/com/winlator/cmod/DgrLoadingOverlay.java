package com.winlator.cmod;

import android.app.Activity;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.ImageDecoder;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.AnimatedImageDrawable;
import android.graphics.drawable.Drawable;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.Log;
import android.view.MotionEvent;
import android.view.PixelCopy;
import android.view.SurfaceView;
import android.view.View;

import com.winlator.cmod.widget.InputControlsView;

import java.io.IOException;
import java.util.concurrent.ThreadLocalRandom;

public final class DgrLoadingOverlay {
    private static final String TAG = "DgrLoading";
    private static final long SKIP_MS = 18000L;
    private static final long TIMEOUT_MS = 90000L;
    private static final long FADE_MS = 360L;
    private static final Handler HANDLER = new Handler(Looper.getMainLooper());
    private static final String[] ANIMATIONS = {
        "dgr-loading-01.webp",
        "dgr-loading-02.webp",
        "dgr-loading-03.webp",
        "dgr-loading.webp"
    };

    private static volatile boolean requested;
    private static volatile boolean cursorFree;
    private static boolean finished;
    private static boolean touching;
    private static boolean skipping;
    private static Scene scene;

    public static void start() {
        start(null);
    }

    public static void start(View view) {
        // Winlator может вызвать этот метод из потока X-сервера для каждого нового окна.
        requested = true;
        if (view != null) {
            view.postInvalidate();
        }
    }

    public static void reset() {
        requested = false;
        cursorFree = false;
        finished = false;
        touching = false;
        skipping = false;
        if (scene != null) {
            scene.close();
            scene = null;
        }
    }

    public static void onCursorState(boolean isFree) {
        cursorFree = isFree;
    }

    public static void onUserTouchDown() {
        // Этот вызов остался в DEX. Координаты нажатия доступны в consumeTouch.
    }

    static boolean consumeTouch(MotionEvent event) {
        if (event == null) {
            return false;
        }
        int action = event.getActionMasked();
        if (action == MotionEvent.ACTION_DOWN) {
            touching = scene != null;
            skipping = touching && scene.skip.contains(event.getX(), event.getY());
        }
        if (!touching) {
            return false;
        }
        if (action == MotionEvent.ACTION_POINTER_DOWN) {
            skipping = false;
        }
        if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
            if (action == MotionEvent.ACTION_UP && skipping && scene != null
                    && scene.skip.contains(event.getX(), event.getY())) {
                scene.fade("нажатие");
            }
            touching = false;
            skipping = false;
        }
        // Удерживаем весь жест, даже если игра уже появилась под пальцем.
        return true;
    }

    public static void draw(Canvas canvas, int width, int height, View view) {
        DgrControlsToggle.attach(view, width, height);
        if (!requested || finished || canvas == null || width <= 0 || height <= 0) {
            return;
        }
        if (!(view instanceof InputControlsView)) {
            return;
        }
        if (scene == null) {
            // При ручном запуске рабочего стола оставляем Winlator доступным.
            if (view.getContext() instanceof Activity) {
                Activity activity = (Activity) view.getContext();
                String path = activity.getIntent().getStringExtra("shortcut_path");
                if (path == null || !(path.endsWith("/DrunkenGoddessReflux.desktop")
                        || path.endsWith("/DrunkenGoddessRefluxUE4SS.desktop"))) {
                    finished = true;
                    return;
                }
            }
            scene = new Scene((InputControlsView) view);
        }
        if (scene.draw(canvas, width, height)) {
            scene.close();
            scene = null;
            finished = true;
        }
    }

    private static final class Scene implements Drawable.Callback, PixelCopy.OnPixelCopyFinishedListener {
        private static final int COLS = 64;
        private static final int ROWS = 36;
        private final InputControlsView view;
        private final long start = SystemClock.uptimeMillis();
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint shade = new Paint();
        private final RectF skip = new RectF();
        private final Bitmap sample = Bitmap.createBitmap(COLS, ROWS, Bitmap.Config.ARGB_8888);
        private final int[] pixels = new int[COLS * ROWS];
        private AnimatedImageDrawable animation;
        private int layoutWidth;
        private int layoutHeight;
        private long nextSample = start + 2500L;
        private long fadeStart;
        private int visibleFrames;
        private boolean sampling;
        private boolean sampled;

        Scene(InputControlsView input) {
            view = input;
            paint.setTextAlign(Paint.Align.CENTER);
            // Выбираем один раз за запуск. При повторе анимации оставляем тот же файл.
            int index = ThreadLocalRandom.current().nextInt(ANIMATIONS.length);
            try {
                ImageDecoder.Source source = ImageDecoder.createSource(
                        view.getContext().getAssets(), ANIMATIONS[index]);
                animation = (AnimatedImageDrawable) ImageDecoder.decodeDrawable(source);
                animation.setCallback(this);
                animation.setRepeatCount(AnimatedImageDrawable.REPEAT_INFINITE);
                animation.start();
                Log.i(TAG, "Запуск анимации № " + (index + 1) + " из " + ANIMATIONS.length);
            } catch (IOException | RuntimeException error) {
                Log.w(TAG, "Оставляю индикатор загрузки без анимации", error);
            }
        }

        void close() {
            if (animation != null) {
                animation.stop();
                animation.setCallback(null);
                HANDLER.removeCallbacksAndMessages(animation);
            }
        }

        @Override
        public void invalidateDrawable(Drawable who) {
            view.postInvalidateOnAnimation();
        }

        @Override
        public void scheduleDrawable(Drawable who, Runnable task, long when) {
            HANDLER.postAtTime(task, who, when);
        }

        @Override
        public void unscheduleDrawable(Drawable who, Runnable task) {
            HANDLER.removeCallbacks(task, who);
        }

        void fade(String reason) {
            if (fadeStart == 0L) {
                fadeStart = SystemClock.uptimeMillis();
                Log.i(TAG, "Переход к игре через " + (fadeStart - start) + " мс, причина — " + reason);
                view.postInvalidateOnAnimation();
            }
        }

        private void checkGame(long now) {
            if (now - start >= TIMEOUT_MS) {
                fade("лимит ожидания");
                return;
            }
            if (now < nextSample || sampling || view.getXServer() == null) {
                return;
            }
            nextSample = now + 420L;
            SurfaceView surface = view.getXServer().getXServerView();
            if (surface == null || !surface.getHolder().getSurface().isValid()) {
                return;
            }
            // Читаем только маленькую копию игровой поверхности под заставкой.
            try {
                sampling = true;
                PixelCopy.request(surface, sample, this, HANDLER);
            } catch (IllegalArgumentException error) {
                sampling = false;
                visibleFrames = 0;
            }
        }

        @Override
        public void onPixelCopyFinished(int result) {
            sampling = false;
            if (scene != this || fadeStart != 0L) {
                return;
            }
            if (result != PixelCopy.SUCCESS) {
                visibleFrames = 0;
                return;
            }
            if (!sampled) {
                sampled = true;
                Log.i(TAG, "Игровая поверхность доступна");
            }
            sample.getPixels(pixels, 0, COLS, 0, 0, COLS, ROWS);
            int bright = 0;
            for (int y = 3; y < ROWS - 3; y++) {
                for (int x = 9; x < COLS - 9; x++) {
                    // Пропускаем левую верхнюю часть экрана с консолью Wine.
                    if (x < 39 && y < 22) {
                        continue;
                    }
                    int rgb = pixels[y * COLS + x];
                    if (((rgb >> 16) & 255) > 48 || ((rgb >> 8) & 255) > 48 || (rgb & 255) > 48) {
                        bright++;
                    }
                }
            }
            // Курсор появляется и над пустым окном. Сам по себе он не завершает загрузку.
            visibleFrames = bright >= 24 ? visibleFrames + 1 : 0;
            if (visibleFrames >= (cursorFree ? 2 : 3)) {
                fade("видны кадры игры");
            }
        }

        private void layout(int width, int height) {
            if (layoutWidth == width && layoutHeight == height) {
                return;
            }
            layoutWidth = width;
            layoutHeight = height;
            if (animation != null) {
                int w = animation.getIntrinsicWidth();
                int h = animation.getIntrinsicHeight();
                float scale = Math.max(width / (float) w, height / (float) h);
                int left = (width - Math.round(w * scale)) / 2;
                int top = (height - Math.round(h * scale)) / 2;
                animation.setBounds(left, top, width - left, height - top);
            }
            shade.setShader(new LinearGradient(0f, height * 0.66f, 0f, height,
                    0x00100616, 0xEC100616, Shader.TileMode.CLAMP));
        }

        private void drawStatus(Canvas canvas, int width, int height, long elapsed) {
            canvas.drawRect(0f, 0f, width, height, shade);
            float center = width * 0.5f;
            float unit = height / 1000f;
            paint.setColor(0xFFFFEFE3);
            paint.setLetterSpacing(0.16f);
            paint.setTextSize(34f * unit);
            paint.setFakeBoldText(true);
            canvas.drawText("ЗАГРУЗКА", center, height * 0.878f, paint);
            for (int i = -1; i <= 1; i++) {
                double phase = elapsed * Math.PI / 620.0 - i * 1.2;
                float size = (float) (6.5 + 1.8 * Math.sin(phase)) * unit;
                paint.setColor(0xFFFFACC5);
                paint.setAlpha(165 + (int) (90 * Math.sin(phase)));
                canvas.save();
                canvas.translate(center + i * 36f * unit, height * 0.922f);
                canvas.rotate(45f);
                canvas.drawRect(-size, -size, size, size, paint);
                canvas.restore();
            }
            if (elapsed < SKIP_MS) {
                return;
            }
            float right = width - 58f * unit;
            skip.set(right - 248f * unit, 42f * unit, right, 132f * unit);
            paint.setColor(0xA3140C1A);
            canvas.drawRoundRect(skip, 45f * unit, 45f * unit, paint);
            paint.setColor(0xFFFFEFE3);
            paint.setLetterSpacing(0f);
            paint.setTextSize(30f * unit);
            paint.setFakeBoldText(false);
            canvas.drawText("Пропустить", skip.centerX(), skip.centerY() + 10f * unit, paint);
        }

        boolean draw(Canvas canvas, int width, int height) {
            long now = SystemClock.uptimeMillis();
            if (fadeStart == 0L) {
                checkGame(now);
            }
            if (fadeStart != 0L && now - fadeStart >= FADE_MS) {
                return true;
            }
            layout(width, height);
            if (fadeStart != 0L) {
                int alpha = Math.min(255, (int) (255 * (FADE_MS - (now - fadeStart)) / FADE_MS));
                canvas.saveLayerAlpha(0f, 0f, width, height, alpha);
            }
            canvas.drawColor(0xFF160F20);
            if (animation != null) {
                animation.draw(canvas);
            }
            drawStatus(canvas, width, height, now - start);
            if (fadeStart != 0L) {
                canvas.restore();
                view.postInvalidateOnAnimation();
            } else {
                view.postInvalidateDelayed(40L);
            }
            return false;
        }
    }
}
