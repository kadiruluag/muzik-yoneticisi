package com.muzikyoneticisi;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.media.AudioAttributes;
import android.media.AudioFocusRequest;
import android.media.AudioManager;
import android.media.MediaPlayer;
import android.os.PowerManager;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/** Uygulama içi müzik çalar (tek örnek). */
public final class Player {
    public interface Listener { void onPlayerChanged(); }

    private static Player inst;

    public static Player get(Context c) {
        if (inst == null) inst = new Player(c.getApplicationContext());
        return inst;
    }

    private final Context ctx;
    private final AudioManager am;
    private MediaPlayer mp;
    private final List<File> queue = new ArrayList<>();
    private int index = -1;
    private boolean prepared;
    private boolean wantPlay;
    private int repeat = 0; // 0 kapalı, 1 liste, 2 tek şarkı
    private boolean shuffle;
    private int failures;
    private final List<Listener> listeners = new ArrayList<>();
    private final Random rnd = new Random();
    private AudioFocusRequest focusReq;
    private boolean pausedByFocus;
    private boolean noisyRegistered;
    private String error;

    private final BroadcastReceiver noisy = new BroadcastReceiver() {
        @Override public void onReceive(Context context, Intent intent) {
            if (AudioManager.ACTION_AUDIO_BECOMING_NOISY.equals(intent.getAction())) pause();
        }
    };

    private final AudioManager.OnAudioFocusChangeListener focusListener = change -> {
        if (mp == null) return;
        try {
            switch (change) {
                case AudioManager.AUDIOFOCUS_LOSS:
                    pausedByFocus = false;
                    pause();
                    break;
                case AudioManager.AUDIOFOCUS_LOSS_TRANSIENT:
                    if (isPlaying()) { pausedByFocus = true; pause(); }
                    break;
                case AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK:
                    mp.setVolume(0.25f, 0.25f);
                    break;
                case AudioManager.AUDIOFOCUS_GAIN:
                    mp.setVolume(1f, 1f);
                    if (pausedByFocus) { pausedByFocus = false; resume(); }
                    break;
                default: break;
            }
        } catch (Exception ignored) { }
    };

    private Player(Context c) {
        ctx = c;
        am = (AudioManager) c.getSystemService(Context.AUDIO_SERVICE);
    }

    public void addListener(Listener l) { if (!listeners.contains(l)) listeners.add(l); }
    public void removeListener(Listener l) { listeners.remove(l); }
    private void fire() {
        saveState(false);
        for (Listener l : new ArrayList<>(listeners)) l.onPlayerChanged();
    }

    // ---- güncelleme / kapanma sonrası kaldığı yerden devam

    private long lastSave;
    private int startPos;
    private final android.os.Handler tick = new android.os.Handler(android.os.Looper.getMainLooper());
    private final Runnable saver = new Runnable() {
        @Override public void run() {
            saveState(true);
            if (isPlaying()) tick.postDelayed(this, 4000);
        }
    };

    private void saveState(boolean force) {
        try {
            long now = android.os.SystemClock.uptimeMillis();
            if (!hasTrack()) return;
            if (!force && now - lastSave < 1500) return;
            lastSave = now;
            org.json.JSONArray a = new org.json.JSONArray();
            for (File f : queue) a.put(f.getAbsolutePath());
            org.json.JSONObject o = new org.json.JSONObject();
            o.put("q", a).put("i", index).put("pos", pos()).put("play", wantPlay).put("rep", repeat).put("shuf", shuffle);
            Prefs.put("resume_state", o.toString());
            tick.removeCallbacks(saver);
            if (isPlaying()) tick.postDelayed(saver, 4000);
        } catch (Exception ignored) { }
    }

    /** Kayıtlı sırayı yükler. Güncelleme sonrası çalıyorduysa çalmaya devam eder. Döner: başlatıldı mı. */
    public boolean restore(boolean onlyIfWasPlaying) {
        try {
            if (hasTrack()) return false;
            String s = Prefs.get("resume_state", "");
            if (s.isEmpty()) return false;
            org.json.JSONObject o = new org.json.JSONObject(s);
            if (onlyIfWasPlaying && !o.optBoolean("play", false)) return false;
            org.json.JSONArray a = o.getJSONArray("q");
            List<File> q = new ArrayList<>();
            int idx = o.optInt("i", 0), mapped = -1;
            for (int k = 0; k < a.length(); k++) {
                File f = new File(a.getString(k));
                if (!f.exists()) continue;
                if (k == idx) mapped = q.size();
                q.add(f);
            }
            if (q.isEmpty() || mapped < 0) return false;
            repeat = o.optInt("rep", 0);
            shuffle = o.optBoolean("shuf", false);
            startPos = Math.max(0, o.optInt("pos", 0) - 500);
            play(q, mapped);
            return true;
        } catch (Throwable e) { return false; }
    }

    public boolean hasTrack() { return index >= 0 && index < queue.size(); }
    public File current() { return hasTrack() ? queue.get(index) : null; }
    public List<File> queue() { return queue; }

