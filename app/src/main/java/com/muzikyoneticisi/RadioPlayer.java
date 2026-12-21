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

    public static boolean active() { return mp != null; }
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
        name = stationName; url = urls.length > 0 ? urls[0] : ""; error = ""; prepared = false;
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

    private static void attempt(final Context app, final int my, final List<String> cand, final int idx) {
        if (my != token) return;
        if (idx >= cand.size()) { error = "Yayın açılamadı"; stopInternal(true); return; }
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
            m.setOnPreparedListener(x -> { if (mp != x) return; prepared = true; try { x.start(); } catch (Exception ignored) { } H.post(RadioPlayer::fire); });
            m.setOnErrorListener((x, what, extra) -> {
                if (mp != x) return true;
                MediaPlayer cur = mp;
                mp = null; prepared = false;
                try { cur.release(); } catch (Exception ignored) { }
                if (idx + 1 < cand.size()) { attempt(app, my, cand, idx + 1); }
                else { error = "Yayın açılamadı"; stopInternal(true); }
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
                    else { error = "Yayın açılamadı"; stopInternal(true); }
                }
            }, 12000);
        } catch (Throwable t) {
            if (idx + 1 < cand.size()) attempt(app, my, cand, idx + 1);
            else { error = "Yayın açılamadı"; stopInternal(true); }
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
