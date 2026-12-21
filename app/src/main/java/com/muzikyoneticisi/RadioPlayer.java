package com.muzikyoneticisi;

import android.content.Context;
import android.content.Intent;
import android.media.AudioAttributes;
import android.media.AudioFocusRequest;
import android.media.AudioManager;
import android.media.MediaPlayer;
import android.net.wifi.WifiManager;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import java.util.ArrayList;
import java.util.List;

/** Canlı radyo yayınlarını çalar (müzik çalardan ayrı). Çalarken müzik duraklatılır. */
public final class RadioPlayer {
    private RadioPlayer() {}

    public interface Listener { void onRadioChanged(); }

    private static final Handler H = new Handler(Looper.getMainLooper());
    private static final List<Listener> LS = new ArrayList<>();
    private static MediaPlayer mp;
    private static String name = "", url = "", error = "";
    private static boolean prepared;
    private static AudioManager am;
    private static AudioFocusRequest focus;
    private static WifiManager.WifiLock wl;

    public static void add(Listener l) { if (!LS.contains(l)) LS.add(l); }
    public static void remove(Listener l) { LS.remove(l); }
    private static void fire() { for (Listener l : new ArrayList<>(LS)) l.onRadioChanged(); }

    private static boolean paused, rec;
    private static String realUrl = "", nowTitle = "", note = "";
    private static String[] lastUrls = new String[0];
    private static android.graphics.Bitmap art;
    private static Context appCtx;
    private static final List<String[]> Q = new ArrayList<>();
    private static int qi = -1;

    public static boolean active() { return mp != null || paused; }
    public static boolean paused() { return paused; }
    public static boolean recording() { return rec; }
    public static String track() { return nowTitle; }
    public static android.graphics.Bitmap art() { return art; }
    public static String takeNote() { String n = note; note = ""; return n; }
    public static String[] current() { return qi >= 0 && qi < Q.size() ? Q.get(qi) : null; }

    /** Sıradaki/önceki için kanal listesi: her giriş {ad, adres, yedek adres, simge}. */
    public static void setQueue(List<String[]> l, int idx) { Q.clear(); Q.addAll(l); qi = idx; }
    public static void playQueue(Context c, int i) {
        if (Q.isEmpty()) return;
        qi = ((i % Q.size()) + Q.size()) % Q.size();
        String[] s = Q.get(qi);
        play(c, s[0], s[1], s[2]);
    }
    public static void next(Context c) { playQueue(c, qi + 1); }
    public static void prev(Context c) { playQueue(c, qi - 1); }

    public static void pause() {
        if (mp == null) return;
        token++;
        MediaPlayer m = mp;
        mp = null; prepared = false; paused = true; rec = false;
        try { m.stop(); } catch (Exception ignored) { }
        try { m.release(); } catch (Exception ignored) { }
        try { if (am != null && focus != null) am.abandonAudioFocusRequest(focus); } catch (Exception ignored) { }
        try { if (wl != null && wl.isHeld()) wl.release(); } catch (Exception ignored) { }
        H.post(RadioPlayer::fire);
    }
    public static void toggle(Context c) {
        if (paused) play(c, name, lastUrls); else pause();
    }

