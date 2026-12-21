package com.muzikyoneticisi;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.MotionEvent;
import android.view.View;

/** SoundCloud tarzı dalga formu: çalınan kısım vurgulu, dokunup sürükleyerek ilerletilir, altta yansıma. */
public class WaveSeek extends View {
    public interface Listener {
        void onChange(int p, boolean user);
        void onStart();
        void onStop(int p);
    }

    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rf = new RectF();
    private float[] peaks;
    private int progress;
    private boolean touching;
    private Listener l;

    public WaveSeek(Context c) {
        super(c);
    }

    public void setListener(Listener l) { this.l = l; }
    public void setPeaks(float[] pk) { peaks = pk; invalidate(); }
    public int getProgress() { return progress; }

    public void setProgress(int v) {
        v = Math.max(0, Math.min(1000, v));
        if (v == progress) return;
        progress = v;
        invalidate();
    }

    private int fromX(float x) {
        float pad = Theme.dp(2);
        return (int) Math.max(0, Math.min(1000, (x - pad) / Math.max(1f, getWidth() - 2 * pad) * 1000f));
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                if (getParent() != null) getParent().requestDisallowInterceptTouchEvent(true);
                touching = true;
                if (l != null) l.onStart();
                progress = fromX(e.getX());
                if (l != null) l.onChange(progress, true);
                invalidate();
                return true;
            case MotionEvent.ACTION_MOVE:
                if (touching) {
                    progress = fromX(e.getX());
                    if (l != null) l.onChange(progress, true);
                    invalidate();
                }
                return true;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                if (touching) {
                    touching = false;
                    if (l != null) l.onStop(progress);
                }
                return true;
        }
        return super.onTouchEvent(e);
    }

    @Override
    protected void onDraw(Canvas c) {
        int w = getWidth(), h = getHeight();
        if (w == 0 || h == 0) return;
        float bw = Theme.dp(2.4f), gap = Theme.dp(1.4f), pad = Theme.dp(2);
        int n = (int) ((w - 2 * pad + gap) / (bw + gap));
        if (n < 8) return;
        float base = h * 0.68f;
        float done = progress / 1000f * n;
        for (int i = 0; i < n; i++) {
            float a;
            if (peaks == null) {
                a = 0.14f + 0.06f * (float) Math.sin(i * 0.9);
            } else {
                int s = (int) ((long) i * peaks.length / n), t = Math.max(s + 1, (int) ((long) (i + 1) * peaks.length / n));
                float mx = 0;
                for (int j = s; j < Math.min(t, peaks.length); j++) mx = Math.max(mx, peaks[j]);
                a = Math.max(0.06f, mx);
            }
            boolean played = i < done;
            int col = played ? Theme.ACCENT : Theme.TEXT3;
            float x = pad + i * (bw + gap);
            p.setColor(col);
            p.setAlpha(played ? 255 : 150);
            rf.set(x, base - a * base, x + bw, base);
            c.drawRoundRect(rf, bw / 2, bw / 2, p);
            p.setAlpha(played ? 100 : 55);
            rf.set(x, base + Theme.dp(1), x + bw, base + Theme.dp(1) + a * (h - base - Theme.dp(1)) * 0.9f);
            c.drawRoundRect(rf, bw / 2, bw / 2, p);
        }
    }
}
