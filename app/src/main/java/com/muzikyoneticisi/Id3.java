package com.muzikyoneticisi;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.charset.Charset;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Bağımsız ID3 okuyucu / yazıcı. v2.2, v2.3 ve v2.4 etiketlerini okur, her zaman ID3v2.3 yazar
 * (Windows, Android, iTunes, Traktor, Serato, Rekordbox ile en uyumlu sürüm).
 * Bilmediği çerçeveleri (PRIV, POPM, GEOB, TXXX ...) korur.
 */
public final class Id3 {
    private Id3() {}

    public static final class Frame {
        public String id;
        public byte[] data;
        Frame(String id, byte[] data) { this.id = id; this.data = data; }
    }

    public static final class Tag {
        public String title = "", artist = "", album = "", albumArtist = "", date = "", track = "", disc = "",
                genre = "", composer = "", publisher = "", bpm = "", key = "", isrc = "", copyright = "",
                comment = "", lyrics = "";
        public byte[] cover;
        public String coverMime = "image/jpeg";
        public int version;         // dosyadaki özgün sürüm (0 = etiket yok)
        public long audioStart;     // ses verisinin başladığı yer
        public long oldTagSize;     // eski ID3v2 etiketinin toplam boyutu
        public boolean hasV1;
        String commentLang = "eng", lyricsLang = "eng";
        final List<Frame> other = new ArrayList<>();

        public Tag copy() {
            Tag t = new Tag();
            t.title = title; t.artist = artist; t.album = album; t.albumArtist = albumArtist; t.date = date;
            t.track = track; t.disc = disc; t.genre = genre; t.composer = composer; t.publisher = publisher;
            t.bpm = bpm; t.key = key; t.isrc = isrc; t.copyright = copyright; t.comment = comment; t.lyrics = lyrics;
            t.cover = cover; t.coverMime = coverMime; t.version = version; t.audioStart = audioStart;
            t.oldTagSize = oldTagSize; t.hasV1 = hasV1; t.commentLang = commentLang; t.lyricsLang = lyricsLang;
            t.other.addAll(other);
            return t;
        }

        public String year() {
            return date.length() >= 4 ? date.substring(0, 4) : date;
        }

        public int trackNo() {
            String s = track;
            int i = s.indexOf('/');
            if (i >= 0) s = s.substring(0, i);
            try { return Integer.parseInt(s.trim()); } catch (Exception e) { return 0; }
        }

        public boolean isEmpty() {
            return title.isEmpty() && artist.isEmpty() && album.isEmpty() && cover == null;
        }
    }

    public static final String[] GENRES_V1 = {
            "Blues", "Classic Rock", "Country", "Dance", "Disco", "Funk", "Grunge", "Hip-Hop", "Jazz", "Metal",
            "New Age", "Oldies", "Other", "Pop", "R&B", "Rap", "Reggae", "Rock", "Techno", "Industrial",
            "Alternative", "Ska", "Death Metal", "Pranks", "Soundtrack", "Euro-Techno", "Ambient", "Trip-Hop",
            "Vocal", "Jazz+Funk", "Fusion", "Trance", "Classical", "Instrumental", "Acid", "House", "Game",
            "Sound Clip", "Gospel", "Noise", "Alternative Rock", "Bass", "Soul", "Punk", "Space", "Meditative",
            "Instrumental Pop", "Instrumental Rock", "Ethnic", "Gothic", "Darkwave", "Techno-Industrial",
            "Electronic", "Pop-Folk", "Eurodance", "Dream", "Southern Rock", "Comedy", "Cult", "Gangsta",
            "Top 40", "Christian Rap", "Pop/Funk", "Jungle", "Native American", "Cabaret", "New Wave",
            "Psychedelic", "Rave", "Showtunes", "Trailer", "Lo-Fi", "Tribal", "Acid Punk", "Acid Jazz", "Polka",
            "Retro", "Musical", "Rock & Roll", "Hard Rock"};

