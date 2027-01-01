package com.muzikyoneticisi;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.media.MediaMetadataRetriever;
import android.media.ThumbnailUtils;
import android.os.Handler;
import android.os.Looper;
import android.provider.MediaStore;
import android.util.LruCache;

import java.io.File;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Arka planda kapak / etiket / küçük resim yükler ve önbelleğe alır. */
public final class Thumbs {
    public static final class Meta {
        public String title = "", artist = "", album = "";
        public long duration;
        public int bitrate;
        public Bitmap cover;
        public boolean hasCover;
        public int children = -1;
    }

    public interface Callback { void done(Meta m, Bitmap b); }

    private static final Thumbs INST = new Thumbs();
    public static Thumbs get() { return INST; }

    private final ExecutorService ex = Executors.newFixedThreadPool(3);
    private final Handler main = new Handler(Looper.getMainLooper());
    private final LruCache<String, Meta> metas = new LruCache<>(1500);
    private final LruCache<String, Bitmap> bitmaps = new LruCache<String, Bitmap>(24 * 1024 * 1024) {
        @Override protected int sizeOf(String k, Bitmap b) { return b.getByteCount(); }
    };

    // ızgara görünümü için daha büyük önizlemeler (ayrı önbellek)
    private final LruCache<String, Bitmap> big = new LruCache<String, Bitmap>(28 * 1024 * 1024) {
        @Override protected int sizeOf(String k, Bitmap b) { return b.getByteCount(); }
    };

    private Thumbs() {}

    private static String bigKey(File f, int px) { return key(f) + "|" + (px / 64); }

    public Bitmap cachedBig(File f, int px) { return big.get(bigKey(f, px)); }

    public void loadBig(File f, int px, Callback cb) {
        final String k = bigKey(f, px);
        ex.execute(() -> {
            Bitmap b = big.get(k);
            if (b == null) {
                try {
                    if (Utils.kindOf(f) == Utils.K_VIDEO) {
                        b = ThumbnailUtils.createVideoThumbnail(f.getAbsolutePath(), MediaStore.Images.Thumbnails.MINI_KIND);
                    } else {
                        BitmapFactory.Options o = new BitmapFactory.Options();
                        o.inJustDecodeBounds = true;
                        BitmapFactory.decodeFile(f.getAbsolutePath(), o);
                        o.inSampleSize = sample(o.outWidth, o.outHeight, px);
                        o.inJustDecodeBounds = false;
                        b = BitmapFactory.decodeFile(f.getAbsolutePath(), o);
                        if (b != null) {
                            int deg = 0;
                            try {
                                int or = new android.media.ExifInterface(f.getAbsolutePath()).getAttributeInt(android.media.ExifInterface.TAG_ORIENTATION, 1);
                                deg = or == android.media.ExifInterface.ORIENTATION_ROTATE_90 ? 90 : or == android.media.ExifInterface.ORIENTATION_ROTATE_180 ? 180 : or == android.media.ExifInterface.ORIENTATION_ROTATE_270 ? 270 : 0;
                            } catch (Throwable ignored) { }
                            if (deg != 0) {
                                android.graphics.Matrix mx = new android.graphics.Matrix();
                                mx.postRotate(deg);
                                Bitmap r = Bitmap.createBitmap(b, 0, 0, b.getWidth(), b.getHeight(), mx, true);
                                if (r != b) b.recycle();
                                b = r;
                            }
                        }
                    }
                } catch (Throwable ignored) { }
                if (b != null) big.put(k, b);
            }
            final Bitmap fb = b;
            main.post(() -> cb.done(null, fb));
        });
    }

    private static String key(File f) { return f.getAbsolutePath() + "|" + f.lastModified() + "|" + f.length(); }

    public Meta cachedMeta(File f) { return metas.get(key(f)); }
    public Bitmap cachedBitmap(File f) { return bitmaps.get(key(f)); }

    public void clear() { metas.evictAll(); bitmaps.evictAll(); big.evictAll(); }

    public void invalidate(File f) {
        String p = f.getAbsolutePath();
        for (String k : metas.snapshot().keySet()) if (k.startsWith(p + "|")) metas.remove(k);
        for (String k : bitmaps.snapshot().keySet()) if (k.startsWith(p + "|")) bitmaps.remove(k);
        for (String k : big.snapshot().keySet()) if (k.startsWith(p + "|")) big.remove(k);
    }

    public void loadAudio(File f, Callback cb) {
        final String k = key(f);
        ex.execute(() -> {
            Meta m = metas.get(k);
            if (m == null) {
                m = readAudio(f);
                metas.put(k, m);
            }
            final Meta fm = m;
            main.post(() -> cb.done(fm, fm.cover));
        });
    }

