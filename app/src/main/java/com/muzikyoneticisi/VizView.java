package com.muzikyoneticisi;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.os.SystemClock;
import android.view.View;

/** Albüm alanındaki görselleştirici: SoundCloud tarzı çubuklar ve bassa göre titreyen hoparlör. */
public class VizView extends View {
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint bmp = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final RectF rf = new RectF();
    private final Matrix mx = new Matrix();
    private final float[] b = new float[Viz.N];
    private final float[] peak = new float[Viz.N];
    private float bass, bassSlow, kick, pulse;
    private long last, lastRing;
    private LinearGradient grad;
    private int gh;
    private int style = 1;
    private final Player pl;
    private final float[] in = new float[Viz.N];
    private String vpath = "";
    private Wave.Result res;
    private boolean failed;
    private int lastRaw = -1;
    private long lastRawT;
    private float posMs;
    private final android.graphics.Path path = new android.graphics.Path();
    private Bitmap cover, tiny;
    private final float[] ring = new float[4];
    private int lastStyle = -1;
    private long styleT, vpathT, liveSeen;
    private final float[][] pt = new float[70][5];
    private boolean ptInit;

    /** Visualizer sessizlik veriyorsa (bazı telefonlarda olur) yedek harekete geçilir. */
    private boolean liveAlive(long now, boolean playing) {
        float m = 0;
        for (int i = 0; i < Viz.N; i++) m = Math.max(m, Viz.raw[i]);
        if (m > 0.02f || !playing) liveSeen = now;
        return now - liveSeen < 1500;
    }

    public VizView(Context c) {
        super(c);
        pl = Player.get(c);
    }

    private boolean demo;
    private long autoT;
    private int autoStyle;
    private final java.util.Random rndv = new java.util.Random();

    /** Önizleme: oynatıcıdan bağımsız, sahte ses verisiyle kendi kendine hareket eder. */
    public void setDemo(boolean d) { demo = d; }

    public void setStyle(int s) { style = Math.max(1, s); invalidate(); }

    private void drawStyle(Canvas c, int w, int h, long now, float dt, int st) {
        switch (st) {
            case 2: mirror(c, w, h, now); break;
            case 3: particles(c, w, h, dt); break;
            case 4: radar(c, w, h, now); break;
            case 5: ring(c, w, h, now); break;
            case 6: heart(c, w, h, now); break;
            case 7: tunnel(c, w, h, now, dt); break;
            case 1: neon(c, w, h); break;
            default: VizArt.draw(st - 8, c, w, h, now, dt, b, peak, bass, pulse); break;
        }
    }

    public void setCover(Bitmap c) {
        cover = c;
        tiny = c == null ? null : Bitmap.createScaledBitmap(c, 18, 18, true);
        invalidate();
    }