    private static final Set<String> MODEL_IDS = new HashSet<>(Arrays.asList(
            "TIT2", "TPE1", "TALB", "TPE2", "TRCK", "TPOS", "TYER", "TDAT", "TDRC", "TCON", "TCOM", "TPUB",
            "TBPM", "TKEY", "TSRC", "TCOP"));
    private static final Set<String> V24_ONLY = new HashSet<>(Arrays.asList(
            "TDEN", "TDOR", "TDRL", "TDTG", "TIPL", "TMCL", "TMOO", "TPRO", "TSST", "RVA2", "EQU2", "ASPI", "SEEK", "SIGN"));

    private static final Charset L1 = Charset.forName("ISO-8859-1");
    private static final Charset U16LE = Charset.forName("UTF-16LE");
    private static final Charset U16BE = Charset.forName("UTF-16BE");
    private static final Charset U8 = Charset.forName("UTF-8");

    // ------------------------------------------------------------------ OKUMA

    /** MP3 veya FLAC'i uzantıya göre okur. */
    public static Tag readAny(File f) throws IOException {
        if (Aiff.is(f)) return Aiff.read(f).tag;
        return Utils.isFlac(f) ? Flac.read(f) : read(f);
    }

    /** MP3 veya FLAC'e uzantıya göre yazar. */
    public static void writeAny(File f, Tag t, boolean keepDate) throws IOException {
        if (Aiff.is(f)) Aiff.write(f, t, keepDate);
        else if (Utils.isFlac(f)) Flac.write(f, t, keepDate); else write(f, t, keepDate);
    }

    public static Tag read(File f) throws IOException {
        Tag t = new Tag();
        try (RandomAccessFile r = new RandomAccessFile(f, "r")) {
            long len = r.length();
            if (len >= 128) {
                byte[] b = new byte[3];
                r.seek(len - 128);
                r.readFully(b);
                t.hasV1 = b[0] == 'T' && b[1] == 'A' && b[2] == 'G';
            }
            long pos = 0;
            boolean first = true;
            while (pos + 10 <= len) {
                r.seek(pos);
                byte[] h = new byte[10];
                r.readFully(h);
                if (!(h[0] == 'I' && h[1] == 'D' && h[2] == '3')) break;
                int major = h[3] & 0xFF;
                int flags = h[5] & 0xFF;
                int size = syncsafe(h, 6);
                if (size < 0 || pos + 10 + size > len) break;
                long total = 10 + size + (((flags & 0x10) != 0 && major == 4) ? 10 : 0);
                if (first) {
                    byte[] data = new byte[size];
                    r.readFully(data);
                    try {
                        parse(t, major, flags, data);
                    } catch (RuntimeException ex) {
                        // bozuk etiket: elde ne varsa onu kullan
                    }
                    t.version = major;
                    first = false;
                }
                pos += total;
            }
            t.audioStart = pos;
            t.oldTagSize = pos;
        }
        return t;
    }

    static int syncsafe(byte[] b, int o) {
        for (int i = 0; i < 4; i++) if ((b[o + i] & 0x80) != 0) return -1;
        return ((b[o] & 0x7F) << 21) | ((b[o + 1] & 0x7F) << 14) | ((b[o + 2] & 0x7F) << 7) | (b[o + 3] & 0x7F);
    }

    private static int be32(byte[] b, int o) {
        return ((b[o] & 0xFF) << 24) | ((b[o + 1] & 0xFF) << 16) | ((b[o + 2] & 0xFF) << 8) | (b[o + 3] & 0xFF);
    }

    private static byte[] unsync(byte[] d) {
        ByteArrayOutputStream o = new ByteArrayOutputStream(d.length);
        for (int i = 0; i < d.length; i++) {
            o.write(d[i]);
            if ((d[i] & 0xFF) == 0xFF && i + 1 < d.length && d[i + 1] == 0) i++;
        }
        return o.toByteArray();
    }

