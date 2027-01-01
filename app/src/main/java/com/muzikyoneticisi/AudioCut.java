package com.muzikyoneticisi;

import android.media.MediaCodec;
import android.media.MediaExtractor;
import android.media.MediaFormat;
import android.media.MediaMuxer;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.RandomAccessFile;
import java.nio.ByteBuffer;
import java.util.Locale;

/** Kayıpsız ses kesme: MP3 (kare kare), WAV (bayt) ve M4A/AAC (örnek örnek). Yeniden kodlama yapılmaz, kalite düşmez. */
public final class AudioCut {
    private AudioCut() {}

    public static boolean supports(File f) {
        String n = f.getName().toLowerCase(Locale.ROOT);
        return n.endsWith(".mp3") || n.endsWith(".wav") || n.endsWith(".m4a") || isFlac(f);
    }

    public static boolean isFlac(File f) { return f.getName().toLowerCase(Locale.ROOT).endsWith(".flac"); }

    /** FLAC kesilince çıktı MP3 olur (yeniden kodlanır, 320 kbps). */
    public static int mp3Kbps = 320;

    public static String ext(File f) {
        if (isFlac(f)) return ".mp3";
        String n = f.getName();
        int d = n.lastIndexOf('.');
        return d < 0 ? "" : n.substring(d);
    }

    // ------------------------------------------------------------ MP3
    public static final class Mp3 {
        public long audioStart;
        public long[] off = new long[0];
        public int[] len = new int[0];
        public double[] t = new double[0];     // her karenin başlangıç saniyesi
        public double duration;
        byte[] data;
    }

    private static final int[] BR1 = {0, 32, 40, 48, 56, 64, 80, 96, 112, 128, 160, 192, 224, 256, 320};
    private static final int[] BR2 = {0, 8, 16, 24, 32, 40, 48, 56, 64, 80, 96, 112, 128, 144, 160};
    private static final int[] SR1 = {44100, 48000, 32000};

    public static Mp3 scanMp3(File f) throws Exception {
        if (f.length() > 200L * 1024 * 1024) throw new Exception("Dosya çok büyük");
        byte[] d = new byte[(int) f.length()];
        try (FileInputStream in = new FileInputStream(f)) {
            int r = 0;
            while (r < d.length) { int n = in.read(d, r, d.length - r); if (n < 0) break; r += n; }
        }
        Mp3 m = new Mp3();
        m.data = d;
        int p = 0;
        if (d.length > 10 && d[0] == 'I' && d[1] == 'D' && d[2] == '3') {
            int sz = ((d[6] & 0x7F) << 21) | ((d[7] & 0x7F) << 14) | ((d[8] & 0x7F) << 7) | (d[9] & 0x7F);
            p = 10 + sz + ((d[5] & 0x10) != 0 ? 10 : 0);
        }
        m.audioStart = p;
        java.util.ArrayList<long[]> fr = new java.util.ArrayList<>();
        double time = 0;
        boolean first = true;
        while (p + 4 <= d.length) {
            int b0 = d[p] & 0xFF, b1 = d[p + 1] & 0xFF, b2 = d[p + 2] & 0xFF;
            if (b0 != 0xFF || (b1 & 0xE0) != 0xE0) { p++; continue; }
            int ver = (b1 >> 3) & 3, layer = (b1 >> 1) & 3;
            int bri = b2 >> 4, sri = (b2 >> 2) & 3, pad = (b2 >> 1) & 1;
            if (ver == 1 || layer != 1 || bri == 0 || bri == 15 || sri == 3) { p++; continue; }
            boolean v1 = ver == 3;
            int br = (v1 ? BR1 : BR2)[bri] * 1000;
            int sr = SR1[sri] / (ver == 3 ? 1 : ver == 2 ? 2 : 4);
            int len = (v1 ? 144 : 72) * br / sr + pad;
            if (len < 24 || p + len > d.length + 1) { p++; continue; }
            int samples = v1 ? 1152 : 576;
            boolean header = false;
            if (first) {
                first = false;
                for (int q = p + 4; q < Math.min(p + 60, d.length - 4); q++) {
                    if ((d[q] == 'X' && d[q + 1] == 'i' && d[q + 2] == 'n' && d[q + 3] == 'g') || (d[q] == 'I' && d[q + 1] == 'n' && d[q + 2] == 'f' && d[q + 3] == 'o')
                            || (d[q] == 'V' && d[q + 1] == 'B' && d[q + 2] == 'R' && d[q + 3] == 'I')) { header = true; break; }
                }
            }
            if (!header) {
                fr.add(new long[]{p, Math.min(len, d.length - p), Double.doubleToLongBits(time)});
                time += samples / (double) sr;
            }
            p += len;
        }
        int n = fr.size();
        m.off = new long[n]; m.len = new int[n]; m.t = new double[n];
        for (int i = 0; i < n; i++) { long[] x = fr.get(i); m.off[i] = x[0]; m.len[i] = (int) x[1]; m.t[i] = Double.longBitsToDouble(x[2]); }
        m.duration = time;
        if (n == 0) throw new Exception("MP3 kareleri bulunamadı");
        return m;
    }

