package com.muzikyoneticisi;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.app.Activity;
import android.graphics.Color;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewConfiguration;
import android.view.animation.DecelerateInterpolator;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Dosya menüsü: ekranın bir kenarına gömülü dikey simge çubuğu. Her simgenin hemen altında küçük bir yazı var.
 * Üstteki tutamacı yana sürükleyince çubuk karşı kenara geçer; bir simgeye uzun basıp sürükleyince sıra değişir (animasyonlu, bırakınca kaydolur).
 */
public final class DockMenu {
    private static DockMenu current;

    public static boolean dismissCurrent() {
        if (current == null) return false;
        current.dismiss();
        return true;
    }

    /** Seçim çubuğu: açıksa içeriğini yeniler (animasyonsuz), değilse kenardan kaydırarak açar. */
    public static void sync(Activity a, FrameLayout root, String info, List<Object[]> acts) {
        DockMenu d = current;
        boolean fresh = d == null || d.dismissed || d.root != root;
        if (fresh) d = new DockMenu(a, root, info);
        d.items.clear();
        for (Object[] o : acts) {
            d.add((Integer) o[0], (String) o[1], (String) o[2], (Boolean) o[4], (Runnable) o[3]);
            d.items.get(d.items.size() - 1).active = o.length > 5 && (Boolean) o[5];
        }
        d.info = info;
        StringBuilder sg = new StringBuilder();
        for (Object[] o : acts) sg.append(o[1]).append('|');
        boolean changed = !sg.toString().equals(d.sig);
        d.sig = sg.toString();
        if (fresh) d.show(); else { d.refresh(); if (changed) d.swapAnim(); }
    }

    /** Çubuğun yaslandığı görünüm (listenin üstü) ve kenar payı bildirimi: liste çubuğun altında kalmasın. */
    public static View anchor;
    /** Çubuğun üstten başlayacağı görünüm (mini oynatıcı görünürse o); yoksa anchor. */
    public static View topView;
    /** Mini çalar altta ise çubuk onun üstünde biter. */
    public static View bottomView;
    public static View barView;   // üst çubuk: yan panel bunun bittiği yerden başlar
    /** Tam ekran oynatıcı açıkken çubuk en üstten (oynatıcı alanıyla aynı hizadan) başlar, üstte boşluk kalmaz. */
    public static java.util.function.BooleanSupplier popupProbe;
    /** Kenar değişince çağrılır (true: sağ). Ana ekran buna göre soldaki / sağdaki klasör panelini açar. */

    public static boolean sideRight() { return !"left".equals(Prefs.get("dock_side", "right")); }

    /** 0 = çubuk sağda (1. panel), 1 = çubuk solda (2. panel); sayfa kaydırılırken ara değerler alır. */
    public static float posF = sideRight() ? 0f : 1f;
    /** Çubuğun kaydırmayla (ara değerlerle) konumlanması; ana ekran kenar paylarını buna göre ayarlar. */
    public static java.util.function.Consumer<Float> follow;
    /** Yana kaydırma hareketi: diğer panele geçir. */
    public static Runnable toggle;

    public static void setPos(float p) {
        posF = Math.max(0f, Math.min(1f, p));
        DockMenu d = current;
        if (d != null && !d.dismissed && d.panel != null) d.onPos();
        if (follow != null) follow.accept(posF);
    }

    public static void refit() {
        final DockMenu d = current;
        if (d == null || d.dismissed || d.root == null) return;
        d.root.post(() -> { if (!d.dismissed) d.fit(); });
    }
    private boolean lastRight = true;

    private void onPos() {
        applyPos();
        boolean r = right();
        if (r != lastRight) { lastRight = r; styleBg(); buildTabs(); }
    }

    private void applyPos() {
        int w = root.getWidth();
        if (w > 0) panel.setTranslationX(-posF * (w - panelW));
    }

