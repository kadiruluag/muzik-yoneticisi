package com.muzikyoneticisi;

import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;

/** Ek görselleştirici stilleri (8 ve sonrası). Renkler Viz.pal(t) paletinden gelir. */
public final class VizArt {
    private VizArt() {}

    public static final String[] NAMES = {
            "Ferrofluid Halka", "Ferrofluid Havuz", "Ferrofluid Küre", "Osiloskop", "Dağ Sırası", "Yıldız Geçidi", "Spiral Galaksi",
            "Matrix Yağmuru", "Ateş", "Güneş Işınları", "Lav Lambası", "Üçgen Mozaik", "LED Matris", "Ağ Çizgileri",
            "Nabız Daireleri", "Su Dalgaları", "Şimşek", "Gül", "Lissajous", "Dağlar", "Disko Işıkları", "Plak", "Kar Tanesi", "Bass Şoku"};

    private static final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private static final Path path = new Path();
    private static final RectF rf = new RectF();
    private static final java.util.Random rnd = new java.util.Random(11);

    // durum
    private static final float[][] hist = new float[14][Viz.N];
    private static long histT;
    private static final float[][] stars = new float[140][4];
    private static boolean starInit;
    private static final float[][] drops = new float[28][3];
    private static boolean dropInit;
    private static final float[][] ripples = new float[6][2];
    private static final float[] bolt = new float[24];
    private static float boltLife;
    private static final float[][] blobs = new float[8][4];
    private static boolean blobInit;
    private static float rot, spin;

    private static int pal(float t, int a) { return (Viz.pal(t) & 0x00FFFFFF) | (Math.max(0, Math.min(255, a)) << 24); }

    private static float band(float[] b, float f) {
        f = Math.max(0, Math.min(0.999f, f));
        float x = f * (Viz.N - 1);
        int i = (int) x;
        float fr = x - i;
        return b[i] * (1 - fr) + b[Math.min(Viz.N - 1, i + 1)] * fr;
    }

    public static void draw(int idx, Canvas c, int w, int h, long now, float dt, float[] b, float[] peak, float bass, float pulse) {
        p.setShader(null); p.setAlpha(255); p.setStyle(Paint.Style.FILL); p.setStrokeCap(Paint.Cap.BUTT);
        switch (idx) {
            case 0: ferroRing(c, w, h, now, b, bass, pulse, 14, 0.30f, false); break;
            case 1: ferroPool(c, w, h, now, b, bass, pulse); break;
            case 2: ferroRing(c, w, h, now, b, bass, pulse, 22, 0.24f, true); break;
            case 3: scope(c, w, h, now, b, bass); break;
            case 4: ridge(c, w, h, now, b); break;
            case 5: starfield(c, w, h, dt, b, bass, pulse); break;
            case 6: galaxy(c, w, h, now, b, bass, pulse); break;
            case 7: matrix(c, w, h, dt, b); break;
            case 8: fire(c, w, h, now, b); break;
            case 9: sun(c, w, h, now, b, bass, pulse); break;
            case 10: lava(c, w, h, dt, b, bass); break;
            case 11: mosaic(c, w, h, b); break;
            case 12: led(c, w, h, b, peak); break;
            case 13: web(c, w, h, now, b, bass); break;
            case 14: pulses(c, w, h, b, pulse); break;
            case 15: water(c, w, h, dt, b, pulse); break;
            case 16: lightning(c, w, h, dt, b, bass, pulse); break;
            case 17: rose(c, w, h, now, b, bass); break;
            case 18: lissa(c, w, h, now, b, bass); break;
            case 19: mountains(c, w, h, now, b); break;
            case 20: disco(c, w, h, now, b, bass, pulse); break;
            case 21: vinyl(c, w, h, now, b, bass); break;
            case 22: snow(c, w, h, now, b, bass, pulse); break;
            default: bassShock(c, w, h, now, dt, b, bass, pulse); break;
        }
        p.setShader(null); p.setAlpha(255); p.setStyle(Paint.Style.FILL);
    }

    // ---------------------------------------------------------------- Bass Şoku

    private static final float[] shock = new float[6];
    private static float bassEnv, shakeX, shakeY;

