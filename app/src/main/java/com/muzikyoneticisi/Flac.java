package com.muzikyoneticisi;

import android.graphics.BitmapFactory;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/** FLAC etiket okuma/yazma (Vorbis comment + PICTURE). Bilinmeyen alanlar ve diğer bloklar korunur. */
public final class Flac {
    private Flac() {}

    private static final class Block {
        int type;
        byte[] data;
        Block(int type, byte[] data) { this.type = type; this.data = data; }
    }

    private static final class Parsed {
        long markerPos;         // "fLaC" konumu
        long audioStart;        // ses verisinin başladığı yer
        final List<Block> blocks = new ArrayList<>();
    }

    private static Parsed parse(RandomAccessFile r) throws IOException {
        Parsed p = new Parsed();
        byte[] h = new byte[10];
        r.seek(0);
        long pos = 0;
        r.readFully(h, 0, 10);
        if (h[0] == 'I' && h[1] == 'D' && h[2] == '3') {
            long sz = ((h[6] & 0x7F) << 21) | ((h[7] & 0x7F) << 14) | ((h[8] & 0x7F) << 7) | (h[9] & 0x7F);
            pos = 10 + sz;
        }
        r.seek(pos);
        byte[] m = new byte[4];
        r.readFully(m);
        if (m[0] != 'f' || m[1] != 'L' || m[2] != 'a' || m[3] != 'C') throw new IOException("FLAC dosyası değil");
        p.markerPos = pos;
        pos += 4;
        boolean last = false;
        while (!last) {
            r.seek(pos);
            int hd = r.readUnsignedByte();
            last = (hd & 0x80) != 0;
            int type = hd & 0x7F;
            int len = (r.readUnsignedByte() << 16) | (r.readUnsignedByte() << 8) | r.readUnsignedByte();
            if (pos + 4 + len > r.length()) throw new IOException("Bozuk FLAC başlığı");
            byte[] d = new byte[len];
            r.readFully(d);
            p.blocks.add(new Block(type, d));
            pos += 4 + len;
        }
        p.audioStart = pos;
        return p;
    }

    private static int le32(byte[] b, int o) {
        return (b[o] & 0xFF) | ((b[o + 1] & 0xFF) << 8) | ((b[o + 2] & 0xFF) << 16) | ((b[o + 3] & 0xFF) << 24);
    }

    private static int be32(byte[] b, int o) {
        return ((b[o] & 0xFF) << 24) | ((b[o + 1] & 0xFF) << 16) | ((b[o + 2] & 0xFF) << 8) | (b[o + 3] & 0xFF);
    }

    public static Id3.Tag read(File f) throws IOException {
        Id3.Tag t = new Id3.Tag();
        try (RandomAccessFile r = new RandomAccessFile(f, "r")) {
            Parsed p = parse(r);
            t.version = 0;
            t.audioStart = p.audioStart;
            String trackTotal = "", discTotal = "";
            int coverPriority = -1;
            for (Block b : p.blocks) {
                if (b.type == 4) {
                    byte[] d = b.data;
                    int o = 0;
                    int vl = le32(d, o); o += 4 + vl;
                    int n = le32(d, o); o += 4;
                    for (int i = 0; i < n && o + 4 <= d.length; i++) {
                        int l = le32(d, o); o += 4;
                        if (l < 0 || o + l > d.length) break;
                        String s = new String(d, o, l, StandardCharsets.UTF_8);
                        o += l;
                        int eq = s.indexOf('=');
                        if (eq <= 0) continue;
                        String k = s.substring(0, eq).toUpperCase(java.util.Locale.ROOT);
                        String v = Id3.fixMojibake(s.substring(eq + 1));
                        switch (k) {
                            case "TITLE": t.title = append(t.title, v); break;
                            case "ARTIST": t.artist = append(t.artist, v); break;
                            case "ALBUM": t.album = append(t.album, v); break;
                            case "ALBUMARTIST": t.albumArtist = append(t.albumArtist, v); break;
                            case "DATE": case "YEAR": if (t.date.isEmpty()) t.date = v; break;
                            case "TRACKNUMBER": if (t.track.isEmpty()) t.track = v; break;
                            case "TRACKTOTAL": case "TOTALTRACKS": trackTotal = v; break;
                            case "DISCNUMBER": if (t.disc.isEmpty()) t.disc = v; break;
                            case "DISCTOTAL": case "TOTALDISCS": discTotal = v; break;
                            case "GENRE": t.genre = append(t.genre, v); break;
                            case "COMPOSER": t.composer = append(t.composer, v); break;
                            case "ORGANIZATION": case "LABEL": case "PUBLISHER": if (t.publisher.isEmpty()) t.publisher = v; break;
                            case "BPM": t.bpm = v; break;
                            case "INITIALKEY": case "KEY": if (t.key.isEmpty()) t.key = v; break;
                            case "ISRC": t.isrc = v; break;
                            case "COPYRIGHT": t.copyright = v; break;
                            case "COMMENT": case "DESCRIPTION": if (t.comment.isEmpty()) t.comment = v; break;
                            case "LYRICS": case "UNSYNCEDLYRICS": if (t.lyrics.isEmpty()) t.lyrics = v; break;
                            default: t.other.add(new Id3.Frame("VC", s.getBytes(StandardCharsets.UTF_8)));
                        }
                    }
                } else if (b.type == 6) {
                    byte[] d = b.data;
                    int o = 0;
                    int pt = be32(d, o); o += 4;
                    int ml = be32(d, o); o += 4;
                    String mime = new String(d, o, ml, StandardCharsets.ISO_8859_1); o += ml;
                    int dl = be32(d, o); o += 4 + dl;
                    o += 16;
                    int len = be32(d, o); o += 4;
                    if (len < 0 || o + len > d.length) continue;
                    int pri = pt == 3 ? 2 : (t.cover == null ? 1 : 0);
                    if (pri > coverPriority) {
                        if (t.cover != null) t.other.add(new Id3.Frame("PIC", pictureBlock(t.cover, t.coverMime, 0, true)));
                        t.cover = java.util.Arrays.copyOfRange(d, o, o + len);
                        t.coverMime = mime.isEmpty() ? "image/jpeg" : mime;
                        coverPriority = pri;
                    } else {
                        t.other.add(new Id3.Frame("PIC", b.data));
                    }
                }
            }
            if (!trackTotal.isEmpty() && !t.track.isEmpty() && !t.track.contains("/")) t.track += "/" + trackTotal;
            if (!discTotal.isEmpty() && !t.disc.isEmpty() && !t.disc.contains("/")) t.disc += "/" + discTotal;
        } catch (java.io.EOFException e) {
            throw new IOException("FLAC okunamadı");
        }
        return t;
    }