    @Override
    protected void onDraw(Canvas c) {
        long now = SystemClock.uptimeMillis();
        float dt = last == 0 ? 0.016f : Math.min(0.05f, (now - last) / 1000f);
        last = now;
        boolean playing = demo || pl.isPlaying();
        java.io.File cur = demo ? null : pl.current();
        String cp = cur == null ? "" : cur.getAbsolutePath();
        if (!demo && !cp.equals(vpath)) {
            vpath = cp;
            vpathT = now;
            res = null;
            failed = false;
            if (cur != null) Wave.analyze(cur, r -> { if (cp.equals(vpath)) { res = r; failed = r == null; } });
        }
        int raw = pl.pos();
        if (raw != lastRaw) { lastRaw = raw; lastRawT = now; }
        posMs = raw + (playing ? Math.min(250, now - lastRawT) : 0);
        boolean offline = res != null && res.spec != null;
        if (offline) {
            res.at((int) posMs, in);
        } else if (demo) {
            Viz.fake(now, true);
            System.arraycopy(Viz.raw, 0, in, 0, Viz.N);
        } else if (Viz.live && liveAlive(now, playing)) {
            System.arraycopy(Viz.raw, 0, in, 0, Viz.N);
        } else if (failed || now - vpathT > 2500 || Viz.live) {
            Viz.fake(now, playing);
            System.arraycopy(Viz.raw, 0, in, 0, Viz.N);
        } else {
            java.util.Arrays.fill(in, 0f);
        }
        float bs = 0;
        for (int i = 0; i < Viz.N; i++) {
            float t = playing || offline ? in[i] : 0f;
            float k = t > b[i] ? 1f - (float) Math.exp(-dt * 40) : 1f - (float) Math.exp(-dt * 7);
            b[i] += (t - b[i]) * k;
            peak[i] = Math.max(b[i], peak[i] - dt * 0.55f);
            if (i < 4) bs += b[i];
        }
        float target = bs / 4f;
        bass += (target - bass) * (1f - (float) Math.exp(-dt * (target > bass ? 45 : 9)));
        bassSlow += (bass - bassSlow) * (1f - (float) Math.exp(-dt * 3));
        kick = Math.max(0f, bass - bassSlow);
        pulse = Math.max(pulse - dt * 4f, Math.min(1f, kick * 6f));
        // halkalar: vuruşta yeni halka başlar
        for (int i = 0; i < ring.length; i++) if (ring[i] > 0) { ring[i] += dt * 1.3f; if (ring[i] > 1f) ring[i] = 0; }
        if (pulse > 0.55f && now - lastRing > 160) {
            for (int i = 0; i < ring.length; i++) if (ring[i] == 0) { ring[i] = 0.001f; lastRing = now; break; }
        }

        int w = getWidth(), h = getHeight();
        if (w == 0 || h == 0) return;
        int style = this.style;
        if (Prefs.flag("viz_auto", false) && !demo) {
            if (now - autoT > 25000) { autoT = now; autoStyle = 1 + rndv.nextInt(Viz.NAMES.length - 1); }
            if (autoStyle > 0) style = autoStyle;
        }
        if (style != lastStyle) { lastStyle = style; styleT = now; }
        float intro = Math.min(1f, (now - styleT) / 450f);
        c.save();
        float zs = 1.15f - 0.15f * intro;
        c.scale(zs, zs, w / 2f, h / 2f);
        p.setAlpha(255);
        int var = Viz.variant();
        if (var == 0) drawStyle(c, w, h, now, dt, style);
        else if (var == 1) {
            c.save(); c.clipRect(0, 0, w / 2f, h); drawStyle(c, w, h, now, dt, style); c.restore();
            c.save(); c.scale(-1, 1, w / 2f, h / 2f); c.clipRect(0, 0, w / 2f, h); drawStyle(c, w, h, now, 0f, style); c.restore();
        } else if (var == 2) {
            c.save(); c.rotate((now % 60000) * 0.006f, w / 2f, h / 2f); c.scale(1.35f, 1.35f, w / 2f, h / 2f); drawStyle(c, w, h, now, dt, style); c.restore();
        } else {
            for (int q = 0; q < 4; q++) {
                c.save();
                c.clipRect((q % 2) * w / 2f, (q / 2) * h / 2f, (q % 2 + 1) * w / 2f, (q / 2 + 1) * h / 2f);
                c.translate((q % 2) * w / 2f, (q / 2) * h / 2f);
                c.scale(0.5f, 0.5f);
                if (q % 2 == 1) { c.scale(-1, 1, w / 2f, 0); }
                if (q / 2 == 1) { c.scale(1, -1, 0, h / 2f); }
                drawStyle(c, w, h, now, q == 0 ? dt : 0f, style);
                c.restore();
            }
        }
        c.restore();
        if (intro < 1f) { p.setStyle(Paint.Style.FILL); p.setColor(((int) ((1f - intro) * 200) << 24)); c.drawRect(0, 0, w, h, p); }
        postInvalidateOnAnimation();
    }


    // ------------------------------------------------------------ yeni stiller

    private int hue(float h, float s, float v) { return Viz.pal((((h % 360) + 360) % 360) / 360f); }

