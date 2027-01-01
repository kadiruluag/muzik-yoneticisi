package com.muzikyoneticisi;

import android.app.Activity;
import android.content.res.ColorStateList;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.Matrix;
import android.graphics.RectF;
import android.graphics.pdf.PdfRenderer;
import android.os.ParcelFileDescriptor;
import android.text.InputType;
import android.util.LruCache;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;
import java.io.File;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Yerleşik PDF okuyucu: sayfa çevirme, sıkıştırarak zoom (yakınlaşınca yazı keskin yeniden çizilir), gece modu, sayfaya git, kaldığın yerden devam. */
public final class PdfViewer extends FrameLayout {
    public interface Host { void close(); void openExternal(File f); void share(File f); }

    private static final class Pg { Bitmap b; float pw, ph; }

    private final Activity a;
    private final Host host;
    private final File file;
    private final ZoomImageView zoom;
    private final TextView counter, title;
    private final SeekBar seek;
    private final LinearLayout top, bottom;
    private final TextView seekLabel;
    private PdfRenderer renderer;
    private ParcelFileDescriptor fd;
    private int pages, cur = -1;
    private volatile int gen;
    private boolean bars = true, night, closed, turning;
    private Pg curPg;
    private final ExecutorService ex = Executors.newSingleThreadExecutor();
    private final android.os.Handler h = new android.os.Handler(android.os.Looper.getMainLooper());
    private final LruCache<Integer, Pg> cache = new LruCache<Integer, Pg>(48 * 1024 * 1024) {
        @Override protected int sizeOf(Integer k, Pg v) { return v.b.getByteCount(); }
    };

