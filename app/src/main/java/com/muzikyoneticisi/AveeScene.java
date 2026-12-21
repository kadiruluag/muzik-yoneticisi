package com.muzikyoneticisi;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.Movie;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.RadialGradient;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import java.io.File;
import java.io.FileInputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * Avee Player şablonu (.viz) çizici. scene.json içindeki bileşenleri (compositions) küçük bitmap'lere çizer:
 * Image (PNG/JPG/GIF), Bars, MirrorEffect, BlurEffect, MotionBlurEffect, RgbSplitEffect, Particles.
 * Text öğeleri çizilmez. Avee'nin kendi motoruyla birebir aynı görüntü beklenmemeli (yaklaşık uyarlama).
 */
public final class AveeScene {
    /** Her kare için dışarıdan verilen ses/zaman bilgisi. */
    public static final class Frame {
        public float t;          // saniye
        public float beat;       // 0..1 (bas vuruşu zarfı)
        public float[] spec = new float[128]; // 0..1, 128 örnek
    }

    static final class Src { Bitmap bmp; Bitmap[] frames; int dur = 1000; int w, h; }

    static final class Meas {
        String what = "Nothing"; float a, b;
        boolean on() { return !what.equals("Nothing"); }
    }

    static final class El {
        String type = "";
        boolean visible = true;
        String blend = "PreMulAlpha";
        float px = .5f, py = .5f, ax = .5f, ay = .5f, sx = 1f, sy = 1f, rot = 0f;
        boolean uniform;
        Meas mPos = new Meas(), mScale = new Meas(), mRot = new Meas(), mAnim = new Meas(), mColor = new Meas();
        String img = "";
        int color = -1, colorTo = -1;
        float sat = 1f, opacity = 1f;
        boolean keepAspect, circle;
        int target = -1;
        String mirror = "Horizontal"; boolean flip;
        float blurRadius = 2, blurMul = 1, splitMul = 6, splitA = .025f;
        int[] splitCol = {0xFFFF0000, 0xFF00FF00, 0xFF0000FF};
        boolean under;
        // Bars
        String shape = "Circle"; float radius = 1f, gap, heightScale = 1, minH = .005f, maxH = 1;
        String seg1 = "Line", seg2 = "None"; int c1a = -1, c1b = -1, c2a = -1, c2b = -1; float mult1 = 1, mult2 = 1;
        // Particles
        int count = 100; float pScale = 1, speed = 100, speedRnd = 50, life = 6, gx, gy;
        int pFrom = -1, pTo = 0;
        // durum
        float phase;
        Paint pc; int pcKey;
        Bitmap acc, acc2, tmpA, tmpB;
        float[][] part; // x,y,vx,vy,age,life,size,rand
    }

    boolean gpuMode;
    final List<List<El>> comps = new ArrayList<>();
    private final Map<String, Src> res = new HashMap<>();
    private final File dir;
    public final int W, H;
    final Bitmap[] buf;
    final int[] done;
    final boolean[] busy;
    int frameId = 1;
    float lastT = -1f;
    float dt = 0.04f;
    Frame fr;
    final Random rnd = new Random(7);
    Bitmap soft;

    private static final PorterDuffXfermode ADD = new PorterDuffXfermode(PorterDuff.Mode.ADD);
    private static final PorterDuffXfermode SCREEN = new PorterDuffXfermode(PorterDuff.Mode.SCREEN);
    private static final PorterDuffXfermode OVER = new PorterDuffXfermode(PorterDuff.Mode.SRC_OVER);

    public AveeScene(File dir, int w, int h) throws Exception { this(dir, w, h, false); }

    public AveeScene(File dir, int w, int h, boolean gpu) throws Exception {
        this.dir = dir;
        this.W = w; this.H = h;
        JSONObject root = new JSONObject(readText(new File(dir, "scene.json")));
        JSONArray cs = root.getJSONArray("compositions");
        for (int i = 0; i < cs.length(); i++) {
            List<El> list = new ArrayList<>();
            JSONArray els = cs.getJSONObject(i).getJSONArray("elements");
            for (int j = 0; j < els.length(); j++) {
                try { El e = parse(els.getJSONObject(j)); if (e != null) list.add(e); } catch (Exception ignored) { }
            }
            comps.add(list);
        }
        if (comps.isEmpty()) throw new Exception("boş şablon");
        buf = new Bitmap[gpu ? 0 : comps.size() + 2];
        done = new int[comps.size()];
        busy = new boolean[comps.size()];
        for (int i = 0; i < buf.length; i++) buf[i] = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        this.gpuMode = gpu;
        soft = makeSoft();
    }