    private void neon(Canvas c, int w, int h) {
        c.drawColor(0xB8000000);
        int n = 32;
        float gap = w * 0.014f + 1f, bw = (w - gap * (n + 1)) / n;
        float base = h * 0.82f;
        p.setStyle(Paint.Style.FILL);
        for (int i = 0; i < n; i++) {
            float v = Math.min(1f, b[i * Viz.N / n] * 1.1f);
            float x = gap + i * (bw + gap);
            float hh = Math.max(bw, v * h * 0.7f);
            int col = hue(190 + i * 150f / n, 0.75f, 1f);
            p.setColor(col); p.setAlpha(55);
            rf.set(x - bw * 0.5f, base - hh - bw * 0.5f, x + bw * 1.5f, base + bw * 0.5f);
            c.drawRoundRect(rf, bw, bw, p);
            p.setAlpha(255);
            rf.set(x, base - hh, x + bw, base);
            c.drawRoundRect(rf, bw / 2, bw / 2, p);
            p.setColor(col); p.setAlpha(70);
            rf.set(x, base + bw * 0.6f, x + bw, base + bw * 0.6f + hh * 0.3f);
            c.drawRoundRect(rf, bw / 2, bw / 2, p);
            p.setAlpha(255); p.setColor(0xFFFFFFFF);
            float py = base - Math.max(bw, peak[i * Viz.N / n] * h * 0.7f) - bw;
            rf.set(x, py, x + bw, py + Math.max(2f, bw * 0.3f));
            c.drawRoundRect(rf, 2, 2, p);
        }
    }

    private void mirror(Canvas c, int w, int h, long now) {
        c.drawColor(0xBF000000);
        float mid = h / 2f;
        int n = 48;
        for (int layer = 0; layer < 2; layer++) {
            path.reset();
            path.moveTo(0, mid);
            for (int i = 0; i <= n; i++) {
                float f = Math.abs(i - n / 2f) / (n / 2f);
                float v = b[Math.min(Viz.N - 1, (int) (f * (Viz.N - 1)))];
                float wob = (float) Math.sin(now * 0.003 + i * 0.5 + layer * 2) * 0.06f;
                float y = mid - (v * (layer == 0 ? 0.95f : 0.6f) + wob * v + 0.02f) * h * 0.45f;
                path.lineTo(w * i / (float) n, y);
            }
            path.lineTo(w, mid);
            for (int i = n; i >= 0; i--) {
                float f = Math.abs(i - n / 2f) / (n / 2f);
                float v = b[Math.min(Viz.N - 1, (int) (f * (Viz.N - 1)))];
                path.lineTo(w * i / (float) n, mid + (v * (layer == 0 ? 0.95f : 0.6f) + 0.02f) * h * 0.45f);
            }
            path.close();
            p.setStyle(Paint.Style.FILL);
            p.setShader(new LinearGradient(0, 0, w, 0, layer == 0 ? Theme.ACCENT : 0xFFEC4899, layer == 0 ? Theme.ACCENT2 : 0xFFFBBF24, Shader.TileMode.CLAMP));
            p.setAlpha(layer == 0 ? 190 : 150);
            c.drawPath(path, p);
            p.setShader(null);
        }
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(Math.max(2f, h * 0.008f));
        p.setColor(0xFFFFFFFF);
        c.drawLine(0, mid, w, mid, p);
        p.setStyle(Paint.Style.FILL);
        p.setAlpha(255);
    }

    private void particles(Canvas c, int w, int h, float dt) {
        c.drawColor(0xC0000000);
        if (!ptInit) {
            java.util.Random r = new java.util.Random(7);
            for (float[] q : pt) { q[0] = r.nextFloat(); q[1] = r.nextFloat(); q[2] = 0.3f + r.nextFloat(); q[3] = r.nextFloat() * 360; q[4] = r.nextInt(Viz.N); }
            ptInit = true;
        }
        float s = Math.min(w, h);
        p.setStyle(Paint.Style.FILL);
        for (float[] q : pt) {
            float lv = b[(int) q[4]];
            q[1] -= dt * (0.04f + lv * 0.5f + bass * 0.25f) * q[2];
            if (q[1] < -0.05f) { q[1] = 1.05f; q[0] = (float) Math.random(); }
            float x = w * q[0] + (float) Math.sin(q[1] * 9 + q[3]) * s * 0.02f;
            float y = h * q[1];
            float r = s * (0.012f + 0.03f * q[2]) * (1f + lv * 1.8f + pulse * 0.5f);
            int col = hue(q[3] + q[1] * 120, 0.6f, 1f);
            p.setColor(col); p.setAlpha(60);
            c.drawCircle(x, y, r * 2f, p);
            p.setAlpha(230);
            c.drawCircle(x, y, r, p);
        }
        p.setAlpha(255);
    }

