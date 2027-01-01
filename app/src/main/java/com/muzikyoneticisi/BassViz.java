package com.muzikyoneticisi;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.view.View;
import java.io.File;

/**
 * Tam ekran oynatıcının görselleştiricisi: ortada albüm kapağı, kenarında müzikle şekil değiştiren beyaz halka,
 * RGB kenar ayrışması, arkada (kendi fotoğrafın ya da bulanık aynalı kapak) ve süzülen parlak noktalar.
 */
public final class BassViz extends View {
    private static final int N = 72;   // halka nokta sayısı
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Paint sp = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path blob = new Path();
    private final Path circ = new Path();
    private final Rect src = new Rect();
    private final RectF rf = new RectF();
    private final float[] spec = new float[Viz.N], sm = new float[Viz.N];
    private final float[] rad = new float[N], radS = new float[N];
    private final float[] px = new float[46], py = new float[46], pz = new float[46], ps = new float[46];
    public static final String[] STYLES = {"Kulaklı halka", "Çubuklar", "Şok dalgası", "Işınlar", "Dalgalı halka"};
    private int style = 0;
    private final float[] rp = new float[5];      // şok dalgası yarıçapları (0 = boş)
    private float rot;
    private Bitmap cover, small, bg;
    private float bass, mid, hi, kick, prevBass, shake, t, avg, punch;
    private int c1 = 0xFFFFFFFF, c2 = 0xFFFF2A3C, c3 = 0xFF2AA8FF;   // albüm kapağından çıkan renkler

    public BassViz(Context c) {
        super(c);
        java.util.Random r = new java.util.Random(11);
        for (int i = 0; i < px.length; i++) { px[i] = r.nextFloat(); py[i] = r.nextFloat(); pz[i] = 0.3f + r.nextFloat() * 0.7f; ps[i] = 0.0015f + r.nextFloat() * 0.004f; }
        sp.setStyle(Paint.Style.FILL);
    }

    public int style() { return style; }
    public void setStyle(int s) { style = ((s % STYLES.length) + STYLES.length) % STYLES.length; invalidate(); }
    /** Bir sonraki stile geçer ve adını döndürür. */
    public String cycleStyle() { setStyle(style + 1); return STYLES[style]; }

    public void setCover(Bitmap b) {
        cover = b;
        small = null;
        if (b != null) { try { small = Bitmap.createScaledBitmap(b, 16, 16, true); } catch (Throwable ignored) { } }
        palette();
        invalidate();
    }

    /** Kapaktan üç canlı renk seçer: halka dolgusu ve iki kenar rengi. */
    private void palette() {
        if (small == null) { c1 = 0xFFFFFFFF; c2 = 0xFFFF2A3C; c3 = 0xFF2AA8FF; return; }
        int n = small.getWidth() * small.getHeight();
        float[][] hsv = new float[n][3];
        float[] sc = new float[n];
        for (int i = 0; i < n; i++) {
            int px0 = small.getPixel(i % small.getWidth(), i / small.getWidth());
            android.graphics.Color.colorToHSV(px0, hsv[i]);
            sc[i] = hsv[i][1] * hsv[i][2] * (hsv[i][2] > 0.3f ? 1f : 0.2f);
        }
        int a = 0;
        for (int i = 1; i < n; i++) if (sc[i] > sc[a]) a = i;
        int b = -1, c = -1;
        for (int i = 0; i < n; i++) if (hd(hsv[i][0], hsv[a][0]) > 50 && sc[i] > 0.12f && (b < 0 || sc[i] > sc[b])) b = i;
        for (int i = 0; i < n; i++) if (b >= 0 && hd(hsv[i][0], hsv[a][0]) > 50 && hd(hsv[i][0], hsv[b][0]) > 50 && sc[i] > 0.12f && (c < 0 || sc[i] > sc[c])) c = i;
        c1 = vivid(hsv[a], 0.55f);
        float[] hb = b >= 0 ? hsv[b] : new float[]{(hsv[a][0] + 150f) % 360f, 0.8f, 1f};
        float[] hc = c >= 0 ? hsv[c] : new float[]{(hsv[a][0] + 210f) % 360f, 0.8f, 1f};
        c2 = vivid(hb, 0.7f);
        c3 = vivid(hc, 0.7f);
    }

