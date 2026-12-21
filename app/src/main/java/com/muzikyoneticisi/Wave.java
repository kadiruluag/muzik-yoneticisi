package com.muzikyoneticisi;

import android.media.MediaCodec;
import android.media.MediaExtractor;
import android.media.MediaFormat;
import android.os.Handler;
import android.os.Looper;
import java.io.File;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Dosyayı çözerek SoundCloud tarzı dalga formunu ve BPM değerini üretir (önbellekli). */
public final class Wave {
    public static final int BARS = 200;

    public static final class Result {
        public float[] peaks;
        public int bpm;
    }

    public interface Callback { void done(Result r); }

    private static final ExecutorService EX = Executors.newSingleThreadExecutor();
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final Map<String, Result> CACHE = new HashMap<>();

    private Wave() {}

    public static Result cached(File f) {
        synchronized (CACHE) { return CACHE.get(key(f)); }
    }

    private static String key(File f) { return f.getAbsolutePath() + "|" + f.lastModified() + "|" + f.length(); }

    public static void analyze(File f, Callback cb) {
        final String k = key(f);
        Result c = cached(f);
        if (c != null) { cb.done(c); return; }
        EX.execute(() -> {
            Result r = null;
            try { r = decode(f); } catch (Throwable ignored) { }
            if (r != null) synchronized (CACHE) { if (CACHE.size() > 40) CACHE.clear(); CACHE.put(k, r); }
            final Result fr = r;
            MAIN.post(() -> cb.done(fr));
        });
    }

    private static Result decode(File f) throws Exception {
        MediaExtractor ex = new MediaExtractor();
        MediaCodec codec = null;
        try {
            ex.setDataSource(f.getAbsolutePath());
            int tr = -1;
            MediaFormat fmt = null;
            for (int i = 0; i < ex.getTrackCount(); i++) {
                MediaFormat mf = ex.getTrackFormat(i);
                String m = mf.getString(MediaFormat.KEY_MIME);
                if (m != null && m.startsWith("audio/")) { tr = i; fmt = mf; break; }
            }
            if (tr < 0) return null;
            ex.selectTrack(tr);
            codec = MediaCodec.createDecoderByType(fmt.getString(MediaFormat.KEY_MIME));
            codec.configure(fmt, null, null, 0);
            codec.start();
            int rate = fmt.containsKey(MediaFormat.KEY_SAMPLE_RATE) ? fmt.getInteger(MediaFormat.KEY_SAMPLE_RATE) : 44100;
            int ch = fmt.containsKey(MediaFormat.KEY_CHANNEL_COUNT) ? fmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT) : 2;

            float[] env = new float[8192];
            int n = 0;
            int hop = Math.max(1, rate / 100);
            double acc = 0; int cnt = 0; int chPos = 0; double mono = 0;
            int maxFrames = 100 * 60 * 25;   // en çok 25 dk
            MediaCodec.BufferInfo bi = new MediaCodec.BufferInfo();
            boolean inDone = false, outDone = false;
            while (!outDone && n < maxFrames) {
                if (!inDone) {
                    int ii = codec.dequeueInputBuffer(10000);
                    if (ii >= 0) {
                        ByteBuffer ib = codec.getInputBuffer(ii);
                        int sz = ex.readSampleData(ib, 0);
                        if (sz < 0) { codec.queueInputBuffer(ii, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM); inDone = true; }
                        else { codec.queueInputBuffer(ii, 0, sz, ex.getSampleTime(), 0); ex.advance(); }
                    }
                }
                int oi = codec.dequeueOutputBuffer(bi, 10000);
                if (oi == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    MediaFormat of = codec.getOutputFormat();
                    if (of.containsKey(MediaFormat.KEY_SAMPLE_RATE)) { rate = of.getInteger(MediaFormat.KEY_SAMPLE_RATE); hop = Math.max(1, rate / 100); }
                    if (of.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) ch = of.getInteger(MediaFormat.KEY_CHANNEL_COUNT);
                } else if (oi >= 0) {
                    ByteBuffer ob = codec.getOutputBuffer(oi);
                    if (ob != null && bi.size > 0) {
                        ob.position(bi.offset);
                        ob.limit(bi.offset + bi.size);
                        java.nio.ShortBuffer sb = ob.order(ByteOrder.LITTLE_ENDIAN).asShortBuffer();
                        while (sb.hasRemaining()) {
                            mono += sb.get() / 32768.0;
                            if (++chPos >= ch) {
                                chPos = 0;
                                double m = mono / ch; mono = 0;
                                acc += m * m;
                                if (++cnt >= hop) {
                                    if (n == env.length) env = java.util.Arrays.copyOf(env, n * 2);
                                    env[n++] = (float) Math.sqrt(acc / cnt);
                                    acc = 0; cnt = 0;
                                }
                            }
                        }
                    }
                    codec.releaseOutputBuffer(oi, false);
                    if ((bi.flags & MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) outDone = true;
                }
            }
            if (n < 200) return null;
            Result r = new Result();
            r.peaks = peaks(env, n);
            r.bpm = bpm(env, n);
            return r;
        } finally {
            try { if (codec != null) { codec.stop(); codec.release(); } } catch (Exception ignored) { }
            ex.release();
        }
    }

    private static float[] peaks(float[] env, int n) {
        float[] p = new float[BARS];
        float mx = 1e-6f;
        for (int i = 0; i < BARS; i++) {
            int a = (int) ((long) i * n / BARS), b = Math.max(a + 1, (int) ((long) (i + 1) * n / BARS));
            double s = 0;
            for (int j = a; j < b; j++) s += env[j];
            p[i] = (float) (s / (b - a));
            mx = Math.max(mx, p[i]);
        }
        for (int i = 0; i < BARS; i++) p[i] = (float) Math.pow(p[i] / mx, 0.8);
        return p;
    }

    /** Vuruş zarfının otokorelasyonuyla 70–180 aralığında BPM bulur. */
    private static int bpm(float[] env, int n) {
        int from = 0, to = n;
        if (n > 100 * 150) { from = n / 2 - 100 * 75; to = from + 100 * 150; }   // ortadan 150 sn
        int m = to - from;
        float[] d = new float[m];
        float prev = env[from];
        double mean = 0;
        for (int i = 1; i < m; i++) {
            float v = env[from + i];
            d[i] = Math.max(0f, v - prev);
            prev = v;
            mean += d[i];
        }
        mean /= m;
        for (int i = 0; i < m; i++) d[i] = (float) Math.max(0, d[i] - mean);
        double best = -1; double bestB = 0;
        for (double b = 70; b <= 180; b += 0.25) {
            double lag = 6000.0 / b;
            double s = ac(d, m, lag) + 0.5 * ac(d, m, lag * 2) + 0.25 * ac(d, m, lag * 4);
            if (s > best) { best = s; bestB = b; }
        }
        return best <= 0 ? 0 : (int) Math.round(bestB);
    }

    private static double ac(float[] d, int m, double lag) {
        int il = (int) lag;
        double fr = lag - il;
        double s = 0;
        for (int i = 0; i + il + 1 < m; i++) s += d[i] * (d[i + il] * (1 - fr) + d[i + il + 1] * fr);
        return s / Math.max(1, m - il);
    }
}