    private void radar(Canvas c, int w, int h, long now) {
        c.drawColor(0xD0030A08);
        float s = Math.min(w, h), cx = w / 2f, cy = h / 2f, R = s * 0.46f;
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(Math.max(1.5f, s * 0.005f));
        p.setColor(0x6634D399);
        for (int i = 1; i <= 4; i++) c.drawCircle(cx, cy, R * i / 4f, p);
        c.drawLine(cx - R, cy, cx + R, cy, p);
        c.drawLine(cx, cy - R, cx, cy + R, p);
        float ang = (now % 3000) / 3000f * 360f;
        p.setStyle(Paint.Style.FILL);
        android.graphics.SweepGradient sg = new android.graphics.SweepGradient(cx, cy, new int[]{0x0034D399, 0x0034D399, 0x8834D399}, new float[]{0f, 0.7f, 1f});
        mx.reset();
        mx.postRotate(ang - 360f * 0.0f, cx, cy);
        sg.setLocalMatrix(mx);
        p.setShader(sg);
        c.drawCircle(cx, cy, R, p);
        p.setShader(null);
        for (int i = 0; i < Viz.N; i++) {
            float a = (float) (Math.PI * 2 * i / Viz.N + now * 0.0002);
            float v = b[i];
            float rr = R * (0.18f + v * 0.8f);
            p.setColor(i % 5 == 0 ? 0xFFFBBF24 : 0xFF86EFAC);
            p.setAlpha((int) (120 + v * 135));
            c.drawCircle(cx + (float) Math.cos(a) * rr, cy + (float) Math.sin(a) * rr, s * (0.012f + v * 0.025f), p);
        }
        p.setAlpha(255);
        p.setColor(0xFF34D399);
        c.drawCircle(cx, cy, s * 0.02f * (1f + pulse), p);
    }

    private final android.graphics.Path heartPath = new android.graphics.Path();

    private void heart(Canvas c, int w, int h, long now) {
        c.drawColor(0xC0100208);
        float s = Math.min(w, h), cx = w / 2f, cy = h * 0.52f;
        float sc = s * 0.0185f * (1f + pulse * 0.22f + bass * 0.12f);
        // dışa yayılan çizgiler
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeWidth(Math.max(2f, s * 0.012f));
        for (int i = 0; i < 40; i++) {
            float a = (float) (Math.PI * 2 * i / 40);
            float v = b[i % Viz.N];
            float r0 = s * 0.30f * (1f + pulse * 0.1f), r1 = r0 + s * (0.01f + v * 0.14f);
            p.setColor(hue(340 + v * 30, 0.8f, 1f));
            p.setAlpha(200);
            c.drawLine(cx + (float) Math.cos(a) * r0, cy + (float) Math.sin(a) * r0, cx + (float) Math.cos(a) * r1, cy + (float) Math.sin(a) * r1, p);
        }
        p.setStrokeCap(Paint.Cap.BUTT);
        heartPath.reset();
        heartPath.moveTo(0, 9);
        heartPath.cubicTo(-7, 3.5f, -9.5f, -0.5f, -9.5f, -3.8f);
        heartPath.cubicTo(-9.5f, -6.7f, -7.2f, -8.5f, -4.8f, -8.5f);
        heartPath.cubicTo(-2.8f, -8.5f, -1, -7.4f, 0, -5.6f);
        heartPath.cubicTo(1, -7.4f, 2.8f, -8.5f, 4.8f, -8.5f);
        heartPath.cubicTo(7.2f, -8.5f, 9.5f, -6.7f, 9.5f, -3.8f);
        heartPath.cubicTo(9.5f, -0.5f, 7, 3.5f, 0, 9);
        heartPath.close();
        c.save();
        c.translate(cx, cy);
        c.scale(sc, sc);
        p.setStyle(Paint.Style.FILL);
        p.setColor(0xFFFF1133); p.setAlpha(60);
        c.save(); c.scale(1.25f + pulse * 0.2f, 1.25f + pulse * 0.2f); c.drawPath(heartPath, p); c.restore();
        p.setShader(new LinearGradient(0, -9, 0, 9, 0xFFFF5C7A, 0xFFB80025, Shader.TileMode.CLAMP));
        p.setAlpha(255);
        c.drawPath(heartPath, p);
        p.setShader(null);
        p.setColor(0x55FFFFFF);
        c.drawCircle(-4.6f, -4.6f, 1.6f, p);
        c.restore();
        p.setAlpha(255);
    }

