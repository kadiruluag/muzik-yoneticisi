package com.muzikyoneticisi;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.MotionEvent;
import android.view.View;

/** Dalga biçimi üzerinde başlangıç ve bitiş tutamaçlarıyla aralık seçimi. */
public class CutView extends View {
    public interface Listener { void onRange(float s, float e, boolean user); void onSeek(float pos); }

    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rf = new RectF();
    private float[] peaks;
    private float s = 0f, e = 1f, play = -1f;
    private int drag = 0;   // 1 başlangıç, 2 bitiş, 3 bütün aralık
    private float dragOff;
    private Listener l;

    public CutView(Context c) { super(c); }

    public void listener(Listener x) { l = x; }
    public void setPeaks(float[] pk) { peaks = pk; invalidate(); }
    public float start() { return s; }
    public float end() { return e; }
    public void setRange(float a, float b) { s = Math.max(0, Math.min(1, a)); e = Math.max(s, Math.min(1, b)); invalidate(); }
    public void setPlay(float f) { play = f; invalidate(); }

    @Override
    protected void onDraw(Canvas c) {
        int w = getWidth(), h = getHeight();
        float pad = Theme.dp(16), cw = w - pad * 2, mid = h / 2f;
        p.setStyle(Paint.Style.FILL);
        p.setColor(Theme.SURFACE);
        rf.set(0, 0, w, h);
        c.drawRoundRect(rf, Theme.dp(16), Theme.dp(16), p);
        int n = peaks == null ? 120 : peaks.length;
        float step = cw / n, bw = Math.max(Theme.dp(1.5f), step * 0.62f);
        for (int i = 0; i < n; i++) {
            float f = (i + 0.5f) / n;
            float a = peaks == null ? 0.15f : Math.max(0.04f, peaks[i]);
            boolean in = f >= s && f <= e;
            p.setColor(in ? Theme.ACCENT : Theme.TEXT3);
            p.setAlpha(in ? 255 : 110);
            float x = pad + f * cw - bw / 2, hh = a * (h * 0.40f);
            rf.set(x, mid - hh, x + bw, mid + hh);
            c.drawRoundRect(rf, bw / 2, bw / 2, p);
        }
        p.setAlpha(255);
        // seçili alanın dışını hafif karart
        p.setColor(0x66000000);
        c.drawRect(pad, Theme.dp(8), pad + s * cw, h - Theme.dp(8), p);
        c.drawRect(pad + e * cw, Theme.dp(8), pad + cw, h - Theme.dp(8), p);
        // tutamaçlar
        p.setColor(Theme.ACCENT2);
        float xs = pad + s * cw, xe = pad + e * cw;
        c.drawRect(xs - Theme.dp(1.5f), Theme.dp(8), xs + Theme.dp(1.5f), h - Theme.dp(8), p);
        c.drawRect(xe - Theme.dp(1.5f), Theme.dp(8), xe + Theme.dp(1.5f), h - Theme.dp(8), p);
        c.drawCircle(xs, Theme.dp(12), Theme.dp(9), p);
        c.drawCircle(xe, h - Theme.dp(12), Theme.dp(9), p);
        if (play >= 0f) {
            p.setColor(0xFFFFFFFF);
            float xp = pad + play * cw;
            c.drawRect(xp - Theme.dp(1), Theme.dp(4), xp + Theme.dp(1), h - Theme.dp(4), p);
        }
    }

    @Override
    public boolean onTouchEvent(MotionEvent ev) {
        float pad = Theme.dp(16), cw = getWidth() - pad * 2;
        float f = Math.max(0f, Math.min(1f, (ev.getX() - pad) / cw));
        float slop = Theme.dp(30) / cw;
        switch (ev.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                getParent().requestDisallowInterceptTouchEvent(true);
                float ds = Math.abs(f - s), de = Math.abs(f - e);
                if (ds <= slop && ds <= de) drag = 1;
                else if (de <= slop) drag = 2;
                else if (f > s && f < e) { drag = 3; dragOff = f - s; }
                else { drag = 0; if (l != null) l.onSeek(f); }
                return true;
            case MotionEvent.ACTION_MOVE:
                if (drag == 1) s = Math.min(f, e - 0.002f);
                else if (drag == 2) e = Math.max(f, s + 0.002f);
                else if (drag == 3) {
                    float len = e - s, ns = Math.max(0f, Math.min(1f - len, f - dragOff));
                    s = ns; e = ns + len;
                } else return true;
                invalidate();
                if (l != null) l.onRange(s, e, true);
                return true;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                if (drag == 3 && Math.abs(f - (s + dragOff)) < 0.002f && l != null) l.onSeek(f);
                drag = 0;
                return true;
        }
        return true;
    }
}
