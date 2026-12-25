package com.tvglowup.remote;

import android.app.Activity;
import android.content.Context;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.NetworkRequest;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.view.KeyEvent;
import android.view.View;
import android.view.WindowInsets;
import android.view.WindowManager;
import android.widget.FrameLayout;

import java.io.File;
import java.io.IOException;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.net.Socket;
import java.security.GeneralSecurityException;
import java.security.cert.X509Certificate;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Shows one of three screens (find a TV, pair, remote) and keeps the connection to the TV while the app is open. */
public final class MainActivity extends Activity implements Hold.Keys, TvLink.Events {
    /** A screen that fills the window. */
    interface Screen {
        View view();
        /** Room taken by the status bar and the navigation bar (or the keyboard). */
        void insets(int top, int bottom);
        default void close() { }
    }

    final Handler main = new Handler(Looper.getMainLooper());
    final ExecutorService work = Executors.newCachedThreadPool();
    Store store;
    Look look;
    Feedback feedback;
    Finder finder;
    TvLink link;
    private Identity identity;
    private volatile Network wifi;
    private FrameLayout root;
    private Screen screen;
    private boolean visible;
    private int top, bottom;

    // The latest news from the TV, kept here so a rebuilt screen (light/dark switch) can show it at once.
    TvLink.Status status = TvLink.Status.CONNECTING;
    boolean tvOn = true, muted;
    int volume = -1;
    String app = "";

    private final ConnectivityManager.NetworkCallback networks = new ConnectivityManager.NetworkCallback() {
        @Override public void onAvailable(Network n) { wifi = n; main.post(() -> { if (link != null) link.foundAt(store.host()); }); }
        @Override public void onLost(Network n) { if (n.equals(wifi)) wifi = null; }
    };

    /** Phones with mobile data on may otherwise look for the TV on the mobile network. */
    final TvLink.Dialer dialer = () -> {
        Network n = wifi;
        return n != null ? n.getSocketFactory().createSocket() : new Socket();
    };

