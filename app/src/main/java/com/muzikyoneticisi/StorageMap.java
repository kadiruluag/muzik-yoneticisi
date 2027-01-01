package com.muzikyoneticisi;

import android.app.Activity;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Depolama kroki: klasörleri boyutlarıyla orantılı kutular olarak çizer; kutuya dokununca içine girer. */
public final class StorageMap extends FrameLayout {
    public interface Host { void close(); void openFolder(File dir); }

    static final String[] GN = {"Müzik", "Fotoğraf", "Video", "Belge", "Diğer"};
    static final int[] GC = {0xFFAB47BC, 0xFF43A047, 0xFFEF5350, 0xFF1E88E5, 0xFF78909C};
    /** Müzik: yalnızca bu dört biçim sayılır (mp3, flac, wav, aif/aiff). */
    private static final Set<String> MUSIC = new HashSet<>(java.util.Arrays.asList("mp3", "flac", "wav", "aif", "aiff"));

    static int group(File f) {
        String e = Utils.ext(f.getName());
        if (MUSIC.contains(e)) return 0;
        switch (Utils.kindOfName(f.getName())) {
            case Utils.K_IMAGE: return 1;
            case Utils.K_VIDEO: return 2;
            case Utils.K_TEXT: return 3;
            default: return 4;
        }
    }

    static final class Node {
        String name; File f; boolean dir; long total; long[] size = new long[5]; long files; boolean done; boolean other;
        int dominant() { int b = 4; long m = -1; for (int i = 0; i < 5; i++) if (size[i] > m) { m = size[i]; b = i; } return total <= 0 ? 4 : b; }
    }

    private final Activity a;
    private final Host host;
    private final TextView title, crumb, status;
    private final LinearLayout chips;
    private final MapView map;
    private final List<File> stack = new ArrayList<>();
    private final Map<String, List<Node>> cache = new HashMap<>();
    private final android.os.Handler h = new android.os.Handler(android.os.Looper.getMainLooper());
    private volatile int gen;
    private List<Node> nodes = new ArrayList<>();

    public StorageMap(Activity a, Host host) {
        super(a);
        this.a = a;
        this.host = host;
        setBackground(Theme.pageBg(a));
        setClickable(true);
        LinearLayout col = new LinearLayout(a);
        col.setOrientation(LinearLayout.VERTICAL);

        LinearLayout bar = new LinearLayout(a);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(Theme.dp(6), Theme.dp(8), Theme.dp(8), Theme.dp(2));
        FrameLayout back = new FrameLayout(a);
        back.setBackground(Theme.rippleCircle(0));
        back.addView(new IconView(a, IconView.BACK, Theme.TEXT), new FrameLayout.LayoutParams(Theme.dp(24), Theme.dp(24), Gravity.CENTER));
        back.setOnClickListener(v -> back());
        bar.addView(back, new LinearLayout.LayoutParams(Theme.dp(48), Theme.dp(48)));
        title = Theme.text(a, "Depolama haritası", 20, Theme.TEXT, true);
        LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(0, -2, 1f);
        tp.leftMargin = Theme.dp(6);
        bar.addView(title, tp);
        TextView open = Theme.text(a, "Dosyalarda aç", 13, Color.WHITE, true);
        open.setGravity(Gravity.CENTER);
        open.setPadding(Theme.dp(14), Theme.dp(8), Theme.dp(14), Theme.dp(8));
        open.setBackground(Theme.rounded(Theme.ACCENT, 18));
        open.setOnClickListener(v -> { File d = cur(); if (d != null) host.openFolder(d); });
        bar.addView(open, new LinearLayout.LayoutParams(-2, -2));
        col.addView(bar, new LinearLayout.LayoutParams(-1, -2));

        crumb = Theme.text(a, "", 12, Theme.TEXT2, false);
        crumb.setSingleLine(true);
        crumb.setEllipsize(android.text.TextUtils.TruncateAt.START);
        crumb.setPadding(Theme.dp(16), Theme.dp(2), Theme.dp(16), Theme.dp(4));
        col.addView(crumb, new LinearLayout.LayoutParams(-1, -2));

        HorizontalScrollView hs = new HorizontalScrollView(a);
        hs.setHorizontalScrollBarEnabled(false);
        chips = new LinearLayout(a);
        chips.setPadding(Theme.dp(12), Theme.dp(2), Theme.dp(12), Theme.dp(6));
        hs.addView(chips);
        col.addView(hs, new LinearLayout.LayoutParams(-1, -2));

        status = Theme.text(a, "", 12, Theme.TEXT3, false);
        status.setPadding(Theme.dp(16), 0, Theme.dp(16), Theme.dp(4));
        col.addView(status, new LinearLayout.LayoutParams(-1, -2));

        map = new MapView(a);
        LinearLayout.LayoutParams mp = new LinearLayout.LayoutParams(-1, 0, 1f);
        mp.setMargins(Theme.dp(8), 0, Theme.dp(8), Theme.dp(10));
        col.addView(map, mp);
        addView(col, new FrameLayout.LayoutParams(-1, -1));

        stack.add(Storage.primary());
        load();
    }

