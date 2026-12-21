package com.muzikyoneticisi;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.View;
import android.view.animation.LinearInterpolator;

/** Ayarların ne işe yaradığını gösteren, döngüde çalışan küçük animasyonlar. */
public class DemoView extends View {
    public static final int LANG = 0, THEME = 1, MUSIC_ONLY = 2, HIDDEN = 3, RENAME = 4, VIZ = 5, ANIM = 6;

    private final int type;
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rf = new RectF();
    private float t;
    private ValueAnimator anim;
    private static final String[] HELLO = {"Merhaba", "Hello", "Hola", "你好", "مرحبا", "Bonjour", "こんにちは", "Привет", "नमस्ते", "Olá", "안녕하세요", "Ciao"};

    public DemoView(Context c, int type) {
        super(c);
        this.type = type;
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        anim = ValueAnimator.ofFloat(0f, 1f);
        anim.setDuration(type == LANG ? 9000 : type == VIZ ? 2600 : 5200);
        anim.setRepeatCount(ValueAnimator.INFINITE);
        anim.setInterpolator(new LinearInterpolator());
        anim.addUpdateListener(a -> { t = (float) a.getAnimatedValue(); invalidate(); });
        anim.start();
    }

    @Override
    protected void onDetachedFromWindow() {
        if (anim != null) anim.cancel();
        super.onDetachedFromWindow();
    }

    private static float sstep(float x) { x = Math.max(0f, Math.min(1f, x)); return x * x * (3 - 2 * x); }
    private static float tri(float t) { return t < 0.5f ? t * 2f : 2f - t * 2f; }

    private static int lerp(int a, int b, float f) {
        int ar = Color.alpha(a), br = Color.alpha(b);
        return Color.argb((int) (ar + (br - ar) * f), (int) (Color.red(a) + (Color.red(b) - Color.red(a)) * f),
                (int) (Color.green(a) + (Color.green(b) - Color.green(a)) * f), (int) (Color.blue(a) + (Color.blue(b) - Color.blue(a)) * f));
    }

    private void box(Canvas c, float l, float tp, float r, float b, int col, float rad) {
        p.setStyle(Paint.Style.FILL);
        p.setColor(col);
        rf.set(l, tp, r, b);
        c.drawRoundRect(rf, rad, rad, p);
    }

    private void text(Canvas c, String s, float x, float y, float sp, int col, boolean bold, Paint.Align al) {
        p.setStyle(Paint.Style.FILL);
        p.setColor(col);
        p.setTextSize(Theme.dp(sp));
        p.setTypeface(bold ? android.graphics.Typeface.DEFAULT_BOLD : android.graphics.Typeface.DEFAULT);
        p.setTextAlign(al);
        c.drawText(s, x, y, p);
    }

    @Override
    protected void onDraw(Canvas c) {
        int w = getWidth(), h = getHeight();
        box(c, 0, 0, w, h, Theme.SURFACE2, Theme.dp(14));
        switch (type) {
            case LANG: lang(c, w, h); break;
            case THEME: theme(c, w, h); break;
            case MUSIC_ONLY: musicOnly(c, w, h); break;
            case HIDDEN: hidden(c, w, h); break;
            case RENAME: rename(c, w, h); break;
            case VIZ: viz(c, w, h); break;
            case ANIM: anim(c, w, h); break;
        }
    }

    private void lang(Canvas c, int w, int h) {
        int n = HELLO.length;
        float x = t * n;
        int i = (int) x;
        float u = x - i;
        float a = (float) Math.sin(Math.PI * Math.min(1f, u * 1.15f));
        int col = (Theme.ACCENT & 0x00FFFFFF) | ((int) (255 * Math.max(0, a)) << 24);
        text(c, HELLO[i % n], w / 2f, h / 2f + Theme.dp(8), 30, col, true, Paint.Align.CENTER);
        text(c, "100+", w / 2f, h - Theme.dp(14), 12, Theme.TEXT3, true, Paint.Align.CENTER);
    }

