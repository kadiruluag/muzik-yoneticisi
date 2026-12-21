package com.muzikyoneticisi;

import android.app.Activity;
import android.content.Context;
import android.graphics.PorterDuff;
import android.media.MediaScannerConnection;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

/** Kopyala / taşı / sil / zip işlemleri ve ilerleme penceresi. */
public final class FileOps {
    private FileOps() {}

    public interface Work { void run(Progress p) throws Exception; }

    public static final class Progress {
        volatile boolean cancelled;
        volatile long total, done;
        volatile String text = "";
        public final List<String> touched = new ArrayList<>();
        public void total(long t) { total = t; }
        public void add(long n) { done += n; }
        public void text(String s) { text = s; }
        public boolean cancelled() { return cancelled; }
        public void touch(File f) { synchronized (touched) { touched.add(f.getAbsolutePath()); } }
        void check() throws IOException { if (cancelled) throw new IOException("İptal edildi"); }
    }

    public static long sizeOf(File f) {
        if (f.isFile()) return f.length();
        long s = 0;
        File[] l = f.listFiles();
        if (l != null) for (File c : l) s += sizeOf(c);
        return s;
    }

    public static boolean isInside(File child, File parent) {
        String c = child.getAbsolutePath() + "/", p = parent.getAbsolutePath() + "/";
        return c.startsWith(p);
    }

    public static File copy(File src, File dstDir, Progress p) throws IOException {
        p.check();
        if (src.isDirectory() && isInside(dstDir, src)) throw new IOException("Klasör kendi içine kopyalanamaz: " + src.getName());
        File dst = Utils.uniqueFile(dstDir, src.getName());
        if (src.isDirectory()) {
            if (!dst.mkdirs() && !dst.isDirectory()) throw new IOException("Klasör oluşturulamadı: " + dst.getName());
            p.touch(dst);
            File[] l = src.listFiles();
            if (l != null) for (File c : l) copy(c, dst, p);
        } else {
            p.text(src.getName());
            try (InputStream in = new BufferedInputStream(new FileInputStream(src), 1 << 16);
                 OutputStream out = new BufferedOutputStream(new FileOutputStream(dst), 1 << 16)) {
                byte[] buf = new byte[1 << 16];
                int n;
                while ((n = in.read(buf)) > 0) {
                    out.write(buf, 0, n);
                    p.add(n);
                    p.check();
                }
            } catch (IOException e) {
                dst.delete();
                throw e;
            }
            dst.setLastModified(src.lastModified());
            p.touch(dst);
        }
        return dst;
    }

    public static File move(File src, File dstDir, Progress p) throws IOException {
        p.check();
        if (src.isDirectory() && isInside(dstDir, src)) throw new IOException("Klasör kendi içine taşınamaz: " + src.getName());
        if (src.getParentFile() != null && src.getParentFile().equals(dstDir)) return src;
        File dst = Utils.uniqueFile(dstDir, src.getName());
        long sz = sizeOf(src);
        if (src.renameTo(dst)) {
            p.add(sz);
            p.touch(src);
            p.touch(dst);
            return dst;
        }
        File c = copy(src, dstDir, p);
        delete(src);
        p.touch(src);
        return c;
    }

    /** Çöp kutusu klasörü (dahili depolamanın kökünde, dosya yöneticisinden erişilebilir). */
    public static File trashDir() {
        File d = new File(Storage.primary(), "Çöp Kutusu");
        if (!d.exists()) d.mkdirs();
        return d;
    }

    public static boolean inTrash(File f) {
        if (f == null) return false;
        String t = new File(Storage.primary(), "Çöp Kutusu").getAbsolutePath();
        String p = f.getAbsolutePath();
        return p.equals(t) || p.startsWith(t + "/");
    }

    public static void delete(File f) throws IOException {
        if (f.isDirectory()) {
            File[] l = f.listFiles();
            if (l != null) for (File c : l) delete(c);
        }
        if (!f.delete() && f.exists()) throw new IOException("Silinemedi: " + f.getName());
    }

    public static void zip(List<File> files, File out, Progress p) throws IOException {
        try (ZipOutputStream z = new ZipOutputStream(new BufferedOutputStream(new FileOutputStream(out)))) {
            for (File f : files) zipAdd(z, f, f.getName(), p, out);
        } catch (IOException e) {
            out.delete();
            throw e;
        }
        p.touch(out);
    }

