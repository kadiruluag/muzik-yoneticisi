package com.muzikyoneticisi;

import android.content.Context;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.util.ArrayList;
import java.util.List;
import org.json.JSONArray;
import org.json.JSONObject;

/** Çalma listeleri ve Favoriler: kalıcı, sıralı. Dosya yolları saklanır. */
public final class Playlists {
    private Playlists() {}

    public static final String FAV = "Favoriler";
    private static final List<String> NAMES = new ArrayList<>();
    private static final List<List<String>> ITEMS = new ArrayList<>();
    private static File store;
    private static boolean loaded;

    public static synchronized void init(Context c) {
        if (loaded) return;
        loaded = true;
        store = new File(c.getApplicationContext().getFilesDir(), "playlists.json");
        try (FileInputStream in = new FileInputStream(store)) {
            byte[] b = new byte[(int) store.length()];
            int r = 0;
            while (r < b.length) { int n = in.read(b, r, b.length - r); if (n < 0) break; r += n; }
            JSONArray a = new JSONObject(new String(b, "UTF-8")).getJSONArray("lists");
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.getJSONObject(i);
                List<String> l = new ArrayList<>();
                JSONArray p = o.getJSONArray("paths");
                for (int j = 0; j < p.length(); j++) l.add(p.getString(j));
                NAMES.add(o.getString("name"));
                ITEMS.add(l);
            }
        } catch (Exception ignored) { }
        if (!NAMES.contains(FAV)) { NAMES.add(0, FAV); ITEMS.add(0, new ArrayList<>()); }
    }

    private static synchronized void save() {
        try {
            JSONArray a = new JSONArray();
            for (int i = 0; i < NAMES.size(); i++) {
                JSONObject o = new JSONObject();
                o.put("name", NAMES.get(i));
                o.put("paths", new JSONArray(ITEMS.get(i)));
                a.put(o);
            }
            try (FileOutputStream out = new FileOutputStream(store)) { out.write(new JSONObject().put("lists", a).toString().getBytes("UTF-8")); }
        } catch (Exception ignored) { }
    }

    public static synchronized List<String> names() { return new ArrayList<>(NAMES); }

    public static synchronized List<String> get(String name) {
        int i = NAMES.indexOf(name);
        return i < 0 ? new ArrayList<>() : new ArrayList<>(ITEMS.get(i));
    }

    public static synchronized int count(String name) { int i = NAMES.indexOf(name); return i < 0 ? 0 : ITEMS.get(i).size(); }

    public static synchronized boolean create(String name) {
        name = name.trim();
        if (name.isEmpty() || NAMES.contains(name)) return false;
        NAMES.add(name); ITEMS.add(new ArrayList<>()); save();
        return true;
    }

    public static synchronized void delete(String name) {
        if (FAV.equals(name)) return;
        int i = NAMES.indexOf(name);
        if (i >= 0) { NAMES.remove(i); ITEMS.remove(i); save(); }
    }

    public static synchronized boolean rename(String old, String nu) {
        nu = nu.trim();
        int i = NAMES.indexOf(old);
        if (i < 0 || FAV.equals(old) || nu.isEmpty() || NAMES.contains(nu)) return false;
        NAMES.set(i, nu); save();
        return true;
    }

    /** Eklenen yeni parça sayısını döndürür (zaten listede olanlar atlanır). */
    public static synchronized int add(String name, List<String> paths) {
        int i = NAMES.indexOf(name);
        if (i < 0) return 0;
        int n = 0;
        for (String p : paths) if (!ITEMS.get(i).contains(p)) { ITEMS.get(i).add(p); n++; }
        if (n > 0) save();
        return n;
    }

    /** Listenin içeriğini verilen sırayla değiştirir (sıralama, temizleme, geri alma için). */
    public static synchronized void replace(String name, List<String> paths) {
        int i = NAMES.indexOf(name);
        if (i < 0) return;
        ITEMS.get(i).clear();
        ITEMS.get(i).addAll(paths);
        save();
    }

    public static synchronized void removeAt(String name, int idx) {
        int i = NAMES.indexOf(name);
        if (i >= 0 && idx >= 0 && idx < ITEMS.get(i).size()) { ITEMS.get(i).remove(idx); save(); }
    }

    public static synchronized void move(String name, int from, int to) {
        int i = NAMES.indexOf(name);
        if (i < 0) return;
        List<String> l = ITEMS.get(i);
        if (from < 0 || from >= l.size() || to < 0 || to >= l.size() || from == to) return;
        l.add(to, l.remove(from));
        save();
    }

    public static synchronized boolean isFav(String path) { return ITEMS.get(NAMES.indexOf(FAV)).contains(path); }

    /** Favoriye ekler ya da çıkarır; yeni durumu döndürür (true = favori). */
    public static synchronized boolean toggleFav(String path) {
        List<String> l = ITEMS.get(NAMES.indexOf(FAV));
        boolean has = l.contains(path);
        if (has) l.remove(path); else l.add(path);
        save();
        return !has;
    }
}