    // ---- kayıt
    public static void toggleRecord() {
        if (rec) { rec = false; return; }
        if (realUrl.isEmpty() || mp == null || !prepared) { note = "Önce yayın çalmaya başlasın"; H.post(RadioPlayer::fire); return; }
        String lu = realUrl.toLowerCase(java.util.Locale.ROOT);
        if (lu.contains(".m3u8")) { note = "Bu yayın türü kaydedilemiyor"; H.post(RadioPlayer::fire); return; }
        rec = true;
        final String u = realUrl, nm = name;
        final int my = token;
        new Thread(() -> {
            java.io.File out = null;
            try {
                java.net.HttpURLConnection c = (java.net.HttpURLConnection) new java.net.URL(u).openConnection();
                c.setConnectTimeout(8000); c.setReadTimeout(15000);
                c.setRequestProperty("User-Agent", "Mozilla/5.0 MuzikYoneticisi/1.0");
                String ct = String.valueOf(c.getContentType()).toLowerCase(java.util.Locale.ROOT);
                String ext = ct.contains("aac") ? ".aac" : ct.contains("ogg") ? ".ogg" : ".mp3";
                java.io.File dir = new java.io.File(android.os.Environment.getExternalStoragePublicDirectory(android.os.Environment.DIRECTORY_MUSIC), "Radyo Kayıtları");
                dir.mkdirs();
                String safe = nm.replaceAll("[^\\p{L}\\p{N} ._-]", "").trim();
                out = new java.io.File(dir, safe + " " + new java.text.SimpleDateFormat("yyyy-MM-dd HH-mm", java.util.Locale.US).format(new java.util.Date()) + ext);
                H.post(RadioPlayer::fire);
                try (java.io.InputStream in = c.getInputStream(); java.io.FileOutputStream fo = new java.io.FileOutputStream(out)) {
                    byte[] b = new byte[16384]; int n;
                    while (rec && token == my && (n = in.read(b)) > 0) fo.write(b, 0, n);
                }
                c.disconnect();
                note = "Kayıt kaydedildi: Müzik/Radyo Kayıtları/" + out.getName();
                if (appCtx != null) android.media.MediaScannerConnection.scanFile(appCtx, new String[]{out.getAbsolutePath()}, null, null);
            } catch (Throwable t) {
                note = "Kayıt başarısız";
                if (out != null && out.length() == 0) out.delete();
            }
            rec = false;
            H.post(RadioPlayer::fire);
        }).start();
        H.post(RadioPlayer::fire);
    }

    // ---- şarkı adı (ICY) ve albüm resmi
    private static String icyTitle(String u) throws Exception {
        java.net.HttpURLConnection c = (java.net.HttpURLConnection) new java.net.URL(u).openConnection();
        try {
            c.setConnectTimeout(6000); c.setReadTimeout(9000);
            c.setRequestProperty("Icy-MetaData", "1");
            c.setRequestProperty("User-Agent", "Mozilla/5.0 MuzikYoneticisi/1.0");
            String mi = c.getHeaderField("icy-metaint");
            if (mi == null) return null;
            int mint = Integer.parseInt(mi.trim());
            java.io.InputStream in = c.getInputStream();
            long left = mint;
            while (left > 0) { long s = in.skip(left); if (s <= 0) { if (in.read() < 0) return null; s = 1; } left -= s; }
            int len = in.read() * 16;
            if (len <= 0) return "";
            byte[] b = new byte[len];
            int got = 0;
            while (got < len) { int n = in.read(b, got, len - got); if (n < 0) break; got += n; }
            String s = new String(b, 0, got, "UTF-8");
            java.util.regex.Matcher m = java.util.regex.Pattern.compile("StreamTitle='(.*?)';").matcher(s);
            return m.find() ? m.group(1).trim() : "";
        } finally { c.disconnect(); }
    }

    private static android.graphics.Bitmap fetchArt(String title) {
        try {
            String term = java.net.URLEncoder.encode(title.replace(" - ", " "), "UTF-8");
            String js = new String(Online.getBytes("https://itunes.apple.com/search?entity=song&limit=1&term=" + term, 200 * 1024), "UTF-8");
            org.json.JSONArray r = new org.json.JSONObject(js).optJSONArray("results");
            if (r == null || r.length() == 0) return null;
            String au = r.getJSONObject(0).optString("artworkUrl100", "");
            if (au.isEmpty()) return null;
            au = au.replace("100x100", "600x600");
            byte[] d = Online.getBytes(au, 3 * 1024 * 1024);
            return android.graphics.BitmapFactory.decodeByteArray(d, 0, d.length);
        } catch (Throwable t) { return null; }
    }

