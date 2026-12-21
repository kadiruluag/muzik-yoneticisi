package com.muzikyoneticisi;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.SurfaceTexture;
import android.opengl.EGL14;
import android.opengl.EGLConfig;
import android.opengl.EGLContext;
import android.opengl.EGLDisplay;
import android.opengl.EGLSurface;
import android.opengl.GLES20;
import android.opengl.GLUtils;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.Looper;
import android.view.Choreographer;
import android.view.TextureView;
import android.view.View;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;
import java.util.IdentityHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/**
 * Avee şablonlarını ekran kartıyla (OpenGL ES 2.0) çizen görünüm. Kendi iş parçacığında, ekranın yenileme hızıyla çalışır.
 * Her bileşen bir doku üzerine çizilir; bulanıklık, ayna, hareket bulanıklığı ve RGB ayrımı shader ile yapılır.
 * Herhangi bir GL hatasında TemplateView CPU çizicisine döner.
 */
final class GlTemplateView extends TextureView implements TextureView.SurfaceTextureListener {
    static volatile boolean broken;
    private static final int RW = 1280, RH = 720;
    private static AveeScene cachedScene;
    private static String cachedName = "";

    private final boolean fit;
    private final Runnable onFail;
    private final Handler ui = new Handler(Looper.getMainLooper());
    private final TplAudio audio = new TplAudio();
    private final AveeScene.Frame frame = new AveeScene.Frame();

    private volatile String want = "";
    private volatile HandlerThread th;
    private volatile Handler gh;
    private volatile int vw, vh;
    private volatile boolean alive;

    // yalnızca GL iş parçacığı
    private EGLDisplay dpy = EGL14.EGL_NO_DISPLAY;
    private EGLContext ctx = EGL14.EGL_NO_CONTEXT;
    private EGLSurface surf = EGL14.EGL_NO_SURFACE;
    private GlRenderer gl;
    private AveeScene scene;
    private Choreographer choreo;
    private boolean looping;
    private int errors;

    GlTemplateView(Context c, boolean fit, Runnable onFail) {
        super(c);
        this.fit = fit;
        this.onFail = onFail;
        setOpaque(true);
        setSurfaceTextureListener(this);
    }

    void setTemplate(String name) {
        want = name == null ? "" : name;
        final Handler h = gh;
        if (h != null) h.post(this::loadWanted);
    }

    // ------------------------------------------------------------------ yüzey

    @Override public void onSurfaceTextureAvailable(SurfaceTexture s, int w, int h) {
        vw = w; vh = h; alive = true;
        HandlerThread t = new HandlerThread("tpl-gl");
        t.start();
        th = t;
        final Handler handler = new Handler(t.getLooper());
        gh = handler;
        handler.post(() -> {
            try {
                initEgl(s);
                gl = new GlRenderer();
                choreo = Choreographer.getInstance();
                loadWanted();
            } catch (Throwable e) { fail(); }
        });
    }

    @Override public void onSurfaceTextureSizeChanged(SurfaceTexture s, int w, int h) { vw = w; vh = h; }

    @Override public boolean onSurfaceTextureDestroyed(SurfaceTexture s) {
        alive = false;
        Handler h = gh; HandlerThread t = th;
        gh = null; th = null;
        if (h != null) {
            final CountDownLatch l = new CountDownLatch(1);
            h.post(() -> { try { release(); } catch (Throwable ignored) { } l.countDown(); });
            try { l.await(600, TimeUnit.MILLISECONDS); } catch (InterruptedException ignored) { }
        }
        if (t != null) t.quitSafely();
        return true;
    }

    @Override public void onSurfaceTextureUpdated(SurfaceTexture s) { }

    @Override protected void onVisibilityChanged(View v, int vis) { super.onVisibilityChanged(v, vis); if (vis == VISIBLE) kick(); }
    @Override protected void onWindowVisibilityChanged(int vis) { super.onWindowVisibilityChanged(vis); if (vis == VISIBLE) kick(); }
    @Override protected void onAttachedToWindow() { super.onAttachedToWindow(); kick(); }

    private void fail() {
        broken = true;
        alive = false;
        ui.post(onFail);
    }