    // ------------------------------------------------------------------ ayrıştırma

    private static String readText(File f) throws Exception {
        try (FileInputStream in = new FileInputStream(f)) {
            java.io.ByteArrayOutputStream o = new java.io.ByteArrayOutputStream();
            byte[] b = new byte[8192]; int n;
            while ((n = in.read(b)) > 0) o.write(b, 0, n);
            return o.toString("UTF-8");
        }
    }

    private static Object v(JSONObject e, String k) {
        Object o = e.opt(k);
        if (o instanceof JSONObject) return ((JSONObject) o).opt("v");
        return o;
    }
    private static String str(JSONObject e, String k, String d) { Object o = v(e, k); return o == null ? d : String.valueOf(o); }
    private static float num(JSONObject e, String k, float d) {
        Object o = v(e, k);
        if (o instanceof Number) return ((Number) o).floatValue();
        if (o instanceof String) { float[] f = floats((String) o); if (f.length > 0) return f[f.length > 2 ? 1 : 0]; }
        return d;
    }
    private static int intv(JSONObject e, String k, int d) {
        Object o = v(e, k);
        if (o instanceof Number) return ((Number) o).intValue();
        return d;
    }
    private static float[] floats(String s) {
        List<Float> l = new ArrayList<>();
        for (String p : s.trim().split("\\s+")) { try { l.add(Float.parseFloat(p)); } catch (Exception ignored) { } }
        float[] r = new float[l.size()];
        for (int i = 0; i < r.length; i++) r[i] = l.get(i);
        return r;
    }
    private static float[] pair(JSONObject e, String k, float a, float b) {
        Object o = v(e, k);
        if (o instanceof String) { float[] f = floats((String) o); if (f.length >= 2) return new float[]{f[0], f[1]}; }
        return new float[]{a, b};
    }
    /** "Constant 0.0 1.0" gibi değerlerden ilk sayı. */
    private static float constFirst(JSONObject e, String k, float d) {
        Object o = v(e, k);
        if (o instanceof Number) return ((Number) o).floatValue();
        if (o instanceof String) {
            String[] p = ((String) o).trim().split("\\s+");
            for (int i = 0; i < p.length; i++) { try { return Float.parseFloat(p[i]); } catch (Exception ignored) { } }
        }
        return d;
    }
    private static int rgba(JSONObject e, String k, int d) {
        Object o = v(e, k);
        if (o instanceof Number) return ((Number) o).intValue();
        if (o instanceof String) {
            float[] f = floats((String) o);
            if (f.length >= 4) return Color.argb(cl(f[3]), cl(f[0]), cl(f[1]), cl(f[2]));
        }
        return d;
    }
    private static int cl(float x) { return Math.max(0, Math.min(255, Math.round(x * 255f))); }

    private static Meas meas(JSONObject e, String k) {
        Meas m = new Meas();
        JSONObject o = e.optJSONObject(k);
        if (o == null) return m;
        JSONObject w = o.optJSONObject("measureWhat");
        if (w != null) m.what = w.optString("v", "Nothing");
        JSONObject a = o.optJSONObject("A"), b = o.optJSONObject("B");
        if (a != null) m.a = (float) a.optDouble("v", 0);
        if (b != null) m.b = (float) b.optDouble("v", 0);
        return m;
    }

    static int compIndex(String s) {
        if (s != null && s.startsWith("composition:")) { try { return Integer.parseInt(s.substring(12)); } catch (Exception ignored) { } }
        return -1;
    }

