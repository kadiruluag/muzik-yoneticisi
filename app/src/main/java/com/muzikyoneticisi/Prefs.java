package com.muzikyoneticisi;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.ArrayList;
import java.util.List;

/** Kalıcı ayarlar. */
public final class Prefs {
    private static SharedPreferences sp;

    private Prefs() {}

    public static void init(Context c) {
        sp = c.getSharedPreferences("ayarlar", Context.MODE_PRIVATE);
    }

    /** Anahtarı önekle başlayan kayıtları siler (keep hariç). */
    public static void clearPrefix(String prefix, String keep) {
        SharedPreferences.Editor e = sp.edit();
        for (String k : new java.util.ArrayList<>(sp.getAll().keySet())) if (k.startsWith(prefix) && !k.equals(keep)) e.remove(k);
        e.apply();
    }

    public static String get(String k, String def) { return sp.getString(k, def); }
    public static void put(String k, String v) { sp.edit().putString(k, v).apply(); }
    public static boolean flag(String k, boolean def) { return sp.getBoolean(k, def); }
    public static void putFlag(String k, boolean v) { sp.edit().putBoolean(k, v).apply(); }
    public static int geti(String k, int def) { return sp.getInt(k, def); }
    public static void puti(String k, int v) { sp.edit().putInt(k, v).apply(); }

    public static List<String> bookmarks() {
        List<String> out = new ArrayList<>();
        String s = sp.getString("bookmarks", "");
        for (String p : s.split("\n")) if (!p.isEmpty()) out.add(p);
        return out;
    }

    public static void saveBookmarks(List<String> l) {
        put("bookmarks", String.join("\n", l));
    }
}
