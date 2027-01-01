package com.muzikyoneticisi;

import android.app.Activity;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.media.MediaPlayer;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.VideoView;
import java.io.File;

/** Yerleşik video oynatıcı: oynat/duraklat, ±10 sn, arama çubuğu, hız, kaldığın yerden devam. Telefonu yatırınca tam ekran olur. */
public final class VideoViewer extends FrameLayout {
    public interface Host { void close(); void openExternal(File f); void share(File f); }

    private final Activity a;
    private final Host host;
    private final File file;
    private final VideoView vv;
    private final SeekBar seek;
    private final TextView time, title, speedBtn;
    private final IconView playIcon;
    private final LinearLayout top, bottom;
    private final android.os.Handler h = new android.os.Handler(android.os.Looper.getMainLooper());
    private MediaPlayer mp;
    private boolean bars = true, closed, tracking, failed;
    private boolean locked;
    private TextView hud;              // ortadaki parlaklık / ses / sarma göstergesi
    private FrameLayout lockBtn;
    private IconView lockIcon;
    private float dX, dY, startBright, gestAmt;
    private int gMode, startVol, startPos, seekTarget;   // gMode: 0 yok, 1 parlaklık, 2 ses, 3 sarma
    private final Runnable hideHud = new Runnable() { @Override public void run() { if (hud != null) hud.setVisibility(View.GONE); } };
    private final Runnable hideLock = new Runnable() { @Override public void run() { if (locked && lockBtn != null) lockBtn.animate().alpha(0f).setDuration(200).start(); } };
    private long seekingUntil;   // atlama bitene kadar çubuk eski konuma geri sıçramasın
    private final float[] speeds = {1f, 1.25f, 1.5f, 2f, 0.75f};
    private int speedIdx;
    private final Runnable tick = new Runnable() {
        @Override public void run() {
            if (closed) return;
            if (!tracking && mp != null && System.currentTimeMillis() > seekingUntil) {
                try {
                    seek.setMax(Math.max(1, vv.getDuration()));
                    seek.setProgress(vv.getCurrentPosition());
                    time.setText(fmt(vv.getCurrentPosition()) + " / " + fmt(vv.getDuration()));
                    playIcon.set(vv.isPlaying() ? IconView.PAUSE : IconView.PLAY);
                } catch (Throwable ignored) { }
            }
            h.postDelayed(this, 300);
        }
    };
    private final Runnable autoHide = new Runnable() { @Override public void run() { if (bars && vv.isPlaying()) toggleBars(); } };

    private static String fmt(int ms) {
        int s = Math.max(0, ms) / 1000;
        return s >= 3600 ? String.format("%d:%02d:%02d", s / 3600, (s / 60) % 60, s % 60) : String.format("%d:%02d", s / 60, s % 60);
    }

    public VideoViewer(Activity a, File f, Host host) {
        super(a);
        this.a = a;
        this.host = host;
        this.file = f;
        setBackgroundColor(Color.BLACK);
        setClickable(true);
        setKeepScreenOn(true);
        try { Player.get(a).pause(); } catch (Throwable ignored) { }

        vv = new VideoView(a);
        addView(vv, new FrameLayout.LayoutParams(-1, -1, Gravity.CENTER));
        View tap = new View(a);
        tap.setOnTouchListener((v, ev) -> onGesture(v, ev));
        addView(tap, new FrameLayout.LayoutParams(-1, -1));

        hud = Theme.text(a, "", 18, Color.WHITE, true);
        hud.setGravity(Gravity.CENTER);
        hud.setPadding(Theme.dp(18), Theme.dp(10), Theme.dp(18), Theme.dp(10));
        hud.setBackground(Theme.rounded(0xB3000000, 18));
        hud.setVisibility(View.GONE);
        addView(hud, new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER));

        // ekranın en sağ kenarında kilit düğmesi
        lockBtn = new FrameLayout(a);
        lockBtn.setBackground(Theme.rounded(0xB3000000, 26));
        lockIcon = new IconView(a, IconView.LOCK, PlayerUi.RED);
        lockBtn.addView(lockIcon, new FrameLayout.LayoutParams(Theme.dp(24), Theme.dp(24), Gravity.CENTER));
        lockBtn.setOnClickListener(v -> setLocked(!locked));
        FrameLayout.LayoutParams lkp = new FrameLayout.LayoutParams(Theme.dp(48), Theme.dp(48), Gravity.END | Gravity.CENTER_VERTICAL);
        lkp.rightMargin = Theme.dp(8);
        addView(lockBtn, lkp);

