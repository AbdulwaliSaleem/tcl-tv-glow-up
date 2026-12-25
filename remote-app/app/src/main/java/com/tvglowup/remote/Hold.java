package com.tvglowup.remote;

import android.annotation.SuppressLint;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;

/** Makes a view behave like a button on a real remote: quick press, and press and hold. */
final class Hold implements View.OnTouchListener {
    interface Keys {
        void press(int key);
        void holdStart(int key);
        void holdEnd(int key);
    }

    private static final int WAIT_MS = 400, STEP_MS = 90;
    private final Keys keys;
    private final Feedback feedback;
    private final int key, sound;
    /** true: act at once and repeat while held (arrows, volume). false: act on release, or as a long press when held. */
    private final boolean repeats;
    private boolean held;
    private View view;
    private final Runnable later = new Runnable() {
        @Override public void run() {
            if (repeats) { keys.press(key); view.postDelayed(this, STEP_MS); }
            else { held = true; feedback.buzz(view, HapticFeedbackConstants.LONG_PRESS); keys.holdStart(key); }
        }
    };

    Hold(Keys keys, Feedback feedback, int key, boolean repeats, int sound) {
        this.keys = keys; this.feedback = feedback; this.key = key; this.repeats = repeats; this.sound = sound;
    }

    /** Also answers clicks from screen readers, which do not send touches. */
    @SuppressLint("ClickableViewAccessibility") Hold on(View v) {
        v.setClickable(true);
        v.setOnTouchListener(this);
        v.setOnClickListener(x -> { feedback.press(v, sound); keys.press(key); });
        return this;
    }

    @SuppressLint("ClickableViewAccessibility") @Override public boolean onTouch(View v, MotionEvent e) {
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN: down(v); v.animate().scaleX(.94f).scaleY(.94f).setDuration(60).start(); return true;
            case MotionEvent.ACTION_UP: up(true); v.animate().scaleX(1).scaleY(1).setDuration(160).start(); return true;
            case MotionEvent.ACTION_CANCEL: up(false); v.animate().scaleX(1).scaleY(1).setDuration(160).start(); return true;
            default: return true;
        }
    }

    void down(View v) {
        view = v;
        held = false;
        v.setPressed(true);
        feedback.press(v, sound);
        if (repeats) keys.press(key);
        v.postDelayed(later, WAIT_MS);
    }

    void up(boolean finished) {
        if (view == null) return;
        view.removeCallbacks(later);
        view.setPressed(false);
        if (!repeats) { if (held) keys.holdEnd(key); else if (finished) keys.press(key); }
        held = false;
        view = null;
    }
}
