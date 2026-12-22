package com.muzikyoneticisi;

import android.content.Context;
import android.net.ConnectivityManager;
import android.net.NetworkCapabilities;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Çalışmadığı anlaşılan radyo adresleri: listelerde bir daha gösterilmez. */
public final class RadioDead {
    private RadioDead() {}

    private static Set<String> cache;

    private static synchronized Set<String> set() {
        if (cache == null) {
            cache = new HashSet<>();
            for (String s : Prefs.get("radio_dead", "").split("\n")) if (!s.trim().isEmpty()) cache.add(s.trim());
        }
        return cache;
    }

    public static synchronized boolean is(String url) { return url != null && set().contains(url); }

    public static synchronized void add(String url) {
        if (url == null || url.isEmpty()) return;
        Set<String> s = set();
        if (!s.add(url)) return;
        List<String> l = new ArrayList<>(s);
        if (l.size() > 4000) l = l.subList(l.size() - 4000, l.size());
        Prefs.put("radio_dead", String.join("\n", l));
    }

    public static synchronized void clear() { set().clear(); Prefs.put("radio_dead", ""); }

    public static boolean online(Context c) {
        try {
            ConnectivityManager cm = (ConnectivityManager) c.getSystemService(Context.CONNECTIVITY_SERVICE);
            NetworkCapabilities nc = cm.getNetworkCapabilities(cm.getActiveNetwork());
            return nc != null && nc.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET);
        } catch (Throwable t) { return false; }
    }

    /** Yayın adresine bağlanıp ses verisi geliyor mu bakar (liste dosyalarını çözer, yavaş yayınlara iki şans verir). */
    public static boolean works(String u) {
        if (u == null || u.isEmpty()) return false;
        String r = u;
        try { r = RadioPlayer.resolve(u); } catch (Throwable ignored) { }
        if (r == null || r.isEmpty()) r = u;
        return probe(r, 6000) || probe(r, 9000);
    }

    private static boolean probe(String u, int ms) {
        try {
            String cur = u;
            for (int hop = 0; hop < 6; hop++) {
                java.net.HttpURLConnection c = (java.net.HttpURLConnection) new java.net.URL(cur).openConnection();
                c.setConnectTimeout(ms);
                c.setReadTimeout(ms);
                c.setInstanceFollowRedirects(false);
                c.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 13) MuzikYoneticisi/1.0");
                c.setRequestProperty("Icy-MetaData", "0");
                int code = c.getResponseCode();
                if (code >= 300 && code < 400) {
                    String loc = c.getHeaderField("Location");
                    c.disconnect();
                    if (loc == null) return false;
                    cur = new java.net.URL(new java.net.URL(cur), loc).toString();
                    continue;
                }
                if (code != 200 && code != 206) { c.disconnect(); return false; }
                String ct = String.valueOf(c.getContentType()).toLowerCase(java.util.Locale.ROOT);
                if (ct.startsWith("text/html")) { c.disconnect(); return false; }
                try (java.io.InputStream in = c.getInputStream()) {
                    byte[] b = new byte[2048];
                    int n = in.read(b);
                    return n > 0;
                } catch (java.net.SocketTimeoutException e) {
                    return true; // bağlandı, ses türü doğru; yayın yavaş başlıyor
                } finally { c.disconnect(); }
            }
        } catch (Throwable t) { }
        return false;
    }
}
