package com.muzikyoneticisi;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.media.MediaMetadataRetriever;
import android.media.MediaPlayer;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.io.File;
import java.util.Locale;

/** Ses kesme: dalga üzerinde aralık seç, dinleyerek ince ayarla, kesip adlandır ve paylaş. */
public class CutActivity extends Activity {
    private File file;
    private double dur;                 // saniye
    private CutView cv;
    private TextView tStart, tEnd, tLen, playBtn, cutBtn, quickBtn;
    private MediaPlayer mp;
    private boolean playing;
    private final Handler h = new Handler(Looper.getMainLooper());
    private final Runnable tick = new Runnable() {
        @Override public void run() {
            if (mp == null || !playing) return;
            try {
                double pos = mp.getCurrentPosition() / 1000.0;
                double end = cv.end() * dur;
                if (pos >= end) { stopPreview(); return; }
                cv.setPlay((float) (pos / dur));
            } catch (Exception ignored) { }
            h.postDelayed(this, 40);
        }
    };

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        Prefs.init(this);
        I18n.init(this);
        Theme.init(this);
        Theme.styleWindow(this);
        String p = getIntent().getStringExtra("path");
        if (p == null) { finish(); return; }
        file = new File(p);
        if (!AudioCut.supports(file)) { Utils.toast(this, "Kesme MP3, WAV, M4A ve FLAC için"); finish(); return; }
        try { dur = readDuration(); } catch (Exception e) { Utils.toast(this, "Dosya okunamadı"); finish(); return; }
        try { Player.get(this).pause(); } catch (Exception ignored) { }
        buildUi();
        Wave.analyze(file, r -> { if (r != null && r.peaks != null && cv != null) cv.setPeaks(r.peaks); });
    }

    private double readDuration() throws Exception {
        String n = file.getName().toLowerCase(Locale.ROOT);
        if (n.endsWith(".mp3")) return AudioCut.scanMp3(file).duration;
        if (n.endsWith(".wav")) return AudioCut.wavDuration(file);
        MediaMetadataRetriever r = new MediaMetadataRetriever();
        try {
            r.setDataSource(file.getAbsolutePath());
            return Long.parseLong(r.extractMetadata(9)) / 1000.0;
        } finally { r.release(); }
    }

    private static String fmt(double s) {
        if (s < 0) s = 0;
        int m = (int) (s / 60);
        double sec = s - m * 60;
        return String.format(Locale.US, "%d:%04.1f", m, sec);
    }

    private TextView pill(String s, boolean primary) {
        TextView t = Theme.text(this, s, 14, primary ? Color.WHITE : Theme.TEXT2, true);
        t.setGravity(Gravity.CENTER);
        t.setPadding(Theme.dp(14), Theme.dp(10), Theme.dp(14), Theme.dp(10));
        t.setBackground(primary ? Theme.ripple(Theme.accentGradient(18), 18) : Theme.rippleRound(Theme.SURFACE2, 18));
        return t;
    }

    private void buildUi() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackground(Theme.pageBg(this));
        LinearLayout bar = new LinearLayout(this);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(Theme.dp(6), Theme.dp(8), Theme.dp(16), Theme.dp(8));
        android.widget.FrameLayout back = new android.widget.FrameLayout(this);
        back.setBackground(Theme.rippleCircle(0));
        back.addView(new IconView(this, IconView.BACK, Theme.TEXT), new android.widget.FrameLayout.LayoutParams(Theme.dp(24), Theme.dp(24), Gravity.CENTER));
        back.setOnClickListener(v -> finish());
        bar.addView(back, new LinearLayout.LayoutParams(Theme.dp(48), Theme.dp(48)));
        LinearLayout tc = new LinearLayout(this);
        tc.setOrientation(LinearLayout.VERTICAL);
        tc.addView(Theme.text(this, "Ses kes", 18, Theme.TEXT, true));
        TextView sub = Theme.text(this, file.getName(), 12, Theme.TEXT3, false);
        sub.setSingleLine(true);
        sub.setEllipsize(android.text.TextUtils.TruncateAt.MIDDLE);
        tc.addView(sub);
        bar.addView(tc, new LinearLayout.LayoutParams(0, -2, 1f));
        root.addView(bar, new LinearLayout.LayoutParams(-1, -2));

        ScrollView sv = new ScrollView(this);
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setPadding(Theme.dp(14), Theme.dp(4), Theme.dp(14), Theme.dp(24));
        sv.addView(c);
        root.addView(sv, new LinearLayout.LayoutParams(-1, 0, 1f));

        cv = new CutView(this);
        c.addView(cv, new LinearLayout.LayoutParams(-1, Theme.dp(170)));
        float s0 = 0f, e0 = (float) Math.min(1.0, 30.0 / dur);
        cv.setRange(s0, dur <= 30 ? 1f : e0);
        cv.listener(new CutView.Listener() {
            @Override public void onRange(float s, float e, boolean user) { if (playing) stopPreview(); refresh(); }
            @Override public void onSeek(float pos) { startPreview(pos * dur, cv.end() * dur); }
        });

        LinearLayout times = new LinearLayout(this);
        times.setPadding(0, Theme.dp(12), 0, 0);
        tStart = Theme.text(this, "", 15, Theme.TEXT, true);
        tLen = Theme.text(this, "", 14, Theme.ACCENT, true);
        tLen.setGravity(Gravity.CENTER);
        tEnd = Theme.text(this, "", 15, Theme.TEXT, true);
        tEnd.setGravity(Gravity.END);
        times.addView(tStart, new LinearLayout.LayoutParams(0, -2, 1f));
        times.addView(tLen, new LinearLayout.LayoutParams(0, -2, 1f));
        times.addView(tEnd, new LinearLayout.LayoutParams(0, -2, 1f));
        c.addView(times, new LinearLayout.LayoutParams(-1, -2));

        // ince ayar
        c.addView(fineRow("Başlangıç", true), rowLp());
        c.addView(fineRow("Bitiş", false), rowLp());

        // hızlı uzunluklar
        LinearLayout pre = new LinearLayout(this);
        pre.setPadding(0, Theme.dp(12), 0, 0);
        for (int sec : new int[]{15, 30, 60, 90}) {
            TextView t = pill(sec + " sn", false);
            t.setOnClickListener(v -> {
                float s = cv.start(), e = (float) Math.min(1.0, s + sec / dur);
                if (e >= 1f) s = (float) Math.max(0, 1.0 - sec / dur);
                cv.setRange(s, (float) Math.min(1.0, s + sec / dur));
                if (playing) stopPreview();
                refresh();
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1f);
            lp.rightMargin = Theme.dp(6);
            pre.addView(t, lp);
        }
        c.addView(pre, new LinearLayout.LayoutParams(-1, -2));

        playBtn = pill("▶  Seçimi dinle", false);
        playBtn.setOnClickListener(v -> { if (playing) stopPreview(); else startPreview(cv.start() * dur, cv.end() * dur); });
        LinearLayout.LayoutParams pb = new LinearLayout.LayoutParams(-1, -2);
        pb.topMargin = Theme.dp(14);
        c.addView(playBtn, pb);

        // otomatik adlandır anahtarı
        c.addView(autoNameRow(), rowLp());

        cutBtn = pill("✂  Kes", true);
        cutBtn.setOnClickListener(v -> doCut());
        LinearLayout.LayoutParams cb = new LinearLayout.LayoutParams(-1, -2);
        cb.topMargin = Theme.dp(16);
        c.addView(cutBtn, cb);
        quickBtn = pill("↗  Kırp ve hemen paylaş", false);
        quickBtn.setOnClickListener(v -> quickShare());
        LinearLayout.LayoutParams qb = new LinearLayout.LayoutParams(-1, -2);
        qb.topMargin = Theme.dp(10);
        c.addView(quickBtn, qb);
        TextView note = Theme.text(this, AudioCut.isFlac(file)
                ? "FLAC kesit MP3 (320 kbps) olarak kaydedilir. Özgün FLAC değişmez, kesit yanına yeni dosya olarak eklenir."
                : "Kayıpsız kesilir: yeniden kodlanmaz, ses kalitesi düşmez. Özgün dosya değişmez, kesit yanına yeni dosya olarak kaydedilir.", 12, Theme.TEXT3, false);
        LinearLayout.LayoutParams nl = new LinearLayout.LayoutParams(-1, -2);
        nl.topMargin = Theme.dp(10);
        c.addView(note, nl);
        setContentView(root);
        refresh();
    }

    private LinearLayout.LayoutParams rowLp() {
        LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(-1, -2);
        l.topMargin = Theme.dp(10);
        return l;
    }

    private View fineRow(String label, boolean isStart) {
        LinearLayout r = new LinearLayout(this);
        r.setGravity(Gravity.CENTER_VERTICAL);
        TextView t = Theme.text(this, label, 14, Theme.TEXT2, true);
        r.addView(t, new LinearLayout.LayoutParams(0, -2, 1f));
        double[] steps = {-1, -0.1, 0.1, 1};
        String[] names = {"−1 sn", "−0.1", "+0.1", "+1 sn"};
        for (int i = 0; i < 4; i++) {
            final double d = steps[i];
            TextView b = pill(names[i], false);
            b.setPadding(Theme.dp(10), Theme.dp(8), Theme.dp(10), Theme.dp(8));
            b.setTextSize(13);
            b.setOnClickListener(v -> nudge(isStart, d));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
            lp.leftMargin = Theme.dp(6);
            r.addView(b, lp);
        }
        TextView now = pill("Şimdi", false);
        now.setPadding(Theme.dp(10), Theme.dp(8), Theme.dp(10), Theme.dp(8));
        now.setTextSize(13);
        now.setTextColor(Theme.ACCENT);
        now.setOnClickListener(v -> {
            if (mp == null) { Utils.toast(this, "Önce dinle, sonra dokun"); return; }
            float pos = (float) (mp.getCurrentPosition() / 1000.0 / dur);
            if (isStart) cv.setRange(Math.min(pos, cv.end() - 0.002f), cv.end()); else cv.setRange(cv.start(), Math.max(pos, cv.start() + 0.002f));
            refresh();
        });
        LinearLayout.LayoutParams nl = new LinearLayout.LayoutParams(-2, -2);
        nl.leftMargin = Theme.dp(6);
        r.addView(now, nl);
        return r;
    }

    private void nudge(boolean isStart, double sec) {
        float d = (float) (sec / dur);
        if (isStart) cv.setRange(Math.max(0, Math.min(cv.end() - 0.002f, cv.start() + d)), cv.end());
        else cv.setRange(cv.start(), Math.max(cv.start() + 0.002f, Math.min(1f, cv.end() + d)));
        if (playing) stopPreview();
        refresh();
    }

    private View autoNameRow() {
        LinearLayout r = new LinearLayout(this);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setBackground(Theme.rounded(Theme.SURFACE, 18));
        r.setPadding(Theme.dp(16), Theme.dp(12), Theme.dp(16), Theme.dp(12));
        LinearLayout tx = new LinearLayout(this);
        tx.setOrientation(LinearLayout.VERTICAL);
        tx.addView(Theme.text(this, "Otomatik adlandır", 15, Theme.TEXT, false));
        tx.addView(Theme.text(this, "Açıkken kesit hemen “Ad (kesit 0:30-1:00)” diye kaydedilir; kapalıyken kesmeden önce adı sorar.", 12, Theme.TEXT3, false));
        r.addView(tx, new LinearLayout.LayoutParams(0, -2, 1f));
        android.widget.FrameLayout track = new android.widget.FrameLayout(this);
        View knob = new View(this);
        track.addView(knob, new android.widget.FrameLayout.LayoutParams(Theme.dp(22), Theme.dp(22), Gravity.CENTER_VERTICAL | Gravity.START));
        r.addView(track, new LinearLayout.LayoutParams(Theme.dp(52), Theme.dp(30)));
        Runnable paint = () -> {
            boolean on = Prefs.flag("cut_autoname", false);
            track.setBackground(Theme.rounded(on ? 0xFF62D2CF : Theme.SURFACE3, 15));
            android.graphics.drawable.GradientDrawable kd = Theme.rounded(Color.WHITE, 11);
            if (!on) kd.setStroke(Theme.dp(1.5f), Theme.TEXT3);
            knob.setBackground(kd);
            knob.animate().translationX(on ? Theme.dp(27) : Theme.dp(4)).setDuration(Anim.dur(150)).start();
        };
        paint.run();
        track.setOnClickListener(v -> { Prefs.putFlag("cut_autoname", !Prefs.flag("cut_autoname", false)); paint.run(); });
        r.setOnClickListener(v -> track.performClick());
        return r;
    }

    private void refresh() {
        double s = cv.start() * dur, e = cv.end() * dur;
        tStart.setText(fmt(s));
        tEnd.setText(fmt(e));
        tLen.setText("Süre " + fmt(e - s));
    }

    // ------------------------------------------------------------ dinleme
    private void startPreview(double from, double to) {
        try {
            stopPreview();
            if (mp == null) {
                mp = new MediaPlayer();
                mp.setDataSource(file.getAbsolutePath());
                mp.prepare();
            }
            mp.seekTo((int) (from * 1000));
            mp.start();
            playing = true;
            playBtn.setText("■  Durdur");
            h.post(tick);
        } catch (Exception e) {
            Utils.toast(this, "Çalınamadı");
        }
    }

    private void stopPreview() {
        playing = false;
        if (mp != null) { try { mp.pause(); } catch (Exception ignored) { } }
        if (cv != null) cv.setPlay(-1f);
        if (playBtn != null) playBtn.setText("▶  Seçimi dinle");
    }

    @Override protected void onPause() { stopPreview(); super.onPause(); }
    @Override protected void onDestroy() { stopPreview(); if (mp != null) { try { mp.release(); } catch (Exception ignored) { } mp = null; } super.onDestroy(); }

    // ------------------------------------------------------------ kesme
    private String autoName() {
        String n = file.getName();
        int d = n.lastIndexOf('.');
        String base = d > 0 ? n.substring(0, d) : n;
        String a = fmt(cv.start() * dur).replaceAll("\\.\\d$", ""), b = fmt(cv.end() * dur).replaceAll("\\.\\d$", "");
        return base + " (kesit " + a + "-" + b + ")";
    }

    private void doCut() {
        if (cv.end() * dur - cv.start() * dur < 0.3) { Utils.toast(this, "Seçim çok kısa"); return; }
        if (Prefs.flag("cut_autoname", false)) runCut(autoName());
        else Sheet.input(this, "Kesitin adı", "Dosya adı", autoName(), "Kes", v -> runCut(v.trim().isEmpty() ? autoName() : v.trim()));
    }

    /** Kesiti geçici klasöre kesip doğrudan paylaşır; müzik klasörüne dosya eklemez. */
    private void quickShare() {
        if (cv.end() * dur - cv.start() * dur < 0.3) { Utils.toast(this, "Seçim çok kısa"); return; }
        quickBtn.setEnabled(false);
        quickBtn.setText("Hazırlanıyor…");
        final double s = cv.start() * dur, e = cv.end() * dur;
        new Thread(() -> {
            File out = null;
            String err = null;
            try {
                File dir = new File(getCacheDir(), "paylas");
                dir.mkdirs();
                File[] old = dir.listFiles();
                if (old != null) for (File o : old) if (System.currentTimeMillis() - o.lastModified() > 86400000L) o.delete();
                out = Utils.uniqueFile(dir, autoName().replaceAll("[\\\\/:*?\"<>|]", "_") + AudioCut.ext(file));
                AudioCut.cut(file, out, s, e);
            } catch (Exception ex) {
                err = ex.getMessage() == null ? ex.toString() : ex.getMessage();
                if (out != null) out.delete();
            }
            final File fo = out;
            final String fe = err;
            h.post(() -> {
                quickBtn.setEnabled(true);
                quickBtn.setText("↗  Kırp ve hemen paylaş");
                if (fe != null) { Utils.toast(this, "Kesilemedi: " + fe); return; }
                share(fo);
            });
        }).start();
    }

    private void runCut(String name) {
        cutBtn.setEnabled(false);
        cutBtn.setText("Kesiliyor…");
        final double s = cv.start() * dur, e = cv.end() * dur;
        final String clean = name.replaceAll("[\\\\/:*?\"<>|]", "_");
        new Thread(() -> {
            File out = null;
            String err = null;
            try {
                out = Utils.uniqueFile(file.getParentFile(), clean + AudioCut.ext(file));
                AudioCut.cut(file, out, s, e);
            } catch (Exception ex) {
                err = ex.getMessage() == null ? ex.toString() : ex.getMessage();
                if (out != null) out.delete();
            }
            final File fo = out;
            final String fe = err;
            h.post(() -> {
                cutBtn.setEnabled(true);
                cutBtn.setText("✂  Kes");
                if (fe != null) { Utils.toast(this, "Kesilemedi: " + fe); return; }
                android.media.MediaScannerConnection.scanFile(this, new String[]{fo.getAbsolutePath()}, null, null);
                FolderStats.invalidate();
                done(fo);
            });
        }).start();
    }

    private void done(File out) {
        final File[] cur = {out};
        Sheet s = new Sheet(this).title("Kesit hazır");
        s.message(out.getName() + "\n" + Utils.size(out.length()));
        s.button("Paylaş", true, () -> share(cur[0]));
        s.button("Adını değiştir", false, () -> Sheet.input(this, "Yeni ad", "Dosya adı", stripExt(cur[0]), "Kaydet", v -> {
            String nn = v.trim().replaceAll("[\\\\/:*?\"<>|]", "_");
            if (nn.isEmpty()) return;
            File dst = Utils.uniqueFileFor(cur[0], cur[0].getParentFile(), nn + AudioCut.ext(cur[0]));
            if (Utils.renameFile(cur[0], dst)) {
                cur[0] = dst;
                android.media.MediaScannerConnection.scanFile(this, new String[]{dst.getAbsolutePath()}, null, null);
                share(dst);
            } else Utils.toast(this, "Yeniden adlandırılamadı");
        }));
        s.button("Tamam", false, null);
        s.show();
    }

    private static String stripExt(File f) {
        String n = f.getName();
        int d = n.lastIndexOf('.');
        return d > 0 ? n.substring(0, d) : n;
    }

    private void share(File f) {
        Intent i = new Intent(Intent.ACTION_SEND);
        i.setType("audio/*");
        i.putExtra(Intent.EXTRA_STREAM, ShareProvider.uriFor(f));
        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        try { startActivity(Intent.createChooser(i, "Paylaş")); } catch (Exception e) { Utils.toast(this, "Paylaşılamadı"); }
    }
}
