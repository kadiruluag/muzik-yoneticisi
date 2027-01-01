package com.muzikyoneticisi;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.GestureDetector;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;
import android.view.View;

/** Yakınlaştırılabilir görüntü: sıkıştırarak zoom, sürükleme, çift dokunma, kenarda kaydırınca sayfa/foto değişimi,
 *  durulunca keskin "bindirme" (PDF'te sayfayı, fotoğrafta bölgeyi tam çözünürlükte yeniden çizdirir). */
public final class ZoomImageView extends View {
    public interface Listener {
        void onTap();
        void onSwipe(int dir);          // -1 önceki, +1 sonraki
        void onSettled();               // hareket durulunca (keskin bindirme için)
    }

    private Bitmap bmp, overlay;
    private final RectF overlayBase = new RectF();
    private final Matrix m = new Matrix();
    private final Paint paint = new Paint(Paint.FILTER_BITMAP_FLAG | Paint.ANTI_ALIAS_FLAG);
    private float minScale = 1f, maxScale = 6f;
    private final float[] v = new float[9];
    private final ScaleGestureDetector sgd;
    private final GestureDetector gd;
    private Listener listener;
    private ValueAnimator zoomAnim;
    private boolean scaling;
    private final Runnable settle = new Runnable() { @Override public void run() { if (listener != null) listener.onSettled(); } };
    private boolean swipeEnabled = true;
    private float maxZoomFactor = 6f;

    public ZoomImageView(Context c) {
        super(c);
        sgd = new ScaleGestureDetector(c, new ScaleGestureDetector.SimpleOnScaleGestureListener() {
            @Override public boolean onScaleBegin(ScaleGestureDetector d) { scaling = true; cancelAnim(); return true; }
            @Override public boolean onScale(ScaleGestureDetector d) {
                float s = scale(), f = d.getScaleFactor();
                float ns = Math.max(minScale * 0.85f, Math.min(maxScale * 1.2f, s * f));
                m.postScale(ns / s, ns / s, d.getFocusX(), d.getFocusY());
                changed(false);
                return true;
            }
            @Override public void onScaleEnd(ScaleGestureDetector d) {
                scaling = false;
                float s = scale();
                if (s < minScale) animateTo(minScale, getWidth() / 2f, getHeight() / 2f);
                else if (s > maxScale) animateTo(maxScale, getWidth() / 2f, getHeight() / 2f);
                else fixTrans();
                changed(true);
            }
        });
        gd = new GestureDetector(c, new GestureDetector.SimpleOnGestureListener() {
            @Override public boolean onDown(MotionEvent e) { cancelAnim(); return true; }
            @Override public boolean onScroll(MotionEvent a, MotionEvent b, float dx, float dy) {
                if (scaling || bmp == null) return true;
                m.postTranslate(-dx, -dy);
                fixTrans();
                changed(true);
                return true;
            }
            @Override public boolean onFling(MotionEvent a, MotionEvent b, float vx, float vy) {
                if (bmp == null || listener == null || !swipeEnabled) return false;
                if (Math.abs(vx) < 900 || Math.abs(vx) < Math.abs(vy) * 1.4f) return false;
                RectF r = rect();
                boolean atLeft = r.left >= -2, atRight = r.right <= getWidth() + 2;
                if (vx > 0 && atLeft) { listener.onSwipe(-1); return true; }
                if (vx < 0 && atRight) { listener.onSwipe(1); return true; }
                return false;
            }
            @Override public boolean onDoubleTap(MotionEvent e) {
                if (bmp == null) return true;
                if (scale() > minScale * 1.3f) animateTo(minScale, e.getX(), e.getY());
                else animateTo(Math.min(maxScale, minScale * 2.6f), e.getX(), e.getY());
                return true;
            }
            @Override public boolean onSingleTapConfirmed(MotionEvent e) { if (listener != null) listener.onTap(); return true; }
        });
    }

    public void setListener(Listener l) { listener = l; }
    public void setInvert(boolean on) {
        paint.setColorFilter(on ? new ColorMatrixColorFilter(new ColorMatrix(new float[]{
                -1, 0, 0, 0, 255, 0, -1, 0, 0, 255, 0, 0, -1, 0, 255, 0, 0, 0, 1, 0})) : null);
        invalidate();
    }
    public void setMaxZoom(float f) { maxZoomFactor = f; }
    public Bitmap bitmap() { return bmp; }
    public float scaleNow() { return scale(); }
    public float zoom() { return minScale <= 0 ? 1f : scale() / minScale; }

