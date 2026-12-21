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
    private Bitmap cover, tiny;
    private final float[] ring = new float[4];

    public VizView(Context c) {
        super(c);
        pl = Player.get(c);
    }

    public void setStyle(int s) { style = Math.max(1, s); invalidate(); }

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
        boolean playing = pl.isPlaying();
        if (!Viz.live) Viz.fake(now, playing);
        float bs = 0;
        for (int i = 0; i < Viz.N; i++) {
            float t = playing || Viz.live ? Viz.raw[i] : 0f;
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
        if (style == 2) speaker(c, w, h, now); else bars(c, w, h);
        postInvalidateOnAnimation();
    }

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