    private El parse(JSONObject j) {
        El e = new El();
        e.type = j.optString("objType", "");
        if (e.type.equals("AudioProvider") || e.type.equals("Text") || e.type.isEmpty()) return null;
        e.visible = intv(j, "visible", 1) != 0;
        e.blend = str(j, "blendMode", "PreMulAlpha");
        float[] p = pair(j, "position", .5f, .5f); e.px = p[0]; e.py = p[1];
        float[] al = pair(j, "alignmentPosition", .5f, .5f); e.ax = al[0]; e.ay = al[1];
        float[] sc = pair(j, "scale", 1f, 1f); e.sx = sc[0]; e.sy = sc[1];
        e.uniform = intv(j, "scaleIsUniform", 0) != 0;
        e.rot = num(j, "rotation", 0f);
        e.mPos = meas(j, "MeasurePos"); e.mScale = meas(j, "measureScale"); e.mRot = meas(j, "measureRot");
        e.mAnim = meas(j, "measureAnimationSpeed"); e.mColor = meas(j, "MeasureColorBlend");
        e.img = str(j, "customImage", "");
        e.keepAspect = intv(j, "keepAspectRatio", 0) != 0;
        e.circle = str(j, "Shape", "None").equals("Circle");
        e.color = rgba(j, "Color", rgba(j, "color", -1));
        e.colorTo = rgba(j, "ColorTo", e.color);
        e.sat = constFirst(j, "saturation", 1f);
        e.opacity = num(j, "opacityStrength", 1f);
        e.under = intv(j, "showUnblurredContentUnder", 0) != 0;
        switch (e.type) {
            case "MirrorEffect": e.target = compIndex(str(j, "TargetImage", "")); e.mirror = str(j, "mirrorMode", "Horizontal"); e.flip = intv(j, "flipMirror", 0) != 0; break;
            case "MotionBlurEffect": e.target = compIndex(str(j, "TargetImage", "")); break;
            case "BlurEffect": e.target = intv(j, "sourceCompositionIndex", -1); e.blurRadius = num(j, "blurRadius", 2); e.blurMul = num(j, "blurMultiplier", 1);
                e.color = rgba(j, "1layerColor", -1); break;
            case "RgbSplitEffect": {
                e.target = compIndex(str(j, "targetImage", ""));
                e.splitMul = constFirst(j, "splitMultiplier", 6f);
                Object sa = v(j, "splitAmount");
                if (sa instanceof String) { float[] f = floats(((String) sa).replaceAll("[A-Za-z]+", " ")); if (f.length > 0) e.splitA = f[0]; }
                e.splitCol = new int[]{rgba(j, "splitColor0", 0xFFFF0000), rgba(j, "splitColor1", 0xFF00FF00), rgba(j, "splitColor2", 0xFF0000FF)};
                break; }
            case "Bars": {
                JSONObject sp = j.optJSONObject("ShapePath");
                if (sp != null) {
                    e.shape = sp.optString("v", "Circle");
                    JSONObject r = sp.optJSONObject("radius"); if (r != null) e.radius = (float) r.optDouble("v", 1);
                    JSONObject g = sp.optJSONObject("gap"); if (g != null) e.gap = (float) g.optDouble("v", 0);
                }
                e.heightScale = num(j, "heightScale", 1f); e.minH = num(j, "minHeightScale", .005f); e.maxH = num(j, "maxHeightScale", 1f);
                JSONObject s1 = j.optJSONObject("Segment1"), s2 = j.optJSONObject("Segment2");
                if (s1 != null) { e.seg1 = s1.optString("v", "None"); e.c1a = subInt(s1, "colorFrom", -1); e.c1b = subInt(s1, "colorTo", -1); e.mult1 = (float) subD(s1, "barHeightMultiplier", 1); }
                if (s2 != null) { e.seg2 = s2.optString("v", "None"); e.c2a = subInt(s2, "colorFrom", -1); e.c2b = subInt(s2, "colorTo", -1); e.mult2 = (float) subD(s2, "barHeightMultiplier", 1); }
                break; }
            case "Particles":
                e.count = Math.min(120, intv(j, "CountLimit", 100));
                e.pScale = num(j, "particleScale", 1f); e.speed = num(j, "Speed", 100f); e.speedRnd = num(j, "speedRandom", 50f);
                e.life = Math.max(1f, num(j, "lifetime", 6f));
                float[] g2 = pair(j, "gravity", 0f, 0f); e.gx = g2[0]; e.gy = g2[1];
                e.pFrom = rgba(j, "ColorFrom", -1); e.pTo = rgba(j, "ColorTo", 0);
                break;
            default: break;
        }
        return e;
    }

    private static int subInt(JSONObject o, String k, int d) { JSONObject x = o.optJSONObject(k); return x == null ? d : x.optInt("v", d); }
    private static double subD(JSONObject o, String k, double d) { JSONObject x = o.optJSONObject(k); return x == null ? d : x.optDouble("v", d); }

    // ------------------------------------------------------------------ kaynaklar

    private Bitmap makeSoft() {
        int n = 64;
        Bitmap b = Bitmap.createBitmap(n, n, Bitmap.Config.ARGB_8888);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setShader(new RadialGradient(n / 2f, n / 2f, n / 2f, new int[]{0xFFFFFFFF, 0x66FFFFFF, 0x00FFFFFF}, new float[]{0f, .45f, 1f}, Shader.TileMode.CLAMP));
        new Canvas(b).drawCircle(n / 2f, n / 2f, n / 2f, p);
        return b;
    }