    /** keepZoom=true: aynı boyutlu yeni çözünürlükte bitmap gelirse görünümü korur. */
    public void setBitmap(Bitmap b) {
        bmp = b;
        overlay = null;
        cancelAnim();
        fit();
        invalidate();
    }

    public void setOverlay(Bitmap o, RectF baseRect) {
        overlay = o;
        if (baseRect != null) overlayBase.set(baseRect);
        invalidate();
    }
    public void clearOverlay() { overlay = null; invalidate(); }

    /** Şu an ekranda görünen bölge, bitmap koordinatlarında. */
    public RectF visibleBase() {
        if (bmp == null) return new RectF();
        Matrix inv = new Matrix();
        if (!m.invert(inv)) return new RectF();
        RectF r = new RectF(0, 0, getWidth(), getHeight());
        inv.mapRect(r);
        r.intersect(0, 0, bmp.getWidth(), bmp.getHeight());
        return r;
    }

    public Matrix matrix() { return m; }

    private void fit() {
        if (bmp == null || getWidth() == 0 || getHeight() == 0) return;
        float s = Math.min(getWidth() / (float) bmp.getWidth(), getHeight() / (float) bmp.getHeight());
        minScale = s;
        maxScale = s * maxZoomFactor;
        m.reset();
        m.postScale(s, s);
        m.postTranslate((getWidth() - bmp.getWidth() * s) / 2f, (getHeight() - bmp.getHeight() * s) / 2f);
    }

    @Override protected void onSizeChanged(int w, int h, int ow, int oh) { fit(); }

    private float scale() { m.getValues(v); return v[Matrix.MSCALE_X]; }

    private RectF rect() {
        RectF r = new RectF(0, 0, bmp == null ? 0 : bmp.getWidth(), bmp == null ? 0 : bmp.getHeight());
        m.mapRect(r);
        return r;
    }

    private void fixTrans() {
        if (bmp == null) return;
        RectF r = rect();
        float dx = 0, dy = 0, W = getWidth(), H = getHeight();
        if (r.width() <= W) dx = (W - r.width()) / 2f - r.left; else if (r.left > 0) dx = -r.left; else if (r.right < W) dx = W - r.right;
        if (r.height() <= H) dy = (H - r.height()) / 2f - r.top; else if (r.top > 0) dy = -r.top; else if (r.bottom < H) dy = H - r.bottom;
        m.postTranslate(dx, dy);
    }

    private void changed(boolean schedule) {
        invalidate();
        removeCallbacks(settle);
        if (schedule) postDelayed(settle, 260);
    }

    private void cancelAnim() { if (zoomAnim != null) { zoomAnim.cancel(); zoomAnim = null; } }

    private void animateTo(float target, float fx, float fy) {
        cancelAnim();
        final float start = scale();
        zoomAnim = ValueAnimator.ofFloat(0f, 1f);
        zoomAnim.setDuration(Anim.dur(200));
        zoomAnim.addUpdateListener(a -> {
            float t = (Float) a.getAnimatedValue();
            float want = start + (target - start) * t;
            float s = scale();
            m.postScale(want / s, want / s, fx, fy);
            fixTrans();
            invalidate();
        });
        zoomAnim.addListener(new android.animation.AnimatorListenerAdapter() {
            @Override public void onAnimationEnd(android.animation.Animator a) { changed(true); }
        });
        zoomAnim.start();
    }

    @Override protected void onDraw(Canvas c) {
        if (bmp == null) return;
        c.drawBitmap(bmp, m, paint);
        if (overlay != null) {
            RectF r = new RectF(overlayBase);
            m.mapRect(r);
            c.drawBitmap(overlay, null, r, paint);
        }
    }

    @Override public boolean onTouchEvent(MotionEvent e) {
        sgd.onTouchEvent(e);
        gd.onTouchEvent(e);
        if (e.getActionMasked() == MotionEvent.ACTION_DOWN) getParent().requestDisallowInterceptTouchEvent(true);
        return true;
    }
}