    private static float hd(float x, float y) { float d = Math.abs(x - y) % 360f; return d > 180f ? 360f - d : d; }

    private static int vivid(float[] hsv, float minS) {
        return android.graphics.Color.HSVToColor(new float[]{hsv[0], Math.max(hsv[1], minS), Math.max(hsv[2], 0.92f)});
    }

    /** Kullanıcının seçtiği arka plan fotoğrafı (boşsa bulanık aynalı kapak). */
    public void setBackgroundPhoto(Bitmap b) { bg = b; invalidate(); }

    private void feed() {
        Player pr = Player.get(getContext());
        File cf = pr.current();
        Wave.Result r = cf == null ? null : Wave.cached(cf);
        if (r != null && r.spec != null && pr.isPlaying()) r.at(pr.vizPos() + 35, spec);
        else if (Viz.live && pr.isPlaying()) System.arraycopy(Viz.raw, 0, spec, 0, Viz.N);
        else java.util.Arrays.fill(spec, 0f);
        for (int i = 0; i < Viz.N; i++) {
            float v = Math.max(0f, Math.min(1f, spec[i]));
            sm[i] += (v - sm[i]) * (v > sm[i] ? 0.6f : 0.13f);
        }
        float b = 0, m = 0, h = 0;
        for (int i = 0; i < 5; i++) b += sm[i];
        for (int i = 5; i < 17; i++) m += sm[i];
        for (int i = 17; i < Viz.N; i++) h += sm[i];
        bass = b / 5f; mid = m / 12f; hi = h / (Viz.N - 17);
        // yalnızca bas vuruşunda tepki: ortalamanın belirgin üstüne çıkan ani artış = vuruş
        avg += (bass - avg) * 0.03f;
        boolean beat = bass > avg * 1.3f + 0.06f && bass - prevBass > 0.04f && punch < 0.6f;
        if (beat) punch = Math.min(1f, 0.55f + bass);
        else punch *= 0.86f;
        if (!Player.get(getContext()).isPlaying()) punch *= 0.7f;
        kick = punch;
        shake = beat ? 1f : shake * 0.80f;
        prevBass = bass;
    }

