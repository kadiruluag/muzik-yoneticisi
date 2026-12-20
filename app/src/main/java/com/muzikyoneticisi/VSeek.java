package com.muzikyoneticisi;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.MotionEvent;
import android.view.View;

/** Dikey arama çubuğu: üst = başlangıç, alt = bitiş. 0..1000. */
public class VSeek extends View {
    public interface Listener {
        void onChange(int progress, boolean fromUser);
        void onStart();
        void onStop(int progress);
    }

    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF r = new RectF();
    private int progress;
    private boolean touching;
    private Listener l;

    public VSeek(Context c) { super(c); }

    public void setListener(Listener l) { this.l = l; }
    public int getProgress() { return progress; }
    public void setProgress(int v) { progress = Math.max(0, Math.min(1000, v)); invalidate(); }

    @Override
    protected void onDraw(Canvas c) {
        float w = getWidth(), h = getHeight(), pad = Theme.dp(12);
        float cx = w / 2f, tw = Theme.dp(4), top = pad, bot = h - pad;
        if (bot <= top) return;
        p.setStyle(Paint.Style.FILL);
        p.setColor(Theme.SURFACE3);
        r.set(cx - tw / 2, top, cx + tw / 2, bot);
        c.drawRoundRect(r, tw, tw, p);
        float y = top + (bot - top) * progress / 1000f;
        p.setColor(Theme.ACCENT);
        r.set(cx - tw / 2, top, cx + tw / 2, y);
        c.drawRoundRect(r, tw, tw, p);
        c.drawCircle(cx, y, Theme.dp(touching ? 9 : 7), p);
    }

    private int fromY(float y) {
        float pad = Theme.dp(12), top = pad, bot = getHeight() - pad;
        return (int) (1000f * Math.max(0, Math.min(1, (y - top) / Math.max(1, bot - top))));
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                touching = true;
                getParent().requestDisallowInterceptTouchEvent(true);
                if (l != null) l.onStart();
                // fall through
            case MotionEvent.ACTION_MOVE:
                progress = fromY(e.getY());
                if (l != null) l.onChange(progress, true);
                invalidate();
                return true;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                touching = false;
                progress = fromY(e.getY());
                invalidate();
                if (l != null) l.onStop(progress);
                return true;
        }
        return true;
    }
}
