package com.muzikyoneticisi;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Rect;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.Looper;
import android.view.View;
import java.io.File;

/** Seçili Avee şablonunu çalan müziğe göre çizer. Çizim arka plan iş parçacığında yapılır. */
final class TemplateViewCpu extends View {
    private static HandlerThread thread;
    private static Handler bg;
    private static final int RW = 720, RH = 405;
    private static final float[] bands = new float[Viz.N];
    private static AveeScene cachedScene;
    private static String cachedName = "";
    private static float env, avg, peak = 0.3f;

    private final Handler ui = new Handler(Looper.getMainLooper());
    private final boolean fit;
    private final Paint bp = new Paint(Paint.FILTER_BITMAP_FLAG);
    private final Rect src = new Rect(), dst = new Rect();
    private final long t0 = System.nanoTime();
    private String want = "";
    private AveeScene scene;
    private volatile Bitmap front;
    private final Bitmap[] outs = new Bitmap[2];
    private int flip;
    private volatile boolean busy, running;
    private File lastFile;
    private final AveeScene.Frame frame = new AveeScene.Frame();
    private long lastTick;

    public TemplateViewCpu(Context c, boolean fit) {
        super(c);
        this.fit = fit;
    }

    private static synchronized Handler worker() {
        if (thread == null) { thread = new HandlerThread("tpl-render"); thread.start(); bg = new Handler(thread.getLooper()); }
        return bg;
    }

    public void setTemplate(String name) {
        want = name == null ? "" : name;
        scene = null; front = null;
        invalidate();
        if (want.isEmpty()) return;
        final String w = want;
        worker().post(() -> {
            AveeScene s = null;
            synchronized (TemplateViewCpu.class) {
                if (w.equals(cachedName) && cachedScene != null) s = cachedScene;
            }
            if (s == null) {
                try { s = new AveeScene(Templates.dir(getContext(), w), RW, RH); } catch (Throwable t) { s = null; }
                synchronized (TemplateViewCpu.class) { if (s != null) { cachedScene = s; cachedName = w; } }
            }
            final AveeScene fs = s;
            ui.post(() -> {
                if (!w.equals(want)) return;
                scene = fs;
                if (fs == null) Utils.toast(getContext(), "Şablon açılamadı");
                kick();
            });
        });
    }

    @Override protected void onAttachedToWindow() { super.onAttachedToWindow(); running = true; kick(); }
    @Override protected void onDetachedFromWindow() { running = false; ui.removeCallbacksAndMessages(null); android.view.Choreographer.getInstance().removeFrameCallback(vs); posted = false; super.onDetachedFromWindow(); }
    @Override protected void onVisibilityChanged(View v, int vis) { super.onVisibilityChanged(v, vis); if (vis == VISIBLE) kick(); }

    private boolean posted;
    private final android.view.Choreographer.FrameCallback vs = new android.view.Choreographer.FrameCallback() {
        @Override public void doFrame(long ns) { posted = false; tick.run(); }
    };

    private void kick() {
        if (running && scene != null && isShown() && !posted) {
            posted = true;
            android.view.Choreographer.getInstance().postFrameCallback(vs);
        }
    }

    private final Runnable tick = new Runnable() {
        @Override public void run() {
            if (!running || scene == null || !isShown()) return;
            long now = System.nanoTime();
            if (!busy) {
                gather();
                busy = true;
                final AveeScene s = scene;
                final AveeScene.Frame f = new AveeScene.Frame();
                f.t = frame.t; f.beat = frame.beat;
                System.arraycopy(frame.spec, 0, f.spec, 0, 128);
                worker().post(() -> {
                    try {
                        Bitmap r = s.render(f);
                        if (r != null) {
                            int k = flip ^ 1; flip = k;
                            if (outs[k] == null || outs[k].getWidth() != r.getWidth()) outs[k] = Bitmap.createBitmap(r.getWidth(), r.getHeight(), Bitmap.Config.ARGB_8888);
                            Canvas c = new Canvas(outs[k]);
                            c.drawColor(Color.BLACK);
                            c.drawBitmap(r, 0, 0, null);
                            front = outs[k];
                        }
                    } catch (Throwable ignored) { }
                    busy = false;
                    postInvalidate();
                });
            }
            lastTick = now;
            kick();
        }
    };

    /** Çalan şarkının spektrumunu ve bas vuruşunu okur. */
    private void gather() {
        frame.t = (System.nanoTime() - t0) / 1e9f;
        Player pl = Player.get(getContext());
        boolean have = false;
        if (pl.isPlaying() && pl.current() != null) {
            File f = pl.current();
            Wave.Result r = Wave.cached(f);
            if (r != null && r.spec != null) { r.at(pl.vizPos() + 35, bands); have = true; }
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

    @Override protected void onDraw(Canvas c) {
        c.drawColor(Color.BLACK);
        Bitmap b = front;
        if (b == null) return;
        int vw = getWidth(), vh = getHeight();
        src.set(0, 0, b.getWidth(), b.getHeight());
        if (fit) {
            float k = Math.min(vw / (float) b.getWidth(), vh / (float) b.getHeight());
            int dw = Math.round(b.getWidth() * k), dh = Math.round(b.getHeight() * k);
            dst.set((vw - dw) / 2, (vh - dh) / 2, (vw + dw) / 2, (vh + dh) / 2);
        } else {
            // ortadan kırp (küçük albüm kutusu)
            float k = Math.max(vw / (float) b.getWidth(), vh / (float) b.getHeight());
            int sw = Math.round(vw / k), sh = Math.round(vh / k);
            src.set((b.getWidth() - sw) / 2, (b.getHeight() - sh) / 2, (b.getWidth() + sw) / 2, (b.getHeight() + sh) / 2);
            dst.set(0, 0, vw, vh);
        }
        c.drawBitmap(b, src, dst, bp);
    }
}
