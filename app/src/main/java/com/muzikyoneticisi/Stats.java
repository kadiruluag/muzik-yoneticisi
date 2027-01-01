package com.muzikyoneticisi;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import org.json.JSONArray;
import org.json.JSONObject;

/** Çalma sayıları ve son çalınanlar: akıllı listeler için. */
public final class Stats {
    private Stats() {}

    private static JSONObject counts() {
        try { return new JSONObject(Prefs.get("stat_counts", "{}")); } catch (Exception e) { return new JSONObject(); }
    }

    private static JSONArray recent() {
        try { return new JSONArray(Prefs.get("stat_recent", "[]")); } catch (Exception e) { return new JSONArray(); }
    }

    public static void record(File f) {
        try {
            String p = f.getAbsolutePath();
            JSONObject c = counts();
            c.put(p, c.optInt(p, 0) + 1);
            Prefs.put("stat_counts", c.toString());
            JSONArray old = recent();
            JSONArray n = new JSONArray();
            n.put(p);
            for (int i = 0; i < old.length() && n.length() < 100; i++) if (!p.equals(old.getString(i))) n.put(old.getString(i));
            Prefs.put("stat_recent", n.toString());
        } catch (Exception ignored) { }
    }

    public static int count(String path) { return counts().optInt(path, 0); }

    /** En son çalınan, yeniden eskiye. Silinmiş dosyalar atlanır. */
    public static List<File> recentFiles(int max) {
        List<File> out = new ArrayList<>();
        JSONArray a = recent();
        for (int i = 0; i < a.length() && out.size() < max; i++) {
            File f = new File(a.optString(i));
            if (f.exists()) out.add(f);
        }
        return out;
    }

    /** En çok çalınan, çoktan aza. */
    public static List<File> mostPlayed(int max) {
        final JSONObject c = counts();
        List<String> keys = new ArrayList<>();
        java.util.Iterator<String> it = c.keys();
        while (it.hasNext()) keys.add(it.next());
        Collections.sort(keys, (x, y) -> c.optInt(y, 0) - c.optInt(x, 0));
        List<File> out = new ArrayList<>();
        for (String k : keys) {
            if (out.size() >= max) break;
            File f = new File(k);
            if (f.exists() && c.optInt(k, 0) >= 2) out.add(f);
        }
        return out;
    }
}