    public static void cutMp3(File src, File dst, double start, double end) throws Exception {
        Mp3 m = scanMp3(src);
        int i0 = 0;
        while (i0 < m.t.length && m.t[i0] < start) i0++;
        int i1 = i0;
        while (i1 < m.t.length && m.t[i1] < end) i1++;
        if (i1 <= i0) throw new Exception("Seçim çok kısa");
        try (FileOutputStream out = new FileOutputStream(dst)) {
            if (m.audioStart > 0) out.write(m.data, 0, (int) m.audioStart);   // özgün ID3 etiketi (kapak dahil) korunur
            for (int i = i0; i < i1; i++) out.write(m.data, (int) m.off[i], m.len[i]);
        }
    }

    // ------------------------------------------------------------ WAV
    public static double wavDuration(File f) throws Exception {
        long[] w = wavInfo(f);
        return w[3] / (double) w[2];
    }

    /** {dataOffset, dataLen, byteRate, dataLen, blockAlign, fmtOffset, fmtLen} */
    private static long[] wavInfo(File f) throws Exception {
        try (RandomAccessFile r = new RandomAccessFile(f, "r")) {
            byte[] h = new byte[12];
            r.readFully(h);
            long pos = 12, byteRate = 0, align = 0, dataOff = -1, dataLen = 0, fmtOff = 0, fmtLen = 0;
            while (pos + 8 <= r.length()) {
                r.seek(pos);
                byte[] ch = new byte[8];
                r.readFully(ch);
                long sz = (ch[4] & 0xFFL) | ((ch[5] & 0xFFL) << 8) | ((ch[6] & 0xFFL) << 16) | ((ch[7] & 0xFFL) << 24);
                String id = new String(ch, 0, 4, "US-ASCII");
                if (id.equals("fmt ")) {
                    byte[] fm = new byte[(int) Math.min(sz, 40)];
                    r.readFully(fm);
                    byteRate = (fm[8] & 0xFFL) | ((fm[9] & 0xFFL) << 8) | ((fm[10] & 0xFFL) << 16) | ((fm[11] & 0xFFL) << 24);
                    align = (fm[12] & 0xFF) | ((fm[13] & 0xFF) << 8);
                    fmtOff = pos + 8; fmtLen = sz;
                } else if (id.equals("data")) {
                    dataOff = pos + 8;
                    dataLen = Math.min(sz, r.length() - dataOff);
                    break;
                }
                pos += 8 + sz + (sz & 1);
            }
            if (dataOff < 0 || byteRate <= 0) throw new Exception("WAV okunamadı");
            return new long[]{dataOff, dataLen, byteRate, dataLen, align, fmtOff, fmtLen};
        }
    }

