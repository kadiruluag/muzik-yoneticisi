package com.muzikyoneticisi;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.RectF;
import android.view.View;
import java.io.File;
import java.util.ArrayList;
import java.util.List;

/**
 * Çalma listesinin otomatik kapağı: listedeki en çok çalınan 4 şarkının albüm resmi 2×2 kolaj olur.
 * 4'e ulaşılamazsa ilk bulunan tek kapak tam görünür; hiç kapak yoksa nota simgesi.
 */
public final class PlaylistCover extends View {
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Path clip = new Path();
    private final Rect src = new Rect();
    private final RectF rf = new RectF();
    private final float radius;
    private Bitmap[] bm = new Bitmap[4];
    private int count;
    private boolean loaded;
    private final IconDrawable note = new IconDrawable(IconView.NOTE, Theme.TEXT3);

    public PlaylistCover(Context c, List<String> paths, float radiusDp) {
        super(c);
        radius = Theme.dp(radiusDp);
        setBackground(null);
        load(paths);
    }

    /** Listedeki şarkıları çalınma sayısına göre (eşitlikte liste sırasına göre) sıralar. */
    private static List<File> pick(List<String> paths) {
        final List<String> s = new ArrayList<>(paths);
        final java.util.Map<String, Integer> idx = new java.util.HashMap<>();
        for (int i = 0; i < s.size(); i++) if (!idx.containsKey(s.get(i))) idx.put(s.get(i), i);
        java.util.Collections.sort(s, (x, y) -> {
            int d = Stats.count(y) - Stats.count(x);
            return d != 0 ? d : idx.get(x) - idx.get(y);
        });
        List<File> out = new ArrayList<>();
        java.util.HashSet<String> seen = new java.util.HashSet<>();
        for (String k : s) if (seen.add(k)) { File f = new File(k); if (f.exists()) out.add(f); }
        return out;
    }

    private void load(List<String> paths) {
        final List<File> cand = pick(paths);
        if (cand.isEmpty()) { loaded = true; return; }
        final int[] cursor = {0};
        final List<Bitmap> got = new ArrayList<>();
        final java.util.HashSet<Integer> seenImg = new java.util.HashSet<>();
        final Runnable[] step = new Runnable[1];
        step[0] = () -> {
            if (got.size() >= 4 || cursor[0] >= cand.size() || cursor[0] >= 24) { finish(got); return; }
            File f = cand.get(cursor[0]++);
            Thumbs.get().loadAudio(f, (m, cover) -> {
                if (cover != null) {
                    int sig = cover.getWidth() * 31 + cover.getHeight() * 17 + cover.getPixel(cover.getWidth() / 2, cover.getHeight() / 2);
                    if (seenImg.add(sig)) got.add(cover);   // aynı albümün tekrarı kolajı doldurmasın
                }
                step[0].run();
            });
        };
        step[0].run();
    }

    private void finish(List<Bitmap> got) {
        loaded = true;
        count = got.size() >= 4 ? 4 : (got.isEmpty() ? 0 : 1);
        for (int i = 0; i < count; i++) bm[i] = got.get(i);
        invalidate();
    }

    @Override protected void onDraw(Canvas cv) {
        float w = getWidth(), h = getHeight();
        if (w <= 0) return;
        clip.reset();
        clip.addRoundRect(0, 0, w, h, radius, radius, Path.Direction.CW);
        cv.save();
        cv.clipPath(clip);
        cv.drawColor(Theme.SURFACE3);
        if (count == 4) {
            float hw = w / 2f, hh = h / 2f;
            for (int i = 0; i < 4; i++) cell(cv, bm[i], (i % 2) * hw, (i / 2) * hh, hw, hh);
        } else if (count == 1) {
            cell(cv, bm[0], 0, 0, w, h);
        } else if (loaded) {
            int s = (int) (Math.min(w, h) * 0.5f);
            note.setBounds((int) (w / 2 - s / 2), (int) (h / 2 - s / 2), (int) (w / 2 + s / 2), (int) (h / 2 + s / 2));
            note.draw(cv);
        }
        cv.restore();
    }

    private void cell(Canvas cv, Bitmap b, float x, float y, float cw, float ch) {
        if (b == null) return;
        float bw = b.getWidth(), bh = b.getHeight();
        float sc = Math.max(cw / bw, ch / bh);
        float sw = cw / sc, sh = ch / sc;
        src.set((int) ((bw - sw) / 2), (int) ((bh - sh) / 2), (int) ((bw + sw) / 2), (int) ((bh + sh) / 2));
        rf.set(x, y, x + cw, y + ch);
        cv.drawBitmap(b, src, rf, p);
    }
}
