package com.muzikyoneticisi;

import android.content.Context;
import android.net.Uri;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/** İçe aktarılan Avee Player şablonları (.viz / .viz.zip) cihazın içinde saklanır. */
public final class Templates {
    private Templates() {}

    public static File root(Context c) {
        File d = new File(c.getFilesDir(), "templates");
        if (!d.exists()) d.mkdirs();
        return d;
    }

    public static List<String> list(Context c) {
        List<String> r = new ArrayList<>();
        File[] fs = root(c).listFiles();
        if (fs != null) {
            Arrays.sort(fs);
            for (File f : fs) if (f.isDirectory() && new File(f, "scene.json").exists()) r.add(f.getName());
        }
        return r;
    }

    public static String selected(Context c) {
        if (true) return "";   // eski .viz şablon sistemi kaldırıldı
        String s = Prefs.get("tpl", "");
        if (s.isEmpty()) return "";
        return new File(new File(root(c), s), "scene.json").exists() ? s : "";
    }

    public static void select(String name) { Prefs.put("tpl", name == null ? "" : name); }

    /** Uygulamayla gelen hazır şablonları ilk açılışta kurar. */
    public static void seedBuiltin(final Context c) {
        if (Prefs.flag("tpl_seeded2", false)) return;
        Prefs.putFlag("tpl_seeded2", true);
        new Thread(() -> {
            try {
                String[] fs = c.getAssets().list("templates");
                if (fs == null) return;
                for (String f : fs) {
                    if (new File(root(c), cleanName(f)).exists()) continue;
                    try (InputStream in = c.getAssets().open("templates/" + f)) { importStream(c, in, f); } catch (Throwable ignored) { }
                }
            } catch (Throwable ignored) { }
        }, "tpl-seed").start();
    }

    public static File dir(Context c, String name) { return new File(root(c), name); }

    public static boolean looksLikeTemplate(File f) {
        String n = f.getName().toLowerCase();
        return n.endsWith(".viz") || n.endsWith(".viz.zip") || (n.endsWith(".zip") && n.contains("avee"));
    }

    public static String cleanName(String fileName) {
        String n = fileName;
        String l = n.toLowerCase();
        for (String suf : new String[]{".viz.zip", ".viz_1.zip", ".zip", ".viz"}) if (l.endsWith(suf)) { n = n.substring(0, n.length() - suf.length()); break; }
        n = n.replaceAll("^[0-9a-f]{8}-", "").replaceAll("[^\\p{L}\\p{N} ._-]", " ").replaceAll("\\s+", " ").trim();
        if (n.length() > 60) n = n.substring(0, 60).trim();
        return n.isEmpty() ? "Şablon" : n;
    }

    /** Şablonu açar; başarılıysa klasör adını, değilse null döndürür. */
    public static String importStream(Context c, InputStream in, String fileName) {
        String name = cleanName(fileName);
        File out = new File(root(c), name);
        File tmp = new File(root(c), ".tmp_" + System.nanoTime());
        tmp.mkdirs();
        long total = 0;
        try (ZipInputStream z = new ZipInputStream(in)) {
            ZipEntry e;
            byte[] b = new byte[16384];
            while ((e = z.getNextEntry()) != null) {
                if (e.isDirectory()) continue;
                String n = e.getName();
                n = n.substring(n.lastIndexOf('/') + 1);
                if (n.isEmpty() || n.equals("scene (7).json") || n.startsWith(".")) continue;
                File o = new File(tmp, n);
                try (FileOutputStream fo = new FileOutputStream(o)) {
                    int r;
                    while ((r = z.read(b)) > 0) { total += r; if (total > 120L * 1024 * 1024) throw new Exception("çok büyük"); fo.write(b, 0, r); }
                }
            }
            if (!new File(tmp, "scene.json").exists()) throw new Exception("scene.json yok");
            deleteAll(out);
            if (!tmp.renameTo(out)) throw new Exception("taşınamadı");
            return name;
        } catch (Throwable t) {
            deleteAll(tmp);
            return null;
        }
    }

    public static String importUri(Context c, Uri u) {
        String fn = "Şablon";
        try (android.database.Cursor cu = c.getContentResolver().query(u, new String[]{android.provider.OpenableColumns.DISPLAY_NAME}, null, null, null)) {
            if (cu != null && cu.moveToFirst()) fn = cu.getString(0);
        } catch (Throwable ignored) { }
        try (InputStream in = c.getContentResolver().openInputStream(u)) { return importStream(c, in, fn); } catch (Throwable t) { return null; }
    }

    public static String importFile(Context c, File f) {
        try (InputStream in = new java.io.FileInputStream(f)) { return importStream(c, in, f.getName()); } catch (Throwable t) { return null; }
    }

    public static void remove(Context c, String name) {
        deleteAll(dir(c, name));
        if (name.equals(Prefs.get("tpl", ""))) select("");
    }

    private static void deleteAll(File f) {
        if (f == null || !f.exists()) return;
        File[] k = f.listFiles();
        if (k != null) for (File x : k) deleteAll(x);
        f.delete();
    }
}
