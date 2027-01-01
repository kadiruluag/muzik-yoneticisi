package com.muzikyoneticisi;

/** LAME (libmp3lame) için JNI sarmalayıcı: 16 bit PCM → MP3. */
public final class Mp3Enc {
    private static boolean loaded, failed;

    public static synchronized boolean available() {
        if (loaded) return true;
        if (failed) return false;
        try {
            System.loadLibrary("lamejni");
            loaded = true;
        } catch (Throwable t) {
            failed = true;
        }
        return loaded;
    }

    static native long nInit(int rate, int channels, int kbps, int quality);
    static native int nEncode(long h, short[] pcm, int frames, byte[] out);
    static native int nFlush(long h, byte[] out);
    static native void nClose(long h);

    private long h;
    private final int ch;
    private byte[] buf = new byte[1 << 16];

    public Mp3Enc(int rate, int channels, int kbps) throws Exception {
        if (!available()) throw new Exception("MP3 kodlayıcı yüklenemedi");
        ch = Math.min(2, Math.max(1, channels));
        h = nInit(rate, ch, kbps, 2);
        if (h == 0) throw new Exception("MP3 kodlayıcı başlatılamadı");
    }

    /** pcm: araya girmiş 16 bit örnekler, frames: kanal başına örnek sayısı. Çıktıyı doğrudan yazar. */
    public void encode(short[] pcm, int frames, java.io.OutputStream os) throws Exception {
        int need = (int) (1.25 * frames + 7200);
        if (buf.length < need) buf = new byte[need];
        int n = nEncode(h, pcm, frames, buf);
        if (n < 0) throw new Exception("MP3 kodlama hatası (" + n + ")");
        if (n > 0) os.write(buf, 0, n);
    }

    public void finish(java.io.OutputStream os) throws Exception {
        int n = nFlush(h, buf);
        if (n > 0) os.write(buf, 0, n);
        close();
    }

    public void close() {
        if (h != 0) { nClose(h); h = 0; }
    }

    public int channels() { return ch; }
}
