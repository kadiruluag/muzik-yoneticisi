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

    public static final class Stat { public long files, folders, bytes; public boolean partial;
        /** Türe göre dosya sayısı: 0 müzik, 1 fotoğraf, 2 video, 3 belge, 4 diğer. */
        public long pdfs, ebooks;
        /** Klasör simgesinde gösterilecek örnek dosyalar. */
        public File sampleImg, sampleAudio, sampleEbook;
        java.util.ArrayList<File> pdfList;
        public final long[] cnt = new long[5];
        public final long[] size = new long[5]; }

    /** Tür grubu: 0 müzik, 1 fotoğraf, 2 video, 3 belge, 4 diğer. */
    public static int group(File f) {
        switch (Utils.kindOf(f)) {
            case Utils.K_AUDIO: return 0;
            case Utils.K_IMAGE: return 1;
            case Utils.K_VIDEO: return 2;
            case Utils.K_TEXT: return 3;
            default: return 4;
        }
    }

    /** Klasörde çoğunluk (en az yarısı) müzik/fotoğraf/belge ise 0/1/3, değilse -1. */
    public static int dominant(Stat s) {
        if (s == null || s.files <= 0) return -1;
        if (s.ebooks > 0 && s.ebooks * 2 >= s.files) return 4;   // e-kitap (40+ sayfalık PDF)
        int[] cand = {0, 1, 3};
        for (int g : cand) if (s.cnt[g] * 2 >= s.files) return g;
        return -1;
    }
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
                if (s.pdfList != null) {
                    int chk = 0, eb = 0;
                    for (File p : s.pdfList) { int n = EbookStats.pagesNow(p); chk++; if (EbookStats.isEbook(n)) { eb++; if (s.sampleEbook == null) s.sampleEbook = p; } }
                    s.ebooks = chk == 0 ? 0 : Math.round(eb * (float) s.pdfs / chk);
                    s.pdfList = null;
                }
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
            if (f.isDirectory()) { s.folders++; walk(f, s, n); } else { long len = f.length(); int g = group(f); if (g == 1 && s.sampleImg == null) s.sampleImg = f; else if (g == 0 && s.sampleAudio == null) s.sampleAudio = f; s.files++; s.bytes += len; s.cnt[g]++; s.size[g] += len;
                if (EbookStats.isPdf(f)) { s.pdfs++; if (s.pdfList == null) s.pdfList = new java.util.ArrayList<>(); if (s.pdfList.size() < 40) s.pdfList.add(f); } }
            if (s.partial) return;
        }
    }

    public static String text(Stat s) {
        String t = s.files + " dosya  ·  " + Utils.size(s.bytes);
        return s.partial ? t + "+" : t;
    }
}
