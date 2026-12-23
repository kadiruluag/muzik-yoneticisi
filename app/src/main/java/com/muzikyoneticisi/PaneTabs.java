package com.muzikyoneticisi;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.os.Handler;
import android.os.Looper;
import android.text.TextPaint;
import android.text.TextUtils;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;

/**
 * A / B panel şeridi: parmağı izleyen, kayarken sıvı gibi uzayıp kısalan ışıklı bir kapsül.
 * Pager’ın konumunu (0..1) canlı izler; üstüne dokununca ya da sağa-sola sürükleyince panel değişir.
 */
public class PaneTabs extends View {
    public interface Listener { void onSelect(int idx); void onLong(int idx); }

    private final Paint track = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint rim = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint thumb = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint glow = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint badge = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final TextPaint letter = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final TextPaint name = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final RectF r = new RectF();
    private final String[] names = {"", ""};
    private float pos;
    private Listener listener;
    private final Handler h = new Handler(Looper.getMainLooper());
    private float downX, downY;
    private boolean consumed;
    private final int slop;
    private final Runnable longRun = () -> {
        consumed = true;
        performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS);
        if (listener != null) listener.onLong(downX < getWidth() / 2f ? 0 : 1);
    };

    public PaneTabs(Context c) {
        super(c);
        slop = ViewConfiguration.get(c).getScaledTouchSlop();
        rim.setStyle(Paint.Style.STROKE);
        rim.setStrokeWidth(Theme.dp(1));
        letter.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        letter.setTextSize(Theme.dp(11));
        letter.setTextAlign(Paint.Align.CENTER);
        name.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        name.setTextSize(Theme.dp(13));
    }

    public void setListener(Listener l) { listener = l; }

    public void setNames(String a, String b) {
        if (a.equals(names[0]) && b.equals(names[1])) return;
        names[0] = a; names[1] = b;
        invalidate();
    }

    public void setPos(float p) { pos = p; invalidate(); }

    @Override protected void onMeasure(int wm, int hm) {
        setMeasuredDimension(MeasureSpec.getSize(wm), Theme.dp(46));
    }

    private static int lerp(int a, int b, float t) {
        t = Math.max(0f, Math.min(1f, t));
        int aa = (int) (((a >>> 24) & 255) + (((b >>> 24) & 255) - ((a >>> 24) & 255)) * t);
        int rr = (int) (((a >> 16) & 255) + (((b >> 16) & 255) - ((a >> 16) & 255)) * t);
        int gg = (int) (((a >> 8) & 255) + (((b >> 8) & 255) - ((a >> 8) & 255)) * t);
        int bb = (int) ((a & 255) + ((b & 255) - (a & 255)) * t);
        return (aa << 24) | (rr << 16) | (gg << 8) | bb;
    }

    @Override protected void onDraw(Canvas cv) {
        final float w = getWidth(), hh = getHeight();
        final float pad = Theme.dp(4);
        final float segW = (w - 2 * pad) / 2f;
        final float thumbH = hh - 2 * pad;

        // zemin
        track.setColor(Theme.SURFACE2);
        r.set(0, 0, w, hh);
        cv.drawRoundRect(r, hh / 2, hh / 2, track);
        rim.setColor(lerp(0x00000000, Theme.TEXT3, 0.35f));
        r.set(rim.getStrokeWidth() / 2, rim.getStrokeWidth() / 2, w - rim.getStrokeWidth() / 2, hh - rim.getStrokeWidth() / 2);
        cv.drawRoundRect(r, hh / 2, hh / 2, rim);

        // kapsül: kayarken uzar (sıvı etkisi)
        final float p = Math.max(0f, Math.min(1f, pos));
        final float stretch = 1f + 0.26f * (float) Math.sin(Math.PI * p);
        final float tw = segW * stretch;
        final float center = pad + segW * (0.5f + pos);
        float left = center - tw / 2f, right = center + tw / 2f;
        left = Math.max(pad * 0.5f, left);
        right = Math.min(w - pad * 0.5f, right);
        for (int k = 3; k >= 1; k--) {
            glow.setColor(lerp(0x00000000, Theme.ACCENT, 0.10f * (4 - k) / 3f));
            r.set(left - Theme.dp(2.5f) * k, pad - Theme.dp(2.5f) * k, right + Theme.dp(2.5f) * k, pad + thumbH + Theme.dp(2.5f) * k);
            cv.drawRoundRect(r, thumbH, thumbH, glow);
        }
        thumb.setShader(new LinearGradient(left, 0, right, 0, Theme.ACCENT, Theme.ACCENT2, Shader.TileMode.CLAMP));
        r.set(left, pad, right, pad + thumbH);
        cv.drawRoundRect(r, thumbH / 2, thumbH / 2, thumb);
        // üst parlama
        thumb.setShader(null);
        thumb.setColor(0x26FFFFFF);
        r.set(left + thumbH / 3, pad + Theme.dp(2), right - thumbH / 3, pad + thumbH * 0.46f);
        cv.drawRoundRect(r, thumbH, thumbH, thumb);

        // etiketler
        final float bd = Theme.dp(22);
        final float gap = Theme.dp(8);
        for (int i = 0; i < 2; i++) {
            final float t = 1f - Math.min(1f, Math.abs(pos - i));
            final float cx = pad + segW * (i + 0.5f);
            final float avail = segW - bd - gap - Theme.dp(16);
            name.setColor(lerp(Theme.TEXT2, 0xFFFFFFFF, t));
            CharSequence txt = TextUtils.ellipsize(names[i], name, Math.max(10, avail), TextUtils.TruncateAt.MIDDLE);
            float tw2 = name.measureText(txt, 0, txt.length());
            float group = bd + gap + tw2;
            float x0 = cx - group / 2f;
            // rozet
            badge.setColor(lerp(lerp(0x00000000, Theme.TEXT3, 0.30f), 0x55FFFFFF, t));
            cv.drawCircle(x0 + bd / 2, hh / 2, bd / 2, badge);
            letter.setColor(lerp(Theme.TEXT2, 0xFFFFFFFF, t));
            cv.drawText(i == 0 ? "A" : "B", x0 + bd / 2, hh / 2 - (letter.descent() + letter.ascent()) / 2, letter);
            cv.drawText(txt, 0, txt.length(), x0 + bd + gap, hh / 2 - (name.descent() + name.ascent()) / 2, name);
        }
    }

    @Override public boolean onTouchEvent(MotionEvent e) {
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                downX = e.getX(); downY = e.getY(); consumed = false;
                h.postDelayed(longRun, 450);
                getParent().requestDisallowInterceptTouchEvent(true);
                return true;
            case MotionEvent.ACTION_MOVE:
                if (Math.abs(e.getX() - downX) > slop || Math.abs(e.getY() - downY) > slop) h.removeCallbacks(longRun);
                return true;
            case MotionEvent.ACTION_UP: {
                h.removeCallbacks(longRun);
                if (consumed) return true;
                float dx = e.getX() - downX;
                int target;
                if (Math.abs(dx) > Theme.dp(24)) target = dx < 0 ? 1 : 0;
                else target = e.getX() < getWidth() / 2f ? 0 : 1;
                if (listener != null) listener.onSelect(target);
                return true;
            }
            case MotionEvent.ACTION_CANCEL:
                h.removeCallbacks(longRun);
                return true;
            default: return true;
        }
    }
}
