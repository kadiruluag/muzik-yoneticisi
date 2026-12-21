package com.muzikyoneticisi;

import android.net.Uri;
import java.io.File;
import java.util.ArrayList;
import java.util.List;

/** Karalisteli klasörler: içindeki müzikler müzik çalar listelerinde (kütüphane, arama) hiç görünmez. */
public final class Blacklist {
    private Blacklist() {}

    public static List<String> list() {
        List<String> r = new ArrayList<>();
        for (String s : Prefs.get("blacklist", "").split("\n")) if (!s.trim().isEmpty()) r.add(s.trim());
        return r;
    }

    private static void save(List<String> l) { Prefs.put("blacklist", String.join("\n", l)); }

    public static boolean add(String p) {
        if (p == null || p.isEmpty()) return false;
        while (p.length() > 1 && p.endsWith("/")) p = p.substring(0, p.length() - 1);
        List<String> l = list();
        if (l.contains(p)) return false;
        l.add(p);
        save(l);
        return true;
    }

    public static void remove(String p) {
        List<String> l = list();
        l.remove(p);
        save(l);
    }

    public static boolean blocked(String path) {
        if (path == null) return false;
        for (String d : list()) if (path.equals(d) || path.startsWith(d + "/")) return true;
        return false;
    }

    /** Klasör seçicisinden (SAF) gelen adresi gerçek yola çevirir. */
    public static String fromTree(Uri tree) {
        try {
            String id = android.provider.DocumentsContract.getTreeDocumentId(tree);
            int i = id.indexOf(':');
            String vol = i < 0 ? id : id.substring(0, i);
            String rel = i < 0 ? "" : id.substring(i + 1);
            String base = vol.equals("primary") ? android.os.Environment.getExternalStorageDirectory().getAbsolutePath() : "/storage/" + vol;
            return rel.isEmpty() ? base : base + "/" + rel;
        } catch (Throwable t) { return null; }
    }

    /** Telefonda var olan, genelde müzik olmayan ses klasörleri (arama / ses kayıtları vb.). */
    public static List<String> suggestions() {
        String root = android.os.Environment.getExternalStorageDirectory().getAbsolutePath();
        String[] c = {"Recordings", "Call", "CallRecordings", "Sounds/CallRecordings", "Sounds/Voice Recorder", "Voice Recorder", "MIUI/sound_recorder",
                "Music/Recordings", "Record", "Recorder", "VoiceRecorder", "Android/media/com.whatsapp/WhatsApp/Media/WhatsApp Voice Notes",
                "Android/media/com.whatsapp/WhatsApp/Media/WhatsApp Audio", "WhatsApp/Media/WhatsApp Voice Notes", "Notifications", "Ringtones", "Alarms"};
        List<String> r = new ArrayList<>();
        List<String> have = list();
        for (String s : c) {
            File f = new File(root, s);
            if (f.isDirectory() && !have.contains(f.getAbsolutePath())) r.add(f.getAbsolutePath());
        }
        return r;
    }
}
