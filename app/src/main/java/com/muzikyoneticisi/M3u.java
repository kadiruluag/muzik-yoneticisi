package com.muzikyoneticisi;

import android.app.Activity;
import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.Writer;
import java.util.ArrayList;
import java.util.List;

/** Çalma listelerini .m3u8 olarak dışa ve içe aktarır. */
public final class M3u {
    private M3u() {}

    public static boolean isM3u(File f) {
        String n = f.getName().toLowerCase(java.util.Locale.ROOT);
        return n.endsWith(".m3u") || n.endsWith(".m3u8");
    }

    /** Listeyi Müzik/Listeler klasörüne yazar. */
    public static void export(Activity a, String name) {
        List<String> paths = Playlists.get(name);
        if (paths.isEmpty()) { Utils.toast(a, "Liste boş"); return; }
        try {
            File dir = new File(Storage.primary(), "Music/Listeler");
            if (!dir.exists()) dir.mkdirs();
            File out = new File(dir, name.replaceAll("[\\\\/:*?\"<>|]", "_") + ".m3u8");
            try (Writer w = new OutputStreamWriter(new java.io.FileOutputStream(out), "UTF-8")) {
                w.write("#EXTM3U\n");
                for (String p : paths) {
                    File f = new File(p);
                    w.write("#EXTINF:-1," + f.getName().replaceAll("\\.[^.]+$", "") + "\n");
                    w.write(p + "\n");
                }
            }
            FileOps.scan(a, out);
            Utils.toast(a, paths.size() + " parça yazıldı: Music/Listeler/" + out.getName());
        } catch (Exception e) {
            Utils.toast(a, "Yazılamadı: " + e.getMessage());
        }
    }

    /** .m3u/.m3u8 dosyasını çalma listesi olarak ekler. Döner: eklenen parça sayısı. */
    public static int importFile(Activity a, File m3u) {
        List<String> paths = new ArrayList<>();
        try (BufferedReader r = new BufferedReader(new InputStreamReader(new FileInputStream(m3u), "UTF-8"))) {
            String l;
            while ((l = r.readLine()) != null) {
                l = l.trim();
                if (l.isEmpty() || l.startsWith("#")) continue;
                File f = l.startsWith("/") ? new File(l) : new File(m3u.getParentFile(), l);
                if (f.exists() && f.isFile()) paths.add(f.getAbsolutePath());
            }
        } catch (Exception e) {
            Utils.toast(a, "Okunamadı: " + e.getMessage());
            return 0;
        }
        if (paths.isEmpty()) { Utils.toast(a, "Dosyada bulunan şarkı yok"); return 0; }
        String base = m3u.getName().replaceAll("\\.[^.]+$", ""), nn = base;
        int k = 2;
        while (!Playlists.create(nn)) { nn = base + " " + k++; if (k > 50) return 0; }
        Playlists.add(nn, paths);
        Utils.toast(a, paths.size() + " parça \"" + nn + "\" listesine eklendi");
        return paths.size();
    }
}
