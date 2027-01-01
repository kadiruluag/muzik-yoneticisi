package com.muzikyoneticisi;

import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.pdf.PdfRenderer;
import android.os.Handler;
import android.os.Looper;
import android.os.ParcelFileDescriptor;
import android.util.LruCache;
import java.io.File;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** PDF sayfa sayısı (40 sayfadan uzunsa e-kitap sayılır) ve ilk sayfa önizlemesi; arka planda, önbellekli. */
public final class EbookStats {
    private EbookStats() {}

    public static final int MIN_PAGES = 40;   // bunun ÜZERİ e-kitap
    public interface PagesCb { void done(int pages); }
    public interface CoverCb { void done(Bitmap b); }

    private static final ConcurrentHashMap<String, Integer> PAGES = new ConcurrentHashMap<>();
    private static final LruCache<String, Bitmap> COVERS = new LruCache<>(48);
    private static final ExecutorService EX = Executors.newSingleThreadExecutor();   // PdfRenderer: aynı anda tek sayfa
    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    public static boolean isPdf(File f) { return Utils.ext(f.getName()).equals("pdf"); }
    public static boolean isEbook(int pages) { return pages > MIN_PAGES; }

    private static String key(File f) { return f.getAbsolutePath() + "|" + f.lastModified() + "|" + f.length(); }

    /** Önbellekte varsa sayfa sayısı, yoksa -2 (hesaplanmadı); -1 = okunamadı. */
    public static int cached(File f) { Integer v = PAGES.get(key(f)); return v == null ? -2 : v; }

    /** Doğrudan (çağıran iş parçacığında) sayfa sayısı; -1 okunamadı / şifreli. */
    public static int pagesNow(File f) {
        String k = key(f);
        Integer c = PAGES.get(k);
        if (c != null) return c;
        int n = -1;
        ParcelFileDescriptor fd = null;
        PdfRenderer r = null;
        try {
            fd = ParcelFileDescriptor.open(f, ParcelFileDescriptor.MODE_READ_ONLY);
            r = new PdfRenderer(fd);
            n = r.getPageCount();
        } catch (Throwable ignored) {
        } finally {
            try { if (r != null) r.close(); } catch (Throwable ignored) { }
            try { if (fd != null) fd.close(); } catch (Throwable ignored) { }
        }
        PAGES.put(k, n);
        return n;
    }

    public static void pages(File f, PagesCb cb) {
        int c = cached(f);
        if (c != -2) { cb.done(c); return; }
        EX.execute(() -> { final int n = pagesNow(f); MAIN.post(() -> cb.done(n)); });
    }

    private static final java.util.concurrent.ExecutorService HD = java.util.concurrent.Executors.newSingleThreadExecutor();

    /** İlk sayfanın yüksek çözünürlüklü hali (önbelleğe alınmaz). */
    public static void coverHd(File f, int widthPx, CoverCb cb) {
        HD.execute(() -> {
            Bitmap out = null;
            ParcelFileDescriptor fd = null;
            PdfRenderer r = null;
            PdfRenderer.Page pg = null;
            try {
                fd = ParcelFileDescriptor.open(f, ParcelFileDescriptor.MODE_READ_ONLY);
                r = new PdfRenderer(fd);
                pg = r.openPage(0);
                float asp = pg.getHeight() / (float) Math.max(1, pg.getWidth());
                int w = widthPx, h = Math.max(1, Math.round(widthPx * asp));
                if ((long) w * h > 9_000_000L) { float k = (float) Math.sqrt(9_000_000.0 / ((double) w * h)); w = Math.round(w * k); h = Math.round(h * k); }
                out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
                out.eraseColor(Color.WHITE);
                pg.render(out, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY);
            } catch (Throwable t) {
                out = null;
            } finally {
                try { if (pg != null) pg.close(); } catch (Throwable ignored) { }
                try { if (r != null) r.close(); } catch (Throwable ignored) { }
                try { if (fd != null) fd.close(); } catch (Throwable ignored) { }
            }
            final Bitmap fb = out;
            MAIN.post(() -> cb.done(fb));
        });
    }

    public static Bitmap cachedCover(File f) { return COVERS.get(key(f)); }

    /** İlk sayfanın küçük önizlemesi. */
    public static void cover(File f, int widthPx, CoverCb cb) {
        final String k = key(f);
        Bitmap c = COVERS.get(k);
        if (c != null) { cb.done(c); return; }
        EX.execute(() -> {
            Bitmap out = null;
            ParcelFileDescriptor fd = null;
            PdfRenderer r = null;
            PdfRenderer.Page pg = null;
            try {
                fd = ParcelFileDescriptor.open(f, ParcelFileDescriptor.MODE_READ_ONLY);
                r = new PdfRenderer(fd);
                PAGES.put(k, r.getPageCount());
                pg = r.openPage(0);
                int w = widthPx, h = Math.max(1, Math.round(widthPx * (pg.getHeight() / (float) Math.max(1, pg.getWidth()))));
                out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
                out.eraseColor(Color.WHITE);
                pg.render(out, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY);
            } catch (Throwable t) {
                out = null;
            } finally {
                try { if (pg != null) pg.close(); } catch (Throwable ignored) { }
                try { if (r != null) r.close(); } catch (Throwable ignored) { }
                try { if (fd != null) fd.close(); } catch (Throwable ignored) { }
            }
            final Bitmap fb = out;
            if (fb != null) COVERS.put(k, fb);
            MAIN.post(() -> cb.done(fb));
        });
    }
}