    /** Bas vuruşunda tüm sahne titrer; hoparlör konisi şişer, şok halkaları yayılır, renkler ayrışır. */
    private static void bassShock(Canvas c, int w, int h, long now, float dt, float[] b, float bass, float pulse) {
        float low = (b[0] + b[1] + b[2] + b[3] + b[4]) / 5f;
        bassEnv += (Math.max(low, pulse) - bassEnv) * (1f - (float) Math.exp(-dt * (low > bassEnv ? 60f : 6f)));
        float k = Math.max(0f, Math.min(1f, bassEnv));
        float s = Math.min(w, h), cx = w / 2f, cy = h / 2f;
        float amp = s * 0.035f * k * k;
        shakeX = (rnd.nextFloat() - 0.5f) * 2f * amp;
        shakeY = (rnd.nextFloat() - 0.5f) * 2f * amp;
        for (int i = 0; i < shock.length; i++) if (shock[i] > 0) { shock[i] += dt * 1.6f; if (shock[i] > 1f) shock[i] = 0; }
        if (pulse > 0.5f) for (int i = 0; i < shock.length; i++) if (shock[i] == 0) { shock[i] = 0.001f; break; }

        c.drawColor(0xFF050308);
        // vuruşta arka plan patlaması
        p.setShader(new RadialGradient(cx, cy, s * (0.5f + k * 0.5f), pal(0.2f, (int) (40 + k * 190)), 0x00000000, Shader.TileMode.CLAMP));
        c.drawRect(0, 0, w, h, p);
        p.setShader(null);

        c.save();
        c.translate(shakeX, shakeY);
        // şok halkaları
        p.setStyle(Paint.Style.STROKE);
        for (float r : shock) {
            if (r <= 0) continue;
            p.setStrokeWidth(Math.max(2f, s * 0.03f * (1f - r)));
            p.setColor(pal(0.7f, (int) (220 * (1f - r))));
            c.drawCircle(cx, cy, s * (0.2f + r * 0.6f), p);
        }
        // ışın çubukları (bas bantları, kalın)
        int n = 48;
        p.setStrokeCap(Paint.Cap.ROUND);
        for (int split = 0; split < 3; split++) {
            float off = (split - 1) * s * 0.012f * k;
            for (int i = 0; i < n; i++) {
                float a = (float) (Math.PI * 2 * i / n) + now * 0.0002f;
                float v = band(b, (i % (n / 2)) / (float) (n / 2) * 0.55f);
                float r0 = s * 0.20f * (1f + k * 0.18f), r1 = r0 + s * (0.02f + v * 0.26f);
                p.setStrokeWidth(Math.max(2f, s * 0.018f));
                p.setColor(split == 1 ? pal(i / (float) n, 255) : pal(split == 0 ? 0.0f : 1f, 90));
                c.drawLine(cx + off + (float) Math.cos(a) * r0, cy + (float) Math.sin(a) * r0, cx + off + (float) Math.cos(a) * r1, cy + (float) Math.sin(a) * r1, p);
            }
        }
        p.setStrokeCap(Paint.Cap.BUTT);
        // hoparlör
        p.setStyle(Paint.Style.FILL);
        float rr = s * 0.19f * (1f + k * 0.22f);
        p.setColor(0xFF0B0B10);
        c.drawCircle(cx, cy, rr * 1.12f, p);
        p.setShader(new RadialGradient(cx - rr * 0.25f, cy - rr * 0.3f, rr * 1.3f, new int[]{0xFF4A4F66, 0xFF15161E, 0xFF000000}, new float[]{0f, 0.6f, 1f}, Shader.TileMode.CLAMP));
        c.drawCircle(cx, cy, rr, p);
        p.setShader(null);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(Math.max(2f, s * 0.010f));
        p.setColor(pal(0.5f, 255));
        c.drawCircle(cx, cy, rr, p);
        p.setStrokeWidth(Math.max(1.5f, s * 0.005f));
        p.setColor(0x44FFFFFF);
        c.drawCircle(cx, cy, rr * 0.62f, p);
        p.setStyle(Paint.Style.FILL);
        p.setColor(pal(0.5f, 255));
        c.drawCircle(cx, cy, rr * (0.30f + k * 0.12f), p);
        p.setColor(0xFF000000);
        c.drawCircle(cx, cy, rr * 0.10f, p);
        c.restore();
        // vuruş flaşı
        if (k > 0.6f) { p.setColor(0xFFFFFFFF); p.setAlpha((int) ((k - 0.6f) * 160)); c.drawRect(0, 0, w, h, p); p.setAlpha(255); }
    }

    // ---------------------------------------------------------------- Ferrofluid

