package com.muzikyoneticisi;

import android.media.audiofx.BassBoost;
import android.media.audiofx.Equalizer;
import android.media.audiofx.LoudnessEnhancer;
import android.media.audiofx.Virtualizer;

/** Ekolayzır motoru: bant EQ + bas güçlendirme + sanal surround + ses yükseltme. Ayarlar kalıcıdır. */
public final class Eq {
    private Eq() {}

    public static final String[] NAMES = {"Düz", "Bas artır", "Bas azalt", "Tiz artır", "V şekli", "Vokal", "Rock", "Pop",
            "Caz", "Elektronik", "Dans", "Klasik", "Akustik", "Netlik"};
    private static final float[] FREQ = {31, 62, 125, 250, 500, 1000, 2000, 4000, 8000, 16000};
    private static final float[][] PRE = {
            {0, 0, 0, 0, 0, 0, 0, 0, 0, 0},
            {6, 5.5f, 4.5f, 3, 1, 0, 0, 0, 0, 0},
            {-5, -4, -2.5f, -1, 0, 0, 0, 0, 0, 0},
            {0, 0, 0, 0, 0, 1, 2.5f, 4, 5, 5.5f},
            {5, 4.5f, 3, 1, -1, -1, 0, 2.5f, 4, 5},
            {-2, -2, -1, 0, 2, 4, 4, 2, 0, -1},
            {5, 4, 2.5f, 0.5f, -1, -0.5f, 2, 3.5f, 4.5f, 5},
            {-1.5f, -1, 0.5f, 2.5f, 4, 4, 2.5f, 0, -1, -1.5f},
            {3, 2.5f, 1.5f, 2, -1.5f, -1.5f, 0, 1.5f, 2.5f, 3.5f},
            {5, 4.5f, 1, 0, -2, 2, 0.5f, 1.5f, 4.5f, 5},
            {6, 5, 3, 0, 0, 1.5f, 3.5f, 1.5f, 0, 0},
            {3, 2.5f, 2, 1.5f, -1, -1, 0, 2, 2.5f, 3},
            {3.5f, 3, 2, 0.5f, 1.5f, 1.5f, 2.5f, 3, 3, 2},
            {2, 1.5f, 0.5f, 0, -0.5f, 0, 1, 2, 3, 3.5f},
    };

    private static Equalizer eq;
    private static BassBoost bass;
    private static Virtualizer virt;
    private static LoudnessEnhancer loud;
    private static int session = -1;

    // ---- ayarlar
    public static boolean on() { return Prefs.flag("eq_on", false); }
    public static void setOn(boolean v) { Prefs.putFlag("eq_on", v); apply(); }
    public static int bass() { return clampi(parse("eq_bass", 0), 0, 1000); }
    public static int virt() { return clampi(parse("eq_virt", 0), 0, 1000); }
    public static int loud() { return clampi(parse("eq_loud", 0), 0, 2000); }
    public static void setBass(int v) { Prefs.put("eq_bass", "" + v); apply(); }
    public static void setVirt(int v) { Prefs.put("eq_virt", "" + v); apply(); }
    public static void setLoud(int v) { Prefs.put("eq_loud", "" + v); apply(); }
    public static String preset() { return Prefs.get("eq_preset", "Düz"); }

    private static int parse(String k, int d) {
        try { return Integer.parseInt(Prefs.get(k, "" + d)); } catch (Exception e) { return d; }
    }

    private static int clampi(int v, int lo, int hi) { return Math.max(lo, Math.min(hi, v)); }

    /** Kayıtlı bant seviyeleri (milibel); bant sayısı uyuşmazsa düz. */
    public static short[] levels(int bands) {
        short[] r = new short[bands];
        String s = Prefs.get("eq_levels", "");
        if (s.isEmpty()) return r;
        String[] p = s.split(",");
        if (p.length != bands) return r;
        try { for (int i = 0; i < bands; i++) r[i] = Short.parseShort(p[i].trim()); } catch (Exception e) { return new short[bands]; }
        return r;
    }

