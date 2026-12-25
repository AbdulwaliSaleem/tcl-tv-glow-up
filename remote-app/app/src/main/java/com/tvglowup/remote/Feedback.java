package com.tvglowup.remote;

import android.content.Context;
import android.media.AudioAttributes;
import android.media.SoundPool;
import android.view.HapticFeedbackConstants;
import android.view.View;

/** The creamy click from the TV's home screen, plus a light vibration. Both can be switched off. */
final class Feedback {
    static final int MOVE = 0, OK = 1, BACK = 2;
    private final SoundPool pool;
    private final int[] ids;
    private final Store store;

    Feedback(Context c, Store store) {
        this.store = store;
        pool = new SoundPool.Builder().setMaxStreams(4).setAudioAttributes(new AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()).build();
        ids = new int[]{pool.load(c, R.raw.press_move, 1), pool.load(c, R.raw.press_ok, 1), pool.load(c, R.raw.press_back, 1)};
    }

    void press(View v, int kind) {
        if (store.on("sound", true)) pool.play(ids[kind], 1, 1, 1, 0, 1);
        buzz(v, HapticFeedbackConstants.KEYBOARD_TAP);
    }

    void buzz(View v, int how) { if (store.on("vibrate", true)) v.performHapticFeedback(how); }

    void release() { pool.release(); }
}
