package com.tvglowup.remote;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Base64;

/** What the app remembers: the paired TV and the user's choices. */
final class Store {
    private final SharedPreferences p;

    Store(Context c) { p = c.getSharedPreferences("remote", Context.MODE_PRIVATE); }

    boolean paired() { return p.getBoolean("paired", false); }
    String host() { return p.getString("host", ""); }
    String name() { return p.getString("name", "TV"); }
    /** The name the TV announces on the Wi-Fi, or "" when its address was typed in. */
    String service() { return p.getString("service", ""); }
    String mac() { return p.getString("mac", ""); }
    byte[] pin() { String s = p.getString("pin", ""); return s.isEmpty() ? null : Base64.decode(s, Base64.NO_WRAP); }

    void pair(String host, String name, String service, String mac) {
        p.edit().putBoolean("paired", true).putString("host", host).putString("name", name).putString("service", service).putString("mac", mac).remove("pin").apply();
    }
    void pin(byte[] key) { p.edit().putString("pin", Base64.encodeToString(key, Base64.NO_WRAP)).apply(); }
    void host(String h) { p.edit().putString("host", h).apply(); }
    void forget() { p.edit().remove("paired").remove("host").remove("name").remove("service").remove("mac").remove("pin").apply(); }

    boolean on(String option, boolean normally) { return p.getBoolean(option, normally); }
    void set(String option, boolean v) { p.edit().putBoolean(option, v).apply(); }
    int number(String option, int normally) { return p.getInt(option, normally); }
    void set(String option, int v) { p.edit().putInt(option, v).apply(); }
}