    @Override protected void onDraw(Canvas cv) {
        float w = getWidth(), h = getHeight();
        if (w <= 0) return;
        feed();
        t += 0.016f;
        float cx = w / 2f, cy = h / 2f, S = Math.min(w, h);
        cv.drawColor(0xFF0C0C12);
        // ---- arka plan
        float zoom = 1.08f + 0.10f * kick;
        float ox = (float) Math.sin(t * 40f) * shake * Theme.dp(3), oy = (float) Math.cos(t * 55f) * shake * Theme.dp(3);
        if (bg != null) {
            drawFill(cv, bg, w, h, zoom, ox, oy, false);
            cv.drawColor(0x33000000);
        } else if (small != null) {
            drawFill(cv, small, w, h, 1.6f + 0.3f * kick, ox, oy, true);
            cv.drawColor(0x66000000);
        }
        // ---- parlak noktalar (bokeh)
        for (int i = 0; i < px.length; i++) {
            py[i] -= ps[i] * (0.5f + punch * 3f);
            px[i] += (float) Math.sin(t * 0.7f + i) * 0.0004f;
            if (py[i] < -0.05f) { py[i] = 1.05f; px[i] = (float) Math.random(); }
            float rr = S * (0.004f + 0.012f * pz[i]) * (1f + 0.5f * punch);
            float tw = 0.45f + 0.55f * (float) Math.abs(Math.sin(t * 1.4f + i * 2.1f));
            sp.setColor(0xFFFFFFFF);
            sp.setAlpha((int) (210 * tw * pz[i]));
            cv.drawCircle(px[i] * w, py[i] * h, rr, sp);
            if (pz[i] > 0.75f) { sp.setAlpha((int) (40 * tw)); cv.drawCircle(px[i] * w, py[i] * h, rr * 2.6f, sp); }
        }
        // ---- halka: her noktanın yarıçapı müziğin ilgili bandına göre
        float rc = S * 0.215f * (1f + 0.10f * kick);
        for (int i = 0; i < N; i++) {
            float tt = i / (float) N;
            float m2 = tt < 0.5f ? tt * 2f : (1f - tt) * 2f;   // sol-sağ simetrik
            int band = Math.min(Viz.N - 1, 1 + (int) (m2 * Viz.N * 0.55f));
            float v = sm[band] * 0.7f + sm[Math.min(Viz.N - 1, band + 1)] * 0.3f;
            if (style == 4) rad[i] = 1.05f + punch * (0.04f + 0.26f * v);
            else {
                // bas vuruşunda halkanın üst köşelerinden iki sivri "kulak" fırlar, sonra hızla söner
                float deg = i * 360f / N;              // 0 = yukarı
                float dl = Math.abs(((deg - 40f + 540f) % 360f) - 180f);   // sol kulak (-40°)
                float dr = Math.abs(((deg + 40f + 540f) % 360f) - 180f);   // sağ kulak (+40°)
                float e = Math.max(0f, 1f - dl / 15f);
                e = Math.max(e, Math.max(0f, 1f - dr / 15f));
                rad[i] = 1.04f + punch * (0.02f * v + e * (0.16f + 0.22f * bass));
            }
        }
        for (int i = 0; i < N; i++) radS[i] = (rad[(i + N - 1) % N] + rad[i] * 2f + rad[(i + 1) % N]) / 4f;
        if (style == 0 || style == 4) {
            buildBlob(cx, cy, rc, 0f, 0f);
            float d = Theme.dp(1.2f) + Theme.dp(4.5f) * kick;
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(Theme.dp(2.2f) + Theme.dp(3f) * kick);
            p.setColor(c2); p.setAlpha(235);
            cv.save(); cv.translate(d, d * 0.4f); cv.drawPath(blob, p); cv.restore();
            p.setColor(c3); p.setAlpha(235);
            cv.save(); cv.translate(-d, -d * 0.4f); cv.drawPath(blob, p); cv.restore();
            p.setColor(0xFFFFFFFF); p.setAlpha(170);
            cv.save(); cv.translate(0, -d); cv.drawPath(blob, p); cv.restore();
            p.setStyle(Paint.Style.FILL);
            p.setColor(c1); p.setAlpha(255);
            cv.drawPath(blob, p);
        } else if (style == 1) {
            // dairesel çubuklar: her çubuk kendi bandını izler, vuruşta uzar
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeCap(Paint.Cap.ROUND);
            int bars = 96;
            p.setStrokeWidth(Math.max(Theme.dp(2f), (float) (2 * Math.PI * rc / bars) * 0.55f));
            rot += 0.0015f + 0.01f * punch;
            for (int i = 0; i < bars; i++) {
                float tt = i / (float) bars;
                float m2 = tt < 0.5f ? tt * 2f : (1f - tt) * 2f;
                int band = Math.min(Viz.N - 1, (int) (m2 * Viz.N * 0.6f));
                float v = sm[band];
                float len = S * (0.012f + 0.16f * v * (0.35f + 0.65f * punch + 0.3f * bass));
                double ang = rot + tt * 2 * Math.PI;
                float cs = (float) Math.cos(ang), sn = (float) Math.sin(ang);
                float r0 = rc * 1.08f;
                p.setColor((i & 1) == 0 ? c2 : c3);
                p.setAlpha(225);
                cv.drawLine(cx + cs * r0, cy + sn * r0, cx + cs * (r0 + len), cy + sn * (r0 + len), p);
            }
            p.setColor(c1); p.setAlpha(255); p.setStrokeWidth(Theme.dp(2.5f));
            cv.drawCircle(cx, cy, rc * 1.03f, p);
            p.setStyle(Paint.Style.FILL);
        } else if (style == 2) {
            // şok dalgası: her bas vuruşunda halka dışarı yayılır
            if (shake > 0.99f) for (int i = 0; i < rp.length; i++) if (rp[i] <= 0f) { rp[i] = 1.02f; break; }
            p.setStyle(Paint.Style.STROKE);
            for (int i = 0; i < rp.length; i++) {
                if (rp[i] <= 0f) continue;
                rp[i] += 0.012f + (rp[i] - 1f) * 0.05f;
                float f = (rp[i] - 1f) / 1.3f;
                if (f >= 1f) { rp[i] = 0f; continue; }
                p.setStrokeWidth(Theme.dp(4f) * (1f - f) + Theme.dp(1f));
                p.setColor(i % 2 == 0 ? c2 : c3);
                p.setAlpha((int) (230 * (1f - f)));
                cv.drawCircle(cx, cy, rc * rp[i], p);
                p.setColor(0xFFFFFFFF); p.setAlpha((int) (120 * (1f - f)));
                cv.drawCircle(cx, cy, rc * (rp[i] - 0.04f), p);
            }
            p.setStrokeWidth(Theme.dp(3f) + Theme.dp(3f) * kick); p.setColor(c1); p.setAlpha(255);
            cv.drawCircle(cx, cy, rc * (1.04f + 0.05f * kick), p);
            p.setStyle(Paint.Style.FILL);
        } else {
            // ışınlar: dönen ışık huzmeleri, vuruşta parlar
            rot += 0.004f + 0.02f * punch;
            int rays = 14;
            float R = Math.max(w, h);
            p.setStyle(Paint.Style.FILL);
            for (int i = 0; i < rays; i++) {
                double a0 = rot + i * 2 * Math.PI / rays, wid = 0.07 + 0.06 * punch;
                blob.reset();
                blob.moveTo(cx, cy);
                blob.lineTo(cx + (float) Math.cos(a0 - wid) * R, cy + (float) Math.sin(a0 - wid) * R);
                blob.lineTo(cx + (float) Math.cos(a0 + wid) * R, cy + (float) Math.sin(a0 + wid) * R);
                blob.close();
                p.setColor((i & 1) == 0 ? c2 : c3);
                p.setAlpha((int) (30 + 90 * punch));
                cv.drawPath(blob, p);
            }
            p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(Theme.dp(3f) + Theme.dp(3f) * kick);
            p.setColor(c1); p.setAlpha(255);
            cv.drawCircle(cx, cy, rc * (1.03f + 0.06f * kick), p);
            p.setStyle(Paint.Style.FILL);
        }
        // ---- logo (albüm kapağı)
        float rl = rc * 0.95f;
        if (cover != null) {
            rf.set(cx - rl, cy - rl, cx + rl, cy + rl);
            src.set(0, 0, cover.getWidth(), cover.getHeight());
            circ.reset();
            circ.addCircle(cx, cy, rl, Path.Direction.CW);
            cv.save();
            cv.clipPath(circ);
            cv.drawBitmap(cover, src, rf, p);
            cv.restore();
        } else {
            p.setColor(0xFF1A1A22); cv.drawCircle(cx, cy, rl, p);
        }
        if (isShown()) postInvalidateOnAnimation();
    }

