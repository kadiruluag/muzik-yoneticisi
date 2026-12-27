package com.muzikyoneticisi;

import android.view.Choreographer;
import android.view.View;
import java.io.File;
import java.util.ArrayList;
import java.util.List;

/** Albüm resimlerini basın şiddetine göre titretir (hafifçe büyüyüp küçülür). Ekranda görünen görünümler için tek bir döngü çalışır. */
final class BassPulse {
    private static final List<View> views = new ArrayList<>();
    private static final List<Float> amts = new ArrayList<>();
    private static final AveeScene.Frame frame = new AveeScene.Frame();
    private static final TplAudio audio = new TplAudio();
    private static final long T0 = System.nanoTime();
    private static boolean running;

    private static final BassEngine.Out OUT = new BassEngine.Out();
    private static long lastNs;
    private static float pos, spd;      // yay: konum ve hız
    private static float tilt;          // eğim şiddeti (ayrı, daha yumuşak yay)
    private static float tiltV;
    private static float showStart = -100f, nextShow;   // "ara ara gösteri": zamanlayıcı (sn)
    private static final float SHOW_LEN = 5.5f;

    private static final Choreographer.FrameCallback CB = new Choreographer.FrameCallback() {
        @Override public void doFrame(long ns) {
            running = false;
            boolean any = false;
            for (View v : views) if (v.isShown()) { any = true; break; }
            if (!any) { lastNs = 0; return; }
            if (!Prefs.flag("cover_pulse", true)) {
                // titreşim kapalı: kapak hareketsiz, bir kez sıfırla ve döngüyü durdur
                for (View v : views) {
                    v.setScaleX(1f); v.setScaleY(1f); v.setRotation(0f); v.setRotationX(0f); v.setRotationY(0f);
                    v.setTranslationX(0f); v.setTranslationY(0f); v.setTranslationZ(0f); v.setElevation(0f);
                    if (v.getForeground() != null) v.getForeground().setAlpha(0);
                }
                lastNs = 0; pos = 0; spd = 0; tilt = 0; tiltV = 0;
                return;
            }
            float dt = lastNs == 0 ? 0.016f : Math.min(0.05f, (ns - lastNs) / 1e9f);
            lastNs = ns;
            Player pl = Player.get(views.get(0).getContext());
            float sens = Prefs.geti("bass_sens", 100) / 100f;
            float target, ang;
            int id = 0;
            File cf = pl.current();
            if (pl.isPlaying() && cf != null && BassEngine.query(cf, pl.vizPos() + 30, OUT)) {
                // yeni motor: vuruş darbesi + sürekli gövde
                target = Math.min(1.5f, (OUT.kick * 1.0f + OUT.body * 0.22f) * sens);
                id = OUT.id;
            } else {
                audio.fill(views.get(0).getContext(), frame);   // çözümleme bitene kadar eski yöntem
                target = frame.beat * sens;
            }
            // frame-rate bağımsız yay: hızlı yaklaşır, hafif aşar, oturur
            float k = 1100f, c = 40f;
            spd += (k * (target - pos) - c * spd) * dt;
            pos += spd * dt;
            pos = Math.max(-0.1f, Math.min(1.6f, pos));
            float tTarget = Math.min(1.4f, OUT.kick * sens);
            tiltV += (700f * (tTarget - tilt) - 32f * tiltV) * dt;
            tilt = Math.max(0f, tilt + tiltV * dt);
            float shown = Math.max(0f, pos);
            // titreşim: bas gövdesi yükseldikçe sürekli, vuruşta sert sarsıntı
            float tn = (ns - T0) / 1e9f;
            float shakeAmp = Math.min(1.6f, (float) Math.pow(OUT.body, 1.6) * 0.7f * sens * (pl.isPlaying() ? 1f : 0f) + tilt * 0.9f);
            float nx = (float) (Math.sin(tn * 61f) + 0.6 * Math.sin(tn * 97f + 1.3) + 0.4 * Math.sin(tn * 143f + 2.1));
            float ny = (float) (Math.sin(tn * 67f + 0.7) + 0.6 * Math.sin(tn * 89f + 2.9) + 0.4 * Math.sin(tn * 131f));
            float nr = (float) (Math.sin(tn * 53f + 1.9) + 0.5 * Math.sin(tn * 109f));
            // ara ara (yaklaşık 12-26 sn'de bir, ~5 sn) kapak müziğin ritmiyle daha büyük süzülüp sallanır
            float showE = 0f;
            if (pl.isPlaying() && Prefs.flag("cover_show", true)) {
                if (nextShow == 0f) nextShow = tn + 5f;
                if (tn >= nextShow) { showStart = tn; nextShow = tn + SHOW_LEN + 12f + (float) (Math.random() * 14f); }
                float u = (tn - showStart) / SHOW_LEN;
                if (u >= 0f && u <= 1f) showE = (float) Math.sin(Math.PI * u);
            }
            float sway = showE * (Math.min(1.2f, OUT.body * 1.2f + shown * 0.6f) + 0.35f);
            float dirX = (float) Math.sin(id * 2.399f), dirY = (float) Math.cos(id * 2.399f);
            for (int i = 0; i < views.size(); i++) {
                View v = views.get(i);
                if (!v.isShown()) continue;
                float am = amts.get(i);
                float s = 1f + am * shown * (1f + 1.4f * showE) + am * 0.5f * showE;
                v.setScaleX(s);
                v.setScaleY(s);
                float px = Theme.dp(2.6f) * Math.min(1f, am * 14f) * shakeAmp;
                float gate = Math.min(1f, am * 14f);
                v.setTranslationX(nx * px + sway * Theme.dp(6) * gate * (float) Math.sin(tn * 1.3));
                v.setTranslationY(ny * px + sway * Theme.dp(4) * gate * (float) Math.cos(tn * 1.7));
                v.setRotation(nr * 0.9f * shakeAmp + sway * 4f * gate * (float) Math.sin(tn * 1.9));
                // gerçek 3B: her vuruşta farklı yöne öne eğilir, yaklaşır, gölgesi büyür
                float ang2 = am * 150f * tilt;
                v.setCameraDistance(v.getResources().getDisplayMetrics().density * 7000f);
                float ang3 = am * 160f * sway * 0.3f;
                v.setRotationX(ang2 * dirX + ang3 * (float) Math.sin(tn * 2.1));
                v.setRotationY(ang2 * dirY + ang3 * (float) Math.cos(tn * 1.6));
                v.setTranslationZ(Theme.dp(18) * Math.min(1.2f, shown));
                v.setElevation(Theme.dp(3) + Theme.dp(14) * Math.min(1f, shown));
                android.graphics.drawable.Drawable fgd = v.getForeground();
                if (fgd != null) fgd.setAlpha(Math.max(0, Math.min(255, (int) (210 * Math.min(1f, tilt)))));
            }
            start();
        }
    };

