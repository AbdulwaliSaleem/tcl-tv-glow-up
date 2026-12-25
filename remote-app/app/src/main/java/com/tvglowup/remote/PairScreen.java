package com.tvglowup.remote;

import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.io.IOException;
import java.security.GeneralSecurityException;

/** Asks the TV to show a code and lets the user type it. The keys only offer characters a code can have. */
final class PairScreen implements MainActivity.Screen {
    private final MainActivity a;
    private final Look look;
    private final Identity me;
    private final String name, host, service;
    private final LinearLayout page, boxes, keys;
    private final TextView title, info, again;
    private final StringBuilder code = new StringBuilder();
    private Pairing pairing;
    private boolean closed, busy;

    PairScreen(MainActivity a, Identity me, String name, String host, String service) {
        this.a = a; this.me = me; this.name = name; this.host = host; this.service = service;
        look = a.look;
        page = look.column();
        title = look.label("", 30, look.text, look.medium);
        page.addView(title, look.wide(28));
        info = look.label("", 16, look.sub, look.regular);
        info.setLineSpacing(look.dp(3), 1);
        info.setMinLines(2);
        page.addView(info, look.wide(10));
        boxes = look.row();
        for (int i = 0; i < Pairing.CODE_LENGTH; i++) {
            TextView b = look.label("", 28, look.text, look.medium);
            b.setGravity(Gravity.CENTER);
            b.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);   // the row reads the whole code out instead
            LinearLayout.LayoutParams p = Look.size(0, look.dp(62), 1);
            p.leftMargin = p.rightMargin = look.dp(4);
            boxes.addView(b, p);
        }
        page.addView(boxes, look.wide(22));
        page.addView(new View(a), Look.size(-1, 0, 1));
        keys = look.column();
        String[] rows = {"1234", "5678", "90AB", "CDEF"};
        for (String r : rows) {
            LinearLayout row = look.row();
            for (char c : r.toCharArray()) row.addView(key(String.valueOf(c), v -> type(c)), cell());
            keys.addView(row);
        }
        LinearLayout last = look.row();
        View del = look.icon(R.drawable.ic_backspace, look.text, 14, "Delete");
        del.setBackground(look.keyFace(22));
        del.setOnClickListener(v -> { a.feedback.press(v, Feedback.BACK); if (!busy && code.length() > 0) { code.setLength(code.length() - 1); draw(); } });
        again = look.button("Show a new code", false);
        again.setOnClickListener(v -> { a.feedback.press(v, Feedback.OK); ask(); });
        LinearLayout.LayoutParams p = cell();
        p.weight = 3;
        last.addView(again, p);
        last.addView(del, cell());
        keys.addView(last);
        page.addView(keys);
        ask();
    }

    private LinearLayout.LayoutParams cell() {
        LinearLayout.LayoutParams p = Look.size(0, look.dp(56), 1);
        p.setMargins(look.dp(4), look.dp(4), look.dp(4), look.dp(4));
        return p;
    }

    private TextView key(String s, View.OnClickListener l) {
        TextView t = look.label(s, 22, look.text, look.medium);
        t.setGravity(Gravity.CENTER);
        t.setBackground(look.keyFace(22));
        t.setOnClickListener(v -> { a.feedback.press(v, Feedback.MOVE); l.onClick(v); });
        return t;
    }

    private void ask() {
        if (busy) return;
        final Pairing old = pairing;
        pairing = null;
        code.setLength(0);
        busy(true, "Asking the TV…", "A code will appear on " + name + ".");
        a.work.execute(() -> {
            if (old != null) old.close();
            Pairing p = null;
            String wrong = null;
            try { p = new Pairing(a.dialer, host, Pairing.PORT, me, a.phoneName()); }
            catch (TvLink.Refused e) { wrong = "Something answered at " + host + ", but it isn't a TV this app can pair with."; }
            catch (IOException | GeneralSecurityException | RuntimeException e) { wrong = "Can't reach " + name + " at " + host + ". Check that it's on and on the same Wi-Fi, then tap “Show a new code”."; }
            final Pairing got = p;
            final String problem = wrong;
            a.main.post(() -> {
                if (closed) { if (got != null) a.work.execute(got::close); return; }
                pairing = got;
                if (problem == null) busy(false, "Type the code", "Look at your TV. It shows 6 letters and numbers.");
                else busy(false, "No answer", problem);
            });
        });
    }

    private void busy(boolean b, String t, String i) {
        busy = b;
        title.setText(t);
        info.setText(i);
        info.setTextColor(look.sub);
        draw();
    }

    private void draw() {
        boolean ready = !busy && pairing != null;
        for (int i = 0; i < boxes.getChildCount(); i++) {
            TextView b = (TextView) boxes.getChildAt(i);
            b.setText(i < code.length() ? code.substring(i, i + 1) : "");
            android.graphics.drawable.GradientDrawable g = look.box(look.key, 16);
            g.setStroke(look.dp(i == code.length() && ready ? 2 : 1), i == code.length() && ready ? look.accent : look.keyLine);
            b.setBackground(g);
        }
        boxes.setAlpha(ready ? 1 : .4f);
        for (int i = 0; i < 4; i++) keys.getChildAt(i).setAlpha(ready ? 1 : .4f);
        again.setAlpha(busy ? .4f : 1);
        boxes.setContentDescription("Code so far: " + code);
    }

    private void type(char c) {
        if (busy || pairing == null || code.length() >= Pairing.CODE_LENGTH) return;
        code.append(c);
        draw();
        if (code.length() < Pairing.CODE_LENGTH) return;
        final String typed = code.toString();
        final Pairing p = pairing;
        busy(true, "Checking…", "One moment.");
        a.work.execute(() -> {
            Exception wrong = null;
            try { p.finish(typed); p.close(); } catch (IOException | GeneralSecurityException | RuntimeException e) { wrong = e; }
            final Exception problem = wrong;
            a.main.post(() -> {
                if (closed) return;
                if (problem == null) { closed = true; a.paired(name, host, service, p.tvCertificate()); return; }
                code.setLength(0);
                if (problem instanceof Pairing.WrongCode) busy(false, "Not quite", "That code doesn't match. Check the TV and type it again.");
                else { pairing = null; busy(false, "The TV stopped waiting", "Tap “Show a new code” to try again."); }
                info.setTextColor(Look.POWER);
                boxes.setTranslationX(look.dp(14));
                boxes.animate().translationX(0).setInterpolator(new android.view.animation.BounceInterpolator()).setDuration(450).start();
            });
        });
    }

    @Override public View view() { return page; }
    @Override public void insets(int top, int bottom) { page.setPadding(look.dp(20), top + look.dp(20), look.dp(20), bottom + look.dp(16)); }
    @Override public void close() {
        closed = true;
        final Pairing p = pairing;
        pairing = null;
        if (p != null) a.work.execute(p::close);
    }
}
