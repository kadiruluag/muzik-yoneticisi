package com.muzikyoneticisi;

import android.animation.ValueAnimator;
import android.app.Activity;
import android.app.Dialog;
import android.graphics.RenderEffect;
import android.graphics.Shader;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.widget.PopupWindow;

/** Açılır pencere açıldığı an arka planı yumuşakça bulanıklaştırır (Android 12+; eskisinde yalnız hafif kararma). */
final class Blur {
    private Blur() {}

    /** Ölçü: bulanıklık ≈ 9 dp (piksel yarıçapı yoğunluğa göre), kararma %30 — içerik hâlâ seçilebilir, ama dikkat karta gider. */
    private static final float BLUR_DP = 9f, DIM = 0.30f;

    /** Diyalog için pencere arkası bulanıklığı. Dialog.show()'dan SONRA çağır. */
    static void dialog(final Dialog d) {
        final Window w = d.getWindow();
        if (w == null) return;
        w.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
        if (android.os.Build.VERSION.SDK_INT < 31) { w.setDimAmount(0.52f); return; }
        try {
            w.addFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND);
            final int target = Math.round(BLUR_DP * d.getContext().getResources().getDisplayMetrics().density);
            ValueAnimator va = ValueAnimator.ofFloat(0f, 1f);
            va.setDuration(Anim.dur(220));
            va.addUpdateListener(a -> {
                float f = (float) a.getAnimatedValue();
                try {
                    WindowManager.LayoutParams p = w.getAttributes();
                    p.setBlurBehindRadius(Math.round(target * f));
                    p.dimAmount = DIM * f;
                    w.setAttributes(p);
                } catch (Throwable ignored) { }
            });
            va.start();
        } catch (Throwable t) { w.setDimAmount(0.52f); }
    }

    /** PopupWindow (uzun basma menüsü) için: etkinliğin tüm içeriğini bulanıklaştırır, menü kapanınca geri alır. */
    static void behind(final Activity a, PopupWindow pw) {
        if (android.os.Build.VERSION.SDK_INT < 31 || a == null) return;
        final View dv = a.getWindow().getDecorView();
        final int target = Math.round(BLUR_DP * 0.8f * a.getResources().getDisplayMetrics().density);
        final ValueAnimator va = ValueAnimator.ofFloat(0f, 1f);
        va.setDuration(Anim.dur(200));
        va.addUpdateListener(x -> {
            float r = target * (float) x.getAnimatedValue();
            try { dv.setRenderEffect(r < 0.5f ? null : RenderEffect.createBlurEffect(r, r, Shader.TileMode.CLAMP)); } catch (Throwable ignored) { }
        });
        va.start();
        pw.setOnDismissListener(() -> {
            va.cancel();
            try { dv.setRenderEffect(null); } catch (Throwable ignored) { }
        });
    }
}
