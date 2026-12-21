package com.muzikyoneticisi;

import android.content.Context;
import android.os.SystemClock;
import android.text.TextUtils;
import android.widget.TextView;

/** Sığmayan metni hızlıca sağa-sola kaydıran metin (AIMP tarzı). Etkin değilken ortadan kısaltır. */
public class MarqueeText extends TextView {
    private static final float SPEED_DP = 120f;   // saniyede dp
    private static final long PAUSE = 700;        // uçlarda bekleme (ms)

    private boolean active;
    private int max;
    private long t0, last;
    private float pos;
    private int dir = 1;
    private long waitUntil;

    private final Runnable step = new Runnable() {
        @Override public void run() {
            if (!active) return;
            long now = SystemClock.uptimeMillis();
            float dt = Math.min(50, now - last) / 1000f;
            last = now;
            if (now >= waitUntil) {
                pos += dir * SPEED_DP * Theme.dp(1) * dt;
                if (pos >= max) { pos = max; dir = -1; waitUntil = now + PAUSE; }
                else if (pos <= 0) { pos = 0; dir = 1; waitUntil = now + PAUSE; }
                setScrollX((int) pos);
            }
            postOnAnimation(this);
        }
    };

    public MarqueeText(Context c) {
        super(c);
        setSingleLine(true);
        setEllipsize(TextUtils.TruncateAt.MIDDLE);
    }

    /** Etkinse ve metin sığmıyorsa kayar; değilse kısaltılmış durur. */
    public void setActive(boolean on) {
        removeCallbacks(step);
        active = false;
        setScrollX(0);
        pos = 0; dir = 1;
        if (!on) {
            setEllipsize(TextUtils.TruncateAt.MIDDLE);
            return;
        }
        setEllipsize(null);
        post(() -> {
            int avail = getWidth() - getPaddingLeft() - getPaddingRight();
            float w = getPaint().measureText(getText().toString());
            if (avail <= 0 || w <= avail) { setEllipsize(TextUtils.TruncateAt.MIDDLE); return; }
            max = (int) (w - avail) + Theme.dp(8);
            active = true;
            last = SystemClock.uptimeMillis();
            waitUntil = last + PAUSE;
            postOnAnimation(step);
        });
    }

    @Override
    protected void onDetachedFromWindow() {
        active = false;
        removeCallbacks(step);
        super.onDetachedFromWindow();
    }
}
