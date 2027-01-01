package com.muzikyoneticisi;

import android.app.Activity;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.BitmapRegionDecoder;
import android.graphics.Color;
import android.graphics.Matrix;
import android.graphics.Rect;
import android.graphics.RectF;
import android.media.ExifInterface;
import android.util.LruCache;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.io.File;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Yerleşik fotoğraf görüntüleyici: klasördeki fotoğraflar arasında kaydır, sıkıştırarak zoom (yakınlaşınca tam çözünürlük), çift dokun, döndür, paylaş, bilgi. */
public final class PhotoViewer extends FrameLayout {
    public interface Host { void close(); void openExternal(File f); void share(File f); void trash(File f, Runnable done); }

    private static final class Img { Bitmap b; int origW, origH, sample; boolean exactMap; }

    private final Activity a;
    private final Host host;
    private final List<File> files;
    private int idx;
    private final ZoomImageView zoom;
    private final TextView counter, title;
    private final LinearLayout top, bottom;
    private boolean bars = true, closed, turning;
    private int rot;                 // elle döndürme (derece, 90'ın katı)
    private Img curImg;
    private volatile int gen;
    private BitmapRegionDecoder region;
    private String regionPath;
    private final ExecutorService ex = Executors.newSingleThreadExecutor();
    private final android.os.Handler h = new android.os.Handler(android.os.Looper.getMainLooper());
    private final LruCache<String, Img> cache = new LruCache<String, Img>(72 * 1024 * 1024) {
        @Override protected int sizeOf(String k, Img v) { return v.b.getByteCount(); }
    };

    public PhotoViewer(Activity a, List<File> files, int start, Host host) {
        super(a);
        this.a = a;
        this.host = host;
        this.files = new java.util.ArrayList<>(files);
        this.idx = Math.max(0, Math.min(files.size() - 1, start));
        setBackgroundColor(Color.BLACK);
        setClickable(true);

        zoom = new ZoomImageView(a);
        zoom.setMaxZoom(10f);
        zoom.setListener(new ZoomImageView.Listener() {
            @Override public void onTap() { toggleBars(); }
            @Override public void onSwipe(int dir) { turn(dir); }
            @Override public void onSettled() { sharpen(); }
        });
        addView(zoom, new FrameLayout.LayoutParams(-1, -1));

        top = new LinearLayout(a);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.setBackgroundColor(0xB3000000);
        top.setPadding(Theme.dp(4), Theme.dp(4), Theme.dp(10), Theme.dp(4));
        top.addView(btn(IconView.BACK, v -> close()), new LinearLayout.LayoutParams(Theme.dp(46), Theme.dp(46)));
        title = Theme.text(a, "", 15, Color.WHITE, true);
        title.setSingleLine(true);
        title.setEllipsize(android.text.TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(0, -2, 1f);
        tp.leftMargin = Theme.dp(4);
        top.addView(title, tp);
        counter = Theme.text(a, "", 13, 0xFFCCCCCC, true);
        top.addView(counter, new LinearLayout.LayoutParams(-2, -2));
        addView(top, new FrameLayout.LayoutParams(-1, -2, Gravity.TOP));

        bottom = new LinearLayout(a);
        bottom.setGravity(Gravity.CENTER);
        bottom.setBackgroundColor(0xB3000000);
        bottom.setPadding(Theme.dp(8), Theme.dp(6), Theme.dp(8), Theme.dp(8));
        bottom.addView(labeled(IconView.REFRESH, "Döndür", v -> rotate()), new LinearLayout.LayoutParams(0, -2, 1f));
        bottom.addView(labeled(IconView.SHARE, "Paylaş", v -> host.share(files.get(idx))), new LinearLayout.LayoutParams(0, -2, 1f));
        bottom.addView(labeled(IconView.INFO, "Bilgi", v -> info()), new LinearLayout.LayoutParams(0, -2, 1f));
        bottom.addView(labeled(IconView.TRASH, "Sil", v -> trashCurrent()), new LinearLayout.LayoutParams(0, -2, 1f));
        bottom.addView(labeled(IconView.FILE, "Başka uygulama", v -> host.openExternal(files.get(idx))), new LinearLayout.LayoutParams(0, -2, 1f));
        addView(bottom, new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM));

        zoom.post(() -> load(0));
    }

    private View btn(int icon, OnClickListener l) {
        FrameLayout b = new FrameLayout(a);
        b.setBackground(Theme.rippleCircle(0));
        b.addView(new IconView(a, icon, Color.WHITE), new FrameLayout.LayoutParams(Theme.dp(22), Theme.dp(22), Gravity.CENTER));
        b.setOnClickListener(l);
        return b;
    }