    private File findFile(String name) {
        File f = new File(dir, name);
        if (f.exists()) return f;
        File[] all = dir.listFiles();
        if (all != null) for (File x : all) if (x.getName().startsWith(name) && !x.getName().endsWith(".json")) return x;
        return null;
    }

    Src src(String ref) {
        if (ref == null || ref.isEmpty()) return null;
        if (res.containsKey(ref)) return res.get(ref);
        Src s = null;
        try {
            if (ref.startsWith("local:")) {
                File f = findFile(ref.substring(6));
                if (f != null) s = load(f);
            } else if (ref.startsWith("internalres:")) {
                String n = ref.substring(12);
                if (n.startsWith("particle")) { s = new Src(); s.bmp = soft; s.w = soft.getWidth(); s.h = soft.getHeight(); }
            }
        } catch (Throwable ignored) { }
        res.put(ref, s);
        return s;
    }

    private Src load(File f) throws Exception {
        byte[] head = new byte[4];
        try (FileInputStream in = new FileInputStream(f)) { if (in.read(head) < 4) return null; }
        Src s = new Src();
        if (head[0] == 'G' && head[1] == 'I' && head[2] == 'F') {
            Movie m = Movie.decodeFile(f.getAbsolutePath());
            if (m != null && m.width() > 0 && m.duration() > 0) {
                s.w = m.width(); s.h = m.height(); s.dur = m.duration();
                float ds = Math.min(1f, 480f / s.w);
                int fw = Math.max(1, Math.round(s.w * ds)), fh = Math.max(1, Math.round(s.h * ds));
                int n = Math.max(6, Math.min(28, s.dur / 50));
                s.frames = new Bitmap[n];
                for (int i = 0; i < n; i++) {
                    Bitmap fb = Bitmap.createBitmap(fw, fh, Bitmap.Config.ARGB_8888);
                    m.setTime((int) ((long) i * s.dur / n));
                    Canvas tc = new Canvas(fb);
                    tc.scale(ds, ds);
                    m.draw(tc, 0, 0);
                    s.frames[i] = fb;
                }
                return s;
            }
        }
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inJustDecodeBounds = true;
        BitmapFactory.decodeFile(f.getAbsolutePath(), o);
        int ss = 1;
        while (Math.max(o.outWidth, o.outHeight) / ss > 1100) ss *= 2;
        o = new BitmapFactory.Options();
        o.inSampleSize = ss;
        Bitmap b = BitmapFactory.decodeFile(f.getAbsolutePath(), o);
        if (b == null) return null;
        s.bmp = b; s.w = b.getWidth(); s.h = b.getHeight();
        return s;
    }

    // ------------------------------------------------------------------ çizim

    /** Bir kare çizer ve kök bileşenin bitmap'ini döndürür (tek iş parçacığından çağrılmalı). */
    public synchronized Bitmap render(Frame f) {
        fr = f;
        dt = lastT < 0 ? 0.04f : Math.max(0f, Math.min(0.2f, f.t - lastT));
        lastT = f.t;
        frameId++;
        return comp(0);
    }

    /** GPU çizici için: yeni kare başlatır. */
    void begin(Frame f) {
        fr = f;
        dt = lastT < 0 ? 0.04f : Math.max(0f, Math.min(0.2f, f.t - lastT));
        lastT = f.t;
        frameId++;
    }

    /** Öğenin o anki konumu / ölçeği / dönüşü: {cx, cy, sx, sy, rot}. */
    float[] xform(El e) {
        float[] sh = shake(e);
        float rot = e.rot;
        float sx = e.sx, sy = e.sy;
        if (e.mRot.on()) {
            if (e.mRot.what.equals("Beat")) rot += e.mRot.a * fr.beat * 30f;
            else if (e.mRot.what.equals("TotalTimeAndBeat")) rot += (fr.t + fr.beat * 0.5f) * e.mRot.a * 360f;
            else if (e.mRot.what.contains("Shake")) rot += shakeAmt(e.mRot) * 25f;
            else rot += mv(e.mRot) * e.mRot.a * 360f;
        }
        if (e.mScale.on() && e.mScale.what.contains("Shake")) { float z = 1f + shakeAmt(e.mScale) * 0.5f; sx *= z; sy *= z; }
        else if (e.mScale.on() && e.mScale.what.equals("Beat")) { sx *= 1f + e.mScale.a * fr.beat * 3f; sy *= 1f + e.mScale.b * fr.beat * 3f; }
        return new float[]{(e.px + sh[0]) * W, (e.py + sh[1]) * H, sx, sy, rot};
    }

