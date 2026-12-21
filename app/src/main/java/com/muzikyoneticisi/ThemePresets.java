package com.muzikyoneticisi;

import android.graphics.Color;

/** Hazır temalar: arka plan stilleri × vurgu renkleri (yüzlerce birleşim) + isteğe bağlı özel renk tonu. */
public final class ThemePresets {
    private ThemePresets() {}

    /** {ad, arka plan, açık mı(1/0)} */
    public static final Object[][] STYLES = {
        // açık
        {"Beyaz", 0xFFF4F5FA, 1}, {"Saf beyaz", 0xFFFFFFFF, 1}, {"Krem", 0xFFF8F3E8, 1}, {"Kâğıt", 0xFFF3EFE6, 1},
        {"Nane", 0xFFEAF6F0, 1}, {"Gökyüzü", 0xFFEAF3FB, 1}, {"Lavanta", 0xFFF0ECFA, 1}, {"Şeftali", 0xFFFCEFE8, 1},
        {"Gül kurusu", 0xFFFAEDF0, 1}, {"Limon", 0xFFFAF8E3, 1}, {"Gri sis", 0xFFE9EBEF, 1}, {"Kum", 0xFFF1E9DC, 1},
        {"Okyanus köpüğü", 0xFFE4F2F2, 1}, {"Pamuk şeker", 0xFFFBEAF5, 1}, {"Çimen", 0xFFEDF5E4, 1}, {"Sedef", 0xFFF6F1F7, 1},
        // koyu
        {"Gece", 0xFF0D0E12, 0}, {"Kömür", 0xFF121212, 0}, {"AMOLED siyah", 0xFF000000, 0}, {"Grafit", 0xFF1B1D22, 0},
        {"Gece mavisi", 0xFF0B1220, 0}, {"Derin lacivert", 0xFF0A1030, 0}, {"Okyanus", 0xFF06222B, 0}, {"Orman", 0xFF0B1A12, 0},
        {"Zeytin", 0xFF161A0E, 0}, {"Bordo", 0xFF1E0A12, 0}, {"Şarap", 0xFF241017, 0}, {"Mor gece", 0xFF150F26, 0},
        {"Patlıcan", 0xFF1A0F1E, 0}, {"Kahve", 0xFF1C1410, 0}, {"Çikolata", 0xFF221611, 0}, {"Çelik", 0xFF171C24, 0},
        {"Slate", 0xFF1A2030, 0}, {"Kozmik", 0xFF0C0A1A, 0}, {"Siber", 0xFF08121A, 0}, {"Zümrüt", 0xFF08201A, 0},
        {"Gece yarısı", 0xFF050810, 0}, {"Duman", 0xFF22252B, 0}, {"Kızıl toprak", 0xFF1F110C, 0}, {"Buz mavisi", 0xFF0E1A22, 0},
    };

    /** {ad, vurgu, ikinci vurgu} */
    public static final Object[][] ACCENTS = {
        {"Mor", 0xFF8B6CFF, 0xFF22D3EE}, {"Turkuaz", 0xFF2DD4BF, 0xFF60A5FA}, {"Mavi", 0xFF4F8CFF, 0xFFA78BFA}, {"Gök mavisi", 0xFF38BDF8, 0xFF34D399},
        {"Yeşil", 0xFF34D399, 0xFFFACC15}, {"Limon", 0xFFA3E635, 0xFF22D3EE}, {"Sarı", 0xFFFACC15, 0xFFFB923C}, {"Turuncu", 0xFFFB923C, 0xFFF43F5E},
        {"Kırmızı", 0xFFF43F5E, 0xFFFB923C}, {"Pembe", 0xFFF472B6, 0xFFA78BFA}, {"Fuşya", 0xFFD946EF, 0xFF60A5FA}, {"Altın", 0xFFE0B04A, 0xFFF59E0B},
        {"Gümüş", 0xFFB6BCCB, 0xFF7C8AA5}, {"Mercan", 0xFFFF7A6B, 0xFFFFC857},
    };

    public static int styleCount() { return STYLES.length; }
    public static int accentCount() { return ACCENTS.length; }
    public static int total() { return STYLES.length * ACCENTS.length; }

    private static int mix(int a, int b, float t) {
        return Color.rgb((int) (Color.red(a) + (Color.red(b) - Color.red(a)) * t), (int) (Color.green(a) + (Color.green(b) - Color.green(a)) * t),
                (int) (Color.blue(a) + (Color.blue(b) - Color.blue(a)) * t));
    }

    /** Stil ve vurguya göre Theme alanlarını doldurur. style/accent -1 ise o kısım varsayılan kalır. */
    public static void apply(int style, int accent, int hue) {
        if (style >= 0 && style < STYLES.length) {
            int bg = (Integer) STYLES[style][1];
            boolean lt = (Integer) STYLES[style][2] == 1;
            Theme.light = lt;
            int w = lt ? Color.BLACK : Color.WHITE;
            Theme.BG = bg;
            if (lt) {
                Theme.SURFACE = mix(bg, Color.WHITE, 0.75f);
                Theme.SURFACE2 = mix(bg, Color.BLACK, 0.04f);
                Theme.SURFACE3 = mix(bg, Color.BLACK, 0.11f);
                Theme.TEXT = mix(bg, Color.BLACK, 0.92f);
                Theme.TEXT2 = mix(bg, Color.BLACK, 0.58f);
                Theme.TEXT3 = mix(bg, Color.BLACK, 0.40f);
            } else {
                Theme.SURFACE = mix(bg, Color.WHITE, 0.055f);
                Theme.SURFACE2 = mix(bg, Color.WHITE, 0.10f);
                Theme.SURFACE3 = mix(bg, Color.WHITE, 0.17f);
                Theme.TEXT = mix(bg, Color.WHITE, 0.93f);
                Theme.TEXT2 = mix(bg, Color.WHITE, 0.62f);
                Theme.TEXT3 = mix(bg, Color.WHITE, 0.38f);
            }
        }
        if (hue >= 0) {
            float[] hsv = {hue, Theme.light ? 0.78f : 0.62f, Theme.light ? 0.82f : 1f};
            Theme.ACCENT = Color.HSVToColor(hsv);
            hsv[0] = (hue + 150) % 360;
            Theme.ACCENT2 = Color.HSVToColor(hsv);
        } else if (accent >= 0 && accent < ACCENTS.length) {
            Theme.ACCENT = (Integer) ACCENTS[accent][1];
            Theme.ACCENT2 = (Integer) ACCENTS[accent][2];
            if (Theme.light) { Theme.ACCENT = mix(Theme.ACCENT, Color.BLACK, 0.22f); Theme.ACCENT2 = mix(Theme.ACCENT2, Color.BLACK, 0.28f); }
        }
    }
}