    private static void ferroRing(Canvas c, int w, int h, long now, float[] b, float bass, float pulse, int spikes, float rr, boolean ball) {
        c.drawColor(0xFF07070B);
        float s = Math.min(w, h), cx = w / 2f, cy = h / 2f;
        p.setShader(new RadialGradient(cx, cy, s * 0.7f, pal(0.1f, 70), 0x00000000, Shader.TileMode.CLAMP));
        c.drawRect(0, 0, w, h, p);
        p.setShader(null);
        float R = s * rr * (1f + pulse * 0.07f);
        float rot0 = now * 0.00015f * (ball ? -1 : 1);
        int N = 220;
        for (int layer = 0; layer < (ball ? 2 : 1); layer++) {
            path.reset();
            float RR = layer == 0 ? R : R * 0.55f;
            int sp = layer == 0 ? spikes : spikes - 6;
            for (int i = 0; i <= N; i++) {
                float a = (float) (Math.PI * 2 * i / N);
                float u = (a / (float) (Math.PI * 2) * sp + (layer == 0 ? rot0 : -rot0) * 4);
                int k = Math.floorMod(Math.round(u), sp);
                float d = u - Math.round(u);
                float amp = band(b, (k % (sp / 2 + 1)) / (float) (sp / 2 + 1) * 0.8f) * (0.6f + bass * 0.8f);
                float spike = amp * s * 0.20f * (float) Math.exp(-d * d * 22f);
                float r = RR + spike + (float) Math.sin(a * 3 + now * 0.002) * s * 0.004f;
                float x = cx + (float) Math.cos(a) * r, y = cy + (float) Math.sin(a) * r;
                if (i == 0) path.moveTo(x, y); else path.lineTo(x, y);
            }
            path.close();
            p.setStyle(Paint.Style.FILL);
            p.setShader(new RadialGradient(cx - R * 0.3f, cy - R * 0.35f, R * 1.6f, new int[]{0xFF3A3F52, 0xFF0B0C12, 0xFF000000}, new float[]{0f, 0.55f, 1f}, Shader.TileMode.CLAMP));
            c.drawPath(path, p);
            p.setShader(null);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(Math.max(2f, s * 0.006f));
            p.setColor(pal(0.15f + layer * 0.4f, 150));
            c.drawPath(path, p);
            p.setStyle(Paint.Style.FILL);
        }
        // parlak yansıma
        p.setColor(0x44FFFFFF);
        rf.set(cx - R * 0.55f, cy - R * 0.75f, cx - R * 0.05f, cy - R * 0.45f);
        c.drawOval(rf, p);
    }

    private static void ferroPool(Canvas c, int w, int h, long now, float[] b, float bass, float pulse) {
        c.drawColor(0xFF07070B);
        p.setShader(new LinearGradient(0, h, 0, 0, pal(0.2f, 90), 0x00000000, Shader.TileMode.CLAMP));
        c.drawRect(0, 0, w, h, p);
        p.setShader(null);
        float base = h * 0.80f;
        int N = 260, sp = 12;
        path.reset();
        path.moveTo(0, h);
        for (int i = 0; i <= N; i++) {
            float x = w * i / (float) N;
            float u = x / w * sp;
            int k = Math.round(u);
            float d = u - k;
            float amp = band(b, Math.abs(k - sp / 2f) / (sp / 2f) * 0.85f) * (0.6f + bass * 0.7f);
            float y = base - amp * h * 0.62f * (float) Math.exp(-d * d * 30f) - (float) Math.sin(x * 0.02f + now * 0.002) * h * 0.004f;
            path.lineTo(x, y);
        }
        path.lineTo(w, h);
        path.close();
        p.setShader(new LinearGradient(0, h * 0.2f, 0, h, new int[]{0xFF3A3F52, 0xFF0B0C12, 0xFF000000}, new float[]{0f, 0.5f, 1f}, Shader.TileMode.CLAMP));
        c.drawPath(path, p);
        p.setShader(null);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(Math.max(2f, h * 0.008f));
        p.setColor(pal(0.3f, 170));
        c.drawPath(path, p);
        p.setStyle(Paint.Style.FILL);
    }

    // ---------------------------------------------------------------- Çizgi tabanlı

    private static void scope(Canvas c, int w, int h, long now, float[] b, float bass) {
        c.drawColor(0xE6020806);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(1f);
        p.setColor(pal(0.5f, 40));
        for (int i = 1; i < 8; i++) c.drawLine(w * i / 8f, 0, w * i / 8f, h, p);
        for (int i = 1; i < 6; i++) c.drawLine(0, h * i / 6f, w, h * i / 6f, p);
        int n = 180;
        path.reset();
        for (int i = 0; i <= n; i++) {
            float f = i / (float) n, x = w * f, y = 0;
            for (int k = 0; k < 8; k++) y += band(b, k / 8f) * (float) Math.sin(f * (3 + k * 2.3f) * 6.283f + now * 0.004f * (1 + k * 0.3f));
            y = h / 2f + y * h * 0.07f * (1f + bass);
            if (i == 0) path.moveTo(x, y); else path.lineTo(x, y);
        }
        for (int g = 0; g < 3; g++) {
            p.setStrokeWidth(Math.max(2f, h * (0.05f - g * 0.02f)));
            p.setColor(pal(0.2f + g * 0.3f, g == 2 ? 255 : 55));
            c.drawPath(path, p);
        }
        p.setStyle(Paint.Style.FILL);
    }