    private void tunnel(Canvas c, int w, int h, long now, float dt) {
        c.drawColor(0xCC000008);
        float s = Math.min(w, h), cx = w / 2f, cy = h / 2f;
        tunT += dt * (0.18f + bass * 0.9f);
        int n = 9;
        p.setStyle(Paint.Style.STROKE);
        for (int k = 0; k < n; k++) {
            float ph = (tunT + k / (float) n) % 1f;
            float size = s * 0.04f + ph * ph * s * 0.95f;
            p.setStrokeWidth(Math.max(2f, s * 0.012f * (0.5f + ph) * (1f + pulse)));
            p.setColor(hue(now * 0.03f + k * 40, 0.7f, 1f));
            p.setAlpha((int) (255 * Math.min(1f, ph * 4f) * (1f - ph * 0.7f)));
            c.save();
            c.rotate((float) Math.sin(now * 0.0007 + k) * 12f + ph * 30f, cx, cy);
            rf.set(cx - size / 2f, cy - size / 2f, cx + size / 2f, cy + size / 2f);
            c.drawRoundRect(rf, size * 0.18f, size * 0.18f, p);
            c.restore();
        }
        p.setAlpha(255);
        p.setStyle(Paint.Style.FILL);
    }
    private float tunT;

    // ------------------------------------------------------------ SoundCloud tarzı çubuklar

    private void bars(Canvas c, int w, int h) {
        if (grad == null || gh != h) {
            grad = new LinearGradient(0, h, 0, 0, new int[]{Theme.ACCENT, Theme.ACCENT2, 0xFFEC4899}, new float[]{0f, 0.6f, 1f}, Shader.TileMode.CLAMP);
            gh = h;
        }
        c.drawColor(0x99000000);
        int n = 26;
        float gap = w * 0.012f + 1.5f, bw = (w - gap * (n + 1)) / n;
        p.setShader(grad);
        p.setStyle(Paint.Style.FILL);
        for (int i = 0; i < n; i++) {
            float v = b[i * Viz.N / n];
            float x = gap + i * (bw + gap);
            float hh = Math.max(bw * 0.5f, v * h * 0.92f);
            rf.set(x, h - hh, x + bw, h);
            c.drawRoundRect(rf, bw / 2, bw / 2, p);
        }
        p.setShader(null);
        p.setColor(0xCCFFFFFF);
        for (int i = 0; i < n; i++) {
            float x = gap + i * (bw + gap);
            float y = h - Math.max(bw, peak[i * Viz.N / n] * h * 0.92f) - bw * 0.9f;
            rf.set(x, y, x + bw, y + Math.max(2f, bw * 0.35f));
            c.drawRoundRect(rf, 2, 2, p);
        }
    }

    // ------------------------------------------------------------ SoundCloud dalga formu (gerçek zamanlı)

    private void soundcloud(Canvas c, int w, int h) {
        c.drawColor(0xB3000000);
        float[] pk = res.peaks;
        float bw = Math.max(2f, Math.min(w, h) * 0.034f), gap = bw * 0.5f, step = bw + gap;
        float base = h * 0.64f;
        float cx = w / 2f;
        float dur = Math.max(1, pl.dur());
        float posF = Math.max(0, Math.min(1, posMs / dur)) * pk.length;
        int half = (int) (w / step / 2) + 3;
        int ci = (int) posF;
        float frac = posF - ci;
        p.setStyle(Paint.Style.FILL);
        for (int k = -half; k <= half; k++) {
            int idx = ci + k;
            if (idx < 0 || idx >= pk.length) continue;
            float x = cx + (k - frac) * step;
            boolean played = idx < posF;
            float near = Math.max(0f, 1f - Math.abs(idx - posF) / 7f);
            float lvl = in[Math.min(Viz.N - 1, 2 + (idx * 7) % 16)];
            float a = Math.max(0.05f, pk[idx]) * (0.78f + 0.5f * (near * (bass * 0.9f + lvl * 0.6f)) + 0.05f * bass);
            a = Math.min(1f, a);
            p.setColor(played ? Theme.ACCENT : 0xFFFFFFFF);
            p.setAlpha(played ? 255 : 170);
            rf.set(x, base - a * base * 0.96f, x + bw, base);
            c.drawRoundRect(rf, bw / 2, bw / 2, p);
            p.setAlpha(played ? 110 : 60);
            rf.set(x, base + bw * 0.4f, x + bw, base + bw * 0.4f + a * (h - base) * 0.85f);
            c.drawRoundRect(rf, bw / 2, bw / 2, p);
        }
        // oynatma çizgisi
        p.setAlpha(255);
        p.setColor(0xFFFFFFFF);
        c.drawRect(cx - bw * 0.2f, h * 0.06f, cx + bw * 0.2f, h * 0.94f, p);
        p.setColor(((int) (40 + pulse * 120) << 24) | (Theme.ACCENT & 0xFFFFFF));
        c.drawRect(cx - bw * 1.2f, h * 0.06f, cx + bw * 1.2f, h * 0.94f, p);
        p.setAlpha(255);
    }