    /** Renk çarpanı ve saydamlık: {r, g, b, a, doygunluk}. */
    float[] tint(El e, int color, float alphaMul) {
        int col = color;
        if (e.mColor.on()) {
            float t = Math.max(0f, Math.min(1f, mv(e.mColor) * Math.max(0.2f, e.mColor.a)));
            col = lerpC(e.color, e.colorTo, t);
        }
        return new float[]{Color.red(col) / 255f, Color.green(col) / 255f, Color.blue(col) / 255f,
                Color.alpha(col) / 255f * e.opacity * alphaMul, e.sat};
    }

    private Bitmap comp(int i) {
        if (i < 0 || i >= comps.size()) return null;
        if (done[i] == frameId) return buf[i];
        if (busy[i]) return null;
        busy[i] = true;
        Bitmap b = buf[i];
        b.eraseColor(0);
        Canvas c = new Canvas(b);
        for (El e : comps.get(i)) {
            if (!e.visible) continue;
            try { draw(c, e); } catch (Throwable ignored) { }
        }
        busy[i] = false;
        done[i] = frameId;
        return b;
    }

    float mv(Meas m) {
        switch (m.what) {
            case "Beat": return fr.beat;
            case "TotalTime": return fr.t;
            case "TotalTimeBackward": return -fr.t;
            default: return 0f;
        }
    }

    float noise(float x, float seed) {
        return (float) (Math.sin(x * 1.7 + seed) * 0.6 + Math.sin(x * 3.1 + seed * 2.3) * 0.4);
    }

    float shakeAmt(Meas m) {
        float k = m.what.startsWith("Constant") ? 1f : fr.beat;
        float amt = m.a * (m.what.contains("Less") ? 0.5f : 1f);
        if (m.what.contains("Random")) return (rnd.nextFloat() - .5f) * 2f * amt * k;
        return noise(fr.t * Math.max(0.2f, m.b) * 9f, 3f) * amt * k;
    }

    float[] shake(El e) {
        Meas m = e.mPos;
        if (!m.on()) return new float[]{0f, 0f};
        float amt = m.a, k = fr.beat;
        if (m.what.contains("Less")) amt *= 0.5f;
        if (m.what.equals("BeatRandomShake")) return new float[]{(rnd.nextFloat() - .5f) * 2f * amt * 0.1f * k, (rnd.nextFloat() - .5f) * 2f * amt * 0.1f * k};
        if (m.what.startsWith("Constant")) k = 1f;
        float sp = Math.max(0.2f, m.b) * 9f;
        return new float[]{noise(fr.t * sp, 1f) * amt * 0.05f * k, noise(fr.t * sp, 5f) * amt * 0.05f * k};
    }

    private Paint paint(El e, int color, float alphaMul) {
        int col = color;
        if (e.mColor.on()) {
            float t = Math.max(0f, Math.min(1f, mv(e.mColor) * Math.max(0.2f, e.mColor.a)));
            col = lerpC(e.color, e.colorTo, t);
        }
        float r = Color.red(col) / 255f, g = Color.green(col) / 255f, b = Color.blue(col) / 255f, a = Color.alpha(col) / 255f * e.opacity * alphaMul;
        int key = col * 31 + Math.round(e.sat * 100) * 7 + Math.round(e.opacity * alphaMul * 100) + e.blend.hashCode();
        if (e.pc != null && e.pcKey == key) return e.pc;
        Paint p = new Paint(Paint.FILTER_BITMAP_FLAG);
        if (Math.abs(e.sat - 1f) < 0.01f) {
            // doyma değişmiyorsa ucuz yol: renk çarpanı (varsa) + paint alfası
            boolean white = r > 0.99f && g > 0.99f && b > 0.99f;
            if (!white) p.setColorFilter(new android.graphics.LightingColorFilter(Color.rgb(Math.round(r * 255), Math.round(g * 255), Math.round(b * 255)), 0));
            p.setAlpha(Math.max(0, Math.min(255, Math.round(a * 255))));
        } else {
            ColorMatrix cm = new ColorMatrix();
            cm.setSaturation(e.sat);
            cm.postConcat(new ColorMatrix(new float[]{r, 0, 0, 0, 0, 0, g, 0, 0, 0, 0, 0, b, 0, 0, 0, 0, 0, a, 0}));
            p.setColorFilter(new ColorMatrixColorFilter(cm));
        }
        p.setXfermode(xfer(e.blend));
        e.pc = p; e.pcKey = key;
        return p;
    }

    private static PorterDuffXfermode xfer(String b) {
        switch (b) {
            case "Add": case "AddAlpha": return ADD;
            case "Screen": return SCREEN;
            default: return OVER;
        }
    }

