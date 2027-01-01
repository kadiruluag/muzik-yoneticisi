package com.muzikyoneticisi;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.view.View;

/** Vektör simgeleri, kod ile çizilir (24x24 koordinat sistemi). */
public class IconView extends View {
    public static final int BACK = 1, MENU = 2, SEARCH = 3, MORE = 4, DOTS_H = 63, SONGS = 64, CLOCK_ADD = 65, CLOCK_PLAY = 66, FLAME = 67, BLOCK = 68, YT_SEARCH = 69, CHECK = 5, CLOSE = 6, FOLDER = 7, FILE = 8,
            NOTE = 9, IMAGE = 10, VIDEO = 11, ARCHIVE = 12, PLAY = 13, PAUSE = 14, NEXT = 15, PREV = 16, COPY = 17,
            MOVE = 18, TRASH = 19, EDIT = 20, SHARE = 21, STAR = 22, TAG = 23, GLOBE = 24, SORT = 25, HOME = 26,
            FOLDER_PLUS = 27, REFRESH = 28, INFO = 29, DOWNLOAD = 30, PHONE = 31, SDCARD = 32, SWAP = 33,
            SELECT_ALL = 34, UP = 35, CHEVRON = 36, PLUS = 37, CLOCK = 38, BOOKMARK = 39, REWIND = 40, FORWARD = 41,
            PASTE = 42, APK = 43, TEXTFILE = 44, WAND = 45, SKIP_BACK = 46, SKIP_FWD = 47, EYE = 48, STOP = 49,
            VOLUME = 50, LIST = 51, SHUFFLE = 52, REPEAT = 53, EQ = 54, GEAR = 55, SCISSORS = 56, PALETTE = 57, BIN_CLEAR = 58, HEART = 59, HEART_FILL = 60, YOUTUBE = 61, TAG_EDIT = 62,
            SPEED = 70, LYRICS = 71, PULSE = 72, BASS = 73, CROSSFADE = 74, GAPLESS = 75, LOCK = 76, UNLOCK = 77, MP3_CUT = 78,
            FOLDER2 = 79, FOLDER2_MUSIC = 80, FOLDER2_PHOTO = 81, FOLDER2_DOC = 82, MAP = 83, FOLDER2_EBOOK = 84;

    private int kind;
    private int color = Theme.TEXT;
    private boolean filled;
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private final RectF rf = new RectF();

    public IconView(Context c, int kind) {
        this(c, kind, Theme.TEXT);
    }

    public IconView(Context c, int kind, int color) {
        super(c);
        this.kind = kind;
        this.color = color;
    }

    public IconView set(int kind) { this.kind = kind; invalidate(); return this; }
    @Override protected void onAttachedToWindow() { super.onAttachedToWindow(); BassFx.register(this); }

    @Override protected void onDetachedFromWindow() { BassFx.unregister(this); super.onDetachedFromWindow(); }

    public IconView tint(int color) { this.color = color; invalidate(); return this; }

    @Override
    protected void onDraw(Canvas c) {
        float s = Math.min(getWidth(), getHeight()) / 24f;
        c.save();
        c.translate((getWidth() - 24 * s) / 2f, (getHeight() - 24 * s) / 2f);
        c.scale(s, s);
        draw(c, kind, color, p, path, rf);
        c.restore();
    }

    private static void line(Canvas c, Paint p, float a, float b, float x, float y) { c.drawLine(a, b, x, y, p); }

    private static void poly(Canvas c, Paint p, Path path, boolean close, float... pts) {
        path.reset();
        path.moveTo(pts[0], pts[1]);
        for (int i = 2; i < pts.length; i += 2) path.lineTo(pts[i], pts[i + 1]);
        if (close) path.close();
        c.drawPath(path, p);
    }

