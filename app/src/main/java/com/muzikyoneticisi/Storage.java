package com.muzikyoneticisi;

import android.content.Context;
import android.os.Environment;
import android.os.StatFs;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

/** Depolama alanları ve hazır kısayollar. */
public final class Storage {
    private Storage() {}

    public static final class Root {
        public File dir;
        public String label;
        public boolean removable;
    }

    public static final class Place {
        public String label;
        public File dir;
        public int icon;
    }

    public static File primary() { return Environment.getExternalStorageDirectory(); }

    public static List<Root> roots(Context c) {
        List<Root> out = new ArrayList<>();
        Root p = new Root();
        p.dir = primary();
        p.label = "Dahili depolama";
        out.add(p);
        try {
            File[] dirs = c.getExternalFilesDirs(null);
            if (dirs != null) {
                for (File d : dirs) {
                    if (d == null) continue;
                    String s = d.getAbsolutePath();
                    int i = s.indexOf("/Android/");
                    if (i <= 0) continue;
                    File root = new File(s.substring(0, i));
                    if (root.equals(p.dir) || contains(out, root)) continue;
                    Root r = new Root();
                    r.dir = root;
                    r.removable = true;
                    r.label = "SD kart / USB";
                    out.add(r);
                }
            }
        } catch (Exception ignored) { }
        File[] st = new File("/storage").listFiles();
        if (st != null) {
            for (File d : st) {
                String n = d.getName();
                if (n.equals("emulated") || n.equals("self") || !d.isDirectory() || !d.canRead()) continue;
                if (contains(out, d)) continue;
                Root r = new Root();
                r.dir = d;
                r.removable = true;
                r.label = "SD kart / USB (" + n + ")";
                out.add(r);
            }
        }
        return out;
    }

    private static boolean contains(List<Root> l, File f) {
        for (Root r : l) if (r.dir.equals(f)) return true;
        return false;
    }

    public static List<Place> places() {
        File p = primary();
        String[][] defs = {
                {"Müzik", "Music", "n"},
                {"İndirilenler", "Download", "d"},
                {"Telegram Audio", "Telegram/Telegram Audio", "n"},
                {"Telegram (indirilenler)", "Download/Telegram", "d"},
                {"Telegram Audio (yeni)", "Android/media/org.telegram.messenger/Telegram/Telegram Audio", "n"},
                {"Belgeler", "Documents", "f"},
                {"Kayıtlar", "Recordings", "n"},
                {"DCIM (Kamera)", "DCIM", "i"},
                {"Resimler", "Pictures", "i"},
                {"Videolar", "Movies", "v"},
        };
        List<Place> out = new ArrayList<>();
        for (String[] d : defs) {
            File f = new File(p, d[1]);
            if (f.isDirectory()) {
                Place pl = new Place();
                pl.label = d[0];
                pl.dir = f;
                pl.icon = d[2].equals("n") ? IconView.NOTE : d[2].equals("d") ? IconView.DOWNLOAD
                        : d[2].equals("i") ? IconView.IMAGE : d[2].equals("v") ? IconView.VIDEO : IconView.FOLDER;
                out.add(pl);
            }
        }
        return out;
    }

    public static long[] space(File dir) {
        try {
            StatFs s = new StatFs(dir.getAbsolutePath());
            return new long[]{s.getAvailableBytes(), s.getTotalBytes()};
        } catch (Exception e) {
            return new long[]{0, 0};
        }
    }

    /** Verilen klasör için (etiket, klasör) listesi: kökten klasöre. */
    public static List<Object[]> crumbs(File dir, List<Root> roots) {
        List<Object[]> out = new ArrayList<>();
        File cur = dir;
        File rootFound = null;
        String rootLabel = "Kök";
        while (cur != null) {
            boolean isRoot = false;
            for (Root r : roots) {
                if (r.dir.equals(cur)) { isRoot = true; rootLabel = r.label.startsWith("Dahili") ? "Dahili" : r.label; }
            }
            if (isRoot) { rootFound = cur; break; }
            out.add(0, new Object[]{cur.getName(), cur});
            cur = cur.getParentFile();
        }
        if (rootFound == null) {
            File root = new File("/");
            out.add(0, new Object[]{"Kök", root});
            if (!out.isEmpty() && out.size() > 1) out.remove(1); // "/" adı boş olur; yinelemeyi önle
        } else {
            out.add(0, new Object[]{rootLabel, rootFound});
        }
        return out;
    }
}
