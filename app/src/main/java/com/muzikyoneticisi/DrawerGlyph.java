package com.muzikyoneticisi;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.view.View;

/**
 * Sol panel (çekmece) simgeleri: renk geçişli karo üstüne iki tonlu çizim.
 * Ana şekil beyaz, ikinci katman yarı saydam beyaz, oyuklar karonun koyu tonunda.
 * 24x24'lük ızgarada çizilir. Tanımsız simgeler düz IconView çizimine düşer.
 */
public final class DrawerGlyph extends View {
    private final int kind;
    private final int dark;
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private final RectF rf = new RectF();
    private final Paint fallbackPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path fallbackPath = new Path();
    private final RectF fallbackRf = new RectF();

    private static final int W = 0xFFFFFFFF, W2 = 0x99FFFFFF;

    public DrawerGlyph(Context c, int kind, int color) {
        super(c);
        this.kind = kind;
        this.dark = shade(color, 0.55f);
    }

    static int shade(int col, float f) {
        int r = (int) (((col >> 16) & 255) * f), g = (int) (((col >> 8) & 255) * f), b = (int) ((col & 255) * f);
        return 0xFF000000 | (r << 16) | (g << 8) | b;
    }

    static int lighten(int col, float f) {
        int r = (col >> 16) & 255, g = (col >> 8) & 255, b = col & 255;
        r += (255 - r) * f; g += (255 - g) * f; b += (255 - b) * f;
        return 0xFF000000 | (r << 16) | (g << 8) | b;
    }

    /** Karo arka planı: sol üstten sağ alta açık → koyu renk geçişi. */
    public static android.graphics.drawable.GradientDrawable tile(int col, float radiusDp) {
        android.graphics.drawable.GradientDrawable g = new android.graphics.drawable.GradientDrawable(
                android.graphics.drawable.GradientDrawable.Orientation.TL_BR, new int[]{lighten(col, 0.18f), shade(col, 0.78f)});
        g.setCornerRadius(Theme.dp(radiusDp));
        return g;
    }

    public static boolean has(int kind) {
        switch (kind) {
            case IconView.FOLDER: case IconView.HOME: case IconView.PHONE: case IconView.SDCARD: case IconView.DOWNLOAD:
            case IconView.CLOCK: case IconView.IMAGE: case IconView.VIDEO: case IconView.NOTE: case IconView.BOOKMARK:
            case IconView.TRASH: case IconView.BIN_CLEAR: case IconView.COPY: case IconView.GEAR: case IconView.STAR:
            case IconView.LIST: case IconView.INFO: case IconView.VOLUME: case IconView.REFRESH:
                return true;
            default:
                return false;
        }
    }

    private void fill(Canvas c, int color) { p.setStyle(Paint.Style.FILL); p.setColor(color); }

    private void rr(Canvas c, float l, float t, float r, float b, float rad, int color) {
        fill(c, color);
        rf.set(l, t, r, b);
        c.drawRoundRect(rf, rad, rad, p);
    }

    private void poly(Canvas c, int color, float... q) {
        fill(c, color);
        path.reset();
        path.moveTo(q[0], q[1]);
        for (int i = 2; i < q.length; i += 2) path.lineTo(q[i], q[i + 1]);
        path.close();
        c.drawPath(path, p);
    }

    private void circ(Canvas c, float x, float y, float r, int color) { fill(c, color); c.drawCircle(x, y, r, p); }

    private void stroke(Canvas c, int color, float w) {
        p.setStyle(Paint.Style.STROKE);
        p.setColor(color);
        p.setStrokeWidth(w);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeJoin(Paint.Join.ROUND);
    }

    @Override protected void onDraw(Canvas c) {
        float s = Math.min(getWidth(), getHeight()) / 24f;
        c.save();
        c.translate((getWidth() - 24 * s) / 2f, (getHeight() - 24 * s) / 2f);
        c.scale(s, s);
        glyph(c);
        c.restore();
    }