    /** Bir ID3v2 bloğundan (10 baytlık başlık dahil) etiket okur; AIFF gibi kaplayıcı biçimler için. */
    static Tag fromId3Bytes(byte[] b) {
        if (b == null || b.length < 10 || b[0] != 'I' || b[1] != 'D' || b[2] != '3') return null;
        int major = b[3] & 0xFF, flags = b[5] & 0xFF, size = syncsafe(b, 6);
        if (size < 0 || 10 + size > b.length) size = b.length - 10;
        byte[] data = java.util.Arrays.copyOfRange(b, 10, 10 + size);
        Tag t = new Tag();
        try { parse(t, major, flags, data); } catch (RuntimeException ignored) { }
        t.version = major;
        return t;
    }

    private static void parse(Tag t, int major, int flags, byte[] data) {
        if (major == 3 && (flags & 0x80) != 0) data = unsync(data);
        int pos = 0;
        if ((flags & 0x40) != 0 && major >= 3) {
            if (major == 3) {
                pos = 4 + be32(data, 0);
            } else {
                int es = syncsafe(data, 0);
                pos = es < 4 ? 0 : es;
            }
        }
        List<Frame> frames = new ArrayList<>();
        if (major == 2) {
            while (pos + 6 <= data.length) {
                if (data[pos] == 0) break;
                String id = new String(data, pos, 3, L1);
                int size = ((data[pos + 3] & 0xFF) << 16) | ((data[pos + 4] & 0xFF) << 8) | (data[pos + 5] & 0xFF);
                pos += 6;
                if (size < 0 || pos + size > data.length) break;
                byte[] pl = Arrays.copyOfRange(data, pos, pos + size);
                pos += size;
                String nid = map22(id);
                if (nid == null) continue;
                if (nid.equals("APIC")) pl = convertPic22(pl);
                if (pl != null) frames.add(new Frame(nid, pl));
            }
        } else {
            while (pos + 10 <= data.length) {
                if (data[pos] == 0) break;
                String id = new String(data, pos, 4, L1);
                int size = major == 4 ? syncsafe(data, pos + 4) : be32(data, pos + 4);
                int f1 = data[pos + 8] & 0xFF, f2 = data[pos + 9] & 0xFF;
                pos += 10;
                if (size < 0 || pos + size > data.length) break;
                byte[] pl = Arrays.copyOfRange(data, pos, pos + size);
                pos += size;
                boolean drop = false, dli = false, unsyncF = false, group = false;
                if (major == 3) {
                    if ((f2 & 0xC0) != 0) drop = true;      // sıkıştırılmış / şifreli
                    if ((f2 & 0x20) != 0) group = true;
                } else {
                    if ((f2 & 0x0C) != 0) drop = true;
                    if ((f2 & 0x40) != 0) group = true;
                    if ((f2 & 0x01) != 0) dli = true;
                    if ((f2 & 0x02) != 0 || (flags & 0x80) != 0) unsyncF = true;
                }
                if (drop || V24_ONLY.contains(id)) continue;
                if (group && pl.length > 1) pl = Arrays.copyOfRange(pl, 1, pl.length);
                if (dli && pl.length > 4) pl = Arrays.copyOfRange(pl, 4, pl.length);
                if (unsyncF) pl = unsync(pl);
                if (!id.matches("[A-Z0-9]{4}")) continue;
                frames.add(new Frame(id, pl));
            }
        }
        String tyer = "", tdat = "", tdrc = "";
        boolean gotComm = false, gotUslt = false, gotPic = false, gotPicAny = false;
        Frame anyPic = null;
        Set<String> seen = new HashSet<>();
        for (Frame f : frames) {
            String id = f.id;
            if (id.equals("COMM") && !gotComm) {
                String[] c = parseLangText(f.data);
                if (c != null && c[1].isEmpty()) {
                    t.comment = c[2];
                    t.commentLang = c[0];
                    gotComm = true;
                    continue;
                }
            }
            if (id.equals("USLT") && !gotUslt) {
                String[] c = parseLangText(f.data);
                if (c != null && c[1].isEmpty()) {
                    t.lyrics = c[2];
                    t.lyricsLang = c[0];
                    gotUslt = true;
                    continue;
                }
            }
            if (id.equals("APIC")) {
                Object[] p = parseApic(f.data);
                if (p != null) {
                    int type = (Integer) p[0];
                    if (!gotPic && type == 3) {
                        t.cover = (byte[]) p[2];
                        t.coverMime = (String) p[1];
                        gotPic = true;
                        continue;
                    }
                    if (anyPic == null) anyPic = f;
                }
                t.other.add(f);
                continue;
            }
            if (MODEL_IDS.contains(id)) {
                if (!seen.add(id)) continue;
                String v = textOf(f.data);
                switch (id) {
                    case "TIT2": t.title = v; break;
                    case "TPE1": t.artist = v; break;
                    case "TALB": t.album = v; break;
                    case "TPE2": t.albumArtist = v; break;
                    case "TRCK": t.track = v; break;
                    case "TPOS": t.disc = v; break;
                    case "TCON": t.genre = normGenre(v); break;
                    case "TCOM": t.composer = v; break;
                    case "TPUB": t.publisher = v; break;
                    case "TBPM": t.bpm = v; break;
                    case "TKEY": t.key = v; break;
                    case "TSRC": t.isrc = v; break;
                    case "TCOP": t.copyright = v; break;
                    case "TYER": tyer = v; break;
                    case "TDAT": tdat = v; break;
                    case "TDRC": tdrc = v; break;
                    default: break;
                }
                continue;
            }
            t.other.add(f);
        }
        if (!tdrc.isEmpty()) {
            t.date = tdrc.length() > 10 ? tdrc.substring(0, 10) : tdrc;
        } else if (!tyer.isEmpty()) {
            t.date = tyer;
            if (tdat.length() == 4 && tyer.length() == 4 && tdat.matches("\\d{4}")) {
                t.date = tyer + "-" + tdat.substring(2, 4) + "-" + tdat.substring(0, 2);
            }
        }
        if (t.cover == null && anyPic != null) {
            Object[] p = parseApic(anyPic.data);
            if (p != null) {
                t.cover = (byte[]) p[2];
                t.coverMime = (String) p[1];
                t.other.remove(anyPic);
            }
        }
    }