    private void theme(Canvas c, int w, int h) {
        float pr = sstep((tri(t) - 0.3f) / 0.4f);
        int bg = lerp(0xFF0D0E12, 0xFFF4F5F9, pr), card = lerp(0xFF1D2028, 0xFFFFFFFF, pr), bar = lerp(0xFF5D6378, 0xFFB4B9C8, pr);
        float cw = Theme.dp(190), l = (w - cw) / 2f, tp = Theme.dp(10), b = h - Theme.dp(10);
        box(c, l, tp, l + cw, b, bg, Theme.dp(12));
        box(c, l, tp, l + cw, tp + Theme.dp(24), Theme.ACCENT, Theme.dp(12));
        box(c, l, tp + Theme.dp(14), l + cw, tp + Theme.dp(24), Theme.ACCENT, 0);
        for (int i = 0; i < 3; i++) {
            float y = tp + Theme.dp(32) + i * Theme.dp(22);
            box(c, l + Theme.dp(8), y, l + cw - Theme.dp(8), y + Theme.dp(17), card, Theme.dp(6));
            box(c, l + Theme.dp(14), y + Theme.dp(4), l + Theme.dp(23), y + Theme.dp(13), Theme.ACCENT2, Theme.dp(5));
            box(c, l + Theme.dp(30), y + Theme.dp(4), l + Theme.dp(110 - i * 12), y + Theme.dp(8), bar, Theme.dp(2));
            box(c, l + Theme.dp(30), y + Theme.dp(10), l + Theme.dp(80 - i * 6), y + Theme.dp(13), bar, Theme.dp(2));
        }
        float cx = l + cw + Theme.dp(34), cy = h / 2f;
        p.setStyle(Paint.Style.FILL);
        p.setColor(lerp(0xFFF2E6B8, 0xFFFBBF24, pr));
        c.drawCircle(cx, cy, Theme.dp(13), p);
        p.setColor(lerp(0xFF1D2028, Theme.SURFACE2, pr));
        c.drawCircle(cx + Theme.dp(6) * (1 - pr), cy - Theme.dp(4) * (1 - pr), Theme.dp(11) * (1 - pr), p);
    }

    private void row(Canvas c, float l, float r, float y, float hh, boolean music, String name, float alpha) {
        if (alpha <= 0.02f || hh <= 1f) return;
        int a = (int) (255 * alpha);
        box(c, l, y, r, y + hh, (Theme.SURFACE3 & 0x00FFFFFF) | (a << 24), Theme.dp(8));
        float s = hh - Theme.dp(8);
        box(c, l + Theme.dp(5), y + Theme.dp(4), l + Theme.dp(5) + s, y + Theme.dp(4) + s,
                ((music ? Theme.ACCENT : Theme.TEXT3) & 0x00FFFFFF) | (a << 24), Theme.dp(6));
        if (hh > Theme.dp(14)) {
            text(c, music ? "♪" : "▤", l + Theme.dp(5) + s / 2f, y + hh / 2f + Theme.dp(4), 12, (Color.WHITE & 0x00FFFFFF) | (a << 24), true, Paint.Align.CENTER);
            text(c, name, l + Theme.dp(12) + s, y + hh / 2f + Theme.dp(4), 12, (Theme.TEXT & 0x00FFFFFF) | (a << 24), false, Paint.Align.LEFT);
        }
    }

    private void musicOnly(Canvas c, int w, int h) {
        float f = sstep((tri(t) - 0.25f) / 0.5f);
        String[] names = {"şarkı.mp3", "foto.jpg", "parça.flac", "belge.pdf", "ses.wav"};
        boolean[] mus = {true, false, true, false, true};
        float rh = Theme.dp(22), gap = Theme.dp(4), y = Theme.dp(10), l = Theme.dp(24), r = w - Theme.dp(24);
        for (int i = 0; i < 5; i++) {
            float k = mus[i] ? 1f : 1f - f;
            float hh = rh * k;
            row(c, l, r, y, hh, mus[i], names[i], k);
            y += hh + gap * k;
        }
    }