    static int lerpC(int a, int b, float t) {
        return Color.argb((int) (Color.alpha(a) + (Color.alpha(b) - Color.alpha(a)) * t), (int) (Color.red(a) + (Color.red(b) - Color.red(a)) * t),
                (int) (Color.green(a) + (Color.green(b) - Color.green(a)) * t), (int) (Color.blue(a) + (Color.blue(b) - Color.blue(a)) * t));
    }

    private void draw(Canvas c, El e) {
        float[] sh = shake(e);
        float rot = e.rot;
        float sx = e.sx, sy = e.sy;
        if (e.mRot.on()) {
            if (e.mRot.what.equals("Beat")) rot += e.mRot.a * fr.beat * 30f;
            else if (e.mRot.what.equals("TotalTimeAndBeat")) rot += (fr.t + fr.beat * 0.5f) * e.mRot.a * 360f;
            else if (e.mRot.what.contains("Shake")) rot += shakeAmt(e.mRot) * 25f;
            else rot += mv(e.mRot) * e.mRot.a * 360f;
        }
        if (e.mScale.on() && e.mScale.what.contains("Shake")) { float z = 1f + shakeAmt(e.mScale) * 0.5f; sx *= z; sy *= z; }
        else if (e.mScale.on() && e.mScale.what.equals("Beat")) { sx *= 1f + e.mScale.a * fr.beat * 3f; sy *= 1f + e.mScale.b * fr.beat * 3f; }
        float cx = (e.px + sh[0]) * W, cy = (e.py + sh[1]) * H;
        switch (e.type) {
            case "Image": drawImage(c, e, cx, cy, sx, sy, rot); break;
            case "Bars": drawBars(c, e, cx, cy, sx, rot); break;
            case "MirrorEffect": drawMirror(c, e); break;
            case "BlurEffect": drawBlur(c, e); break;
            case "MotionBlurEffect": drawMotion(c, e, cx - W / 2f, cy - H / 2f); break;
            case "RgbSplitEffect": drawSplit(c, e); break;
            case "Particles": drawParticles(c, e); break;
            default: break;
        }
    }

    private void drawImage(Canvas c, El e, float cx, float cy, float sx, float sy, float rot) {
        Bitmap bmp = null; int w, h;
        if (e.img.startsWith("composition:")) { bmp = comp(compIndex(e.img)); w = W; h = H; }
        else if (e.img.equals("internalres:black") || e.img.equals("internalres:white")) {
            Paint bp = new Paint(); bp.setColor(e.img.endsWith("white") ? Color.WHITE : Color.BLACK); bp.setXfermode(xfer(e.blend)); c.drawRect(0, 0, W, H, bp); return;
        } else {
            Src s = src(e.img);
            if (s == null) return;
            if (s.frames != null) {
                float sp;
                switch (e.mAnim.what) {
                    case "Beat": sp = e.mAnim.a * (0.25f + 5f * fr.beat); break;
                    case "TotalTimeBackward": sp = -Math.max(0.1f, e.mAnim.a); break;
                    case "TotalTimeAndBeat": sp = e.mAnim.a * (1f + 3f * fr.beat); break;
                    case "TotalTime": sp = Math.max(0.1f, e.mAnim.a); break;
                    default: sp = 1f; break;
                }
                e.phase += dt * sp;
                float fq = (e.phase * 1000f / s.dur) % 1f;
                if (fq < 0) fq += 1f;
                bmp = s.frames[Math.min(s.frames.length - 1, (int) (fq * s.frames.length))];
            } else bmp = s.bmp;
            w = s.w; h = s.h;
        }
        if (bmp == null) return;
        float dw, dh;
        float aspect = w / (float) Math.max(1, h);
        if (e.uniform) { dh = sy * H; dw = dh * aspect; }
        else if (e.keepAspect) {
            float fit = Math.min(W / (float) w, H / (float) h);
            dw = w * fit * sx; dh = h * fit * sy;
        } else { dw = W * sx; dh = H * sy; }
        c.save();
        c.translate(cx, cy);
        c.rotate(rot);
        RectF dst = new RectF(-e.ax * dw, -e.ay * dh, (1f - e.ax) * dw, (1f - e.ay) * dh);
        if (e.circle) { Path pa = new Path(); pa.addOval(dst, Path.Direction.CW); c.clipPath(pa); }
        c.drawBitmap(bmp, null, dst, paint(e, e.color, 1f));
        c.restore();
    }

