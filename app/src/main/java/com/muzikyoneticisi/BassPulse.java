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
    private static boolean running;
    private static float shown;

    private static final Choreographer.FrameCallback CB = new Choreographer.FrameCallback() {
        @Override public void doFrame(long ns) {
            running = false;
            boolean any = false;
            for (View v : views) if (v.isShown()) { any = true; break; }
            if (!any) return;
            audio.fill(views.get(0).getContext(), frame);
            float b = frame.beat;
            shown += (b - shown) * (b > shown ? 0.9f : 0.3f);
            for (int i = 0; i < views.size(); i++) {
                View v = views.get(i);
                if (!v.isShown()) continue;
                float s = 1f + amts.get(i) * shown;
                v.setScaleX(s);
                v.setScaleY(s);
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
        v.setPivotX(v.getWidth() / 2f);
        v.setPivotY(v.getHeight() / 2f);
        v.addOnLayoutChangeListener((x, l, t, r, b, ol, ot, or, ob) -> { x.setPivotX((r - l) / 2f); x.setPivotY((b - t) / 2f); });
        v.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
            @Override public void onViewAttachedToWindow(View x) { start(); }
            @Override public void onViewDetachedFromWindow(View x) { int i = views.indexOf(x); if (i >= 0) { views.remove(i); amts.remove(i); x.setScaleX(1f); x.setScaleY(1f); } }
        });
        v.post(BassPulse::start);
    }
}