    private void hidden(Canvas c, int w, int h) {
        float f = sstep((tri(t) - 0.25f) / 0.5f);
        String[] names = {"Müzik", "Albüm", ".gizli", ".önbellek"};
        boolean[] hid = {false, false, true, true};
        float rh = Theme.dp(22), gap = Theme.dp(4), y = Theme.dp(12), l = Theme.dp(24), r = w - Theme.dp(70);
        for (int i = 0; i < 4; i++) {
            float k = hid[i] ? f : 1f;
            float hh = rh * k;
            row(c, l, r, y, hh, !hid[i], names[i], k);
            y += hh + gap * k;
        }
        float cx = w - Theme.dp(34), cy = h / 2f;
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(Theme.dp(2));
        p.setColor(f > 0.5f ? Theme.OK : Theme.TEXT3);
        rf.set(cx - Theme.dp(15), cy - Theme.dp(9), cx + Theme.dp(15), cy + Theme.dp(9));
        c.drawOval(rf, p);
        p.setStyle(Paint.Style.FILL);
        c.drawCircle(cx, cy, Theme.dp(4), p);
        if (f < 0.5f) {
            p.setStyle(Paint.Style.STROKE);
            c.drawLine(cx - Theme.dp(15), cy + Theme.dp(12), cx + Theme.dp(15), cy - Theme.dp(12), p);
        }
    }

    private void rename(Canvas c, int w, int h) {
        String tagTxt = "Sanatçı - Yeni Şarkı";
        int shown = (int) (tagTxt.length() * Math.min(1f, t / 0.4f));
        float l = Theme.dp(18), r = w - Theme.dp(18);
        text(c, "Etiket", l, Theme.dp(18), 10, Theme.TEXT3, true, Paint.Align.LEFT);
        box(c, l, Theme.dp(24), r, Theme.dp(50), Theme.SURFACE3, Theme.dp(8));
        text(c, tagTxt.substring(0, shown) + (t < 0.4f && ((int) (t * 14)) % 2 == 0 ? "|" : ""), l + Theme.dp(10), Theme.dp(42), 14, Theme.TEXT, false, Paint.Align.LEFT);
        float ar = sstep((t - 0.45f) / 0.1f);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(Theme.dp(2));
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setColor((Theme.ACCENT & 0x00FFFFFF) | ((int) (255 * ar) << 24));
        float cx = w / 2f;
        c.drawLine(cx, Theme.dp(54), cx, Theme.dp(68), p);
        c.drawLine(cx - Theme.dp(5), Theme.dp(63), cx, Theme.dp(68), p);
        c.drawLine(cx + Theme.dp(5), Theme.dp(63), cx, Theme.dp(68), p);
        text(c, "Dosya adı", l, Theme.dp(82), 10, Theme.TEXT3, true, Paint.Align.LEFT);
        box(c, l, Theme.dp(88), r, Theme.dp(114), Theme.SURFACE3, Theme.dp(8));
        float sw = sstep((t - 0.55f) / 0.15f);
        text(c, "eski_ad.mp3", l + Theme.dp(10), Theme.dp(106), 14, (Theme.TEXT & 0x00FFFFFF) | ((int) (255 * (1 - sw)) << 24), false, Paint.Align.LEFT);
        text(c, "Sanatçı - Yeni Şarkı.mp3", l + Theme.dp(10), Theme.dp(106), 14, (Theme.OK & 0x00FFFFFF) | ((int) (255 * sw) << 24), true, Paint.Align.LEFT);
    }

    private int style = 1;