    private static void zipAdd(ZipOutputStream z, File f, String name, Progress p, File out) throws IOException {
        p.check();
        if (f.equals(out)) return;
        if (f.isDirectory()) {
            File[] l = f.listFiles();
            z.putNextEntry(new ZipEntry(name + "/"));
            z.closeEntry();
            if (l != null) for (File c : l) zipAdd(z, c, name + "/" + c.getName(), p, out);
        } else {
            p.text(f.getName());
            ZipEntry e = new ZipEntry(name);
            e.setTime(f.lastModified());
            z.putNextEntry(e);
            try (InputStream in = new FileInputStream(f)) {
                byte[] buf = new byte[1 << 16];
                int n;
                while ((n = in.read(buf)) > 0) {
                    z.write(buf, 0, n);
                    p.add(n);
                    p.check();
                }
            }
            z.closeEntry();
        }
    }

    public static void unzip(File zip, File dir, Progress p) throws IOException {
        if (!dir.mkdirs() && !dir.isDirectory()) throw new IOException("Klasör oluşturulamadı");
        p.touch(dir);
        String base = dir.getCanonicalPath() + File.separator;
        try (ZipInputStream z = new ZipInputStream(new BufferedInputStream(new FileInputStream(zip)))) {
            ZipEntry e;
            while ((e = z.getNextEntry()) != null) {
                p.check();
                File t = new File(dir, e.getName());
                if (!t.getCanonicalPath().startsWith(base)) continue; // zip-slip koruması
                if (e.isDirectory()) { t.mkdirs(); continue; }
                if (t.getParentFile() != null) t.getParentFile().mkdirs();
                p.text(t.getName());
                try (OutputStream o = new BufferedOutputStream(new FileOutputStream(t))) {
                    byte[] buf = new byte[1 << 16];
                    int n;
                    while ((n = z.read(buf)) > 0) {
                        o.write(buf, 0, n);
                        p.check();
                    }
                }
                p.add(Math.max(1, e.getCompressedSize()));
                p.touch(t);
            }
        }
    }

    public static void scan(Context c, List<String> paths) {
        if (paths == null || paths.isEmpty()) return;
        try {
            MediaScannerConnection.scanFile(c, paths.toArray(new String[0]), null, null);
        } catch (Exception ignored) { }
    }

    public static void scan(Context c, File... files) {
        List<String> l = new ArrayList<>();
        for (File f : files) l.add(f.getAbsolutePath());
        scan(c, l);
    }

    /** İlerleme penceresiyle arka planda çalıştırır. */
    public static void run(Activity act, String title, Work w, Runnable onDone) {
        Handler h = new Handler(Looper.getMainLooper());
        Progress p = new Progress();
        Sheet s = new Sheet(act, false);
        s.setCancelable(false);
        s.title(title);
        TextView txt = Theme.text(act, "Hazırlanıyor…", 13, Theme.TEXT2, false);
        txt.setSingleLine(true);
        txt.setEllipsize(android.text.TextUtils.TruncateAt.MIDDLE);
        ProgressBar bar = new ProgressBar(act, null, android.R.attr.progressBarStyleHorizontal);
        bar.setMax(1000);
        bar.getProgressDrawable().setColorFilter(Theme.ACCENT, PorterDuff.Mode.SRC_IN);
        LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(-1, Theme.dp(8));
        bp.topMargin = Theme.dp(12);
        bp.bottomMargin = Theme.dp(4);
        s.add(txt);
        s.add(bar, bp);
        s.button("İptal", false, () -> p.cancelled = true);
        s.show();
        final boolean[] finished = {false};
        Runnable tick = new Runnable() {
            @Override public void run() {
                if (finished[0]) return;
                txt.setText(p.text);
                long t = p.total;
                bar.setProgress(t > 0 ? (int) Math.min(1000, p.done * 1000 / t) : 0);
                h.postDelayed(this, 120);
            }
        };
        h.post(tick);
        new Thread(() -> {
            String err = null;
            try {
                w.run(p);
            } catch (Exception e) {
                err = e.getMessage() == null ? e.toString() : e.getMessage();
            }
            final String ferr = err;
            h.post(() -> {
                finished[0] = true;
                try { s.dismiss(); } catch (Exception ignored) { }
                List<String> t;
                synchronized (p.touched) { t = new ArrayList<>(p.touched); }
                scan(act, t);
                if (ferr != null) Utils.toastLong(act, ferr);
                if (onDone != null) onDone.run();
            });
        }, "dosya-islemi").start();
    }
}
