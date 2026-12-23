package com.muzikyoneticisi;

import android.os.Handler;
import android.os.Looper;
import java.io.File;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Klasörün içindeki (alt klasörler dahil) dosya sayısı ve toplam boyutu; arka planda hesaplar, önbelleğe alır. */
public final class FolderStats {
    private FolderStats() {}

    public static final class Stat { public long files, folders, bytes; public boolean partial; }
    public interface Cb { void done(Stat s); }

    private static final ConcurrentHashMap<String, Stat> CACHE = new ConcurrentHashMap<>();
    private static final ExecutorService EX = Executors.newFixedThreadPool(2);
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final int LIMIT = 30000;

    public static Stat cached(File d) { return CACHE.get(key(d)); }

    private static String key(File d) { return d.getAbsolutePath() + "|" + d.lastModified(); }

    public static void invalidate() { CACHE.clear(); }

    public static void get(File d, Cb cb) {
        final String k = key(d);
        Stat c = CACHE.get(k);
        if (c != null) { cb.done(c); return; }
        EX.execute(() -> {
            Stat s = CACHE.get(k);
            if (s == null) {
                s = new Stat();
                walk(d, s, new int[]{0});
                CACHE.put(k, s);
            }
            final Stat fs = s;
            MAIN.post(() -> cb.done(fs));
        });
    }

    private static void walk(File d, Stat s, int[] n) {
        File[] l = d.listFiles();
        if (l == null) return;
        for (File f : l) {
            if (n[0]++ > LIMIT) { s.partial = true; return; }
            if (f.isDirectory()) { s.folders++; walk(f, s, n); } else { s.files++; s.bytes += f.length(); }
            if (s.partial) return;
        }
    }

    public static String text(Stat s) {
        String t = s.files + " dosya  ·  " + Utils.size(s.bytes);
        return s.partial ? t + "+" : t;
    }
}
