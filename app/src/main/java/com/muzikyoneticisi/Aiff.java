package com.muzikyoneticisi;

import java.io.File;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.charset.Charset;

/** AIFF / AIFF-C dosyalarını okur: ID3 parçası (etiket + kapak), NAME/AUTH/ANNO yedekleri, süre ve bit hızı. */
public final class Aiff {
    private Aiff() {}

    public static boolean is(File f) {
        String e = Utils.ext(f.getName());
        return e.equals("aif") || e.equals("aiff") || e.equals("aifc");
    }

    public static final class Info {
        public Id3.Tag tag = new Id3.Tag();
        public long durationMs;
        public int bitrateKbps;
    }

    private static int be32(byte[] b, int o) {
        return ((b[o] & 0xFF) << 24) | ((b[o + 1] & 0xFF) << 16) | ((b[o + 2] & 0xFF) << 8) | (b[o + 3] & 0xFF);
    }

    /** 80 bit IEEE genişletilmiş sayıdan örnekleme hızı. */
    private static double ext80(byte[] b, int o) {
        int se = ((b[o] & 0xFF) << 8) | (b[o + 1] & 0xFF);
        int exp = se & 0x7FFF;
        long hi = ((long) be32(b, o + 2)) & 0xFFFFFFFFL;
        long lo = ((long) be32(b, o + 6)) & 0xFFFFFFFFL;
        if (exp == 0 && hi == 0 && lo == 0) return 0;
        double m = hi * 4294967296.0 + lo;
        return m * Math.pow(2, exp - 16383 - 63);
    }

    public static Info read(File f) throws IOException {
        Info in = new Info();
        Charset latin = Charset.forName("ISO-8859-1");
        try (RandomAccessFile r = new RandomAccessFile(f, "r")) {
            long len = r.length();
            byte[] h = new byte[12];
            r.readFully(h);
            if (!(h[0] == 'F' && h[1] == 'O' && h[2] == 'R' && h[3] == 'M')) throw new IOException("AIFF değil");
            long pos = 12;
            String name = "", auth = "", anno = "";
            double rate = 0;
            long frames = 0;
            int bits = 0, ch = 0;
            boolean gotId3 = false;
            while (pos + 8 <= len) {
                r.seek(pos);
                byte[] ch8 = new byte[8];
                r.readFully(ch8);
                String id = new String(ch8, 0, 4, latin);
                long sz = ((long) be32(ch8, 4)) & 0xFFFFFFFFL;
                long body = pos + 8;
                if (id.equals("COMM") && sz >= 18) {
                    byte[] c = new byte[(int) Math.min(sz, 64)];
                    r.readFully(c);
                    ch = ((c[0] & 0xFF) << 8) | (c[1] & 0xFF);
                    frames = ((long) be32(c, 2)) & 0xFFFFFFFFL;
                    bits = ((c[6] & 0xFF) << 8) | (c[7] & 0xFF);
                    rate = ext80(c, 8);
                } else if (id.equalsIgnoreCase("ID3 ") && sz > 10 && sz < 64L * 1024 * 1024) {
                    byte[] d = new byte[(int) sz];
                    r.readFully(d);
                    Id3.Tag t = Id3.fromId3Bytes(d);
                    if (t != null) { in.tag = t; gotId3 = true; }
                } else if ((id.equals("NAME") || id.equals("AUTH") || id.equals("ANNO")) && sz < 4096) {
                    byte[] d = new byte[(int) sz];
                    r.readFully(d);
                    String s = new String(d, latin).trim().replace("\0", "");
                    if (id.equals("NAME")) name = s; else if (id.equals("AUTH")) auth = s; else anno = s;
                }
                pos = body + sz + (sz & 1);
            }
            if (!gotId3) {
                in.tag.title = Id3.fixMojibake(name);
                in.tag.artist = Id3.fixMojibake(auth);
                in.tag.comment = Id3.fixMojibake(anno);
            }
            if (rate > 0 && frames > 0) in.durationMs = (long) (frames * 1000.0 / rate);
            if (rate > 0 && ch > 0 && bits > 0) in.bitrateKbps = (int) (rate * ch * bits / 1000.0);
        }
        return in;
    }

    /** Etiketi "ID3 " parçası olarak yazar: eski ID3 parçalarını atar, yenisini sona ekler, FORM boyutunu düzeltir. */
    public static void write(File f, Id3.Tag t, boolean keepDate) throws IOException {
        long mtime = f.lastModified();
        byte[] id3 = Id3.buildBlock(t);
        File tmp = new File(f.getParentFile(), f.getName() + ".tmp-etiket");
        Charset latin = Charset.forName("ISO-8859-1");
        try (RandomAccessFile r = new RandomAccessFile(f, "r");
             java.io.OutputStream out = new java.io.BufferedOutputStream(new java.io.FileOutputStream(tmp), 1 << 16)) {
            long len = r.length();
            byte[] h = new byte[12];
            r.readFully(h);
            if (!(h[0] == 'F' && h[1] == 'O' && h[2] == 'R' && h[3] == 'M')) throw new IOException("AIFF değil");
            out.write(h);
            long written = 4; // "AIFF" dahil FORM içeriği
            long pos = 12;
            byte[] buf = new byte[1 << 16];
            while (pos + 8 <= len) {
                r.seek(pos);
                byte[] c8 = new byte[8];
                r.readFully(c8);
                String id = new String(c8, 0, 4, latin);
                long sz = ((long) be32(c8, 4)) & 0xFFFFFFFFL;
                long total = 8 + sz + (sz & 1);
                if (pos + 8 + sz > len) total = len - pos;
                if (!id.equalsIgnoreCase("ID3 ")) {
                    out.write(c8);
                    long left = total - 8;
                    while (left > 0) {
                        int n = r.read(buf, 0, (int) Math.min(buf.length, left));
                        if (n < 0) break;
                        out.write(buf, 0, n);
                        left -= n;
                    }
                    written += total;
                }
                pos += total;
            }
            byte[] ch = new byte[8];
            ch[0] = 'I'; ch[1] = 'D'; ch[2] = '3'; ch[3] = ' ';
            ch[4] = (byte) (id3.length >>> 24); ch[5] = (byte) (id3.length >>> 16); ch[6] = (byte) (id3.length >>> 8); ch[7] = (byte) id3.length;
            out.write(ch);
            out.write(id3);
            written += 8 + id3.length;
            if ((id3.length & 1) != 0) { out.write(0); written++; }
            out.flush();
            // FORM boyutunu düzelt
            try (RandomAccessFile w = new RandomAccessFile(tmp, "rw")) {
                w.seek(4);
                w.write(new byte[]{(byte) (written >>> 24), (byte) (written >>> 16), (byte) (written >>> 8), (byte) written});
            }
        } catch (IOException | RuntimeException e) {
            tmp.delete();
            throw e;
        }
        if (!f.delete() || !tmp.renameTo(f)) { tmp.delete(); throw new IOException("Dosya değiştirilemedi"); }
        if (keepDate) f.setLastModified(mtime);
    }
}
