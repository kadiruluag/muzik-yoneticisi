package com.muzikyoneticisi;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.LightingColorFilter;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.RectF;
import android.view.View;
import java.io.File;

/** Şerit başındaki küçük görselleştirici: bulanık aynalı kapak, süzülen yıldızlar, basla atan kapak ve halka çubuklar. */
public final class VizTile extends View {
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Paint pl = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path clip = new Path();
    private final RectF rf = new RectF();
    private final Rect src = new Rect();
    private final float[] spec = new float[Viz.N], sm = new float[Viz.N];
    private final float[] sx = new float[18], sy = new float[18], ss = new float[18], sp = new float[18];
    private Bitmap cover, small;
    private float bass, mid, hi, rot, kick, prevBass;
    private final float[] rp = new float[4];   // vuruşta açılan dalgalar (0..1, 0 = yok)
    private float avg, punch;
    private final Path ear = new Path();

    public VizTile(Context c) {
        super(c);
        java.util.Random r = new java.util.Random(7);
        for (int i = 0; i < sx.length; i++) { sx[i] = r.nextFloat(); sy[i] = r.nextFloat(); ss[i] = 0.5f + r.nextFloat(); sp[i] = 0.004f + r.nextFloat() * 0.008f; }
        pl.setStyle(Paint.Style.STROKE);
        pl.setStrokeCap(Paint.Cap.ROUND);
    }

    public void setCover(Bitmap b) {
        cover = b;
        small = null;
        if (b != null) { try { small = Bitmap.createScaledBitmap(b, 14, 14, true); } catch (Throwable ignored) { } }
        invalidate();
    }

    private void feed() {
        Player pr = Player.get(getContext());
        File cf = pr.current();
        Wave.Result r = cf == null ? null : Wave.cached(cf);
        if (r != null && r.spec != null && pr.isPlaying()) r.at(pr.vizPos() + 35, spec);
        else if (Viz.live && pr.isPlaying()) System.arraycopy(Viz.raw, 0, spec, 0, Viz.N);
        else java.util.Arrays.fill(spec, 0f);
        for (int i = 0; i < Viz.N; i++) {
            float v = Math.max(0f, Math.min(1f, spec[i]));
            sm[i] += (v - sm[i]) * (v > sm[i] ? 0.55f : 0.14f);
        }
        float b = 0, m = 0, h = 0;
        for (int i = 0; i < 5; i++) b += sm[i];
        for (int i = 5; i < 17; i++) m += sm[i];
        for (int i = 17; i < Viz.N; i++) h += sm[i];
        bass = b / 5f; mid = m / 12f; hi = h / (Viz.N - 17);
        kick = Math.max(kick * 0.82f, bass);
        if (bass > 0.30f && bass - prevBass > 0.10f) {
            for (int i = 0; i < rp.length; i++) if (rp[i] <= 0f) { rp[i] = 0.001f; break; }
        }
        avg += (bass - avg) * 0.03f;
        if (bass > avg * 1.3f + 0.06f && bass - prevBass > 0.04f && punch < 0.6f) punch = Math.min(1f, 0.55f + bass);
        else punch *= 0.86f;
        prevBass = bass;
        for (int i = 0; i < rp.length; i++) if (rp[i] > 0f) { rp[i] += 0.045f; if (rp[i] >= 1f) rp[i] = 0f; }
    }

