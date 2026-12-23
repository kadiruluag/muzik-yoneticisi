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
        setMeasuredDimension(MeasureSpec.getSize(wm), Theme.dp(42));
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
        final float segW = w / 2f;
        final float baseY = hh - Theme.dp(3);

        // ince taban çizgisi
        track.setColor(lerp(0x00000000, Theme.TEXT3, 0.28f));
        r.set(0, baseY - Theme.dp(0.5f), w, baseY + Theme.dp(0.5f));
        cv.drawRect(r, track);

        final float avail = segW - Theme.dp(34);
        final float[] tx = new float[2], tws = new float[2];
        final CharSequence[] txt = new CharSequence[2];
        for (int i = 0; i < 2; i++) {
            final float t = 1f - Math.min(1f, Math.abs(pos - i));
            name.setColor(lerp(Theme.TEXT3, Theme.TEXT, t));
            name.setTextSize(Theme.dp(13.5f));
            txt[i] = TextUtils.ellipsize(names[i], name, Math.max(10, avail), TextUtils.TruncateAt.MIDDLE);
            tws[i] = name.measureText(txt[i], 0, txt[i].length());
            final float lw = Theme.dp(26);                       // klasör simgesi alanı
            final float group = lw + tws[i];
            tx[i] = segW * (i + 0.5f) - group / 2f;
            final int ic = lerp(Theme.TEXT3, Theme.ACCENT, t);
            final int isz = Theme.dp(18);
            IconDrawable fd = new IconDrawable(IconView.FOLDER, ic);
            final int top = (int) (hh / 2 - Theme.dp(2) - isz / 2f);
            fd.setBounds((int) tx[i], top, (int) tx[i] + isz, top + isz);
            fd.draw(cv);
            cv.drawText(txt[i], 0, txt[i].length(), tx[i] + lw, hh / 2 - Theme.dp(2) - (name.descent() + name.ascent()) / 2, name);
        }

        // kayan gösterge: iki etiketin arasında yumuşakça akar
        final float p = Math.max(0f, Math.min(1f, pos));
        final float l0 = tx[0], r0 = tx[0] + Theme.dp(26) + tws[0];
        final float l1 = tx[1], r1 = tx[1] + Theme.dp(26) + tws[1];
        // ön kenar arka kenardan hızlı ilerler (sıvı izlenimi)
        final float lead = (float) (1 - Math.pow(1 - p, 2));
        final float trail = p * p;
        final float left = l0 + (l1 - l0) * trail;
        final float right = r0 + (r1 - r0) * lead;
        thumb.setShader(new LinearGradient(left, 0, Math.max(left + 1, right), 0, Theme.ACCENT, Theme.ACCENT2, Shader.TileMode.CLAMP));
        r.set(left, baseY - Theme.dp(1.5f), right, baseY + Theme.dp(1.5f));
        cv.drawRoundRect(r, Theme.dp(2), Theme.dp(2), thumb);
        thumb.setShader(null);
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
