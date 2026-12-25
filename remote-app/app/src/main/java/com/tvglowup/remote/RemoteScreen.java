package com.tvglowup.remote;

import android.app.Dialog;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Shader;
import android.graphics.drawable.PaintDrawable;
import android.graphics.drawable.ShapeDrawable;
import android.graphics.drawable.shapes.RectShape;
import android.text.InputType;
import android.util.DisplayMetrics;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;

/** The remote itself. */
final class RemoteScreen implements MainActivity.Screen {
    private static final int[] PHOTOS = {R.drawable.photo_0, R.drawable.photo_1, R.drawable.photo_2, R.drawable.photo_3, R.drawable.photo_4,
            R.drawable.photo_5, R.drawable.photo_6, R.drawable.photo_7, R.drawable.photo_8};
    /** Which part shows when the header is flatter than the photo: 0 = the top (heads near the edge), 1 = the bottom. */
    private static final float[] PART = {0, 0, .6f, .5f, .15f, 0, .1f, .4f, .1f};
    private static final long PHOTO_MS = 10 * 60 * 1000;
    private static final int LIVE = 0xFF4CD787, WAIT = 0xFFF2C14E, OFF = 0xFF8D8A99;

    /** An app button. The link is the app's package name, or empty for the TV's own Live TV key. */
    private static final class App {
        final String label, link; final int back, ink;
        App(String label, String link, int back, int ink) { this.label = label; this.link = link; this.back = back; this.ink = ink; }
    }
    private static final App[] APPS = {
            new App("YouTube", "com.google.android.youtube.tv", 0xFFFF0033, Color.WHITE),
            new App("NETFLIX", "com.netflix.ninja", 0xFF141414, 0xFFE50914),
            new App("prime video", "com.amazon.amazonvideo.livingroom", 0xFF0578FF, Color.WHITE),
            new App("PTV Sports", "com.abrish.ptvsports.cricket.tv", 0xFF0B6B3A, Color.WHITE),
            new App("Live TV", "", 0xFF4B3F8F, Color.WHITE)};

    private final MainActivity a;
    private final Look look;
    private final FrameLayout root, pad;
    private final LinearLayout page, headTop, controls;
    private final ImageView photo;
    private final TextView status;
    private final View dot;
    private final ImageView[] modes = new ImageView[3];
    private final TextView level;
    private final ImageView speaker;
    private final int rowHeight;
    private int shown = -1;
    private Dialog sheet;
    private boolean keyboardOpen;
    private final Runnable nextPhoto = this::photo, settle = this::refresh;

    RemoteScreen(MainActivity a) {
        this.a = a;
        look = a.look;
        DisplayMetrics m = a.getResources().getDisplayMetrics();
        float tall = m.heightPixels / m.density;
        rowHeight = look.dp(tall < 700 ? 46 : 56);
        root = new FrameLayout(a);
        page = look.column();
        root.addView(page);

        // Photo header
        FrameLayout head = new FrameLayout(a);
        page.addView(head, Look.size(-1, look.dp(tall < 700 ? 165 : Math.min(290, tall * .30f)), 0));
        photo = new ImageView(a);
        photo.setScaleType(ImageView.ScaleType.MATRIX);
        photo.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> { if (r - l != or - ol || b - t != ob - ot) frame(); });
        photo.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        head.addView(photo, new FrameLayout.LayoutParams(-1, -1));
        View shade = new View(a);
        shade.setBackground(shade(look.bg));
        head.addView(shade, new FrameLayout.LayoutParams(-1, -1));