    public void loadImage(File f, int px, Callback cb) {
        final String k = key(f);
        ex.execute(() -> {
            Bitmap b = bitmaps.get(k);
            if (b == null) {
                try {
                    if (Utils.kindOf(f) == Utils.K_VIDEO) {
                        b = ThumbnailUtils.createVideoThumbnail(f.getAbsolutePath(), MediaStore.Images.Thumbnails.MINI_KIND);
                    } else {
                        BitmapFactory.Options o = new BitmapFactory.Options();
                        o.inJustDecodeBounds = true;
                        BitmapFactory.decodeFile(f.getAbsolutePath(), o);
                        o.inSampleSize = sample(o.outWidth, o.outHeight, px);
                        o.inJustDecodeBounds = false;
                        b = BitmapFactory.decodeFile(f.getAbsolutePath(), o);
                    }
                } catch (Throwable ignored) { }
                if (b != null) bitmaps.put(k, b);
            }
            final Bitmap fb = b;
            main.post(() -> cb.done(null, fb));
        });
    }

    public void loadChildren(File dir, Callback cb) {
        final String k = key(dir);
        ex.execute(() -> {
            Meta m = metas.get(k);
            if (m == null) {
                m = new Meta();
                String[] l = dir.list();
                m.children = l == null ? 0 : l.length;
                metas.put(k, m);
            }
            final Meta fm = m;
            main.post(() -> cb.done(fm, null));
        });
    }

    public static int sample(int w, int h, int target) {
        int s = 1;
        int m = Math.max(w, h);
        while (m / (s * 2) >= target) s *= 2;
        return s;
    }

    public static Bitmap decode(byte[] data, int target) {
        try {
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inJustDecodeBounds = true;
            BitmapFactory.decodeByteArray(data, 0, data.length, o);
            o.inSampleSize = sample(o.outWidth, o.outHeight, target);
            o.inJustDecodeBounds = false;
            return BitmapFactory.decodeByteArray(data, 0, data.length, o);
        } catch (Throwable t) {
            return null;
        }
    }

    private String hiPath = "";
    private Bitmap hiBmp;

    /** Tam ekran için yüksek çözünürlüklü kapak (önizleme 160 px olduğundan bulanık olurdu). */
    public void loadCoverHi(final File f, final int px, final java.util.function.Consumer<Bitmap> cb) {
        final String k = f.getAbsolutePath();
        if (k.equals(hiPath) && hiBmp != null) { cb.accept(hiBmp); return; }
        ex.execute(() -> {
            Bitmap bm = null;
            try {
                byte[] pic = null;
                if (Aiff.is(f)) { Aiff.Info in = Aiff.read(f); pic = in.tag.cover; }
                else {
                    MediaMetadataRetriever r = new MediaMetadataRetriever();
                    try { r.setDataSource(k); pic = r.getEmbeddedPicture(); } finally { try { r.release(); } catch (Throwable ignored) { } }
                }
                if (pic != null) bm = decode(pic, px);
            } catch (Throwable ignored) { }
            final Bitmap fb = bm;
            if (fb != null) { hiPath = k; hiBmp = fb; }
            main.post(() -> cb.accept(fb));
        });
    }

    private static Meta readAudio(File f) {
        Meta m = new Meta();
        if (Aiff.is(f)) {
            try {
                Aiff.Info in = Aiff.read(f);
                m.title = nz(in.tag.title); m.artist = nz(in.tag.artist); m.album = nz(in.tag.album);
                m.duration = in.durationMs; m.bitrate = in.bitrateKbps;
                if (in.tag.cover != null) { m.hasCover = true; m.cover = decode(in.tag.cover, 160); }
            } catch (Throwable ignored) { }
            return m;
        }
        MediaMetadataRetriever r = new MediaMetadataRetriever();
        try {
            r.setDataSource(f.getAbsolutePath());
            m.title = nz(r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE));
            m.artist = nz(r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST));
            m.album = nz(r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUM));
            String d = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION);
            String br = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_BITRATE);
            try { if (d != null) m.duration = Long.parseLong(d); } catch (Exception ignored) { }
            try { if (br != null) m.bitrate = Integer.parseInt(br) / 1000; } catch (Exception ignored) { }
            byte[] pic = r.getEmbeddedPicture();
            if (pic != null) {
                m.hasCover = true;
                m.cover = decode(pic, 160);
            }
        } catch (Throwable ignored) {
        } finally {
            try { r.release(); } catch (Throwable ignored) { }
        }
        return m;
    }

    private static String nz(String s) { return s == null ? "" : Id3.fixMojibake(s.trim()); }
}