    private File cur() { return stack.isEmpty() ? null : stack.get(stack.size() - 1); }

    public void back() {
        if (stack.size() > 1) { stack.remove(stack.size() - 1); load(); }
        else host.close();
    }

    private void drill(Node n) {
        if (n.other) return;
        if (n.dir) { stack.add(n.f); load(); }
        else Utils.toast(a, n.name + "  ·  " + Utils.size(n.total));
    }

    private void load() {
        final File dir = cur();
        final int my = ++gen;
        String rel = dir.getAbsolutePath();
        String base = Storage.primary().getAbsolutePath();
        crumb.setText(rel.startsWith(base) ? "Dahili" + rel.substring(base.length()) : rel);
        List<Node> c = cache.get(dir.getAbsolutePath());
        if (c != null) { nodes = c; refresh(true); return; }
        nodes = new ArrayList<>();
        refresh(false);
        status.setText("Taranıyor…");
        final List<Node> acc = new ArrayList<>();
        new Thread(() -> {
            File[] l = dir.listFiles();
            if (l == null) l = new File[0];
            final int[] budget = {400000};
            long lastPost = 0;
            for (File f : l) {
                if (gen != my) return;
                Node n = new Node();
                n.name = f.getName(); n.f = f; n.dir = f.isDirectory();
                if (n.dir) walk(f, n, budget, my);
                else { long len = f.length(); n.files = 1; n.total = len; n.size[group(f)] = len; }
                n.done = true;
                acc.add(n);
                long now = System.currentTimeMillis();
                if (now - lastPost > 250) {
                    lastPost = now;
                    final List<Node> snap = new ArrayList<>(acc);
                    h.post(() -> { if (gen == my) { nodes = snap; refresh(false); } });
                }
            }
            final List<Node> fin = new ArrayList<>(acc);
            h.post(() -> {
                if (gen != my) return;
                cache.put(dir.getAbsolutePath(), fin);
                nodes = fin;
                refresh(true);
            });
        }, "storage-map").start();
    }

    private static void walk(File d, Node n, int[] budget, int my) {
        File[] l = d.listFiles();
        if (l == null) return;
        for (File f : l) {
            if (budget[0]-- <= 0) return;
            if (f.isDirectory()) walk(f, n, budget, my);
            else { long len = f.length(); n.files++; n.total += len; n.size[group(f)] += len; }
        }
    }

    private void refresh(boolean done) {
        long[] sum = new long[5];
        long tot = 0, files = 0;
        for (Node n : nodes) { for (int i = 0; i < 5; i++) sum[i] += n.size[i]; tot += n.total; files += n.files; }
        chips.removeAllViews();
        for (int i = 0; i < 5; i++) {
            if (sum[i] <= 0 && i != 0) continue;
            String t = GN[i] + (i == 0 ? " (mp3 · flac · wav · aif)" : "") + "  " + Utils.size(sum[i]);
            TextView tv = Theme.text(a, t, 12, Theme.TEXT, true);
            tv.setPadding(Theme.dp(10), Theme.dp(6), Theme.dp(10), Theme.dp(6));
            tv.setBackground(Theme.rounded((GC[i] & 0x00FFFFFF) | 0x38000000, 14));
            tv.setCompoundDrawablePadding(Theme.dp(6));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
            lp.rightMargin = Theme.dp(6);
            chips.addView(tv, lp);
        }
        status.setText((done ? "" : "Taranıyor…  ") + "Toplam " + Utils.size(tot) + "  ·  " + files + " dosya  ·  kutuya dokun: içine gir");
        map.setNodes(nodes);
    }

    // ------------------------------------------------------------ çizim

    private final class MapView extends View {
        private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG), tp = new Paint(Paint.ANTI_ALIAS_FLAG), sp = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final List<Node> shown = new ArrayList<>();
        private final List<RectF> rects = new ArrayList<>();
        private float downX, downY;

        MapView(Context c) {
            super(c);
            tp.setColor(Color.WHITE);
            tp.setTextSize(Theme.dp(13) * 1f);
            tp.setFakeBoldText(true);
            sp.setColor(0xCCFFFFFF);
            sp.setTextSize(Theme.dp(11));
        }

        void setNodes(List<Node> all) {
            List<Node> s = new ArrayList<>();
            for (Node n : all) if (n.total > 0) s.add(n);
            Collections.sort(s, new Comparator<Node>() { @Override public int compare(Node x, Node y) { return Long.compare(y.total, x.total); } });
            shown.clear();
            int max = 36;
            for (int i = 0; i < s.size() && i < max; i++) shown.add(s.get(i));
            if (s.size() > max) {
                Node o = new Node();
                o.other = true; o.name = "Diğer (" + (s.size() - max) + " öğe)";
                for (int i = max; i < s.size(); i++) { o.total += s.get(i).total; o.files += s.get(i).files; for (int g = 0; g < 5; g++) o.size[g] += s.get(i).size[g]; }
                shown.add(o);
            }
            layoutRects();
            invalidate();
        }

