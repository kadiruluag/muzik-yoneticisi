package com.muzikyoneticisi;

import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;

/** Hızlı ve toleranslı uzun basma: parmak biraz kaysa bile iptal olmaz, tıklamayla karışmaz. */
public final class LongPress {
    private LongPress() {}

    public static void on(View v, long ms, Runnable r) {
        v.setClickable(true);
        final int slop = ViewConfiguration.get(v.getContext()).getScaledTouchSlop() * 3;
        final float[] d = new float[2];
        final boolean[] fired = {false};
        final Runnable fire = () -> {
            fired[0] = true;
            v.performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS);
            r.run();
        };
        v.setOnTouchListener((view, e) -> {
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    fired[0] = false;
                    d[0] = e.getRawX(); d[1] = e.getRawY();
                    view.postDelayed(fire, ms);
                    return false;
                case MotionEvent.ACTION_MOVE:
                    if (Math.abs(e.getRawX() - d[0]) > slop || Math.abs(e.getRawY() - d[1]) > slop) view.removeCallbacks(fire);
                    return fired[0];
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    view.removeCallbacks(fire);
                    if (fired[0]) {
                        fired[0] = false;
                        view.setPressed(false);
                        return true;   // uzun basıştan sonra tıklama tetiklenmesin
                    }
                    return false;
            }
            return false;
        });
    }
}
