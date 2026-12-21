package com.muzikyoneticisi;

import android.view.View;
import android.view.animation.AccelerateInterpolator;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.OvershootInterpolator;

/** Uygulama içi geçiş animasyonlarının merkezi: kullanıcı stili ve hızı Ayarlar'dan seçer. */
public final class Anim {
    private Anim() {}

    public static final String[] NAMES = {"Kapalı", "Kayma", "Solma", "Yakınlaşma", "Esnek", "Dönerek"};
    public static final String[] SPEEDS = {"Hızlı", "Normal", "Yavaş"};
    public static final int BOTTOM = 0, LEFT = 1, TOP = 2, CENTER = 3, RIGHT = 4;

    public static int style() {
        try { return Math.max(0, Math.min(NAMES.length - 1, Integer.parseInt(Prefs.get("anim", "1")))); } catch (Exception e) { return 1; }
    }

    public static void setStyle(int s) { Prefs.put("anim", "" + s); }

    public static int speed() {
        try { return Math.max(0, Math.min(2, Integer.parseInt(Prefs.get("anim_speed", "1")))); } catch (Exception e) { return 1; }
    }

    public static void setSpeed(int s) { Prefs.put("anim_speed", "" + s); }

    public static long dur(long base) {
        float k = speed() == 0 ? 0.6f : speed() == 2 ? 1.7f : 1f;
        return (long) (base * k);
    }

    private static void rest(View v) {
        v.setAlpha(1f); v.setScaleX(1f); v.setScaleY(1f); v.setTranslationX(0); v.setTranslationY(0); v.setRotation(0);
    }

    private static void offset(View v, int from, float dist, float f) {
        switch (from) {
            case BOTTOM: v.setTranslationY(dist * f); break;
            case TOP: v.setTranslationY(-dist * f); break;
            case LEFT: v.setTranslationX(-dist * f); break;
            case RIGHT: v.setTranslationX(dist * f); break;
            default: break;
        }
    }

    /** Görünüm içeri girer. from: geldiği yön, dist: yol (px). */
    public static void enter(View v, int from, float dist) {
        v.animate().cancel();
        rest(v);
        int st = style();
        if (st == 0) return;
        if (v.getWidth() > 0) { v.setPivotX(v.getWidth() / 2f); }
        switch (st) {
            case 1: offset(v, from, dist, 1f); if (from == CENTER) { v.setScaleX(0.94f); v.setScaleY(0.94f); } v.setAlpha(0f); break;
            case 2: v.setAlpha(0f); break;
            case 3: v.setScaleX(0.8f); v.setScaleY(0.8f); v.setAlpha(0f); break;
            case 4: offset(v, from, dist, 1f); if (from == CENTER) { v.setScaleX(0.6f); v.setScaleY(0.6f); } v.setAlpha(0f); break;
            default: v.setRotation(from == LEFT || from == TOP ? -7f : 7f); v.setScaleX(0.85f); v.setScaleY(0.85f); v.setAlpha(0f); break;
        }
        v.animate().alpha(1f).scaleX(1f).scaleY(1f).translationX(0).translationY(0).rotation(0).setDuration(dur(st == 2 ? 200 : 230))
                .setInterpolator(st == 4 ? new OvershootInterpolator(1.4f) : new DecelerateInterpolator(1.6f)).start();
    }

    /** Görünüm dışarı çıkar; bitince end çalışır. */
    public static void exit(View v, int from, float dist, Runnable end) {
        v.animate().cancel();
        int st = style();
        if (st == 0) { if (end != null) end.run(); return; }
        android.view.ViewPropertyAnimator a = v.animate().alpha(0f).setDuration(dur(170)).setInterpolator(new AccelerateInterpolator(1.3f));
        switch (st) {
            case 1: case 4:
                if (from == BOTTOM) a.translationY(dist); else if (from == TOP) a.translationY(-dist);
                else if (from == LEFT) a.translationX(-dist); else if (from == RIGHT) a.translationX(dist);
                else a.scaleX(0.94f).scaleY(0.94f);
                break;
            case 3: a.scaleX(0.8f).scaleY(0.8f); break;
            case 5: a.rotation(from == LEFT || from == TOP ? -7f : 7f).scaleX(0.85f).scaleY(0.85f); break;
            default: break;
        }
        a.withEndAction(() -> { if (end != null) end.run(); }).start();
    }
}
