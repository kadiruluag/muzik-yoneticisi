package com.muzikyoneticisi;

import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;

/** Albüm resmi olmayan şarkılar için ortalanmış sembolik simge. */
public class IconDrawable extends Drawable {
    private final int kind, color;
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private final RectF rf = new RectF();

    private float frac = 0.5f;

    public IconDrawable(int kind, int color) { this.kind = kind; this.color = color; }

    /** Simge, çerçevenin ne kadarını kaplasın (varsayılan 0.5). */
    public IconDrawable scale(float f) { frac = f; return this; }

    @Override
    public void draw(Canvas c) {
        Rect b = getBounds();
        float size = Math.min(b.width(), b.height()) * frac;
        float s = size / 24f;
        c.save();
        c.translate(b.exactCenterX() - size / 2f, b.exactCenterY() - size / 2f);
        c.scale(s, s);
        IconView.draw(c, kind, color, p, path, rf);
        c.restore();
    }

    @Override public void setAlpha(int a) { }
    @Override public void setColorFilter(ColorFilter cf) { }
    @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
}
