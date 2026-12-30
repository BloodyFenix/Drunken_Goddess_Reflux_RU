package com.winlator.cmod;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.os.SystemClock;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;

import com.winlator.cmod.inputcontrols.Binding;
import com.winlator.cmod.widget.InputControlsView;

import java.lang.ref.WeakReference;
import java.util.Arrays;

public final class DgrControlsToggle {
    private static final int HIDE = 13;
    private static final int MENU = 14;
    private static final int EXPAND = 15;
    private static final int ZOOM = 16;
    private static final int DEFAULT_PINS = 1 << 0; // F1
    private static final String SETTINGS = "dgr_controls";
    private static final String PINS = "pinned_f_keys";
    private static final String[] LABELS = {
        "", "F1", "F2", "F3", "F4", "F5", "F6", "F7", "F8", "F9", "F10", "F11", "F12"
    };
    private static final Paint FILL = new Paint(Paint.ANTI_ALIAS_FLAG);
    private static final Paint EDGE = new Paint(Paint.ANTI_ALIAS_FLAG);
    private static final Paint TEXT = new Paint(Paint.ANTI_ALIAS_FLAG);
    private static final Path CHEVRON = new Path();
    private static final Path EYE = new Path();
    private static final RectF TIP = new RectF();
    private static final RectF[] rects = new RectF[ZOOM + 1];
    private static final int[] pressed = new int[32];
    private static final FunctionKey[] keys = new FunctionKey[LABELS.length];
    private static final DgrGameTouch touch = new DgrGameTouch();
    private static WeakReference<InputControlsView> owner = new WeakReference<>(null);
    private static boolean hidden;
    private static boolean expanded;
    private static int pinned = DEFAULT_PINS;
    private static int slop;
    private static String tip;
    private static long tipUntil;

    static {
        EDGE.setStyle(Paint.Style.STROKE);
        EDGE.setStrokeCap(Paint.Cap.ROUND);
        EDGE.setStrokeJoin(Paint.Join.ROUND);
        EYE.moveTo(2f, 12f);
        EYE.cubicTo(6.7f, 2.8f, 17.3f, 2.8f, 22f, 12f);
        EYE.cubicTo(17.3f, 21.2f, 6.7f, 21.2f, 2f, 12f);
        EYE.close();
        EYE.addCircle(12f, 12f, 3.1f, Path.Direction.CW);
        TEXT.setTextAlign(Paint.Align.CENTER);
        TEXT.setFakeBoldText(true);
        for (int i = 0; i < rects.length; i++) {
            rects[i] = new RectF();
        }
        for (int i = 1; i < keys.length; i++) {
            keys[i] = new FunctionKey(i);
        }
    }

    static void attach(View view, int width, int height) {
        if (!(view instanceof InputControlsView)) {
            return;
        }
        InputControlsView input = (InputControlsView) view;
        if (owner.get() != input) {
            reset();
            owner = new WeakReference<>(input);
            Context ctx = input.getContext();
            slop = ViewConfiguration.get(ctx).getScaledTouchSlop();
            pinned = ctx.getSharedPreferences(SETTINGS, Context.MODE_PRIVATE).getInt(PINS, DEFAULT_PINS) & 0xFFF;
            input.postInvalidate();
        }
        touch.attach(input, width, height);
    }

    public static boolean isHidden() {
        return hidden;
    }

    public static void reset() {
        releaseKeys(owner.get());
        touch.cancel(owner.get());
        owner.clear();
        touch.reset();
        hidden = false;
        expanded = false;
        tip = null;
    }

    private static boolean isPinned(int id) {
        return (pinned & (1 << (id - 1))) != 0;
    }

    private static void hint(InputControlsView input, String text, long duration) {
        tip = text;
        tipUntil = SystemClock.uptimeMillis() + duration;
        input.postInvalidateDelayed(duration + 32L);
    }

    private static void togglePin(InputControlsView input, int id) {
        pinned ^= 1 << (id - 1);
        input.getContext().getSharedPreferences(SETTINGS, Context.MODE_PRIVATE).edit().putInt(PINS, pinned).apply();
        input.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
        hint(input, LABELS[id] + (isPinned(id) ? " закреплена" : " откреплена"), 1100L);
        input.invalidate();
    }