    @Override protected void onDraw(Canvas cv) {
        float w = getWidth(), h = getHeight();
        if (w <= 0) return;
        feed();
        rot += 0.25f + mid * 1.6f;
        clip.reset();
        clip.addRoundRect(0, 0, w, h, Theme.dp(12), Theme.dp(12), Path.Direction.CW);
        cv.save();
        cv.clipPath(clip);
        cv.drawColor(0xFF101014);
        if (small != null) {
            src.set(0, 0, small.getWidth(), small.getHeight());
            float zoom = 1.45f + 0.30f * kick;
            float dw = w * zoom, dh = h * zoom;
            rf.set((w - dw) / 2f, (h - dh) / 2f, (w + dw) / 2f, (h + dh) / 2f);
            cv.save(); cv.clipRect(0, 0, w / 2f, h); cv.drawBitmap(small, src, rf, p); cv.restore();
            cv.save(); cv.clipRect(w / 2f, 0, w, h); cv.scale(-1f, 1f, w / 2f, h / 2f); cv.drawBitmap(small, src, rf, p); cv.restore();
        }
        cv.drawColor(0x88000000 | 0);
        // yıldızlar
        p.setColor(0xFFFFFFFF);
        for (int i = 0; i < sx.length; i++) {
            sy[i] -= sp[i] * (0.6f + hi * 5f + bass * 2f);
            if (sy[i] < -0.05f) { sy[i] = 1.05f; sx[i] = (float) Math.random(); }
            float tw = 0.35f + 0.65f * (float) Math.abs(Math.sin(rot * 0.05f + i * 1.7f));
            p.setAlpha((int) (255 * Math.min(1f, tw * (0.4f + hi * 2.5f))));
            cv.drawCircle(sx[i] * w, sy[i] * h, Theme.dp(0.5f) + Theme.dp(0.7f) * ss[i] * (0.5f + hi), p);
        }
        p.setAlpha(255);
        float cx = w / 2f, cy = h / 2f;
        float rc = Math.min(w, h) * 0.26f * (1f + 0.08f * punch);
        // vuruşta açılan ince dalgalar
        pl.setStrokeWidth(Theme.dp(1.4f));
        for (int i = 0; i < rp.length; i++) {
            if (rp[i] <= 0f) continue;
            float rr = rc + (Math.max(w, h) * 0.75f - rc) * rp[i];
            pl.setColor(0xFFFFFFFF);
            pl.setAlpha((int) (200 * (1f - rp[i])));
            cv.drawCircle(cx, cy, rr, pl);
        }
        // bas vuruşunda köşelerden fırlayan iki sivri kulaklı halka (RGB kenarlı)
        {
            int n = 48;
            float[] xs = new float[n], ys = new float[n];
            for (int i = 0; i < n; i++) {
                float deg = i * 360f / n;
                float dl = Math.abs(((deg - 40f + 540f) % 360f) - 180f);
                float dr = Math.abs(((deg + 40f + 540f) % 360f) - 180f);
                float e = Math.max(Math.max(0f, 1f - dl / 16f), Math.max(0f, 1f - dr / 16f));
                float r = rc * (1.06f + punch * e * (0.20f + 0.25f * bass));
                double a = -Math.PI / 2 + i * 2 * Math.PI / n;
                xs[i] = cx + (float) Math.cos(a) * r; ys[i] = cy + (float) Math.sin(a) * r;
            }
            ear.reset();
            ear.moveTo((xs[0] + xs[n - 1]) / 2f, (ys[0] + ys[n - 1]) / 2f);
            for (int i = 0; i < n; i++) { int j = (i + 1) % n; ear.quadTo(xs[i], ys[i], (xs[i] + xs[j]) / 2f, (ys[i] + ys[j]) / 2f); }
            ear.close();
            float d = Theme.dp(0.6f) + Theme.dp(2.2f) * punch;
            p.setStyle(Paint.Style.FILL);
            p.setColor(0xFFFF2A3C); p.setAlpha(230); cv.save(); cv.translate(d, d * 0.4f); cv.drawPath(ear, p); cv.restore();
            p.setColor(0xFF22C8FF); p.setAlpha(230); cv.save(); cv.translate(-d, -d * 0.4f); cv.drawPath(ear, p); cv.restore();
            p.setColor(0xFFFFFFFF); p.setAlpha(255); cv.drawPath(ear, p);
        }
        // kapak: renkli kenar ayrışması + ana resim
        rf.set(cx - rc, cy - rc, cx + rc, cy + rc);
        if (cover != null) {
            src.set(0, 0, cover.getWidth(), cover.getHeight());
            float dx = Theme.dp(0.4f) + Theme.dp(3.2f) * kick;
            drawCircleImg(cv, cx, cy, rc, 0xFFFFFFFF, 255);
        } else {
            p.setColor(Theme.SURFACE3); cv.drawCircle(cx, cy, rc, p);
        }
        cv.restore();
        if (isShown()) postInvalidateOnAnimation();
    }

    private void drawCircleImg(Canvas cv, float x, float y, float r, int tint, int alpha) {
        rf.set(x - r, y - r, x + r, y + r);
        cv.save();
        Path c = new Path();
        c.addCircle(x, y, r, Path.Direction.CW);
        cv.clipPath(c);
        p.setColorFilter(tint == 0xFFFFFFFF ? null : new LightingColorFilter(tint, 0));
        p.setAlpha(alpha);
        cv.drawBitmap(cover, src, rf, p);
        p.setColorFilter(null);
        p.setAlpha(255);
        cv.restore();
    }
}