    private void anim(Canvas c, int w, int h) {
        float e, ex;
        if (t < 0.3f) { e = t / 0.3f; ex = 0; }
        else if (t < 0.65f) { e = 1; ex = 0; }
        else if (t < 0.85f) { e = 1; ex = (t - 0.65f) / 0.2f; }
        else { e = 1; ex = 1; }
        float[] sp = Anim.SPECS[Math.min(style, Anim.SPECS.length - 1)];
        float d = e < 1 ? (sp == null ? e : Anim.interp((int) sp[8]).getInterpolation(e)) : 1f;
        float prog = d * (1f - ex);
        float cw = Theme.dp(120), ch = Theme.dp(78);
        float cx = w / 2f, cy = h / 2f;
        float tx = 0, ty = 0, sx = 1, sy = 1, rot = 0, al = Math.min(1f, Math.max(0f, prog));
        float inv = 1f - prog;
        if (sp == null) { al = (t > 0.1f && t < 0.75f) ? 1f : 0f; }
        else {
            float d0 = Theme.dp(60);
            ty = sp[0] < 0 ? -inv * d0 * 1.4f : inv * d0 * sp[0];
            float sc = 1f + (sp[2] - 1f) * inv;
            sx = sc * (1f + (sp[3] - 1f) * inv); sy = sc * (1f + (sp[4] - 1f) * inv);
            rot = inv * sp[5];
            if (sp[7] != 0f) sx *= Math.max(0.02f, (float) Math.cos(Math.toRadians(sp[7] * inv)));
            if (sp[6] != 0f) sy *= Math.max(0.02f, (float) Math.cos(Math.toRadians(sp[6] * inv)));
            al = Math.min(1f, Math.max(0f, e * (e < 1 ? 2f : 1f))) * (1f - ex);
        }
        float sc = 1;
        c.save();
        c.translate(cx + tx, cy + ty);
        c.rotate(rot);
        c.scale(sx, sy);
        p.setStyle(Paint.Style.FILL);
        p.setColor((Theme.SURFACE & 0x00FFFFFF) | ((int) (255 * al) << 24));
        rf.set(-cw / 2, -ch / 2, cw / 2, ch / 2);
        c.drawRoundRect(rf, Theme.dp(12), Theme.dp(12), p);
        p.setColor((Theme.ACCENT & 0x00FFFFFF) | ((int) (255 * al) << 24));
        rf.set(-cw / 2 + Theme.dp(10), -ch / 2 + Theme.dp(10), -cw / 2 + Theme.dp(30), -ch / 2 + Theme.dp(30));
        c.drawRoundRect(rf, Theme.dp(6), Theme.dp(6), p);
        p.setColor((Theme.TEXT3 & 0x00FFFFFF) | ((int) (255 * al) << 24));
        rf.set(-cw / 2 + Theme.dp(38), -ch / 2 + Theme.dp(13), cw / 2 - Theme.dp(10), -ch / 2 + Theme.dp(19));
        c.drawRoundRect(rf, Theme.dp(3), Theme.dp(3), p);
        rf.set(-cw / 2 + Theme.dp(38), -ch / 2 + Theme.dp(23), cw / 2 - Theme.dp(40), -ch / 2 + Theme.dp(28));
        c.drawRoundRect(rf, Theme.dp(3), Theme.dp(3), p);
        rf.set(-cw / 2 + Theme.dp(10), ch / 2 - Theme.dp(26), cw / 2 - Theme.dp(10), ch / 2 - Theme.dp(12));
        c.drawRoundRect(rf, Theme.dp(7), Theme.dp(7), p);
        c.restore();
    }

    public void setStyle(int st) { style = st; invalidate(); }

    private float amp(int i, float k) {
        return 0.15f + 0.85f * Math.abs((float) Math.sin(t * 6.283 * 2 + i * k) * (float) Math.cos(t * 6.283 + i * k * 0.4));
    }