    private void initEgl(SurfaceTexture s) {
        dpy = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY);
        int[] ver = new int[2];
        if (!EGL14.eglInitialize(dpy, ver, 0, ver, 1)) throw new RuntimeException("egl");
        int[] ca = {EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT, EGL14.EGL_RED_SIZE, 8, EGL14.EGL_GREEN_SIZE, 8,
                EGL14.EGL_BLUE_SIZE, 8, EGL14.EGL_ALPHA_SIZE, 8, EGL14.EGL_NONE};
        EGLConfig[] cfg = new EGLConfig[1];
        int[] num = new int[1];
        if (!EGL14.eglChooseConfig(dpy, ca, 0, cfg, 0, 1, num, 0) || num[0] < 1) throw new RuntimeException("cfg");
        ctx = EGL14.eglCreateContext(dpy, cfg[0], EGL14.EGL_NO_CONTEXT, new int[]{EGL14.EGL_CONTEXT_CLIENT_VERSION, 2, EGL14.EGL_NONE}, 0);
        if (ctx == EGL14.EGL_NO_CONTEXT) throw new RuntimeException("ctx");
        surf = EGL14.eglCreateWindowSurface(dpy, cfg[0], s, new int[]{EGL14.EGL_NONE}, 0);
        if (surf == EGL14.EGL_NO_SURFACE) throw new RuntimeException("surf");
        if (!EGL14.eglMakeCurrent(dpy, surf, surf, ctx)) throw new RuntimeException("cur");
    }

    private void release() {
        looping = false;
        if (dpy != EGL14.EGL_NO_DISPLAY) {
            EGL14.eglMakeCurrent(dpy, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT);
            if (surf != EGL14.EGL_NO_SURFACE) EGL14.eglDestroySurface(dpy, surf);
            if (ctx != EGL14.EGL_NO_CONTEXT) EGL14.eglDestroyContext(dpy, ctx);
            EGL14.eglTerminate(dpy);
        }
        dpy = EGL14.EGL_NO_DISPLAY; ctx = EGL14.EGL_NO_CONTEXT; surf = EGL14.EGL_NO_SURFACE;
        gl = null; scene = null;
    }

    // ------------------------------------------------------------------ şablon ve döngü

    private void loadWanted() {
        if (gl == null) return;
        final String w = want;
        if (w.isEmpty()) { scene = null; gl.setScene(null); return; }
        AveeScene s = null;
        synchronized (GlTemplateView.class) { if (w.equals(cachedName) && cachedScene != null) s = cachedScene; }
        if (s == null) {
            try { s = new AveeScene(Templates.dir(getContext(), w), RW, RH, true); } catch (Throwable t) { s = null; }
            synchronized (GlTemplateView.class) { if (s != null) { cachedScene = s; cachedName = w; } }
        }
        if (s == null) { ui.post(() -> Utils.toast(getContext(), "Şablon açılamadı")); scene = null; gl.setScene(null); return; }
        scene = s;
        gl.setScene(s);
        looping = false;
        kick();
    }

    private void kick() {
        final Handler h = gh;
        if (h == null) return;
        h.post(() -> {
            if (!alive || looping || choreo == null || scene == null) return;
            looping = true;
            choreo.postFrameCallback(cb);
        });
    }

    private final Choreographer.FrameCallback cb = new Choreographer.FrameCallback() {
        @Override public void doFrame(long ns) {
            looping = false;
            if (!alive || scene == null || gl == null || !isShown()) return;
            try {
                audio.fill(getContext(), frame);
                gl.render(frame, vw, vh, fit);
                if (!EGL14.eglSwapBuffers(dpy, surf)) throw new RuntimeException("swap");
                errors = 0;
            } catch (Throwable t) {
                if (++errors > 5) { fail(); return; }
            }
            looping = true;
            choreo.postFrameCallback(this);
        }
    };

    // ------------------------------------------------------------------ OpenGL çizici

    private static final class Fbo { int tex, fbo, w, h; }
    private static final class Pair { Fbo a, b; }

    private static final String VS = "attribute vec2 aPos;attribute vec2 aUV;attribute vec4 aCol;uniform vec2 uRes;"
            + "varying vec2 vUV;varying vec4 vCol;"
            + "void main(){vUV=aUV;vCol=aCol;gl_Position=vec4(aPos.x/uRes.x*2.0-1.0,1.0-aPos.y/uRes.y*2.0,0.0,1.0);}";
    private static final String FS = "precision mediump float;uniform sampler2D uTex;uniform float uSat;uniform float uCircle;"
            + "uniform float uBlur;uniform vec2 uStep;varying vec2 vUV;varying vec4 vCol;"
            + "void main(){"
            + "if(uCircle>0.5&&length(vUV-0.5)>0.5)discard;"
            + "vec4 c;"
            + "if(uBlur>0.5){c=texture2D(uTex,vUV)*0.2270270270+(texture2D(uTex,vUV+uStep*1.3846153846)+texture2D(uTex,vUV-uStep*1.3846153846))*0.3162162162"
            + "+(texture2D(uTex,vUV+uStep*3.2307692308)+texture2D(uTex,vUV-uStep*3.2307692308))*0.0702702703;}"
            + "else{c=texture2D(uTex,vUV);}"
            + "if(abs(uSat-1.0)>0.01){float g=dot(c.rgb,vec3(0.299,0.587,0.114));c.rgb=clamp(mix(vec3(g),c.rgb,uSat),0.0,1.0);}"
            + "gl_FragColor=c*vCol;}";

    private final class GlRenderer {
        final int prog, aPos, aUV, aCol, uRes, uTex, uSat, uCircle, uBlur, uStep;
        final float[] arr = new float[8 * 6 * 3000];
        final FloatBuffer fb = ByteBuffer.allocateDirect(arr.length * 4).order(ByteOrder.nativeOrder()).asFloatBuffer();
        int n; // köşe sayısı
        final IdentityHashMap<Bitmap, Integer> texes = new IdentityHashMap<>();
        final IdentityHashMap<AveeScene.El, Pair> accs = new IdentityHashMap<>();
        final IdentityHashMap<AveeScene.El, Fbo> tmps = new IdentityHashMap<>();
        Fbo[] fbos = new Fbo[0];
        final Fbo[] pool = new Fbo[6], poolB = new Fbo[6];
        int white;
        AveeScene sc;
        Fbo cur;
        int curW, curH;
        // durum
        int sTex = -1, sBlend = -1;
        float sSat = 1f, sCircle = 0f, sBlur = 0f, sStepX, sStepY;

        GlRenderer() {
            int vs = compile(GLES20.GL_VERTEX_SHADER, VS), fs = compile(GLES20.GL_FRAGMENT_SHADER, FS);
            prog = GLES20.glCreateProgram();
            GLES20.glAttachShader(prog, vs); GLES20.glAttachShader(prog, fs);
            GLES20.glLinkProgram(prog);
            int[] ok = new int[1];
            GLES20.glGetProgramiv(prog, GLES20.GL_LINK_STATUS, ok, 0);
            if (ok[0] == 0) throw new RuntimeException("link");
            aPos = GLES20.glGetAttribLocation(prog, "aPos"); aUV = GLES20.glGetAttribLocation(prog, "aUV"); aCol = GLES20.glGetAttribLocation(prog, "aCol");
            uRes = GLES20.glGetUniformLocation(prog, "uRes"); uTex = GLES20.glGetUniformLocation(prog, "uTex"); uSat = GLES20.glGetUniformLocation(prog, "uSat");
            uCircle = GLES20.glGetUniformLocation(prog, "uCircle"); uBlur = GLES20.glGetUniformLocation(prog, "uBlur"); uStep = GLES20.glGetUniformLocation(prog, "uStep");
            Bitmap wb = Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888);
            wb.eraseColor(Color.WHITE);
            white = upload(wb);
            GLES20.glDisable(GLES20.GL_DEPTH_TEST);
            GLES20.glEnable(GLES20.GL_BLEND);
        }

        int compile(int type, String src) {
            int s = GLES20.glCreateShader(type);
            GLES20.glShaderSource(s, src);
            GLES20.glCompileShader(s);
            int[] ok = new int[1];
            GLES20.glGetShaderiv(s, GLES20.GL_COMPILE_STATUS, ok, 0);
            if (ok[0] == 0) throw new RuntimeException("shader");
            return s;
        }

        int upload(Bitmap b) {
            int[] t = new int[1];
            GLES20.glGenTextures(1, t, 0);
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, t[0]);
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR);
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR);
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE);
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE);
            GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, b, 0);
            sTex = -1;
            return t[0];
        }

        int tex(Bitmap b) {
            Integer t = texes.get(b);
            if (t == null) { t = upload(b); texes.put(b, t); }
            return t;
        }

        Fbo newFbo(int w, int h) {
            Fbo f = new Fbo();
            f.w = w; f.h = h;
            int[] t = new int[1], fo = new int[1];
            GLES20.glGenTextures(1, t, 0);
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, t[0]);
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR);
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR);
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE);
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE);
            GLES20.glTexImage2D(GLES20.GL_TEXTURE_2D, 0, GLES20.GL_RGBA, w, h, 0, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, null);
            GLES20.glGenFramebuffers(1, fo, 0);
            GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, fo[0]);
            GLES20.glFramebufferTexture2D(GLES20.GL_FRAMEBUFFER, GLES20.GL_COLOR_ATTACHMENT0, GLES20.GL_TEXTURE_2D, t[0], 0);
            GLES20.glViewport(0, 0, w, h);
            GLES20.glClearColor(0, 0, 0, 0);
            GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT);
            f.tex = t[0]; f.fbo = fo[0];
            sTex = -1;
            return f;
        }

        void setScene(AveeScene s) {
            flush();
            sc = s;
            accs.clear(); tmps.clear();
            if (s != null && fbos.length != s.comps.size()) {
                fbos = new Fbo[s.comps.size()];
            }
            cur = null;
        }

        Fbo fbo(int i) {
            if (fbos[i] == null) fbos[i] = newFbo(RW, RH);
            return fbos[i];
        }

        Fbo poolAt(int k, boolean b) {
            Fbo[] p = b ? poolB : pool;
            if (p[k] == null) p[k] = newFbo(Math.max(2, RW >> k), Math.max(2, RH >> k));
            return p[k];
        }

        // ---- toplu çizim

        void target(Fbo f) {
            flush();
            cur = f;
            if (f == null) { GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0); curW = vw; curH = vh; }
            else { GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, f.fbo); curW = f.w; curH = f.h; }
            GLES20.glViewport(0, 0, curW, curH);
        }

        void clear(float a) {
            GLES20.glClearColor(0, 0, 0, a);
            GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT);
        }

        void mat(int tex, int blend, float sat, float circle) {
            mat(tex, blend, sat, circle, 0f, 0f, 0f);
        }

        void mat(int tex, int blend, float sat, float circle, float blur, float stx, float sty) {
            if (tex != sTex || blend != sBlend || sat != sSat || circle != sCircle || blur != sBlur || stx != sStepX || sty != sStepY) {
                flush();
                sTex = tex; sBlend = blend; sSat = sat; sCircle = circle; sBlur = blur; sStepX = stx; sStepY = sty;
            }
        }

        void flush() {
            if (n == 0) return;
            GLES20.glUseProgram(prog);
            GLES20.glUniform2f(uRes, curW, curH);
            GLES20.glUniform1f(uSat, sSat);
            GLES20.glUniform1f(uCircle, sCircle);
            GLES20.glUniform1f(uBlur, sBlur);
            GLES20.glUniform2f(uStep, sStepX, sStepY);
            GLES20.glActiveTexture(GLES20.GL_TEXTURE0);
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, sTex);
            GLES20.glUniform1i(uTex, 0);
            if (sBlend == 1) GLES20.glBlendFunc(GLES20.GL_ONE, GLES20.GL_ONE);
            else if (sBlend == 2) GLES20.glBlendFunc(GLES20.GL_ONE, GLES20.GL_ONE_MINUS_SRC_COLOR);
            else GLES20.glBlendFunc(GLES20.GL_ONE, GLES20.GL_ONE_MINUS_SRC_ALPHA);
            fb.clear();
            fb.put(arr, 0, n * 8);
            fb.position(0);
            GLES20.glEnableVertexAttribArray(aPos); GLES20.glEnableVertexAttribArray(aUV); GLES20.glEnableVertexAttribArray(aCol);
            fb.position(0); GLES20.glVertexAttribPointer(aPos, 2, GLES20.GL_FLOAT, false, 32, fb);
            fb.position(2); GLES20.glVertexAttribPointer(aUV, 2, GLES20.GL_FLOAT, false, 32, fb);
            fb.position(4); GLES20.glVertexAttribPointer(aCol, 4, GLES20.GL_FLOAT, false, 32, fb);
            GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, n);
            n = 0;
        }

        void vert(float x, float y, float u, float v, float r, float g, float b, float a) {
            if ((n + 1) * 8 > arr.length) flush2();
            int o = n * 8;
            arr[o] = x; arr[o + 1] = y; arr[o + 2] = u; arr[o + 3] = v; arr[o + 4] = r; arr[o + 5] = g; arr[o + 6] = b; arr[o + 7] = a;
            n++;
        }

        void flush2() { flush(); }

        void quad(float x0, float y0, float u0, float v0, float x1, float y1, float u1, float v1,
                  float x2, float y2, float u2, float v2, float x3, float y3, float u3, float v3,
                  float r, float g, float b, float a) {
            if ((n + 6) * 8 > arr.length) flush();
            vert(x0, y0, u0, v0, r, g, b, a); vert(x1, y1, u1, v1, r, g, b, a); vert(x2, y2, u2, v2, r, g, b, a);
            vert(x0, y0, u0, v0, r, g, b, a); vert(x2, y2, u2, v2, r, g, b, a); vert(x3, y3, u3, v3, r, g, b, a);
        }

        /** Dik dörtgen çizer; fbo dokularında V ters çevrilir. */
        void rect(boolean isFbo, float x0, float y0, float x1, float y1, float u0, float v0, float u1, float v1, float r, float g, float b, float a) {
            if (isFbo) { v0 = 1f - v0; v1 = 1f - v1; }
            quad(x0, y0, u0, v0, x1, y0, u1, v0, x1, y1, u1, v1, x0, y1, u0, v1, r, g, b, a);
        }

        void line(float x0, float y0, float x1, float y1, float w, float r, float g, float b, float a) {
            float dx = x1 - x0, dy = y1 - y0;
            float l = (float) Math.sqrt(dx * dx + dy * dy);
            if (l < 0.0001f) { dx = 1; dy = 0; l = 1; }
            float px = -dy / l * w * 0.5f, py = dx / l * w * 0.5f;
            quad(x0 + px, y0 + py, .5f, .5f, x1 + px, y1 + py, .5f, .5f, x1 - px, y1 - py, .5f, .5f, x0 - px, y0 - py, .5f, .5f, r, g, b, a);
        }

        int bl(String b) {
            switch (b) { case "Add": case "AddAlpha": return 1; case "Screen": return 2; default: return 0; }
        }

        // ---- kare

        void render(AveeScene.Frame f, int viewW, int viewH, boolean fitMode) {
            AveeScene s = sc;
            if (s == null) return;
            synchronized (s) {
                s.begin(f);
                cur = null; curW = viewW; curH = viewH;
                Fbo root = comp(0);
                target(null);
                clear(1f);
                if (root != null) {
                    float x0, y0, x1, y1, u0 = 0, v0 = 0, u1 = 1, v1 = 1;
                    if (fitMode) {
                        float k = Math.min(viewW / (float) RW, viewH / (float) RH);
                        float dw = RW * k, dh = RH * k;
                        x0 = (viewW - dw) / 2f; y0 = (viewH - dh) / 2f; x1 = x0 + dw; y1 = y0 + dh;
                    } else {
                        float k = Math.max(viewW / (float) RW, viewH / (float) RH);
                        float sw = viewW / k / RW, sh = viewH / k / RH;
                        u0 = (1f - sw) / 2f; u1 = u0 + sw; v0 = (1f - sh) / 2f; v1 = v0 + sh;
                        x0 = 0; y0 = 0; x1 = viewW; y1 = viewH;
                    }
                    mat(root.tex, 0, 1f, 0f);
                    rect(true, x0, y0, x1, y1, u0, v0, u1, v1, 1f, 1f, 1f, 1f);
                }
                flush();
            }
        }

        Fbo comp(int i) {
            AveeScene s = sc;
            if (i < 0 || i >= s.comps.size()) return null;
            if (s.done[i] == s.frameId) return fbos[i];
            if (s.busy[i]) return null;
            s.busy[i] = true;
            Fbo prev = cur;
            Fbo f = fbo(i);
            target(f);
            clear(0f);
            for (AveeScene.El e : s.comps.get(i)) {
                if (!e.visible) continue;
                try { element(e); } catch (RuntimeException ex) { throw ex; } catch (Throwable ignored) { }
            }
            flush();
            target(prev);
            s.busy[i] = false;
            s.done[i] = s.frameId;
            return f;
        }

        void element(AveeScene.El e) {
            float[] x = sc.xform(e);
            switch (e.type) {
                case "Image": image(e, x); break;
                case "Bars": bars(e, x); break;
                case "MirrorEffect": mirror(e); break;
                case "BlurEffect": blur(e); break;
                case "MotionBlurEffect": motion(e, x[0] - RW / 2f, x[1] - RH / 2f); break;
                case "RgbSplitEffect": split(e); break;
                case "Particles": particles(e); break;
                default: break;
            }
        }

        void image(AveeScene.El e, float[] x) {
            int tx; boolean isF = false; int w, h;
            if (e.img.startsWith("composition:")) {
                Fbo f = comp(AveeScene.compIndex(e.img));
                if (f == null) return;
                tx = f.tex; isF = true; w = RW; h = RH;
            } else if (e.img.equals("internalres:black") || e.img.equals("internalres:white")) {
                float c = e.img.endsWith("white") ? 1f : 0f;
                mat(white, bl(e.blend), 1f, 0f);
                rect(false, 0, 0, RW, RH, .5f, .5f, .5f, .5f, c, c, c, 1f);
                return;
            } else {
                AveeScene.Src s = sc.src(e.img);
                if (s == null) return;
                Bitmap bmp;
                if (s.frames != null) {
                    float sp;
                    switch (e.mAnim.what) {
                        case "Beat": sp = e.mAnim.a * (0.25f + 5f * sc.fr.beat); break;
                        case "TotalTimeBackward": sp = -Math.max(0.1f, e.mAnim.a); break;
                        case "TotalTimeAndBeat": sp = e.mAnim.a * (1f + 3f * sc.fr.beat); break;
                        case "TotalTime": sp = Math.max(0.1f, e.mAnim.a); break;
                        default: sp = 1f; break;
                    }
                    e.phase += sc.dt * sp;
                    float fq = (e.phase * 1000f / s.dur) % 1f;
                    if (fq < 0) fq += 1f;
                    bmp = s.frames[Math.min(s.frames.length - 1, (int) (fq * s.frames.length))];
                } else bmp = s.bmp;
                if (bmp == null) return;
                tx = tex(bmp); w = s.w; h = s.h;
            }
            float dw, dh;
            float aspect = w / (float) Math.max(1, h);
            if (e.uniform) { dh = x[3] * RH; dw = dh * aspect; }
            else if (e.keepAspect) {
                float fit2 = Math.min(RW / (float) w, RH / (float) h);
                dw = w * fit2 * x[2]; dh = h * fit2 * x[3];
            } else { dw = RW * x[2]; dh = RH * x[3]; }
            float[] t = sc.tint(e, e.color, 1f);
            double rad = Math.toRadians(x[4]);
            float cs = (float) Math.cos(rad), sn = (float) Math.sin(rad);
            float lx0 = -e.ax * dw, ly0 = -e.ay * dh, lx1 = (1f - e.ax) * dw, ly1 = (1f - e.ay) * dh;
            float v0 = isF ? 1f : 0f, v1 = isF ? 0f : 1f;
            mat(tx, bl(e.blend), t[4], e.circle ? 1f : 0f);
            float a = t[3];
            quad(x[0] + lx0 * cs - ly0 * sn, x[1] + lx0 * sn + ly0 * cs, 0, v0,
                 x[0] + lx1 * cs - ly0 * sn, x[1] + lx1 * sn + ly0 * cs, 1, v0,
                 x[0] + lx1 * cs - ly1 * sn, x[1] + lx1 * sn + ly1 * cs, 1, v1,
                 x[0] + lx0 * cs - ly1 * sn, x[1] + lx0 * sn + ly1 * cs, 0, v1,
                 t[0] * a, t[1] * a, t[2] * a, a);
        }

        void bars(AveeScene.El e, float[] x) {
            int cnt = 128;
            float[] d = sc.fr.spec;
            double rad = Math.toRadians(x[4]);
            float cs = (float) Math.cos(rad), sn = (float) Math.sin(rad);
            mat(white, bl(e.blend), 1f, 0f);
            for (int seg = 0; seg < 2; seg++) {
                String kind = seg == 0 ? e.seg1 : e.seg2;
                if (kind == null || kind.equals("None")) continue;
                int ca = seg == 0 ? e.c1a : e.c2a, cb = seg == 0 ? e.c1b : e.c2b;
                float mult = seg == 0 ? e.mult1 : e.mult2;
                boolean ring = !e.shape.equals("HorizontalLine");
                float R = e.radius * x[2] * RH * 0.5f;
                float lineW = ring ? 0f : RW * x[2];
                float bw = ring ? (float) (2 * Math.PI * R / cnt) * (1f - Math.min(0.9f, e.gap)) * 0.6f : lineW / cnt * 0.6f;
                bw = Math.max(1.2f, bw);
                if (kind.equals("SharpBars")) bw *= 0.7f;
                float lw = Math.max(1.5f, RW / 300f);
                float px = 0, py = 0;
                float fx = 0, fy = 0;
                for (int i = 0; i < cnt; i++) {
                    float hgt = Math.max(e.minH, Math.min(e.maxH, d[i] * e.heightScale)) * mult;
                    float len = hgt * (ring ? R * 0.5f : RH * 0.4f);
                    int col = AveeScene.lerpC(ca, cb, i / (float) (cnt - 1));
                    float al = Color.alpha(col) / 255f;
                    float r = Color.red(col) / 255f * al, g = Color.green(col) / 255f * al, b = Color.blue(col) / 255f * al;
                    float x0, y0, x1, y1;
                    if (ring) {
                        double ang = (i / (double) cnt) * Math.PI * 2 - Math.PI / 2;
                        float c_ = (float) Math.cos(ang), s_ = (float) Math.sin(ang);
                        x0 = c_ * R; y0 = s_ * R; x1 = c_ * (R + len); y1 = s_ * (R + len);
                    } else {
                        x0 = -lineW / 2f + lineW * (i + .5f) / cnt; y0 = 0; x1 = x0; y1 = -len;
                    }
                    float tx0 = x[0] + x0 * cs - y0 * sn, ty0 = x[1] + x0 * sn + y0 * cs;
                    float tx1 = x[0] + x1 * cs - y1 * sn, ty1 = x[1] + x1 * sn + y1 * cs;
                    if (kind.equals("Line")) {
                        if (i == 0) { fx = tx1; fy = ty1; }
                        else {
                            float al2 = Color.alpha(ca) / 255f;
                            line(px, py, tx1, ty1, lw, Color.red(ca) / 255f * al2, Color.green(ca) / 255f * al2, Color.blue(ca) / 255f * al2, al2);
                        }
                        px = tx1; py = ty1;
                    } else {
                        line(tx0, ty0, tx1, ty1, bw, r, g, b, al);
                    }
                }
                if (kind.equals("Line") && ring) {
                    float al2 = Color.alpha(ca) / 255f;
                    line(px, py, fx, fy, lw, Color.red(ca) / 255f * al2, Color.green(ca) / 255f * al2, Color.blue(ca) / 255f * al2, al2);
                }
            }
        }

        void full(Fbo f, float[] t, int blend, float ox, float oy) {
            mat(f.tex, blend, t[4], 0f);
            float a = t[3];
            rect(true, ox, oy, ox + RW, oy + RH, 0, 0, 1, 1, t[0] * a, t[1] * a, t[2] * a, a);
        }

        void mirror(AveeScene.El e) {
            Fbo t = comp(e.target);
            if (t == null) return;
            float[] c = sc.tint(e, e.color, 1f);
            int bm = bl(e.blend);
            full(t, c, bm, 0, 0);
            mat(t.tex, bm, c[4], 0f);
            float a = c[3], r = c[0] * a, g = c[1] * a, b = c[2] * a;
            if (!e.mirror.equals("Vertical")) {
                // sol yarı sağa ayna: ekran x W/2 -> kaynak W/2, ekran x W -> kaynak 0
                rect(true, RW / 2f, 0, RW, RH, .5f, 0, 0f, 1, r, g, b, a);
            } else {
                rect(true, 0, RH / 2f, RW, RH, 0, .5f, 1, 0f, r, g, b, a);
            }
        }

        void blur(AveeScene.El e) {
            Fbo t = comp(e.target);
            if (t == null) return;
            Fbo prev = cur;
            float px = Math.max(1f, e.blurRadius * e.blurMul * RW / 1920f * 3f);
            int levels = Math.max(1, Math.min(4, (int) Math.round(Math.log(px) / Math.log(2)) + 1));
            Fbo src = t;
            for (int k = 1; k <= levels; k++) {
                Fbo d = poolAt(k, false);
                target(d);
                clear(0f);
                mat(src.tex, 0, 1f, 0f);
                rect(true, 0, 0, d.w, d.h, 0, 0, 1, 1, 1, 1, 1, 1);
                flush();
                src = d;
            }
            float step = Math.max(0.8f, Math.min(3f, px / (1 << levels)));
            Fbo bb = poolAt(levels, true);
            target(bb);
            clear(0f);
            mat(src.tex, 0, 1f, 0f, 1f, step / src.w, 0f);
            rect(false, 0, 0, bb.w, bb.h, 0, 0, 1, 1, 1, 1, 1, 1);
            flush();
            target(src);
            clear(0f);
            mat(bb.tex, 0, 1f, 0f, 1f, 0f, step / bb.h);
            rect(false, 0, 0, src.w, src.h, 0, 0, 1, 1, 1, 1, 1, 1);
            flush();
            target(prev);
            float[] c = sc.tint(e, e.color, 1f);
            mat(src.tex, bl(e.blend), c[4], 0f);
            float a = c[3];
            rect(true, 0, 0, RW, RH, 0, 0, 1, 1, c[0] * a, c[1] * a, c[2] * a, a);
        }

        void motion(AveeScene.El e, float ox, float oy) {
            Fbo t = comp(e.target);
            if (t == null) return;
            Pair p = accs.get(e);
            if (p == null) { p = new Pair(); p.a = newFbo(RW, RH); p.b = newFbo(RW, RH); accs.put(e, p); target(cur); }
            Fbo prev = cur;
            float k = (float) Math.pow(0.59, Math.min(0.2f, sc.dt) * 30f);
            target(p.b);
            clear(0f);
            mat(p.a.tex, 0, 1f, 0f);
            rect(true, 0, 0, RW, RH, 0, 0, 1, 1, k, k, k, k);
            mat(t.tex, 2, 1f, 0f);
            rect(true, 0, 0, RW, RH, 0, 0, 1, 1, 1, 1, 1, 1);
            flush();
            Fbo sw = p.a; p.a = p.b; p.b = sw;
            target(prev);
            full(p.a, sc.tint(e, e.color, 1f), bl(e.blend), ox, oy);
        }

        void split(AveeScene.El e) {
            Fbo t = comp(e.target);
            if (t == null) return;
            Fbo prev = cur;
            Fbo tmp = tmps.get(e);
            if (tmp == null) { tmp = newFbo(RW, RH); tmps.put(e, tmp); target(prev); }
            target(tmp);
            clear(0f);
            if (e.under) {
                mat(t.tex, 0, 1f, 0f);
                rect(true, 0, 0, RW, RH, 0, 0, 1, 1, 1, 1, 1, 1);
            }
            float off = e.splitA * RW * (0.04f + sc.fr.beat) * e.splitMul * 0.5f * (0.5f + sc.rnd.nextFloat());
            mat(t.tex, 1, 1f, 0f);
            for (int i = 0; i < 3; i++) {
                int col = e.splitCol[i];
                rect(true, (i - 1) * off, 0, (i - 1) * off + RW, RH, 0, 0, 1, 1,
                        Color.red(col) / 255f, Color.green(col) / 255f, Color.blue(col) / 255f, 1f);
            }
            flush();
            target(prev);
            full(tmp, sc.tint(e, -1, 1f), bl(e.blend), 0, 0);
        }

        void particles(AveeScene.El e) {
            if (e.part == null) {
                e.part = new float[e.count][8];
                for (float[] p : e.part) sc.spawn(e, p, true);
            }
            int tx = tex(sc.soft);
            mat(tx, bl(e.blend), 1f, 0f);
            float k = RW / 1920f;
            float dt = sc.dt, beat = sc.fr.beat;
            for (float[] q : e.part) {
                q[4] += dt;
                if (q[4] >= q[5]) { sc.spawn(e, q, false); continue; }
                q[0] += q[2] * dt; q[1] += q[3] * dt;
                q[0] += e.gx * k * dt * 0.1f * q[7];
                float f = q[4] / q[5];
                float fade = Math.min(1f, Math.min(f / 0.1f, (1f - f) / 0.1f));
                int col = AveeScene.lerpC(e.pFrom, e.pTo, f);
                float a = Color.alpha(col) / 255f * fade * (0.5f + beat * 0.5f);
                float s = q[6] * (1f + beat * 0.4f);
                rect(false, q[0] - s, q[1] - s, q[0] + s, q[1] + s, 0, 0, 1, 1,
                        Color.red(col) / 255f * a, Color.green(col) / 255f * a, Color.blue(col) / 255f * a, a);
            }
        }
    }
}
