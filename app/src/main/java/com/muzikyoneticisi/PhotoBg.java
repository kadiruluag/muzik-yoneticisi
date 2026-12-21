package com.muzikyoneticisi;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.LayerDrawable;
import android.net.Uri;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;

/** Kendi fotoğrafını uygulama arka planı yapma: görünürlük, bulanıklık, karartma, siyah-beyaz ve renk tonu. */
public final class PhotoBg {
    private PhotoBg() {}

    private static Bitmap processed;
    private static String processedKey = "";

    public static File file(Context c) { return new File(c.getApplicationContext().getFilesDir(), "bg_photo.jpg"); }

    public static boolean enabled(Context c) { return Prefs.flag("bg_on", false) && file(c).exists(); }

    public static void invalidate() { processed = null; processedKey = ""; }

    /** Seçilen fotoğrafı küçültüp uygulama içine kopyalar. */
    public static boolean save(Context c, Uri uri) {
        try {
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inJustDecodeBounds = true;
            try (InputStream in = c.getContentResolver().openInputStream(uri)) { BitmapFactory.decodeStream(in, null, o); }
            int s = 1;
            while (o.outWidth / (s * 2) >= 1500 || o.outHeight / (s * 2) >= 1500) s *= 2;
            o = new BitmapFactory.Options();
            o.inSampleSize = s;
            Bitmap b;
            try (InputStream in = c.getContentResolver().openInputStream(uri)) { b = BitmapFactory.decodeStream(in, null, o); }
            if (b == null) return false;
            try (FileOutputStream out = new FileOutputStream(file(c))) { b.compress(Bitmap.CompressFormat.JPEG, 90, out); }
            b.recycle();
            Prefs.putFlag("bg_on", true);
            invalidate();
            return true;
        } catch (Exception e) { return false; }
    }

    public static void remove(Context c) {
        file(c).delete();
        Prefs.putFlag("bg_on", false);
        invalidate();
    }

    private static String key() {
        return Prefs.get("bg_blur", "0") + "|" + Prefs.get("bg_dim", "38") + "|" + Prefs.flag("bg_gray", false) + "|" + Prefs.get("bg_hue", "-1") + "|" + Prefs.get("bg_sat", "100");
    }

    private static int gi(String k, int def) { try { return Integer.parseInt(Prefs.get(k, "" + def)); } catch (Exception e) { return def; } }

    /** Ayarlara göre işlenmiş fotoğraf (önbellekli). */
    public static Bitmap bitmap(Context c) {
        if (!enabled(c)) return null;
        String k = key();
        if (processed != null && k.equals(processedKey)) return processed;
        Bitmap src = BitmapFactory.decodeFile(file(c).getAbsolutePath());
        if (src == null) return null;
        int blur = gi("bg_blur", 0), dim = gi("bg_dim", 38), hue = gi("bg_hue", -1), sat = gi("bg_sat", 100);
        boolean gray = Prefs.flag("bg_gray", false);
        Bitmap b = src;
        if (blur > 0) {
            int f = 1 + blur / 2;
            Bitmap small = Bitmap.createScaledBitmap(src, Math.max(8, src.getWidth() / (f * 2)), Math.max(8, src.getHeight() / (f * 2)), true);
            b = Bitmap.createScaledBitmap(small, src.getWidth(), src.getHeight(), true);
            small.recycle();
            if (b != src) src.recycle();
        }
        Bitmap out = Bitmap.createBitmap(b.getWidth(), b.getHeight(), Bitmap.Config.ARGB_8888);
        Canvas cv = new Canvas(out);
        Paint p = new Paint(Paint.FILTER_BITMAP_FLAG);
        ColorMatrix cm = new ColorMatrix();
        cm.setSaturation(gray ? 0f : sat / 100f);
        p.setColorFilter(new ColorMatrixColorFilter(cm));
        cv.drawBitmap(b, 0, 0, p);
        if (hue >= 0) {
            Paint t = new Paint();
            t.setColor(Color.HSVToColor(110, new float[]{hue, 0.85f, 0.95f}));
            cv.drawRect(0, 0, out.getWidth(), out.getHeight(), t);
        }
        if (dim > 0) {
            Paint d = new Paint();
            d.setColor(Color.argb(Math.min(220, dim * 255 / 100), 0, 0, 0));
            cv.drawRect(0, 0, out.getWidth(), out.getHeight(), d);
        }
        b.recycle();
        processed = out;
        processedKey = k;
        return out;
    }