    private void viz(Canvas c, int w, int h) {
        p.setStyle(Paint.Style.FILL);
        float cx = w / 2f, cy = h / 2f;
        switch (style) {
            case 0:
                text(c, "Kapalı", cx, cy + Theme.dp(5), 16, Theme.TEXT3, true, Paint.Align.CENTER);
                text(c, "Albüm resmi sade görünür", cx, cy + Theme.dp(24), 11, Theme.TEXT3, false, Paint.Align.CENTER);
                break;
            case 1: {
                int n = 34;
                float bw = Theme.dp(4), gap = Theme.dp(2.5f), total = n * (bw + gap) - gap, x0 = (w - total) / 2f, base = h * 0.64f;
                float head = (t % 1f) * n;
                for (int i = 0; i < n; i++) {
                    float a = 0.18f + 0.82f * Math.abs((float) Math.sin(i * 0.9) * (float) Math.cos(i * 0.37));
                    p.setColor(i < head ? Theme.ACCENT : Theme.TEXT3);
                    p.setAlpha(255);
                    rf.set(x0 + i * (bw + gap), base - a * base * 0.85f, x0 + i * (bw + gap) + bw, base);
                    c.drawRoundRect(rf, bw / 2, bw / 2, p);
                    p.setAlpha(70);
                    rf.set(x0 + i * (bw + gap), base + Theme.dp(2), x0 + i * (bw + gap) + bw, base + Theme.dp(2) + a * (h - base) * 0.8f);
                    c.drawRoundRect(rf, bw / 2, bw / 2, p);
                    p.setAlpha(255);
                }
                p.setColor(Theme.TEXT);
                c.drawRect(x0 + head * (bw + gap) - 1, Theme.dp(10), x0 + head * (bw + gap) + 1, base, p);
                break;
            }
            case 2: {
                float kick = (float) Math.pow(Math.abs(Math.sin(t * 6.283 * 3)), 3);
                for (int s = -1; s <= 1; s += 2) {
                    float x = cx + s * w * 0.24f, r = Theme.dp(34) * (1 + 0.1f * kick);
                    p.setColor(Theme.SURFACE3);
                    c.drawCircle(x, cy, Theme.dp(44), p);
                    p.setColor(Theme.ACCENT);
                    p.setAlpha(60 + (int) (120 * kick));
                    c.drawCircle(x, cy, r + Theme.dp(6), p);
                    p.setAlpha(255);
                    p.setColor(Theme.ACCENT2);
                    c.drawCircle(x, cy, r * 0.7f, p);
                    p.setColor(Theme.BG);
                    c.drawCircle(x, cy, r * 0.25f, p);
                }
                break;
            }
            case 3: {
                int n = 26;
                float bw = Theme.dp(5), gap = Theme.dp(3), total = n * (bw + gap) - gap, x0 = (w - total) / 2f, base = h - Theme.dp(10);
                for (int i = 0; i < n; i++) {
                    float a = amp(i, 0.55f) * (1f - i / (n * 1.4f));
                    p.setColor(lerp(Theme.ACCENT, Theme.ACCENT2, i / (float) n));
                    rf.set(x0 + i * (bw + gap), base - a * (h - Theme.dp(24)), x0 + i * (bw + gap) + bw, base);
                    c.drawRoundRect(rf, bw / 2, bw / 2, p);
                }
                break;
            }
            case 4: {
                int n = 40;
                float r0 = Theme.dp(26);
                p.setStrokeCap(Paint.Cap.ROUND);
                p.setStrokeWidth(Theme.dp(3));
                p.setStyle(Paint.Style.STROKE);
                for (int i = 0; i < n; i++) {
                    double ang = Math.PI * 2 * i / n;
                    float a = amp(i, 0.7f), r1 = r0 + a * Theme.dp(30);
                    p.setColor(lerp(Theme.ACCENT, Theme.ACCENT2, i / (float) n));
                    c.drawLine(cx + (float) Math.cos(ang) * r0, cy + (float) Math.sin(ang) * r0, cx + (float) Math.cos(ang) * r1, cy + (float) Math.sin(ang) * r1, p);
                }
                p.setStyle(Paint.Style.FILL);
                break;
            }
            default: {
                for (int k = 0; k < 3; k++) {
                    p.setStyle(Paint.Style.STROKE);
                    p.setStrokeWidth(Theme.dp(10 - k * 2));
                    p.setColor(k == 0 ? Theme.ACCENT : k == 1 ? Theme.ACCENT2 : Theme.OK);
                    p.setAlpha(110);
                    android.graphics.Path path = new android.graphics.Path();
                    for (int x = 0; x <= w; x += Theme.dp(6)) {
                        float y = cy + (float) Math.sin(x * 0.022 + t * 6.283 * (1 + k * 0.5) + k) * h * (0.16f + 0.1f * k) * (0.6f + 0.4f * (float) Math.sin(t * 6.283 + k));
                        if (x == 0) path.moveTo(x, y); else path.lineTo(x, y);
                    }
                    c.drawPath(path, p);
                }
                p.setAlpha(255);
                p.setStyle(Paint.Style.FILL);
            }
        }
    }
}