    private void drawBars(Canvas c, El e, float cx, float cy, float sx, float rot) {
        int n = 128;
        float[] d = fr.spec;
        c.save();
        c.translate(cx, cy);
        c.rotate(rot);
        for (int seg = 0; seg < 2; seg++) {
            String kind = seg == 0 ? e.seg1 : e.seg2;
            if (kind == null || kind.equals("None")) continue;
            int ca = seg == 0 ? e.c1a : e.c2a, cb = seg == 0 ? e.c1b : e.c2b;
            float mult = seg == 0 ? e.mult1 : e.mult2;
            boolean ring = !e.shape.equals("HorizontalLine");
            float R = e.radius * sx * H * 0.5f;
            float lineW = e.shape.equals("HorizontalLine") ? W * sx : 0f;
            Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
            p.setXfermode(xfer(e.blend));
            p.setStrokeCap(kind.equals("RoundBars") ? Paint.Cap.ROUND : Paint.Cap.BUTT);
            float bw = ring ? (float) (2 * Math.PI * R / n) * (1f - Math.min(0.9f, e.gap)) * 0.6f : lineW / n * 0.6f;
            bw = Math.max(1.2f, bw);
            Path line = new Path();
            for (int i = 0; i < n; i++) {
                float hgt = Math.max(e.minH, Math.min(e.maxH, d[i] * e.heightScale)) * mult;
                float len = hgt * (ring ? R * 0.5f : H * 0.4f);
                int col = lerpC(ca, cb, i / (float) (n - 1));
                p.setColor(col);
                float x0, y0, x1, y1;
                if (ring) {
                    double ang = (i / (double) n) * Math.PI * 2 - Math.PI / 2;
                    float ca_ = (float) Math.cos(ang), sa_ = (float) Math.sin(ang);
                    x0 = ca_ * R; y0 = sa_ * R; x1 = ca_ * (R + len); y1 = sa_ * (R + len);
                } else {
                    x0 = -lineW / 2f + lineW * (i + .5f) / n; y0 = 0; x1 = x0; y1 = -len;
                }
                if (kind.equals("Line")) {
                    if (i == 0) line.moveTo(x1, y1); else line.lineTo(x1, y1);
                } else {
                    p.setStyle(Paint.Style.STROKE);
                    p.setStrokeWidth(kind.equals("SharpBars") ? bw * 0.7f : bw);
                    c.drawLine(x0, y0, x1, y1, p);
                }
            }
            if (kind.equals("Line")) {
                if (ring) line.close();
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(Math.max(1.5f, W / 300f));
                p.setColor(ca);
                c.drawPath(line, p);
            }
        }
        c.restore();
    }

    private void drawMirror(Canvas c, El e) {
        Bitmap t = comp(e.target);
        if (t == null) return;
        Paint p = paint(e, e.color, 1f);
        c.drawBitmap(t, 0, 0, p);
        boolean horiz = !e.mirror.equals("Vertical");
        c.save();
        if (horiz) {
            // sol yarı sağa ayna
            c.clipRect(W / 2f, 0, W, H);
            c.translate(W, 0); c.scale(-1f, 1f);
            c.drawBitmap(t, new Rect(0, 0, W / 2, H), new Rect(0, 0, W / 2, H), p);
        } else {
            c.clipRect(0, H / 2f, W, H);
            c.translate(0, H); c.scale(1f, -1f);
            c.drawBitmap(t, new Rect(0, 0, W, H / 2), new Rect(0, 0, W, H / 2), p);
        }
        c.restore();
    }