    private static float lumCache = -1f;
    private static String lumKey = "";

    /** İşlenmiş fotoğrafın ortalama parlaklığı (0 siyah, 1 beyaz). */
    public static float luminance(Context c) {
        Bitmap b = bitmap(c);
        if (b == null) return 0f;
        String k = key() + "|" + b.getWidth() + "x" + b.getHeight();
        if (lumCache >= 0 && k.equals(lumKey)) return lumCache;
        Bitmap s = Bitmap.createScaledBitmap(b, 24, 24, true);
        double sum = 0;
        for (int y = 0; y < 24; y++) for (int x = 0; x < 24; x++) {
            int p = s.getPixel(x, y);
            sum += (0.2126 * Color.red(p) + 0.7152 * Color.green(p) + 0.0722 * Color.blue(p)) / 255.0;
        }
        if (s != b) s.recycle();
        lumCache = (float) (sum / 576.0);
        lumKey = k;
        return lumCache;
    }

    public static float photoAlpha() { return Math.max(0, Math.min(100, gi("bg_alpha", 55))) / 100f; }

    /** Fotoğraf parlaksa true: yazılar siyah, koyuysa false: yazılar beyaz olmalı. */
    public static boolean wantLightTheme(Context c) {
        float a = photoAlpha();
        float base = Prefs.flag("light", false) ? 0.95f : 0.05f;
        return a * luminance(c) + (1f - a) * base > 0.5f;
    }

    /** Okunabilirlik için fotoğrafın üstüne gereken yarı saydam örtü (beyaz ya da siyah), yoksa 0. */
    public static int scrim(Context c, boolean lightTheme) {
        float a = photoAlpha();
        float le = a * luminance(c) + (1f - a) * (lightTheme ? 0.95f : 0.05f);
        if (lightTheme) {
            float t = 0.80f;
            if (le >= t) return 0;
            float s = Math.min(0.6f, (t - le) / (1f - le));
            return Color.argb(Math.round(s * 255), 255, 255, 255);
        }
        float t = 0.26f;
        if (le <= t) return 0;
        float s = Math.min(0.6f, 1f - t / le);
        return Color.argb(Math.round(s * 255), 0, 0, 0);
    }

    /** Fotoğrafı ortadan kırparak ekranı kaplayan, görünürlüğü ayarlanabilir çizim. */
    private static final class PhotoDrawable extends Drawable {
        private final Bitmap bmp;
        private final Paint paint = new Paint(Paint.FILTER_BITMAP_FLAG);

        PhotoDrawable(Bitmap b, int alpha) { bmp = b; paint.setAlpha(alpha); }

        @Override public void draw(Canvas c) {
            if (bmp == null) return;
            Matrix m = new Matrix();
            float s = Math.max(getBounds().width() / (float) bmp.getWidth(), getBounds().height() / (float) bmp.getHeight());
            m.postScale(s, s);
            m.postTranslate((getBounds().width() - bmp.getWidth() * s) / 2f, (getBounds().height() - bmp.getHeight() * s) / 2f);
            c.save();
            c.clipRect(getBounds());
            if (BassFx.enabled) {
                c.translate(BassFx.dx, BassFx.dy);
                c.scale(BassFx.sc, BassFx.sc, getBounds().width() / 2f, getBounds().height() / 2f);
            }
            c.drawBitmap(bmp, m, paint);
            c.restore();
        }
        @Override public void setAlpha(int a) { paint.setAlpha(a); }
        @Override public void setColorFilter(ColorFilter cf) { }
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }

    /** Sayfa arka planı: düz renk, fotoğraf açıksa renk + fotoğraf katmanı. */
    public static Drawable page(Context c) {
        Bitmap b = bitmap(c);
        if (b == null) return new ColorDrawable(Theme.BG);
        int a = Math.max(0, Math.min(255, gi("bg_alpha", 55) * 255 / 100));
        int sc = Theme.autoPhoto ? scrim(c, Theme.light) : 0;
        if (sc != 0) return new LayerDrawable(new Drawable[]{new ColorDrawable(Theme.BG), new PhotoDrawable(b, a), new ColorDrawable(sc)});
        return new LayerDrawable(new Drawable[]{new ColorDrawable(Theme.BG), new PhotoDrawable(b, a)});
    }
}
