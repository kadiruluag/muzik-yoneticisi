package com.muzikyoneticisi;

import android.view.View;
import android.view.animation.AccelerateInterpolator;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.OvershootInterpolator;

/** Uygulama içi geçiş animasyonlarının merkezi: kullanıcı stili ve hızı Ayarlar'dan seçer. */
public final class Anim {
    private Anim() {}

    public static final String[] NAMES = {"Kapalı", "Kayma", "Solma", "Yakınlaşma", "Esnek", "Dönerek", "Zıplama", "Büyüteç", "Çevirme Y", "Çevirme X",
            "Kart", "Düşme", "Yaylanma", "Süzülme", "Patlama", "Spiral", "Sallanma", "Perde", "Açılma", "Mıknatıs", "Dalga"};

    /** Her stil: {yön çarpanı, alfa, ölçek, ölçekX, ölçekY, dönme, rotX, rotY, interpolator, süre ms, pivot}. */
    public static final float[][] SPECS = {
            null,
            {1f, 0f, 1f, 1f, 1f, 0f, 0f, 0f, 0, 230, 0},      // Kayma
            {0f, 0f, 1f, 1f, 1f, 0f, 0f, 0f, 0, 200, 0},      // Solma
            {0f, 0f, 0.8f, 1f, 1f, 0f, 0f, 0f, 0, 230, 0},    // Yakınlaşma
            {1f, 0f, 1f, 1f, 1f, 0f, 0f, 0f, 1, 280, 0},      // Esnek
            {0f, 0f, 0.85f, 1f, 1f, 7f, 0f, 0f, 0, 230, 0},   // Dönerek
            {1f, 0f, 1f, 1f, 1f, 0f, 0f, 0f, 2, 520, 0},      // Zıplama
            {0f, 0f, 0.3f, 1f, 1f, 0f, 0f, 0f, 1, 340, 0},    // Büyüteç
            {0f, 0f, 1f, 1f, 1f, 0f, 0f, 90f, 5, 380, 0},     // Çevirme Y
            {0f, 0f, 1f, 1f, 1f, 0f, 90f, 0f, 5, 380, 0},     // Çevirme X
            {0.4f, 0f, 0.9f, 1f, 1f, 0f, 0f, -65f, 0, 360, 0}, // Kart
            {-1f, 0f, 1f, 1f, 1f, 0f, 0f, 0f, 2, 600, 0},     // Düşme (yukarıdan)
            {1.6f, 0f, 1f, 1f, 1f, 0f, 0f, 0f, 6, 420, 0},    // Yaylanma
            {0.25f, 0f, 1f, 1f, 1f, 0f, 0f, 0f, 4, 520, 0},   // Süzülme
            {0f, 0f, 1.35f, 1f, 1f, 0f, 0f, 0f, 5, 280, 0},   // Patlama
            {0f, 0f, 0.3f, 1f, 1f, 160f, 0f, 0f, 5, 480, 0},  // Spiral
            {0f, 0f, 0.9f, 1f, 1f, -16f, 0f, 0f, 6, 460, 0},  // Sallanma
            {0f, 0f, 1f, 1f, 0.05f, 0f, 0f, 0f, 5, 320, 1},   // Perde
            {0f, 0f, 1f, 0.05f, 1f, 0f, 0f, 0f, 5, 320, 2},   // Açılma
            {2f, 0f, 0.5f, 1f, 1f, 0f, 0f, 0f, 5, 420, 0},    // Mıknatıs
            {0.8f, 0f, 1f, 1f, 1f, 0f, 28f, 0f, 1, 420, 0}};  // Dalga

    public static android.view.animation.Interpolator interp(int k) {
        switch (k) {
            case 1: return new OvershootInterpolator(1.4f);
            case 2: return new android.view.animation.BounceInterpolator();
            case 4: return new android.view.animation.AccelerateDecelerateInterpolator();
            case 5: return new DecelerateInterpolator(2.6f);
            case 6: return new OvershootInterpolator(3.2f);
            default: return new DecelerateInterpolator(1.6f);
        }
    }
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
        v.setAlpha(1f); v.setScaleX(1f); v.setScaleY(1f); v.setTranslationX(0); v.setTranslationY(0); v.setRotation(0); v.setRotationX(0); v.setRotationY(0);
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
        float[] sp = SPECS[st];
        if (v.getWidth() > 0) { v.setPivotX(sp[10] == 2 ? 0f : v.getWidth() / 2f); }
        if (v.getHeight() > 0) { v.setPivotY(sp[10] == 1 ? 0f : v.getHeight() / 2f); }
        v.setCameraDistance(9000f * v.getResources().getDisplayMetrics().density);
        if (from == CENTER) offset(v, BOTTOM, dist * 0.2f, sp[0]); else offset(v, from, dist, sp[0] >= 0 ? sp[0] : 1f);
        if (sp[0] < 0) v.setTranslationY(-dist * 1.4f);
        v.setAlpha(sp[1]);
        v.setScaleX(sp[2] * sp[3]); v.setScaleY(sp[2] * sp[4]);
        v.setRotation(from == LEFT || from == TOP ? -sp[5] : sp[5]);
        v.setRotationX(sp[6]); v.setRotationY(sp[7]);
        v.setLayerType(View.LAYER_TYPE_HARDWARE, null);
        v.animate().alpha(1f).scaleX(1f).scaleY(1f).translationX(0).translationY(0).rotation(0).rotationX(0).rotationY(0)
                .setDuration(dur((long) sp[9])).setInterpolator(interp((int) sp[8]))
                .withEndAction(() -> v.setLayerType(View.LAYER_TYPE_NONE, null)).start();
    }

    /** Görünüm dışarı çıkar; bitince end çalışır. */
    public static void exit(View v, int from, float dist, Runnable end) {
        v.animate().cancel();
        int st = style();
        if (st == 0) { if (end != null) end.run(); return; }
        float[] sp = SPECS[st];
        v.setCameraDistance(9000f * v.getResources().getDisplayMetrics().density);
        android.view.ViewPropertyAnimator a = v.animate().alpha(0f).setDuration(dur((long) Math.min(240, sp[9] * 0.6f))).setInterpolator(new AccelerateInterpolator(1.3f));
        float m = Math.abs(sp[0]);
        if (m > 0) {
            float d = dist * Math.min(1f, m);
            if (from == BOTTOM) a.translationY(sp[0] < 0 ? -d : d); else if (from == TOP) a.translationY(-d);
            else if (from == LEFT) a.translationX(-d); else if (from == RIGHT) a.translationX(d);
        }
        if (sp[2] != 1f) { float t = Math.min(sp[2], 0.92f); a.scaleX(t).scaleY(t); }
        if (sp[5] != 0f) a.rotation(from == LEFT || from == TOP ? -sp[5] * 0.5f : sp[5] * 0.5f);
        if (sp[6] != 0f) a.rotationX(sp[6] * 0.6f);
        if (sp[7] != 0f) a.rotationY(sp[7] * 0.6f);
        if (sp[3] != 1f) a.scaleX(0.4f);
        if (sp[4] != 1f) a.scaleY(0.4f);
        v.setLayerType(View.LAYER_TYPE_HARDWARE, null);
        a.withEndAction(() -> { v.setLayerType(View.LAYER_TYPE_NONE, null); if (end != null) end.run(); }).start();
    }
}