    // ------------------------------------------------------------ halka

    private void ring(Canvas c, int w, int h, long now) {
        c.drawColor(0xE6060610);
        float s = Math.min(w, h), cx = w / 2f, cy = h / 2f;
        int n = 72;
        float r0 = s * 0.22f * (1f + pulse * 0.10f);
        float rot = now * 0.00012f;
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeWidth(Math.max(2f, s * 0.018f));
        for (int i = 0; i < n; i++) {
            int idx = i < n / 2 ? i : n - 1 - i;
            float v = b[Math.min(Viz.N - 1, idx * Viz.N / (n / 2))];
            float a = (float) (rot * 6.28 + Math.PI * 2 * i / n);
            float len = s * (0.02f + v * 0.24f);
            float cs = (float) Math.cos(a), sn = (float) Math.sin(a);
            float hue = (i * 360f / n + now * 0.02f) % 360f;
            p.setColor(android.graphics.Color.HSVToColor(new float[]{hue, 0.65f, 1f}));
            c.drawLine(cx + cs * r0, cy + sn * r0, cx + cs * (r0 + len), cy + sn * (r0 + len), p);
        }
        p.setStrokeWidth(Math.max(2f, s * 0.012f));
        p.setColor(0xFFFFFFFF);
        c.drawCircle(cx, cy, r0 - s * 0.02f, p);
        p.setStyle(Paint.Style.FILL);
        if (cover != null) {
            BitmapShader sh = new BitmapShader(cover, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
            float side = Math.min(cover.getWidth(), cover.getHeight());
            float rr = r0 - s * 0.04f, sc = rr * 2f / side;
            mx.reset();
            mx.postTranslate(-cover.getWidth() / 2f, -cover.getHeight() / 2f);
            mx.postScale(sc, sc);
            mx.postTranslate(cx, cy);
            sh.setLocalMatrix(mx);
            p.setShader(sh);
            c.drawCircle(cx, cy, rr, p);
            p.setShader(null);
        }
        p.setStrokeCap(Paint.Cap.BUTT);
    }

    // ------------------------------------------------------------ aurora

    private void aurora(Canvas c, int w, int h, long now) {
        c.drawColor(0xE6050510);
        int[] cols = {Theme.ACCENT, Theme.ACCENT2, 0xFFEC4899};
        p.setStyle(Paint.Style.FILL);
        for (int L = 0; L < 3; L++) {
            path.reset();
            path.moveTo(0, h);
            int n = 14;
            float px = 0, py = h;
            for (int i = 0; i <= n; i++) {
                float x = w * i / (float) n;
                int bi = Math.min(Viz.N - 1, (int) ((i / (float) n) * Viz.N * (0.45f + 0.25f * L)));
                float v = b[bi] * (1f - 0.18f * L);
                float y = h - (h * 0.12f + v * h * 0.72f) + (float) Math.sin(now * 0.002 + i * 0.7 + L * 2) * h * 0.02f;
                if (i == 0) path.lineTo(x, y);
                else path.quadTo(px, py, (px + x) / 2f, (py + y) / 2f);
                px = x; py = y;
            }
            path.lineTo(w, py);
            path.lineTo(w, h);
            path.close();
            p.setColor(cols[L]);
            p.setAlpha(150 - L * 30);
            c.drawPath(path, p);
        }
        p.setAlpha(255);
    }

    // ------------------------------------------------------------ titreyen hoparlör

    private void speaker(Canvas c, int w, int h, long now) {
        float s = Math.min(w, h);
        float cx = w / 2f, cy = h / 2f;
        c.drawColor(0xFF05050A);

        // arka plan: bulanık kapak, bassla yakınlaşıp titrer
        float shake = pulse * pulse * s * 0.018f;
        float jx = (float) Math.sin(now * 0.09) * shake, jy = (float) Math.cos(now * 0.11) * shake;
        c.save();
        float zoom = 1.18f + bass * 0.22f;
        c.translate(cx + jx, cy + jy);
        c.scale(zoom, zoom);
        c.translate(-cx, -cy);
        if (tiny != null) {
            rf.set(0, 0, w, h);
            bmp.setAlpha(150);
            c.drawBitmap(tiny, null, rf, bmp);
            bmp.setAlpha(255);
        } else {
            p.setShader(new LinearGradient(0, 0, w, h, Theme.ACCENT, 0xFF0B0B14, Shader.TileMode.CLAMP));
            p.setStyle(Paint.Style.FILL);
            c.drawRect(0, 0, w, h, p);
            p.setShader(null);
        }
        c.restore();
        p.setStyle(Paint.Style.FILL);
        p.setColor(0x66000000);
        c.drawRect(0, 0, w, h, p);

        // vuruş halkaları (hoparlör dalgaları)
        p.setStyle(Paint.Style.STROKE);
        for (float r : ring) {
            if (r <= 0) continue;
            p.setStrokeWidth(Math.max(2f, s * 0.012f));
            p.setColor(((int) ((1f - r) * 150) << 24) | 0xFFFFFF);
            c.drawCircle(cx + jx * 0.4f, cy + jy * 0.4f, s * (0.22f + r * 0.42f), p);
        }

        // dairesel spektrum
        float rc = s * 0.20f * (1f + pulse * 0.12f);
        int n = 64;
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeWidth(Math.max(2f, s * 0.016f));
        for (int i = 0; i < n; i++) {
            int half = n / 2;
            int idx = i < half ? i : n - 1 - i;
            float v = b[Math.min(Viz.N - 1, idx * Viz.N / half * 7 / 10 + (idx < 3 ? 0 : 1))];
            float a = (float) (-Math.PI / 2 + Math.PI * 2 * i / n);
            float len = s * (0.015f + v * 0.20f);
            float cs = (float) Math.cos(a), sn = (float) Math.sin(a);
            p.setColor(i % 2 == 0 ? 0xFFFFFFFF : (Theme.ACCENT2 & 0x00FFFFFF) | 0xFF000000);
            c.drawLine(cx + cs * (rc + s * 0.045f), cy + sn * (rc + s * 0.045f),
                    cx + cs * (rc + s * 0.045f + len), cy + sn * (rc + s * 0.045f + len), p);
        }
        p.setStrokeCap(Paint.Cap.BUTT);

        // hoparlör konisi: kapak daire içinde bassla genişler/daralır
        float rr = rc * (1f + pulse * 0.16f);
        p.setStyle(Paint.Style.FILL);
        p.setColor(0xAA000000);
        c.drawCircle(cx, cy, rr + s * 0.03f, p);            // hoparlör çerçevesi
        if (cover != null) {
            BitmapShader sh = new BitmapShader(cover, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
            float side = Math.min(cover.getWidth(), cover.getHeight());
            float sc = rr * 2f / side;
            mx.reset();
            mx.postTranslate(-cover.getWidth() / 2f, -cover.getHeight() / 2f);
            mx.postScale(sc, sc);
            mx.postTranslate(cx + jx * 0.3f, cy + jy * 0.3f);
            sh.setLocalMatrix(mx);
            p.setShader(sh);
            c.drawCircle(cx + jx * 0.3f, cy + jy * 0.3f, rr, p);
            p.setShader(null);
        } else {
            p.setColor(Theme.ACCENT);
            c.drawCircle(cx, cy, rr, p);
        }
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(Math.max(2f, s * 0.014f));
        p.setColor(0xFFFFFFFF);
        c.drawCircle(cx + jx * 0.3f, cy + jy * 0.3f, rr, p);
        p.setStrokeWidth(Math.max(1.5f, s * 0.008f));
        p.setColor(((int) (60 + pulse * 150) << 24) | 0xFFFFFF);
        c.drawCircle(cx, cy, rr + s * 0.03f, p);
        p.setStyle(Paint.Style.FILL);
    }
}