    @Override protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        store = new Store(this);
        feedback = new Feedback(this, store);
        finder = new Finder(this);
        look = new Look(this, store.on("dark", true));
        root = new FrameLayout(this);
        setContentView(root);
        root.setOnApplyWindowInsetsListener((v, i) -> {
            takeInsets(i);
            return i;
        });
        ((ConnectivityManager) getSystemService(Context.CONNECTIVITY_SERVICE)).registerNetworkCallback(
                new NetworkRequest.Builder().addTransportType(NetworkCapabilities.TRANSPORT_WIFI).build(), networks);
        dress();
        home();
        work.execute(() -> {   // making the phone's key takes a moment the first time
            try {
                Identity me = Identity.loadOrCreate(new File(getFilesDir(), "phone-key"), "TV Remote");
                main.post(() -> {
                    if (isDestroyed()) return;
                    identity = me;
                    link = new TvLink(dialer, me, TvLink.PORT, this);
                    if (visible) connect();
                });
            } catch (IOException | GeneralSecurityException e) { throw new IllegalStateException("could not make the phone's key", e); }
        });
    }

    @SuppressWarnings("deprecation") private void takeInsets(WindowInsets i) {
        top = i.getSystemWindowInsetTop();
        // Only the address box needs to move out of the keyboard's way; the remote stays put behind its panels.
        bottom = screen instanceof FindScreen ? i.getSystemWindowInsetBottom() : i.getStableInsetBottom();
        if (screen != null) screen.insets(top, bottom);
    }

    /** Lets the photo reach behind the status bar, and picks readable colours for the system's own buttons. */
    @SuppressWarnings("deprecation") private void dress() {
        int f = View.SYSTEM_UI_FLAG_LAYOUT_STABLE | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION;
        if (!look.dark) f |= View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
        if (!look.dark && !(screen instanceof RemoteScreen)) f |= View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
        root.setSystemUiVisibility(f);
        root.setBackgroundColor(look.bg);
        if (Build.VERSION.SDK_INT >= 29) getWindow().setNavigationBarContrastEnforced(false);
        if (store.on("awake", false)) getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        else getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
    }

    void show(Screen s) {
        if (screen != null) screen.close();
        screen = s;
        root.removeAllViews();
        root.addView(s.view(), new FrameLayout.LayoutParams(-1, -1));
        s.insets(top, bottom);
        Look.fadeIn(s.view());
        dress();
    }

    void home() {
        if (store.paired()) show(new RemoteScreen(this)); else show(new FindScreen(this));
    }

    void pair(String name, String host, String service) {
        if (identity == null) { main.postDelayed(() -> pair(name, host, service), 200); return; }
        if (link != null) link.stop();
        show(new PairScreen(this, identity, name, host, service));
    }

    void paired(String name, String host, String service, X509Certificate tv) {
        // The TV calls itself something like "atvremote/C06_2K_GB/C06/Smart TV/AA:BB:CC:DD:EE:FF".
        String who = tv.getSubjectX500Principal().getName();
        Matcher mac = Pattern.compile("(?:[0-9A-Fa-f]{2}[:-]){5}[0-9A-Fa-f]{2}").matcher(who);
        String[] parts = who.split("/");
        if (service.isEmpty() && parts.length > 3 && !parts[3].isEmpty()) name = parts[3];
        store.pair(host, name, service, mac.find() ? mac.group() : "");
        status = TvLink.Status.CONNECTING;
        volume = -1;
        app = "";
        home();
        connect();
    }

    void setDark(boolean dark) {
        store.set("dark", dark);
        look = new Look(this, dark);
        home();
    }

    void applyOptions() { dress(); }

    void connect() {
        if (link == null || !store.paired()) return;
        link.start(store.host(), store.pin());
        if (!store.service().isEmpty() && !(screen instanceof FindScreen)) finder.start((name, host) -> {   // the router may give the TV a new address
            if (!name.equals(store.service())) return;
            if (!host.equals(store.host())) store.host(host);
            link.foundAt(host);
        });
    }

    @Override protected void onStart() {
        super.onStart();
        visible = true;
        if (screen instanceof RemoteScreen) connect();
        else if (screen instanceof FindScreen) ((FindScreen) screen).search();
    }

    @Override protected void onStop() {
        visible = false;
        finder.stop();
        if (link != null && !(screen instanceof PairScreen)) link.stop();
        super.onStop();
    }

    @Override protected void onDestroy() {
        ((ConnectivityManager) getSystemService(Context.CONNECTIVITY_SERVICE)).unregisterNetworkCallback(networks);
        if (screen != null) screen.close();
        if (link != null) link.shutdown();
        work.shutdown();
        feedback.release();
        super.onDestroy();
    }

    @SuppressWarnings("deprecation") @Override public void onBackPressed() {
        if (screen instanceof PairScreen) show(new FindScreen(this));
        else if (screen instanceof FindScreen && store.paired()) { home(); connect(); }
        else super.onBackPressed();
    }

    // --- Buttons ---

    @Override public void press(int key) {
        if (link != null && link.ready()) link.press(key);
        else if (key == KeyEvent.KEYCODE_POWER) wake();
        else remote(RemoteScreen::nudge);
    }
    @Override public void holdStart(int key) { if (link != null) link.holdStart(key); }
    @Override public void holdEnd(int key) { if (link != null) link.holdEnd(key); }

    /** The phone's own volume buttons work the TV's volume while the remote is open. */
    @Override public boolean dispatchKeyEvent(KeyEvent e) {
        int k = e.getKeyCode();
        boolean volumeKey = k == KeyEvent.KEYCODE_VOLUME_UP || k == KeyEvent.KEYCODE_VOLUME_DOWN;
        if (!volumeKey || !(screen instanceof RemoteScreen) || link == null || !link.ready() || !store.on("volume_keys", true)) return super.dispatchKeyEvent(e);
        if (e.getAction() == KeyEvent.ACTION_DOWN && e.getRepeatCount() % 2 == 0) link.press(k);
        return true;
    }

    /** Asks a sleeping TV to start ("Wake-on-LAN"). Not every TV listens for this. */
    private void wake() {
        String mac = store.mac();
        remote(r -> r.say(mac.isEmpty() ? "Can't reach the TV. Switch it on with its own remote." : "Trying to wake the TV…"));
        if (mac.isEmpty()) return;
        work.execute(() -> {
            byte[] p = new byte[102];
            for (int i = 0; i < 6; i++) p[i] = -1;
            for (int i = 6; i < 102; i++) p[i] = (byte) Integer.parseInt(mac.substring((i % 6) * 3, (i % 6) * 3 + 2), 16);
            try (DatagramSocket s = new DatagramSocket()) {
                Network n = wifi;
                if (n != null) n.bindSocket(s);
                s.setBroadcast(true);
                for (int i = 0; i < 3; i++) s.send(new DatagramPacket(p, p.length, InetAddress.getByName("255.255.255.255"), 9));
            } catch (IOException ignored) { }   // the status line already says the TV cannot be reached
        });
    }

    String phoneName() {
        String n = Settings.Global.getString(getContentResolver(), Settings.Global.DEVICE_NAME);
        return n == null || n.trim().isEmpty() ? Build.MODEL : n;
    }

    // --- News from the TV (arrives on background threads) ---

    interface Use { void remote(RemoteScreen r); }

    void remote(Use u) { if (screen instanceof RemoteScreen) u.remote((RemoteScreen) screen); }

    @Override public void onStatus(TvLink.Status s) { main.post(() -> { status = s; remote(RemoteScreen::refresh); }); }
    @Override public void onPower(boolean on) { main.post(() -> { tvOn = on; remote(RemoteScreen::refresh); }); }
    @Override public void onVolume(int level, int max, boolean m) { main.post(() -> { volume = max > 0 ? level : -1; muted = m; remote(RemoteScreen::refresh); }); }
    @Override public void onApp(String name) { main.post(() -> { app = name; remote(RemoteScreen::refresh); }); }
    @Override public void onTextField(String label) { main.post(() -> { if (visible) remote(r -> r.openKeyboard(true, label)); }); }
    @Override public void onTv(X509Certificate c) { main.post(() -> { if (store.paired() && store.pin() == null) store.pin(Identity.fingerprint(c)); }); }
}