    private static void ridge(Canvas c, int w, int h, long now, float[] b) {
        c.drawColor(0xF0050508);
        if (now - histT > 90) {
            histT = now;
            for (int r = hist.length - 1; r > 0; r--) System.arraycopy(hist[r - 1], 0, hist[r], 0, Viz.N);
            System.arraycopy(b, 0, hist[0], 0, Viz.N);
        }
        int rows = hist.length;
        for (int r = rows - 1; r >= 0; r--) {
            float y0 = h * 0.30f + (rows - r) * h * 0.050f;
            path.reset();
            path.moveTo(w * 0.1f, y0);
            for (int i = 0; i <= 60; i++) {
                float f = i / 60f, x = w * (0.1f + 0.8f * f);
                float env = (float) Math.exp(-Math.pow((f - 0.5f) * 3.2f, 2));
                path.lineTo(x, y0 - hist[r][(int) (f * (Viz.N - 1))] * h * 0.22f * env);
            }
            path.lineTo(w * 0.9f, y0);
            path.close();
            p.setStyle(Paint.Style.FILL);
            p.setColor(0xFF050508);
            c.drawPath(path, p);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(Math.max(1.5f, h * 0.006f));
            p.setColor(pal(r / (float) rows, 255 - r * 12));
            c.drawPath(path, p);
        }
        p.setStyle(Paint.Style.FILL);
    }

    private static void web(Canvas c, int w, int h, long now, float[] b, float bass) {
        c.drawColor(0xE6050510);
        float s = Math.min(w, h), cx = w / 2f, cy = h / 2f, R = s * 0.42f;
        int n = 64;
        float mul = 2f + (now % 24000) / 24000f * 8f + bass * 1.2f;
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(Math.max(1f, s * 0.004f));
        for (int i = 0; i < n; i++) {
            float a1 = (float) (Math.PI * 2 * i / n), a2 = (float) (Math.PI * 2 * ((i * mul) % n) / n);
            float r1 = R * (0.75f + band(b, i / (float) n) * 0.4f), r2 = R * (0.75f + band(b, ((i * mul) % n) / n) * 0.4f);
            p.setColor(pal(i / (float) n, 170));
            c.drawLine(cx + (float) Math.cos(a1) * r1, cy + (float) Math.sin(a1) * r1, cx + (float) Math.cos(a2) * r2, cy + (float) Math.sin(a2) * r2, p);
        }
        p.setStyle(Paint.Style.FILL);
    }

    private static void pulses(Canvas c, int w, int h, float[] b, float pulse) {
        c.drawColor(0xE6040410);
        float s = Math.min(w, h), cx = w / 2f, cy = h / 2f;
        p.setStyle(Paint.Style.STROKE);
        for (int i = 0; i < 12; i++) {
            float v = band(b, i / 12f);
            float r = s * (0.06f + i * 0.036f) * (1f + pulse * 0.05f) + v * s * 0.05f;
            p.setStrokeWidth(Math.max(2f, s * (0.006f + v * 0.03f)));
            p.setColor(pal(i / 12f, 90 + (int) (v * 165)));
            c.drawCircle(cx, cy, r, p);
        }
        p.setStyle(Paint.Style.FILL);
    }

    private static void rose(Canvas c, int w, int h, long now, float[] b, float bass) {
        c.drawColor(0xE6060410);
        float s = Math.min(w, h), cx = w / 2f, cy = h / 2f;
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(Math.max(2f, s * 0.008f));
        for (int L = 0; L < 4; L++) {
            float k = 3 + L + (float) Math.sin(now * 0.0004 + L) * 0.5f;
            path.reset();
            for (int i = 0; i <= 240; i++) {
                float a = (float) (Math.PI * 2 * i / 240) * 2;
                float r = s * (0.12f + 0.16f * band(b, L / 4f + 0.1f) + 0.22f * bass) * (0.55f + 0.45f * (float) Math.cos(k * a));
                float x = cx + (float) Math.cos(a / 2 + now * 0.0003 * (L + 1)) * r, y = cy + (float) Math.sin(a / 2 + now * 0.0003 * (L + 1)) * r;
                if (i == 0) path.moveTo(x, y); else path.lineTo(x, y);
            }
            p.setColor(pal(L / 4f, 200));
            c.drawPath(path, p);
        }
        p.setStyle(Paint.Style.FILL);
    }

