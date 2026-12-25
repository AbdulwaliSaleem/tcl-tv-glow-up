package com.tvglowup.remote;

import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.HashMap;
import java.util.Map;

/** Lists the TVs on the Wi-Fi. An address can be typed in when a TV does not show up. */
final class FindScreen implements MainActivity.Screen {
    private final MainActivity a;
    private final Look look;
    private final ScrollView scroll;
    private final LinearLayout page, list;
    private final TextView hint;
    private final Map<String, View> seen = new HashMap<>();
    private final Runnable slow = this::explain;

    FindScreen(MainActivity a) {
        this.a = a;
        look = a.look;
        scroll = new ScrollView(a);
        page = look.column();
        scroll.addView(page);
        page.addView(look.label("Find your TV", 32, look.text, look.medium), look.wide(28));
        TextView sub = look.label("Turn the TV on, and keep this phone on the same Wi-Fi.", 16, look.sub, look.regular);
        sub.setLineSpacing(look.dp(3), 1);
        page.addView(sub, look.wide(10));

        list = look.column();
        page.addView(list, look.wide(22));
        LinearLayout busy = look.row();
        ProgressBar spin = new ProgressBar(a);
        spin.setIndeterminateTintList(android.content.res.ColorStateList.valueOf(look.accent));
        busy.addView(spin, Look.size(look.dp(26), look.dp(26), 0));
        hint = look.label("Looking for TVs…", 15, look.sub, look.regular);
        hint.setLineSpacing(look.dp(3), 1);
        LinearLayout.LayoutParams h = Look.size(0, -2, 1);
        h.leftMargin = look.dp(12);
        busy.addView(hint, h);
        page.addView(busy, look.wide(18));

        page.addView(look.label("Or type the TV's address", 15, look.text, look.medium), look.wide(40));
        LinearLayout manual = look.row();
        EditText ip = new EditText(a);
        ip.setHint("192.168.1.20");
        ip.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        ip.setKeyListener(android.text.method.DigitsKeyListener.getInstance("0123456789."));
        ip.setImeOptions(EditorInfo.IME_ACTION_GO);
        ip.setContentDescription("TV address");
        ip.setTextColor(look.text);
        ip.setHintTextColor(look.sub & 0x99FFFFFF);
        ip.setTypeface(look.regular);
        ip.setTextSize(17);
        ip.setBackground(look.keyFace(20));
        ip.setPadding(look.dp(18), look.dp(14), look.dp(18), look.dp(14));
        manual.addView(ip, Look.size(0, -2, 1));
        TextView go = look.button("Connect", true);
        LinearLayout.LayoutParams g = Look.size(-2, -2, 0);
        g.leftMargin = look.dp(10);
        manual.addView(go, g);
        page.addView(manual, look.wide(12));
        page.addView(look.label("On the TV: Settings, Network, then your Wi-Fi's name.", 14, look.sub, look.regular), look.wide(10));
        go.setOnClickListener(v -> {
            String s = ip.getText().toString().trim();
            if (validAddress(s)) a.pair("your TV", s, ""); else ip.setError("Four numbers with dots, like 192.168.1.20");
        });
        ip.setOnEditorActionListener((v, id, e) -> go.performClick());
        search();
    }

    static boolean validAddress(String s) {
        String[] p = s.split("\\.", -1);
        if (p.length != 4) return false;
        for (String n : p) if (!n.matches("\\d{1,3}") || Integer.parseInt(n) > 255) return false;
        return true;
    }

    void search() {
        a.finder.start(this::add);
        a.main.removeCallbacks(slow);
        a.main.postDelayed(slow, 8000);
    }

    private void explain() {
        if (seen.isEmpty()) hint.setText("Still looking. Check that the TV is on and that both are on the same Wi-Fi, or type its address below.");
    }

    private void add(String name, String host) {
        View old = seen.remove(host);
        if (old != null) list.removeView(old);
        LinearLayout card = look.row();
        card.setBackground(look.keyFace(24));
        card.setPadding(look.dp(10), look.dp(12), look.dp(18), look.dp(12));
        card.addView(look.icon(R.drawable.ic_tv, look.accent, 8, null), Look.size(look.dp(44), look.dp(44), 0));
        LinearLayout words = look.column();
        words.addView(look.label(name, 18, look.text, look.medium));
        words.addView(look.label(host, 14, look.sub, look.regular), look.wide(4));
        LinearLayout.LayoutParams w = Look.size(0, -2, 1);
        w.leftMargin = look.dp(10);
        card.addView(words, w);
        TextView go = look.label("Pair", 16, look.accent, look.medium);
        go.setGravity(Gravity.CENTER);
        card.addView(go);
        card.setOnClickListener(v -> { a.feedback.press(v, Feedback.OK); a.pair(name, host, name); });
        list.addView(card, look.wide(seen.isEmpty() ? 0 : 10));
        seen.put(host, card);
        Look.fadeIn(card);
        hint.setText("Not your TV? Still looking…");
    }

    @Override public View view() { return scroll; }
    @Override public void insets(int top, int bottom) { page.setPadding(look.dp(24), top + look.dp(20), look.dp(24), bottom + look.dp(24)); }
    @Override public void close() { a.main.removeCallbacks(slow); a.finder.stop(); }
}