    private void glyph(Canvas c) {
        switch (kind) {
            case IconView.FOLDER:
                rr(c, 2f, 4.5f, 22f, 19f, 2.6f, W2);
                rr(c, 2f, 4.5f, 10.5f, 9f, 2f, W2);
                rr(c, 2f, 8.2f, 22f, 20f, 2.6f, W);
                break;
            case IconView.HOME:
                poly(c, W2, 3f, 11.5f, 12f, 3f, 21f, 11.5f, 21f, 12.5f, 3f, 12.5f);
                rr(c, 5.5f, 10f, 18.5f, 21f, 1.8f, W);
                rr(c, 10f, 14.2f, 14f, 21f, 1.2f, dark);
                poly(c, W, 2f, 11.6f, 12f, 2.6f, 22f, 11.6f, 20.2f, 12.6f, 12f, 5f, 3.8f, 12.6f);
                break;
            case IconView.PHONE:
                rr(c, 6.5f, 1.8f, 17.5f, 22.2f, 3f, W);
                rr(c, 8.4f, 4.6f, 15.6f, 17.6f, 1.2f, dark);
                circ(c, 12f, 19.9f, 1f, dark);
                rr(c, 9.6f, 6f, 14.4f, 10f, 0.8f, W2);
                break;
            case IconView.SDCARD:
                poly(c, W, 5f, 2f, 14.2f, 2f, 19f, 6.8f, 19f, 22f, 5f, 22f);
                rr(c, 8f, 4.5f, 9.6f, 9.5f, 0.8f, dark);
                rr(c, 11f, 4.5f, 12.6f, 9.5f, 0.8f, dark);
                rr(c, 14f, 6.6f, 15.6f, 9.5f, 0.8f, dark);
                rr(c, 8f, 14f, 16f, 19f, 1.2f, W2);
                break;
            case IconView.DOWNLOAD:
                rr(c, 3f, 16.5f, 21f, 21.5f, 2.2f, W2);
                rr(c, 10.4f, 2.5f, 13.6f, 12f, 1.2f, W);
                poly(c, W, 5.8f, 10.8f, 18.2f, 10.8f, 12f, 17.8f);
                break;
            case IconView.CLOCK:
                circ(c, 12f, 12f, 10f, W2);
                circ(c, 12f, 12f, 8f, W);
                stroke(c, dark, 2.1f);
                c.drawLine(12f, 12f, 12f, 6.6f, p);
                c.drawLine(12f, 12f, 16f, 14.2f, p);
                break;
            case IconView.IMAGE:
                rr(c, 2.5f, 4f, 21.5f, 20f, 3f, W);
                circ(c, 8f, 9f, 2.1f, dark);
                poly(c, W2, 3.5f, 18.5f, 9.5f, 12.2f, 13.5f, 16.2f, 16f, 13.6f, 20.5f, 18.5f, 20.5f, 19f, 3.5f, 19f);
                poly(c, dark, 3.5f, 19f, 9.5f, 12.8f, 14f, 19f);
                break;
            case IconView.VIDEO:
                rr(c, 2f, 6f, 16.5f, 18f, 3f, W);
                poly(c, W2, 17.5f, 10.2f, 22.2f, 6.8f, 22.2f, 17.2f, 17.5f, 13.8f);
                poly(c, dark, 7.5f, 9f, 12.5f, 12f, 7.5f, 15f);
                break;
            case IconView.NOTE:
                rr(c, 9.5f, 3f, 12f, 16.5f, 1f, W);
                rr(c, 18f, 1.8f, 20.5f, 14.8f, 1f, W);
                poly(c, W2, 9.5f, 3f, 20.5f, 1.2f, 20.5f, 6.2f, 9.5f, 8f);
                circ(c, 7f, 17.3f, 3.6f, W);
                circ(c, 15.5f, 15.6f, 3.6f, W);
                break;
            case IconView.BOOKMARK:
                poly(c, W, 5.5f, 2.5f, 18.5f, 2.5f, 18.5f, 21.5f, 12f, 16.8f, 5.5f, 21.5f);
                poly(c, W2, 12f, 2.5f, 18.5f, 2.5f, 18.5f, 21.5f, 12f, 16.8f);
                break;
            case IconView.TRASH:
                rr(c, 9f, 2.4f, 15f, 5.2f, 1.2f, W2);
                rr(c, 3.5f, 4.6f, 20.5f, 7.8f, 1.5f, W);
                poly(c, W, 5.6f, 8.8f, 18.4f, 8.8f, 17.2f, 20.4f, 6.8f, 20.4f);
                rr(c, 9.2f, 11f, 10.7f, 18.2f, 0.75f, dark);
                rr(c, 13.3f, 11f, 14.8f, 18.2f, 0.75f, dark);
                break;
            case IconView.BIN_CLEAR:
                rr(c, 9f, 2.4f, 15f, 5.2f, 1.2f, W2);
                rr(c, 3.5f, 4.6f, 20.5f, 7.8f, 1.5f, W);
                poly(c, W, 5.6f, 8.8f, 18.4f, 8.8f, 17.2f, 20.4f, 6.8f, 20.4f);
                stroke(c, dark, 2f);
                c.drawLine(9.6f, 12f, 14.4f, 17f, p);
                c.drawLine(14.4f, 12f, 9.6f, 17f, p);
                break;
            case IconView.COPY:
                rr(c, 8f, 2.5f, 20.5f, 16f, 2.6f, W2);
                rr(c, 3.5f, 7f, 16f, 21.5f, 2.6f, W);
                rr(c, 6.2f, 11f, 13.3f, 12.4f, 0.7f, dark);
                rr(c, 6.2f, 14.4f, 13.3f, 15.8f, 0.7f, dark);
                break;
            case IconView.GEAR: {
                fill(c, W2);
                for (int i = 0; i < 8; i++) {
                    c.save();
                    c.rotate(i * 45f, 12f, 12f);
                    rf.set(10f, 1.6f, 14f, 6.4f);
                    c.drawRoundRect(rf, 1f, 1f, p);
                    c.restore();
                }
                circ(c, 12f, 12f, 7.6f, W);
                circ(c, 12f, 12f, 3.1f, dark);
                break;
            }
            case IconView.STAR: {
                path.reset();
                for (int i = 0; i < 10; i++) {
                    double a = -Math.PI / 2 + i * Math.PI / 5;
                    float r = (i % 2 == 0) ? 10.6f : 4.6f;
                    float x = 12f + (float) Math.cos(a) * r, y = 12.6f + (float) Math.sin(a) * r;
                    if (i == 0) path.moveTo(x, y); else path.lineTo(x, y);
                }
                path.close();
                fill(c, W);
                p.setStrokeJoin(Paint.Join.ROUND);
                c.drawPath(path, p);
                poly(c, W2, 12f, 2f, 14.9f, 8.6f, 12f, 12.6f);
                break;
            }
            case IconView.LIST:
                rr(c, 3f, 4.6f, 21f, 8.4f, 1.9f, W);
                rr(c, 3f, 10.2f, 21f, 14f, 1.9f, W2);
                rr(c, 3f, 15.8f, 21f, 19.6f, 1.9f, W);
                circ(c, 6.2f, 6.5f, 1.1f, dark);
                circ(c, 6.2f, 12.1f, 1.1f, dark);
                circ(c, 6.2f, 17.7f, 1.1f, dark);
                break;
            case IconView.INFO:
                circ(c, 12f, 12f, 10f, W);
                circ(c, 12f, 7.4f, 1.5f, dark);
                rr(c, 10.7f, 10.4f, 13.3f, 17.6f, 1.2f, dark);
                break;
            case IconView.VOLUME:
                poly(c, W, 3f, 9f, 7.5f, 9f, 12.5f, 4.5f, 12.5f, 19.5f, 7.5f, 15f, 3f, 15f);
                stroke(c, W2, 2.1f);
                rf.set(11f, 8f, 18f, 16f);
                c.drawArc(rf, -50f, 100f, false, p);
                rf.set(8f, 4.6f, 22f, 19.4f);
                stroke(c, W, 2.1f);
                c.drawArc(rf, -50f, 100f, false, p);
                break;
            case IconView.REFRESH:
                stroke(c, W, 2.6f);
                rf.set(4.2f, 4.2f, 19.8f, 19.8f);
                c.drawArc(rf, -40f, 270f, false, p);
                poly(c, W, 15.5f, 2.2f, 21.5f, 4.2f, 17.2f, 9.2f);
                circ(c, 12f, 12f, 2.2f, W2);
                break;
            default: {
                IconView.draw(c, kind, W, fallbackPaint, fallbackPath, fallbackRf);
            }
        }
    }
}
