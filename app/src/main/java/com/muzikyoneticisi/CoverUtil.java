package com.muzikyoneticisi;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;

import java.io.ByteArrayOutputStream;

/** Kapak resmini etikete uygun hale getirir. */
public final class CoverUtil {
    private CoverUtil() {}

    public static final int MAX_SIDE = 1400;

    /** {bytes, mime} döndürür; çözülemezse null. Büyük görselleri küçültür. */
    public static Object[] prepare(byte[] raw) {
        if (raw == null || raw.length < 16) return null;
        try {
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inJustDecodeBounds = true;
            BitmapFactory.decodeByteArray(raw, 0, raw.length, o);
            if (o.outWidth <= 0 || o.outHeight <= 0) return null;
            String mime = Id3.sniffMime(raw, o.outMimeType);
            boolean standard = mime.equals("image/jpeg") || mime.equals("image/png");
            if (standard && o.outWidth <= MAX_SIDE && o.outHeight <= MAX_SIDE && raw.length < 3_500_000) {
                return new Object[]{raw, mime};
            }
            o.inSampleSize = Thumbs.sample(o.outWidth, o.outHeight, MAX_SIDE);
            o.inJustDecodeBounds = false;
            Bitmap b = BitmapFactory.decodeByteArray(raw, 0, raw.length, o);
            if (b == null) return null;
            int w = b.getWidth(), h = b.getHeight();
            int m = Math.max(w, h);
            if (m > MAX_SIDE) {
                float s = MAX_SIDE / (float) m;
                b = Bitmap.createScaledBitmap(b, Math.round(w * s), Math.round(h * s), true);
            }
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            b.compress(Bitmap.CompressFormat.JPEG, 92, out);
            return new Object[]{out.toByteArray(), "image/jpeg"};
        } catch (Throwable t) {
            return null;
        }
    }

    public static String describe(byte[] data) {
        try {
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inJustDecodeBounds = true;
            BitmapFactory.decodeByteArray(data, 0, data.length, o);
            return o.outWidth + "×" + o.outHeight + " · " + Utils.size(data.length);
        } catch (Throwable t) {
            return Utils.size(data.length);
        }
    }
}
