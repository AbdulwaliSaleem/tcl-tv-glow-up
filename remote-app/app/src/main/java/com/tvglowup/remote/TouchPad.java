package com.tvglowup.remote;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.view.HapticFeedbackConstants;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;

/** Swipe to move, tap for OK, hold for a long press. */
final class TouchPad extends View {
    private final Look look;
    private final Hold.Keys keys;
    private final Feedback feedback;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final int step, slop;
    private float x, y, atX, atY;
    private boolean touching, moved, held;
    private final Runnable longPress = new Runnable() {
        @Override public void run() { held = true; feedback.buzz(TouchPad.this, HapticFeedbackConstants.LONG_PRESS); keys.holdStart(KeyEvent.KEYCODE_DPAD_CENTER); }
    };

    TouchPad(Context c, Look look, Hold.Keys keys, Feedback feedback) {
        super(c);
        this.look = look; this.keys = keys; this.feedback = feedback;
        step = look.dp(46);
        slop = ViewConfiguration.get(c).getScaledTouchSlop();
        setBackground(look.keyFace(32));
        setContentDescription("Touchpad: swipe to move, tap for OK");
    }

    @SuppressLint("ClickableViewAccessibility") @Override public boolean onTouchEvent(MotionEvent e) {
        atX = e.getX(); atY = e.getY();
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                x = atX; y = atY; touching = true; moved = held = false;
                postDelayed(longPress, 500);
                break;
            case MotionEvent.ACTION_MOVE: follow(); break;
            case MotionEvent.ACTION_UP: case MotionEvent.ACTION_CANCEL:
                follow();   // the last bit of a fast swipe can arrive together with the lift
                removeCallbacks(longPress);
                if (held) keys.holdEnd(KeyEvent.KEYCODE_DPAD_CENTER);
                else if (!moved && e.getActionMasked() == MotionEvent.ACTION_UP) { feedback.press(this, Feedback.OK); keys.press(KeyEvent.KEYCODE_DPAD_CENTER); }
                touching = false;
                break;
            default: return true;
        }
        invalidate();
        return true;
    }

    /** One arrow press for every step the finger has moved. */
    private void follow() {
        if (held) return;
        float dx = atX - x, dy = atY - y;
        if (!moved && Math.hypot(dx, dy) > slop) { moved = true; removeCallbacks(longPress); }
        while (Math.max(Math.abs(dx), Math.abs(dy)) >= step) {
            boolean side = Math.abs(dx) > Math.abs(dy);
            int way = (side ? dx : dy) > 0 ? 1 : -1;
            feedback.press(this, Feedback.MOVE);
            keys.press(side ? way > 0 ? KeyEvent.KEYCODE_DPAD_RIGHT : KeyEvent.KEYCODE_DPAD_LEFT : way > 0 ? KeyEvent.KEYCODE_DPAD_DOWN : KeyEvent.KEYCODE_DPAD_UP);
            if (side) { x += way * step; y = atY; } else { y += way * step; x = atX; }   // forget small drift sideways
            dx = atX - x; dy = atY - y;
        }
    }

    @Override protected void onDraw(Canvas c) {
        if (touching) {
            paint.setColor(look.accent);
            paint.setAlpha(60); c.drawCircle(atX, atY, look.dp(34), paint);
            paint.setAlpha(255); c.drawCircle(atX, atY, look.dp(12), paint);
            return;
        }
        paint.setColor(look.sub);
        paint.setTypeface(look.regular);
        paint.setTextAlign(Paint.Align.CENTER);
        paint.setTextSize(look.dp(16));
        c.drawText("Swipe to move", getWidth() / 2f, getHeight() / 2f - look.dp(6), paint);
        c.drawText("Tap for OK", getWidth() / 2f, getHeight() / 2f + look.dp(18), paint);
    }
}