    /** Sıradaki listede bir şarkının yerini değiştirir; çalan şarkı kesilmez. */
    public void moveInQueue(int from, int to) {
        if (from < 0 || to < 0 || from >= queue.size() || to >= queue.size() || from == to) return;
        File f = queue.remove(from);
        queue.add(to, f);
        if (index == from) index = to;
        else if (from < index && to >= index) index--;
        else if (from > index && to <= index) index++;
        fire();
    }
    public int index() { return index; }
    public boolean isPlaying() { try { return mp != null && prepared && mp.isPlaying(); } catch (Exception e) { return false; } }
    public boolean isPrepared() { return prepared; }
    public int repeat() { return repeat; }
    public boolean shuffle() { return shuffle; }
    public String error() { return error; }

    public int pos() { try { return mp != null && prepared ? mp.getCurrentPosition() : 0; } catch (Exception e) { return 0; } }
    public int dur() { try { return mp != null && prepared ? mp.getDuration() : 0; } catch (Exception e) { return 0; } }

    public void cycleRepeat() { repeat = (repeat + 1) % 3; fire(); }
    public void toggleShuffle() { shuffle = !shuffle; fire(); }

    public void play(List<File> q, int i) {
        queue.clear();
        queue.addAll(q);
        failures = 0;
        playIndex(i);
    }

    private void playIndex(int i) {
        if (i < 0 || i >= queue.size()) return;
        index = i;
        error = null;
        RadioPlayer.stop();
        release();
        wantPlay = true;
        prepared = false;
        try {
            ctx.startForegroundService(new Intent(ctx, PlayService.class));
        } catch (Throwable ignored) { }
        try {
            mp = new MediaPlayer();
            mp.setAudioAttributes(new AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build());
            mp.setWakeMode(ctx, PowerManager.PARTIAL_WAKE_LOCK);
            Eq.attach(mp.getAudioSessionId());
            mp.setDataSource(queue.get(i).getAbsolutePath());
            mp.setOnPreparedListener(m -> {
                prepared = true;
                failures = 0;
                if (startPos > 0) { try { m.seekTo(startPos); } catch (Exception ignored) { } startPos = 0; }
                if (wantPlay && requestFocus()) { m.start(); registerNoisy(true); }
                fire();
            });
            mp.setOnCompletionListener(m -> next(true));
            mp.setOnErrorListener((m, what, extra) -> {
                prepared = false;
                error = "Çalınamadı: " + queue.get(index).getName();
                failures++;
                release();
                fire();
                if (failures < Math.min(queue.size(), 5)) next(true);
                return true;
            });
            mp.prepareAsync();
        } catch (Exception e) {
            error = "Çalınamadı: " + e.getMessage();
            release();
        }
        fire();
    }

    private boolean requestFocus() {
        try {
            if (focusReq == null) {
                focusReq = new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
                        .setAudioAttributes(new AudioAttributes.Builder()
                                .setUsage(AudioAttributes.USAGE_MEDIA)
                                .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
                        .setOnAudioFocusChangeListener(focusListener).build();
            }
            return am.requestAudioFocus(focusReq) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED;
        } catch (Exception e) {
            return true;
        }
    }

    private void registerNoisy(boolean on) {
        try {
            if (on && !noisyRegistered) {
                ctx.registerReceiver(noisy, new IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY));
                noisyRegistered = true;
            } else if (!on && noisyRegistered) {
                ctx.unregisterReceiver(noisy);
                noisyRegistered = false;
            }
        } catch (Exception ignored) { }
    }

    private void release() {
        if (mp != null) {
            Eq.detach();
            try { mp.release(); } catch (Exception ignored) { }
            mp = null;
        }
        prepared = false;
    }

    public void toggle() {
        if (isPlaying()) pause(); else resume();
    }

    public void pause() {
        wantPlay = false;
        try { if (mp != null && prepared && mp.isPlaying()) mp.pause(); } catch (Exception ignored) { }
        fire();
    }

    public void resume() {
        wantPlay = true;
        try {
            if (mp != null && prepared) {
                if (requestFocus()) { mp.start(); registerNoisy(true); }
            } else if (hasTrack() && mp == null) {
                playIndex(index);
                return;
            }
        } catch (Exception ignored) { }
        fire();
    }

    public void next(boolean auto) {
        if (queue.isEmpty()) return;
        int n;
        if (auto && repeat == 2) n = index;
        else if (shuffle && queue.size() > 1) {
            do { n = rnd.nextInt(queue.size()); } while (n == index);
        } else {
            n = index + 1;
            if (n >= queue.size()) {
                if (repeat == 1 || !auto) n = 0;
                else { wantPlay = false; fire(); return; }
            }
        }
        playIndex(n);
    }

    public void prev() {
        if (queue.isEmpty()) return;
        if (pos() > 3000) { seekTo(0); return; }
        int n = index - 1;
        if (n < 0) n = queue.size() - 1;
        playIndex(n);
    }

    public void seekTo(int ms) {
        try {
            if (mp != null && prepared) mp.seekTo(Math.max(0, Math.min(ms, dur())));
        } catch (Exception ignored) { }
        fire();
    }

    public void seekBy(int deltaMs) { seekTo(pos() + deltaMs); }

    public void stop() {
        wantPlay = false;
        release();
        registerNoisy(false);
        try { if (focusReq != null) am.abandonAudioFocusRequest(focusReq); } catch (Exception ignored) { }
        queue.clear();
        index = -1;
        Prefs.put("resume_state", "");
        fire();
    }
}