    private static String map22(String id) {
        switch (id) {
            case "TT2": return "TIT2";
            case "TP1": return "TPE1";
            case "TAL": return "TALB";
            case "TP2": return "TPE2";
            case "TRK": return "TRCK";
            case "TPA": return "TPOS";
            case "TYE": return "TYER";
            case "TDA": return "TDAT";
            case "TCO": return "TCON";
            case "TCM": return "TCOM";
            case "TPB": return "TPUB";
            case "TBP": return "TBPM";
            case "TKE": return "TKEY";
            case "TRC": return "TSRC";
            case "TCR": return "TCOP";
            case "COM": return "COMM";
            case "ULT": return "USLT";
            case "PIC": return "APIC";
            default: return null;
        }
    }

    private static byte[] convertPic22(byte[] d) {
        if (d.length < 6) return null;
        String fmt = new String(d, 1, 3, L1).toUpperCase();
        String mime = fmt.equals("PNG") ? "image/png" : "image/jpeg";
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        o.write(d[0]);
        byte[] m = mime.getBytes(L1);
        o.write(m, 0, m.length);
        o.write(0);
        o.write(d, 4, d.length - 4);
        return o.toByteArray();
    }

    private static int termLen(int enc) { return (enc == 1 || enc == 2) ? 2 : 1; }

    private static int findTerm(byte[] d, int from, int enc) {
        if (termLen(enc) == 1) {
            for (int i = from; i < d.length; i++) if (d[i] == 0) return i;
        } else {
            for (int i = from; i + 1 < d.length; i += 2) if (d[i] == 0 && d[i + 1] == 0) return i;
        }
        return -1;
    }