    private static void lissa(Canvas c, int w, int h, long now, float[] b, float bass) {
        c.drawColor(0xE6020208);
        float s = Math.min(w, h), cx = w / 2f, cy = h / 2f;
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(Math.max(2f, s * 0.007f));
        float ph = now * 0.0008f;
        for (int L = 0; L < 3; L++) {
            path.reset();
            for (int i = 0; i <= 300; i++) {
                float t = i / 300f * 6.283f;
                float amp = s * (0.20f + bass * 0.18f + band(b, L / 3f) * 0.12f);
                float x = cx + (float) Math.sin((3 + L) * t + ph) * amp, y = cy + (float) Math.sin((2 + L) * t) * amp;
                if (i == 0) path.moveTo(x, y); else path.lineTo(x, y);
            }
            p.setColor(pal(L / 3f, 210));
            c.drawPath(path, p);
        }
        p.setStyle(Paint.Style.FILL);
    }

    private static void snow(Canvas c, int w, int h, long now, float[] b, float bass, float pulse) {
        c.drawColor(0xE6030614);
        float s = Math.min(w, h), cx = w / 2f, cy = h / 2f;
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeWidth(Math.max(2f, s * 0.008f));
        c.save();
        c.rotate(now * 0.004f, cx, cy);
        for (int arm = 0; arm < 6; arm++) {
            c.save();
            c.rotate(arm * 60f, cx, cy);
            for (int seg = 0; seg < 6; seg++) {
                float f = seg / 6f, v = band(b, f);
                float y = cy - s * (0.04f + f * 0.34f * (1f + pulse * 0.1f));
                float L = s * (0.03f + v * 0.12f);
                p.setColor(pal(f, 230));
                c.drawLine(cx, y, cx - L, y - L, p);
                c.drawLine(cx, y, cx + L, y - L, p);
            }
            p.setColor(pal(0.5f, 200));
            c.drawLine(cx, cy, cx, cy - s * (0.30f + bass * 0.14f), p);
            c.restore();
        }
        c.restore();
        p.setStyle(Paint.Style.FILL);
        p.setStrokeCap(Paint.Cap.BUTT);
    }

    // ---------------------------------------------------------------- Parçacık / alan

    private static void starfield(Canvas c, int w, int h, float dt, float[] b, float bass, float pulse) {
        c.drawColor(0xF0010108);
        if (!starInit) { for (float[] q : stars) { q[0] = rnd.nextFloat() * 2 - 1; q[1] = rnd.nextFloat() * 2 - 1; q[2] = rnd.nextFloat(); q[3] = rnd.nextFloat(); } starInit = true; }
        float cx = w / 2f, cy = h / 2f, s = Math.max(w, h);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeCap(Paint.Cap.ROUND);
        for (float[] q : stars) {
            float z0 = q[2];
            q[2] -= dt * (0.15f + bass * 1.2f + pulse * 0.6f);
            if (q[2] <= 0.02f) { q[0] = rnd.nextFloat() * 2 - 1; q[1] = rnd.nextFloat() * 2 - 1; q[2] = 1f; z0 = 1f; }
            float x1 = cx + q[0] / q[2] * s * 0.12f, y1 = cy + q[1] / q[2] * s * 0.12f;
            float x0 = cx + q[0] / z0 * s * 0.12f, y0 = cy + q[1] / z0 * s * 0.12f;
            p.setStrokeWidth(Math.max(1.5f, s * 0.004f * (1.2f - q[2])));
            p.setColor(pal(q[3], (int) (255 * Math.min(1f, (1f - q[2]) * 1.6f))));
            c.drawLine(x0, y0, x1, y1, p);
        }
        p.setStyle(Paint.Style.FILL);
        p.setStrokeCap(Paint.Cap.BUTT);
    }

    private static void galaxy(Canvas c, int w, int h, long now, float[] b, float bass, float pulse) {
        c.drawColor(0xF0030310);
        float s = Math.min(w, h), cx = w / 2f, cy = h / 2f;
        spin += 0.004f + bass * 0.02f;
        for (int arm = 0; arm < 3; arm++) {
            for (int i = 0; i < 90; i++) {
                float f = i / 90f;
                float a = spin + arm * 2.094f + f * 5.2f;
                float r = s * (0.03f + f * 0.45f) * (1f + pulse * 0.06f);
                float sz = s * (0.006f + band(b, f) * 0.03f) * (1.1f - f * 0.5f);
                p.setColor(pal(f, (int) (230 - f * 120)));
                c.drawCircle(cx + (float) Math.cos(a) * r, cy + (float) Math.sin(a) * r * 0.82f, sz, p);
            }
        }
        p.setColor(pal(0.8f, 255));
        c.drawCircle(cx, cy, s * (0.03f + bass * 0.04f), p);
    }

