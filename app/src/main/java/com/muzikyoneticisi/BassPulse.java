package com.muzikyoneticisi;

import android.view.Choreographer;
import android.view.View;
import java.util.ArrayList;
import java.util.List;

/** Albüm resimlerini basın şiddetine göre titretir (hafifçe büyüyüp küçülür). Ekranda görünen görünümler için tek bir döngü çalışır. */
final class BassPulse {
    private static final List<View> views = new ArrayList<>();
    private static final List<Float> amts = new ArrayList<>();
    private static final AveeScene.Frame frame = new AveeScene.Frame();
    private static final TplAudio audio = new TplAudio();
    private static final long T0 = System.nanoTime();
    private static boolean running;
    private static float shown, vel;

    private static final Choreographer.FrameCallback CB = new Choreographer.FrameCallback() {
        @Override public void doFrame(long ns) {
            running = false;
            boolean any = false;
            for (View v : views) if (v.isShown()) { any = true; break; }
            if (!any) return;
            audio.fill(views.get(0).getContext(), frame);
            float b = frame.beat;
            float tt = (System.nanoTime() - T0) / 1e9f;
            // yay (spring) fiziği: vuruşta hızla yaklaşır, hafif aşar, sönerek yerine oturur
            vel += (b - shown) * 0.34f;
            vel *= 0.66f;
            shown = Math.max(0f, Math.min(1.3f, shown + vel));
            for (int i = 0; i < views.size(); i++) {
                View v = views.get(i);
                if (!v.isShown()) continue;
                float am = amts.get(i);
                float s = 1f + am * shown;
                v.setScaleX(s);
                v.setScaleY(s);
                // gerçek 3B: vuruşla ön yüz öne eğilir, hafifçe yaklaşır ve gölgesi büyür
                float ang = am * 140f * shown;
                v.setCameraDistance(v.getResources().getDisplayMetrics().density * 7000f);
                v.setRotationX(ang * (float) Math.sin(tt * 1.7));
                v.setRotationY(ang * (float) Math.cos(tt * 1.3));
                v.setTranslationZ(Theme.dp(18) * shown);
                v.setElevation(Theme.dp(3) + Theme.dp(14) * Math.min(1f, shown));
                // ışık: eğilmeye göre kayan parlama
                android.graphics.drawable.Drawable fgd = v.getForeground();
                if (fgd != null) fgd.setAlpha(Math.max(0, Math.min(255, (int) (210 * Math.min(1f, shown)))));
            }
            start();
        }
    };

    private static void start() {
        if (running) return;
        running = true;
        Choreographer.getInstance().postFrameCallback(CB);
    }

    /** amount: en güçlü vuruşta kaç kat büyüsün (0.06 = %6). */
    static void attach(final View v, final float amount) {
        views.add(v);
        amts.add(amount);
        android.graphics.drawable.GradientDrawable sheen = new android.graphics.drawable.GradientDrawable(
                android.graphics.drawable.GradientDrawable.Orientation.TL_BR, new int[]{0x00FFFFFF, 0x55FFFFFF, 0x00FFFFFF, 0x22000000});
        sheen.setAlpha(0);
        v.setForeground(sheen);
        v.setPivotX(v.getWidth() / 2f);
        v.setPivotY(v.getHeight() / 2f);
        v.addOnLayoutChangeListener((x, l, t, r, b, ol, ot, or, ob) -> { x.setPivotX((r - l) / 2f); x.setPivotY((b - t) / 2f); });
        v.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
            @Override public void onViewAttachedToWindow(View x) { start(); }
            @Override public void onViewDetachedFromWindow(View x) { int i = views.indexOf(x); if (i >= 0) { views.remove(i); amts.remove(i); x.setScaleX(1f); x.setScaleY(1f); x.setRotationX(0f); x.setRotationY(0f); x.setTranslationZ(0f); x.setElevation(0f); if (x.getForeground() != null) x.getForeground().setAlpha(0); } }
        });
        v.post(BassPulse::start);
    }
}
