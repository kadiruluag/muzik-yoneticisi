package com.muzikyoneticisi;

import android.content.Context;
import java.io.File;

/** Çalan şarkının spektrumunu ve bas vuruşunu şablon çizicileri için hazırlar (GPU çizici kullanır). */
final class TplAudio {
    private final float[] bands = new float[Viz.N];
    private final float[] bmax = new float[Viz.N];   // bant başına yavaş sönen tepe (duyarlılık için)
    private final float[] sm = new float[128];       // çubuk başına yumuşatılmış değer
    private float env, avg, flux, bassPeak = 0.2f, lastBass;
    private File lastFile;
    private final long t0 = System.nanoTime();

    void fill(Context ctx, AveeScene.Frame frame) {
        frame.t = (System.nanoTime() - t0) / 1e9f;
        Player pl = Player.get(ctx);
        boolean have = false;
        if (pl.isPlaying() && pl.current() != null) {
            File f = pl.current();
            Wave.Result r = Wave.cached(f);
            if (r != null && r.spec != null) { r.at(pl.vizPos() + 35, bands); have = true; }
            else if (lastFile == null || !lastFile.equals(f)) { lastFile = f; Wave.analyze(f, x -> { }); }
        }
        if (!have) for (int i = 0; i < bands.length; i++) bands[i] *= 0.85f;
        // her banttaki kendi tepesine göre normalleştir: sessiz bantlar da hareket eder
        for (int i = 0; i < bands.length; i++) bmax[i] = Math.max(bands[i], bmax[i] * 0.9965f);
        // bas: en alt bantlar, ağırlıklı
        float bass = (bands[0] * 1.2f + bands[1] * 1.2f + bands[2] + bands[3] * 0.8f + bands[4] * 0.6f) / 4.8f;
        float bnorm = bass / Math.max(0.12f, bassPeak);
        bassPeak = Math.max(bass, bassPeak * 0.998f);
        // ani artış (onset): bas bir önceki kareden ne kadar yükseldi
        float rise = Math.max(0f, bass - lastBass);
        lastBass = bass;
        flux += (rise * 9f - flux) * (rise * 9f > flux ? 0.9f : 0.3f);
        avg += (bass - avg) * 0.05f;
        float level = Math.max(0f, Math.min(1f, (bass - avg * 0.75f) / Math.max(0.1f, bassPeak - avg * 0.75f)));
        float target = have ? Math.max(0f, Math.min(1f, level * level * 0.75f + Math.min(1f, flux) * 0.6f + Math.max(0f, bnorm - 0.85f) * 0.6f)) : 0f;
        env += (target - env) * (target > env ? 0.9f : 0.16f);
        frame.beat = env;
        int n = 128;
        for (int j = 0; j < n; j++) {
            int k = j < n / 2 ? j : n - 1 - j;
            float u = k / (float) (n / 2 - 1) * (bands.length - 1);
            int i0 = (int) u, i1 = Math.min(bands.length - 1, i0 + 1);
            float fr = u - i0;
            float cur = bands[i0] * (1f - fr) + bands[i1] * fr;
            float pk = bmax[i0] * (1f - fr) + bmax[i1] * fr;
            float v = cur / Math.max(0.18f, pk);                    // 0..1, banda göre
            float abs = Math.min(1f, cur * 1.6f);                   // genel şiddet
            float val = (float) Math.pow(Math.max(0f, v), 1.35) * (0.45f + 0.55f * abs);
            val = Math.max(0f, Math.min(1f, val));
            sm[j] += (val - sm[j]) * (val > sm[j] ? 0.85f : 0.28f);  // hızlı çıkış, yumuşak iniş
            frame.spec[j] = sm[j];
        }
    }
}
