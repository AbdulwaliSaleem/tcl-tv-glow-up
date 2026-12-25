package com.tvglowup.remote;

import android.content.Context;
import android.net.nsd.NsdManager;
import android.net.nsd.NsdServiceInfo;
import android.net.wifi.WifiManager;
import android.os.Handler;
import android.os.Looper;

import java.net.Inet4Address;
import java.util.ArrayDeque;

/** Listens for TVs announcing Google's remote service on the Wi-Fi. Reports on the main thread. */
final class Finder {
    interface Found { void tv(String name, String host); }

    private static final String TYPE = "_androidtvremote2._tcp";
    private final NsdManager nsd;
    private final WifiManager.MulticastLock lock;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final ArrayDeque<NsdServiceInfo> waiting = new ArrayDeque<>();
    private Found found;
    private boolean busy;
    private NsdManager.DiscoveryListener search;

    Finder(Context c) {
        nsd = (NsdManager) c.getApplicationContext().getSystemService(Context.NSD_SERVICE);
        lock = ((WifiManager) c.getApplicationContext().getSystemService(Context.WIFI_SERVICE)).createMulticastLock("tv-remote");
        lock.setReferenceCounted(false);
    }

    void start(Found f) {
        stop();
        found = f;
        lock.acquire();
        search = new NsdManager.DiscoveryListener() {
            @Override public void onServiceFound(NsdServiceInfo s) { final Object me = this; main.post(() -> { if (search == me) { waiting.add(s); next(); } }); }
            @Override public void onServiceLost(NsdServiceInfo s) { }
            @Override public void onDiscoveryStarted(String t) { }
            @Override public void onDiscoveryStopped(String t) { }
            @Override public void onStartDiscoveryFailed(String t, int code) { final Object me = this; main.post(() -> { if (search == me) search = null; }); }
            @Override public void onStopDiscoveryFailed(String t, int code) { }
        };
        nsd.discoverServices(TYPE, NsdManager.PROTOCOL_DNS_SD, search);
    }

    void stop() {
        found = null;
        waiting.clear();
        if (search != null) try { nsd.stopServiceDiscovery(search); } catch (IllegalArgumentException alreadyStopped) { }
        search = null;
        if (lock.isHeld()) lock.release();
    }

    /** Older Android versions can look up only one address at a time. */
    @SuppressWarnings("deprecation") private void next() {
        if (busy || waiting.isEmpty()) return;
        busy = true;
        nsd.resolveService(waiting.poll(), new NsdManager.ResolveListener() {
            @Override public void onServiceResolved(NsdServiceInfo s) {
                main.post(() -> {
                    busy = false;
                    if (found != null && s.getHost() instanceof Inet4Address) found.tv(s.getServiceName(), s.getHost().getHostAddress());
                    next();
                });
            }
            @Override public void onResolveFailed(NsdServiceInfo s, int code) { main.post(() -> { busy = false; next(); }); }
        });
    }
}