    /** Dışarıdan da kullanılabilir (ör. dosya satırı karoları). */
    /** Yuvarlak oklu ±10 sn simgesi: açık daire ve dolu ok ucu. */
    private static void skipIcon(Canvas c, Paint p, Path path, RectF rf, boolean back) {
        final float cx = 12f, cy = 12.7f, r = 8f;
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(2.1f);
        rf.set(cx - r, cy - r, cx + r, cy + r);
        float endDeg = back ? -62f : -118f;
        if (back) c.drawArc(rf, -118f, -302f, false, p);
        else c.drawArc(rf, -62f, 302f, false, p);
        double th = Math.toRadians(endDeg);
        float ex = cx + r * (float) Math.cos(th), ey = cy + r * (float) Math.sin(th);
        float dx = back ? (float) Math.sin(th) : (float) -Math.sin(th);
        float dy = back ? (float) -Math.cos(th) : (float) Math.cos(th);
        float nx = -dy, ny = dx;
        float tx = ex + dx * 3.4f, ty = ey + dy * 3.4f;
        float bx = ex - dx * 0.9f, by = ey - dy * 0.9f;
        p.setStyle(Paint.Style.FILL_AND_STROKE);
        p.setStrokeWidth(1.0f);
        poly(c, p, path, true, tx, ty, bx + nx * 3.4f, by + ny * 3.4f, bx - nx * 3.4f, by - ny * 3.4f);
        p.setStyle(Paint.Style.STROKE);
    }

    /** İki tonlu klasör (arka yüz koyu, ön yüz açık); sağ köşesinde içeriğe göre rozet. */
    private static void folder2(Canvas c, int kind, int front, Paint p, Path path, RectF rf) {
        int back = android.graphics.Color.rgb(
                (int) (android.graphics.Color.red(front) * 0.45f), (int) (android.graphics.Color.green(front) * 0.55f), (int) (android.graphics.Color.blue(front) * 0.62f));
        p.setStyle(Paint.Style.FILL);
        p.setColor(back);
        poly(c, p, path, true, 2, 6f, 3.2f, 4.4f, 7.4f, 4.4f, 8.6f, 4.9f, 9.7f, 6f, 20.8f, 6f, 22, 7.2f, 22, 19, 2, 19);
        p.setColor(front);
        rf.set(2, 7.2f, 22, 19.9f);
        c.drawRoundRect(rf, 1.6f, 1.6f, p);
        if (kind == FOLDER2) return;
        if (kind == FOLDER2_MUSIC) {
            p.setColor(0xFFAB47BC);
            c.drawCircle(17.2f, 14.6f, 4.4f, p);
            p.setColor(0xFFFFFFFF);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(1.1f);
            c.drawLine(18.3f, 11.6f, 18.3f, 15.8f, p);
            c.drawLine(18.3f, 11.6f, 19.9f, 12.4f, p);
            p.setStyle(Paint.Style.FILL);
            c.drawCircle(16.9f, 16f, 1.4f, p);
        } else if (kind == FOLDER2_EBOOK) {
            p.setColor(0xFFEF6C00);
            rf.set(5.4f, 13.2f, 21.6f, 18.8f); c.drawRoundRect(rf, 1.8f, 1.8f, p);
            p.setColor(0xFFFFFFFF);
            p.setTextSize(3.4f);
            p.setFakeBoldText(true);
            p.setTextAlign(Paint.Align.CENTER);
            float tw = p.measureText("E-KİTAP");
            if (tw > 14.6f) p.setTextSize(3.4f * 14.6f / tw);
            c.drawText("E-KİTAP", 13.5f, 17.1f, p);
            p.setFakeBoldText(false);
            p.setTextAlign(Paint.Align.LEFT);
        } else if (kind == FOLDER2_PHOTO) {
            p.setColor(0xFFFFFFFF);
            rf.set(12.2f, 9.6f, 21.8f, 18.9f); c.drawRoundRect(rf, 1.5f, 1.5f, p);
            p.setColor(0xFF4FC3F7);
            rf.set(13f, 10.4f, 21f, 18.1f); c.drawRoundRect(rf, 1f, 1f, p);
            p.setColor(0xFFFFCA28);
            c.drawCircle(18.8f, 12.6f, 1.2f, p);
            p.setColor(0xFF43A047);
            poly(c, p, path, true, 13f, 18.1f, 15.6f, 13.8f, 17.6f, 16.3f, 18.8f, 14.9f, 21f, 18.1f);
        } else {
            p.setColor(0xFFFFFFFF);
            poly(c, p, path, true, 13.2f, 9.6f, 18.4f, 9.6f, 20.8f, 12f, 20.8f, 18.9f, 13.2f, 18.9f);
            p.setColor(0xFFCFD8DC);
            poly(c, p, path, true, 18.4f, 9.6f, 18.4f, 12f, 20.8f, 12f);
            p.setColor(0xFF1E88E5);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(0.9f);
            c.drawLine(14.6f, 14f, 19.4f, 14f, p);
            c.drawLine(14.6f, 15.9f, 19.4f, 15.9f, p);
            c.drawLine(14.6f, 17.8f, 17.6f, 17.8f, p);
        }
    }

