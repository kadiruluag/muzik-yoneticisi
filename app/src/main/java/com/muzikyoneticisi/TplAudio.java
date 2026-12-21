package com.muzikyoneticisi;

import android.content.Context;
import java.io.File;

/** Çalan şarkının spektrumunu ve bas vuruşunu şablon çizicileri için hazırlar (GPU çizici kullanır). */
final class TplAudio {
    private final float[] bands = new float[Viz.N];
    private float env, avg, peak = 0.3f;
    private File lastFile;
    private final long t0 = System.nanoTime();

    void fill(Context ctx, AveeScene.Frame frame) {
        frame.t = (System.nanoTime() - t0) / 1e9f;
        Player pl = Player.get(ctx);
        boolean have = false;
        if (pl.isPlaying() && pl.current() != null) {
            File f = pl.current();
            Wave.Result r = Wave.cached(f);
            if (r != null && r.spec != null) { r.at(pl.pos(), bands); have = true; }
            else if (lastFile == null || !lastFile.equals(f)) { lastFile = f; Wave.analyze(f, x -> { }); }
        }
        if (!have) for (int i = 0; i < bands.length; i++) bands[i] *= 0.85f;
        float bass = (bands[0] + bands[1] + bands[2] + bands[3] + bands[4]) / 5f;
        float mx = 0f;
        for (float x : bands) mx = Math.max(mx, x);
        peak = Math.max(mx, peak * 0.995f);
        float gain = 0.85f / Math.max(0.25f, peak);
        avg += (bass - avg) * 0.04f;
        float target = have ? Math.max(0f, Math.min(1f, (bass - avg * 0.9f) * 4.5f * gain + (bass > 0.5f ? 0.2f : 0f))) : 0f;
        env += (target - env) * (target > env ? 0.8f : 0.2f);
        frame.beat = env;
        int n = 128;
        for (int j = 0; j < n; j++) {
            int k = j < n / 2 ? j : n - 1 - j;
            float u = k / (float) (n / 2 - 1) * (bands.length - 1);
            int i0 = (int) u, i1 = Math.min(bands.length - 1, i0 + 1);
            float fr = u - i0;
            float val = (bands[i0] * (1f - fr) + bands[i1] * fr) * gain;
            frame.spec[j] = Math.max(0f, Math.min(1f, val * val * 1.6f + val * 0.3f));
        }
    }
}