    /** Ayar değişince döngüyü yeniden uyandırır. */
    static void refresh() { start(); }

    private static void start() {
        if (running) return;
        running = true;
        Choreographer.getInstance().postFrameCallback(CB);
    }

    /** amount: en güçlü vuruşta kaç kat büyüsün (0.06 = %6). */
    static void attach(final View v, final float amount) {
        views.add(v);
        amts.add(amount);
        android.graphics.drawable.GradientDrawable sheen = new android.graphics.drawable.GradientDrawable(
                android.graphics.drawable.GradientDrawable.Orientation.TL_BR, new int[]{0x00FFFFFF, 0x55FFFFFF, 0x00FFFFFF, 0x22000000});
        sheen.setAlpha(0);
        v.setForeground(sheen);
        v.setPivotX(v.getWidth() / 2f);
        v.setPivotY(v.getHeight() / 2f);
        v.addOnLayoutChangeListener((x, l, t, r, b, ol, ot, or, ob) -> { x.setPivotX((r - l) / 2f); x.setPivotY((b - t) / 2f); });
        v.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
            @Override public void onViewAttachedToWindow(View x) { unclip(x); start(); }
            @Override public void onViewDetachedFromWindow(View x) { int i = views.indexOf(x); if (i >= 0) { views.remove(i); amts.remove(i); x.setScaleX(1f); x.setScaleY(1f); x.setRotationX(0f); x.setRotationY(0f); x.setTranslationZ(0f); x.setTranslationX(0f); x.setTranslationY(0f); x.setRotation(0f); x.setElevation(0f); if (x.getForeground() != null) x.getForeground().setAlpha(0); } }
        });
        v.post(() -> { unclip(v); start(); });
    }

    /** Kapak bir kalıba sıkışmasın: üst katmanlar çocuğu kırpmasın, kapak sınırsızca büyüyüp sallanabilsin. */
    private static void unclip(View v) {
        android.view.ViewParent vp = v.getParent();
        for (int i = 0; i < 10 && vp instanceof android.view.ViewGroup; i++) {
            android.view.ViewGroup g = (android.view.ViewGroup) vp;
            g.setClipChildren(false);
            g.setClipToPadding(false);
            vp = g.getParent();
        }
    }
}