        @Override protected void onSizeChanged(int w, int hh, int ow, int oh) { layoutRects(); }

        private void layoutRects() {
            rects.clear();
            int n = shown.size();
            float W = getWidth(), H = getHeight();
            if (n == 0 || W <= 0 || H <= 0) return;
            double total = 0;
            for (Node x : shown) total += x.total;
            float[] ar = new float[n];
            for (int i = 0; i < n; i++) ar[i] = (float) (shown.get(i).total / total * W * H);
            float x = 0, y = 0, w = W, hh = H;
            int i = 0;
            RectF[] out = new RectF[n];
            while (i < n) {
                float side = Math.min(w, hh);
                int j = i;
                float sum = 0, best = Float.MAX_VALUE;
                while (j < n) {
                    float s2 = sum + ar[j];
                    float worst = Math.max(side * side * ar[i] / (s2 * s2), s2 * s2 / (side * side * Math.max(ar[j], 1e-3f)));
                    if (worst > best) break;
                    best = worst; sum = s2; j++;
                }
                if (j == i) j = i + 1;
                if (w >= hh) {
                    float cw = sum / hh, yy = y;
                    for (int k = i; k < j; k++) { float ch = ar[k] / cw; out[k] = new RectF(x, yy, x + cw, yy + ch); yy += ch; }
                    x += cw; w -= cw;
                } else {
                    float rh = sum / w, xx = x;
                    for (int k = i; k < j; k++) { float cw2 = ar[k] / rh; out[k] = new RectF(xx, y, xx + cw2, y + rh); xx += cw2; }
                    y += rh; hh -= rh;
                }
                i = j;
            }
            for (RectF r : out) rects.add(r);
        }

        @Override protected void onDraw(Canvas c) {
            float gap = Theme.dp(1.5f);
            if (shown.isEmpty()) {
                tp.setColor(Theme.TEXT3);
                String m = "Burada gösterecek dosya yok";
                c.drawText(m, (getWidth() - tp.measureText(m)) / 2f, getHeight() / 2f, tp);
                tp.setColor(Color.WHITE);
                return;
            }
            for (int i = 0; i < shown.size() && i < rects.size(); i++) {
                Node n = shown.get(i);
                RectF r = rects.get(i);
                RectF q = new RectF(r.left + gap, r.top + gap, r.right - gap, r.bottom - gap);
                if (q.width() < 2 || q.height() < 2) continue;
                fill.setColor(n.other ? 0xFF4B5563 : GC[n.dominant()]);
                fill.setAlpha(n.dir || n.other ? 235 : 190);
                c.drawRoundRect(q, Theme.dp(6), Theme.dp(6), fill);
                // alt şerit: kutunun içindeki tür dağılımı
                if (n.total > 0 && q.height() > Theme.dp(26) && q.width() > Theme.dp(20)) {
                    float sh = Theme.dp(4), xx = q.left + Theme.dp(4), wtot = q.width() - Theme.dp(8);
                    for (int g = 0; g < 5; g++) {
                        if (n.size[g] <= 0) continue;
                        float ww = wtot * n.size[g] / n.total;
                        fill.setColor(GC[g]); fill.setAlpha(255);
                        c.drawRect(xx, q.bottom - sh - Theme.dp(4), xx + ww, q.bottom - Theme.dp(4), fill);
                        xx += ww;
                    }
                }
                if (q.width() > Theme.dp(58) && q.height() > Theme.dp(36)) {
                    c.save();
                    c.clipRect(q.left + Theme.dp(4), q.top, q.right - Theme.dp(4), q.bottom);
                    String nm = (n.dir ? "▸ " : "") + n.name;
                    float avail = q.width() - Theme.dp(12);
                    int cut = tp.breakText(nm, true, avail, null);
                    if (cut < nm.length() && cut > 1) nm = nm.substring(0, cut - 1) + "…";
                    c.drawText(nm, q.left + Theme.dp(7), q.top + Theme.dp(18), tp);
                    if (q.height() > Theme.dp(52)) c.drawText(Utils.size(n.total), q.left + Theme.dp(7), q.top + Theme.dp(34), sp);
                    c.restore();
                }
            }
        }

        @Override public boolean onTouchEvent(MotionEvent e) {
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN: downX = e.getX(); downY = e.getY(); return true;
                case MotionEvent.ACTION_UP:
                    if (Math.abs(e.getX() - downX) < Theme.dp(12) && Math.abs(e.getY() - downY) < Theme.dp(12)) {
                        for (int i = 0; i < rects.size() && i < shown.size(); i++) {
                            if (rects.get(i).contains(e.getX(), e.getY())) { drill(shown.get(i)); break; }
                        }
                    }
                    return true;
                default: return true;
            }
        }
    }
}