    private static String append(String cur, String v) {
        return cur.isEmpty() ? v : cur + ", " + v;
    }

    // ------------------------------------------------------------ yazma

    private static void field(ByteArrayOutputStream o, String k, String v) throws IOException {
        if (v == null || v.trim().isEmpty()) return;
        entry(o, k + "=" + v.trim());
    }

    private static int count;

    private static void entry(ByteArrayOutputStream o, String s) throws IOException {
        byte[] b = s.getBytes(StandardCharsets.UTF_8);
        putLe32(o, b.length);
        o.write(b);
        count++;
    }

    private static void putLe32(ByteArrayOutputStream o, int v) {
        o.write(v & 0xFF); o.write((v >> 8) & 0xFF); o.write((v >> 16) & 0xFF); o.write((v >> 24) & 0xFF);
    }

    private static void putBe32(ByteArrayOutputStream o, int v) {
        o.write((v >> 24) & 0xFF); o.write((v >> 16) & 0xFF); o.write((v >> 8) & 0xFF); o.write(v & 0xFF);
    }

    private static byte[] vorbis(Id3.Tag t, byte[] vendor) throws IOException {
        ByteArrayOutputStream body = new ByteArrayOutputStream();
        count = 0;
        field(body, "TITLE", t.title);
        field(body, "ARTIST", t.artist);
        field(body, "ALBUM", t.album);
        field(body, "ALBUMARTIST", t.albumArtist);
        field(body, "DATE", t.date);
        String tr = t.track == null ? "" : t.track.trim();
        if (tr.contains("/")) {
            field(body, "TRACKNUMBER", tr.substring(0, tr.indexOf('/')));
            field(body, "TRACKTOTAL", tr.substring(tr.indexOf('/') + 1));
        } else field(body, "TRACKNUMBER", tr);
        String dc = t.disc == null ? "" : t.disc.trim();
        if (dc.contains("/")) {
            field(body, "DISCNUMBER", dc.substring(0, dc.indexOf('/')));
            field(body, "DISCTOTAL", dc.substring(dc.indexOf('/') + 1));
        } else field(body, "DISCNUMBER", dc);
        field(body, "GENRE", t.genre);
        field(body, "COMPOSER", t.composer);
        field(body, "ORGANIZATION", t.publisher);
        field(body, "BPM", t.bpm);
        field(body, "INITIALKEY", t.key);
        field(body, "ISRC", t.isrc);
        field(body, "COPYRIGHT", t.copyright);
        field(body, "COMMENT", t.comment);
        field(body, "LYRICS", t.lyrics);
        for (Id3.Frame fr : t.other) if (fr.id.equals("VC")) entry(body, new String(fr.data, StandardCharsets.UTF_8));
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        putLe32(o, vendor.length);
        o.write(vendor);
        putLe32(o, count);
        o.write(body.toByteArray());
        return o.toByteArray();
    }