    private static void place(int id, float x, float y, float width, float height) {
        rects[id].set(x - width / 2f, y - height / 2f, x + width / 2f, y + height / 2f);
    }

    private static void layout(int width, int height) {
        for (RectF r : rects) {
            r.setEmpty();
        }
        float h = Math.min(height * 0.091f, width * 0.048f);
        float y = height * 0.14f;
        float margin = width * 0.016f;
        float gap = h * 0.19f;
        place(HIDE, margin + 0.5f * h, y, h, h);
        if (hidden) {
            return;
        }
        place(MENU, rects[HIDE].right + gap + 0.67f * h, y, 1.34f * h, h);
        place(EXPAND, width - margin - 0.69f * h, y, 1.38f * h, h);
        float left = rects[MENU].right + gap;
        float right = rects[EXPAND].left - gap;
        if (expanded) {
            float step = (right - left) / 12f;
            for (int i = 1; i <= 12; i++) {
                place(i, left + (i - 0.5f) * step, y, Math.min(step * 0.89f, h * 1.3f), h);
            }
        } else {
            int count = Integer.bitCount(pinned);
            float zoomX = width * 0.5f;
            float end = width * 0.82f;
            if (count > 3) {
                // Место под сброс масштаба резервируем заранее, чтобы клавиши не прыгали при зуме.
                zoomX = left + h * 0.9f;
                left += 1.8f * h + gap;
                end = right - h * 0.5f;
            }
            if (touch.scale() > 1f) {
                place(ZOOM, zoomX, y, h * 1.8f, h * 0.88f);
            }
            float step = Math.min(width * 0.1f, (end - left - h * 0.5f) / Math.max(1, count - 1));
            int slot = 0;
            for (int id = 12; id >= 1; id--) {
                if (isPinned(id)) {
                    place(id, end - slot * step, y, Math.min(h, step * 0.88f), h);
                    slot++;
                }
            }
        }
    }

    private static void drawEye(Canvas canvas, RectF button) {
        int saved = canvas.save();
        float unit = button.height() / 36f;
        canvas.translate(button.centerX() - 12f * unit, button.centerY() - 12f * unit);
        canvas.scale(unit, unit);
        EDGE.setColor(hidden ? 0xCDFFFFFF : 0xFFF2F7FC);
        EDGE.setStrokeWidth(1.9f);
        if (hidden) {
            // Оставляем просвет вокруг диагонали на любом фоне игры.
            int clip = canvas.save();
            canvas.rotate(45f, 12f, 12f);
            canvas.clipOutRect(-6f, 9.6f, 30f, 14.4f);
            canvas.rotate(-45f, 12f, 12f);
            canvas.drawPath(EYE, EDGE);
            canvas.restoreToCount(clip);
            canvas.drawLine(3f, 3f, 21f, 21f, EDGE);
        } else {
            canvas.drawPath(EYE, EDGE);
        }
        canvas.restoreToCount(saved);
    }

