package com.muzikyoneticisi;

import android.content.Context;
import android.webkit.MimeTypeMap;
import android.widget.Toast;

import java.io.File;
import java.text.DateFormat;
import java.util.Arrays;
import java.util.Comparator;
import java.util.Date;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

public final class Utils {
    public static final int K_FOLDER = 0, K_AUDIO = 1, K_IMAGE = 2, K_VIDEO = 3, K_ARCHIVE = 4, K_TEXT = 5, K_APK = 6, K_OTHER = 7;

    private static final Set<String> AUDIO = new HashSet<>(Arrays.asList(
            "mp3", "m4a", "flac", "wav", "ogg", "oga", "opus", "aac", "wma", "aiff", "aif", "mka", "m4b", "amr", "mid"));
    private static final Set<String> IMAGE = new HashSet<>(Arrays.asList(
            "jpg", "jpeg", "png", "gif", "webp", "bmp", "heic"));
    private static final Set<String> VIDEO = new HashSet<>(Arrays.asList(
            "mp4", "mkv", "avi", "mov", "webm", "3gp", "m4v", "ts", "flv"));
    private static final Set<String> ARCHIVE = new HashSet<>(Arrays.asList(
            "zip", "rar", "7z", "tar", "gz", "bz2", "xz"));
    private static final Set<String> TEXT = new HashSet<>(Arrays.asList(
            "txt", "log", "md", "json", "xml", "csv", "html", "htm", "pdf", "doc", "docx", "xls", "xlsx", "cue", "m3u", "m3u8", "nfo", "lrc"));

    private Utils() {}

    public static String ext(String name) {
        int i = name.lastIndexOf('.');
        return i < 0 || i == name.length() - 1 ? "" : name.substring(i + 1).toLowerCase(Locale.ROOT);
    }

    public static String baseName(String name) {
        int i = name.lastIndexOf('.');
        return i <= 0 ? name : name.substring(0, i);
    }

    public static int kindOf(File f) {
        if (f.isDirectory()) return K_FOLDER;
        return kindOfName(f.getName());
    }

    public static int kindOfName(String name) {
        String e = ext(name);
        if (AUDIO.contains(e)) return K_AUDIO;
        if (IMAGE.contains(e)) return K_IMAGE;
        if (VIDEO.contains(e)) return K_VIDEO;
        if (ARCHIVE.contains(e)) return K_ARCHIVE;
        if (e.equals("apk")) return K_APK;
        if (TEXT.contains(e)) return K_TEXT;
        return K_OTHER;
    }

    public static boolean isFlac(File f) {
        return ext(f.getName()).equals("flac");
    }

    /** Etiketi düzenlenebilen biçimler: MP3, FLAC ve AIFF. */
    public static boolean isTaggable(File f) {
        return isMp3(f) || isFlac(f) || Aiff.is(f);
    }

    public static boolean isMp3(File f) {
        return ext(f.getName()).equals("mp3");
    }