    public PdfViewer(Activity a, File f, Host host) {
        super(a);
        this.a = a;
        this.host = host;
        this.file = f;
        setBackgroundColor(0xFF23262D);
        setClickable(true);
        setKeepScreenOn(true);
        try {
            fd = ParcelFileDescriptor.open(f, ParcelFileDescriptor.MODE_READ_ONLY);
            renderer = new PdfRenderer(fd);
            pages = renderer.getPageCount();
        } catch (Throwable t) {
            renderer = null;
            pages = 0;
        }
        night = Prefs.flag("pdf_night", false);

        zoom = new ZoomImageView(a);
        zoom.setMaxZoom(8f);
        zoom.setInvert(night);
        zoom.setListener(new ZoomImageView.Listener() {
            @Override public void onTap() { toggleBars(); }
            @Override public void onSwipe(int dir) { turn(dir); }
            @Override public void onSettled() { sharpen(); }
        });
        addView(zoom, new FrameLayout.LayoutParams(-1, -1));

        top = new LinearLayout(a);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.setBackgroundColor(0xE6151719);
        top.setPadding(Theme.dp(4), Theme.dp(4), Theme.dp(4), Theme.dp(4));
        top.addView(btn(IconView.BACK, v -> close()), new LinearLayout.LayoutParams(Theme.dp(46), Theme.dp(46)));
        title = Theme.text(a, f.getName(), 15, Color.WHITE, true);
        title.setSingleLine(true);
        title.setEllipsize(android.text.TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(0, -2, 1f);
        tp.leftMargin = Theme.dp(4);
        top.addView(title, tp);
        counter = Theme.text(a, "", 13, Color.WHITE, true);
        counter.setPadding(Theme.dp(10), Theme.dp(8), Theme.dp(10), Theme.dp(8));
        counter.setBackground(Theme.rounded(0x33FFFFFF, 16));
        counter.setOnClickListener(v -> askPage());
        top.addView(counter, new LinearLayout.LayoutParams(-2, -2));
        top.addView(btn(IconView.EYE, v -> toggleNight()), new LinearLayout.LayoutParams(Theme.dp(46), Theme.dp(46)));
        top.addView(btn(IconView.SHARE, v -> host.share(file)), new LinearLayout.LayoutParams(Theme.dp(46), Theme.dp(46)));
        addView(top, new FrameLayout.LayoutParams(-1, -2, Gravity.TOP));

        bottom = new LinearLayout(a);
        bottom.setOrientation(LinearLayout.VERTICAL);
        bottom.setBackgroundColor(0xE6151719);
        bottom.setPadding(Theme.dp(14), Theme.dp(8), Theme.dp(14), Theme.dp(10));
        seekLabel = Theme.text(a, "", 12, 0xFFB8BECC, false);
        seekLabel.setGravity(Gravity.CENTER);
        bottom.addView(seekLabel, new LinearLayout.LayoutParams(-1, -2));
        seek = new SeekBar(a);
        seek.setMax(Math.max(1, pages - 1));
        seek.setProgressTintList(ColorStateList.valueOf(Theme.ACCENT));
        seek.setThumbTintList(ColorStateList.valueOf(Theme.ACCENT));
        seek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar s, int p, boolean user) { if (user) seekLabel.setText("Sayfa " + (p + 1) + " / " + pages); }
            @Override public void onStartTrackingTouch(SeekBar s) { }
            @Override public void onStopTrackingTouch(SeekBar s) { seekLabel.setText(""); show(s.getProgress()); }
        });
        bottom.addView(seek, new LinearLayout.LayoutParams(-1, -2));
        addView(bottom, new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM));

        if (renderer == null || pages <= 0) {
            Utils.toast(a, "Bu PDF açılamadı (şifreli ya da bozuk olabilir)");
            h.post(() -> host.openExternal(file));
            h.post(host::close);
            return;
        }
        final int start = Math.max(0, Math.min(pages - 1, Prefs.geti("pdfpg:" + f.getAbsolutePath(), 0)));
        zoom.post(() -> show(start));
    }

    private View btn(int icon, OnClickListener l) {
        FrameLayout b = new FrameLayout(a);
        b.setBackground(Theme.rippleCircle(0));
        b.addView(new IconView(a, icon, Color.WHITE), new FrameLayout.LayoutParams(Theme.dp(22), Theme.dp(22), Gravity.CENTER));
        b.setOnClickListener(l);
        return b;
    }

    private void toggleBars() {
        bars = !bars;
        float dy = Theme.dp(70);
        top.animate().translationY(bars ? 0 : -dy).alpha(bars ? 1 : 0).setDuration(160).start();
        bottom.animate().translationY(bars ? 0 : dy).alpha(bars ? 1 : 0).setDuration(160).start();
    }

    private void toggleNight() {
        night = !night;
        Prefs.putFlag("pdf_night", night);
        zoom.setInvert(night);
        Utils.toast(a, night ? "Gece modu açık" : "Gece modu kapalı");
    }

    private void askPage() {
        final EditText et = new EditText(a);
        et.setInputType(InputType.TYPE_CLASS_NUMBER);
        et.setHint("1 – " + pages);
        new android.app.AlertDialog.Builder(a).setTitle("Sayfaya git").setView(et)
                .setPositiveButton("Git", (d, w) -> {
                    try { show(Integer.parseInt(et.getText().toString().trim()) - 1); } catch (Exception ignored) { }
                })
                .setNegativeButton("Vazgeç", null).show();
    }

    public void back() { close(); }

    private void close() {
        if (closed) return;
        closed = true;
        gen++;
        final PdfRenderer r = renderer;
        final ParcelFileDescriptor f = fd;
        ex.execute(() -> {
            try { if (r != null) r.close(); } catch (Throwable ignored) { }
            try { if (f != null) f.close(); } catch (Throwable ignored) { }
        });
        ex.shutdown();
        setKeepScreenOn(false);
        host.close();
    }

    private void turn(int dir) {
        int next = cur + dir;
        if (next < 0 || next >= pages || turning) {
            if (next < 0 || next >= pages) Utils.toast(a, next < 0 ? "İlk sayfa" : "Son sayfa");
            return;
        }
        turning = true;
        final float w = getWidth() * 0.3f;
        zoom.animate().translationX(-dir * w).alpha(0f).setDuration(80).withEndAction(() -> {
            show(next);
            zoom.setTranslationX(dir * w);
            zoom.animate().translationX(0).alpha(1f).setDuration(130).withEndAction(() -> turning = false).start();
        }).start();
    }

    private void show(int p) {
        if (closed || renderer == null) return;
        p = Math.max(0, Math.min(pages - 1, p));
        if (p == cur && curPg != null) return;
        cur = p;
        final int page = p;
        Prefs.puti("pdfpg:" + file.getAbsolutePath(), page);
        counter.setText((page + 1) + " / " + pages);
        seek.setProgress(page);
        final int my = ++gen;
        Pg c = cache.get(page);
        if (c != null) { apply(c, page); prefetch(page); return; }
        ex.execute(() -> {
            if (gen != my || closed) return;
            final Pg pg = render(page);
            h.post(() -> { if (gen == my && pg != null) { apply(pg, page); prefetch(page); } });
        });
    }

    private void apply(Pg pg, int page) {
        curPg = pg;
        zoom.setBitmap(pg.b);
    }

    private void prefetch(int page) {
        final int my = gen;
        for (int d = 1; d <= 2; d++) {
            final int q = page + d;
            if (q < 0 || q >= pages || cache.get(q) != null) continue;
            ex.execute(() -> { if (gen == my && !closed) render(q); });
        }
    }

    /** Yürütücü iş parçacığında: sayfayı ekran genişliğinin 2 katı kadar çözünürlükte çizer. */
    private Pg render(int page) {
        Pg hit = cache.get(page);
        if (hit != null) return hit;
        PdfRenderer.Page pg = null;
        try {
            pg = renderer.openPage(page);
            float pw = pg.getWidth(), ph = pg.getHeight();
            int sw = a.getResources().getDisplayMetrics().widthPixels;
            float tw = Math.min(1800f, sw * 2f);
            float k = tw / pw;
            if (ph * k > 3600f) k = 3600f / ph;
            int bw = Math.max(1, Math.round(pw * k)), bh = Math.max(1, Math.round(ph * k));
            Bitmap b = Bitmap.createBitmap(bw, bh, Bitmap.Config.ARGB_8888);
            b.eraseColor(Color.WHITE);
            pg.render(b, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY);
            Pg out = new Pg();
            out.b = b; out.pw = pw; out.ph = ph;
            cache.put(page, out);
            return out;
        } catch (Throwable t) {
            return null;
        } finally {
            try { if (pg != null) pg.close(); } catch (Throwable ignored) { }
        }
    }

    /** Yakınlaşınca: görünen bölgeyi gerçek çözünürlükte yeniden çizer (yazılar net kalır). */
    private void sharpen() {
        if (closed || curPg == null || turning) return;
        if (zoom.zoom() < 1.25f) { zoom.clearOverlay(); return; }
        final Pg pg = curPg;
        final int page = cur, my = gen;
        final RectF vis = zoom.visibleBase();
        final float sc = zoom.scaleNow();
        if (vis.width() < 2 || vis.height() < 2) return;
        final int ow = Math.max(1, Math.round(vis.width() * sc)), oh = Math.max(1, Math.round(vis.height() * sc));
        if ((long) ow * oh > 14_000_000L) return;
        final float k = pg.b.getWidth() / pg.pw;
        ex.execute(() -> {
            if (gen != my || closed) return;
            PdfRenderer.Page p = null;
            Bitmap o = null;
            try {
                p = renderer.openPage(page);
                o = Bitmap.createBitmap(ow, oh, Bitmap.Config.ARGB_8888);
                o.eraseColor(Color.WHITE);
                Matrix t = new Matrix();
                t.setScale(k * sc, k * sc);
                t.postTranslate(-vis.left * sc, -vis.top * sc);
                p.render(o, null, t, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY);
            } catch (Throwable ex2) {
                o = null;
            } finally {
                try { if (p != null) p.close(); } catch (Throwable ignored) { }
            }
            final Bitmap fo = o;
            h.post(() -> { if (gen == my && fo != null && cur == page) zoom.setOverlay(fo, vis); });
        });
    }
}
