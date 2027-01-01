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
        List<Node> kids;
        int dominant() { int b = 4; long m = -1; for (int i = 0; i < 5; i++) if (size[i] > m) { m = size[i]; b = i; } return total <= 0 ? 4 : b; }
    }

    private final Activity a;
    private final Host host;
    private final TextView title, crumb, status;
    private TextView diskText;
    private View usedBar, freeSpace;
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

        diskText = Theme.text(a, "", 12, Theme.TEXT, true);
        diskText.setPadding(Theme.dp(16), Theme.dp(2), Theme.dp(16), Theme.dp(3));
        col.addView(diskText, new LinearLayout.LayoutParams(-1, -2));
        LinearLayout diskBar = new LinearLayout(a);
        diskBar.setBackground(Theme.rounded(Theme.SURFACE3, 5));
        usedBar = new View(a);
        usedBar.setBackground(Theme.rounded(Theme.ACCENT, 5));
        freeSpace = new View(a);
        diskBar.addView(usedBar, new LinearLayout.LayoutParams(0, -1, 1f));
        diskBar.addView(freeSpace, new LinearLayout.LayoutParams(0, -1, 1f));
        LinearLayout.LayoutParams dbp = new LinearLayout.LayoutParams(-1, Theme.dp(9));
        dbp.setMargins(Theme.dp(16), 0, Theme.dp(16), Theme.dp(6));
        col.addView(diskBar, dbp);
        try {
            android.os.StatFs sf = new android.os.StatFs(Storage.primary().getPath());
            long total = sf.getTotalBytes(), free = sf.getAvailableBytes(), used = total - free;
            diskText.setText("Dolu " + Utils.size(used) + "  ·  Boş " + Utils.size(free) + " (%" + Math.round(free * 100f / Math.max(1, total)) + ")  ·  Toplam " + Utils.size(total));
            ((LinearLayout.LayoutParams) usedBar.getLayoutParams()).weight = Math.max(0.001f, used);
            ((LinearLayout.LayoutParams) freeSpace.getLayoutParams()).weight = Math.max(0.001f, free);
        } catch (Throwable ignored) { diskText.setVisibility(View.GONE); diskBar.setVisibility(View.GONE); }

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
            final int[] budget = {500000};
            long lastPost = 0;
            for (File f : l) {
                if (gen != my) return;
                Node n = scan(f, 0, budget, my);
                if (n == null) return;
                acc.add(n);
                long now = System.currentTimeMillis();
                if (now - lastPost > 300) {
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

    private static final int MAXD = 2;   // kök altında kaç kademe ayrıntı tutulsun

    /** Klasörü tarar; ilk kademelerde çocukları da (en büyük 28'i) saklar, derindekileri toplar. */
    private static Node scan(File f, int depth, int[] budget, int my) {
        Node n = new Node();
        n.name = f.getName(); n.f = f; n.dir = f.isDirectory(); n.done = true;
        if (!n.dir) { long len = f.length(); n.files = 1; n.total = len; n.size[group(f)] = len; return n; }
        if (depth >= MAXD) { walk(f, n, budget, my); return n; }
        File[] l = f.listFiles();
        if (l == null) return n;
        List<Node> kids = new ArrayList<>();
        for (File c : l) {
            if (budget[0]-- <= 0) break;
            Node k = scan(c, depth + 1, budget, my);
            n.total += k.total; n.files += k.files;
            for (int g = 0; g < 5; g++) n.size[g] += k.size[g];
            kids.add(k);
        }
        Collections.sort(kids, new Comparator<Node>() { @Override public int compare(Node x, Node y) { return Long.compare(y.total, x.total); } });
        if (kids.size() > 28) {
            Node o = new Node();
            o.other = true; o.f = f; o.name = "Diğer (" + (kids.size() - 28) + ")"; o.done = true;
            for (int i = 28; i < kids.size(); i++) { Node k = kids.get(i); o.total += k.total; o.files += k.files; for (int g = 0; g < 5; g++) o.size[g] += k.size[g]; }
            kids = new ArrayList<>(kids.subList(0, 28));
            kids.add(o);
        }
        n.kids = kids;
        return n;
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
            String t = GN[i] + (i == 0 ? " (mp3·flac·wav·aif)" : "") + "  " + Utils.size(sum[i]) + (tot > 0 ? "  ·  %" + Math.round(sum[i] * 100f / tot) : "");
            TextView tv = Theme.text(a, t, 12, Theme.TEXT, true);
            tv.setPadding(Theme.dp(10), Theme.dp(6), Theme.dp(10), Theme.dp(6));
            tv.setBackground(Theme.rounded((GC[i] & 0x00FFFFFF) | 0x38000000, 14));
            tv.setCompoundDrawablePadding(Theme.dp(6));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
            lp.rightMargin = Theme.dp(6);
            chips.addView(tv, lp);
        }
        status.setText((done ? "" : "Taranıyor…  ") + "Toplam " + Utils.size(tot) + "  ·  " + files + " dosya  ·  dokun: içine gir  ·  uzun bas: klasörü aç");
        map.setNodes(nodes);
    }

    // ------------------------------------------------------------ çizim

    private static final class Tile { Node n; RectF r = new RectF(); int level; boolean parent; }

    private final class MapView extends View {
        private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG), tp = new Paint(Paint.ANTI_ALIAS_FLAG), sp = new Paint(Paint.ANTI_ALIAS_FLAG), st = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final List<Node> top = new ArrayList<>();
        private final List<Tile> tiles = new ArrayList<>();
        private float downX, downY;
        private boolean longDone;
        private final Runnable longRun = new Runnable() {
            @Override public void run() {
                for (int i = tiles.size() - 1; i >= 0; i--) {
                    if (!tiles.get(i).r.contains(downX, downY)) continue;
                    Node n = tiles.get(i).n;
                    File t = n.f == null ? null : (n.dir || n.other ? n.f : n.f.getParentFile());
                    if (t != null) {
                        longDone = true;
                        performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS);
                        host.openFolder(t);
                    }
                    break;
                }
            }
        };

        MapView(Context c) {
            super(c);
            tp.setColor(Color.WHITE);
            tp.setTextSize(Theme.dp(12.5f));
            tp.setFakeBoldText(true);
            tp.setShadowLayer(Theme.dp(2), 0, Theme.dp(0.7f), 0xDD000000);
            sp.setColor(0xF2FFFFFF);
            sp.setTextSize(Theme.dp(11));
            sp.setShadowLayer(Theme.dp(2), 0, Theme.dp(0.7f), 0xDD000000);
            st.setStyle(Paint.Style.STROKE);
            st.setStrokeWidth(Theme.dp(1));
            st.setColor(0x66FFFFFF);
        }

        void setNodes(List<Node> all) {
            List<Node> s = new ArrayList<>();
            for (Node n : all) if (n.total > 0) s.add(n);
            Collections.sort(s, new Comparator<Node>() { @Override public int compare(Node x, Node y) { return Long.compare(y.total, x.total); } });
            top.clear();
            int max = 28;
            for (int i = 0; i < s.size() && i < max; i++) top.add(s.get(i));
            if (s.size() > max) {
                Node o = new Node();
                o.other = true; o.f = cur(); o.name = "Diğer (" + (s.size() - max) + ")"; o.done = true;
                for (int i = max; i < s.size(); i++) { o.total += s.get(i).total; o.files += s.get(i).files; for (int g = 0; g < 5; g++) o.size[g] += s.get(i).size[g]; }
                top.add(o);
            }
            relayout();
            invalidate();
        }

        @Override protected void onSizeChanged(int w, int hh, int ow, int oh) { relayout(); }

        private void relayout() {
            tiles.clear();
            if (top.isEmpty() || getWidth() <= 0 || getHeight() <= 0) return;
            layoutList(top, new RectF(0, 0, getWidth(), getHeight()), 1);
        }

        /** Çocukları dikdörtgene yerleştirir; yeterince büyük klasörlerin içine bir kademe daha iner. */
        private void layoutList(List<Node> list, RectF area, int level) {
            int n = list.size();
            if (n == 0) return;
            double total = 0;
            for (Node x : list) total += Math.max(1, x.total);
            float W = area.width(), H = area.height();
            float[] ar = new float[n];
            for (int i = 0; i < n; i++) ar[i] = (float) (Math.max(1, list.get(i).total) / total * W * H);
            RectF[] out = new RectF[n];
            float x = area.left, y = area.top, w = W, hh = H;
            int i = 0;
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
            for (int k = 0; k < n; k++) {
                Node nd = list.get(k);
                RectF r = out[k];
                if (r == null || r.width() < 3 || r.height() < 3) continue;
                Tile t = new Tile();
                t.n = nd; t.r.set(r); t.level = level;
                boolean canNest = nd.dir && nd.kids != null && !nd.kids.isEmpty() && level < 3
                        && r.width() > Theme.dp(84) && r.height() > Theme.dp(64);
                t.parent = canNest;
                tiles.add(t);
                if (canNest) {
                    float pad = Theme.dp(2.5f), head = Theme.dp(19);
                    RectF inner = new RectF(r.left + pad, r.top + head, r.right - pad, r.bottom - pad);
                    layoutList(nd.kids, inner, level + 1);
                }
            }
        }

        private int color(Node n, int level) {
            int c = n.other ? 0xFF607080 : GC[n.dominant()];
            return c;
        }

        private String fit(String s, float avail) {
            int cut = tp.breakText(s, true, avail, null);
            if (cut >= s.length()) return s;
            return cut > 1 ? s.substring(0, cut - 1) + "…" : "";
        }

        @Override protected void onDraw(Canvas c) {
            float gap = Theme.dp(1);
            if (tiles.isEmpty()) {
                tp.setShadowLayer(0, 0, 0, 0);
                tp.setColor(Theme.TEXT3);
                String m = "Burada gösterecek dosya yok";
                c.drawText(m, (getWidth() - tp.measureText(m)) / 2f, getHeight() / 2f, tp);
                tp.setColor(Color.WHITE);
                tp.setShadowLayer(Theme.dp(2), 0, Theme.dp(0.7f), 0xDD000000);
                return;
            }
            for (Tile t : tiles) {
                Node n = t.n;
                RectF q = new RectF(t.r.left + gap, t.r.top + gap, t.r.right - gap, t.r.bottom - gap);
                if (q.width() < 2 || q.height() < 2) continue;
                int base = color(n, t.level);
                float rad = t.level == 1 ? Theme.dp(6) : Theme.dp(4);
                // üst kademe koyu, alt kademeler daha açık: iç içe yapı ayırt edilir
                float mul = t.level == 1 ? 0.62f : t.level == 2 ? 0.82f : 1f;
                int col = Color.rgb((int) (Color.red(base) * mul), (int) (Color.green(base) * mul), (int) (Color.blue(base) * mul));
                fill.setColor(col);
                fill.setAlpha(n.dir || n.other ? 255 : 225);
                c.drawRoundRect(q, rad, rad, fill);
                if (t.parent) c.drawRoundRect(q, rad, rad, st);
                float availW = q.width() - Theme.dp(10);
                if (t.parent) {
                    String nm = fit("▾ " + n.name, availW - sp.measureText(Utils.size(n.total)) - Theme.dp(6));
                    if (!nm.isEmpty()) {
                        c.drawText(nm, q.left + Theme.dp(5), q.top + Theme.dp(14), tp);
                        String sz = Utils.size(n.total);
                        c.drawText(sz, q.right - Theme.dp(5) - sp.measureText(sz), q.top + Theme.dp(14), sp);
                    }
                } else if (q.width() > Theme.dp(50) && q.height() > Theme.dp(30)) {
                    c.save();
                    c.clipRect(q);
                    String nm = fit((n.dir ? "▸ " : "") + n.name, availW);
                    if (!nm.isEmpty()) {
                        c.drawText(nm, q.left + Theme.dp(5), q.top + Theme.dp(15), tp);
                        if (q.height() > Theme.dp(46)) c.drawText(Utils.size(n.total), q.left + Theme.dp(5), q.top + Theme.dp(30), sp);
                    }
                    c.restore();
                }
            }
        }

        @Override public boolean onTouchEvent(MotionEvent e) {
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    downX = e.getX(); downY = e.getY(); longDone = false;
                    removeCallbacks(longRun);
                    postDelayed(longRun, android.view.ViewConfiguration.getLongPressTimeout());
                    return true;
                case MotionEvent.ACTION_MOVE:
                    if (Math.abs(e.getX() - downX) > Theme.dp(12) || Math.abs(e.getY() - downY) > Theme.dp(12)) removeCallbacks(longRun);
                    return true;
                case MotionEvent.ACTION_CANCEL:
                    removeCallbacks(longRun);
                    return true;
                case MotionEvent.ACTION_UP:
                    removeCallbacks(longRun);
                    if (longDone) return true;
                    if (Math.abs(e.getX() - downX) < Theme.dp(12) && Math.abs(e.getY() - downY) < Theme.dp(12)) {
                        for (int i = tiles.size() - 1; i >= 0; i--) {   // en içteki (en derin) kutu önce
                            if (tiles.get(i).r.contains(e.getX(), e.getY())) { drill(tiles.get(i).n); break; }
                        }
                    }
                    return true;
                default: return true;
            }
        }
    }
}