    public static void cutWav(File src, File dst, double start, double end) throws Exception {
        long[] w = wavInfo(src);
        long align = Math.max(1, w[4]);
        long s = (long) (start * w[2]) / align * align, e = Math.min(w[1], (long) (end * w[2]) / align * align);
        if (e <= s) throw new Exception("Seçim çok kısa");
        long len = e - s;
        try (RandomAccessFile in = new RandomAccessFile(src, "r"); FileOutputStream out = new FileOutputStream(dst)) {
            byte[] fmt = new byte[(int) w[6]];
            in.seek(w[5]);
            in.readFully(fmt);
            ByteBuffer h = ByteBuffer.allocate(20 + fmt.length + 8).order(java.nio.ByteOrder.LITTLE_ENDIAN);
            h.put("RIFF".getBytes()).putInt((int) (4 + 8 + fmt.length + 8 + len)).put("WAVE".getBytes());
            h.put("fmt ".getBytes()).putInt(fmt.length).put(fmt);
            h.put("data".getBytes()).putInt((int) len);
            out.write(h.array(), 0, h.position());
            in.seek(w[0] + s);
            byte[] buf = new byte[1 << 16];
            long left = len;
            while (left > 0) {
                int n = in.read(buf, 0, (int) Math.min(buf.length, left));
                if (n < 0) break;
                out.write(buf, 0, n);
                left -= n;
            }
        }
    }

    // ------------------------------------------------------------ M4A / AAC
    public static void cutM4a(File src, File dst, double start, double end) throws Exception {
        MediaExtractor ex = new MediaExtractor();
        MediaMuxer mx = null;
        try {
            ex.setDataSource(src.getAbsolutePath());
            int track = -1;
            MediaFormat fmt = null;
            for (int i = 0; i < ex.getTrackCount(); i++) {
                MediaFormat f = ex.getTrackFormat(i);
                String mime = f.getString(MediaFormat.KEY_MIME);
                if (mime != null && mime.startsWith("audio/")) { track = i; fmt = f; break; }
            }
            if (track < 0) throw new Exception("Ses izi yok");
            ex.selectTrack(track);
            mx = new MediaMuxer(dst.getAbsolutePath(), MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4);
            int mt = mx.addTrack(fmt);
            mx.start();
            long startUs = (long) (start * 1e6), endUs = (long) (end * 1e6);
            ex.seekTo(startUs, MediaExtractor.SEEK_TO_PREVIOUS_SYNC);
            ByteBuffer buf = ByteBuffer.allocate(1 << 20);
            MediaCodec.BufferInfo bi = new MediaCodec.BufferInfo();
            long base = -1;
            int count = 0;
            while (true) {
                buf.clear();
                int n = ex.readSampleData(buf, 0);
                if (n < 0) break;
                long t = ex.getSampleTime();
                if (t < startUs) { ex.advance(); continue; }
                if (t > endUs) break;
                if (base < 0) base = t;
                bi.offset = 0; bi.size = n; bi.presentationTimeUs = t - base; bi.flags = MediaCodec.BUFFER_FLAG_KEY_FRAME;
                mx.writeSampleData(mt, buf, bi);
                count++;
                ex.advance();
            }
            if (count == 0) throw new Exception("Seçim çok kısa");
            mx.stop();
        } finally {
            try { if (mx != null) mx.release(); } catch (Exception ignored) { }
            ex.release();
        }
    }

