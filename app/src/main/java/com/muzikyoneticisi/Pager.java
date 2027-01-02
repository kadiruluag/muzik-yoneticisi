package com.muzikyoneticisi;

import android.animation.ValueAnimator;
import android.content.Context;
import android.view.MotionEvent;
import android.view.VelocityTracker;
import android.view.View;
import android.view.ViewConfiguration;
import android.widget.FrameLayout;

/** İki sayfalı, parmakla sağa-sola kaydırılan yatay sayfalayıcı. */
public class Pager extends FrameLayout {
    public interface Listener { void onPage(int page); }

    private float pos;       // 0..1
    private int page;
    private float downX, downY, lastX;
    private boolean dragging;
    private final int slop;
    private VelocityTracker vt;
    private ValueAnimator anim;
    private Listener listener;

    public Pager(Context c) {
        super(c);
        slop = ViewConfiguration.get(c).getScaledTouchSlop();
    }

    public interface ScrollListener { void onScroll(float pos); }
    private ScrollListener scrollListener;
    public void setScrollListener(ScrollListener l) { scrollListener = l; }
    public void setListener(Listener l) { listener = l; }

    /** Yana kaydırma sayfa çevirmek yerine kenar çubuğunu taşır (paneller çubuktaki sekmelerden değişir). */
    public interface SideListener { void onDrag(float dx); void onEnd(float dx); }
    private SideListener side;
    public void setSideListener(SideListener l) { side = l; }
    public int page() { return page; }

    /** Listeler modu: true iken yana kaydırma panel değiştirmez, listeSwipe(+1/-1) çağrılır. */
    public java.util.function.BooleanSupplier listsActive;
    public java.util.function.IntConsumer listSwipe;
    private boolean lists() { return listsActive != null && listsActive.getAsBoolean(); }

    @Override
    protected void onLayout(boolean changed, int l, int t, int r, int b) {
        super.onLayout(changed, l, t, r, b);
        apply();
    }

    private void apply() {
        int w = getWidth();
        for (int i = 0; i < getChildCount(); i++) {
            View v = getChildAt(i);
            float d = i - pos;
            v.setTranslationX(d * w);
            if (Anim.style() == 0) {
                v.setRotationY(0f); v.setAlpha(1f); v.setScaleX(1f); v.setScaleY(1f);
                continue;
            }
            // yumuşak derinlik geçişi: paneller hafifçe eğilip küçülerek kayar
            float ad = Math.min(1f, Math.abs(d));
            v.setCameraDistance(getResources().getDisplayMetrics().density * 9000f);
            v.setPivotX(d < 0 ? w * 0.9f : w * 0.1f);
            v.setPivotY(getHeight() * 0.5f);
            v.setRotationY(16f * d);
            v.setScaleX(1f - 0.05f * ad);
            v.setScaleY(1f - 0.05f * ad);
            v.setAlpha(1f - 0.45f * ad);
        }
        if (scrollListener != null) scrollListener.onScroll(pos);
    }

    public void setPage(int p, boolean animate) {
        p = Math.max(0, Math.min(getChildCount() - 1, p));
        boolean changed = p != page;
        page = p;
        if (anim != null) anim.cancel();
        if (!animate || Anim.style() == 0) {
            pos = p;
            apply();
        } else {
            anim = ValueAnimator.ofFloat(pos, p);
            anim.setDuration(Anim.dur(110));   // hızlı geçiş
            anim.setInterpolator(new android.view.animation.DecelerateInterpolator(1.4f));
            anim.addUpdateListener(a -> { pos = (Float) a.getAnimatedValue(); apply(); });
            anim.start();
        }
        if (changed && listener != null) listener.onPage(p);
    }

    @Override
    public boolean onInterceptTouchEvent(MotionEvent e) {
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                downX = lastX = e.getX();
                downY = e.getY();
                dragging = false;
                if (anim != null) anim.cancel();
                break;
            case MotionEvent.ACTION_MOVE: {
                float dx = e.getX() - downX, dy = e.getY() - downY;
                if (!dragging && Math.abs(dx) > slop * 1.4f && Math.abs(dx) > Math.abs(dy) * 1.25f) {
                    dragging = true;
                    lastX = e.getX();
                    if (vt != null) vt.recycle();
                    vt = VelocityTracker.obtain();
                    getParent().requestDisallowInterceptTouchEvent(true);
                    return true;
                }
                break;
            }
            default: break;
        }
        return false;
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        if (vt == null) vt = VelocityTracker.obtain();
        vt.addMovement(e);
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_MOVE: {
                if (!dragging) return true;
                if (side != null) { side.onDrag(e.getX() - downX); return true; }
                if (lists()) return true;
                float dx = e.getX() - lastX;
                lastX = e.getX();
                pos -= dx / Math.max(1, getWidth());
                pos = Math.max(-0.08f, Math.min(getChildCount() - 1 + 0.08f, pos));
                apply();
                return true;
            }
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL: {
                vt.computeCurrentVelocity(1000);
                float vx = vt.getXVelocity();
                vt.recycle();
                vt = null;
                int target = Math.round(pos);
                if (Math.abs(vx) > 900) target = vx < 0 ? (int) Math.ceil(pos - 0.001f) : (int) Math.floor(pos + 0.001f);
                if (dragging && lists()) {
                    dragging = false;
                    float tdx = e.getX() - downX;
                    if (e.getActionMasked() == MotionEvent.ACTION_UP && listSwipe != null
                            && (Math.abs(tdx) > getWidth() * 0.18f || Math.abs(vx) > 900)) listSwipe.accept(tdx < 0 || (Math.abs(tdx) < 10 && vx < 0) ? 1 : -1);
                    return true;
                }
                if (dragging && side != null) {
                    dragging = false;
                    side.onEnd(e.getX() - downX);
                    return true;
                }
                if (dragging) {
                    dragging = false;
                    setPage(target, true);
                }
                return true;
            }
            default: return true;
        }
    }
}
