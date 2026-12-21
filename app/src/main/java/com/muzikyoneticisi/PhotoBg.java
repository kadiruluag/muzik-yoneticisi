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
        return new LayerDrawable(new Drawable[]{new ColorDrawable(Theme.BG), new PhotoDrawable(b, a)});
    }
}
