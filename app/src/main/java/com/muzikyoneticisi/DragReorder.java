package com.muzikyoneticisi;

import android.graphics.Color;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import java.util.List;

/** Dikey satır listesinde uzun basıp sürükleyerek sıra değiştirme. Bırakınca onDrop(eski, yeni) çağrılır. */
public final class DragReorder {
    private DragReorder() {}

    public interface Drop { void onDrop(int from, int to); }

    public static void attach(final List<View> rows, final int gapPx, final Drop drop) { attach(rows, null, gapPx, drop); }

    /** handles verilirse sürükleme, tutamaca basar basmaz başlar (satıra uzun basmak gerekmez). */
    public static void attach(final List<View> rows, final List<View> handles, final int gapPx, final Drop drop) {
        if (rows.size() < 2) return;
        final int slop = ViewConfiguration.get(rows.get(0).getContext()).getScaledTouchSlop();
        for (int idx = 0; idx < rows.size(); idx++) {
            final int start = idx;
            final View row = rows.get(idx);
            final float[] d = new float[2];
            final boolean[] st = new boolean[2];   // 0 sürükleme modu, 1 hareket etti
            final int[] target = {start};
            final Runnable fire = () -> {
                st[0] = true;
                row.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
                row.setElevation(Theme.dp(10));
                row.setBackground(Theme.rounded(Theme.SURFACE3, 14));
                row.animate().scaleX(1.03f).scaleY(1.03f).setDuration(120).start();
                for (View p = row; p.getParent() instanceof View; p = (View) p.getParent()) p.getParent().requestDisallowInterceptTouchEvent(true);
            };
            final View touchV = handles != null ? handles.get(idx) : row;
            touchV.setOnTouchListener((v, e) -> {
                switch (e.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                        st[0] = false; st[1] = false; target[0] = start;
                        d[0] = e.getRawX(); d[1] = e.getRawY();
                        if (handles != null) { fire.run(); return true; }
                        v.postDelayed(fire, 380);
                        return false;
                    case MotionEvent.ACTION_MOVE: {
                        float dy = e.getRawY() - d[1];
                        if (!st[0]) {
                            if (Math.abs(dy) > slop * 2 || Math.abs(e.getRawX() - d[0]) > slop * 2) v.removeCallbacks(fire);
                            return false;
                        }
                        if (Math.abs(dy) > slop) st[1] = true;
                        for (View p = row; p.getParent() instanceof View; p = (View) p.getParent()) p.getParent().requestDisallowInterceptTouchEvent(true);
                        row.setTranslationY(dy);
                        float h = row.getHeight() + gapPx;
                        int nt = Math.max(0, Math.min(rows.size() - 1, Math.round(start + dy / h)));
                        if (nt != target[0]) { target[0] = nt; row.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK); }
                        for (int j = 0; j < rows.size(); j++) {
                            if (j == start) continue;
                            float to = 0;
                            if (start < j && j <= nt) to = -h;
                            else if (nt <= j && j < start) to = h;
                            rows.get(j).animate().translationY(to).setDuration(110).start();
                        }
                        return true;
                    }
                    case MotionEvent.ACTION_UP:
                    case MotionEvent.ACTION_CANCEL: {
                        v.removeCallbacks(fire);
                        if (!st[0]) return false;
                        st[0] = false;
                        row.animate().scaleX(1f).scaleY(1f).setDuration(100).start();
                        row.setElevation(0);
                        row.setBackground(Theme.ripple(Theme.rounded(Color.TRANSPARENT, 0), 0));
                        row.setTranslationY(0);
                        for (View o : rows) o.animate().translationY(0).setDuration(100).start();
                        if (st[1] && target[0] != start && e.getActionMasked() == MotionEvent.ACTION_UP) drop.onDrop(start, target[0]);
                        return true;
                    }
                }
                return false;
            });
        }
    }
}