    private void drawFill(Canvas cv, Bitmap b, float w, float h, float zoom, float ox, float oy, boolean mirror) {
        src.set(0, 0, b.getWidth(), b.getHeight());
        float bw = b.getWidth(), bh = b.getHeight();
        float sc = Math.max(w / bw, h / bh) * zoom;
        float dw = bw * sc, dh = bh * sc;
        rf.set((w - dw) / 2f + ox, (h - dh) / 2f + oy, (w + dw) / 2f + ox, (h + dh) / 2f + oy);
        if (!mirror) { cv.drawBitmap(b, src, rf, p); return; }
        cv.save(); cv.clipRect(0, 0, w / 2f, h); cv.drawBitmap(b, src, rf, p); cv.restore();
        cv.save(); cv.clipRect(w / 2f, 0, w, h); cv.scale(-1f, 1f, w / 2f, h / 2f); cv.drawBitmap(b, src, rf, p); cv.restore();
    }

    private void buildBlob(float cx, float cy, float rc, float ox, float oy) {
        blob.reset();
        float[] xs = new float[N], ys = new float[N];
        for (int i = 0; i < N; i++) {
            double a = -Math.PI / 2 + i * 2 * Math.PI / N;
            float r = rc * radS[i];
            xs[i] = cx + ox + (float) Math.cos(a) * r;
            ys[i] = cy + oy + (float) Math.sin(a) * r;
        }
        blob.moveTo((xs[0] + xs[N - 1]) / 2f, (ys[0] + ys[N - 1]) / 2f);
        for (int i = 0; i < N; i++) {
            int j = (i + 1) % N;
            blob.quadTo(xs[i], ys[i], (xs[i] + xs[j]) / 2f, (ys[i] + ys[j]) / 2f);
        }
        blob.close();
    }
}