        headTop = look.row();
        int glass = 0x73000000, glassDown = 0xB3000000;
        ImageView mode = round(look.dark ? R.drawable.ic_light_mode : R.drawable.ic_dark_mode, look.dark ? "Light mode" : "Dark mode", Color.WHITE, glass, glassDown);
        mode.setOnClickListener(v -> { a.feedback.press(v, Feedback.OK); a.setDark(!look.dark); });
        ImageView more = round(R.drawable.ic_more, "Options", Color.WHITE, glass, glassDown);
        more.setOnClickListener(v -> { a.feedback.press(v, Feedback.OK); options(); });
        ImageView power = round(R.drawable.ic_power, "Power", Look.POWER, glass, glassDown);
        new Hold(a, a.feedback, KeyEvent.KEYCODE_POWER, false, Feedback.BACK).on(power);
        headTop.addView(power, Look.size(look.dp(48), look.dp(48), 0));
        headTop.addView(new View(a), Look.size(0, 1, 1));
        headTop.addView(mode, Look.size(look.dp(44), look.dp(44), 0));
        LinearLayout.LayoutParams mp = Look.size(look.dp(44), look.dp(44), 0);
        mp.leftMargin = look.dp(10);
        headTop.addView(more, mp);
        head.addView(headTop, new FrameLayout.LayoutParams(-1, -2, Gravity.TOP));