    private View labeled(int icon, String label, OnClickListener l) {
        LinearLayout c = new LinearLayout(a);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setGravity(Gravity.CENTER);
        c.setPadding(0, Theme.dp(4), 0, Theme.dp(2));
        c.setBackground(Theme.rippleCircle(0));
        c.addView(new IconView(a, icon, Color.WHITE), new LinearLayout.LayoutParams(Theme.dp(22), Theme.dp(22)));
        TextView t = Theme.text(a, label, 11, 0xFFDDDDDD, false);
        t.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
        lp.topMargin = Theme.dp(2);
        c.addView(t, lp);
        c.setOnClickListener(l);
        return c;
    }

    private void toggleBars() {
        bars = !bars;
        float dy = Theme.dp(80);
        top.animate().translationY(bars ? 0 : -dy).alpha(bars ? 1 : 0).setDuration(160).start();
        bottom.animate().translationY(bars ? 0 : dy).alpha(bars ? 1 : 0).setDuration(160).start();
    }

    /** Gösterilen fotoğrafı çöp kutusuna atar, sıradakine geçer. */
    private void trashCurrent() {
        if (closed || files.isEmpty()) return;
        final File f = files.get(idx);
        host.trash(f, () -> {
            if (closed) return;
            files.remove(f);
            if (files.isEmpty()) { close(); return; }
            if (idx >= files.size()) idx = files.size() - 1;
            rot = 0;
            curImg = null;
            load(0);
        });
    }

    public void back() { close(); }

    private void close() {
        if (closed) return;
        closed = true;
        gen++;
        ex.execute(() -> { try { if (region != null) region.recycle(); } catch (Throwable ignored) { } region = null; });
        ex.shutdown();
        host.close();
    }

    private void turn(int dir) {
        int next = idx + dir;
        if (next < 0 || next >= files.size() || turning) {
            if (next < 0 || next >= files.size()) Utils.toast(a, next < 0 ? "İlk fotoğraf" : "Son fotoğraf");
            return;
        }
        turning = true;
        final float w = getWidth() * 0.3f;
        zoom.animate().translationX(-dir * w).alpha(0f).setDuration(80).withEndAction(() -> {
            rot = 0;
            load(dir);
            zoom.setTranslationX(dir * w);
            zoom.animate().translationX(0).alpha(1f).setDuration(130).withEndAction(() -> turning = false).start();
        }).start();
        idx = next;
    }

    private void rotate() { rot = (rot + 90) % 360; curImg = null; load(0); }

    private String key(File f) { return f.getAbsolutePath() + "|" + f.lastModified() + "|" + rot; }

    private void load(int dir) {
        if (closed) return;
        final File f = files.get(idx);
        title.setText(f.getName());
        counter.setText((idx + 1) + " / " + files.size());
        final int my = ++gen;
        final String k = key(f);
        Img c = cache.get(k);
        if (c != null) { apply(c); prefetch(); return; }
        final int sw = a.getResources().getDisplayMetrics().widthPixels, shh = a.getResources().getDisplayMetrics().heightPixels;
        final int r0 = rot;
        ex.execute(() -> {
            if (gen != my || closed) return;
            final Img im = decode(f, r0, Math.max(sw, shh) * 2);
            h.post(() -> { if (gen == my && im != null) { cache.put(k, im); apply(im); prefetch(); } else if (gen == my) Utils.toast(a, "Fotoğraf açılamadı"); });
        });
    }

    private void apply(Img im) { curImg = im; zoom.setBitmap(im.b); }

    private void prefetch() {
        final int my = gen;
        final int sw = a.getResources().getDisplayMetrics().widthPixels, shh = a.getResources().getDisplayMetrics().heightPixels;
        for (int d = -1; d <= 1; d += 2) {
            final int q = idx + d;
            if (q < 0 || q >= files.size()) continue;
            final File f = files.get(q);
            if (cache.get(f.getAbsolutePath() + "|" + f.lastModified() + "|0") != null) continue;
            ex.execute(() -> {
                if (gen != my || closed) return;
                Img im = decode(f, 0, Math.max(sw, shh) * 2);
                if (im != null) cache.put(f.getAbsolutePath() + "|" + f.lastModified() + "|0", im);
            });
        }
    }

    private static int exifRot(String path) {
        try {
            int o = new ExifInterface(path).getAttributeInt(ExifInterface.TAG_ORIENTATION, 1);
            switch (o) {
                case ExifInterface.ORIENTATION_ROTATE_90: return 90;
                case ExifInterface.ORIENTATION_ROTATE_180: return 180;
                case ExifInterface.ORIENTATION_ROTATE_270: return 270;
                default: return 0;
            }
        } catch (Throwable t) { return 0; }
    }

