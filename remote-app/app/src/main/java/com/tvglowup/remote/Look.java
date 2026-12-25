package com.tvglowup.remote;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Colours, fonts and small building blocks, in a dark and a light version like the TV's home screen. */
final class Look {
    final boolean dark;
    final int bg, key, keyDown, keyLine, text, sub, accent, onAccent;
    static final int POWER = 0xFFFF6B6B;
    final Typeface light, regular, medium;
    private final Context c;
    private final float d;

    Look(Context c, boolean dark) {
        this.c = c;
        this.dark = dark;
        d = c.getResources().getDisplayMetrics().density;
        bg = dark ? 0xFF0A0712 : 0xFFF1F2F6;
        key = dark ? 0xFF1B1824 : Color.WHITE;
        keyDown = dark ? 0xFF35303F : 0xFFDDE0E8;
        keyLine = dark ? 0x1FFFFFFF : 0x14000000;
        text = dark ? Color.WHITE : 0xFF16141C;
        sub = dark ? 0xFFA9A6B4 : 0xFF5F5C6B;
        accent = dark ? 0xFFF2C14E : 0xFF0E7A4B;
        onAccent = dark ? 0xFF1A1405 : Color.WHITE;
        light = c.getResources().getFont(R.font.outfit_light);
        regular = c.getResources().getFont(R.font.outfit_regular);
        medium = c.getResources().getFont(R.font.outfit_medium);
    }

    int dp(float v) { return Math.round(v * d); }

    GradientDrawable box(int color, float radius) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(radius * d);
        return g;
    }

    /** A button face that lights up while pressed. */
    Drawable face(int normal, int pressed, int line, float radius) {
        StateListDrawable s = new StateListDrawable();
        GradientDrawable down = box(pressed, radius), up = box(normal, radius);
        if (line != 0) { up.setStroke(Math.max(1, dp(1)), line); down.setStroke(Math.max(1, dp(1)), line); }
        s.addState(new int[]{android.R.attr.state_pressed}, down);
        s.addState(new int[0], up);
        s.setExitFadeDuration(180);
        return s;
    }

    Drawable keyFace(float radius) { return face(key, keyDown, keyLine, radius); }

    TextView label(CharSequence s, float sp, int color, Typeface font) {
        TextView t = new TextView(c);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(color);
        t.setTypeface(font);
        t.setIncludeFontPadding(false);
        return t;
    }

    ImageView icon(int res, int color, float size, String says) {
        ImageView v = new ImageView(c);
        v.setImageResource(res);
        v.setImageTintList(ColorStateList.valueOf(color));
        v.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
        int pad = dp(size);
        v.setPadding(pad, pad, pad, pad);
        v.setContentDescription(says);
        return v;
    }

    TextView button(String s, boolean strong) {
        TextView t = label(s, 16, strong ? onAccent : text, medium);
        t.setGravity(Gravity.CENTER);
        t.setPadding(dp(22), dp(15), dp(22), dp(15));
        t.setBackground(strong ? face(accent, accent & 0xCCFFFFFF, 0, 28) : keyFace(28));
        t.setClickable(true);
        t.setFocusable(true);
        return t;
    }

    LinearLayout row() { LinearLayout l = new LinearLayout(c); l.setGravity(Gravity.CENTER_VERTICAL); l.setClipChildren(false); return l; }

    LinearLayout column() { LinearLayout l = row(); l.setOrientation(LinearLayout.VERTICAL); l.setGravity(Gravity.NO_GRAVITY); return l; }

    static LinearLayout.LayoutParams size(int w, int h, float weight) { return new LinearLayout.LayoutParams(w, h, weight); }

    LinearLayout.LayoutParams wide(float topMargin) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        p.topMargin = dp(topMargin);
        return p;
    }

    static void fadeIn(View v) { v.setAlpha(0); v.animate().alpha(1).setDuration(220).start(); }
}