        top = new LinearLayout(a);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.setBackgroundColor(0xB3000000);
        top.setPadding(Theme.dp(4), Theme.dp(4), Theme.dp(10), Theme.dp(4));
        top.addView(btn(IconView.BACK, v -> close()), new LinearLayout.LayoutParams(Theme.dp(46), Theme.dp(46)));
        title = Theme.text(a, f.getName(), 15, Color.WHITE, true);
        title.setSingleLine(true);
        title.setEllipsize(android.text.TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(0, -2, 1f);
        tp.leftMargin = Theme.dp(4);
        top.addView(title, tp);
        top.addView(btn(IconView.SHARE, v -> host.share(file)), new LinearLayout.LayoutParams(Theme.dp(46), Theme.dp(46)));
        addView(top, new FrameLayout.LayoutParams(-1, -2, Gravity.TOP));

        bottom = new LinearLayout(a);
        bottom.setOrientation(LinearLayout.VERTICAL);
        bottom.setBackgroundColor(0xB3000000);
        bottom.setPadding(Theme.dp(12), Theme.dp(6), Theme.dp(12), Theme.dp(8));
        seek = new SeekBar(a);
        seek.setProgressTintList(ColorStateList.valueOf(PlayerUi.RED));
        seek.setThumbTintList(ColorStateList.valueOf(PlayerUi.RED));
        seek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar s, int p, boolean user) { if (user) time.setText(fmt(p) + " / " + fmt(vv.getDuration())); }
            @Override public void onStartTrackingTouch(SeekBar s) { tracking = true; }
            @Override public void onStopTrackingTouch(SeekBar s) { tracking = false; goTo(s.getProgress()); }
        });
        bottom.addView(seek, new LinearLayout.LayoutParams(-1, -2));
        LinearLayout row = new LinearLayout(a);
        row.setGravity(Gravity.CENTER_VERTICAL);
        time = Theme.text(a, "0:00 / 0:00", 12, 0xFFDDDDDD, false);
        row.addView(time, new LinearLayout.LayoutParams(0, -2, 1f));
        row.addView(btn(IconView.SKIP_BACK, PlayerUi.RED, v -> jump(-10000)), new LinearLayout.LayoutParams(Theme.dp(46), Theme.dp(46)));
        FrameLayout pb = new FrameLayout(a);
        pb.setBackground(Theme.rippleCircle(PlayerUi.RED));
        playIcon = new IconView(a, IconView.PLAY, Color.WHITE);
        pb.addView(playIcon, new FrameLayout.LayoutParams(Theme.dp(26), Theme.dp(26), Gravity.CENTER));
        pb.setOnClickListener(v -> { if (vv.isPlaying()) vv.pause(); else vv.start(); playIcon.set(vv.isPlaying() ? IconView.PAUSE : IconView.PLAY); });
        LinearLayout.LayoutParams pp = new LinearLayout.LayoutParams(Theme.dp(52), Theme.dp(52));
        pp.setMargins(Theme.dp(8), 0, Theme.dp(8), 0);
        row.addView(pb, pp);
        row.addView(btn(IconView.SKIP_FWD, PlayerUi.RED, v -> jump(10000)), new LinearLayout.LayoutParams(Theme.dp(46), Theme.dp(46)));
        speedBtn = Theme.text(a, "1x", 13, PlayerUi.RED, true);
        speedBtn.setGravity(Gravity.CENTER);
        speedBtn.setOnClickListener(v -> cycleSpeed());
        row.addView(speedBtn, new LinearLayout.LayoutParams(0, Theme.dp(46), 1f));
        bottom.addView(row, new LinearLayout.LayoutParams(-1, -2));
        addView(bottom, new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM));

        vv.setOnPreparedListener(m -> {
            mp = m;
            try { m.setOnSeekCompleteListener(x -> seekingUntil = 0); } catch (Throwable ignored) { }
            int pos = Prefs.geti("vidpos:" + file.getAbsolutePath(), 0);
            if (pos > 3000 && pos < vv.getDuration() - 3000) goTo(pos);
            vv.start();
            h.postDelayed(autoHide, 3000);
        });
        vv.setOnCompletionListener(m -> { Prefs.puti("vidpos:" + file.getAbsolutePath(), 0); playIcon.set(IconView.PLAY); if (!bars) toggleBars(); });
        vv.setOnErrorListener((m, w, e) -> {
            if (!failed) {
                failed = true;
                Utils.toast(a, "Bu video yerleşik oynatıcıyla açılamadı, başka uygulamaya veriliyor");
                h.post(() -> host.openExternal(file));
                h.post(this::close);
            }
            return true;
        });
        vv.setVideoPath(f.getAbsolutePath());
        h.post(tick);
    }

    private View btn(int icon, OnClickListener l) { return btn(icon, Color.WHITE, l); }

    private View btn(int icon, int color, OnClickListener l) {
        FrameLayout b = new FrameLayout(a);
        b.setBackground(Theme.rippleCircle(0));
        b.addView(new IconView(a, icon, color), new FrameLayout.LayoutParams(Theme.dp(24), Theme.dp(24), Gravity.CENTER));
        b.setOnClickListener(l);
        return b;
    }

    /** Tam istenen saniyeye atla (varsayılan atlama en yakın önceki anahtar kareye, yani çoğu zaman başa dönerdi). */
    private void goTo(int ms) {
        try {
            int t = Math.max(0, Math.min(vv.getDuration(), ms));
            seekingUntil = System.currentTimeMillis() + 2500;
            seek.setProgress(t);
            time.setText(fmt(t) + " / " + fmt(vv.getDuration()));
            if (mp != null) mp.seekTo(t, MediaPlayer.SEEK_CLOSEST); else vv.seekTo(t);
        } catch (Throwable x) { try { vv.seekTo(ms); } catch (Throwable ignored) { } }
    }

    private void jump(int d) { try { goTo(vv.getCurrentPosition() + d); } catch (Throwable ignored) { } }

    private void cycleSpeed() {
        if (mp == null) return;
        speedIdx = (speedIdx + 1) % speeds.length;
        try {
            boolean was = vv.isPlaying();
            mp.setPlaybackParams(mp.getPlaybackParams().setSpeed(speeds[speedIdx]));
            if (!was) vv.pause();
            speedBtn.setText(speeds[speedIdx] == (int) speeds[speedIdx] ? (int) speeds[speedIdx] + "x" : speeds[speedIdx] + "x");
        } catch (Throwable t) { Utils.toast(a, "Bu videoda hız değiştirilemiyor"); }
    }

    private void setLocked(boolean on) {
        locked = on;
        lockIcon.set(on ? IconView.LOCK : IconView.UNLOCK);
        h.removeCallbacks(hideLock);
        if (on) {
            if (bars) toggleBars();
            lockBtn.setAlpha(1f);
            h.postDelayed(hideLock, 2000);
            Utils.toast(a, "Ekran kilitlendi — sağ kenardaki kilide dokunarak aç");
        } else {
            lockBtn.setAlpha(1f);
            if (!bars) toggleBars();
        }
    }

    private void showHud(String t) {
        hud.setText(t);
        hud.setVisibility(View.VISIBLE);
        h.removeCallbacks(hideHud);
        h.postDelayed(hideHud, 900);
    }

    /** Sol yarıda dikey kaydırma = parlaklık, sağ yarıda = ses, yatay kaydırma = ileri/geri sarma, dokunma = çubukları göster. */
    private boolean onGesture(View v, MotionEvent ev) {
        int w = Math.max(1, getWidth()), hh = Math.max(1, getHeight());
        switch (ev.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                dX = ev.getX(); dY = ev.getY(); gMode = 0;
                return true;
            case MotionEvent.ACTION_MOVE: {
                if (locked) return true;
                float dx = ev.getX() - dX, dy = ev.getY() - dY;
                if (gMode == 0) {
                    float slop = Theme.dp(14);
                    if (Math.abs(dx) < slop && Math.abs(dy) < slop) return true;
                    if (Math.abs(dy) > Math.abs(dx)) {
                        if (dX < w / 2f) {
                            gMode = 1;
                            float b = a.getWindow().getAttributes().screenBrightness;
                            if (b < 0) {
                                try { b = android.provider.Settings.System.getInt(a.getContentResolver(), android.provider.Settings.System.SCREEN_BRIGHTNESS) / 255f; }
                                catch (Throwable t) { b = 0.5f; }
                            }
                            startBright = b;
                        } else {
                            gMode = 2;
                            try { startVol = ((android.media.AudioManager) a.getSystemService(android.content.Context.AUDIO_SERVICE)).getStreamVolume(android.media.AudioManager.STREAM_MUSIC); }
                            catch (Throwable t) { startVol = 0; }
                        }
                    } else if (vv.getDuration() > 0) {
                        gMode = 3;
                        startPos = vv.getCurrentPosition();
                    } else return true;
                    dX = ev.getX(); dY = ev.getY();   // eşik sonrası yeniden say
                    dx = 0; dy = 0;
                }
                if (gMode == 1) {
                    float nb = Math.max(0.02f, Math.min(1f, startBright - dy / (hh * 0.75f)));
                    android.view.WindowManager.LayoutParams lp = a.getWindow().getAttributes();
                    lp.screenBrightness = nb;
                    a.getWindow().setAttributes(lp);
                    showHud("Parlaklık  %" + Math.round(nb * 100));
                } else if (gMode == 2) {
                    try {
                        android.media.AudioManager am = (android.media.AudioManager) a.getSystemService(android.content.Context.AUDIO_SERVICE);
                        int max = Math.max(1, am.getStreamMaxVolume(android.media.AudioManager.STREAM_MUSIC));
                        int nv = Math.max(0, Math.min(max, Math.round(startVol - dy / (hh * 0.75f) * max)));
                        am.setStreamVolume(android.media.AudioManager.STREAM_MUSIC, nv, 0);
                        showHud((nv == 0 ? "Ses kapalı" : "Ses  %" + Math.round(nv * 100f / max)));
                    } catch (Throwable t) { }
                } else if (gMode == 3) {
                    int dur = vv.getDuration();
                    int span = Math.min(dur, 120000);   // ekranın tamamı ≈ 2 dk
                    seekTarget = Math.max(0, Math.min(dur, startPos + Math.round(dx / w * span)));
                    int diff = (seekTarget - startPos) / 1000;
                    showHud((diff >= 0 ? "+" : "−") + fmt(Math.abs(diff) * 1000) + "\n" + fmt(seekTarget) + " / " + fmt(dur));
                }
                return true;
            }
            case MotionEvent.ACTION_UP:
                if (gMode == 3) goTo(seekTarget);
                else if (gMode == 0 && Math.abs(ev.getX() - dX) < Theme.dp(14) && Math.abs(ev.getY() - dY) < Theme.dp(14)) {
                    if (locked) {   // kilitliyken dokununca yalnızca kilit düğmesi görünür
                        lockBtn.animate().cancel();
                        lockBtn.setAlpha(1f);
                        h.removeCallbacks(hideLock);
                        h.postDelayed(hideLock, 2000);
                    } else toggleBars();
                }
                gMode = 0;
                return true;
            case MotionEvent.ACTION_CANCEL:
                gMode = 0;
                return true;
        }
        return true;
    }

    private void toggleBars() {
        bars = !bars;
        h.removeCallbacks(autoHide);
        float dy = Theme.dp(110);
        lockBtn.animate().alpha(bars || locked ? 1f : 0f).setDuration(160).start();
        top.animate().translationY(bars ? 0 : -dy).alpha(bars ? 1 : 0).setDuration(160).start();
        bottom.animate().translationY(bars ? 0 : dy).alpha(bars ? 1 : 0).setDuration(160).start();
        if (bars) h.postDelayed(autoHide, 4000);
    }

    public void back() { if (locked) { Utils.toast(a, "Ekran kilitli"); return; } close(); }

    private void close() {
        if (closed) return;
        closed = true;
        h.removeCallbacksAndMessages(null);
        try {
            int pos = vv.getCurrentPosition();
            if (pos > 0) Prefs.puti("vidpos:" + file.getAbsolutePath(), pos);
            vv.stopPlayback();
        } catch (Throwable ignored) { }
        setKeepScreenOn(false);
        host.close();
    }
}