    private static byte[] pictureBlock(byte[] img, String mime, int pictureType, boolean raw) throws IOException {
        BitmapFactory.Options op = new BitmapFactory.Options();
        op.inJustDecodeBounds = true;
        BitmapFactory.decodeByteArray(img, 0, img.length, op);
        byte[] mb = (mime == null || mime.isEmpty() ? "image/jpeg" : mime).getBytes(StandardCharsets.ISO_8859_1);
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        putBe32(o, 3);
        putBe32(o, mb.length);
        o.write(mb);
        putBe32(o, 0);
        putBe32(o, Math.max(0, op.outWidth));
        putBe32(o, Math.max(0, op.outHeight));
        putBe32(o, 24);
        putBe32(o, 0);
        putBe32(o, img.length);
        o.write(img);
        return o.toByteArray();
    }

    private static void header(ByteArrayOutputStream o, int type, int len, boolean last) {
        o.write((last ? 0x80 : 0) | type);
        o.write((len >> 16) & 0xFF); o.write((len >> 8) & 0xFF); o.write(len & 0xFF);
    }

    /** Yeni üst veri bölgesini (STREAMINFO … PADDING) kurar. padding: sondaki boşluk (bayt, 0 ise yok). */
    private static byte[] buildMeta(Parsed p, Id3.Tag t, int padding) throws IOException {
        Block si = null;
        List<Block> keep = new ArrayList<>();
        byte[] vendor = "Muzik Yoneticisi".getBytes(StandardCharsets.UTF_8);
        for (Block b : p.blocks) {
            if (b.type == 0) si = b;
            else if (b.type == 2 || b.type == 3 || b.type == 5) keep.add(b);
            else if (b.type == 4 && b.data.length >= 4) {
                int vl = le32(b.data, 0);
                if (vl > 0 && 4 + vl <= b.data.length) vendor = java.util.Arrays.copyOfRange(b.data, 4, 4 + vl);
            }
        }
        if (si == null) throw new IOException("STREAMINFO yok");
        List<Block> out = new ArrayList<>();
        out.add(si);
        out.addAll(keep);
        out.add(new Block(4, vorbis(t, vendor)));
        if (t.cover != null) out.add(new Block(6, pictureBlock(t.cover, t.coverMime, 3, false)));
        for (Id3.Frame fr : t.other) if (fr.id.equals("PIC")) out.add(new Block(6, fr.data));
        if (padding > 0) out.add(new Block(1, new byte[padding - 4]));
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        for (int i = 0; i < out.size(); i++) {
            Block b = out.get(i);
            header(o, b.type, b.data.length, i == out.size() - 1);
            o.write(b.data);
        }
        return o.toByteArray();
    }

    public static void write(File f, Id3.Tag t, boolean keepDate) throws IOException {
        long mtime = f.lastModified();
        Parsed p;
        try (RandomAccessFile r = new RandomAccessFile(f, "r")) { p = parse(r); }
        long oldMeta = p.audioStart - (p.markerPos + 4);
        byte[] tight = buildMeta(p, t, 0);
        long slack = oldMeta - tight.length;
        if (slack == 0 || slack >= 4) {
            // yerinde yaz: kalan boşluğu PADDING yap
            byte[] meta = slack == 0 ? tight : buildMeta(p, t, (int) slack);
            if (meta.length == oldMeta) {
                try (RandomAccessFile r = new RandomAccessFile(f, "rw")) {
                    r.seek(p.markerPos + 4);
                    r.write(meta);
                }
                if (keepDate) f.setLastModified(mtime);
                return;
            }
        }
        // yeniden yaz: 8 KB boşlukla
        byte[] meta = buildMeta(p, t, 8192);
        File tmp = new File(f.getParentFile(), "." + f.getName() + ".tmp");
        try (RandomAccessFile in = new RandomAccessFile(f, "r");
             java.io.FileOutputStream out = new java.io.FileOutputStream(tmp)) {
            byte[] buf = new byte[64 * 1024];
            long left = p.markerPos + 4;
            in.seek(0);
            while (left > 0) {
                int n = in.read(buf, 0, (int) Math.min(buf.length, left));
                if (n < 0) throw new IOException("Beklenmedik dosya sonu");
                out.write(buf, 0, n);
                left -= n;
            }
            out.write(meta);
            in.seek(p.audioStart);
            int n;
            while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
        } catch (IOException e) {
            tmp.delete();
            throw e;
        }
        if (!f.delete() || !tmp.renameTo(f)) {
            throw new IOException("Dosya değiştirilemedi (geçici dosya: " + tmp.getName() + ")");
        }
        if (keepDate) f.setLastModified(mtime);
    }
}
