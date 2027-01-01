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
    public static float radiusScale = 1f, fontScale = 1f, densityScale = 1f;
    public static boolean photoOn, autoPhoto;

    private static int gi(String k, int def) { try { return Integer.parseInt(Prefs.get(k, "" + def)); } catch (Exception e) { return def; } }

    private static int withAlpha(int c, int a) { return (c & 0x00FFFFFF) | (Math.max(0, Math.min(255, a)) << 24); }

    /** Fotoğraf arka planı açıkken panellerin yerinde şeffaf, değilse düz arka plan rengi. */
    /** X-plore görünümü: açık turkuaz (koyu temada koyu petrol) panel zemini. */
    public static boolean xplore() { return false; }   // X-plore düzeni kaldırıldı
    public static int xpToolBg() { return light ? 0xFFB9E6EB : 0xFF0A2226; }
    public static int paneBg() {
        if (xplore()) return light ? 0xFFD3F7FA : 0xFF0D2B30;
        return photoOn ? android.graphics.Color.TRANSPARENT : BG;
    }

    public static android.graphics.drawable.Drawable pageBg(Context c) { return PhotoBg.page(c); }
    private static int rippleColor = 0x33FFFFFF;

    /** Kayıtlı ayara göre koyu / beyaz renk paletini kurar. Prefs.init'ten sonra çağrılmalı. */
    public static void init(Context c) {
        density = c.getResources().getDisplayMetrics().density;
        light = Prefs.flag("light", false);
        photoOn = PhotoBg.enabled(c);
        autoPhoto = photoOn && Prefs.flag("bg_auto", true);
        if (autoPhoto) { try { light = PhotoBg.wantLightTheme(c); } catch (Throwable ignored) { } }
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
        // hazır tema + vurgu rengi
        int st = gi("style_idx", -1), ac = gi("accent_idx", -1), hue = gi("accent_hue", -1);
        if (st >= 0 || ac >= 0 || hue >= 0) ThemePresets.apply(st, ac, hue);
        if (Prefs.flag("amoled", false) && !light) { BG = 0xFF000000; SURFACE = 0xFF0B0B0D; SURFACE2 = 0xFF141417; SURFACE3 = 0xFF222226; }
        rippleColor = light ? 0x26000000 : 0x33FFFFFF;
        radiusScale = gi("ui_radius", 100) / 100f;
        fontScale = gi("ui_font", 100) / 100f;
        densityScale = gi("ui_density", 100) / 100f;
        photoOn = PhotoBg.enabled(c);
        if (photoOn) {
            int ca = gi("card_alpha", 86) * 255 / 100;
            if (light) { TEXT = 0xFF000000; TEXT2 = 0xFF22283A; TEXT3 = 0xFF454C62; }
            else { TEXT = 0xFFFFFFFF; TEXT2 = 0xFFE4E8F4; TEXT3 = 0xFFBCC2D4; }
            SURFACE = withAlpha(SURFACE, ca); SURFACE2 = withAlpha(SURFACE2, ca); SURFACE3 = withAlpha(SURFACE3, Math.min(255, ca + 30));
        }
    }

    /** Durum / gezinme çubuğu simgelerini temaya uydurur. */
    public static void styleWindow(android.app.Activity a) {
        // fotoğraf arka planında çubuklar saydam: üstteki düz renkli (açık temada beyaza yakın) bant kalmasın
        a.getWindow().setStatusBarColor(photoOn ? android.graphics.Color.TRANSPARENT : BG);
        a.getWindow().setNavigationBarColor(photoOn ? android.graphics.Color.TRANSPARENT : BG);
        if (photoOn) a.getWindow().setBackgroundDrawable(PhotoBg.page(a));
        int f = light ? (android.view.View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | android.view.View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR) : 0;
        a.getWindow().getDecorView().setSystemUiVisibility(f);
    }

    public static int dp(float v) {
        return Math.round(v * density);
    }

    public static GradientDrawable rounded(int color, float radiusDp) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(dp(radiusDp * radiusScale));
        return d;
    }

    public static GradientDrawable roundedTop(int color, float radiusDp) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        float r = dp(radiusDp * radiusScale);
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
                new int[]{ACCENT, ACCENT2});
        d.setCornerRadius(dp(radiusDp * radiusScale));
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
        mask.setCornerRadius(dp(radiusDp * radiusScale));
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
        TextView t = new TView(c);
        t.setText(s);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp * fontScale);
        t.setTextColor(color);
        t.setTypeface(bold ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
        t.setIncludeFontPadding(false);
        if (photoOn) t.setShadowLayer(dp(3), 0, dp(1), light ? 0x66FFFFFF : 0xAA000000);
        return t;
    }

    /** Menü yazıları için biraz kalın (medium) yazı tipi. */
    public static TextView medium(TextView t) {
        t.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        return t;
    }

    public static TextView label(Context c, String s) {
        TextView t = text(c, s, 12, TEXT2, true);
        t.setGravity(Gravity.CENTER_VERTICAL);
        return t;
    }
}