    // ---- üstteki panel sekmeleri (klasör simgesi + yan yatık klasör adı)
    public static String[] tabNames = {"", ""};
    public static int tabActive;
    public static java.util.function.IntConsumer tabSel, tabLong;
    private LinearLayout tabBox;

    public static void renderTabs() {
        if (current != null && !current.dismissed) current.buildTabs();
    }

    private void buildTabs() {
        if (tabBox == null) return;
        tabBox.removeAllViews();
        // yalnızca o an seçili panelin klasörü: simge üstte, ad altta uzun uzun; dokununca diğer panele geçer
        final int idx = Math.max(0, Math.min(1, tabActive));
        LinearLayout c = new LinearLayout(act);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setGravity(Gravity.CENTER_HORIZONTAL);
        c.setPadding(0, Theme.dp(6), 0, Theme.dp(4));
        c.setBackground(Theme.rounded((Theme.ACCENT & 0x00FFFFFF) | 0x2E000000, 14));
        final boolean isList = tabNames[idx].startsWith("♫ ");
        final String tabTxt = isList ? tabNames[idx].substring(2) : tabNames[idx];
        c.addView(new IconView(act, isList ? IconView.LIST : IconView.FOLDER, Theme.ACCENT), new LinearLayout.LayoutParams(Theme.dp(20), Theme.dp(20)));
        FrameLayout h = new FrameLayout(act);
        TextView t = Theme.text(act, tabTxt, 11, Theme.TEXT, true);
        t.setSingleLine(true);
        t.setEllipsize(android.text.TextUtils.TruncateAt.END);
        t.setGravity(Gravity.CENTER);
        t.setRotation(right() ? 90f : -90f);   // solda: telefonu sağa çevirince, sağda: sola çevirince okunur
        // alan adın uzunluğu kadar: kısa ad kısa, uzun ad (en çok ~164 dp) uzun
        int len = Math.min(Theme.dp(164), Math.max(Theme.dp(28), Math.round(t.getPaint().measureText(tabTxt)) + Theme.dp(10)));
        h.addView(t, new FrameLayout.LayoutParams(len, Theme.dp(18), Gravity.CENTER));
        c.addView(h, new LinearLayout.LayoutParams(-1, len + Theme.dp(4)));
        c.setOnClickListener(v -> { if (tabSel != null) tabSel.accept(1 - idx); });
        c.setOnLongClickListener(v -> { if (tabLong != null) tabLong.accept(idx); return true; });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.setMargins(Theme.dp(3), 0, Theme.dp(3), 0);
        tabBox.addView(c, lp);
        // sekmenin altına yumuşak gölge: alttaki hücrelerden ayrılsın
        View sh = new View(act);
        sh.setBackground(new android.graphics.drawable.GradientDrawable(
                android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{0x55000000, 0x22000000, 0x00000000}));
        tabBox.addView(sh, new LinearLayout.LayoutParams(-1, Theme.dp(8)));
    }

    private String info = "";
    private TextView infoTv;

    private void sortItems() {
        final List<String> saved = savedOrder();
        ord = new ArrayList<>(items);
        Collections.sort(ord, (x, y) -> {
            int ix = saved.indexOf(x.key), iy = saved.indexOf(y.key);
            if (ix < 0) ix = 1000 + items.indexOf(x);
            if (iy < 0) iy = 1000 + items.indexOf(y);
            return ix - iy;
        });
    }