    public static void drawButton(Canvas canvas, int width, int height) {
        if (canvas == null || width <= 0 || height <= 0) {
            return;
        }
        layout(width, height);
        for (int id = 1; id < rects.length; id++) {
            RectF r = rects[id];
            if (r.isEmpty()) {
                continue;
            }
            float h = r.height();
            float radius = h * 0.24f;
            boolean bright = down(id) || (id == EXPAND && expanded);
            boolean marked = expanded && id <= 12 && isPinned(id);
            FILL.setColor(bright ? 0xD12E526A : hidden ? 0x6012161C : 0x99101820);
            EDGE.setStrokeWidth(Math.max(2f, h * 0.027f));
            EDGE.setColor(bright ? 0xF5A4DAFF : hidden ? 0x60FFFFFF : 0x82BCDBEE);
            if (marked) {
                EDGE.setColor(0xFF76E6CB);
                if (!bright) {
                    FILL.setColor(0xCA123B3A);
                }
            }
            canvas.drawRoundRect(r, radius, radius, FILL);
            canvas.drawRoundRect(r, radius, radius, EDGE);
            if (id == HIDE) {
                drawEye(canvas, r);
                continue;
            }
            String label;
            if (id == MENU) {
                label = "Меню";
            } else if (id == EXPAND) {
                label = "Fn";
            } else if (id == ZOOM) {
                label = Math.round(touch.scale() * 100f) + "% ↺";
            } else {
                label = LABELS[id];
            }
            TEXT.setColor(0xFFF2F7FC);
            TEXT.setTextSize(h * (id <= 12 || id == EXPAND ? 0.4f : 0.32f));
            float max = r.width() * 0.87f;
            float actual = TEXT.measureText(label);
            if (actual > max) {
                TEXT.setTextSize(TEXT.getTextSize() * max / actual);
            }
            float cx = r.centerX() - (id == EXPAND ? h * 0.16f : 0f);
            canvas.drawText(label, cx, r.centerY() - (TEXT.ascent() + TEXT.descent()) / 2, TEXT);
            if (marked) {
                EDGE.setStrokeWidth(h * 0.06f);
                canvas.drawLine(cx - h * 0.15f, r.bottom - h * 0.13f, cx + h * 0.15f, r.bottom - h * 0.13f, EDGE);
            }
            if (id == EXPAND) {
                float x = r.centerX() + 0.34f * h;
                float y = r.centerY();
                float d = expanded ? -0.07f * h : 0.07f * h;
                CHEVRON.rewind();
                CHEVRON.moveTo(x - 0.12f * h, y - d);
                CHEVRON.lineTo(x, y + d);
                CHEVRON.lineTo(x + 0.12f * h, y - d);
                EDGE.setColor(TEXT.getColor());
                EDGE.setStrokeWidth(h * 0.047f);
                canvas.drawPath(CHEVRON, EDGE);
            }
        }
        if (expanded && tip != null && SystemClock.uptimeMillis() < tipUntil) {
            float h = rects[EXPAND].height();
            float y = rects[EXPAND].bottom + h * 0.47f;
            TEXT.setTextSize(h * 0.32f);
            float half = TEXT.measureText(tip) * 0.5f + h * 0.39f;
            TIP.set(width * 0.5f - half, y - h * 0.34f, width * 0.5f + half, y + h * 0.34f);
            FILL.setColor(0xDF101820);
            canvas.drawRoundRect(TIP, h * 0.3f, h * 0.3f, FILL);
            canvas.drawText(tip, TIP.centerX(), y - (TEXT.ascent() + TEXT.descent()) / 2, TEXT);
        }
    }

    private static boolean down(int id) {
        for (int held : pressed) {
            if (held == id) {
                return true;
            }
        }
        return false;
    }

    private static void send(InputControlsView input, int id, boolean state) {
        if (input != null && input.getXServer() != null && (id == MENU || (id >= 1 && id <= 12))) {
            Binding binding = id == MENU ? Binding.KEY_ESC : Binding.valueOf("KEY_" + LABELS[id]);
            input.handleInputEvent(binding, state);
        }
    }

    private static final class FunctionKey implements Runnable {
        private final int id;
        private boolean waiting;
        private boolean sent;
        private long deadline;

        FunctionKey(int id) {
            this.id = id;
        }

        void start(InputControlsView input, long time) {
            cancel(input);
            if (expanded) {
                // Пока ждём удержание, команда не должна попасть в игру.
                waiting = true;
                deadline = time + ViewConfiguration.getLongPressTimeout();
                input.postDelayed(this, Math.max(0L, deadline - SystemClock.uptimeMillis()));
            } else {
                send(input, id, true);
                sent = true;
            }
        }

        boolean outside(float x, float y) {
            RectF r = rects[id];
            return x < r.left - slop || x > r.right + slop || y < r.top - slop || y > r.bottom + slop;
        }