    private static void startMeta(final String u, final int my) {
        new Thread(() -> {
            int misses = 0;
            String last = "";
            while (my == token && mp != null) {
                try {
                    String t = icyTitle(u);
                    if (t == null) { if (++misses >= 2) return; }
                    else if (!t.equals(last)) {
                        last = t;
                        nowTitle = t;
                        android.graphics.Bitmap b = null;
                        if (!t.isEmpty() && Prefs.flag("radio_art", true) && !t.equalsIgnoreCase(name)) b = fetchArt(t);
                        if (my != token) return;
                        art = b;
                        H.post(RadioPlayer::fire);
                    }
                } catch (Throwable ignored) { if (++misses >= 3) return; }
                try { Thread.sleep(20000); } catch (InterruptedException e) { return; }
            }
        }).start();
    }

    public static boolean ready() { return mp != null && prepared; }
    public static String name() { return name; }
    public static String url() { return url; }
    public static String error() { return error; }

    private static int token;
    private static AudioAttributes aattr;

    public static void play(Context c, String stationName, String... urls) {
        final Context app = c.getApplicationContext();
        stopInternal(false);
        try { Player.get(app).pause(); } catch (Throwable ignored) { }
        appCtx = app; lastUrls = urls;
        name = stationName; url = urls.length > 0 ? urls[0] : ""; error = ""; prepared = false; nowTitle = ""; art = null; realUrl = "";
        final int my = ++token;
        try { app.startForegroundService(new Intent(app, RadioService.class)); } catch (Throwable ignored) { }
        try {
            am = (AudioManager) app.getSystemService(Context.AUDIO_SERVICE);
            aattr = new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build();
            focus = new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN).setAudioAttributes(aattr)
                    .setOnAudioFocusChangeListener(ch -> {
                        if (mp == null) return;
                        try {
                            if (ch == AudioManager.AUDIOFOCUS_LOSS) stop();
                            else if (ch == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT) mp.setVolume(0f, 0f);
                            else if (ch == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK) mp.setVolume(0.3f, 0.3f);
                            else if (ch == AudioManager.AUDIOFOCUS_GAIN) mp.setVolume(1f, 1f);
                        } catch (Exception ignored) { }
                    }).build();
            am.requestAudioFocus(focus);
            WifiManager wm = (WifiManager) app.getSystemService(Context.WIFI_SERVICE);
            if (wm != null) { wl = wm.createWifiLock(WifiManager.WIFI_MODE_FULL_HIGH_PERF, "muzik-radyo"); wl.acquire(); }
        } catch (Throwable ignored) { }
        mp = new MediaPlayer();   // "etkin" işareti; gerçek oynatıcı aday adreslerle kurulur
        fire();
        final List<String> cand = new ArrayList<>();
        for (String u : urls) if (u != null && !u.trim().isEmpty() && !cand.contains(u.trim())) cand.add(u.trim());
        try { mp.release(); } catch (Exception ignored) { }
        mp = null;
        attempt(app, my, cand, 0);
    }

    private static void markDead() {
        try {
            if (appCtx != null && RadioDead.online(appCtx)) {
                for (String u : lastUrls) RadioDead.add(u);
                String[] c = current();
                if (c != null) RadioDead.add(c[1]);
            }
        } catch (Throwable ignored) { }
    }

    private static void attempt(final Context app, final int my, final List<String> cand, final int idx) {
        if (my != token) return;
        if (idx >= cand.size()) { markDead(); error = "Yayın açılamadı"; stopInternal(true); return; }
        // adres çözümü (liste dosyaları) ağ gerektirir: arka planda
        new Thread(() -> {
            final String real = resolve(cand.get(idx));
            H.post(() -> start(app, my, cand, idx, real));
        }).start();
        if (mp == null) { mp = new MediaPlayer(); }   // etkin göster
    }

    private static void start(final Context app, final int my, final List<String> cand, final int idx, String real) {
        if (my != token) return;
        final MediaPlayer old = mp;
        mp = null;
        if (old != null) { try { old.release(); } catch (Exception ignored) { } }
        try {
            final MediaPlayer m = new MediaPlayer();
            mp = m;
            prepared = false;
            url = cand.get(0);
            m.setAudioAttributes(aattr);
            m.setWakeMode(app, PowerManager.PARTIAL_WAKE_LOCK);
            java.util.Map<String, String> hd = new java.util.HashMap<>();
            hd.put("User-Agent", "Mozilla/5.0 (Linux; Android 13) MuzikYoneticisi/1.0");
            hd.put("Icy-MetaData", "0");
            m.setDataSource(app, android.net.Uri.parse(real), hd);
            realUrl = real;
            m.setOnPreparedListener(x -> { if (mp != x) return; prepared = true; try { x.start(); } catch (Exception ignored) { } H.post(RadioPlayer::fire); startMeta(real, my); });
            m.setOnErrorListener((x, what, extra) -> {
                if (mp != x) return true;
                MediaPlayer cur = mp;
                mp = null; prepared = false;
                try { cur.release(); } catch (Exception ignored) { }
                if (idx + 1 < cand.size()) { attempt(app, my, cand, idx + 1); }
                else { markDead(); error = "Yayın açılamadı"; stopInternal(true); }
                return true;
            });
            m.setOnCompletionListener(x -> { if (mp == x) { error = "Yayın kesildi"; stopInternal(true); } });
            m.prepareAsync();
            // 12 sn içinde hazır olmazsa sıradaki adrese geç
            H.postDelayed(() -> {
                if (my == token && mp == m && !prepared) {
                    mp = null;
                    try { m.release(); } catch (Exception ignored) { }
                    if (idx + 1 < cand.size()) attempt(app, my, cand, idx + 1);
                    else { markDead(); error = "Yayın açılamadı"; stopInternal(true); }
                }
            }, 12000);
        } catch (Throwable t) {
            if (idx + 1 < cand.size()) attempt(app, my, cand, idx + 1);
            else { markDead(); error = "Yayın açılamadı"; stopInternal(true); }
        }
        fire();
    }

    /** icy:// düzeltir; .pls / .m3u / .asx liste dosyalarından ilk yayın adresini çıkarır. */
    private static String resolve(String u) {
        try {
            if (u.startsWith("icy://")) u = "http://" + u.substring(6);
            String lower = u.toLowerCase(java.util.Locale.ROOT);
            int q = lower.indexOf('?');
            String path = q > 0 ? lower.substring(0, q) : lower;
            boolean list = path.endsWith(".pls") || path.endsWith(".m3u") || path.endsWith(".asx") || path.endsWith(".xspf");
            if (!list) return u;
            byte[] b = Online.getBytes(u, 64 * 1024);
            String s = new String(b, "UTF-8");
            java.util.regex.Matcher mt = java.util.regex.Pattern.compile("(?i)(https?://[^\\s\"'<>]+)").matcher(s);
            if (mt.find()) return mt.group(1).trim();
        } catch (Throwable ignored) { }
        return u;
    }

    public static void stop() { stopInternal(true); }

    private static void stopInternal(boolean notify) {
        token++;
        paused = false; rec = false;
        MediaPlayer m = mp;
        mp = null; prepared = false;
        if (m != null) { try { m.stop(); } catch (Exception ignored) { } try { m.release(); } catch (Exception ignored) { } }
        try { if (am != null && focus != null) am.abandonAudioFocusRequest(focus); } catch (Exception ignored) { }
        focus = null;
        try { if (wl != null && wl.isHeld()) wl.release(); } catch (Exception ignored) { }
        wl = null;
        if (notify) H.post(RadioPlayer::fire);
    }
}
