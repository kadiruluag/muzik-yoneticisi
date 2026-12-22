package com.muzikyoneticisi;

import android.view.Choreographer;
import android.view.View;

import java.io.File;
import java.util.Collections;
import java.util.Set;
import java.util.WeakHashMap;

/** Bas vurdukça arka plan fotoğrafını ve uygulamadaki simgeleri titretir. */
public final class BassFx {
    private BassFx() {}

    public static float dx, dy, sc = 1f, k;
    public static boolean enabled;

    private static final Set<View> icons = Collections.newSetFromMap(new WeakHashMap<>());
    private static View host;
    private static boolean running;
    private static float env;
    private static long last;
    private static String path = "";
    private static final float[] tmp = new float[Viz.N];
    private static final java.util.Random rnd = new java.util.Random();

    public static void register(View v) { icons.add(v); }
    public static void unregister(View v) { icons.remove(v); v.setTranslationX(0); v.setTranslationY(0); v.setScaleX(1f); v.setScaleY(1f); }

    /** Ayara göre döngüyü başlatır / durdurur. root: arka planı çizilen ana görünüm. */
    public static void sync(View root) {
        host = root;
        enabled = Prefs.flag("bass_fx", false);
        if (enabled && !running) { running = true; last = 0; Choreographer.getInstance().postFrameCallback(frame); }
        if (!enabled) { running = false; reset(); }
    }

    public static void stop() { running = false; reset(); }

    private static void reset() {
        dx = 0; dy = 0; sc = 1f; k = 0; env = 0;
        for (View v : icons) { v.setTranslationX(0); v.setTranslationY(0); v.setScaleX(1f); v.setScaleY(1f); }
        if (host != null) host.invalidate();
    }

    private static float amount() {
        try { return Integer.parseInt(Prefs.get("bass_fx_amt", "100")) / 100f; } catch (Exception e) { return 1f; }
    }

    private static final Choreographer.FrameCallback frame = new Choreographer.FrameCallback() {
        @Override public void doFrame(long t) {
            if (!running) return;
            Choreographer.getInstance().postFrameCallback(this);
            long now = t / 1_000_000L;
            float dt = last == 0 ? 0.016f : Math.min(0.05f, (now - last) / 1000f);
            last = now;
            update(dt);
        }
    };

    private static void update(float dt) {
        Player pl = Player.get(host.getContext());
        boolean have = false;
        if (pl.isPlaying() && pl.current() != null) {
            File f = pl.current();
            Wave.Result r = Wave.cached(f);
            if (r != null && r.spec != null) { r.at(pl.vizPos() + 35, tmp); have = true; }
            else {
                if (!f.getAbsolutePath().equals(path)) { path = f.getAbsolutePath(); Wave.analyze(f, x -> { }); }
                if (Viz.live) { System.arraycopy(Viz.raw, 0, tmp, 0, Viz.N); have = true; }
            }
        }
        float bass = have ? (tmp[0] + tmp[1] + tmp[2] + tmp[3] + tmp[4]) / 5f : 0f;
        float target = Math.max(0f, Math.min(1f, (bass - 0.30f) * 2.2f));
        env += (target - env) * (1f - (float) Math.exp(-dt * (target > env ? 60f : 8f)));
        k = env;
        float a = amount();
        float s = Theme.dp(1);
        float kk = k * k;
        dx = (rnd.nextFloat() - 0.5f) * 2f * s * 12f * kk * a;
        dy = (rnd.nextFloat() - 0.5f) * 2f * s * 12f * kk * a;
        sc = 1.07f + 0.04f * k * a;
        float ix = (rnd.nextFloat() - 0.5f) * 2f * s * 3f * kk * a, iy = (rnd.nextFloat() - 0.5f) * 2f * s * 3f * kk * a, is = 1f + 0.14f * kk * a;
        for (View v : icons) { v.setTranslationX(ix); v.setTranslationY(iy); v.setScaleX(is); v.setScaleY(is); }
        if (host != null) host.invalidate();
    }
}
