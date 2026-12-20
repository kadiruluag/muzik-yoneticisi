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
    public static final int BG = 0xFF0D0E12;
    public static final int SURFACE = 0xFF15171D;
    public static final int SURFACE2 = 0xFF1D2028;
    public static final int SURFACE3 = 0xFF292D39;
    public static final int TEXT = 0xFFECEEF5;
    public static final int TEXT2 = 0xFF9399AD;
    public static final int TEXT3 = 0xFF5D6378;
    public static final int ACCENT = 0xFF8B6CFF;
    public static final int ACCENT2 = 0xFF22D3EE;
    public static final int DANGER = 0xFFFF5C7A;
    public static final int OK = 0xFF34D399;
    public static final int WARN = 0xFFFBBF24;

    private static float density = 3f;

    private Theme() {}

    public static void init(Context c) {
        density = c.getResources().getDisplayMetrics().density;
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
        return new RippleDrawable(ColorStateList.valueOf(0x33FFFFFF), content, mask);
    }

    public static Drawable rippleRound(int color, float radiusDp) {
        return ripple(rounded(color, radiusDp), radiusDp);
    }

    public static Drawable rippleCircle(int color) {
        GradientDrawable mask = new GradientDrawable();
        mask.setShape(GradientDrawable.OVAL);
        mask.setColor(Color.WHITE);
        return new RippleDrawable(ColorStateList.valueOf(0x33FFFFFF), color == 0 ? null : circle(color), mask);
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