    /** FLAC'in seçili bölümünü çözer (MediaCodec) ve LAME ile MP3'e kodlar. */
    public static void flacToMp3(File src, File dst, double start, double end) throws Exception {
        MediaExtractor ex = new MediaExtractor();
        MediaCodec codec = null;
        Mp3Enc enc = null;
        FileOutputStream os = null;
        try {
            ex.setDataSource(src.getAbsolutePath());
            int track = -1;
            MediaFormat fmt = null;
            for (int i = 0; i < ex.getTrackCount(); i++) {
                MediaFormat f = ex.getTrackFormat(i);
                String mime = f.getString(MediaFormat.KEY_MIME);
                if (mime != null && mime.startsWith("audio/")) { track = i; fmt = f; break; }
            }
            if (track < 0) throw new Exception("Ses kanalı bulunamadı");
            ex.selectTrack(track);
            ex.seekTo((long) (start * 1_000_000L), MediaExtractor.SEEK_TO_PREVIOUS_SYNC);
            codec = MediaCodec.createDecoderByType(fmt.getString(MediaFormat.KEY_MIME));
            codec.configure(fmt, null, null, 0);
            codec.start();
            os = new FileOutputStream(dst);
            final long startUs = (long) (start * 1_000_000L), endUs = (long) (end * 1_000_000L);
            MediaCodec.BufferInfo bi = new MediaCodec.BufferInfo();
            boolean inDone = false, outDone = false;
            int rate = fmt.getInteger(MediaFormat.KEY_SAMPLE_RATE), ch = fmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT);
            boolean pcmFloat = false;
            long guard = 0;
            while (!outDone) {
                if (!inDone) {
                    int ii = codec.dequeueInputBuffer(10000);
                    if (ii >= 0) {
                        ByteBuffer ib = codec.getInputBuffer(ii);
                        int sz = ex.readSampleData(ib, 0);
                        long ts = ex.getSampleTime();
                        if (sz < 0 || ts > endUs + 200_000L) {
                            codec.queueInputBuffer(ii, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM);
                            inDone = true;
                        } else {
                            codec.queueInputBuffer(ii, 0, sz, ts, 0);
                            ex.advance();
                        }
                    }
                }
                int oi = codec.dequeueOutputBuffer(bi, 10000);
                if (oi == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    MediaFormat of = codec.getOutputFormat();
                    rate = of.getInteger(MediaFormat.KEY_SAMPLE_RATE);
                    ch = of.getInteger(MediaFormat.KEY_CHANNEL_COUNT);
                    pcmFloat = of.containsKey(MediaFormat.KEY_PCM_ENCODING) && of.getInteger(MediaFormat.KEY_PCM_ENCODING) == android.media.AudioFormat.ENCODING_PCM_FLOAT;
                } else if (oi >= 0) {
                    if (bi.size > 0) {
                        if (enc == null) enc = new Mp3Enc(rate, ch, mp3Kbps);
                        ByteBuffer ob = codec.getOutputBuffer(oi);
                        ob.position(bi.offset);
                        ob.limit(bi.offset + bi.size);
                        ob.order(java.nio.ByteOrder.LITTLE_ENDIAN);
                        int bytesPer = pcmFloat ? 4 : 2;
                        int frames = bi.size / (bytesPer * ch);
                        long chunkStartUs = bi.presentationTimeUs;
                        int skip = 0, take = frames;
                        if (chunkStartUs < startUs) skip = (int) Math.min(frames, (startUs - chunkStartUs) * rate / 1_000_000L);
                        long chunkEndUs = chunkStartUs + frames * 1_000_000L / rate;
                        if (chunkEndUs > endUs) take = (int) Math.max(0, Math.min(frames, (endUs - chunkStartUs) * rate / 1_000_000L));
                        int cnt = take - skip;
                        if (cnt > 0) {
                            short[] pcm = new short[cnt * ch];
                            int idx = 0;
                            for (int fr = skip; fr < take; fr++) {
                                for (int c = 0; c < ch; c++) {
                                    if (pcmFloat) {
                                        float v = ob.getFloat(bi.offset + (fr * ch + c) * 4);
                                        pcm[idx++] = (short) Math.max(-32768, Math.min(32767, Math.round(v * 32767f)));
                                    } else {
                                        pcm[idx++] = ob.getShort(bi.offset + (fr * ch + c) * 2);
                                    }
                                }
                            }
                            if (ch > 2) throw new Exception("En çok 2 kanal desteklenir");
                            enc.encode(pcm, cnt, os);
                        }
                        if (chunkEndUs >= endUs) outDone = true;
                    }
                    codec.releaseOutputBuffer(oi, false);
                    if ((bi.flags & MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) outDone = true;
                } else if (oi == MediaCodec.INFO_TRY_AGAIN_LATER && inDone && ++guard > 500) {
                    outDone = true;
                }
            }
            if (enc == null) throw new Exception("Seçim çok kısa");
            enc.finish(os);
            enc = null;
        } finally {
            try { if (enc != null) enc.close(); } catch (Exception ignored) { }
            try { if (codec != null) { codec.stop(); codec.release(); } } catch (Exception ignored) { }
            try { if (os != null) os.close(); } catch (Exception ignored) { }
            ex.release();
        }
    }

    public static void cut(File src, File dst, double start, double end) throws Exception {
        String n = src.getName().toLowerCase(Locale.ROOT);
        if (isFlac(src)) flacToMp3(src, dst, start, end);
        else if (n.endsWith(".mp3")) cutMp3(src, dst, start, end);
        else if (n.endsWith(".wav")) cutWav(src, dst, start, end);
        else cutM4a(src, dst, start, end);
    }
}
