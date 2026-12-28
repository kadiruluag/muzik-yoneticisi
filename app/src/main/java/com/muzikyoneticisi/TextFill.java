package com.muzikyoneticisi;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.graphics.LinearGradient;
import android.graphics.Shader;
import android.view.animation.DecelerateInterpolator;
import android.widget.TextView;

/** Yazının rengi soldan sağa dolarak değişir (favori kalbinin içinin dolması gibi); yazı yerinden oynamaz. */
final class TextFill {
    private static final int TAG = 0x7f0a0002;

    static void run(final TextView t, final int from, final int to) {
        Object old = t.getTag(TAG);
        if (old instanceof ValueAnimator) ((ValueAnimator) old).cancel();
        final ValueAnimator an = ValueAnimator.ofFloat(0f, 1f);
        an.setDuration(420);
        an.setInterpolator(new DecelerateInterpolator());
        t.setTag(TAG, an);
        an.addUpdateListener(v -> {
            float fr = (Float) v.getAnimatedValue();
            float w = t.getPaint().measureText(t.getText().toString());
            float x0 = Math.max(0f, (t.getWidth() - w) / 2f);
            float e = Math.max(0.001f, Math.min(0.999f, fr));
            t.getPaint().setShader(new LinearGradient(x0, 0, x0 + Math.max(1f, w), 0,
                    new int[]{to, to, from, from}, new float[]{0f, e, Math.min(1f, e + 0.001f), 1f}, Shader.TileMode.CLAMP));
            t.invalidate();
        });
        an.addListener(new AnimatorListenerAdapter() {
            @Override public void onAnimationEnd(Animator x) {
                t.getPaint().setShader(null);
                t.setTextColor(to);
                t.invalidate();
            }
        });
        an.start();
    }

    /** Dokunuşta kısa bir "dolup boşalma": önce kırmızıya dolar, sonra eski renge döner. */
    static void flash(final TextView t, final int base, final int on) {
        run(t, base, on);
        t.postDelayed(() -> run(t, on, base), 520);
    }
}
