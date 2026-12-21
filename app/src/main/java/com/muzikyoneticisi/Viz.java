package com.muzikyoneticisi;

import android.Manifest;
import android.content.Context;
import android.content.pm.PackageManager;
import android.media.audiofx.Visualizer;

/** Canlı ses analizi (FFT + dalga). İzin yoksa canlı gibi görünen yedek hareket üretir. */
public final class Viz {
    private Viz() {}

    public static final int N = 40;
    public static final String[] NAMES = {"Kapalı", "Neon Çubuk", "Ayna Dalga", "Parçacık", "Radar", "Gökkuşağı Halka", "Kalp Atışı", "Işık Tüneli"};

    public static final float[] raw = new float[N];
    public static final float[] wave = new float[128];
    public static volatile boolean live;

    private static Visualizer v;
    private static int session = -1;

    public static int style() {
        try { return Math.max(0, Math.min(NAMES.length - 1, Integer.parseInt(Prefs.get("viz2", "1")))); } catch (Exception e) { return 0; }
    }

    public static void setStyle(int s) { Prefs.put("viz2", "" + s); }

    public static boolean hasPermission(Context c) {
        return c.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED;
    }

    public static void attach(Context c, int s) {
        detach();
        session = s;
        if (style() == 0 || !hasPermission(c)) return;
        try {
            v = new Visualizer(s);
            v.setCaptureSize(Visualizer.getCaptureSizeRange()[1]);
            v.setDataCaptureListener(new Visualizer.OnDataCaptureListener() {
                @Override public void onWaveFormDataCapture(Visualizer vz, byte[] w, int rate) {
                    int step = Math.max(1, w.length / wave.length);
                    for (int i = 0; i < wave.length && i * step < w.length; i++) wave[i] = ((w[i * step] & 0xFF) - 128) / 128f;
                }
                @Override public void onFftDataCapture(Visualizer vz, byte[] f, int rate) { fft(f); }
            }, Visualizer.getMaxCaptureRate() / 2, true, true);
            v.setEnabled(true);
            live = true;
        } catch (Throwable e) {
            v = null;
            live = false;
        }
    }

    /** Stil açılınca / izin verilince mevcut oturuma bağlanır. */
    public static void retry(Context c) {
        if (session >= 0 && v == null) attach(c, session);
    }

    public static void detach() {
        try { if (v != null) { v.setEnabled(false); v.release(); } } catch (Throwable ignored) { }
        v = null;
        live = false;
        java.util.Arrays.fill(raw, 0f);
    }

    private static void fft(byte[] f) {
        int bins = f.length / 2;
        double lo = 1, hi = bins * 0.72;
        for (int b = 0; b < N; b++) {
            int a = (int) Math.round(lo * Math.pow(hi / lo, b / (double) N));
            int z = Math.max(a + 1, (int) Math.round(lo * Math.pow(hi / lo, (b + 1) / (double) N)));
            double m = 0;
            int cnt = 0;
            for (int k = a; k < z && 2 * k + 1 < f.length; k++) {
                m = Math.max(m, Math.hypot(f[2 * k], f[2 * k + 1]));
                cnt++;
            }
            double db = 20 * Math.log10(m + 1) / 44.0;
            db *= 0.85 + 0.55 * b / N;   // tizleri hafifçe yükselt
            raw[b] = (float) Math.max(0, Math.min(1, db));
        }
    }

    /** İzin / destek yoksa hareketli yedek veri. */
    public static void fake(long t, boolean playing) {
        float s = t / 1000f;
        float beat = (float) Math.pow(Math.max(0, Math.sin(s * 8.3)), 6);
        for (int i = 0; i < N; i++) {
            float base = 0.35f + 0.25f * (float) Math.sin(s * 2.1 + i * 0.55) + 0.15f * (float) Math.sin(s * 3.7 - i * 0.9);
            float low = i < 8 ? beat * 0.5f : 0f;
            raw[i] = playing ? Math.max(0, Math.min(1, base * (1.15f - i / (float) N * 0.5f) + low)) : 0f;
        }
        for (int i = 0; i < wave.length; i++) wave[i] = playing ? (float) (0.45 * Math.sin(s * 9 + i * 0.22) * (0.5 + 0.5 * Math.sin(s * 1.7 + i * 0.05))) : 0f;
    }
}