    private static void matrix(Canvas c, int w, int h, float dt, float[] b) {
        c.drawColor(0xF0000500);
        if (!dropInit) { for (float[] d : drops) { d[0] = rnd.nextFloat(); d[1] = 0.3f + rnd.nextFloat(); d[2] = rnd.nextFloat(); } dropInit = true; }
        int n = drops.length;
        float cw = w / (float) n;
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeWidth(Math.max(2f, cw * 0.45f));
        for (int i = 0; i < n; i++) {
            float[] d = drops[i];
            float v = band(b, i / (float) n);
            d[0] += dt * d[1] * (0.25f + v * 1.4f);
            if (d[0] > 1.5f) { d[0] = -0.2f; d[1] = 0.4f + rnd.nextFloat(); }
            float len = 0.15f + v * 0.5f, x = cw * (i + 0.5f);
            for (int k = 0; k < 8; k++) {
                float yy = (d[0] - len * k / 8f) * h;
                p.setColor(k == 0 ? 0xFFFFFFFF : pal(i / (float) n, (int) (230 * (1f - k / 8f))));
                c.drawPoint(x, yy, p);
                c.drawLine(x, yy, x, yy + len / 8f * h * 0.8f, p);
            }
        }
        p.setStyle(Paint.Style.FILL);
        p.setStrokeCap(Paint.Cap.BUTT);
    }

    // ---------------------------------------------------------------- Dolgu

    private static void fire(Canvas c, int w, int h, long now, float[] b) {
        c.drawColor(0xF0060202);
        int n = 30;
        float cw = w / (float) n;
        for (int i = 0; i < n; i++) {
            float v = band(b, i / (float) n * 0.9f);
            float fl = 0.85f + 0.15f * (float) Math.sin(now * 0.02f + i * 1.7f);
            float hh = (0.08f + v * 0.85f) * h * fl, x = cw * i;
            path.reset();
            path.moveTo(x - cw * 0.2f, h);
            path.quadTo(x + cw * 0.15f, h - hh * 0.55f, x + cw * 0.5f, h - hh);
            path.quadTo(x + cw * 0.85f, h - hh * 0.55f, x + cw * 1.2f, h);
            path.close();
            p.setShader(new LinearGradient(0, h, 0, h - hh, new int[]{pal(0.0f, 255), pal(0.5f, 230), pal(1f, 0)}, null, Shader.TileMode.CLAMP));
            c.drawPath(path, p);
        }
        p.setShader(null);
    }

    private static void sun(Canvas c, int w, int h, long now, float[] b, float bass, float pulse) {
        c.drawColor(0xE6080410);
        float s = Math.min(w, h), cx = w / 2f, cy = h / 2f;
        int n = 36;
        float R = s * 0.16f * (1f + pulse * 0.1f);
        for (int i = 0; i < n; i++) {
            float a = (float) (Math.PI * 2 * i / n + now * 0.0003), v = band(b, (i % (n / 2)) / (float) (n / 2));
            float L = R + s * (0.04f + v * 0.30f), wd = (float) (Math.PI / n) * 0.8f;
            path.reset();
            path.moveTo(cx + (float) Math.cos(a - wd) * R, cy + (float) Math.sin(a - wd) * R);
            path.lineTo(cx + (float) Math.cos(a) * L, cy + (float) Math.sin(a) * L);
            path.lineTo(cx + (float) Math.cos(a + wd) * R, cy + (float) Math.sin(a + wd) * R);
            path.close();
            p.setColor(pal(i / (float) n, 230));
            c.drawPath(path, p);
        }
        p.setShader(new RadialGradient(cx, cy, R * 1.2f, new int[]{0xFFFFFFFF, pal(0.5f, 255), pal(0.5f, 0)}, new float[]{0f, 0.6f, 1f}, Shader.TileMode.CLAMP));
        c.drawCircle(cx, cy, R * 1.2f, p);
        p.setShader(null);
    }

