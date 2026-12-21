package com.muzikyoneticisi;

import java.nio.ByteBuffer;
import java.nio.CharBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.Charset;
import java.nio.charset.CodingErrorAction;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

/** Metin düzeltme araçları: Türkçe karakter onarımı, Başlık Düzeni, temizlik. */
public final class TextFix {
    private TextFix() {}

    private static final Set<String> SMALL = new HashSet<>(Arrays.asList(
            "a", "an", "the", "of", "and", "or", "in", "on", "at", "to", "for", "vs", "vs.", "feat", "feat.", "ft", "ft.",
            "with", "x", "&", "by", "from", "is", "as", "ve", "ile"));

    /** Yanlış kodlanmış (ISO-8859-1 / UTF-8 karışmış) Türkçe karakterleri onarır. */
    public static String fixTurkish(String s) {
        if (s == null || s.isEmpty()) return s;
        boolean high = false, over = false;
        for (int i = 0; i < s.length(); i++) {
            char ch = s.charAt(i);
            if (ch > 0xFF) over = true;
            else if (ch >= 0x80) high = true;
        }
        if (over || !high) return s;
        // 1) UTF-8 baytları Latin-1 sanılmışsa geri çevir
        try {
            byte[] b = s.getBytes("ISO-8859-1");
            CharBuffer cb = Charset.forName("UTF-8").newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(ByteBuffer.wrap(b));
            String u = cb.toString();
            if (!u.equals(s)) return u;
        } catch (CharacterCodingException e) {
            // UTF-8 değil
        } catch (Exception ignored) { }
        // 2) Windows-1254 → Latin-1 farkları
        StringBuilder o = new StringBuilder(s.length());
        for (int i = 0; i < s.length(); i++) {
            char ch = s.charAt(i);
            switch (ch) {
                case '\u00FE': o.append('ş'); break;
                case '\u00F0': o.append('ğ'); break;
                case '\u00FD': o.append('ı'); break;
                case '\u00DD': o.append('İ'); break;
                case '\u00DE': o.append('Ş'); break;
                case '\u00D0': o.append('Ğ'); break;
                default: o.append(ch);
            }
        }
        return o.toString();
    }

    private static Locale loc(String s) {
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if ("ğĞşŞıİ".indexOf(c) >= 0) return new Locale("tr", "TR");
        }
        return Locale.ROOT;
    }

    /** İlk Harfler Büyük düzeni. */
    public static String titleCase(String s) {
        if (s == null || s.trim().isEmpty()) return s;
        Locale l = loc(s);
        String[] words = s.trim().split("\\s+");
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < words.length; i++) {
            String w = words[i];
            String core = w.replaceAll("^[(\\[\"']+|[)\\]\"',.!?]+$", "");
            String lower = core.toLowerCase(l);
            boolean allUpperShort = core.length() <= 3 && core.equals(core.toUpperCase(l)) && core.matches(".*\\p{L}.*") && core.length() > 1;
            String res;
            int idx = 0;
            while (idx < w.length() && !Character.isLetterOrDigit(w.charAt(idx))) idx++;
            if (idx >= w.length()) {
                res = w;
            } else if (allUpperShort) {
                res = w;
            } else if (i > 0 && SMALL.contains(lower)) {
                res = w.toLowerCase(l);
            } else {
                String rest = w.substring(idx);
                res = w.substring(0, idx) + rest.substring(0, 1).toUpperCase(l) + rest.substring(1).toLowerCase(l);
            }
            if (sb.length() > 0) sb.append(' ');
            sb.append(res);
        }
        return sb.toString();
    }

    /** Tüm kelimelerin baş harfini büyütür (uzantı korunur). Metin tamamen büyük harfse gerisini küçültür. */
    public static String capAllWords(String name) {
        if (name == null || name.isEmpty()) return name;
        int dot = name.lastIndexOf('.');
        String ext = dot > 0 && name.length() - dot <= 6 ? name.substring(dot) : "";
        String base = ext.isEmpty() ? name : name.substring(0, dot);
        Locale l = loc(base);
        boolean noLower = base.equals(base.toUpperCase(l));
        StringBuilder sb = new StringBuilder();
        boolean start = true;
        for (int i = 0; i < base.length(); i++) {
            char c = base.charAt(i);
            if (Character.isLetter(c)) {
                String ch = String.valueOf(c);
                sb.append(start ? ch.toUpperCase(l) : (noLower ? ch.toLowerCase(l) : ch));
                start = false;
            } else if (Character.isDigit(c)) {
                sb.append(c);
                start = false;
            } else {
                sb.append(c);
                if (c == ' ' || c == '_' || c == '-' || c == '(' || c == '[' || c == '.') start = true;
            }
        }
        return sb + ext;
    }

    public static String clean(String s) {
        if (s == null) return "";
        return s.replace('\u00A0', ' ').replaceAll("\\s+", " ").trim();
    }

    /** "01 - Sanatçı - Başlık" biçimindeki dosya adını ayrıştırır: {parça, sanatçı, başlık}. */
    public static String[] parseFileName(String base) {
        String s = base.replace('_', ' ').trim();
        String track = "";
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("^(\\d{1,3})\\s*[-.)]\\s*(.+)$").matcher(s);
        if (m.matches()) {
            track = m.group(1);
            s = m.group(2);
        }
        String artist = "", title = s;
        int i = s.indexOf(" - ");
        if (i > 0) {
            artist = s.substring(0, i).trim();
            title = s.substring(i + 3).trim();
        }
        return new String[]{track, artist, title};
    }
}