    private void fit() {
        // çubuk mini oynatıcının altından başlar (oynatıcı tam genişlik kalır); oynatıcı yoksa ilk görünen öğenin hizasından
        int top = anchor != null ? anchor.getTop() : Theme.dp(56);
        if (popupProbe != null && popupProbe.getAsBoolean() && anchor != null && anchor.getParent() instanceof android.view.ViewGroup) {
            top = ((android.view.ViewGroup) anchor.getParent()).getChildAt(0).getTop();
        } else if (topView != null && topView.getVisibility() == View.VISIBLE && topView.getHeight() > 0) {
            top = topView.getBottom();
        } else if (anchor != null && anchor.getParent() instanceof android.view.ViewGroup) {
            android.view.ViewGroup g = (android.view.ViewGroup) anchor.getParent();
            for (int i = 0; i < g.getChildCount(); i++) {
                View c = g.getChildAt(i);
                if (c.getVisibility() == View.VISIBLE && c.getHeight() > 0) { top = c.getTop(); break; }
            }
        }
        boolean popupUp = popupProbe != null && popupProbe.getAsBoolean();
        if (!popupUp && barView != null && barView.getParent() != null && barView.getVisibility() == View.VISIBLE && barView.getHeight() > 0) top = Math.max(top, barView.getBottom());
        FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) panel.getLayoutParams();
        lp.topMargin = top;
        int bottomEdge = root.getHeight();
        if (bottomView != null && bottomView.getParent() != null && bottomView.getVisibility() == View.VISIBLE && bottomView.getHeight() > 0) bottomEdge = bottomView.getTop();
        lp.height = Math.max(Theme.dp(160), bottomEdge - top);
        panel.setLayoutParams(lp);
        applyPos();
        infoTv.setText(info);
    }

    private String sig = "";

    /** Düğme takımı değişince (klasör ↔ liste) hücreler aşağıdan kayarak belirir. */
    private void swapAnim() {
        if (sv == null) return;
        sv.animate().cancel();
        sv.setAlpha(0f);
        sv.setTranslationY(Theme.dp(18));
        sv.animate().alpha(1f).translationY(0).setDuration(Anim.dur(260)).start();
    }

    private void refresh() {
        sortItems();
        int sy = sv.getScrollY();
        buildCells();
        sv.scrollTo(0, sy);
        fit();
    }

    private static final class Item {
        String key, label;
        int icon, color;
        Runnable r;
        View cell;
        boolean active;
    }

    private static final int LIFT_MS = 1500;      // sıralamak için uzun basma süresi
    private static final Map<String, String> SHORT = new HashMap<>();
    static {
        SHORT.put("Klasörü aç", "Aç");
        SHORT.put("Aç", "Aç");
        SHORT.put("Çal", "Çal");
        SHORT.put("Seç (çoklu seçim)", "Seç");
        SHORT.put("Kalıcı olarak sil", "Sil");
        SHORT.put("Çöp kutusuna at", "Çöp");
        SHORT.put("Panoya kopyala", "Kopyala");
        SHORT.put("Panoya kes (taşımak için)", "Kes");
        SHORT.put("Klasöre kopyala…", "Klasöre kopya");
        SHORT.put("Klasöre taşı…", "Klasöre taşı");
        SHORT.put("Yeniden adlandır", "Yeniden ad");
        SHORT.put("Dosya adını kopyala", "Adı kopyala");
        SHORT.put("YouTube’da ara", "YouTube");
        SHORT.put("Görselleştirici şablonu olarak ekle", "Şablon");
        SHORT.put("Favorilerden çıkar", "Favori");
        SHORT.put("Favorilere ekle", "Favori");
        SHORT.put("Çalma listesine ekle…", "Listeye ekle");
        SHORT.put("Ses kes (MP3 / WAV / M4A)", "Ses kes");
        SHORT.put("Etiketi düzenle", "Etiket");
        SHORT.put("Paylaş", "Paylaş");
        SHORT.put("Bilgi", "Bilgi");
    }

    private final Activity act;
    private final FrameLayout root;
    private final String title;
    private final List<Item> items = new ArrayList<>();
    private List<Item> ord;
    private FrameLayout panel;
    private LinearLayout col;
    private ScrollView sv;
    private boolean dismissed;
    private int panelW, margin, cellH;

    public DockMenu(Activity a, FrameLayout root, String title) {
        this.act = a;
        this.root = root;
        this.title = title;
    }

    public DockMenu item(int icon, String label, Runnable r) { return add(icon, label, Theme.TEXT2, r); }

    public DockMenu danger(int icon, String label, Runnable r) { return add(icon, label, 0xFFD32F2F, r); }

    /** Çubukta ayırıcı yok; sıra kullanıcıya ait. */
    public DockMenu divider() { return this; }

    public DockMenu add(int icon, String label, String shortLabel, boolean danger, Runnable r) {
        add(icon, label, danger ? Theme.DANGER : Theme.TEXT2, r);
        Item it = items.get(items.size() - 1);
        it.label = shortLabel;
        it.key = label;
        return this;
    }

    private DockMenu add(int icon, String label, int color, Runnable r) {
        Item it = new Item();
        it.label = SHORT.containsKey(label) ? SHORT.get(label) : (label.length() > 12 ? label.substring(0, 11) + "…" : label);
        it.key = it.label;
        it.icon = icon;
        it.color = color;
        it.r = r;
        items.add(it);
        return this;
    }

    // ------------------------------------------------------------ sıra kaydı

    private static List<String> savedOrder() {
        List<String> l = new ArrayList<>();
        String v = Prefs.get("dock_order", "");
        if (!v.isEmpty()) Collections.addAll(l, v.split("\\|"));
        return l;
    }

    private void saveOrder() {
        List<String> saved = savedOrder();
        List<String> vis = new ArrayList<>();
        for (Item it : ord) vis.add(it.key);
        List<String> out = new ArrayList<>();
        int vi = 0;
        for (String k : saved) {
            if (vis.contains(k)) { if (vi < vis.size()) out.add(vis.get(vi++)); }
            else out.add(k);
        }
        while (vi < vis.size()) { String k = vis.get(vi++); if (!out.contains(k)) out.add(k); }
        Prefs.put("dock_order", android.text.TextUtils.join("|", out));
    }

    // ------------------------------------------------------------ görünüm

    public void show() {
        if (current != null) current.dismiss();
        current = this;
        sortItems();
        panelW = Theme.dp(46);
        margin = 0;
        cellH = Theme.dp(54);

        final int slop = ViewConfiguration.get(act).getScaledTouchSlop();
        panel = new FrameLayout(act) {
            float dx0, dy0, tx0;
            boolean swiping;

            @Override public boolean onInterceptTouchEvent(MotionEvent e) {
                switch (e.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN: dx0 = e.getRawX(); dy0 = e.getRawY(); swiping = false; break;
                    case MotionEvent.ACTION_MOVE:
                        if (!lifted && !swiping) {
                            float dx = e.getRawX() - dx0, dy = e.getRawY() - dy0;
                            if (Math.abs(dx) > slop * 2 && Math.abs(dx) > Math.abs(dy) * 1.2f) { swiping = true; return true; }
                        }
                        break;
                }
                return false;
            }

            @Override public boolean onTouchEvent(MotionEvent e) {
                switch (e.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN: return true;
                    case MotionEvent.ACTION_MOVE:
                        if (swiping && !snapped && Math.abs(e.getRawX() - dx0) > Theme.dp(40)) { snapped = true; if (toggle != null) toggle.run(); }
                        return true;
                    case MotionEvent.ACTION_UP:
                    case MotionEvent.ACTION_CANCEL:
                        if (swiping) { swiping = false; snapped = false; }
                        return true;
                }
                return true;
            }
        };
        styleBg();
        panel.setClickable(true);

        LinearLayout inner = new LinearLayout(act);
        inner.setOrientation(LinearLayout.VERTICAL);
        inner.setGravity(Gravity.CENTER_HORIZONTAL);

        // tutamaç: yana sürükleyince çubuk karşı kenara geçer
        FrameLayout handle = new FrameLayout(act);
        if (navIcon != null) {
            if (navIcon.getParent() instanceof ViewGroup) ((ViewGroup) navIcon.getParent()).removeView(navIcon);
            handle.addView(navIcon, new FrameLayout.LayoutParams(Theme.dp(26), Theme.dp(26), Gravity.CENTER));
        } else {
            View pill = new View(act);
            pill.setBackground(Theme.rounded(Theme.SURFACE3, 4));
            handle.addView(pill, new FrameLayout.LayoutParams(Theme.dp(30), Theme.dp(5), Gravity.CENTER));
        }
        inner.addView(handle, new LinearLayout.LayoutParams(-1, Theme.dp(38)));
        attachSideDrag(handle);
        infoTv = Theme.text(act, info, 11, Theme.ACCENT, true);
        infoTv.setGravity(Gravity.CENTER);
        infoTv.setSingleLine(true);
        inner.addView(infoTv, new LinearLayout.LayoutParams(-1, Theme.dp(14)));
        tabBox = new LinearLayout(act);
        tabBox.setOrientation(LinearLayout.VERTICAL);
        inner.addView(tabBox, new LinearLayout.LayoutParams(-1, -2));
        buildTabs();

        sv = new ScrollView(act);
        sv.setOverScrollMode(View.OVER_SCROLL_NEVER);
        sv.setVerticalScrollBarEnabled(false);
        // simgeler üst ve alt kenara yaklaşırken yumuşakça solar (aniden kesilmez)
        sv.setVerticalFadingEdgeEnabled(true);
        sv.setFadingEdgeLength(Theme.dp(46));
        col = new LinearLayout(act);
        col.setOrientation(LinearLayout.VERTICAL);
        sv.addView(col, new FrameLayout.LayoutParams(-1, -2));
        buildCells();
        inner.addView(sv, new LinearLayout.LayoutParams(-1, 0, 1f));
        panel.addView(inner, new FrameLayout.LayoutParams(-1, -1));

        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(panelW, Theme.dp(200));
        lp.gravity = Gravity.END | Gravity.TOP;
        // oynatıcı pop-up'ı, çekmece ve diğer ekranlar çubuğun üstünde kalsın: çubuk, ana sütunun hemen üstüne eklenir
        int at = -1;
        if (anchor != null && anchor.getParent() instanceof View) at = root.indexOfChild((View) anchor.getParent());
        if (at >= 0) root.addView(panel, at + 1, lp); else root.addView(panel, lp);
        fit();
        root.post(() -> { if (!dismissed) fit(); });
        root.postDelayed(() -> { if (!dismissed) fit(); }, 300);

        lastRight = right();
        applyPos();
        panel.setAlpha(0f);
        panel.animate().alpha(1f).setDuration(Anim.dur(200)).start();
        if (follow != null) follow.accept(posF);
    }

    private boolean right() { return posF < 0.5f; }

    private void buildCells() {
        col.removeAllViews();
        for (Item it : ord) {
            LinearLayout cell = new LinearLayout(act);
            cell.setOrientation(LinearLayout.VERTICAL);
            cell.setGravity(Gravity.CENTER);
            cell.setPadding(Theme.dp(1), Theme.dp(4), Theme.dp(1), Theme.dp(1));
            // çekmecedeki gibi: renkli, yumuşak köşeli simge karosu
            int tc = Sheet.tileColor(it.icon, it.color == Theme.TEXT2 ? Theme.TEXT : Theme.DANGER);
            FrameLayout tile = new FrameLayout(act);
            tile.setBackground(Theme.rounded(it.active ? tc : (tc & 0x00FFFFFF) | 0x2E000000, 11));
            tile.addView(new IconView(act, it.icon, it.active ? 0xFFFFFFFF : tc), new FrameLayout.LayoutParams(Theme.dp(19), Theme.dp(19), Gravity.CENTER));
            cell.addView(tile, new LinearLayout.LayoutParams(Theme.dp(32), Theme.dp(32)));
            TextView t = Theme.medium(Theme.text(act, it.label, 8, it.color, false));
            t.setSingleLine(true);
            t.setGravity(Gravity.CENTER);
            t.setEllipsize(android.text.TextUtils.TruncateAt.END);
            LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(-1, -2);
            tl.topMargin = Theme.dp(1);
            cell.addView(t, tl);
            it.cell = cell;
            attachCell(it);
            col.addView(cell, new LinearLayout.LayoutParams(-1, cellH));
        }
    }

    // ------------------------------------------------------------ dokunma / sıralama

    private Item dragItem;
    private boolean lifted;
    private int startIdx, targetIdx;
    private float downY, downRawX;
    private int scrollAtDown;
    private float lastRawY;
    private final Runnable autoScroll = new Runnable() {
        @Override public void run() {
            if (!lifted || dragItem == null) return;
            int[] loc = new int[2];
            sv.getLocationOnScreen(loc);
            float y = lastRawY - loc[1];
            int step = 0;
            if (y < Theme.dp(44)) step = -Theme.dp(7);
            else if (y > sv.getHeight() - Theme.dp(44)) step = Theme.dp(7);
            if (step != 0) { sv.scrollBy(0, step); updateDrag(); }
            sv.postDelayed(this, 16);
        }
    };

    private void attachCell(final Item it) {
        final int slop = ViewConfiguration.get(act).getScaledTouchSlop();
        final Runnable lift = () -> {
            if (dragItem != it) return;
            lifted = true;
            it.cell.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
            it.cell.setElevation(Theme.dp(10));
            it.cell.setBackground(Theme.rounded(Theme.SURFACE3, 14));
            it.cell.animate().cancel();
            it.cell.animate().scaleX(1.18f).scaleY(1.18f).setDuration(120).start();
            for (View p = it.cell; p.getParent() instanceof View; p = (View) p.getParent()) p.getParent().requestDisallowInterceptTouchEvent(true);
            startIdx = targetIdx = ord.indexOf(it);
            scrollAtDown = sv.getScrollY();
            sv.post(autoScroll);
        };
        it.cell.setOnTouchListener((v, e) -> {
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    dragItem = it;
                    lifted = false;
                    downY = e.getRawY();
                    downRawX = e.getRawX();
                    lastRawY = downY;
                    scrollAtDown = sv.getScrollY();
                    v.setPressed(true);
                    // basılı tutuldukça simge yavaşça küçülür: "sıralama için basılı tut" geri bildirimi
                    v.animate().scaleX(0.9f).scaleY(0.9f).setDuration(LIFT_MS).start();
                    v.postDelayed(lift, LIFT_MS);
                    return true;
                case MotionEvent.ACTION_MOVE:
                    lastRawY = e.getRawY();
                    if (!lifted) {
                        if (Math.abs(e.getRawY() - downY) > slop || Math.abs(e.getRawX() - downRawX) > slop) {
                            v.removeCallbacks(lift);
                            v.animate().cancel();
                            v.setScaleX(1f); v.setScaleY(1f);
                            v.setPressed(false);
                            dragItem = null;
                            return false;   // kaydırma ScrollView'a geçsin
                        }
                        return true;
                    }
                    updateDrag();
                    return true;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL: {
                    v.removeCallbacks(lift);
                    v.setPressed(false);
                    boolean wasLifted = lifted;
                    boolean click = !wasLifted && dragItem == it && e.getActionMasked() == MotionEvent.ACTION_UP
                            && Math.abs(e.getRawY() - downY) <= slop && Math.abs(e.getRawX() - downRawX) <= slop;
                    if (!wasLifted) {
                        v.animate().cancel();
                        v.setScaleX(1f); v.setScaleY(1f);
                        dragItem = null;
                        if (click) { final Runnable r = it.r; v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY); if (r != null) r.run(); }
                        return true;
                    }
                    finishDrag(it);
                    return true;
                }
            }
            return false;
        });
    }

    private void updateDrag() {
        final Item it = dragItem;
        if (it == null || !lifted) return;
        float h = cellH;
        float dy = (lastRawY - downY) + (sv.getScrollY() - scrollAtDown);
        it.cell.setTranslationY(dy);
        int nt = Math.max(0, Math.min(ord.size() - 1, Math.round(startIdx + dy / h)));
        if (nt != targetIdx) {
            targetIdx = nt;
            it.cell.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
        }
        for (int j = 0; j < ord.size(); j++) {
            if (j == startIdx) continue;
            float to = 0;
            if (startIdx < j && j <= targetIdx) to = -h;
            else if (targetIdx <= j && j < startIdx) to = h;
            View c = ord.get(j).cell;
            if (c.getTranslationY() != to) c.animate().translationY(to).setDuration(Anim.dur(170)).setInterpolator(new DecelerateInterpolator()).start();
        }
    }

    private void finishDrag(final Item it) {
        lifted = false;
        dragItem = null;
        sv.removeCallbacks(autoScroll);
        final int from = startIdx, to = targetIdx;
        float slot = (to - from) * (float) cellH;
        // bırakılınca öğe kendi yerine akarak oturur, sıra o an kaydolur
        it.cell.animate().translationY(slot).scaleX(1f).scaleY(1f).setDuration(Anim.dur(220)).setInterpolator(new DecelerateInterpolator())
                .setListener(new AnimatorListenerAdapter() {
                    @Override public void onAnimationEnd(Animator a) {
                        it.cell.animate().setListener(null);
                        if (dismissed) return;
                        for (Item o : ord) { o.cell.animate().cancel(); o.cell.setTranslationY(0); o.cell.setScaleX(1f); o.cell.setScaleY(1f); o.cell.setElevation(0); }
                        if (from != to) {
                            ord.remove(it);
                            ord.add(to, it);
                            saveOrder();
                        }
                        it.cell.setBackground(null);
                        int sy = sv.getScrollY();
                        buildCells();
                        sv.scrollTo(0, sy);
                    }
                }).start();
    }

    // ------------------------------------------------------------ kenar değiştirme

    private void attachSideDrag(View handle) {
        final float[] d = new float[1];
        handle.setOnTouchListener((v, e) -> {
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    d[0] = e.getRawX();
                    tapOk = true;
                    longFired = false;
                    v.removeCallbacks(longRun);
                    longRun = () -> { if (tapOk && !snapped && menuLong != null) { longFired = true; v.performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS); menuLong.run(); } };
                    v.postDelayed(longRun, 420);
                    for (View p = v; p.getParent() instanceof View; p = (View) p.getParent()) p.getParent().requestDisallowInterceptTouchEvent(true);
                    return true;
                case MotionEvent.ACTION_MOVE:
                    if (Math.abs(e.getRawX() - d[0]) > Theme.dp(8)) tapOk = false;
                    if (!snapped && Math.abs(e.getRawX() - d[0]) > Theme.dp(40)) { snapped = true; if (toggle != null) toggle.run(); }
                    return true;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL: {
                    v.removeCallbacks(longRun);
                    if (e.getActionMasked() == MotionEvent.ACTION_UP && tapOk && !snapped && !longFired && menuTap != null) menuTap.run();
                    snapped = false;
                    return true;
                }
            }
            return false;
        });
    }

    /** Çubuk, iç kenarında yumuşak köşeli; çekmece gibi modern yüzey. */
    private void styleBg() {
        android.graphics.drawable.GradientDrawable g = new android.graphics.drawable.GradientDrawable();
        g.setColor(Theme.SURFACE);
        float r = 0f;   // düz, keskin köşeler
        g.setCornerRadii(right() ? new float[]{r, r, 0, 0, 0, 0, r, r} : new float[]{0, 0, r, r, r, r, 0, 0});
        panel.setBackground(g);
    }

    private boolean snapped, tapOk;
    public static IconView navIcon;
    public static Runnable menuTap;
    public static Runnable menuLong;
    private boolean longFired;
    private Runnable longRun = () -> { };

    // ------------------------------------------------------------ kapat

    public void dismiss() {
        if (dismissed) return;
        dismissed = true;
        if (current == this) current = null;
        if (sv != null) sv.removeCallbacks(autoScroll);
        final FrameLayout pn = panel;
        if (pn == null) return;
        pn.animate().alpha(0f).setDuration(Anim.dur(120)).withEndAction(() -> root.removeView(pn)).start();
    }
}