    private static void lava(Canvas c, int w, int h, float dt, float[] b, float bass) {
        c.drawColor(0xF0100408);
        if (!blobInit) { for (float[] q : blobs) { q[0] = rnd.nextFloat(); q[1] = rnd.nextFloat(); q[2] = (rnd.nextFloat() - 0.5f) * 0.1f; q[3] = (rnd.nextFloat() - 0.5f) * 0.1f; } blobInit = true; }
        float s = Math.min(w, h);
        for (int i = 0; i < blobs.length; i++) {
            float[] q = blobs[i];
            q[0] += q[2] * dt * (1f + bass * 5f); q[1] += q[3] * dt * (1f + bass * 5f);
            if (q[0] < 0.1f || q[0] > 0.9f) q[2] = -q[2];
            if (q[1] < 0.1f || q[1] > 0.9f) q[3] = -q[3];
            float r = s * (0.14f + band(b, i / 8f) * 0.22f + bass * 0.06f);
            p.setShader(new RadialGradient(q[0] * w, q[1] * h, r, new int[]{pal(i / 8f, 235), pal(i / 8f, 0)}, null, Shader.TileMode.CLAMP));
            c.drawCircle(q[0] * w, q[1] * h, r, p);
        }
        p.setShader(null);
    }

    private static void mosaic(Canvas c, int w, int h, float[] b) {
        c.drawColor(0xF0050510);
        int cols = 10, rows = 6;
        float cw = w / (float) cols, ch = h / (float) rows;
        for (int r = 0; r < rows; r++) for (int k = 0; k < cols; k++) {
            float v = band(b, (k + r * 0.5f) / (cols + 3f));
            float x = k * cw, y = r * ch;
            for (int t = 0; t < 2; t++) {
                path.reset();
                if (t == 0) { path.moveTo(x, y); path.lineTo(x + cw, y); path.lineTo(x, y + ch); }
                else { path.moveTo(x + cw, y + ch); path.lineTo(x + cw, y); path.lineTo(x, y + ch); }
                path.close();
                p.setColor(pal((k + r + t) / (float) (cols + rows), (int) (25 + v * 230)));
                c.save(); c.scale(0.94f, 0.94f, x + cw / 2, y + ch / 2); c.drawPath(path, p); c.restore();
            }
        }
    }

    private static void led(Canvas c, int w, int h, float[] b, float[] peak) {
        c.drawColor(0xF0030308);
        int cols = 22, rows = 12;
        float cw = w / (float) cols, ch = h / (float) rows, rr = Math.min(cw, ch) * 0.36f;
        for (int k = 0; k < cols; k++) {
            float v = band(b, k / (float) cols), pk = band(peak, k / (float) cols);
            int lit = Math.round(v * rows), pkr = Math.round(pk * rows);
            for (int r = 0; r < rows; r++) {
                boolean on = r < lit;
                p.setColor(on ? pal(r / (float) rows, 255) : (r == pkr ? 0xFFFFFFFF : 0x22FFFFFF));
                c.drawCircle(cw * (k + 0.5f), h - ch * (r + 0.5f), rr, p);
            }
        }
    }

    // ---------------------------------------------------------------- Şimşek / su / dağ / disko / plak

    private static void water(Canvas c, int w, int h, float dt, float[] b, float pulse) {
        c.drawColor(0xF0020812);
        for (float[] r : ripples) if (r[0] > 0) { r[0] += dt * 0.5f; if (r[0] > 1f) r[0] = 0; }
        if (pulse > 0.6f) for (float[] r : ripples) if (r[0] == 0) { r[0] = 0.001f; r[1] = 0.3f + rnd.nextFloat() * 0.4f; break; }
        p.setStyle(Paint.Style.STROKE);
        float s = Math.min(w, h);
        for (float[] r : ripples) {
            if (r[0] <= 0) continue;
            p.setStrokeWidth(Math.max(2f, s * 0.012f * (1f - r[0])));
            p.setColor(pal(r[1], (int) (230 * (1f - r[0]))));
            float rad = r[0] * s * 0.7f;
            rf.set(w * r[1] - rad, h * 0.5f - rad * 0.45f, w * r[1] + rad, h * 0.5f + rad * 0.45f);
            c.drawOval(rf, p);
        }
        p.setStyle(Paint.Style.FILL);
        for (int i = 0; i < 24; i++) {
            float v = band(b, i / 24f);
            p.setColor(pal(i / 24f, 120));
            float bw = w / 24f * 0.6f;
            rf.set(w * i / 24f + bw * 0.3f, h - v * h * 0.25f, w * i / 24f + bw * 1.3f, h);
            c.drawRect(rf, p);
        }
    }

