package com.muzikyoneticisi;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.widget.TextView;

/** Renkler, ölçüler ve çizim yardımcıları. */
public final class Theme {
    public static int BG = 0xFF0D0E12;
    public static int SURFACE = 0xFF15171D;
    public static int SURFACE2 = 0xFF1D2028;
    public static int SURFACE3 = 0xFF292D39;
    public static int TEXT = 0xFFECEEF5;
    public static int TEXT2 = 0xFF9399AD;
    public static int TEXT3 = 0xFF5D6378;
    public static int ACCENT = 0xFF8B6CFF;
    public static int ACCENT2 = 0xFF22D3EE;
    public static int DANGER = 0xFFFF5C7A;
    public static int OK = 0xFF34D399;
    public static int WARN = 0xFFFBBF24;

    private static float density = 3f;

    private Theme() {}

    public static boolean light;
    private static int rippleColor = 0x33FFFFFF;

    /** Kayıtlı ayara göre koyu / beyaz renk paletini kurar. Prefs.init'ten sonra çağrılmalı. */
    public static void init(Context c) {
        density = c.getResources().getDisplayMetrics().density;
        light = Prefs.flag("light", false);
        if (light) {
            BG = 0xFFF4F5FA; SURFACE = 0xFFFFFFFF; SURFACE2 = 0xFFEDEFF6; SURFACE3 = 0xFFDFE2EC;
            TEXT = 0xFF14161C; TEXT2 = 0xFF576074; TEXT3 = 0xFF8A90A3;
            ACCENT = 0xFF6D4AFF; ACCENT2 = 0xFF0E7490; DANGER = 0xFFE11D48; OK = 0xFF059669; WARN = 0xFFB45309;
            rippleColor = 0x26000000;
        } else {
            BG = 0xFF0D0E12; SURFACE = 0xFF15171D; SURFACE2 = 0xFF1D2028; SURFACE3 = 0xFF292D39;
            TEXT = 0xFFECEEF5; TEXT2 = 0xFF9399AD; TEXT3 = 0xFF5D6378;
            ACCENT = 0xFF8B6CFF; ACCENT2 = 0xFF22D3EE; DANGER = 0xFFFF5C7A; OK = 0xFF34D399; WARN = 0xFFFBBF24;
            rippleColor = 0x33FFFFFF;
        }
    }

    /** Durum / gezinme çubuğu simgelerini temaya uydurur. */
    public static void styleWindow(android.app.Activity a) {
        a.getWindow().setStatusBarColor(BG);
        a.getWindow().setNavigationBarColor(BG);
        int f = light ? (android.view.View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | android.view.View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR) : 0;
        a.getWindow().getDecorView().setSystemUiVisibility(f);
    }

    public static int dp(float v) {
        return Math.round(v * density);
    }

    public static GradientDrawable rounded(int color, float radiusDp) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(dp(radiusDp));
        return d;
    }

    public static GradientDrawable roundedTop(int color, float radiusDp) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        float r = dp(radiusDp);
        d.setCornerRadii(new float[]{r, r, r, r, 0, 0, 0, 0});
        return d;
    }

    public static GradientDrawable outline(int fill, int stroke, float radiusDp) {
        GradientDrawable d = rounded(fill, radiusDp);
        d.setStroke(Math.max(1, dp(1)), stroke);
        return d;
    }

    public static GradientDrawable accentGradient(float radiusDp) {
        GradientDrawable d = new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,
                new int[]{0xFF8B6CFF, 0xFF5B8CFF});
        d.setCornerRadius(dp(radiusDp));
        return d;
    }

    public static GradientDrawable circle(int color) {
        GradientDrawable d = new GradientDrawable();
        d.setShape(GradientDrawable.OVAL);
        d.setColor(color);
        return d;
    }

    /** İçerik üzerine dalga (ripple) efekti ekler. */
    public static Drawable ripple(Drawable content, float radiusDp) {
        GradientDrawable mask = new GradientDrawable();
        mask.setColor(Color.WHITE);
        mask.setCornerRadius(dp(radiusDp));
        return new RippleDrawable(ColorStateList.valueOf(rippleColor), content, mask);
    }

    public static Drawable rippleRound(int color, float radiusDp) {
        return ripple(rounded(color, radiusDp), radiusDp);
    }

    public static Drawable rippleCircle(int color) {
        GradientDrawable mask = new GradientDrawable();
        mask.setShape(GradientDrawable.OVAL);
        mask.setColor(Color.WHITE);
        return new RippleDrawable(ColorStateList.valueOf(rippleColor), color == 0 ? null : circle(color), mask);
    }

    public static TextView text(Context c, String s, float sp, int color, boolean bold) {
        TextView t = new TextView(c);
        t.setText(s);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        t.setTextColor(color);
        t.setTypeface(bold ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
        t.setIncludeFontPadding(false);
        return t;
    }

    public static TextView label(Context c, String s) {
        TextView t = text(c, s, 12, TEXT2, true);
        t.setGravity(Gravity.CENTER_VERTICAL);
        return t;
    }
}
