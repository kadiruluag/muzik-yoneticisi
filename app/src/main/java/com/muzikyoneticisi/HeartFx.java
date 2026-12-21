package com.muzikyoneticisi;

import android.app.Activity;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.OvershootInterpolator;
import android.widget.FrameLayout;

/** Favoriye alma animasyonu: kalp büyüyüp sıçrar, etrafında küçük kalpler uçar (her yerde aynı). */
final class HeartFx {
    private HeartFx() {}

    /** Verilen düğmenin üstünde oynatır. fav=false ise yalnızca küçük bir tık hareketi yapar. */
    static void pop(View anchor, boolean fav) {
        if (anchor == null) return;
        anchor.animate().cancel();
        anchor.setScaleX(fav ? 0.4f : 1f); anchor.setScaleY(fav ? 0.4f : 1f);
        anchor.animate().scaleX(1f).scaleY(1f).setDuration(Anim.dur(fav ? 520 : 180))
                .setInterpolator(new OvershootInterpolator(fav ? 4f : 1f)).start();
        if (!fav) return;
        ViewGroup root = (ViewGroup) anchor.getRootView();
        if (!(root instanceof FrameLayout)) return;
        int[] a = new int[2], r = new int[2];
        anchor.getLocationInWindow(a);
        root.getLocationInWindow(r);
        burst((FrameLayout) root, a[0] - r[0] + anchor.getWidth() / 2f, a[1] - r[1] + anchor.getHeight() / 2f, 7, 34, false);
    }

    /** Menüden favoriye alınca ekranın ortasında büyük kalp gösterir. */
    static void screen(Activity act, boolean fav) {
        if (!fav || act == null) return;
        ViewGroup root = (ViewGroup) act.getWindow().getDecorView();
        if (!(root instanceof FrameLayout)) return;
        FrameLayout f = (FrameLayout) root;
        float cx = f.getWidth() / 2f, cy = f.getHeight() / 2f;
        final IconView big = new IconView(act, IconView.HEART_FILL, 0xFFFF1133);
        int sz = Theme.dp(88);
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(sz, sz);
        lp.leftMargin = (int) (cx - sz / 2f); lp.topMargin = (int) (cy - sz / 2f);
        f.addView(big, lp);
        big.setScaleX(0.3f); big.setScaleY(0.3f); big.setAlpha(1f);
        big.animate().scaleX(1.15f).scaleY(1.15f).setDuration(Anim.dur(380)).setInterpolator(new OvershootInterpolator(3f))
                .withEndAction(() -> big.animate().alpha(0f).scaleX(1.3f).scaleY(1.3f).setDuration(Anim.dur(300)).setStartDelay(120)
                        .withEndAction(() -> f.removeView(big)).start()).start();
        burst(f, cx, cy, 9, 90, true);
    }

    private static void burst(final FrameLayout root, float cx, float cy, int n, int baseDist, boolean big) {
        for (int i = 0; i < n; i++) {
            final IconView h = new IconView(root.getContext(), IconView.HEART_FILL, i % 2 == 0 ? 0xFFFF1133 : 0xFFFF6B8B);
            int sz = Theme.dp((big ? 12 : 8) + (i % 3) * 3);
            FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(sz, sz, Gravity.NO_GRAVITY);
            lp.leftMargin = (int) (cx - sz / 2f); lp.topMargin = (int) (cy - sz / 2f);
            root.addView(h, lp);
            double ang = -Math.PI / 2 + (i - (n - 1) / 2.0) * (big ? 0.62 : 0.5);
            float dist = Theme.dp(baseDist + (i % 3) * 10);
            h.setAlpha(0.95f);
            h.animate().translationX((float) Math.cos(ang) * dist).translationY((float) Math.sin(ang) * dist).alpha(0f).rotation((i - n / 2) * 20f)
                    .setDuration(Anim.dur(700)).setStartDelay(i * 25L).withEndAction(() -> root.removeView(h)).start();
        }
    }
}