        void finish(InputControlsView input, MotionEvent event, int index) {
            if (!waiting || outside(event.getX(index), event.getY(index))) {
                cancel(input);
                return;
            }
            input.removeCallbacks(this);
            waiting = false;
            if (event.getEventTime() >= deadline) {
                togglePin(input, id);
                return;
            }
            // Игра должна успеть увидеть короткое нажатие между двумя кадрами.
            send(input, id, true);
            sent = true;
            if (!input.postDelayed(this, 70L)) {
                cancel(input);
            }
        }

        void cancel(InputControlsView input) {
            if (input != null) {
                input.removeCallbacks(this);
                if (sent) {
                    send(input, id, false);
                }
            }
            waiting = false;
            sent = false;
        }

        @Override public void run() {
            InputControlsView input = owner.get();
            if (waiting && input != null && expanded && down(id) && input.hasWindowFocus()) {
                waiting = false;
                togglePin(input, id);
            } else {
                cancel(input);
            }
        }
    }

    private static void releaseKeys(InputControlsView input) {
        for (int id = 1; id < keys.length; id++) {
            if (keys[id].waiting || keys[id].sent) {
                keys[id].cancel(input);
            }
        }
        if (down(MENU)) {
            send(input, MENU, false);
        }
        Arrays.fill(pressed, 0);
    }

    private static int press(InputControlsView input, int pointer, int id, long time) {
        if (down(id)) {
            return 1;
        }
        if (id == HIDE) {
            releaseKeys(input);
            touch.cancel(input);
            hidden = !hidden;
            expanded = false;
        } else if (id == EXPAND) {
            releaseKeys(input);
            expanded = !expanded;
            if (expanded) {
                hint(input, "Удерживай клавишу, чтобы закрепить или открепить", 2800L);
            }
        } else if (id == ZOOM) {
            touch.resetZoom();
        } else if (id <= 12) {
            keys[id].start(input, time);
        } else {
            send(input, id, true);
        }
        pressed[pointer] = id;
        // Код 2 отпускает все кнопки профиля, код 3 обновляет вид и даёт тактильный отклик.
        return id == HIDE && hidden ? 2 : 3;
    }

    public static int handleTouch(MotionEvent event, int width, int height) {
        if (DgrLoadingOverlay.consumeTouch(event)) {
            return 1;
        }
        InputControlsView input = owner.get();
        if (input == null || event == null || input.getTouchpadView() == null || input.getProfile() == null) {
            return 0;
        }
        int action = event.getActionMasked();
        if (action == MotionEvent.ACTION_CANCEL || action == MotionEvent.ACTION_DOWN) {
            releaseKeys(input);
            touch.cancel(input);
            if (action == MotionEvent.ACTION_CANCEL) {
                input.invalidate();
                return 0;
            }
        }
        if (event.getToolType(0) != MotionEvent.TOOL_TYPE_FINGER) {
            return 0;
        }
        int index = event.getActionIndex();
        int id = event.getPointerId(index);
        if (id < 0 || id >= pressed.length) {
            return 0;
        }
        if (action == MotionEvent.ACTION_DOWN || action == MotionEvent.ACTION_POINTER_DOWN) {
            layout(width, height);
            for (int i = 1; i < rects.length; i++) {
                if (rects[i].contains(event.getX(index), event.getY(index))) {
                    return press(input, id, i, event.getEventTime());
                }
            }
        } else if (action == MotionEvent.ACTION_MOVE && expanded) {
            for (int i = 0; i < event.getPointerCount(); i++) {
                int pointer = event.getPointerId(i);
                if (pointer < 0 || pointer >= pressed.length) {
                    continue;
                }
                int key = pressed[pointer];
                if (key >= 1 && key <= 12 && keys[key].waiting
                        && keys[key].outside(event.getX(i), event.getY(i))) {
                    keys[key].cancel(input);
                    pressed[pointer] = -1;
                    input.invalidate();
                }
            }
        } else if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_POINTER_UP) {
            if (pressed[id] != 0) {
                int key = pressed[id];
                if (key >= 1 && key <= 12) {
                    keys[key].finish(input, event, index);
                } else if (key == MENU) {
                    send(input, MENU, false);
                }
                pressed[id] = 0;
                input.invalidate();
                return 1;
            }
        }
        return touch.route(input, event, hidden);
    }
}
