package com.muzikyoneticisi;

import java.io.File;
import java.util.Arrays;

/**
 * Albüm kapağı için bas motoru. Şarkının tamamı önceden analiz edildiği için
 * (Wave) vuruşlar geleceğe bakılarak, şarkının kendi dinamiğine göre bulunur:
 * her şarkıda aynı hassasiyet, sessiz ya da gürültülü olması fark etmez.
 *
 * kick: vuruş anında 1'e fırlayıp hızla sönen darbe (davul/bas vuruşu)
 * body: sürekli bas gövdesi, 0..1 (şarkının kendi bas aralığına göre)
 * id:   en son vuruşun kare numarası (her vuruşta eğim yönü değişsin diye)
 */
final class BassEngine {
    private BassEngine() {}

    static final class Out { float kick, body; int id; }

    private static final class Track {
        File file;
        Wave.Result res;
        float[] body;     // kare başına 0..1
        float[] imp;      // kare başına vuruş şiddeti (tepe noktalarında), 0 = vuruş yok
    }

    private static Track tr;

    private static Track build(File f, Wave.Result r) {
        final int n = r.frames, nb = Viz.N;
        final float[] bass = new float[n];
        for (int i = 0; i < n; i++) {
            int o = i * nb;
            // vuruş (kick) ve bas bölgesi: en alt beş bant, en alttakilere ağırlık
            float v = (g(r, o) * 1.0f + g(r, o + 1) * 1.2f + g(r, o + 2) * 1.0f + g(r, o + 3) * 0.7f + g(r, o + 4) * 0.4f) / 4.3f;
            bass[i] = v;
        }
        // ani yükselişler (pozitif akı), iki kareye bakarak
        float[] d = new float[n];
        for (int i = 2; i < n; i++) d[i] = Math.max(0f, bass[i] - bass[i - 1]) + 0.6f * Math.max(0f, bass[i] - bass[i - 2]);
        // şarkıya göre ölçek: yükselişlerin %92'lik değeri 1 sayılır
        float[] sorted = d.clone();
        Arrays.sort(sorted);
        float scale = Math.max(0.02f, sorted[Math.min(n - 1, (int) (n * 0.92f))]);
        // yerel ortalama (±1.2 sn) ile karşılaştır: çok yoğun bölümlerde de ayırt etsin
        float[] pre = new float[n + 1];
        for (int i = 0; i < n; i++) pre[i + 1] = pre[i] + d[i];
        final int w = (int) (Wave.FPS * 1.2f);
        float[] imp = new float[n];
        for (int i = 2; i < n - 2; i++) {
            int a = Math.max(0, i - w), b = Math.min(n, i + w);
            float mean = (pre[b] - pre[a]) / Math.max(1, b - a);
            float s = d[i] / scale;
            float rel = d[i] / Math.max(scale * 0.25f, mean * 2.2f);   // yerel ortalamanın belirgin üstünde mi
            float v = Math.min(1.5f, s * 0.7f + Math.min(1.5f, rel) * 0.45f);
            if (v < 0.42f) continue;
            // yerel tepe (±3 kare)
            boolean peak = true;
            for (int k = -3; k <= 3 && peak; k++) {
                int j = i + k;
                if (j >= 0 && j < n && j != i && d[j] > d[i]) peak = false;
            }
            if (peak) imp[i] = v;
        }
        // gövde: bas seviyesini şarkının kendi %15 - %97 aralığına oturt
        float[] bs = bass.clone();
        Arrays.sort(bs);
        float lo = bs[(int) (n * 0.15f)], hi = Math.max(lo + 0.05f, bs[Math.min(n - 1, (int) (n * 0.97f))]);
        float[] body = new float[n];
        float acc = 0f;
        for (int i = 0; i < n; i++) {
            float v = Math.max(0f, Math.min(1f, (bass[i] - lo) / (hi - lo)));
            acc += (v - acc) * (v > acc ? 0.5f : 0.2f);
            body[i] = acc;
        }
        Track t = new Track();
        t.file = f; t.res = r; t.body = body; t.imp = imp;
        return t;
    }

    private static float g(Wave.Result r, int idx) { return (r.spec[idx] & 0xFF) / 255f; }

    /** Konumda (ms) bas durumu. Şarkı çözümlenmediyse false döner. */
    static boolean query(File f, int posMs, Out out) {
        Wave.Result r = Wave.cached(f);
        if (r == null || r.spec == null || r.frames < 20) return false;
        Track t = tr;
        if (t == null || t.res != r) { t = build(f, r); tr = t; }
        float fr = posMs * Wave.FPS / 1000f;
        int i = Math.max(0, Math.min(t.body.length - 1, (int) fr));
        out.body = t.body[i];
        // son 14 kare (≈280 ms) içindeki vuruşlardan en güçlü sönümlenmiş olanı
        float best = 0f; int id = 0;
        for (int k = 0; k <= 14; k++) {
            int j = i - k;
            if (j < 0) break;
            float s = t.imp[j];
            if (s <= 0f) continue;
            float age = (fr - j) / Wave.FPS;                    // sn
            float v = s * (float) Math.exp(-age / 0.10f);        // ~100 ms sönüm
            if (v > best) { best = v; id = j; }
        }
        out.kick = Math.min(1.4f, best);
        out.id = id;
        return true;
    }
}