    public static void draw(Canvas c, int kind, int color, Paint p, Path path, RectF rf) {
        p.setColor(color);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(2f);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeJoin(Paint.Join.ROUND);
        switch (kind) {
            case BACK:
                line(c, p, 19, 12, 5, 12);
                poly(c, p, path, false, 12, 19, 5, 12, 12, 5);
                break;
            case UP:
                line(c, p, 12, 19, 12, 5);
                poly(c, p, path, false, 5, 12, 12, 5, 19, 12);
                break;
            case MENU:
                line(c, p, 4, 6, 20, 6); line(c, p, 4, 12, 20, 12); line(c, p, 4, 18, 20, 18);
                break;
            case SEARCH:
                c.drawCircle(11, 11, 7, p);
                line(c, p, 21, 21, 16.2f, 16.2f);
                break;
            case MORE:
                p.setStyle(Paint.Style.FILL);
                c.drawCircle(12, 5, 1.8f, p); c.drawCircle(12, 12, 1.8f, p); c.drawCircle(12, 19, 1.8f, p);
                break;
            case DOTS_H:
                p.setStyle(Paint.Style.FILL);
                c.drawCircle(5, 12, 1.9f, p); c.drawCircle(12, 12, 1.9f, p); c.drawCircle(19, 12, 1.9f, p);
                break;
            case SONGS:
                line(c, p, 7, 3, 17, 3); line(c, p, 5, 6.5f, 19, 6.5f);
                p.setStyle(Paint.Style.FILL);
                c.drawRoundRect(3, 10, 21, 21, 3, 3, p);
                p.setColor(0xFFFFFFFF);
                c.drawCircle(10, 17.5f, 1.7f, p);
                c.drawRect(11.2f, 12.5f, 12.4f, 17.5f, p);
                c.drawRect(11.2f, 12.5f, 15.5f, 13.8f, p);
                p.setColor(color);
                break;
            case CLOCK_ADD:
            case CLOCK_PLAY: {
                c.drawArc(5, 3, 21, 19, -60, 300, false, p);
                poly(c, p, path, false, 14, 7, 14, 11.5f, 17.5f, 13.5f);
                p.setStyle(Paint.Style.FILL);
                c.drawCircle(7, 17, 5, p);
                p.setColor(0xFFFFFFFF);
                if (kind == CLOCK_ADD) { p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(1.6f); line(c, p, 7, 14.5f, 7, 19.5f); line(c, p, 4.5f, 17, 9.5f, 17); }
                else { poly(c, p, path, true, 5.6f, 14.6f, 9.4f, 17, 5.6f, 19.4f); p.setStyle(Paint.Style.FILL); c.drawPath(path, p); }
                p.setColor(color);
                break;
            }
            case FLAME:
                path.reset();
                path.moveTo(12, 2.5f);
                path.cubicTo(12.5f, 6, 19, 8.5f, 19, 14.5f);
                path.cubicTo(19, 18.5f, 16, 21.5f, 12, 21.5f);
                path.cubicTo(8, 21.5f, 5, 18.5f, 5, 14.5f);
                path.cubicTo(5, 11.5f, 7, 9.5f, 8.5f, 8);
                path.cubicTo(8.8f, 10, 9.6f, 11, 10.6f, 11.2f);
                path.cubicTo(11.8f, 9, 11.5f, 5.5f, 12, 2.5f);
                c.drawPath(path, p);
                p.setStyle(Paint.Style.FILL);
                c.drawCircle(12, 16, 2.6f, p);
                break;
            case BLOCK:
                c.drawCircle(12, 12, 9, p);
                line(c, p, 5.8f, 5.8f, 18.2f, 18.2f);
                break;
            case CHECK:
                p.setStrokeWidth(2.6f);
                poly(c, p, path, false, 20, 6, 9, 17, 4, 12);
                break;
            case CLOSE:
                line(c, p, 18, 6, 6, 18); line(c, p, 6, 6, 18, 18);
                break;
            case FOLDER:
                p.setStyle(Paint.Style.FILL);
                poly(c, p, path, true, 2.5f, 5, 9.5f, 5, 11.5f, 7.5f, 21.5f, 7.5f, 21.5f, 19.5f, 2.5f, 19.5f);
                break;
            case FILE:
                poly(c, p, path, true, 6, 3, 14, 3, 19, 8, 19, 21, 6, 21);
                poly(c, p, path, false, 14, 3, 14, 8, 19, 8);
                break;
            case FOLDER2: case FOLDER2_MUSIC: case FOLDER2_PHOTO: case FOLDER2_DOC: case FOLDER2_EBOOK:
                folder2(c, kind, color, p, path, rf);
                break;
            case MAP: // kroki: dörtlü bölmeli harita
                rf.set(3, 3, 21, 21); c.drawRoundRect(rf, 2, 2, p);
                line(c, p, 12, 3, 12, 21); line(c, p, 3, 12, 12, 12); line(c, p, 12, 9, 21, 9); line(c, p, 16, 9, 16, 21);
                break;
            case TEXTFILE:
                poly(c, p, path, true, 6, 3, 14, 3, 19, 8, 19, 21, 6, 21);
                line(c, p, 9, 13, 16, 13); line(c, p, 9, 17, 16, 17);
                break;
            case NOTE:
                line(c, p, 9, 18, 9, 5); line(c, p, 9, 5, 20, 3); line(c, p, 20, 3, 20, 16);
                c.drawCircle(6, 18, 3, p); c.drawCircle(17, 16, 3, p);
                break;
            case IMAGE:
                rf.set(3, 3, 21, 21); c.drawRoundRect(rf, 3, 3, p);
                c.drawCircle(8.5f, 8.5f, 1.6f, p);
                poly(c, p, path, false, 21, 15, 16, 10, 5, 21);
                break;
            case VIDEO:
                rf.set(2.5f, 5, 16.5f, 19); c.drawRoundRect(rf, 2.5f, 2.5f, p);
                poly(c, p, path, true, 16.5f, 10.5f, 21.5f, 7.5f, 21.5f, 16.5f, 16.5f, 13.5f);
                break;
            case ARCHIVE:
                rf.set(3, 3, 21, 8); c.drawRoundRect(rf, 1.5f, 1.5f, p);
                poly(c, p, path, false, 5, 8, 5, 21, 19, 21, 19, 8);
                line(c, p, 10, 12.5f, 14, 12.5f);
                break;
            case APK:
                rf.set(5, 8, 19, 20); c.drawRoundRect(rf, 3, 3, p);
                line(c, p, 8, 5, 10, 8); line(c, p, 16, 5, 14, 8);
                p.setStyle(Paint.Style.FILL);
                c.drawCircle(9.5f, 13, 1.1f, p); c.drawCircle(14.5f, 13, 1.1f, p);
                break;
            case PLAY:
                p.setStyle(Paint.Style.FILL);
                poly(c, p, path, true, 7, 4, 20, 12, 7, 20);
                break;
            case PAUSE:
                p.setStyle(Paint.Style.FILL);
                rf.set(6, 4, 10, 20); c.drawRoundRect(rf, 1.2f, 1.2f, p);
                rf.set(14, 4, 18, 20); c.drawRoundRect(rf, 1.2f, 1.2f, p);
                break;
            case STOP:
                p.setStyle(Paint.Style.FILL);
                rf.set(6, 6, 18, 18); c.drawRoundRect(rf, 2, 2, p);
                break;
            case NEXT:
                p.setStyle(Paint.Style.FILL);
                poly(c, p, path, true, 5, 4.5f, 15, 12, 5, 19.5f);
                rf.set(17, 4.5f, 19.5f, 19.5f); c.drawRoundRect(rf, 1, 1, p);
                break;
            case PREV:
                p.setStyle(Paint.Style.FILL);
                poly(c, p, path, true, 19, 4.5f, 9, 12, 19, 19.5f);
                rf.set(4.5f, 4.5f, 7, 19.5f); c.drawRoundRect(rf, 1, 1, p);
                break;
            case REWIND:
                p.setStyle(Paint.Style.FILL_AND_STROKE);
                p.setStrokeWidth(1.6f);
                poly(c, p, path, true, 11.5f, 5, 2.5f, 12, 11.5f, 19);
                poly(c, p, path, true, 21.5f, 5, 12.5f, 12, 21.5f, 19);
                break;
            case FORWARD:
                p.setStyle(Paint.Style.FILL_AND_STROKE);
                p.setStrokeWidth(1.6f);
                poly(c, p, path, true, 12.5f, 5, 21.5f, 12, 12.5f, 19);
                poly(c, p, path, true, 2.5f, 5, 11.5f, 12, 2.5f, 19);
                break;
            case SKIP_BACK:
                skipIcon(c, p, path, rf, true);
                break;
            case SKIP_FWD:
                skipIcon(c, p, path, rf, false);
                break;
            case COPY:
                rf.set(9, 9, 21, 21); c.drawRoundRect(rf, 2.5f, 2.5f, p);
                poly(c, p, path, false, 5.5f, 15, 3, 15, 3, 3, 15, 3, 15, 5.5f);
                break;
            case PASTE:
                rf.set(5, 5, 19, 21); c.drawRoundRect(rf, 2.5f, 2.5f, p);
                rf.set(8.5f, 2.5f, 15.5f, 7); c.drawRoundRect(rf, 1.5f, 1.5f, p);
                break;
            case MOVE:
                line(c, p, 3, 12, 16, 12);
                poly(c, p, path, false, 10, 6, 16, 12, 10, 18);
                line(c, p, 21, 5, 21, 19);
                break;
            case TRASH:
                line(c, p, 3.5f, 6, 20.5f, 6);
                poly(c, p, path, false, 5.5f, 6, 6.5f, 21, 17.5f, 21, 18.5f, 6);
                line(c, p, 10, 10.5f, 10, 17); line(c, p, 14, 10.5f, 14, 17);
                poly(c, p, path, false, 9, 6, 9, 3, 15, 3, 15, 6);
                break;
            case EDIT:
                poly(c, p, path, true, 16, 4, 20, 8, 8, 20, 3, 21, 4, 16);
                break;
            case SHARE:
                c.drawCircle(18, 5, 3, p); c.drawCircle(6, 12, 3, p); c.drawCircle(18, 19, 3, p);
                line(c, p, 8.6f, 13.5f, 15.4f, 17.5f); line(c, p, 15.4f, 6.5f, 8.6f, 10.5f);
                break;
            case STAR: {
                path.reset();
                for (int i = 0; i < 10; i++) {
                    double a = -Math.PI / 2 + i * Math.PI / 5;
                    float r = (i % 2 == 0) ? 9.5f : 4.2f;
                    float x = 12 + (float) Math.cos(a) * r, y = 12.5f + (float) Math.sin(a) * r;
                    if (i == 0) path.moveTo(x, y); else path.lineTo(x, y);
                }
                path.close();
                c.drawPath(path, p);
                break;
            }
            case MP3_CUT: { // kalın "MP3 / CUT" yazısı
                p.setStyle(Paint.Style.FILL);
                p.setTypeface(android.graphics.Typeface.create(android.graphics.Typeface.DEFAULT, android.graphics.Typeface.BOLD));
                p.setTextAlign(Paint.Align.CENTER);
                p.setTextSize(10.8f);
                p.setFakeBoldText(true);
                c.drawText("MP3", 12, 10.4f, p);
                c.drawText("CUT", 12, 21.2f, p);
                p.setFakeBoldText(false);
                p.setTypeface(null);
                p.setTextAlign(Paint.Align.LEFT);
                p.setStyle(Paint.Style.STROKE);
                break;
            }
            case TAG_EDIT: { // kalın "MP3 / TAG" yazısı
                p.setStyle(Paint.Style.FILL);
                p.setTypeface(android.graphics.Typeface.create(android.graphics.Typeface.DEFAULT, android.graphics.Typeface.BOLD));
                p.setTextAlign(Paint.Align.CENTER);
                p.setTextSize(10.8f);
                p.setFakeBoldText(true);
                c.drawText("MP3", 12, 10.4f, p);
                c.drawText("TAG", 12, 21.2f, p);
                p.setFakeBoldText(false);
                p.setTypeface(null);
                p.setTextAlign(Paint.Align.LEFT);
                p.setStyle(Paint.Style.STROKE);
                break;
            }
            case YOUTUBE: {
                RectF yr = new RectF(2.5f, 5.5f, 21.5f, 18.5f);
                c.drawRoundRect(yr, 4.5f, 4.5f, p);
                p.setStyle(Paint.Style.FILL);
                path.reset();
                path.moveTo(10, 9.2f); path.lineTo(15.4f, 12); path.lineTo(10, 14.8f); path.close();
                c.drawPath(path, p);
                break;
            }
            case YT_SEARCH: {
                c.drawRoundRect(new RectF(1.5f, 3.5f, 16.5f, 14.5f), 3.8f, 3.8f, p);
                p.setStyle(Paint.Style.FILL);
                path.reset();
                path.moveTo(7.2f, 6.2f); path.lineTo(11.8f, 9f); path.lineTo(7.2f, 11.8f); path.close();
                c.drawPath(path, p);
                p.setStyle(Paint.Style.STROKE);
                c.drawCircle(16.6f, 15.6f, 4f, p);
                line(c, p, 19.6f, 18.8f, 22.6f, 22f);
                break;
            }
            case HEART:
            case HEART_FILL:
                path.reset();
                path.moveTo(12, 21);
                path.cubicTo(5, 15.5f, 2.5f, 11.5f, 2.5f, 8.2f);
                path.cubicTo(2.5f, 5.3f, 4.8f, 3.5f, 7.2f, 3.5f);
                path.cubicTo(9.2f, 3.5f, 11, 4.6f, 12, 6.4f);
                path.cubicTo(13, 4.6f, 14.8f, 3.5f, 16.8f, 3.5f);
                path.cubicTo(19.2f, 3.5f, 21.5f, 5.3f, 21.5f, 8.2f);
                path.cubicTo(21.5f, 11.5f, 19, 15.5f, 12, 21);
                path.close();
                if (kind == HEART_FILL) p.setStyle(Paint.Style.FILL_AND_STROKE);
                c.drawPath(path, p);
                break;
            case BOOKMARK:
                poly(c, p, path, true, 6.5f, 3, 17.5f, 3, 17.5f, 21, 12, 16.5f, 6.5f, 21);
                break;
            case TAG:
                poly(c, p, path, true, 3, 3, 11.5f, 3, 21, 12.5f, 12.5f, 21, 3, 11.5f);
                p.setStyle(Paint.Style.FILL);
                c.drawCircle(7.5f, 7.5f, 1.5f, p);
                break;
            case GLOBE:
                c.drawCircle(12, 12, 9, p);
                line(c, p, 3, 12, 21, 12);
                rf.set(8, 3, 16, 21); c.drawOval(rf, p);
                break;
            case SORT:
                line(c, p, 4, 7, 20, 7); line(c, p, 4, 12, 15, 12); line(c, p, 4, 17, 10, 17);
                break;
            case LIST:
                line(c, p, 8, 6, 20, 6); line(c, p, 8, 12, 20, 12); line(c, p, 8, 18, 20, 18);
                p.setStyle(Paint.Style.FILL);
                c.drawCircle(4, 6, 1.3f, p); c.drawCircle(4, 12, 1.3f, p); c.drawCircle(4, 18, 1.3f, p);
                break;
            case HOME:
                poly(c, p, path, false, 3, 11, 12, 3, 21, 11);
                poly(c, p, path, false, 5.5f, 9.5f, 5.5f, 21, 18.5f, 21, 18.5f, 9.5f);
                break;
            case FOLDER_PLUS:
                poly(c, p, path, false, 21.5f, 12, 21.5f, 7.5f, 11.5f, 7.5f, 9.5f, 5, 2.5f, 5, 2.5f, 19.5f, 12, 19.5f);
                line(c, p, 18, 14, 18, 22); line(c, p, 14, 18, 22, 18);
                break;
            case PLUS:
                line(c, p, 12, 5, 12, 19); line(c, p, 5, 12, 19, 12);
                break;
            case REFRESH:
                rf.set(4, 4, 20, 20);
                c.drawArc(rf, 30, 290, false, p);
                poly(c, p, path, false, 20, 3.5f, 20, 8.5f, 15, 8.5f);
                break;
            case INFO:
                c.drawCircle(12, 12, 9, p);
                line(c, p, 12, 11, 12, 17);
                p.setStyle(Paint.Style.FILL);
                c.drawCircle(12, 7.6f, 1.2f, p);
                break;
            case DOWNLOAD:
                line(c, p, 12, 4, 12, 15);
                poly(c, p, path, false, 7, 10.5f, 12, 15.5f, 17, 10.5f);
                poly(c, p, path, false, 4, 17, 4, 20, 20, 20, 20, 17);
                break;
            case PHONE:
                rf.set(7, 2.5f, 17, 21.5f); c.drawRoundRect(rf, 2.5f, 2.5f, p);
                line(c, p, 10.5f, 18.5f, 13.5f, 18.5f);
                break;
            case SDCARD:
                poly(c, p, path, true, 6, 3, 15, 3, 19, 7, 19, 21, 6, 21);
                line(c, p, 10, 6, 10, 9); line(c, p, 13, 6, 13, 9);
                break;
            case SWAP:
                line(c, p, 4, 8, 20, 8);
                poly(c, p, path, false, 16, 4, 20, 8, 16, 12);
                line(c, p, 20, 16, 4, 16);
                poly(c, p, path, false, 8, 12, 4, 16, 8, 20);
                break;
            case SELECT_ALL:
                rf.set(3.5f, 3.5f, 20.5f, 20.5f); c.drawRoundRect(rf, 3.5f, 3.5f, p);
                poly(c, p, path, false, 8, 12.5f, 11, 15.5f, 16.5f, 9);
                break;
            case CHEVRON:
                poly(c, p, path, false, 9, 5.5f, 15.5f, 12, 9, 18.5f);
                break;
            case CLOCK:
                c.drawCircle(12, 12, 9, p);
                poly(c, p, path, false, 12, 6.5f, 12, 12, 15.5f, 14);
                break;
            case GEAR:
                c.drawCircle(12, 12, 6.2f, p);
                c.drawCircle(12, 12, 2.4f, p);
                for (int i = 0; i < 8; i++) {
                    double a = Math.PI / 4 * i;
                    line(c, p, 12 + (float) Math.cos(a) * 6.2f, 12 + (float) Math.sin(a) * 6.2f, 12 + (float) Math.cos(a) * 9f, 12 + (float) Math.sin(a) * 9f);
                }
                break;
            case SCISSORS:
                c.drawCircle(6, 6.5f, 2.6f, p); c.drawCircle(6, 17.5f, 2.6f, p);
                line(c, p, 8, 8, 20, 18); line(c, p, 8, 16, 20, 6);
                break;
            case PALETTE:
                rf.set(3, 4, 21, 20); c.drawOval(rf, p);
                c.drawCircle(8, 11, 1.2f, p); c.drawCircle(12, 8, 1.2f, p); c.drawCircle(16, 11, 1.2f, p);
                break;
            case BIN_CLEAR:
                line(c, p, 3.5f, 6, 20.5f, 6);
                poly(c, p, path, false, 5.5f, 6, 6.5f, 21, 17.5f, 21, 18.5f, 6);
                poly(c, p, path, false, 9, 6, 9, 3, 15, 3, 15, 6);
                line(c, p, 9.5f, 11, 14.5f, 16); line(c, p, 14.5f, 11, 9.5f, 16);
                break;
            case WAND:
                line(c, p, 4, 20, 14, 10);
                line(c, p, 14, 4, 14, 7); line(c, p, 12.5f, 5.5f, 15.5f, 5.5f);
                line(c, p, 19, 9, 19, 12); line(c, p, 17.5f, 10.5f, 20.5f, 10.5f);
                line(c, p, 18, 3, 18, 3.1f);
                break;
            case EYE:
                rf.set(2, 6, 22, 18); c.drawOval(rf, p);
                c.drawCircle(12, 12, 3, p);
                break;
            case VOLUME:
                poly(c, p, path, true, 4, 9.5f, 8, 9.5f, 13, 5, 13, 19, 8, 14.5f, 4, 14.5f);
                rf.set(13, 8, 20, 16); c.drawArc(rf, -50, 100, false, p);
                break;
            case SHUFFLE:
                line(c, p, 4, 7, 9, 7); line(c, p, 9, 7, 15, 17); line(c, p, 15, 17, 19, 17);
                line(c, p, 4, 17, 9, 17); line(c, p, 9, 17, 15, 7); line(c, p, 15, 7, 19, 7);
                poly(c, p, path, false, 17, 4.5f, 20, 7, 17, 9.5f);
                poly(c, p, path, false, 17, 14.5f, 20, 17, 17, 19.5f);
                break;
            case REPEAT:
                poly(c, p, path, false, 5, 11, 5, 8.5f, 7.5f, 6, 19, 6);
                poly(c, p, path, false, 16, 3.5f, 19, 6, 16, 8.5f);
                poly(c, p, path, false, 19, 13, 19, 15.5f, 16.5f, 18, 5, 18);
                poly(c, p, path, false, 8, 15.5f, 5, 18, 8, 20.5f);
                break;
            case SPEED: // kadran + ibre
                rf.set(3, 4, 21, 22);
                c.drawArc(rf, 180, 180, false, p);
                line(c, p, 3, 13, 3, 20); line(c, p, 21, 13, 21, 20); line(c, p, 3, 20, 21, 20);
                line(c, p, 12, 20, 16.5f, 11);
                p.setStyle(Paint.Style.FILL); c.drawCircle(12, 20, 1.6f, p); p.setStyle(Paint.Style.STROKE);
                break;
            case LYRICS: // tırnak işareti + metin satırları
                line(c, p, 4, 6, 20, 6); line(c, p, 4, 11, 20, 11); line(c, p, 4, 16, 14, 16);
                p.setStyle(Paint.Style.FILL);
                c.drawCircle(17.5f, 18.5f, 1.8f, p);
                p.setStyle(Paint.Style.STROKE);
                poly(c, p, path, false, 19.3f, 18.5f, 18.6f, 21f);
                break;
            case PULSE: // titreşen dalga
                poly(c, p, path, false, 2, 12, 6, 12, 8.5f, 5, 12, 19, 15, 8, 17, 12, 22, 12);
                break;
            case BASS: // bas çubukları (eşitleyici)
                p.setStrokeWidth(3.2f);
                line(c, p, 5, 20, 5, 12); line(c, p, 10, 20, 10, 5); line(c, p, 15, 20, 15, 9); line(c, p, 20, 20, 20, 14);
                break;
            case CROSSFADE: // iç içe geçen iki daire
                c.drawCircle(9, 12, 6, p); c.drawCircle(15, 12, 6, p);
                break;
            case GAPLESS: // arası boşluksuz bağlanan iki blok
                rf.set(2.5f, 8, 11.5f, 16); c.drawRoundRect(rf, 2.5f, 2.5f, p);
                rf.set(12.5f, 8, 21.5f, 16); c.drawRoundRect(rf, 2.5f, 2.5f, p);
                line(c, p, 11.5f, 12, 12.5f, 12);
                break;
            case LOCK:
                rf.set(5, 11, 19, 21); c.drawRoundRect(rf, 3, 3, p);
                rf.set(8, 3, 16, 14); c.drawArc(rf, 180, 180, false, p);
                line(c, p, 8, 8.5f, 8, 11); line(c, p, 16, 8.5f, 16, 11);
                p.setStyle(Paint.Style.FILL); c.drawCircle(12, 16, 1.5f, p); p.setStyle(Paint.Style.STROKE);
                break;
            case UNLOCK:
                rf.set(5, 11, 19, 21); c.drawRoundRect(rf, 3, 3, p);
                rf.set(8, 3, 16, 14); c.drawArc(rf, 180, 180, false, p);
                line(c, p, 8, 8.5f, 8, 6.5f); line(c, p, 16, 8.5f, 16, 11);
                p.setStyle(Paint.Style.FILL); c.drawCircle(12, 16, 1.5f, p); p.setStyle(Paint.Style.STROKE);
                break;
            case EQ:
                line(c, p, 6, 4, 6, 20); line(c, p, 12, 4, 12, 20); line(c, p, 18, 4, 18, 20);
                p.setStyle(Paint.Style.FILL);
                c.drawCircle(6, 14, 2.4f, p); c.drawCircle(12, 8, 2.4f, p); c.drawCircle(18, 15, 2.4f, p);
                p.setStyle(Paint.Style.STROKE);
                break;
            default:
                break;
        }
    }
}