    public static void saveLevels(short[] l, String presetName) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < l.length; i++) { if (i > 0) sb.append(','); sb.append(l[i]); }
        Prefs.put("eq_levels", sb.toString());
        Prefs.put("eq_preset", presetName);
        apply();
    }

    /** Hazır ayarı cihazın bant frekanslarına uyarlar. */
    public static short[] presetLevels(int idx) {
        int n = bandCount();
        short[] out = new short[n];
        if (n == 0) return out;
        short min = minLevel(), max = maxLevel();
        for (int b = 0; b < n; b++) {
            float hz = centerHz(b);
            float db = interp(PRE[idx], hz);
            out[b] = (short) Math.max(min, Math.min(max, Math.round(db * 100)));
        }
        return out;
    }

    private static float interp(float[] g, float hz) {
        if (hz <= FREQ[0]) return g[0];
        for (int i = 1; i < FREQ.length; i++) {
            if (hz <= FREQ[i]) {
                float t = (float) ((Math.log(hz) - Math.log(FREQ[i - 1])) / (Math.log(FREQ[i]) - Math.log(FREQ[i - 1])));
                return g[i - 1] + (g[i] - g[i - 1]) * t;
            }
        }
        return g[g.length - 1];
    }

    // ---- cihaz bilgisi (efekt yoksa varsayılan)
    public static int bandCount() { ensure(); return eq != null ? eq.getNumberOfBands() : 0; }
    public static short minLevel() { ensure(); return eq != null ? eq.getBandLevelRange()[0] : -1500; }
    public static short maxLevel() { ensure(); return eq != null ? eq.getBandLevelRange()[1] : 1500; }
    public static float centerHz(int b) { ensure(); return eq != null ? eq.getCenterFreq((short) b) / 1000f : 1000f; }
    public static boolean supported() { ensure(); return eq != null; }

    private static void ensure() {
        if (eq == null && session < 0) {
            // oturum yokken geçici 0 oturumu ile bilgi almayı dene (bazı cihazlarda çalışır)
            try { Equalizer t = new Equalizer(0, 0); eq = t; } catch (Throwable ignored) { }
        }
    }

    // ---- oturuma bağla
    public static void attach(int sessionId) {
        detach();
        session = sessionId;
        try { eq = new Equalizer(0, sessionId); } catch (Throwable e) { eq = null; }
        try { bass = new BassBoost(0, sessionId); } catch (Throwable e) { bass = null; }
        try { virt = new Virtualizer(0, sessionId); } catch (Throwable e) { virt = null; }
        try { loud = new LoudnessEnhancer(sessionId); } catch (Throwable e) { loud = null; }
        apply();
    }

    public static void detach() {
        try { if (eq != null) eq.release(); } catch (Throwable ignored) { }
        try { if (bass != null) bass.release(); } catch (Throwable ignored) { }
        try { if (virt != null) virt.release(); } catch (Throwable ignored) { }
        try { if (loud != null) loud.release(); } catch (Throwable ignored) { }
        eq = null; bass = null; virt = null; loud = null;
        session = -1;
    }

    public static void apply() {
        boolean on = on();
        try {
            if (eq != null) {
                short[] l = levels(eq.getNumberOfBands());
                for (short b = 0; b < l.length; b++) eq.setBandLevel(b, on ? l[b] : 0);
                eq.setEnabled(on);
            }
        } catch (Throwable ignored) { }
        try {
            if (bass != null && bass.getStrengthSupported()) { bass.setStrength((short) (on ? bass() : 0)); bass.setEnabled(on && bass() > 0); }
        } catch (Throwable ignored) { }
        try {
            if (virt != null && virt.getStrengthSupported()) { virt.setStrength((short) (on ? virt() : 0)); virt.setEnabled(on && virt() > 0); }
        } catch (Throwable ignored) { }
        try {
            if (loud != null) { loud.setTargetGain(on ? loud() : 0); loud.setEnabled(on && loud() > 0); }
        } catch (Throwable ignored) { }
    }
}
