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
    private boolean useFd, retriedFd, retryingFd;
    private long prepStamp;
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
    private float fade = 1f, duck = 1f;
    private long sleepEnd;
    private boolean sleepAtEnd;
    private float speed = 1f;
    private MediaPlayer nmp;
    private boolean nPrepared;
    private File nFile;
    private int plan = -1;
    /** Karışık çalmada geri dönebilmek için çalınan şarkıların geçmişi. */
    private final java.util.ArrayList<File> history = new java.util.ArrayList<>();
    private boolean noPush;

    private void pushHistory() {
        if (noPush || index < 0 || index >= queue.size()) return;
        File c = queue.get(index);
        if (!history.isEmpty() && history.get(history.size() - 1).equals(c)) return;
        history.add(c);
        while (history.size() > 300) history.remove(0);
    }
    private boolean xfading, nAuto;
    private long xfStart;
    private int xfMs;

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
                    duck = 0.25f; applyVol();
                    break;
                case AudioManager.AUDIOFOCUS_GAIN:
                    duck = 1f; applyVol();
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
            startPos = 0;   // uygulama açılınca şarkı baştan başlasın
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
        dropNext();
        if (index == from) index = to;
        else if (from < index && to >= index) index--;
        else if (from > index && to <= index) index++;
        fire();
    }
    /** Şarkıyı çalanın hemen arkasına koyar. */
    public void playNext(File f) {
        if (!hasTrack()) { List<File> one = new java.util.ArrayList<>(); one.add(f); play(one, 0); return; }
        int pos = queue.indexOf(f);
        if (pos >= 0 && pos != index) {
            int to = pos < index ? index : index + 1;
            moveInQueue(pos, Math.min(to, queue.size() - 1));
            return;
        }
        if (pos == index) return;
        queue.add(index + 1, f);
        dropNext();
        fire();
    }

    /** Kuyruktan bir şarkıyı çıkarır (çalan hariç). */
    public void removeFromQueue(int idx) {
        if (idx < 0 || idx >= queue.size() || idx == index) return;
        queue.remove(idx);
        if (idx < index) index--;
        dropNext();
        fire();
    }

    /** Şarkıyı kuyruğun sonuna ekler. */
    public void enqueue(File f) {
        if (!hasTrack()) { List<File> one = new java.util.ArrayList<>(); one.add(f); play(one, 0); return; }
        if (queue.contains(f)) return;
        queue.add(f);
        dropNext();
        fire();
    }
    public int index() { return index; }
    public boolean isPlaying() { heal(); try { return mp != null && prepared && mp.isPlaying(); } catch (Exception e) { return false; } }

    private long stuckHandled;
    /** Bayrak yanlışlıkla "hazır değil" kalmışsa ama ses çalıyorsa düzeltir; hazırlanmada takılmışsa şarkıyı yeniden kurar. */
    private void heal() {
        if (mp == null || prepared) return;
        try {
            if (mp.isPlaying()) { prepared = true; fire(); return; }
        } catch (Exception ignored) { }
        if (!wantPlay || android.os.Looper.myLooper() != android.os.Looper.getMainLooper()) return;
        if (prepStamp == stuckHandled || android.os.SystemClock.uptimeMillis() - prepStamp < 7000) return;
        stuckHandled = prepStamp;
        if (!retriedFd) {
            retriedFd = true; useFd = true; retryingFd = true;
            final int ix = index;
            release();
            playIndex(ix);
        } else {
            error = "Şarkı hazırlanamadı: " + (hasTrack() ? queue.get(index).getName() : "");
            Utils.toast(ctx, error);
            release();
            fire();
        }
    }
    public boolean isPrepared() { return prepared; }
    public int queueSize() { return queue.size(); }
    public int repeat() { return repeat; }
    public boolean shuffle() { return shuffle; }
    public String error() { return error; }

    public int pos() { heal(); try { return mp != null && prepared ? Math.max(0, mp.getCurrentPosition()) : 0; } catch (Exception e) { return 0; } }
    private double vPos;
    private long vNs;
    private int vRaw = -1;

    /** Görselleştirici için pürüzsüz konum (ms): MediaPlayer konumu kaba ve sıçramalı güncellenir; arada duvar saatiyle ilerletir, sapma büyükse hizalar. */
    public int vizPos() {
        int raw = pos();
        long now = System.nanoTime();
        if (!isPlaying()) { vPos = raw; vNs = now; vRaw = raw; return raw; }
        vPos += (now - vNs) / 1e6 * speed;
        vNs = now;
        if (raw != vRaw) {
            double err = raw - vPos;
            if (Math.abs(err) > 180) vPos = raw; else vPos += err * 0.12;
            vRaw = raw;
        }
        return (int) vPos;
    }

    public int dur() { heal(); try { return mp != null && prepared ? Math.max(0, mp.getDuration()) : 0; } catch (Exception e) { return 0; } }

    public void cycleRepeat() { repeat = (repeat + 1) % 3; prepareNext(); fire(); }
    public void toggleShuffle() { shuffle = !shuffle; plan = -1; prepareNext(); fire(); }

    public void play(List<File> q, int i) {
        queue.clear();
        queue.addAll(q);
        failures = 0;
        history.clear();
        noPush = true;
        try { playIndex(i); } finally { noPush = false; }
    }

    private void playIndex(int i) {
        if (i < 0 || i >= queue.size()) return;
        pushHistory();
        index = i;
        error = null;
        plan = -1;
        RadioPlayer.stop();
        release();
        speed = loadSpeed(queue.get(i));
        Stats.record(queue.get(i));
        wantPlay = true;
        prepared = false;
        if (!retryingFd) { useFd = false; retriedFd = false; }
        retryingFd = false;
        prepStamp = android.os.SystemClock.uptimeMillis();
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
            if (useFd) {
                try (java.io.FileInputStream fis = new java.io.FileInputStream(queue.get(i))) { mp.setDataSource(fis.getFD()); }
            } else mp.setDataSource(queue.get(i).getAbsolutePath());
            mp.setOnPreparedListener(m -> {
                prepared = true;
                failures = 0;
                if (startPos > 0) { try { m.seekTo(startPos); } catch (Exception ignored) { } startPos = 0; }
                if (wantPlay) {
                    if (requestFocus()) { m.start(); registerNoisy(true); applySpeed(); }
                    else { try { m.start(); registerNoisy(true); applySpeed(); } catch (Exception ignored) { } }  // odak verilmese de çal
                }
                applyVol();
                fire();
                prepareNext();
            });
            mp.setOnCompletionListener(this::onDone);
            mp.setOnErrorListener((m, what, extra) -> {
                prepared = false;
                if (!retriedFd) {   // önce dosya tanıtıcısı (FD) yöntemiyle bir kez daha dene
                    retriedFd = true; useFd = true; retryingFd = true;
                    final int ix = index;
                    release();
                    playIndex(ix);
                    return true;
                }
                error = "Çalınamadı (" + what + "/" + extra + "): " + queue.get(index).getName();
                Utils.toast(ctx, error);
                failures++;
                release();
                fire();
                if (failures < Math.min(queue.size(), 5)) next(true);
                return true;
            });
            mp.prepareAsync();
        } catch (Exception e) {
            error = "Çalınamadı: " + e.getMessage();
            Utils.toast(ctx, error);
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
        dropNext();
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
        if (xfading) dropNext();
        wantPlay = false;
        try { if (mp != null && prepared && mp.isPlaying()) mp.pause(); } catch (Exception ignored) { }
        fire();
    }

    public void resume() {
        wantPlay = true;
        try {
            if (mp != null && prepared) {
                if (requestFocus()) { mp.start(); registerNoisy(true); applySpeed(); }
            } else if (hasTrack()) {
                // çalar yok ya da hazırlanmada takılı kalmış: şarkıyı baştan kur (kaldığı yerden)
                int keep = mp != null ? 0 : startPos;
                startPos = keep;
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
        else if (shuffle && queue.size() > 1 && plan >= 0 && plan < queue.size() && plan != index) n = plan;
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
        if (shuffle) {
            while (!history.isEmpty()) {
                File h = history.remove(history.size() - 1);
                int hi = queue.indexOf(h);
                if (hi >= 0 && hi != index) {
                    noPush = true;
                    try { playIndex(hi); } finally { noPush = false; }
                    return;
                }
            }
        }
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

    // ---- ses seviyesi, uyku zamanlayıcısı, hız

    private void applyVol() {
        try { if (mp != null) { float v = fade * duck; mp.setVolume(v, v); } } catch (Exception ignored) { }
    }

    private void applySpeed() {
        try {
            if (mp != null && prepared && Math.abs(speed - 1f) > 0.001f) {
                mp.setPlaybackParams(mp.getPlaybackParams().setSpeed(speed));
            } else if (mp != null && prepared && Math.abs(speed - 1f) <= 0.001f) {
                android.media.PlaybackParams pp = mp.getPlaybackParams();
                if (Math.abs(pp.getSpeed() - 1f) > 0.001f) mp.setPlaybackParams(pp.setSpeed(1f));
            }
        } catch (Exception ignored) { }
    }

    private static String speedKey(File f) { return "spd:" + f.getAbsolutePath(); }
    private float loadSpeed(File f) {
        try { return Float.parseFloat(Prefs.get(speedKey(f), "1")); } catch (Exception e) { return 1f; }
    }
    public float speed() { return speed; }
    /** Hızı bu şarkı için kaydeder (1.0 = normal). */
    public void setSpeed(float v) {
        speed = Math.max(0.5f, Math.min(2f, v));
        File f = current();
        if (f != null) Prefs.put(speedKey(f), speed == 1f ? "" : String.valueOf(speed));
        applySpeed();
        fire();
    }

    private final Runnable sleepRun = new Runnable() {
        @Override public void run() {
            if (sleepEnd == 0) return;
            long left = sleepEnd - android.os.SystemClock.uptimeMillis();
            if (left <= 0) {
                sleepEnd = 0; fade = 1f;
                pause();
                applyVol();
                return;
            }
            fade = left < 20000 ? Math.max(0.05f, left / 20000f) : 1f;
            applyVol();
            tick.postDelayed(this, left < 20000 ? 200 : 1000);
        }
    };

    /** Dakika sonra yavaşça kısıp durdurur. 0 = iptal. */
    public void setSleep(int minutes) {
        tick.removeCallbacks(sleepRun);
        sleepAtEnd = false;
        fade = 1f;
        applyVol();
        if (minutes <= 0) { sleepEnd = 0; fire(); return; }
        sleepEnd = android.os.SystemClock.uptimeMillis() + minutes * 60000L;
        tick.post(sleepRun);
        fire();
    }

    /** Bu şarkı bitince durdurur. */
    public void setSleepAtEnd(boolean on) {
        tick.removeCallbacks(sleepRun);
        sleepEnd = 0; fade = 1f; applyVol();
        sleepAtEnd = on;
        if (on) dropNext();
        fire();
    }

    public long sleepLeftMs() { return sleepEnd == 0 ? 0 : Math.max(0, sleepEnd - android.os.SystemClock.uptimeMillis()); }
    public boolean sleepAtEnd() { return sleepAtEnd; }

    // ---- boşluksuz (gapless) geçiş

    private int peekNext() {
        if (queue.isEmpty() || index < 0) return -1;
        if (repeat == 2) return index;
        if (shuffle && queue.size() > 1) {
            if (plan < 0 || plan == index || plan >= queue.size()) {
                do { plan = rnd.nextInt(queue.size()); } while (plan == index);
            }
            return plan;
        }
        int n = index + 1;
        if (n >= queue.size()) return repeat == 1 ? 0 : -1;
        return n;
    }

    private void dropNext() {
        try { if (mp != null && nmp != null) mp.setNextMediaPlayer(null); } catch (Exception ignored) { }
        if (nmp != null) { try { nmp.release(); } catch (Exception ignored) { } }
        nmp = null; nPrepared = false; nFile = null; nAuto = false;
        if (xfading) { xfading = false; applyVol(); }
        tick.removeCallbacks(xfRun);
    }

    private void prepareNext() {
        try {
            dropNext();
            if ((!Prefs.flag("gapless", true) && xfSec() == 0) || sleepAtEnd || mp == null || !prepared) return;
            int n = peekNext();
            if (n < 0 || n >= queue.size()) return;
            final File nf = queue.get(n);
            if (!nf.exists()) return;
            if (loadSpeed(nf) != 1f) return; // hızı farklı şarkıda normal geçiş
            final MediaPlayer m = new MediaPlayer();
            nmp = m; nFile = nf;
            m.setAudioAttributes(new AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build());
            try { m.setAudioSessionId(mp.getAudioSessionId()); } catch (Exception e) { dropNext(); return; }
            m.setWakeMode(ctx, PowerManager.PARTIAL_WAKE_LOCK);
            m.setDataSource(nf.getAbsolutePath());
            m.setOnPreparedListener(x -> {
                if (x != nmp || mp == null) return;
                if (xfSec() > 0) { nPrepared = true; nAuto = false; tick.removeCallbacks(xfRun); tick.post(xfRun); return; }
                try { mp.setNextMediaPlayer(x); nPrepared = true; nAuto = true; } catch (Exception e) { dropNext(); }
            });
            m.setOnCompletionListener(this::onDone);
            m.setOnErrorListener((x, w, e) -> { if (x == nmp) dropNext(); return true; });
            m.prepareAsync();
        } catch (Exception e) { dropNext(); }
    }

    public void refreshNext() { prepareNext(); }

    public int xfSec() { return Math.max(0, Math.min(12, Prefs.geti("xfade", 0))); }

    /** Hazır sıradaki şarkıya geçer. Çapraz geçiş kapalıysa sıradaki zaten kendiliğinden başlamıştır. */
    private boolean swapToNext() {
        if (nmp == null || !nPrepared || nFile == null) return false;
        int n = queue.indexOf(nFile);
        if (n < 0) return false;
        tick.removeCallbacks(xfRun);
        MediaPlayer old = mp;
        MediaPlayer nx = nmp;
        boolean wasAuto = nAuto;
        mp = nx; nmp = null; nPrepared = false; nFile = null; nAuto = false; xfading = false;
        pushHistory();
        index = n; plan = -1; error = null;
        try { old.release(); } catch (Exception ignored) { }
        prepared = true;
        speed = 1f;
        if (!wasAuto) { try { if (!nx.isPlaying()) nx.start(); } catch (Exception ignored) { } }
        applyVol();
        Stats.record(queue.get(index));
        fire();
        prepareNext();
        return true;
    }

    private final Runnable xfRun = new Runnable() {
        @Override public void run() {
            try {
                if (mp == null || nmp == null || !prepared || !nPrepared) return;
                if (!xfading) {
                    if (!mp.isPlaying()) { tick.postDelayed(this, 200); return; }
                    int d = mp.getDuration(), p = mp.getCurrentPosition(), xs = xfSec() * 1000;
                    if (xs <= 0 || d < xs * 2 + 2000) return;      // şarkı kısa: normal geçiş
                    if (d - p > xs) { tick.postDelayed(this, Math.min(500, Math.max(60, d - p - xs))); return; }
                    xfading = true; xfMs = Math.max(500, d - p); xfStart = android.os.SystemClock.uptimeMillis();
                    nmp.setVolume(0f, 0f);
                    nmp.start();
                }
                float t = Math.min(1f, (android.os.SystemClock.uptimeMillis() - xfStart) / (float) xfMs);
                float vo = (float) Math.cos(t * Math.PI / 2), vi = (float) Math.sin(t * Math.PI / 2), base = fade * duck;
                mp.setVolume(vo * base, vo * base);
                nmp.setVolume(vi * base, vi * base);
                if (t >= 1f) { if (!swapToNext()) dropNext(); return; }
                tick.postDelayed(this, 40);
            } catch (Exception e) { dropNext(); }
        }
    };

    private void onDone(MediaPlayer m) {
        if (m != mp) return;
        if (sleepAtEnd) {
            sleepAtEnd = false; wantPlay = false;
            fire();
            return;
        }
        if (swapToNext()) return;
        next(true);
    }
}
