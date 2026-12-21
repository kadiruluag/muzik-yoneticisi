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

    public static void play(Context c, String stationName, String streamUrl) {
        final Context app = c.getApplicationContext();
        stopInternal(false);
        try { Player.get(app).pause(); } catch (Throwable ignored) { }
        name = stationName; url = streamUrl; error = ""; prepared = false;
        try { app.startForegroundService(new Intent(app, RadioService.class)); } catch (Throwable ignored) { }
        try {
            am = (AudioManager) app.getSystemService(Context.AUDIO_SERVICE);
            AudioAttributes aa = new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build();
            focus = new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN).setAudioAttributes(aa)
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
            final MediaPlayer m = new MediaPlayer();
            mp = m;
            m.setAudioAttributes(aa);
            m.setWakeMode(app, PowerManager.PARTIAL_WAKE_LOCK);
            m.setDataSource(streamUrl);
            m.setOnPreparedListener(x -> { if (mp != x) return; prepared = true; try { x.start(); } catch (Exception ignored) { } H.post(RadioPlayer::fire); });
            m.setOnErrorListener((x, what, extra) -> {
                if (mp != x) return true;
                error = "Yayın açılamadı";
                stopInternal(true);
                return true;
            });
            m.setOnCompletionListener(x -> { if (mp == x) { error = "Yayın kesildi"; stopInternal(true); } });
            m.prepareAsync();
        } catch (Throwable t) {
            error = "Yayın açılamadı";
            stopInternal(true);
        }
        fire();
    }

    public static void stop() { stopInternal(true); }

    private static void stopInternal(boolean notify) {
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