    public static String mime(String name) {
        String m = MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext(name));
        return m == null ? "*/*" : m;
    }

    /** Dosya adını uzantısız ve ortadaki " - " olmadan panoya kopyalar. */
    /** Dosya adından (uzantısız) YouTube araması açar. */
    public static void youtubeSearch(android.content.Context c, File f) {
        String n = f.getName();
        int d = n.lastIndexOf('.');
        if (d > 0) n = n.substring(0, d);
        try {
            android.content.Intent i = new android.content.Intent(android.content.Intent.ACTION_VIEW,
                    android.net.Uri.parse("https://www.youtube.com/results?search_query=" + android.net.Uri.encode(n)));
            i.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK);
            c.startActivity(i);
        } catch (Exception e) { toast(c, "YouTube açılamadı"); }
    }

    public static void copyName(android.content.Context c, File f) {
        String n = f.getName();
        int d = n.lastIndexOf('.');
        if (!f.isDirectory() && d > 0) n = n.substring(0, d);
        n = n.replaceFirst("\\s+[-–—]\\s+", " ").trim();
        android.content.ClipboardManager cm = (android.content.ClipboardManager) c.getSystemService(android.content.Context.CLIPBOARD_SERVICE);
        cm.setPrimaryClip(android.content.ClipData.newPlainText("dosya adı", n));
        toast(c, "Kopyalandı: " + n);
    }

    /** Birden çok dosyanın adını satır satır panoya kopyalar (uzantısız). */
    public static void copyNames(android.content.Context c, java.util.List<File> fs) {
        if (fs.size() == 1) { copyName(c, fs.get(0)); return; }
        StringBuilder sb = new StringBuilder();
        for (File f : fs) {
            String n = f.getName();
            int d = n.lastIndexOf('.');
            if (!f.isDirectory() && d > 0) n = n.substring(0, d);
            if (sb.length() > 0) sb.append('\n');
            sb.append(n.replaceFirst("\\s+[-–—]\\s+", " ").trim());
        }
        android.content.ClipboardManager cm = (android.content.ClipboardManager) c.getSystemService(android.content.Context.CLIPBOARD_SERVICE);
        cm.setPrimaryClip(android.content.ClipData.newPlainText("dosya adları", sb.toString()));
        toast(c, fs.size() + " dosya adı kopyalandı");
    }

    public static String size(long b) {
        if (b < 1024) return b + " B";
        double v = b / 1024.0;
        String[] u = {"KB", "MB", "GB", "TB"};
        int i = 0;
        while (v >= 1024 && i < u.length - 1) { v /= 1024; i++; }
        return String.format(Locale.getDefault(), v >= 100 ? "%.0f %s" : "%.1f %s", v, u[i]);
    }

    public static String date(long t) {
        return DateFormat.getDateInstance(DateFormat.MEDIUM).format(new Date(t));
    }

    public static String dateTime(long t) {
        return DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(new Date(t));
    }

    public static String dur(long ms) {
        if (ms < 0) ms = 0;
        long s = ms / 1000;
        long h = s / 3600, m = (s % 3600) / 60, sec = s % 60;
        if (h > 0) return String.format(Locale.US, "%d:%02d:%02d", h, m, sec);
        return String.format(Locale.US, "%d:%02d", m, sec);
    }

    public static void toast(Context c, String s) {
        Toast.makeText(c, I18n.tr(s), Toast.LENGTH_SHORT).show();
    }

    public static void toastLong(Context c, String s) {
        Toast.makeText(c, I18n.tr(s), Toast.LENGTH_LONG).show();
    }

    /** Sayıları doğru sıralayan, büyük/küçük harf duyarsız karşılaştırma. */
    public static int natural(String a, String b) {
        int i = 0, j = 0, la = a.length(), lb = b.length();
        while (i < la && j < lb) {
            char ca = a.charAt(i), cb = b.charAt(j);
            if (Character.isDigit(ca) && Character.isDigit(cb)) {
                int si = i, sj = j;
                while (i < la && Character.isDigit(a.charAt(i))) i++;
                while (j < lb && Character.isDigit(b.charAt(j))) j++;
                String na = a.substring(si, i).replaceFirst("^0+(?=.)", "");
                String nb = b.substring(sj, j).replaceFirst("^0+(?=.)", "");
                if (na.length() != nb.length()) return na.length() - nb.length();
                int c = na.compareTo(nb);
                if (c != 0) return c;
            } else {
                char la2 = Character.toLowerCase(ca), lb2 = Character.toLowerCase(cb);
                if (la2 != lb2) return la2 - lb2;
                i++;
                j++;
            }
        }
        return (la - i) - (lb - j);
    }

    public static final Comparator<File> BY_NAME = (a, b) -> natural(a.getName(), b.getName());

    public static String safeName(String s) {
        if (s == null) return "";
        String r = s.replaceAll("[\\\\/:*?\"<>|\\p{Cntrl}]", "-").replaceAll("\\s+", " ").trim();
        while (r.startsWith(".")) r = r.substring(1);
        if (r.length() > 150) r = r.substring(0, 150).trim();
        return r;
    }

    public static File uniqueFile(File dir, String name) {
        File f = new File(dir, name);
        if (!f.exists()) return f;
        String base = baseName(name), e = ext(name);
        for (int i = 1; i < 10000; i++) {
            f = new File(dir, base + " (" + i + ")" + (e.isEmpty() ? "" : "." + e));
            if (!f.exists()) return f;
        }
        return f;
    }

    /** Kaynak dosyanın kendisi sayılırsa (yalnızca büyük/küçük harf farkı) çakışma sayılmaz. */
    public static File uniqueFileFor(File src, File dir, String name) {
        File f = new File(dir, name);
        if (src != null && src.getParentFile() != null && src.getParentFile().equals(dir) && src.getName().equalsIgnoreCase(name)) return f;
        return uniqueFile(dir, name);
    }

    /** Yeniden adlandırır; yalnızca harf büyüklüğü değişiyorsa (remix → Remix) geçici adla iki adımda yapar. */
    public static boolean renameFile(File src, File dst) {
        if (src.equals(dst)) return true;
        boolean sameDir = src.getParentFile() != null && src.getParentFile().equals(dst.getParentFile());
        if (sameDir && src.getName().equalsIgnoreCase(dst.getName())) {
            File tmp = new File(src.getParentFile(), "." + System.nanoTime() + ".rntmp");
            if (!src.renameTo(tmp)) return false;
            if (tmp.renameTo(dst)) return true;
            tmp.renameTo(src);
            return false;
        }
        return src.renameTo(dst);
    }

    public static String normKey(String s) {
        if (s == null) return "";
        return s.toLowerCase(Locale.ROOT).replaceAll("\\(\\d+\\)$", "").replaceAll("[^\\p{L}\\p{N}]", "");
    }
}