        LinearLayout low = look.row();
        low.setPadding(look.dp(22), 0, look.dp(18), look.dp(2));
        LinearLayout words = look.column();
        TextView name = look.label(a.store.name(), 26, look.text, look.medium);
        name.setMaxLines(1);
        name.setEllipsize(android.text.TextUtils.TruncateAt.END);
        words.addView(name);
        LinearLayout line = look.row();
        dot = new View(a);
        line.addView(dot, Look.size(look.dp(8), look.dp(8), 0));
        status = look.label("", 14, look.sub, look.regular);
        status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        status.setMaxLines(2);
        LinearLayout.LayoutParams sp = Look.size(0, -2, 1);
        sp.leftMargin = look.dp(8);
        line.addView(status, sp);
        words.addView(line, look.wide(7));
        low.addView(words, Look.size(0, -2, 1));
        LinearLayout pick = look.row();
        pick.setBackground(look.face(look.key, look.key, look.keyLine, 24));
        int[] icons = {R.drawable.ic_buttons, R.drawable.ic_touch, R.drawable.ic_numbers};
        String[] says = {"Buttons", "Touchpad", "Numbers"};
        for (int i = 0; i < 3; i++) {
            final int n = i;
            modes[i] = look.icon(icons[i], look.sub, 11, says[i]);
            modes[i].setOnClickListener(v -> { a.feedback.press(v, Feedback.MOVE); a.store.set("mode", n); mode(n); });
            pick.addView(modes[i], Look.size(look.dp(44), look.dp(44), 0));
        }
        LinearLayout.LayoutParams pp = Look.size(-2, -2, 0);
        pp.leftMargin = look.dp(10);
        low.addView(pick, pp);
        head.addView(low, new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM));

        // Pad and keys
        controls = look.column();
        controls.setClipToPadding(false);
        page.addView(controls, Look.size(-1, 0, 1));
        pad = new FrameLayout(a);
        pad.setClipChildren(false);
        LinearLayout.LayoutParams padSize = Look.size(-1, 0, 1);
        padSize.topMargin = look.dp(14);
        padSize.bottomMargin = look.dp(8);
        controls.addView(pad, padSize);

        LinearLayout nav = keys();
        nav.addView(key(R.drawable.ic_back, "Back", KeyEvent.KEYCODE_BACK, false, Feedback.BACK), cell());
        nav.addView(key(R.drawable.ic_home, "Home", KeyEvent.KEYCODE_HOME, false, Feedback.OK), cell());
        nav.addView(key(R.drawable.ic_settings, "TV settings", KeyEvent.KEYCODE_SETTINGS, false, Feedback.OK), cell());
        nav.addView(key(R.drawable.ic_input, "Input", KeyEvent.KEYCODE_TV_INPUT, false, Feedback.OK), cell());

        LinearLayout rockers = keys();
        LinearLayout sound = rocker();
        sound.addView(flat(R.drawable.ic_minus, "Volume down", KeyEvent.KEYCODE_VOLUME_DOWN, true), Look.size(0, -1, 1));
        LinearLayout middle = look.row();
        middle.setGravity(Gravity.CENTER);
        speaker = look.icon(R.drawable.ic_volume, look.text, 0, null);
        middle.addView(speaker, Look.size(look.dp(20), look.dp(20), 0));
        level = look.label("", 17, look.text, look.medium);
        LinearLayout.LayoutParams lp = Look.size(-2, -2, 0);
        lp.leftMargin = look.dp(5);
        middle.addView(level, lp);
        new Hold(a, a.feedback, KeyEvent.KEYCODE_VOLUME_MUTE, false, Feedback.OK).on(middle);
        sound.addView(middle, Look.size(0, -1, 1.25f));
        sound.addView(flat(R.drawable.ic_plus, "Volume up", KeyEvent.KEYCODE_VOLUME_UP, true), Look.size(0, -1, 1));
        rockers.addView(sound, weight(1.12f));
        this.middle = middle;
        LinearLayout channel = rocker();
        channel.addView(flat(R.drawable.ic_down, "Channel down", KeyEvent.KEYCODE_CHANNEL_DOWN, true), Look.size(0, -1, 1));
        TextView ch = look.label("CH", 15, look.sub, look.medium);
        ch.setGravity(Gravity.CENTER);
        channel.addView(ch, Look.size(-2, -1, 0));
        channel.addView(flat(R.drawable.ic_up, "Channel up", KeyEvent.KEYCODE_CHANNEL_UP, true), Look.size(0, -1, 1));
        rockers.addView(channel, weight(.88f));

        LinearLayout media = keys();
        media.addView(key(R.drawable.ic_rewind, "Rewind", KeyEvent.KEYCODE_MEDIA_REWIND, false, Feedback.MOVE), cell());
        media.addView(key(R.drawable.ic_play_pause, "Play or pause", KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE, false, Feedback.OK), cell());
        media.addView(key(R.drawable.ic_forward, "Fast forward", KeyEvent.KEYCODE_MEDIA_FAST_FORWARD, false, Feedback.MOVE), cell());
        ImageView type = look.icon(R.drawable.ic_keyboard, look.text, 0, "Keyboard");
        type.setBackground(look.keyFace(28));
        type.setOnClickListener(v -> { a.feedback.press(v, Feedback.OK); if (a.link != null && a.link.ready()) openKeyboard(false, ""); else nudge(); });
        media.addView(type, cell());

        HorizontalScrollView strip = new HorizontalScrollView(a);
        strip.setHorizontalScrollBarEnabled(false);
        strip.setClipToPadding(false);
        strip.setPadding(look.dp(18), 0, look.dp(18), 0);
        LinearLayout apps = look.row();
        strip.addView(apps);
        for (App p : APPS) {
            TextView t = look.label(p.label, 15, p.ink, look.medium);
            t.setGravity(Gravity.CENTER);
            t.setContentDescription("Open " + p.label);
            t.setPadding(look.dp(18), 0, look.dp(18), 0);
            t.setMinWidth(look.dp(104));
            t.setBackground(look.face(p.back, p.back & 0xB3FFFFFF, look.keyLine, 16));
            if (p.link.isEmpty()) new Hold(a, a.feedback, KeyEvent.KEYCODE_TV, false, Feedback.OK).on(t);
            else t.setOnClickListener(v -> { a.feedback.press(v, Feedback.OK); if (a.link != null && a.link.ready()) a.link.open(p.link); else nudge(); });
            LinearLayout.LayoutParams ap = Look.size(-2, look.dp(tall < 700 ? 42 : 48), 0);
            ap.rightMargin = look.dp(10);
            apps.addView(t, ap);
        }
        controls.addView(strip, look.wide(8));

        mode(a.store.number("mode", 0));
        photo();
        refresh();
    }

    private final LinearLayout middle;

    // --- Building blocks ---

    private ImageView round(int icon, String says, int ink, int face, int pressed) {
        ImageView v = look.icon(icon, ink, 11, says);
        v.setBackground(look.face(face, pressed, 0x26FFFFFF, 24));
        return v;
    }

    private LinearLayout keys() {
        LinearLayout l = look.row();
        l.setPadding(look.dp(14), look.dp(4), look.dp(14), look.dp(4));
        controls.addView(l);
        return l;
    }

    private LinearLayout.LayoutParams cell() { return weight(1); }

    private LinearLayout.LayoutParams weight(float w) {
        LinearLayout.LayoutParams p = Look.size(0, rowHeight, w);
        p.leftMargin = p.rightMargin = look.dp(4);
        return p;
    }

    private ImageView key(int icon, String says, int code, boolean repeats, int sound) {
        ImageView v = look.icon(icon, look.text, 0, says);
        v.setScaleType(ImageView.ScaleType.CENTER);
        v.setBackground(look.keyFace(28));
        new Hold(a, a.feedback, code, repeats, sound).on(v);
        return v;
    }

    private ImageView flat(int icon, String says, int code, boolean repeats) {
        ImageView v = key(icon, says, code, repeats, Feedback.MOVE);
        v.setBackground(look.face(0, look.keyDown, 0, 28));
        return v;
    }

    private LinearLayout rocker() {
        LinearLayout l = look.row();
        l.setBackground(look.face(look.key, look.key, look.keyLine, 28));
        return l;
    }

    /** Darkens the top for the buttons and melts the bottom into the page. */
    private static PaintDrawable shade(int bg) {
        PaintDrawable d = new PaintDrawable();
        d.setShape(new RectShape());
        final int clear = bg & 0x00FFFFFF;
        d.setShaderFactory(new ShapeDrawable.ShaderFactory() {
            @Override public Shader resize(int w, int h) {
                return new LinearGradient(0, 0, 0, h, new int[]{0x80000000, 0, clear, clear | 0xD9000000, bg}, new float[]{0, .30f, .40f, .80f, 1}, Shader.TileMode.CLAMP);
            }
        });
        return d;
    }

    // --- What changes while it is open ---

    /** The same photos as the TV's home screen, also every 10 minutes. */
    private void photo() {
        long now = System.currentTimeMillis();
        int n = (int) (now / PHOTO_MS % PHOTOS.length);
        if (n != shown) {
            boolean first = shown < 0;
            shown = n;
            if (first) set(n);
            else photo.animate().alpha(0).setDuration(400).withEndAction(() -> { set(n); photo.animate().alpha(1).setDuration(700).start(); }).start();
        }
        a.main.postDelayed(nextPhoto, PHOTO_MS - now % PHOTO_MS + 50);
    }

    private void set(int n) { photo.setImageResource(PHOTOS[n]); frame(); }

    /** Fills the header's width with the photo. */
    private void frame() {
        android.graphics.drawable.Drawable d = photo.getDrawable();
        if (d == null || photo.getWidth() == 0) return;
        float w = photo.getWidth(), h = photo.getHeight(), k = Math.max(w / d.getIntrinsicWidth(), h / d.getIntrinsicHeight());
        android.graphics.Matrix m = new android.graphics.Matrix();
        m.setScale(k, k);
        m.postTranslate((w - d.getIntrinsicWidth() * k) / 2, (h - d.getIntrinsicHeight() * k) * PART[shown]);
        photo.setImageMatrix(m);
    }

    private void mode(int n) {
        for (int i = 0; i < 3; i++) {
            boolean on = i == n;
            modes[i].setImageTintList(ColorStateList.valueOf(on ? look.onAccent : look.sub));
            modes[i].setBackground(on ? look.box(look.accent, 24) : null);
            modes[i].setSelected(on);
        }
        pad.removeAllViews();
        FrameLayout.LayoutParams p = new FrameLayout.LayoutParams(-1, -1, Gravity.CENTER);
        View v;
        if (n == 0) { v = new PadView(a, look, a, a.feedback); p.width = p.height = -1; p.leftMargin = p.rightMargin = look.dp(34); }
        else if (n == 1) { v = new TouchPad(a, look, a, a.feedback); p.leftMargin = p.rightMargin = look.dp(18); }
        else { v = numbers(); p.leftMargin = p.rightMargin = look.dp(14); }
        pad.addView(v, p);
        Look.fadeIn(v);
    }

    private View numbers() {
        LinearLayout all = look.column();
        for (int r = 0; r < 4; r++) {
            LinearLayout row = look.row();
            for (int c = 0; c < 3; c++) {
                View v;
                if (r == 3 && c == 0) v = key(R.drawable.ic_backspace, "Delete", KeyEvent.KEYCODE_DEL, true, Feedback.BACK);
                else {
                    boolean ok = r == 3 && c == 2;
                    int digit = r == 3 ? 0 : r * 3 + c + 1;
                    TextView t = look.label(ok ? "OK" : String.valueOf(digit), 24, ok ? look.onAccent : look.text, look.medium);
                    t.setGravity(Gravity.CENTER);
                    t.setBackground(ok ? look.face(look.accent, look.accent & 0xCCFFFFFF, 0, 24) : look.keyFace(24));
                    new Hold(a, a.feedback, ok ? KeyEvent.KEYCODE_DPAD_CENTER : KeyEvent.KEYCODE_0 + digit, false, ok ? Feedback.OK : Feedback.MOVE).on(t);
                    v = t;
                }
                LinearLayout.LayoutParams p = Look.size(0, -1, 1);
                p.setMargins(look.dp(4), look.dp(4), look.dp(4), look.dp(4));
                row.addView(v, p);
            }
            all.addView(row, Look.size(-1, 0, 1));
        }
        return all;
    }

    void refresh() {
        a.main.removeCallbacks(settle);
        boolean ready = a.status == TvLink.Status.READY;
        String s;
        int c;
        switch (a.status) {
            case READY: s = a.tvOn ? nowOn(a.app) : "Asleep. Tap power to wake it."; c = a.tvOn ? LIVE : OFF; break;
            case CONNECTING: s = "Connecting…"; c = WAIT; break;
            case OFFLINE: s = "TV not found. Is it on?"; c = OFF; break;
            default: s = "Needs pairing again. Tap here."; c = Look.POWER;
        }
        line(s, c);
        boolean pairAgain = a.status == TvLink.Status.UNPAIRED || a.status == TvLink.Status.CHANGED;
        status.setOnClickListener(pairAgain ? v -> a.pair(a.store.name(), a.store.host(), a.store.service()) : null);
        status.setClickable(pairAgain);
        controls.animate().alpha(ready ? 1 : .45f).setDuration(200).start();
        boolean known = ready && a.volume >= 0;
        level.setText(known ? a.muted ? "Mute" : String.valueOf(a.volume) : "");
        level.setVisibility(known ? View.VISIBLE : View.GONE);
        speaker.setImageResource(a.muted ? R.drawable.ic_muted : R.drawable.ic_volume);
        speaker.setImageTintList(ColorStateList.valueOf(a.muted ? look.accent : look.text));
        middle.setContentDescription(known ? (a.muted ? "Muted. Tap for sound" : "Volume " + a.volume + ". Tap to mute") : "Mute");
    }

    private void line(String s, int c) {
        if (!s.contentEquals(status.getText())) status.setText(s);
        dot.setBackground(look.box(c, 4));
    }

    /** Shows a short message in place of the status for a few seconds. */
    void say(String s) {
        line(s, WAIT);
        a.main.removeCallbacks(settle);
        a.main.postDelayed(settle, 5000);
    }

    /** A button was pressed while the TV cannot hear it. */
    void nudge() {
        status.animate().cancel();
        status.setTranslationX(look.dp(8));
        status.animate().translationX(0).setInterpolator(new android.view.animation.BounceInterpolator()).setDuration(350).start();
    }

    private static String nowOn(String app) {
        for (App p : APPS) if (!p.link.isEmpty() && p.link.equals(app)) return "On " + (p.label.equals("NETFLIX") ? "Netflix" : p.label.equals("prime video") ? "Prime Video" : p.label);
        switch (app) {
            case "com.gathin.tvhome": case "com.google.android.tvlauncher": return "On the home screen";
            case "com.tcl.tv": return "On Live TV";
            case "com.tcl.settings": case "com.android.tv.settings": return "In the TV's settings";
            default: return "Connected";
        }
    }

    // --- Panels that slide up from the bottom ---

    private LinearLayout panel(String title) {
        if (sheet != null) sheet.dismiss();
        Dialog d = new Dialog(a, R.style.Sheet);
        LinearLayout box = look.column();
        box.setPadding(look.dp(22), look.dp(22), look.dp(22), look.dp(22));
        android.graphics.drawable.GradientDrawable g = look.box(look.dark ? 0xFF17141F : Color.WHITE, 0);
        float r = look.dp(28);
        g.setCornerRadii(new float[]{r, r, r, r, 0, 0, 0, 0});
        box.setBackground(g);
        box.addView(look.label(title, 22, look.text, look.medium));
        ScrollView s = new ScrollView(a);
        s.addView(box);
        FrameLayout hold = new FrameLayout(a);
        hold.addView(s, new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM));
        hold.setOnClickListener(v -> d.dismiss());   // a tap outside the panel closes it
        box.setClickable(true);
        d.setContentView(hold);
        Window w = d.getWindow();
        w.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
        w.setNavigationBarColor(look.dark ? 0xFF17141F : Color.WHITE);
        if (!look.dark) w.getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
        d.setOnDismissListener(x -> { if (sheet == d) { sheet = null; keyboardOpen = false; } });
        sheet = d;
        return box;
    }

    private void option(LinearLayout box, String name, String what, String key, boolean normally) {
        LinearLayout row = look.row();
        row.setPadding(0, look.dp(12), 0, look.dp(12));
        LinearLayout words = look.column();
        words.addView(look.label(name, 17, look.text, look.medium));
        words.addView(look.label(what, 14, look.sub, look.regular), look.wide(4));
        row.addView(words, Look.size(0, -2, 1));
        Switch s = new Switch(a);
        s.setChecked(a.store.on(key, normally));
        s.setContentDescription(name);
        s.setThumbTintList(new ColorStateList(new int[][]{{android.R.attr.state_checked}, {}}, new int[]{look.accent, look.sub}));
        s.setTrackTintList(new ColorStateList(new int[][]{{android.R.attr.state_checked}, {}}, new int[]{look.accent & 0x80FFFFFF, look.sub & 0x66FFFFFF}));
        s.setOnCheckedChangeListener((v, on) -> { a.store.set(key, on); a.feedback.press(v, Feedback.MOVE); a.applyOptions(); });
        row.addView(s);
        row.setOnClickListener(v -> s.toggle());
        box.addView(row);
    }

    private void options() {
        LinearLayout box = panel("Options");
        option(box, "Button sound", "The creamy click, on your phone", "sound", true);
        option(box, "Vibration", "A light tap with every press", "vibrate", true);
        option(box, "Phone volume buttons", "Change the TV's volume while this app is open", "volume_keys", true);
        option(box, "Keep the screen on", "While this app is open", "awake", false);
        TextView other = look.button("Pair a different TV", false);
        other.setOnClickListener(v -> { sheet.dismiss(); if (a.link != null) a.link.stop(); a.show(new FindScreen(a)); });
        box.addView(other, look.wide(14));
        TextView credits = look.button("Photo credits", false);
        credits.setOnClickListener(v -> credits());
        box.addView(credits, look.wide(10));
        sheet.show();
    }

    private void credits() {
        LinearLayout box = panel("Photo credits");
        TextView t = look.label("Photos from Wikimedia Commons, cropped and sharpened. Each keeps its own licence.\n\n"
                + "Ronaldo, Ballon d'Or: Anish Morarji, CC BY 2.0\n"
                + "Salah, UEFA Super Cup: Mehdi Bolourian, CC BY 4.0\n"
                + "Maradona, 1986: unknown author, public domain\n"
                + "Liverpool parade, 2025: comedy_nose, CC0\n"
                + "Mbappé, 2018: Эдгар Брещанов, CC BY-SA 4.0\n"
                + "Messi, 2026: Bryan Berlin, CC BY-SA 4.0\n"
                + "Pelé, 1970: Associated Press, public domain\n"
                + "Van Dijk, 2025: ShaunPG, CC BY 2.0\n"
                + "France, 2018: Russian Presidential Press and Information Office, CC BY 4.0\n\n"
                + "Licences: creativecommons.org/licenses\n\n"
                + "Outfit font: SIL Open Font License 1.1. Icons: Material Icons, Apache 2.0.\n\n"
                + "The players, clubs and app brands have nothing to do with this app.", 15, look.sub, look.regular);
        t.setLineSpacing(look.dp(4), 1);
        t.setTextIsSelectable(true);
        box.addView(t, look.wide(14));
        sheet.show();
    }

    /** Also opens by itself when a text box is selected on the TV. */
    void openKeyboard(boolean asked, String label) {
        if (keyboardOpen) return;
        LinearLayout box = panel(label.isEmpty() ? "Type on the TV" : label);
        keyboardOpen = true;
        TextView tip = look.label(asked ? "The TV is ready for text. Type here, then tap Send." : "Select a text box on the TV first, then type here and tap Send.", 14, look.sub, look.regular);
        tip.setLineSpacing(look.dp(2), 1);
        box.addView(tip, look.wide(8));
        EditText t = new EditText(a);
        t.setSingleLine(true);
        t.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        t.setImeOptions(EditorInfo.IME_ACTION_SEND | EditorInfo.IME_FLAG_NO_EXTRACT_UI);
        t.setTextColor(look.text);
        t.setHint("Search, for example");
        t.setHintTextColor(look.sub & 0x99FFFFFF);
        t.setTypeface(look.regular);
        t.setTextSize(18);
        t.setBackground(look.face(look.dark ? 0xFF24202E : 0xFFF1F2F6, look.dark ? 0xFF24202E : 0xFFF1F2F6, look.keyLine, 20));
        t.setPadding(look.dp(18), look.dp(15), look.dp(18), look.dp(15));
        box.addView(t, look.wide(14));
        LinearLayout row = look.row();
        ImageView del = key(R.drawable.ic_backspace, "Delete on the TV", KeyEvent.KEYCODE_DEL, true, Feedback.BACK);
        ImageView enter = key(R.drawable.ic_enter, "Enter on the TV", KeyEvent.KEYCODE_ENTER, false, Feedback.OK);
        TextView send = look.button("Send", true);
        row.addView(del, Look.size(0, look.dp(52), 1));
        LinearLayout.LayoutParams ep = Look.size(0, look.dp(52), 1);
        ep.leftMargin = ep.rightMargin = look.dp(10);
        row.addView(enter, ep);
        row.addView(send, Look.size(0, look.dp(52), 2));
        box.addView(row, look.wide(14));
        send.setOnClickListener(v -> {
            String s = t.getText().toString();
            if (s.isEmpty()) return;
            if (a.link == null || !a.link.ready()) { tip.setText("Not connected to the TV right now."); return; }
            a.feedback.press(v, Feedback.OK);
            a.link.type(s);
            t.setText("");
        });
        t.setOnEditorActionListener((v, id, e) -> { send.performClick(); return true; });
        sheet.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE | WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        sheet.show();
        t.requestFocus();
    }

    @Override public View view() { return root; }

    @Override public void insets(int top, int bottom) {
        headTop.setPadding(look.dp(18), top + look.dp(8), look.dp(18), 0);
        controls.setPadding(0, 0, 0, bottom + look.dp(12));
    }

    @Override public void close() {
        a.main.removeCallbacks(nextPhoto);
        a.main.removeCallbacks(settle);
        if (sheet != null) sheet.dismiss();
    }
}
