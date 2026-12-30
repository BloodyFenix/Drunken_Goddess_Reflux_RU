package com.winlator.cmod;

import android.graphics.Matrix;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.ViewConfiguration;

import com.winlator.cmod.inputcontrols.ControlElement;
import com.winlator.cmod.widget.InputControlsView;
import com.winlator.cmod.widget.TouchpadView;
import com.winlator.cmod.xserver.XServer;

/** Разделяет касания кнопок, стика и самой игры по идентификаторам пальцев. */
final class DgrGameTouch {
    private final ControlElement[] held = new ControlElement[32];
    private final DgrViewport viewport = new DgrViewport();
    private final Matrix inverse = new Matrix();
    private int fingers;
    private int slop;
    private float startSpan;
    private float midX;
    private float midY;
    private boolean zooming;
    private boolean consuming;
    private boolean attached;

    void attach(InputControlsView input, int width, int height) {
        XServer server = input.getXServer();
        if (server == null || server.getXServerView() == null) {
            attached = false;
            return;
        }
        viewport.attach(server.getXServerView(), width, height);
        if (!attached) {
            slop = ViewConfiguration.get(input.getContext()).getScaledTouchSlop();
            attached = true;
        }
    }

    float scale() {
        return viewport.scale();
    }

    void resetZoom() {
        viewport.reset();
    }

    void reset() {
        viewport.reset();
        attached = false;
    }

    private void cancelPad(TouchpadView pad) {
        if (pad == null) {
            return;
        }
        long now = SystemClock.uptimeMillis();
        MotionEvent stop = MotionEvent.obtain(now, now, MotionEvent.ACTION_CANCEL, 0f, 0f, 0);
        try {
            pad.onTouchEvent(stop);
        } finally {
            stop.recycle();
        }
    }

    void cancel(InputControlsView input) {
        if (input != null && fingers != 0 && !consuming) {
            cancelPad(input.getTouchpadView());
        }
        for (int id = 0; id < held.length; id++) {
            if (held[id] != null) {
                held[id].handleTouchUp(id);
                held[id] = null;
            }
        }
        fingers = 0;
        consuming = false;
        zooming = false;
        viewport.end();
    }

    private void forward(TouchpadView pad, MotionEvent event) {
        // Координаты Winlator остаются в исходном пространстве даже после увеличения окна.
        if (viewport.scale() == 1f) {
            pad.onTouchEvent(event);
            return;
        }
        MotionEvent mapped = MotionEvent.obtain(event);
        try {
            float scale = 1f / viewport.scale();
            inverse.setScale(scale, scale);
            inverse.postTranslate(viewport.mapX(0), viewport.mapY(0));
            mapped.transform(inverse);
            pad.onTouchEvent(mapped);
        } finally {
            mapped.recycle();
        }
    }

    private void pinch(InputControlsView input, MotionEvent event, boolean start) {
        int first = Integer.numberOfTrailingZeros(fingers);
        int second = Integer.numberOfTrailingZeros(fingers & (fingers - 1));
        int a = event.findPointerIndex(first);
        int b = event.findPointerIndex(second);
        if (a < 0 || b < 0) {
            return;
        }
        float ax = event.getX(a);
        float ay = event.getY(a);
        float bx = event.getX(b);
        float by = event.getY(b);
        float span = (float) Math.hypot(ax - bx, ay - by);
        float x = (ax + bx) / 2f;
        float y = (ay + by) / 2f;
        if (start) {
            startSpan = span;
            midX = x;
            midY = y;
            viewport.begin(ax, ay, bx, by);
            return;
        }
        if (!zooming) {
            boolean pan = scale() > 1f && Math.hypot(x - midX, y - midY) > slop;
            if (Math.abs(span - startSpan) < slop && !pan) {
                return;
            }
            // Не оставляем нажатия мыши при переходе от касания к жесту.
            cancelPad(input.getTouchpadView());
            zooming = true;
            consuming = true;
        }
        viewport.move(ax, ay, bx, by);
        input.invalidate();
    }

    int route(InputControlsView input, MotionEvent event, boolean hidden) {
        int action = event.getActionMasked();
        int index = event.getActionIndex();
        int id = event.getPointerId(index);
        if (action == MotionEvent.ACTION_DOWN || action == MotionEvent.ACTION_POINTER_DOWN) {
            if (!hidden) {
                float x = event.getX(index);
                float y = event.getY(index);
                for (ControlElement element : input.getProfile().getElements()) {
                    if (element.handleTouchDown(id, x, y)) {
                        held[id] = element;
                        return 3;
                    }
                    if (element.containsPoint(x, y)) {
                        return 1;
                    }
                }
            }
            fingers |= 1 << id;
            if (attached && Integer.bitCount(fingers) == 2 && !consuming) {
                pinch(input, event, true);
            }
            if (!consuming) {
                forward(input.getTouchpadView(), event);
            }
            return 1;
        }
        if (action == MotionEvent.ACTION_MOVE) {
            for (int i = 0; i < event.getPointerCount(); i++) {
                int pointer = event.getPointerId(i);
                if (pointer >= 0 && pointer < held.length && held[pointer] != null) {
                    held[pointer].handleTouchMove(pointer, event.getX(i), event.getY(i));
                }
            }
            if (attached && Integer.bitCount(fingers) == 2 && (zooming || !consuming)) {
                pinch(input, event, false);
            }
            if (!consuming && fingers != 0) {
                forward(input.getTouchpadView(), event);
            }
            return 1;
        }
        if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_POINTER_UP) {
            if (held[id] != null) {
                held[id].handleTouchUp(id);
                held[id] = null;
            } else if ((fingers & (1 << id)) != 0) {
                if (!consuming) {
                    forward(input.getTouchpadView(), event);
                }
                fingers &= ~(1 << id);
                viewport.end();
                zooming = false;
                // После щипка ждём отпускания обоих пальцев, чтобы не нажать пункт меню под ними.
                if (fingers == 0) {
                    consuming = false;
                }
            }
            return 1;
        }
        return 0;
    }
}
