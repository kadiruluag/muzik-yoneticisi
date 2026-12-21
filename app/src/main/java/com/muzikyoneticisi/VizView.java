package com.muzikyoneticisi;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.os.SystemClock;
import android.view.View;

/** Albüm resmi alanında çizilen görselleştirici (5 stil). */
public class VizView extends View {
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private final RectF rf = new RectF();
    private final float[] b = new float[Viz.N];
    private final float[] peak = new float[Viz.N];
    private float bass, rot;
    private long last;
    private LinearGradient grad;
    private int gh;
    private boolean playing;
    private int style = 1;
    private final Player pl;

    public VizView(Context c) {
        super(c);
        pl = Player.get(c);
    }

    public void setStyle(int s) { style = Math.max(1, s); invalidate(); }

    @Override
    protected void onDraw(Canvas c) {
        long now = SystemClock.uptimeMillis();
        float dt = last == 0 ? 0.016f : Math.min(0.05f, (now - last) / 1000f);
        last = now;
        playing = pl.isPlaying();
        if (!Viz.live) Viz.fake(now, playing);
        float bs = 0;
        for (int i = 0; i < Viz.N; i++) {
            float t = playing || Viz.live ? Viz.raw[i] : 0f;
            float k = t > b[i] ? 1f - (float) Math.exp(-dt * 38) : 1f - (float) Math.exp(-dt * 7);
            b[i] += (t - b[i]) * k;
            peak[i] = Math.max(b[i], peak[i] - dt * 0.55f);
            if (i < 5) bs += b[i];
        }
        bass += (bs / 5f - bass) * (1f - (float) Math.exp(-dt * 20));
        rot += dt * (0.4f + bass * 2.2f);

        int w = getWidth(), h = getHeight();
        if (w == 0 || h == 0) return;
        if (grad == null || gh != h) {
            grad = new LinearGradient(0, h, 0, 0, new int[]{Theme.ACCENT, Theme.ACCENT2, 0xFFEC4899}, new float[]{0f, 0.6f, 1f}, Shader.TileMode.CLAMP);
            gh = h;
        }
        c.drawColor(0x99000000);
        switch (style) {
            case 1: bars(c, w, h, false); break;
            case 2: bars(c, w, h, true); break;
            case 3: circle(c, w, h); break;
            case 4: wave(c, w, h); break;
            default: aurora(c, w, h); break;
        }
        postInvalidateOnAnimation();
    }

    private void bars(Canvas c, int w, int h, boolean mirror) {
        int n = mirror ? 20 : 26;
        float gap = w * 0.012f + 1.5f, bw = (w - gap * (n + 1)) / n;
        p.setShader(grad);
        p.setStyle(Paint.Style.FILL);
        for (int i = 0; i < n; i++) {
            int bi = i * Viz.N / n;
            float v = b[bi];
            float x = gap + i * (bw + gap);
            if (mirror) {
                float hh = Math.max(bw * 0.5f, v * h * 0.46f);
                rf.set(x, h / 2f - hh, x + bw, h / 2f + hh);
            } else {
                float hh = Math.max(bw * 0.5f, v * h * 0.92f);
                rf.set(x, h - hh, x + bw, h);
            }
            c.drawRoundRect(rf, bw / 2, bw / 2, p);
        }
        p.setShader(null);
        p.setColor(0xCCFFFFFF);
        if (!mirror) for (int i = 0; i < n; i++) {
            float x = gap + i * (bw + gap);
            float y = h - Math.max(bw, peak[i * Viz.N / n] * h * 0.92f) - bw * 0.9f;
            rf.set(x, y, x + bw, y + Math.max(2f, bw * 0.35f));
            c.drawRoundRect(rf, 2, 2, p);
        }
    }

    private void circle(Canvas c, int w, int h) {
        float cx = w / 2f, cy = h / 2f, r0 = Math.min(w, h) * (0.22f + bass * 0.07f);
        int n = 56;
        p.setShader(null);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeWidth(Math.max(2f, Math.min(w, h) * 0.022f));
        for (int i = 0; i < n; i++) {
            float a = rot + (float) (Math.PI * 2 * i / n);
            float v = b[(i < n / 2 ? i : n - 1 - i) * Viz.N / (n / 2) % Viz.N];
            float len = Math.min(w, h) * (0.04f + v * 0.27f);
            float cs = (float) Math.cos(a), sn = (float) Math.sin(a);
            p.setColor(i % 2 == 0 ? Theme.ACCENT : Theme.ACCENT2);
            c.drawLine(cx + cs * r0, cy + sn * r0, cx + cs * (r0 + len), cy + sn * (r0 + len), p);
        }
        p.setStyle(Paint.Style.FILL);
        p.setColor(0x33FFFFFF);
        c.drawCircle(cx, cy, r0 * (0.55f + bass * 0.25f), p);
        p.setColor(0xFFFFFFFF);
        c.drawCircle(cx, cy, r0 * 0.12f, p);
        p.setStrokeCap(Paint.Cap.BUTT);
    }

    private void wave(Canvas c, int w, int h) {
        int n = Viz.wave.length;
        path.reset();
        for (int i = 0; i < n; i++) {
            float x = w * i / (float) (n - 1);
            float y = h / 2f + Viz.wave[i] * h * (0.35f + bass * 0.5f);
            if (i == 0) path.moveTo(x, y); else path.lineTo(x, y);
        }
        p.setShader(null);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeJoin(Paint.Join.ROUND);
        p.setStrokeWidth(Math.max(6f, h * 0.05f));
        p.setColor(0x44FFFFFF & 0x00FFFFFF | 0x33000000 | (Theme.ACCENT2 & 0x00FFFFFF));
        c.drawPath(path, p);
        p.setStrokeWidth(Math.max(2f, h * 0.018f));
        p.setShader(new LinearGradient(0, 0, w, 0, Theme.ACCENT, Theme.ACCENT2, Shader.TileMode.CLAMP));
        c.drawPath(path, p);
        p.setShader(null);
        p.setStyle(Paint.Style.FILL);
    }

    private void aurora(Canvas c, int w, int h) {
        int layers = 3;
        for (int l = 0; l < layers; l++) {
            path.reset();
            path.moveTo(0, h);
            int seg = 24;
            for (int i = 0; i <= seg; i++) {
                float x = w * i / (float) seg;
                float e = b[Math.min(Viz.N - 1, (i * Viz.N / seg + l * 5) % Viz.N)];
                float y = h * (0.78f - 0.5f * e * (1f - l * 0.18f))
                        - h * 0.05f * (float) Math.sin(rot * (1.2f + l * 0.5f) + i * 0.6f + l);
                path.lineTo(x, y);
            }
            path.lineTo(w, h);
            path.close();
            int col = l == 0 ? Theme.ACCENT : (l == 1 ? Theme.ACCENT2 : 0xFFEC4899);
            p.setShader(new LinearGradient(0, h * 0.2f, 0, h, (col & 0x00FFFFFF) | 0xCC000000, (col & 0x00FFFFFF) | 0x10000000, Shader.TileMode.CLAMP));
            p.setStyle(Paint.Style.FILL);
            c.drawPath(path, p);
        }
        p.setShader(null);
        p.setColor(((int) (40 + bass * 160) << 24) | 0xFFFFFF);
        c.drawCircle(w * 0.5f, h * 0.2f, Math.min(w, h) * (0.05f + bass * 0.08f), p);
    }
}