    private void drawBlur(Canvas c, El e) {
        Bitmap t = comp(e.target);
        if (t == null) return;
        float px = Math.max(1f, e.blurRadius * e.blurMul * W / 1920f * 3f);
        int levels = Math.max(1, Math.min(4, (int) Math.round(Math.log(px) / Math.log(2)) + 1));
        Bitmap cur = t;
        int w = W, h = H;
        for (int i = 0; i < levels; i++) {
            w = Math.max(2, w / 2); h = Math.max(2, h / 2);
            Bitmap nb = (i % 2 == 0 ? (e.tmpA != null && e.tmpA.getWidth() == w ? e.tmpA : (e.tmpA = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)))
                    : (e.tmpB != null && e.tmpB.getWidth() == w ? e.tmpB : (e.tmpB = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888))));
            if (nb.getWidth() != w) nb = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
            nb.eraseColor(0);
            new Canvas(nb).drawBitmap(cur, null, new Rect(0, 0, w, h), new Paint(Paint.FILTER_BITMAP_FLAG));
            cur = nb;
        }
        c.drawBitmap(cur, null, new Rect(0, 0, W, H), paint(e, e.color, 1f));
    }

    private void drawMotion(Canvas c, El e, float ox, float oy) {
        Bitmap t = comp(e.target);
        if (t == null) return;
        if (e.acc == null) { e.acc = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888); e.acc2 = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888); }
        e.acc2.eraseColor(0);
        Canvas ac = new Canvas(e.acc2);
        Paint fade = new Paint(Paint.FILTER_BITMAP_FLAG);
        fade.setAlpha(150);
        ac.drawBitmap(e.acc, 0, 0, fade);
        Paint top = new Paint(Paint.FILTER_BITMAP_FLAG);
        top.setXfermode(SCREEN);
        ac.drawBitmap(t, 0, 0, top);
        Bitmap sw = e.acc; e.acc = e.acc2; e.acc2 = sw;
        c.drawBitmap(e.acc, ox, oy, paint(e, e.color, 1f));
    }

    private final android.graphics.ColorFilter[] SPLIT_F = new android.graphics.ColorFilter[3];
    private final int[] SPLIT_C = new int[3];

    private void drawSplit(Canvas c, El e) {
        Bitmap t = comp(e.target);
        if (t == null) return;
        if (e.tmpA == null || e.tmpA.getWidth() != W) e.tmpA = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888);
        e.tmpA.eraseColor(0);
        Canvas tc = new Canvas(e.tmpA);
        if (e.under) tc.drawBitmap(t, 0, 0, null);
        float off = e.splitA * W * (0.04f + fr.beat) * e.splitMul * 0.5f * (0.5f + rnd.nextFloat());
        for (int i = 0; i < 3; i++) {
            Paint p = new Paint(Paint.FILTER_BITMAP_FLAG);
            int col = e.splitCol[i];
            p.setColorFilter(SPLIT_F[i] != null && SPLIT_C[i] == col ? SPLIT_F[i] : (SPLIT_F[i] = new android.graphics.LightingColorFilter(col | 0xFF000000, 0)));
            SPLIT_C[i] = col;
            p.setXfermode(ADD);
            tc.drawBitmap(t, (i - 1) * off, 0, p);
        }
        c.drawBitmap(e.tmpA, 0, 0, paint(e, -1, 1f));
    }

    private void drawParticles(Canvas c, El e) {
        if (e.part == null) {
            e.part = new float[e.count][8];
            for (float[] p : e.part) spawn(e, p, true);
        }
        Paint p = new Paint(Paint.FILTER_BITMAP_FLAG);
        p.setXfermode(xfer(e.blend));
        float k = W / 1920f;
        Rect sr = new Rect(0, 0, soft.getWidth(), soft.getHeight());
        for (float[] q : e.part) {
            q[4] += dt;
            if (q[4] >= q[5]) { spawn(e, q, false); continue; }
            q[0] += (q[2] + e.gx * 0.2f * k * 0 ) * dt; q[1] += q[3] * dt;
            q[0] += e.gx * k * dt * 0.1f * q[7];
            float f = q[4] / q[5];
            float fade = Math.min(1f, Math.min(f / 0.1f, (1f - f) / 0.1f));
            int col = lerpC(e.pFrom, e.pTo, f);
            p.setColorFilter(new ColorMatrixColorFilter(new float[]{Color.red(col) / 255f, 0, 0, 0, 0, 0, Color.green(col) / 255f, 0, 0, 0, 0, 0, Color.blue(col) / 255f, 0, 0, 0, 0, 0, Color.alpha(col) / 255f * fade * (0.5f + fr.beat * 0.5f), 0}));
            float s = q[6] * (1f + fr.beat * 0.4f);
            c.drawBitmap(soft, sr, new RectF(q[0] - s, q[1] - s, q[0] + s, q[1] + s), p);
        }
    }

    void spawn(El e, float[] q, boolean init) {
        float k = W / 1920f;
        q[0] = rnd.nextFloat() * W; q[1] = rnd.nextFloat() * H;
        float ang = rnd.nextFloat() * 6.2832f;
        float sp = e.speed * k * (1f + (rnd.nextFloat() - .5f) * e.speedRnd / 100f);
        q[2] = (float) Math.cos(ang) * sp * 0.3f; q[3] = (float) Math.sin(ang) * sp * 0.3f;
        q[5] = e.life * (0.6f + rnd.nextFloat() * 0.6f);
        q[4] = init ? rnd.nextFloat() * q[5] : 0f;
        q[6] = Math.max(1.5f, e.pScale * (2f + rnd.nextFloat() * 5f) * W / 480f);
        q[7] = 0.5f + rnd.nextFloat();
    }
}