    private static void lightning(Canvas c, int w, int h, float dt, float[] b, float bass, float pulse) {
        c.drawColor(0xF0050514);
        if (pulse > 0.55f && boltLife <= 0) {
            boltLife = 1f;
            float x = w * (0.2f + rnd.nextFloat() * 0.6f);
            for (int i = 0; i < bolt.length; i += 2) { bolt[i] = x; bolt[i + 1] = h * i / (float) (bolt.length - 2); x += (rnd.nextFloat() - 0.5f) * w * 0.14f; }
        }
        if (boltLife > 0) {
            boltLife -= dt * 3.5f;
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeCap(Paint.Cap.ROUND);
            for (int g = 0; g < 3; g++) {
                p.setStrokeWidth(Math.max(2f, w * (0.03f - g * 0.011f)));
                p.setColor(g == 2 ? 0xFFFFFFFF : pal(0.3f + g * 0.3f, (int) (Math.max(0, boltLife) * 120)));
                path.reset();
                for (int i = 0; i < bolt.length; i += 2) { if (i == 0) path.moveTo(bolt[i], bolt[i + 1]); else path.lineTo(bolt[i], bolt[i + 1]); }
                c.drawPath(path, p);
            }
            p.setStyle(Paint.Style.FILL);
            p.setStrokeCap(Paint.Cap.BUTT);
            p.setColor(0x22FFFFFF);
            p.setAlpha((int) (Math.max(0, boltLife) * 70));
            c.drawRect(0, 0, w, h, p);
        }
        p.setAlpha(255);
        for (int i = 0; i < 32; i++) {
            p.setColor(pal(i / 32f, 160));
            float v = band(b, i / 32f);
            c.drawRect(w * i / 32f + 2, h - v * h * 0.22f - 3, w * (i + 1) / 32f - 2, h, p);
        }
    }

    private static void mountains(Canvas c, int w, int h, long now, float[] b) {
        c.drawColor(0xF00A0618);
        for (int L = 0; L < 4; L++) {
            path.reset();
            path.moveTo(0, h);
            for (int i = 0; i <= 40; i++) {
                float f = i / 40f, x = w * f;
                float v = band(b, ((f + L * 0.17f + now * 0.00002f * (L + 1)) % 1f));
                float y = h * (0.75f - L * 0.13f) - v * h * (0.28f - L * 0.04f) - (float) Math.sin(f * 7 + L * 2) * h * 0.04f;
                path.lineTo(x, y);
            }
            path.lineTo(w, h);
            path.close();
            p.setColor(pal(L / 3f, 255 - L * 30));
            c.drawPath(path, p);
        }
    }

    private static void disco(Canvas c, int w, int h, long now, float[] b, float bass, float pulse) {
        c.drawColor(0xF0050210);
        int n = 9;
        for (int i = 0; i < n; i++) {
            float a = (float) (Math.sin(now * 0.001f * (1 + i * 0.13f) + i) * 0.9f);
            float wd = w * (0.04f + band(b, i / (float) n) * 0.10f + bass * 0.04f);
            float x = w * (i + 0.5f) / n;
            float tx = x + (float) Math.tan(a) * h;
            path.reset();
            path.moveTo(x - 2, 0); path.lineTo(x + 2, 0); path.lineTo(tx + wd, h); path.lineTo(tx - wd, h); path.close();
            p.setShader(new LinearGradient(0, 0, 0, h, pal(i / (float) n, 230), pal(i / (float) n, 0), Shader.TileMode.CLAMP));
            c.drawPath(path, p);
        }
        p.setShader(null);
    }

    private static void vinyl(Canvas c, int w, int h, long now, float[] b, float bass) {
        c.drawColor(0xF0070707);
        float s = Math.min(w, h), cx = w / 2f, cy = h / 2f;
        rot += 0.5f + bass * 3f;
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeCap(Paint.Cap.ROUND);
        for (int i = 0; i < 12; i++) {
            float r = s * (0.14f + i * 0.030f);
            p.setStrokeWidth(Math.max(2f, s * 0.014f));
            p.setColor(pal(i / 12f, 70));
            c.drawCircle(cx, cy, r, p);
            float v = band(b, i / 12f);
            p.setColor(pal(i / 12f, 255));
            rf.set(cx - r, cy - r, cx + r, cy + r);
            c.drawArc(rf, rot * (i % 2 == 0 ? 1 : -1) + i * 30f, 20f + v * 160f, false, p);
        }
        p.setStyle(Paint.Style.FILL);
        p.setColor(pal(0.5f, 255));
        c.drawCircle(cx, cy, s * 0.07f, p);
        p.setColor(0xFF000000);
        c.drawCircle(cx, cy, s * 0.012f, p);
        p.setStrokeCap(Paint.Cap.BUTT);
    }
}