    private static String decode(byte[] d, int off, int len, int enc) {
        if (len <= 0) return "";
        String s;
        switch (enc) {
            case 1: {
                if (len >= 2 && (d[off] & 0xFF) == 0xFF && (d[off + 1] & 0xFF) == 0xFE)
                    s = new String(d, off + 2, len - 2, U16LE);
                else if (len >= 2 && (d[off] & 0xFF) == 0xFE && (d[off + 1] & 0xFF) == 0xFF)
                    s = new String(d, off + 2, len - 2, U16BE);
                else s = new String(d, off, len, U16LE);
                break;
            }
            case 2: s = new String(d, off, len, U16BE); break;
            case 3: s = new String(d, off, len, U8); break;
            default: s = new String(d, off, len, L1); break;
        }
        return fixMojibake(s);
    }

    /** "â\u0080¢" gibi UTF-8'in Latin-1 sanılmış halini ("•") onarır. */
    static String fixMojibake(String s) {
        if (s == null || s.length() < 2) return s;
        s = s.replace("\u00e2\u0080\u00a2", "\u2022").replace("\u00e2\ufffd\u00a2", "\u2022").replace("\u00e2\u20ac\u00a2", "\u2022");
        // UTF-8 baytları Çince kod sayfasıyla (Big5/GBK…) okunmuş: "Y覺ld覺z" → "Yıldız"
        boolean wide = false;
        for (int i = 0; i < s.length(); i++) if (s.charAt(i) > 0xFF) { wide = true; break; }
        if (wide) {
            for (String cs : new String[]{"Big5", "GBK", "Shift_JIS", "EUC-KR"}) {
                try {
                    byte[] bb = encodeAll(s, cs);
                    String u = U8.newDecoder().onMalformedInput(java.nio.charset.CodingErrorAction.REPORT)
                            .onUnmappableCharacter(java.nio.charset.CodingErrorAction.REPORT)
                            .decode(java.nio.ByteBuffer.wrap(bb)).toString();
                    if (!u.equals(s)) return u;
                } catch (Exception ignored) { }
            }
            return s;
        }
        // UTF-8 baytları Latin-1 ya da Windows-1252 sanılarak okunmuş olabilir ("DARMADAĞIN" → "DARMADAÄžIN")
        boolean sus = false;
        byte[] raw = new byte[s.length()];
        java.nio.charset.Charset w1252 = java.nio.charset.Charset.forName("windows-1252");
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            int b;
            if (c < 0x100) b = c;
            else {
                java.nio.ByteBuffer bb;
                try {
                    bb = w1252.newEncoder().onUnmappableCharacter(java.nio.charset.CodingErrorAction.REPORT)
                            .encode(java.nio.CharBuffer.wrap(new char[]{c}));
                } catch (Exception e) { return s; }
                if (bb.remaining() != 1) return s;
                b = bb.get() & 0xFF;
            }
            raw[i] = (byte) b;
            if (b >= 0xC2 && b <= 0xF4) sus = true;
        }
        if (!sus) return s;
        try {
            java.nio.charset.CharsetDecoder dec = U8.newDecoder()
                    .onMalformedInput(java.nio.charset.CodingErrorAction.REPORT)
                    .onUnmappableCharacter(java.nio.charset.CodingErrorAction.REPORT);
            return dec.decode(java.nio.ByteBuffer.wrap(raw)).toString();
        } catch (Exception e) { return s; }
    }

    private static byte[] encodeAll(String s, String cs) throws Exception {
        java.nio.ByteBuffer b = java.nio.charset.Charset.forName(cs).newEncoder()
                .onUnmappableCharacter(java.nio.charset.CodingErrorAction.REPORT)
                .onMalformedInput(java.nio.charset.CodingErrorAction.REPORT)
                .encode(java.nio.CharBuffer.wrap(s));
        byte[] out = new byte[b.remaining()];
        b.get(out);
        return out;
    }

    static String textOf(byte[] d) {
        if (d.length < 2) return "";
        int enc = d[0] & 0xFF;
        String s = decode(d, 1, d.length - 1, enc);
        // çoklu değerleri (\0 ile ayrılmış) birleştir, sondaki boşlukları at
        s = s.replace("\0", "\u0001");
        while (s.endsWith("\u0001")) s = s.substring(0, s.length() - 1);
        return s.replace("\u0001", ", ").trim();
    }

    private static String[] parseLangText(byte[] d) {
        if (d.length < 5) return null;
        int enc = d[0] & 0xFF;
        String lang = new String(d, 1, 3, L1);
        int e = findTerm(d, 4, enc);
        if (e < 0) return null;
        String desc = decode(d, 4, e - 4, enc);
        int start = e + termLen(enc);
        String txt = start <= d.length ? decode(d, start, d.length - start, enc) : "";
        while (txt.endsWith("\0")) txt = txt.substring(0, txt.length() - 1);
        return new String[]{lang, desc.trim(), txt};
    }

    private static Object[] parseApic(byte[] d) {
        if (d.length < 8) return null;
        int enc = d[0] & 0xFF;
        int i = 1;
        int e = i;
        while (e < d.length && d[e] != 0) e++;
        if (e >= d.length) return null;
        String mime = new String(d, i, e - i, L1).toLowerCase();
        i = e + 1;
        if (i >= d.length) return null;
        int type = d[i] & 0xFF;
        i++;
        int de = findTerm(d, i, enc);
        if (de < 0) return null;
        i = de + termLen(enc);
        if (i >= d.length) return null;
        byte[] img = Arrays.copyOfRange(d, i, d.length);
        mime = sniffMime(img, mime);
        return new Object[]{type, mime, img};
    }

    public static String sniffMime(byte[] img, String fallback) {
        if (img.length > 4) {
            if ((img[0] & 0xFF) == 0xFF && (img[1] & 0xFF) == 0xD8) return "image/jpeg";
            if ((img[0] & 0xFF) == 0x89 && img[1] == 'P' && img[2] == 'N' && img[3] == 'G') return "image/png";
        }
        if (fallback == null || fallback.isEmpty() || fallback.equals("jpg") || fallback.equals("image/jpg")) return "image/jpeg";
        return fallback;
    }

    private static String normGenre(String v) {
        if (v == null) return "";
        v = v.trim();
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("^\\((\\d{1,3})\\)(.*)$").matcher(v);
        if (m.matches()) {
            String rest = m.group(2).trim();
            if (!rest.isEmpty()) return rest;
            int n = Integer.parseInt(m.group(1));
            return n < GENRES_V1.length ? GENRES_V1[n] : v;
        }
        if (v.matches("\\d{1,3}")) {
            int n = Integer.parseInt(v);
            if (n < GENRES_V1.length) return GENRES_V1[n];
        }
        return v;
    }

    // ------------------------------------------------------------------ YAZMA

    private static void put32(ByteArrayOutputStream o, int v) {
        o.write(v >>> 24); o.write(v >>> 16); o.write(v >>> 8); o.write(v);
    }

    private static boolean latin1Ok(String s) {
        for (int i = 0; i < s.length(); i++) if (s.charAt(i) > 0xFF) return false;
        return true;
    }

    private static byte[] encText(String s) {
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        if (latin1Ok(s)) {
            o.write(0);
            byte[] b = s.getBytes(L1);
            o.write(b, 0, b.length);
        } else {
            o.write(1);
            o.write(0xFF); o.write(0xFE);
            byte[] b = s.getBytes(U16LE);
            o.write(b, 0, b.length);
        }
        return o.toByteArray();
    }

    /** COMM / USLT çerçevesi (kısa açıklama boş). */
    private static byte[] encLangText(String lang, String s) {
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        boolean l1 = latin1Ok(s);
        o.write(l1 ? 0 : 1);
        byte[] lb = (lang == null || lang.length() != 3 ? "eng" : lang).getBytes(L1);
        o.write(lb, 0, 3);
        if (l1) {
            o.write(0);
            byte[] b = s.getBytes(L1);
            o.write(b, 0, b.length);
        } else {
            o.write(0xFF); o.write(0xFE); o.write(0); o.write(0);
            o.write(0xFF); o.write(0xFE);
            byte[] b = s.getBytes(U16LE);
            o.write(b, 0, b.length);
        }
        return o.toByteArray();
    }

    private static byte[] encApic(byte[] img, String mime) {
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        o.write(0);
        byte[] m = mime.getBytes(L1);
        o.write(m, 0, m.length);
        o.write(0);
        o.write(3);
        o.write(0);
        o.write(img, 0, img.length);
        return o.toByteArray();
    }

    private static void frame(ByteArrayOutputStream o, String id, byte[] payload) {
        byte[] ib = id.getBytes(L1);
        o.write(ib, 0, 4);
        put32(o, payload.length);
        o.write(0);
        o.write(0);
        o.write(payload, 0, payload.length);
    }

    private static void textFrame(ByteArrayOutputStream o, String id, String v) {
        if (v == null) return;
        v = v.replace("\0", "").trim();
        if (v.isEmpty()) return;
        frame(o, id, encText(v));
    }

    static byte[] buildFrames(Tag t) {
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        textFrame(o, "TIT2", t.title);
        textFrame(o, "TPE1", t.artist);
        textFrame(o, "TALB", t.album);
        textFrame(o, "TPE2", t.albumArtist);
        textFrame(o, "TRCK", t.track);
        textFrame(o, "TPOS", t.disc);
        String d = t.date == null ? "" : t.date.trim();
        if (d.length() >= 4 && d.substring(0, 4).matches("\\d{4}")) {
            textFrame(o, "TYER", d.substring(0, 4));
            java.util.regex.Matcher m = java.util.regex.Pattern.compile("^\\d{4}-(\\d{2})-(\\d{2})").matcher(d);
            if (m.find()) textFrame(o, "TDAT", m.group(2) + m.group(1));
        } else if (!d.isEmpty()) {
            textFrame(o, "TYER", d);
        }
        textFrame(o, "TCON", t.genre);
        textFrame(o, "TCOM", t.composer);
        textFrame(o, "TPUB", t.publisher);
        textFrame(o, "TBPM", t.bpm);
        textFrame(o, "TKEY", t.key);
        textFrame(o, "TSRC", t.isrc);
        textFrame(o, "TCOP", t.copyright);
        if (t.comment != null && !t.comment.trim().isEmpty()) frame(o, "COMM", encLangText(t.commentLang, t.comment.trim()));
        if (t.lyrics != null && !t.lyrics.trim().isEmpty()) frame(o, "USLT", encLangText(t.lyricsLang, t.lyrics.trim()));
        if (t.cover != null && t.cover.length > 0) frame(o, "APIC", encApic(t.cover, sniffMime(t.cover, t.coverMime)));
        for (Frame f : t.other) {
            if (MODEL_IDS.contains(f.id) || f.data.length == 0) continue;
            frame(o, f.id, f.data);
        }
        return o.toByteArray();
    }

    /** Başlığıyla birlikte tam ID3v2.3 bloğu (AIFF "ID3 " parçası için). */
    static byte[] buildBlock(Tag t) {
        byte[] fr = buildFrames(t);
        byte[] h = header(fr.length);
        byte[] o = new byte[h.length + fr.length];
        System.arraycopy(h, 0, o, 0, h.length);
        System.arraycopy(fr, 0, o, h.length, fr.length);
        return o;
    }

    private static byte[] header(int bodySize) {
        byte[] h = new byte[10];
        h[0] = 'I'; h[1] = 'D'; h[2] = '3'; h[3] = 3; h[4] = 0; h[5] = 0;
        h[6] = (byte) ((bodySize >> 21) & 0x7F);
        h[7] = (byte) ((bodySize >> 14) & 0x7F);
        h[8] = (byte) ((bodySize >> 7) & 0x7F);
        h[9] = (byte) (bodySize & 0x7F);
        return h;
    }

    /** Etiketi dosyaya yazar. Mümkünse yerinde, değilse dosyayı yeniden yazarak. */
    public static void write(File f, Tag t, boolean keepDate) throws IOException {
        Tag cur = read(f);
        long oldTotal = cur.oldTagSize;
        long mtime = f.lastModified();
        byte[] frames = buildFrames(t);
        int need = 10 + frames.length;
        if (oldTotal >= need) {
            // yerinde yaz: kalan kısmı sıfırla (dolgu)
            try (RandomAccessFile r = new RandomAccessFile(f, "rw")) {
                r.seek(0);
                r.write(header((int) oldTotal - 10));
                r.write(frames);
                long padLen = oldTotal - need;
                byte[] zero = new byte[(int) Math.min(padLen, 65536)];
                long left = padLen;
                while (left > 0) {
                    int n = (int) Math.min(left, zero.length);
                    r.write(zero, 0, n);
                    left -= n;
                }
            }
        } else {
            int padding = 2048;
            File tmp = new File(f.getParentFile(), "." + f.getName() + ".yazim.tmp");
            try (FileInputStream in = new FileInputStream(f); FileOutputStream out = new FileOutputStream(tmp)) {
                long skipped = 0;
                while (skipped < cur.audioStart) {
                    long n = in.skip(cur.audioStart - skipped);
                    if (n <= 0) break;
                    skipped += n;
                }
                out.write(header(frames.length + padding));
                out.write(frames);
                out.write(new byte[padding]);
                byte[] buf = new byte[1 << 16];
                int n;
                while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
                out.getFD().sync();
            } catch (IOException e) {
                tmp.delete();
                throw e;
            }
            if (!tmp.renameTo(f)) {
                tmp.delete();
                throw new IOException("Dosya değiştirilemedi");
            }
        }
        if (cur.hasV1) writeV1(f, t);
        if (keepDate) f.setLastModified(mtime);
    }

    private static byte[] fixed(String s, int n) {
        byte[] out = new byte[n];
        byte[] b = (s == null ? "" : s).getBytes(L1);
        System.arraycopy(b, 0, out, 0, Math.min(n, b.length));
        return out;
    }

    private static void writeV1(File f, Tag t) {
        try (RandomAccessFile r = new RandomAccessFile(f, "rw")) {
            long len = r.length();
            if (len < 128) return;
            r.seek(len - 128);
            byte[] sig = new byte[3];
            r.readFully(sig);
            if (!(sig[0] == 'T' && sig[1] == 'A' && sig[2] == 'G')) return;
            byte[] b = new byte[128];
            b[0] = 'T'; b[1] = 'A'; b[2] = 'G';
            System.arraycopy(fixed(t.title, 30), 0, b, 3, 30);
            System.arraycopy(fixed(t.artist, 30), 0, b, 33, 30);
            System.arraycopy(fixed(t.album, 30), 0, b, 63, 30);
            System.arraycopy(fixed(t.year(), 4), 0, b, 93, 4);
            System.arraycopy(fixed(t.comment, 28), 0, b, 97, 28);
            b[125] = 0;
            b[126] = (byte) Math.min(255, t.trackNo());
            int g = 255;
            for (int i = 0; i < GENRES_V1.length; i++) if (GENRES_V1[i].equalsIgnoreCase(t.genre)) { g = i; break; }
            b[127] = (byte) g;
            r.seek(len - 128);
            r.write(b);
        } catch (IOException ignored) {
        }
    }
}
