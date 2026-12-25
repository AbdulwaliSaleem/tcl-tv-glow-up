package com.tvglowup.remote;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.FrameLayout;

/** The big round pad: four directions around an OK button. */
final class PadView extends FrameLayout {
    private static final int[] KEYS = {KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_CENTER};
    private static final String[] NAMES = {"Right", "Down", "Left", "Up", "OK"};
    private static final int OK = 4;
    private static final float MIDDLE = .40f;

    private final Look look;
    private final Hold[] holds = new Hold[5];
    private final View[] parts = new View[5];   // invisible; they give screen readers something to find
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF oval = new RectF();
    private final Path arrow = new Path();
    private int down = -1;

    PadView(Context c, Look look, Hold.Keys keys, Feedback feedback) {
        super(c);
        this.look = look;
        setWillNotDraw(false);
        for (int i = 0; i < 5; i++) {
            holds[i] = new Hold(keys, feedback, KEYS[i], i != OK, i == OK ? Feedback.OK : Feedback.MOVE);
            final int part = i;
            parts[i] = new View(c);
            parts[i].setContentDescription(NAMES[i]);
            parts[i].setClickable(true);
            parts[i].setOnClickListener(v -> { feedback.press(v, part == OK ? Feedback.OK : Feedback.MOVE); keys.press(KEYS[part]); });
            parts[i].setAccessibilityDelegate(new AccessibilityDelegate() {
                @Override public void onInitializeAccessibilityNodeInfo(View v, AccessibilityNodeInfo n) { super.onInitializeAccessibilityNodeInfo(v, n); n.setClassName("android.widget.Button"); }
            });
            addView(parts[i]);
        }
    }

    @Override protected void onMeasure(int w, int h) {
        int s = Math.min(MeasureSpec.getSize(w), MeasureSpec.getSize(h));
        super.onMeasure(MeasureSpec.makeMeasureSpec(s, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(s, MeasureSpec.EXACTLY));
    }

    @Override protected void onLayout(boolean changed, int l, int t, int r, int b) {
        int s = r - l, a = Math.round(s * .30f), z = s - a;
        parts[0].layout(z, a, s, z); parts[1].layout(a, z, z, s); parts[2].layout(0, a, a, z); parts[3].layout(a, 0, z, a); parts[4].layout(a, a, z, z);
    }

    @Override public boolean onInterceptTouchEvent(MotionEvent e) { return true; }

    @SuppressLint("ClickableViewAccessibility") @Override public boolean onTouchEvent(MotionEvent e) {
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN: {
                int part = partAt(e.getX(), e.getY());
                if (part < 0) return false;
                getParent().requestDisallowInterceptTouchEvent(true);
                down = part;
                holds[part].down(this);
                invalidate();
                return true;
            }
            case MotionEvent.ACTION_UP: case MotionEvent.ACTION_CANCEL:
                if (down >= 0) holds[down].up(e.getActionMasked() == MotionEvent.ACTION_UP);
                down = -1;
                invalidate();
                return true;
            default: return down >= 0;
        }
    }

    private int partAt(float x, float y) {
        float r = getWidth() / 2f, dx = x - r, dy = y - r, far = (float) Math.hypot(dx, dy);
        if (far > r) return -1;
        if (far < r * MIDDLE) return OK;
        return (int) Math.floor((Math.toDegrees(Math.atan2(dy, dx)) + 405) % 360 / 90);   // 0 = right, then clockwise
    }

    @Override protected void onDraw(Canvas c) {
        float r = getWidth() / 2f, edge = look.dp(1);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(look.key);
        c.drawCircle(r, r, r - edge, paint);
        if (down >= 0 && down != OK) {
            paint.setColor(look.keyDown);
            oval.set(edge, edge, 2 * r - edge, 2 * r - edge);
            c.drawArc(oval, down * 90 - 45, 90, true, paint);
        }
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(edge);
        paint.setColor(look.keyLine);
        c.drawCircle(r, r, r - edge, paint);
        for (int i = 0; i < 4; i++) {
            c.save();
            c.rotate(i * 90, r, r);
            float x = r + r * .70f, a = r * .062f;
            arrow.rewind();
            arrow.moveTo(x - a * .55f, r - a); arrow.lineTo(x + a * .45f, r); arrow.lineTo(x - a * .55f, r + a);
            paint.setStrokeWidth(look.dp(2.6f));
            paint.setStrokeCap(Paint.Cap.ROUND);
            paint.setStrokeJoin(Paint.Join.ROUND);
            paint.setColor(down == i ? look.accent : look.text);
            c.drawPath(arrow, paint);
            c.restore();
        }
        float m = r * MIDDLE * (down == OK ? .94f : 1);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(look.bg);
        c.drawCircle(r, r, r * MIDDLE + look.dp(5), paint);
        paint.setColor(look.accent);
        c.drawCircle(r, r, m, paint);
        paint.setColor(look.onAccent);
        paint.setTypeface(look.medium);
        paint.setTextAlign(Paint.Align.CENTER);
        paint.setTextSize(m * .52f);
        c.drawText("OK", r, r + m * .185f, paint);
    }
}