    private static Img decode(File f, int manualRot, int maxDim) {
        try {
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inJustDecodeBounds = true;
            BitmapFactory.decodeFile(f.getAbsolutePath(), o);
            if (o.outWidth <= 0 || o.outHeight <= 0) return null;
            int s = 1;
            while (Math.max(o.outWidth, o.outHeight) / s > maxDim) s *= 2;
            BitmapFactory.Options d = new BitmapFactory.Options();
            d.inSampleSize = s;
            d.inPreferredConfig = Bitmap.Config.ARGB_8888;
            Bitmap b = BitmapFactory.decodeFile(f.getAbsolutePath(), d);
            if (b == null) return null;
            int er = exifRot(f.getAbsolutePath());
            int total = (er + manualRot) % 360;
            Img im = new Img();
            im.origW = o.outWidth; im.origH = o.outHeight; im.sample = s;
            im.exactMap = total == 0;
            if (total != 0) {
                Matrix m = new Matrix();
                m.postRotate(total);
                Bitmap r = Bitmap.createBitmap(b, 0, 0, b.getWidth(), b.getHeight(), m, true);
                if (r != b) b.recycle();
                b = r;
            }
            im.b = b;
            return im;
        } catch (Throwable t) {
            return null;
        }
    }

    /** Yakınlaşınca: görünen bölgeyi dosyadan tam çözünürlükte okur. */
    private void sharpen() {
        if (closed || curImg == null || turning) return;
        if (zoom.zoom() < 1.3f) { zoom.clearOverlay(); return; }
        if (!curImg.exactMap || curImg.sample < 2) return;   // zaten tam çözünürlükte
        final Img im = curImg;
        final File f = files.get(idx);
        final int my = gen;
        final RectF vis = zoom.visibleBase();
        final float sc = zoom.scaleNow();
        if (vis.width() < 2 || vis.height() < 2) return;
        ex.execute(() -> {
            if (gen != my || closed) return;
            try {
                if (region == null || !f.getAbsolutePath().equals(regionPath)) {
                    if (region != null) region.recycle();
                    region = BitmapRegionDecoder.newInstance(f.getAbsolutePath(), false);
                    regionPath = f.getAbsolutePath();
                }
                int s = im.sample;
                Rect r = new Rect(Math.max(0, (int) Math.floor(vis.left * s)), Math.max(0, (int) Math.floor(vis.top * s)),
                        Math.min(im.origW, (int) Math.ceil(vis.right * s)), Math.min(im.origH, (int) Math.ceil(vis.bottom * s)));
                if (r.width() < 2 || r.height() < 2) return;
                float needW = vis.width() * sc;
                int in = 1;
                while (r.width() / (in * 2f) >= needW) in *= 2;
                BitmapFactory.Options o = new BitmapFactory.Options();
                o.inSampleSize = in;
                final Bitmap ob = region.decodeRegion(r, o);
                if (ob == null) return;
                final RectF base = new RectF(r.left / (float) s, r.top / (float) s, r.right / (float) s, r.bottom / (float) s);
                h.post(() -> { if (gen == my) zoom.setOverlay(ob, base); });
            } catch (Throwable t) { /* bölge okunamadı: düşük çözünürlük kalır */ }
        });
    }

    private void info() {
        File f = files.get(idx);
        StringBuilder sb = new StringBuilder();
        sb.append("Ad: ").append(f.getName()).append('\n');
        if (curImg != null) sb.append("Boyut: ").append(curImg.origW).append(" × ").append(curImg.origH).append(" px\n");
        sb.append("Dosya boyu: ").append(Utils.size(f.length())).append('\n');
        sb.append("Tarih: ").append(Utils.date(f.lastModified())).append('\n');
        try {
            ExifInterface e = new ExifInterface(f.getAbsolutePath());
            String mk = e.getAttribute(ExifInterface.TAG_MAKE), md = e.getAttribute(ExifInterface.TAG_MODEL), dt = e.getAttribute(ExifInterface.TAG_DATETIME);
            if (md != null) sb.append("Kamera: ").append(mk != null ? mk + " " : "").append(md).append('\n');
            if (dt != null) sb.append("Çekim: ").append(dt).append('\n');
        } catch (Throwable ignored) { }
        String p = f.getAbsolutePath(), base = Storage.primary().getAbsolutePath();
        sb.append("Yer: ").append(p.startsWith(base) ? "Dahili" + p.substring(base.length()) : p);
        new android.app.AlertDialog.Builder(a).setTitle("Fotoğraf bilgisi").setMessage(sb.toString()).setPositiveButton("Tamam", null).show();
    }
}
