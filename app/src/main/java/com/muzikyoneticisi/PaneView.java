package com.muzikyoneticisi;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;

/** Tek bir klasör paneli: yol çubuğu + dosya listesi + seçim. */
public class PaneView extends LinearLayout {

    public interface Host {
        void onSelectionChanged(PaneView p);
        void onOpenFile(PaneView p, File f, List<File> sameKind);
        void onLocationChanged(PaneView p);
        List<Storage.Root> roots();
        void onItemMenu(PaneView p, File f, float rawX, float rawY);
        void onShowCover(File pdf);
    }

    public static final class Entry {
        public File f;
        public boolean dir;
        public long size, mtime;
        public String name;
        public int kind;
        public int depth;
        public String album, albumSub;
        public List<File> albumFiles;
    }

    /** Oynatma listeleri gezinti çubuğu (MainActivity doldurur). */
    public interface ListBar {
        List<String[]> items();
        void pick(String key);
        void search();
    }
    public static ListBar listBar;
    private boolean listsMode, albumsView, albumDetail;
    private String listKey = "";
    private FrameLayout searchBtn;

    public static final int SORT_NAME = 0, SORT_DATE = 1, SORT_SIZE = 2, SORT_TYPE = 3;

    private final Host host;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final HorizontalScrollView crumbScroll;
    private final LinearLayout crumbRow;
    private final TextView countView;
    private final ListView list;
    private final TextView empty;
    private final Adapter adapter = new Adapter();

    private File dir;
    private final ArrayList<File> backStack = new ArrayList<>();
    private final List<Entry> all = new ArrayList<>();
    private final List<Entry> shown = new ArrayList<>();
    private final Set<String> selected = new LinkedHashSet<>();
    private final Set<String> expanded = new java.util.HashSet<>();
    private final Map<String, List<Entry>> kidCache = new HashMap<>();
    private final Map<String, int[]> scrollMem = new HashMap<>();
    private String filter = "";

    // ---- görünüm kipleri: 0 kompakt liste, 1 ayrıntılı liste, 2-4 ızgara (küçük/orta/büyük)
    public static final String[] VIEW_NAMES = {"Kompakt liste", "Ayrıntılı liste", "Izgara · küçük", "Izgara · orta", "Izgara · büyük", "Ağaç · klasörler satırda açılır"};
    private static final List<java.lang.ref.WeakReference<PaneView>> INST = new ArrayList<>();
    private int curCols = 1;
    private boolean pinching, pinchDone;
    private float pinchF = 1f;
    private TextView modeHud;
    private FastThumb fastThumb;

    // ---- sıralama klasör başına hatırlanır; Download klasörü varsayılan olarak “son eklenen üstte”
    private static String sortKey(File d) { return "fsort:" + d.getAbsolutePath(); }

    /** {mod, artan(1/0)} — bu klasör için kayıtlı, yoksa varsayılan. */
    public static int[] sortOf(File d) {
        if (d != null) {
            String v = Prefs.get(sortKey(d), "");
            if (!v.isEmpty()) {
                try { String[] p = v.split(","); return new int[]{Integer.parseInt(p[0]), "1".equals(p[1]) ? 1 : 0}; } catch (Throwable ignored) { }
            }
            if (d.equals(new File(Storage.primary(), "Download"))) return new int[]{SORT_DATE, 0};
        }
        return new int[]{Prefs.geti("sort", SORT_NAME), Prefs.flag("asc", true) ? 1 : 0};
    }

    public static void setSort(File d, int mode, boolean asc) {
        if (d != null) Prefs.put(sortKey(d), mode + "," + (asc ? "1" : "0"));
    }

    public static int viewMode() { return Math.max(0, Math.min(5, Prefs.geti("view_mode", 1))); }

    /** Görünümü tüm bölmelerde değiştirir (animasyonlu). */
    public static void setViewModeAll(int m) {
        Prefs.puti("view_mode", Math.max(0, Math.min(5, m)));
        for (java.lang.ref.WeakReference<PaneView> w : new ArrayList<>(INST)) {
            PaneView p = w.get();
            if (p != null) p.viewChanged();
        }
    }

    private boolean refreshCols() {
        int m = searchMode && listLabel != null ? (albumsView ? Math.max(1, Math.min(4, Prefs.geti("album_view", 3))) : 1) : viewMode();
        int nc = tree() ? 1 : (m == 2 ? 4 : m == 3 ? 3 : m == 4 ? 2 : 1);
        boolean ch = nc != curCols;
        curCols = nc;
        return ch;
    }

    private void viewChanged() {
        final int firstItem = list.getFirstVisiblePosition() * curCols;
        final Runnable apply = () -> {
            refreshCols();
            list.setAdapter(adapter);
            list.setSelection(firstItem / Math.max(1, curCols));
            if (dir != null && !searchMode) {
                expanded.clear();
                syncTreeExpanded();
                File want = tree() ? treeRoot() : dir;
                if (!want.equals(loadedRoot)) load();
            }
        };
        list.animate().cancel();
        list.animate().alpha(0f).scaleX(0.95f).scaleY(0.95f).setDuration(90).withEndAction(() -> {
            apply.run();
            list.setScaleX(1.05f);
            list.setScaleY(1.05f);
            list.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(150).start();
        }).start();
        if (modeHud != null) {
            modeHud.setText(VIEW_NAMES[viewMode()]);
            modeHud.animate().cancel();
            modeHud.setVisibility(VISIBLE);
            modeHud.setAlpha(1f);
            modeHud.animate().alpha(0f).setStartDelay(900).setDuration(300).withEndAction(() -> modeHud.setVisibility(GONE)).start();
        }
    }

    private void stepMode(int d) {
        if (searchMode && listLabel != null) {   // listelerde yalnızca Albümler yakınlaştırmayla değişir
            if (!albumsView) return;
            int m0 = Math.max(1, Math.min(4, Prefs.geti("album_view", 3))), n0 = Math.max(1, Math.min(4, m0 + d));
            if (n0 == m0) { Utils.toast(getContext(), d > 0 ? "En büyük görünüm" : "En küçük görünüm"); return; }
            Prefs.puti("album_view", n0);
            viewChanged();
            return;
        }
        int m = viewMode(), base = m == 5 ? 1 : m, n = Math.max(0, Math.min(4, base + d));
        if (n == base && m != 5) { Utils.toast(getContext(), d > 0 ? "En büyük görünüm" : "En küçük görünüm"); return; }
        setViewModeAll(n);
    }
    private boolean searchMode;
    private String searchQuery = "";
    private final AtomicInteger gen = new AtomicInteger();
    private boolean loading;
    private boolean unreadable;

    public PaneView(Context c, Host host) {
        super(c);
        this.host = host;
        INST.add(new java.lang.ref.WeakReference<>(this));
        setOrientation(VERTICAL);
        setBackgroundColor(Theme.paneBg());

        FrameLayout crumbBar = new FrameLayout(c);
        crumbBar.setBackgroundColor(Theme.paneBg());
        crumbScroll = new HorizontalScrollView(c);
        crumbScroll.setHorizontalScrollBarEnabled(false);
        crumbScroll.setOverScrollMode(OVER_SCROLL_NEVER);
        crumbRow = new LinearLayout(c);
        crumbRow.setOrientation(HORIZONTAL);
        crumbRow.setGravity(Gravity.CENTER_VERTICAL);
        crumbRow.setPadding(Theme.dp(10), 0, Theme.dp(64), 0);
        crumbScroll.addView(crumbRow, new ViewGroup.LayoutParams(-2, -1));
        crumbBar.addView(crumbScroll, new FrameLayout.LayoutParams(-1, -1));
        countView = Theme.text(c, "", 12, Theme.TEXT3, false);
        countView.setPadding(Theme.dp(8), Theme.dp(4), Theme.dp(14), Theme.dp(4));
        countView.setBackgroundColor(Theme.paneBg());
        FrameLayout.LayoutParams cp = new FrameLayout.LayoutParams(-2, -2);
        cp.gravity = Gravity.END | Gravity.CENTER_VERTICAL;
        crumbBar.addView(countView, cp);
        searchBtn = new FrameLayout(c);
        searchBtn.setBackgroundColor(Theme.paneBg());
        searchBtn.addView(new IconView(c, IconView.SEARCH, Theme.TEXT), new FrameLayout.LayoutParams(Theme.dp(20), Theme.dp(20), Gravity.CENTER));
        searchBtn.setOnClickListener(v -> { if (listBar != null) listBar.search(); });
        searchBtn.setVisibility(GONE);
        crumbBar.addView(searchBtn, new FrameLayout.LayoutParams(Theme.dp(42), -1, Gravity.END));
        addView(crumbBar, new LayoutParams(-1, Theme.dp(38)));

        FrameLayout body = new FrameLayout(c);
        list = new ListView(c) {
            private float lpx, lpy;
            private final Runnable lpRun = () -> {
                int pos = pointToPosition((int) lpx, (int) lpy);
                if (pos < 0 || curCols != 1) return;
                android.view.MotionEvent cn = android.view.MotionEvent.obtain(android.os.SystemClock.uptimeMillis(), android.os.SystemClock.uptimeMillis(), android.view.MotionEvent.ACTION_CANCEL, lpx, lpy, 0);
                super.dispatchTouchEvent(cn);
                cn.recycle();
                performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS);
                onLongItem(pos);
            };
            @Override public boolean dispatchTouchEvent(android.view.MotionEvent ev) {
                // uzun basma süresi sistemdekinden daha uzun (yanlışlıkla seçmeyi önler)
                switch (ev.getActionMasked()) {
                    case android.view.MotionEvent.ACTION_DOWN:
                        lpx = ev.getX(); lpy = ev.getY();
                        removeCallbacks(lpRun);
                        postDelayed(lpRun, 800);
                        break;
                    case android.view.MotionEvent.ACTION_MOVE:
                        if (Math.abs(ev.getX() - lpx) > Theme.dp(8) || Math.abs(ev.getY() - lpy) > Theme.dp(8)) removeCallbacks(lpRun);
                        break;
                    case android.view.MotionEvent.ACTION_UP:
                    case android.view.MotionEvent.ACTION_CANCEL:
                        removeCallbacks(lpRun);
                        break;
                    default: break;
                }
                int r = dragSel(ev);
                if (r == 0) return super.dispatchTouchEvent(ev);
                if (r == 1) {   // sürükleyerek seçim başladı: liste/satır dokunuşunu iptal et
                    android.view.MotionEvent cn = android.view.MotionEvent.obtain(ev);
                    cn.setAction(android.view.MotionEvent.ACTION_CANCEL);
                    super.dispatchTouchEvent(cn);
                    cn.recycle();
                }
                return true;
            }
        };
        list.setDivider(null);
        list.setDividerHeight(0);
        list.setSelector(android.R.color.transparent);
        list.setOverScrollMode(OVER_SCROLL_NEVER);
        list.setVerticalScrollBarEnabled(false);   // yerine kendi kaydırma tutamacımız var
        list.setScrollBarStyle(SCROLLBARS_OUTSIDE_OVERLAY);
        list.setScrollBarSize(Theme.dp(3));
        list.setScrollbarFadingEnabled(true);
        list.setScrollBarDefaultDelayBeforeFade(500);
        list.setScrollBarFadeDuration(250);
        list.setFastScrollEnabled(false);
        list.setOnScrollListener(new android.widget.AbsListView.OnScrollListener() {
            @Override public void onScrollStateChanged(android.widget.AbsListView v, int st) {
                if (fastThumb != null) { if (st != SCROLL_STATE_IDLE) fastThumb.wake(); else fastThumb.settle(); }
            }
            @Override public void onScroll(android.widget.AbsListView v, int first, int vis, int total) {
                if (fastThumb != null) fastThumb.sync();
            }
        });
        if (android.os.Build.VERSION.SDK_INT >= 29) {
            android.graphics.drawable.GradientDrawable th = new android.graphics.drawable.GradientDrawable();
            th.setShape(android.graphics.drawable.GradientDrawable.RECTANGLE);
            th.setCornerRadius(Theme.dp(2));
            th.setColor((Theme.ACCENT & 0x00FFFFFF) | 0xAA000000);
            th.setSize(Theme.dp(3), Theme.dp(48));
            list.setVerticalScrollbarThumbDrawable(th);
            list.setVerticalScrollbarTrackDrawable(new android.graphics.drawable.ColorDrawable(0));
        }
        list.setClipToPadding(false);
        list.setPadding(0, 0, 0, Theme.dp(8));
        refreshCols();
        list.setAdapter(adapter);
        list.setOnItemClickListener((p, v, pos, id) -> { if (curCols == 1) onClickItem(pos); });
        final android.view.ScaleGestureDetector sgd = new android.view.ScaleGestureDetector(c, new android.view.ScaleGestureDetector.SimpleOnScaleGestureListener() {
            @Override public boolean onScaleBegin(android.view.ScaleGestureDetector d) {
                pinching = true; pinchDone = false; pinchF = 1f;
                android.view.MotionEvent cn = android.view.MotionEvent.obtain(android.os.SystemClock.uptimeMillis(), android.os.SystemClock.uptimeMillis(), android.view.MotionEvent.ACTION_CANCEL, 0f, 0f, 0);
                list.onTouchEvent(cn);
                cn.recycle();
                return true;
            }
            @Override public boolean onScale(android.view.ScaleGestureDetector d) {
                pinchF *= d.getScaleFactor();
                if (!pinchDone && (pinchF > 1.2f || pinchF < 0.83f)) {   // parmakları açınca büyür, kapatınca küçülür
                    pinchDone = true;
                    stepMode(pinchF > 1f ? 1 : -1);
                }
                return true;
            }
        });
        final TextView pullHint = Theme.text(c, "↓ Aşağı çek, yenilensin", 13, Theme.TEXT2, true);
        pullHint.setGravity(Gravity.CENTER);
        pullHint.setVisibility(GONE);
        body.addView(pullHint, new FrameLayout.LayoutParams(-1, Theme.dp(48), Gravity.TOP));
        final float[] pull = new float[3]; // [başlangıç y, listenin tepesinde mi, çekme miktarı]
        final int maxPull = Theme.dp(90), trigger = Theme.dp(64);
        list.setOnTouchListener((v, ev) -> {
            sgd.onTouchEvent(ev);
            if (pinching || sgd.isInProgress()) {
                int am = ev.getActionMasked();
                if ((am == android.view.MotionEvent.ACTION_UP || am == android.view.MotionEvent.ACTION_CANCEL)) pinching = false;
                return true;
            }
            switch (ev.getActionMasked()) {
                case android.view.MotionEvent.ACTION_DOWN:
                    lastX = ev.getRawX(); lastY = ev.getRawY();
                    pull[0] = ev.getRawY(); pull[2] = 0;
                    pull[1] = (list.getChildCount() == 0 || (list.getFirstVisiblePosition() == 0 && list.getChildAt(0).getTop() >= 0)) ? 1 : 0;
                    break;
                case android.view.MotionEvent.ACTION_MOVE:
                    if (pull[1] == 1) {
                        float dy = ev.getRawY() - pull[0];
                        if (dy > Theme.dp(10)) {
                            pull[2] = Math.min(maxPull, (dy - Theme.dp(10)) / 2.2f);
                            list.setTranslationY(pull[2]);
                            pullHint.setVisibility(VISIBLE);
                            pullHint.setText(pull[2] >= trigger ? "↑ Bırak, yenilensin" : "↓ Aşağı çek, yenilensin");
                        } else if (pull[2] > 0) { pull[2] = 0; list.setTranslationY(0); pullHint.setVisibility(GONE); }
                    }
                    break;
                case android.view.MotionEvent.ACTION_UP:
                case android.view.MotionEvent.ACTION_CANCEL:
                    if (pull[2] > 0) {
                        boolean go = pull[2] >= trigger && ev.getActionMasked() == android.view.MotionEvent.ACTION_UP;
                        pull[2] = 0;
                        list.animate().translationY(0).setDuration(180).withEndAction(() -> pullHint.setVisibility(GONE)).start();
                        if (go) { Utils.toast(getContext(), "Klasör yenilendi"); reload(); }
                    }
                    break;
                default: break;
            }
            return false;
        });
        body.addView(list, new FrameLayout.LayoutParams(-1, -1));
        fastThumb = new FastThumb(c);
        body.addView(fastThumb, new FrameLayout.LayoutParams(Theme.dp(190), -1, Gravity.END));   // balon sığsın diye geniş; yalnızca sağ kenar şeridi dokunuş alır
        list.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or2, ob) -> fastThumb.sync());
        modeHud = Theme.text(c, "", 14, 0xFFFFFFFF, true);
        modeHud.setPadding(Theme.dp(16), Theme.dp(8), Theme.dp(16), Theme.dp(8));
        modeHud.setBackground(Theme.rounded(0xCC000000, 20));
        modeHud.setVisibility(GONE);
        FrameLayout.LayoutParams mhp = new FrameLayout.LayoutParams(-2, -2, Gravity.TOP | Gravity.CENTER_HORIZONTAL);
        mhp.topMargin = Theme.dp(14);
        body.addView(modeHud, mhp);
        empty = Theme.text(c, "", 14, Theme.TEXT3, false);
        empty.setGravity(Gravity.CENTER);
        empty.setPadding(Theme.dp(30), 0, Theme.dp(30), 0);
        body.addView(empty, new FrameLayout.LayoutParams(-1, -1));
        addView(body, new LayoutParams(-1, 0, 1f));
    }

    // ------------------------------------------------------------ durum

    public File dir() { return dir; }
    public boolean isSearch() { return searchMode; }
    public int selectedCount() { return selected.size(); }
    public boolean inSelection() { return !selected.isEmpty(); }

    private boolean selectMode;
    public boolean selectMode() { return selectMode; }
    /** Çoklu seçim modu: açıkken dokunulan her öğe seçilir. */
    public void setSelectMode(boolean on) {
        if (selectMode == on) return;
        selectMode = on;
        host.onSelectionChanged(this);
    }
    public int shownCount() { return shown.size(); }

    /** Ekran koordinatındaki satır bir klasörse onu döndürür (sürükle-bırak hedefi). */
    public File dirAtScreen(float rx, float ry) {
        int[] l = new int[2];
        list.getLocationOnScreen(l);
        int pos = list.pointToPosition((int) (rx - l[0]), (int) (ry - l[1]));
        if (pos < 0 || pos >= shown.size()) return null;
        Entry e = shown.get(pos);
        return e.dir && e.f.isDirectory() ? e.f : null;
    }

    public List<File> selectedFiles() {
        List<File> out = new ArrayList<>();
        for (Entry e : shown) if (selected.contains(e.f.getAbsolutePath())) out.add(e.f);
        for (String s : selected) {
            File f = new File(s);
            if (!out.contains(f)) out.add(f);
        }
        return out;
    }

    /** Dosyalar, seçilme sırasıyla. */
    public List<File> selectedInOrder() {
        List<File> out = new ArrayList<>();
        for (String s : selected) out.add(new File(s));
        return out;
    }

    public List<File> shownFiles() {
        List<File> out = new ArrayList<>();
        for (Entry e : shown) out.add(e.f);
        return out;
    }

    public void clearSelection() {
        if (selected.isEmpty()) { if (selectMode) { selectMode = false; host.onSelectionChanged(this); } return; }
        selectMode = false;
        selected.clear();
        adapter.notifyDataSetChanged();
        host.onSelectionChanged(this);
    }

    public void selectAll() {
        for (Entry e : shown) selected.add(e.f.getAbsolutePath());
        adapter.notifyDataSetChanged();
        host.onSelectionChanged(this);
    }

    public void invertSelection() {
        for (Entry e : shown) {
            String p = e.f.getAbsolutePath();
            if (!selected.remove(p)) selected.add(p);
        }
        adapter.notifyDataSetChanged();
        host.onSelectionChanged(this);
    }

    /** İlk ve son seçilen öğelerin arasındakileri de seçer. */
    public void selectRange() {
        int lo = -1, hi = -1;
        for (int i = 0; i < shown.size(); i++) {
            if (selected.contains(shown.get(i).f.getAbsolutePath())) { if (lo < 0) lo = i; hi = i; }
        }
        if (lo < 0) { Utils.toast(getContext(), "Önce en az iki öğe seç"); return; }
        for (int i = lo; i <= hi; i++) selected.add(shown.get(i).f.getAbsolutePath());
        adapter.notifyDataSetChanged();
        host.onSelectionChanged(this);
    }

    public void selectWhere(int kind) {
        for (Entry e : shown) if (e.kind == kind) selected.add(e.f.getAbsolutePath());
        adapter.notifyDataSetChanged();
        host.onSelectionChanged(this);
    }

    // ------------------------------------------------------------ gezinti

    public void open(File d) {
        open(d, true);
    }

    public void open(File d, boolean push) {
        if (d == null) return;
        if (treeQuiet(d, push && !searchMode, true)) return;
        if (dir != null) saveScroll();
        if (push && dir != null && !dir.equals(d) && !searchMode) backStack.add(dir);
        if (backStack.size() > 60) backStack.remove(0);
        dir = d;
        searchMode = false;
        clearListState();
        gen.incrementAndGet();
        expanded.clear();
        selected.clear();
        filter = "";
        syncTreeExpanded();
        load();
        host.onSelectionChanged(this);
        host.onLocationChanged(this);
    }

    public boolean canGoBack() { return searchMode || !backStack.isEmpty(); }

    public boolean goBack() {
        if (searchMode) {
            if (albumDetail && listBar != null) { listBar.pick("@albums"); return true; }
            exitSearch();
            return true;
        }
        if (backStack.isEmpty()) return false;
        File prev = backStack.remove(backStack.size() - 1);
        open(prev, false);
        return true;
    }

    public boolean goUp() {
        if (dir == null || dir.getParentFile() == null) return false;
        for (Storage.Root r : host.roots()) if (r.dir.equals(dir)) return false;
        File parent = dir.getParentFile();
        if (!parent.canRead()) return false;
        open(parent, false);
        return true;
    }

    /** Aynı klasörü yeniler; kaydırma yerini korur (silme, taşıma, yeniden adlandırma sonrası). */
    public void reload() { FolderStats.invalidate(); saveScroll(); load(); }

    /** Küçük harfe, Türkçe karakterleri sadeleştirilmiş hale getirir (ı→i, ş→s, ğ→g…). */
    static String norm(String s) {
        String t = s.toLowerCase(Locale.ROOT).replace('ı', 'i');
        t = java.text.Normalizer.normalize(t, java.text.Normalizer.Form.NFD).replaceAll("\\p{M}+", "");
        return t.replace('ß', 's');
    }

    /** Aranan kelimelerin hepsi metinde geçiyor mu (sırası önemsiz). */
    static boolean matchAll(String text, String filterNorm) {
        if (filterNorm.isEmpty()) return true;
        String t = norm(text);
        for (String w : filterNorm.split("\\s+")) if (!w.isEmpty() && !t.contains(w)) return false;
        return true;
    }

    public void setFilter(String f) {
        filter = f == null ? "" : norm(f.trim());
        applyView(false);
    }

    private void saveScroll() {
        if (dir == null) return;
        View v = list.getChildAt(0);
        scrollMem.put(dir.getAbsolutePath(), new int[]{list.getFirstVisiblePosition() * curCols, v == null ? 0 : v.getTop()});
    }

    private void load() {
        if (searchMode && listLabel != null) return;   // liste modunda klasör içeriği araya girmesin
        kidCache.clear();
        final int my = gen.incrementAndGet();
        final File d = tree() ? treeRoot() : dir;
        loading = true;
        updateEmpty();
        new Thread(() -> {
            List<Entry> got = listEntries(d);
            final boolean bad = got == null;
            final List<Entry> out = got == null ? new ArrayList<Entry>() : got;
            main.post(() -> {
                if (my != gen.get()) return;
                all.clear();
                all.addAll(out);
                loadedRoot = d;
                unreadable = bad;
                loading = false;
                applyView(true);
            });
        }, "klasor-oku").start();
    }

    /** Klasör içeriği (gizli/müzik süzgeçleriyle). Okunamazsa null. */
    private static List<Entry> listEntries(File d) {
        File[] l = d.listFiles();
        if (l == null) return null;
        List<Entry> out = new ArrayList<>();
        boolean hidden = Prefs.flag("hidden", false);
        boolean musicOnly = Prefs.flag("music_only", false) && !FileOps.inTrash(d);
        for (File f : l) {
            if (!hidden && f.getName().startsWith(".")) continue;
            if (musicOnly && !f.isDirectory() && Utils.kindOf(f) != Utils.K_AUDIO) continue;
            out.add(makeEntry(f));
        }
        return out;
    }

    /** Ağaç görünümü: klasörler satırın içinde açılır, bulunduğun klasör çerçeveyle gösterilir. */
    private boolean tree() { return viewMode() == 5 && !searchMode; }

    private File loadedRoot;   // `all` hangi klasörün içeriğini tutuyor (ağaçta: depolama kökü)

    private File treeRoot() {
        if (dir == null) return null;
        String dp = dir.getAbsolutePath();
        for (Storage.Root r : host.roots()) {
            String rp = r.dir.getAbsolutePath();
            if (dp.equals(rp) || dp.startsWith(rp + "/")) return r.dir;
        }
        return Storage.primary();
    }

    /** Bulunduğun klasörün üst yolunu ve kendisini açık tut. */
    private void syncTreeExpanded() {
        if (!tree() || dir == null) return;
        File root = treeRoot();
        for (File f = dir; f != null && !f.equals(root); f = f.getParentFile()) expanded.add(f.getAbsolutePath());
    }

    private static boolean under(File f, File parent) {
        return f != null && parent != null && f.getAbsolutePath().startsWith(parent.getAbsolutePath() + "/");
    }

    /** Ağaçta klasör değiştirir, listeyi yeniden yüklemeden; çerçeve yeni klasöre geçer. Yapamazsa false. */
    private boolean treeQuiet(File d, boolean push, boolean reveal) {
        if (!tree() || dir == null || loading || d == null) return false;
        File root = treeRoot();
        if (root == null || !root.equals(loadedRoot)) return false;
        if (!(d.equals(root) || under(d, root))) return false;
        if (push && !dir.equals(d)) { backStack.add(dir); if (backStack.size() > 60) backStack.remove(0); }
        dir = d;
        selected.clear();
        filter = "";
        syncTreeExpanded();
        applyView(false);
        if (reveal) scrollToCurrent();
        host.onSelectionChanged(this);
        host.onLocationChanged(this);
        return true;
    }

    private void scrollToCurrent() {
        if (dir == null) return;
        for (int i = 0; i < shown.size(); i++) {
            if (shown.get(i).f.equals(dir)) {
                final int idx = i;
                list.post(() -> list.setSelectionFromTop(idx, Theme.dp(70)));
                return;
            }
        }
    }

    /** 0 yok, 1 bulunduğun klasörün içinde, 2 bulunduğun klasörün kendisi. */
    private int treeMark(Entry e) {
        if (dir == null) return 0;
        if (e.dir && e.f.equals(dir)) return 2;
        return under(e.f, dir) ? 1 : 0;
    }

    private void addTree(Entry e, int depth) {
        e.depth = depth;
        shown.add(e);
        if (!e.dir || depth >= 8 || !expanded.contains(e.f.getAbsolutePath())) return;
        String key = e.f.getAbsolutePath();
        List<Entry> k = kidCache.get(key);
        if (k == null) {
            k = listEntries(e.f);
            if (k == null) k = new ArrayList<>();
            kidCache.put(key, k);
        }
        List<Entry> copy = new ArrayList<>(k);
        sortList(copy);
        for (Entry c : copy) addTree(c, depth + 1);
    }

    private static Entry makeEntry(File f) {
        Entry e = new Entry();
        e.f = f;
        e.dir = f.isDirectory();
        e.name = f.getName();
        e.size = e.dir ? 0 : f.length();
        e.mtime = f.lastModified();
        e.kind = e.dir ? Utils.K_FOLDER : Utils.kindOfName(e.name);
        return e;
    }

    // ------------------------------------------------------------ arama

    private String listLabel;

    private void clearListState() {
        listLabel = null; listEdit = null; listsMode = false; albumsView = false; albumDetail = false;
        searchBtn.setVisibility(GONE);
        FrameLayout.LayoutParams cp2 = (FrameLayout.LayoutParams) countView.getLayoutParams();
        if (cp2.rightMargin != 0) { cp2.rightMargin = 0; countView.setLayoutParams(cp2); }
        crumbRow.setPadding(Theme.dp(10), 0, Theme.dp(64), 0);
        if (curCols != 1 && !tree() && viewMode() <= 1) { refreshCols(); list.setAdapter(adapter); }
    }

    /** Listeler arası geçiş: eski içerik yana kayıp solar, yenisi karşı yönden kayarak gelir. */
    public void slideSwitch(final int dir, final Runnable apply) {
        list.animate().cancel();
        final ViewGroup host0 = list.getParent() instanceof ViewGroup ? (ViewGroup) list.getParent() : null;
        if (dir == 0 || host0 == null || !list.isShown() || list.getWidth() <= 0 || list.getHeight() <= 0) { apply.run(); return; }
        final int W = list.getWidth();
        Bitmap snap = null;
        try {
            snap = Bitmap.createBitmap(W, list.getHeight(), Bitmap.Config.ARGB_8888);
            android.graphics.Canvas cv = new android.graphics.Canvas(snap);
            cv.drawColor(Theme.paneBg());
            list.draw(cv);
        } catch (Throwable t) { apply.run(); return; }
        final ImageView ghost = new ImageView(getContext());
        ghost.setImageBitmap(snap);
        ghost.setX(list.getX()); ghost.setY(list.getY());
        host0.addView(ghost, host0.indexOfChild(list) + 1, new FrameLayout.LayoutParams(W, list.getHeight()));
        apply.run();
        final long dur = Anim.dur(320);
        final android.view.animation.Interpolator ip = new android.view.animation.DecelerateInterpolator(2.2f);
        list.setTranslationX(dir * W);
        list.animate().translationX(0).setDuration(dur).setInterpolator(ip).start();
        ghost.animate().translationX(-dir * W * 0.6f).alpha(0f).setDuration(dur).setInterpolator(ip)
                .withEndAction(() -> host0.removeView(ghost)).start();
    }

    public void setListsMode(String key) { listsMode = true; listKey = key; }

    /** Albümleri (albüm başına bir satır/kapak) gösterir; yakınlaştırınca ızgara boyutu değişir. */
    public void showAlbums(List<Object[]> albums) {
        saveScroll();
        gen.incrementAndGet();
        searchMode = true;
        listLabel = "Albümler";
        listEdit = null;
        searchQuery = "Albümler";
        albumsView = true;
        albumDetail = false;
        selected.clear();
        all.clear();
        for (Object[] a : albums) {
            @SuppressWarnings("unchecked") List<File> fl = (List<File>) a[2];
            if (fl.isEmpty()) continue;
            Entry e = makeEntry(fl.get(0));
            e.name = (String) a[0];
            e.album = (String) a[0];
            e.albumSub = (String) a[1];
            e.albumFiles = fl;
            all.add(e);
        }
        shown.clear();
        loading = false;
        afterListSwitch();
    }

    public void showAlbumDetail(String name, List<File> files) {
        showList(name, files, null);
        albumDetail = true;
        buildCrumbs();
    }

    private void afterListSwitch() {
        refreshCols();
        list.setAdapter(adapter);
        applyView(true);
        searchBtn.setVisibility(listsMode ? VISIBLE : GONE);
        buildCrumbs();
        updateEmpty();
        host.onLocationChanged(this);
        host.onSelectionChanged(this);
    }

    /** Bir çalma listesini (dosya listesi) klasörmüş gibi bu bölmede gösterir. */
    private String listEdit;

    public void showList(String label, List<File> files) { showList(label, files, null); }

    /** editName doluysa satırların solunda sürükleme tutamacı çıkar ve sıra o çalma listesine kaydedilir. */
    public void showList(String label, List<File> files, String editName) {
        saveScroll();
        listEdit = editName;
        gen.incrementAndGet();
        searchMode = true;
        listLabel = label;
        searchQuery = label;
        searchRootLen = dir != null ? dir.getAbsolutePath().length() : 0;
        selected.clear();
        all.clear();
        albumsView = false;
        albumDetail = false;
        for (File f : files) if (f.exists()) all.add(makeEntry(f));
        shown.clear();
        loading = false;
        afterListSwitch();
    }

    public String listEditName() { return inList() ? listEdit : null; }
    public void setListName(String n) { listLabel = n; if (listEdit != null) listEdit = n; searchQuery = n; buildCrumbs(); host.onLocationChanged(this); }

    public boolean inList() { return searchMode && listLabel != null; }
    public String listTitle() { return listLabel == null ? "" : listLabel; }

    /** Seçili şarkıları yalnızca listeden çıkarır; dosyalara dokunulmaz. */
    public void removeFromList(List<File> fs) {
        if (!inList() || fs.isEmpty()) return;
        Set<String> rm = new LinkedHashSet<>();
        for (File f : fs) rm.add(f.getAbsolutePath());
        if (listEdit != null) {
            List<String> ps = Playlists.get(listEdit);
            for (int i = ps.size() - 1; i >= 0; i--) if (rm.contains(ps.get(i))) Playlists.removeAt(listEdit, i);
        }
        for (int i = all.size() - 1; i >= 0; i--) if (rm.contains(all.get(i).f.getAbsolutePath())) all.remove(i);
        applyView(false);
        Utils.toast(getContext(), fs.size() + " şarkı listeden çıkarıldı");
    }

    public void searchRecursive(String q) {
        if (dir == null || q.trim().isEmpty()) return;
        listLabel = null;
        listEdit = null;
        saveScroll();
        searchMode = true;
        searchQuery = q.trim();
        final String needle = norm(searchQuery);
        searchRootLen = dir.getAbsolutePath().length();
        final int my = gen.incrementAndGet();
        final File root = dir;
        selected.clear();
        all.clear();
        shown.clear();
        loading = true;
        adapter.notifyDataSetChanged();
        buildCrumbs();
        updateEmpty();
        host.onSelectionChanged(this);
        new Thread(() -> {
            List<Entry> found = new ArrayList<>();
            boolean hidden = Prefs.flag("hidden", false);
            search(root, needle, found, my, hidden);
            main.post(() -> {
                if (my != gen.get()) return;
                all.clear();
                all.addAll(found);
                loading = false;
                applyView(true);
            });
        }, "arama").start();
    }

    private volatile int searchRootLen;

    /** Aramanın kök klasörüne göre göreli yol: klasör adları da aramaya katılır. */
    private String rel(File f) {
        String p = f.getAbsolutePath();
        return p.length() > searchRootLen ? p.substring(searchRootLen) : f.getName();
    }

    private void search(File d, String needle, List<Entry> out, int my, boolean hidden) {
        if (my != gen.get() || out.size() >= 3000) return;
        File[] l = d.listFiles();
        if (l == null) return;
        for (File f : l) {
            if (my != gen.get()) return;
            if (!hidden && f.getName().startsWith(".")) continue;
            boolean musicOnly = Prefs.flag("music_only", false);
            if (matchAll(rel(f), needle) && (!musicOnly || f.isDirectory() || Utils.kindOf(f) == Utils.K_AUDIO)) out.add(makeEntry(f));
            if (f.isDirectory()) search(f, needle, out, my, hidden);
        }
    }

    public void exitSearch() {
        if (!searchMode) return;
        gen.incrementAndGet();
        searchMode = false;
        clearListState();
        loading = false;
        load();
        buildCrumbs();
        host.onLocationChanged(this);
    }

    // ------------------------------------------------------------ liste

    private String revealPath;
    private String highlightPath;
    private long highlightUntil;

    /** Yeniden adlandırılan/taşınan dosyayı listede bulur, oraya kaydırır ve birkaç saniye vurgular. */
    public void markReveal(File f) {
        revealPath = f.getAbsolutePath();
        revealScroll = true;
        tryReveal();
    }

    /** Liste kaymadan yalnızca kısa vurgu (çalan şarkı değişince kullanılır). */
    public void markHighlightOnly(File f) {
        revealPath = f.getAbsolutePath();
        revealScroll = false;
        tryReveal();
    }
    private boolean revealScroll = true;

    private void tryReveal() {
        if (revealPath == null) return;
        for (int i = 0; i < shown.size(); i++) {
            if (shown.get(i).f.getAbsolutePath().equals(revealPath)) {
                highlightPath = revealPath;
                highlightUntil = android.os.SystemClock.uptimeMillis() + 3500;
                final int idx = i;
                if (revealScroll) list.post(() -> list.setSelectionFromTop(idx / Math.max(1, curCols), Theme.dp(140)));
                adapter.notifyDataSetChanged();
                list.postDelayed(() -> adapter.notifyDataSetChanged(), 3600);
                revealPath = null;
                return;
            }
        }
    }

    private void applyView(boolean restoreScroll) {
        if (refreshCols()) list.setAdapter(adapter);
        shown.clear();
        if (tree()) {
            List<Entry> top = new ArrayList<>();
            for (Entry e : all) {
                if (!filter.isEmpty() && !matchAll(e.name, filter)) continue;
                top.add(e);
            }
            sortList(top);
            for (Entry e : top) addTree(e, 0);
        } else {
            for (Entry e : all) {
                if (!filter.isEmpty() && !matchAll(e.name, filter)) continue;
                e.depth = 0;
                shown.add(e);
            }
            if (!(searchMode && listLabel != null)) sortShown();
        }
        // seçimden kaybolanları ele
        Set<String> valid = new LinkedHashSet<>();
        for (Entry e : shown) valid.add(e.f.getAbsolutePath());
        selected.retainAll(valid);
        adapter.notifyDataSetChanged();
        buildCrumbs();
        updateEmpty();
        if (restoreScroll && tree()) {
            scrollToCurrent();
        } else if (restoreScroll && dir != null && !searchMode) {
            int[] m = scrollMem.get(dir.getAbsolutePath());
            if (m != null) list.setSelectionFromTop(m[0] / Math.max(1, curCols), m[1]); else list.setSelection(0);
        } else if (restoreScroll) {
            list.setSelection(0);
        }
        tryReveal();
        host.onSelectionChanged(this);
    }

    private void sortShown() { sortList(shown); }

    private void sortList(List<Entry> target) {
        final int[] so = sortOf(dir);
        final int mode = so[0];
        final boolean asc = so[1] == 1;
        final boolean dl = dir != null && dir.equals(new File(Storage.primary(), "Download"));
        Collections.sort(target, new Comparator<Entry>() {
            @Override public int compare(Entry a, Entry b) {
                if (a.dir != b.dir) return a.dir ? -1 : 1;
                if (a.dir && dl) return Utils.natural(a.name, b.name);   // Download: klasörler hep A-Z
                int c;
                switch (mode) {
                    case SORT_DATE: c = Long.compare(a.mtime, b.mtime); break;
                    case SORT_SIZE: c = Long.compare(a.size, b.size); break;
                    case SORT_TYPE:
                        c = Utils.ext(a.name).compareTo(Utils.ext(b.name));
                        if (c == 0) c = Utils.natural(a.name, b.name);
                        break;
                    default: c = Utils.natural(a.name, b.name);
                }
                if (c == 0) c = Utils.natural(a.name, b.name);
                return asc ? c : -c;
            }
        });
    }

    public void resort() {
        applyView(false);
    }

    private void updateEmpty() {
        if (loading) {
            empty.setText(searchMode ? "Aranıyor…" : "");
            empty.setVisibility(searchMode ? VISIBLE : GONE);
        } else if (unreadable && !searchMode) {
            empty.setText("Bu klasör okunamıyor.\nİzin ya da sistem kısıtlaması olabilir.");
            empty.setVisibility(VISIBLE);
        } else if (shown.isEmpty()) {
            empty.setText(searchMode ? (listLabel != null ? "Liste boş" : "Sonuç bulunamadı") : (filter.isEmpty() ? "Bu klasör boş" : "Eşleşen dosya yok"));
            empty.setVisibility(VISIBLE);
        } else {
            empty.setVisibility(GONE);
        }
        int folders = 0;
        for (Entry e : shown) if (e.dir) folders++;
        countView.setText(loading ? "" : (shown.size() + " öğe"));
    }

    private void buildCrumbs() {
        crumbRow.removeAllViews();
        Context c = getContext();
        if (listsMode && searchMode && listBar != null) {
            crumbRow.setPadding(Theme.dp(8), 0, Theme.dp(110), 0);
            FrameLayout.LayoutParams cp2 = (FrameLayout.LayoutParams) countView.getLayoutParams();
            if (cp2.rightMargin != Theme.dp(40)) { cp2.rightMargin = Theme.dp(40); countView.setLayoutParams(cp2); }
            TextView x = Theme.text(c, "✕", 14, Theme.TEXT2, true);
            x.setGravity(Gravity.CENTER);
            x.setPadding(Theme.dp(11), Theme.dp(6), Theme.dp(11), Theme.dp(6));
            x.setBackground(Theme.rippleRound(Theme.SURFACE2, 16));
            x.setOnClickListener(v -> exitSearch());
            crumbRow.addView(x);
            View act = null;
            for (String[] it : listBar.items()) {
                final String key = it[0];
                final boolean on = key.equals(listKey) || (albumDetail && "@albums".equals(key));
                TextView t = Theme.text(c, it[1], 13, on ? Color.WHITE : Theme.TEXT2, true);
                t.setPadding(Theme.dp(13), Theme.dp(6), Theme.dp(13), Theme.dp(6));
                t.setBackground(on ? Theme.rippleRound(Theme.ACCENT, 16) : Theme.rippleRound(Theme.SURFACE2, 16));
                t.setOnClickListener(v -> { if (!on || albumDetail) listBar.pick(key); });
                LayoutParams lp = new LayoutParams(-2, -2);
                lp.leftMargin = Theme.dp(6);
                crumbRow.addView(t, lp);
                if (on) act = t;
            }
            final View fa = act;
            if (fa != null) crumbScroll.post(() -> crumbScroll.smoothScrollTo(Math.max(0, fa.getLeft() - Theme.dp(60)), 0));
            return;
        }
        if (searchMode) {
            TextView t = Theme.text(c, listLabel != null ? "♫  Oynatma listesi: " + listLabel + "  ✕" : "Arama: “" + searchQuery + "”  ✕", 13, Color.WHITE, true);
            t.setPadding(Theme.dp(14), Theme.dp(7), Theme.dp(14), Theme.dp(7));
            t.setBackground(Theme.rippleRound(Theme.ACCENT, 16));
            t.setOnClickListener(v -> exitSearch());
            crumbRow.addView(t);
            return;
        }
        if (dir == null) return;
        List<Object[]> cr = Storage.crumbs(dir, host.roots());
        for (int i = 0; i < cr.size(); i++) {
            final File target = (File) cr.get(i)[1];
            boolean last = i == cr.size() - 1;
            if (i > 0) {
                IconView ch = new IconView(c, IconView.CHEVRON, Theme.TEXT3);
                crumbRow.addView(ch, new LayoutParams(Theme.dp(16), Theme.dp(16)));
            }
            final boolean xpl = Theme.xplore();
            TextView t = Theme.text(c, (String) cr.get(i)[0], 14, xpl ? (Theme.light ? (last ? 0xFF0B3C8C : 0xFF1B4F9C) : (last ? 0xFFFFFFFF : 0xFFBBD7FA)) : (last ? Theme.TEXT : Theme.TEXT2), last);
            t.setPadding(Theme.dp(11), Theme.dp(7), Theme.dp(11), Theme.dp(7));
            if (xpl) t.setBackground(Theme.rippleRound(Theme.light ? (last ? 0xFF9FC5F2 : 0xFFC9DFF7) : (last ? 0xFF2D5FA8 : 0xFF1B3A66), 12));
            else t.setBackground(last ? Theme.rippleRound(Theme.SURFACE3, 16) : Theme.ripple(Theme.rounded(Color.TRANSPARENT, 16), 16));
            t.setOnClickListener(v -> { if (!target.equals(dir)) open(target); });
            crumbRow.addView(t);
        }
        crumbScroll.post(() -> crumbScroll.fullScroll(View.FOCUS_RIGHT));
    }

    private void onClickItem(int pos) {
        if (pos < 0 || pos >= shown.size()) return;
        Entry e = shown.get(pos);
        if (!selected.isEmpty() || selectMode) {
            toggle(e);
            return;
        }
        if (e.album != null) { showAlbumDetail(e.album, e.albumFiles); return; }
        if (e.dir && tree()) {
            String key = e.f.getAbsolutePath();
            if (e.f.equals(dir)) {   // bulunduğun klasöre tekrar dokun: kapat / aç
                if (!expanded.remove(key)) expanded.add(key);
                applyView(false);
            } else {
                expanded.add(key);
                if (!treeQuiet(e.f, true, false)) open(e.f);
            }
            return;
        }
        if (e.dir) {
            if (searchMode) {
                searchMode = false;
                gen.incrementAndGet();
                open(e.f, false);
            } else {
                open(e.f);
            }
        } else {
            List<File> same = new ArrayList<>();
            for (Entry x : shown) if (!x.dir && x.kind == e.kind) same.add(x.f);
            host.onOpenFile(this, e.f, same);
        }
    }

    private float lastX, lastY;

    private void onLongItem(int pos) {
        if (pos < 0 || pos >= shown.size()) return;
        if (shown.get(pos).album != null) return;
        // satıra uzun bas: çoklu seçim başlar / seçime ekler-çıkarır
        toggle(shown.get(pos));
    }

    /** Albüm resmine uzun bas: sağ tık menüsü. */
    private void onLongTile(int pos) {
        if (pos < 0 || pos >= shown.size()) return;
        host.onItemMenu(this, shown.get(pos).f, lastX, lastY);
    }

    /** Yalnızca bu öğeyi seçili yapar. */
    public void selectOnly(File f) {
        selected.clear();
        selected.add(f.getAbsolutePath());
        adapter.notifyDataSetChanged();
        host.onSelectionChanged(this);
    }

    /** Bu öğeye dokunulmuş gibi açar (klasörse girer, dosyaysa çalar/açar). */
    public void openItem(File f) {
        for (int i = 0; i < shown.size(); i++) {
            if (shown.get(i).f.equals(f)) {
                Set<String> keep = new LinkedHashSet<>(selected);
                selected.clear();
                onClickItem(i);
                selected.addAll(keep);
                return;
            }
        }
    }

    // ---- parmakla sürükleyerek çoklu seçim (seçim modu açıkken, satırın sol kenarından)
    private boolean dsArmed, dsOn, dsSelect;
    private int dsStart = -1, dsLast = -1;
    private float dsX0, dsY0, dsY;
    private final Runnable dsTick = new Runnable() {
        @Override public void run() {
            if (!dsOn) return;
            int edge = Theme.dp(72), h = list.getHeight();
            if (dsY < edge) list.scrollListBy(-Theme.dp(16));
            else if (dsY > h - edge) list.scrollListBy(Theme.dp(16));
            dsApply();
            list.postDelayed(this, 16);
        }
    };

    private void dsApply() {
        int cur = list.pointToPosition(Theme.dp(120), (int) Math.max(0, Math.min(list.getHeight() - 1, dsY)));
        if (cur < 0) return;
        cur = Math.min(cur, shown.size() - 1);
        int lo = Math.min(dsStart, cur), hi = Math.max(dsStart, cur);
        boolean changed = false;
        for (int i = lo; i <= hi; i++) changed |= dsSet(i, dsSelect);
        // imleç geri dönünce aradan çıkanları eski haline getir
        int plo = Math.min(dsStart, dsLast), phi = Math.max(dsStart, dsLast);
        for (int i = plo; i <= phi; i++) if (i < lo || i > hi) changed |= dsSet(i, !dsSelect);
        dsLast = cur;
        if (changed) { adapter.notifyDataSetChanged(); host.onSelectionChanged(this); }
    }

    private boolean dsSet(int i, boolean on) {
        if (i < 0 || i >= shown.size()) return false;
        String p = shown.get(i).f.getAbsolutePath();
        return on ? selected.add(p) : selected.remove(p);
    }

    /** 0: dokunuşa karışma, 1: sürükleyerek seçim az önce başladı, 2: sürükleyerek seçim sürüyor. */
    private int dragSel(android.view.MotionEvent ev) {
        switch (ev.getActionMasked()) {
            case android.view.MotionEvent.ACTION_DOWN:
                dsOn = false;
                dsArmed = !selected.isEmpty() && curCols == 1 && !searchMode && ev.getX() < list.getWidth() - Theme.dp(36);   // satırın her yerinden (sağ kenardaki kaydırma tutamağı hariç)
                dsX0 = ev.getX(); dsY0 = ev.getY(); dsY = dsY0;
                return 0;
            case android.view.MotionEvent.ACTION_MOVE: {
                dsY = ev.getY();
                if (dsOn) return 2;
                if (!dsArmed) return 0;
                float dy = Math.abs(ev.getY() - dsY0), dx = Math.abs(ev.getX() - dsX0);
                if (dy > Theme.dp(10) && dy > dx) {
                    int pos = list.pointToPosition((int) dsX0, (int) dsY0);
                    if (pos < 0 || pos >= shown.size()) { dsArmed = false; return 0; }
                    dsOn = true;
                    dsStart = pos; dsLast = pos;
                    dsSelect = !selected.contains(shown.get(pos).f.getAbsolutePath());
                    for (android.view.ViewParent pr = list.getParent(); pr != null; pr = pr.getParent()) pr.requestDisallowInterceptTouchEvent(true);
                    list.performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK);
                    dsApply();
                    list.removeCallbacks(dsTick);
                    list.post(dsTick);
                    return 1;
                }
                return 0;
            }
            case android.view.MotionEvent.ACTION_UP:
            case android.view.MotionEvent.ACTION_CANCEL:
                boolean was = dsOn;
                dsOn = false; dsArmed = false;
                list.removeCallbacks(dsTick);
                return was ? 2 : 0;
            default:
                return dsOn ? 2 : 0;
        }
    }

    private void toggle(Entry e) {
        String p = e.f.getAbsolutePath();
        if (!selected.remove(p)) selected.add(p);
        adapter.notifyDataSetChanged();
        host.onSelectionChanged(this);
    }

    public void refreshVisible() { adapter.notifyDataSetChanged(); }

    // ------------------------------------------------------------ satır

    /** Sol tutamaca uzun basıp sürükleyince şarkı listede yer değiştirir. */
    private void attachGrip(final Row r, final int pos) {
        final float[] st = new float[1];
        final boolean[] on = new boolean[1];
        final Runnable fire = () -> {
            on[0] = true;
            r.performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS);
            r.setElevation(Theme.dp(10));
            r.animate().scaleX(1.03f).scaleY(1.03f).setDuration(120).start();
            for (View p = r; p.getParent() instanceof View; p = (View) p.getParent()) p.getParent().requestDisallowInterceptTouchEvent(true);
        };
        r.grip.setOnTouchListener((v, e) -> {
            switch (e.getActionMasked()) {
                case android.view.MotionEvent.ACTION_DOWN:
                    on[0] = false; st[0] = e.getRawY();
                    v.postDelayed(fire, 330);
                    for (View p = v; p.getParent() instanceof View; p = (View) p.getParent()) p.getParent().requestDisallowInterceptTouchEvent(true);
                    return true;
                case android.view.MotionEvent.ACTION_MOVE:
                    if (on[0]) r.setTranslationY(e.getRawY() - st[0]);
                    else if (Math.abs(e.getRawY() - st[0]) > Theme.dp(10)) v.removeCallbacks(fire);
                    return true;
                case android.view.MotionEvent.ACTION_UP:
                case android.view.MotionEvent.ACTION_CANCEL: {
                    v.removeCallbacks(fire);
                    if (!on[0]) return true;
                    float dy = e.getRawY() - st[0];
                    r.animate().cancel();
                    r.setTranslationY(0); r.setScaleX(1f); r.setScaleY(1f); r.setElevation(0);
                    if (e.getActionMasked() == android.view.MotionEvent.ACTION_UP) {
                        int to = Math.max(0, Math.min(shown.size() - 1, pos + Math.round(dy / Math.max(1, r.getHeight()))));
                        if (to != pos) moveInList(pos, to);
                    }
                    return true;
                }
            }
            return true;
        });
    }

    private void moveInList(int from, int to) {
        if (listEdit == null || from < 0 || from >= shown.size()) return;
        List<String> ps = Playlists.get(listEdit);
        int pf = ps.indexOf(shown.get(from).f.getAbsolutePath());
        int pt = ps.indexOf(shown.get(to).f.getAbsolutePath());
        if (pf >= 0 && pt >= 0) Playlists.move(listEdit, pf, pt);
        Entry e = all.remove(all.indexOf(shown.get(from)));
        int ti = all.indexOf(shown.get(to < from ? to : to));
        all.add(to > from ? ti + 1 : ti, e);
        applyView(false);
    }

    private final class Row extends LinearLayout {
        final FrameLayout tile;
        final ImageView img;
        final IconView icon;
        final ImageView thumb;
        final MarqueeText title;
        final TextView sub1, sub2, right;
        String path = "";
        int treeDepth, treeMark;
        boolean blockEnd;
        final FrameLayout chk;
        final IconView chkIcon;
        final FrameLayout grip;
        private final android.graphics.Paint linePaint = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);

        @Override protected void dispatchDraw(android.graphics.Canvas cv) {
            super.dispatchDraw(cv);
            if (treeMark > 0) {   // bulunduğun klasör ve içindekiler: turuncu/vurgulu çerçeve
                linePaint.setColor(Theme.ACCENT);
                float sw = Theme.dp(2);
                linePaint.setStrokeWidth(sw);
                int hh = getHeight(), ww = getWidth();
                cv.drawLine(sw / 2f, 0, sw / 2f, hh, linePaint);
                cv.drawLine(ww - sw / 2f, 0, ww - sw / 2f, hh, linePaint);
                if (treeMark == 2) cv.drawLine(0, sw / 2f, ww, sw / 2f, linePaint);
                if (blockEnd) cv.drawLine(0, hh - sw / 2f, ww, hh - sw / 2f, linePaint);
            }
            if (treeDepth <= 0) return;
            linePaint.setColor(Theme.light ? 0xFFA9743A : 0xFF8A6A45);
            linePaint.setStrokeWidth(Math.max(1f, Theme.dp(1.2f)));
            int h = getHeight();
            for (int l = 0; l < treeDepth; l++) {
                float x = Theme.dp(12) + l * Theme.dp(18) + Theme.dp(9);
                cv.drawLine(x, 0, x, l == treeDepth - 1 ? h / 2f : h, linePaint);
            }
            float x = Theme.dp(12) + (treeDepth - 1) * Theme.dp(18) + Theme.dp(9);
            cv.drawLine(x, h / 2f, x + Theme.dp(9), h / 2f, linePaint);
        }

        Row(Context c) {
            super(c);
            setOrientation(HORIZONTAL);
            setGravity(Gravity.CENTER_VERTICAL);
            setPadding(Theme.dp(12), Math.round(Theme.dp(7) * Theme.densityScale), Theme.dp(12), Math.round(Theme.dp(7) * Theme.densityScale));
            grip = new FrameLayout(c);
            grip.addView(new IconView(c, IconView.MENU, Theme.TEXT3), new FrameLayout.LayoutParams(Theme.dp(18), Theme.dp(18), Gravity.CENTER));
            grip.setBackground(Theme.rounded(0x1A808080, 8));
            LayoutParams gp = new LayoutParams(Theme.dp(26), Theme.dp(44));
            gp.rightMargin = Theme.dp(8);
            addView(grip, gp);
            grip.setVisibility(GONE);
            tile = new FrameLayout(c);
            img = new ImageView(c);
            img.setScaleType(ImageView.ScaleType.CENTER_CROP);
            img.setVisibility(GONE);
            icon = new IconView(c, IconView.FILE);
            tile.addView(img, new FrameLayout.LayoutParams(-1, -1));
            FrameLayout.LayoutParams ip = new FrameLayout.LayoutParams(Theme.dp(26), Theme.dp(26));
            ip.gravity = Gravity.CENTER;
            tile.addView(icon, ip);
            thumb = new ImageView(c);
            thumb.setScaleType(ImageView.ScaleType.CENTER_CROP);
            thumb.setPadding(Theme.dp(1.5f), Theme.dp(1.5f), Theme.dp(1.5f), Theme.dp(1.5f));
            thumb.setBackground(Theme.rounded(0xFFFFFFFF, 6));
            thumb.setClipToOutline(true);
            thumb.setOutlineProvider(new android.view.ViewOutlineProvider() {
                @Override public void getOutline(View v, android.graphics.Outline o) { o.setRoundRect(0, 0, v.getWidth(), v.getHeight(), Theme.dp(6)); }
            });
            thumb.setVisibility(GONE);
            FrameLayout.LayoutParams thp = new FrameLayout.LayoutParams(Theme.dp(26), Theme.dp(26));
            thp.gravity = Gravity.END | Gravity.BOTTOM;
            thp.setMargins(0, 0, Theme.dp(1), Theme.dp(2));
            tile.addView(thumb, thp);
            addView(tile, new LayoutParams(Theme.dp(50), Theme.dp(50)));
            LinearLayout col = new LinearLayout(c);
            col.setOrientation(VERTICAL);
            title = new MarqueeText(c);
            title.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 15);
            title.setTextColor(Theme.TEXT);
            title.setIncludeFontPadding(false);
            sub1 = Theme.text(c, "", 12, Theme.TEXT2, false);
            sub1.setSingleLine(true);
            sub1.setEllipsize(TextUtils.TruncateAt.END);
            sub2 = Theme.text(c, "", 11, Theme.TEXT3, false);
            sub2.setSingleLine(true);
            sub2.setEllipsize(TextUtils.TruncateAt.END);
            col.addView(title);
            LayoutParams l1 = new LayoutParams(-1, -2);
            l1.topMargin = Theme.dp(3);
            col.addView(sub1, l1);
            col.addView(sub2, l1);
            LayoutParams cp = new LayoutParams(0, -2, 1f);
            cp.leftMargin = Theme.dp(13);
            addView(col, cp);
            right = Theme.text(c, "", 11, Theme.TEXT3, false);
            right.setGravity(Gravity.END);
            LayoutParams rp = new LayoutParams(-2, -2);
            rp.leftMargin = Theme.dp(8);
            addView(right, rp);
            chk = new FrameLayout(c);
            chkIcon = new IconView(c, IconView.CHECK, 0x44808080);
            chk.addView(chkIcon, new FrameLayout.LayoutParams(Theme.dp(22), Theme.dp(22), Gravity.CENTER));
            addView(chk, new LayoutParams(Theme.dp(40), Theme.dp(40)));
            chk.setVisibility(GONE);
        }

        void setCompact(boolean on) {
            LayoutParams tl = (LayoutParams) tile.getLayoutParams();
            int t = Theme.dp(on ? 34 : 50);
            if (tl.width != t) { tl.width = t; tl.height = t; tile.setLayoutParams(tl); }
            int pv = Math.round(Theme.dp(on ? 2.5f : 7) * Theme.densityScale);
            if (getPaddingTop() != pv) setPadding(getPaddingLeft(), pv, getPaddingRight(), pv);
            title.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, on ? 14 : 15);
            if (on) {
                sub1.setVisibility(GONE);
                sub2.setVisibility(GONE);
                thumb.setVisibility(GONE);
                int w = icon.getLayoutParams().width;
                iconSize(w > Theme.dp(30) ? 30 : 18);
            } else sub1.setVisibility(VISIBLE);
        }

        void iconSize(int dp) {
            android.view.ViewGroup.LayoutParams lp = icon.getLayoutParams();
            int px = Theme.dp(dp);
            if (lp != null && lp.width != px) { lp.width = px; lp.height = px; icon.setLayoutParams(lp); }
        }

        void tileStyle(int bg, int iconKind, int iconColor) {
            thumb.setVisibility(GONE);
            thumb.setImageDrawable(null);
            tile.setBackground(Theme.rounded(bg, 14));
            icon.set(iconKind).tint(iconColor);
            icon.setVisibility(VISIBLE);
            img.setVisibility(GONE);
            img.setImageDrawable(null);
        }

        /** Kırpmadan, kutusuz göster (zip simgesi gibi hazır çizimler). */
        void showPlain(Bitmap b) {
            if (b == null) return;
            img.setScaleType(ImageView.ScaleType.FIT_CENTER);
            img.setPadding(Theme.dp(2), Theme.dp(2), Theme.dp(2), Theme.dp(2));
            img.setImageBitmap(b);
            img.setVisibility(VISIBLE);
            icon.setVisibility(GONE);
            tile.setBackground(null);
            tile.setClipToOutline(false);
        }

        void showBitmap(Bitmap b) {
            if (b == null) return;
            img.setScaleType(ImageView.ScaleType.CENTER_CROP);
            img.setPadding(0, 0, 0, 0);
            img.setImageBitmap(b);
            img.setVisibility(VISIBLE);
            icon.setVisibility(GONE);
            GradientDrawable clip = Theme.rounded(Theme.SURFACE3, 14);
            tile.setBackground(clip);
            tile.setClipToOutline(true);
            tile.setOutlineProvider(new android.view.ViewOutlineProvider() {
                @Override public void getOutline(View v, android.graphics.Outline o) {
                    o.setRoundRect(0, 0, v.getWidth(), v.getHeight(), Theme.dp(14));
                }
            });
        }
    }

    /** Klasör simgesinin köşesine, içindeki gerçek içeriğin küçük resmini koyar (fotoğraf, albüm kapağı, e-kitap kapağı). */
    private void folderThumb(final Row r, FolderStats.Stat st, final String path) {
        int dom = FolderStats.dominant(st);
        File s = dom == 1 ? st.sampleImg : dom == 0 ? st.sampleAudio : dom == 4 ? st.sampleEbook : null;
        if (s == null) return;
        final File sf = s;
        if (dom == 1) {
            Bitmap cb = Thumbs.get().cachedBitmap(sf);
            if (cb != null) setThumb(r, cb, path);
            else Thumbs.get().loadImage(sf, 96, (m, b) -> { if (b != null) setThumb(r, b, path); });
        } else if (dom == 0) {
            Thumbs.Meta m0 = Thumbs.get().cachedMeta(sf);
            if (m0 != null && m0.cover != null) setThumb(r, m0.cover, path);
            else Thumbs.get().loadAudio(sf, (mm, b) -> { Bitmap cv = mm != null && mm.cover != null ? mm.cover : b; if (cv != null) setThumb(r, cv, path); });
        } else {
            Bitmap pc = EbookStats.cachedCover(sf);
            if (pc != null) setThumb(r, pc, path);
            else EbookStats.cover(sf, 96, b -> { if (b != null) setThumb(r, b, path); });
        }
    }

    private void setThumb(Row r, Bitmap b, String path) {
        if (!path.equals(r.path) || selected.contains(path)) return;
        r.thumb.setImageBitmap(b);
        r.thumb.setVisibility(View.VISIBLE);
        r.icon.set(IconView.FOLDER2).tint(0xFF4FC3F7);   // vektör rozet yerine gerçek önizleme
    }

    private static String pdfLine(int pages, Entry e) {
        return (EbookStats.isEbook(pages) ? "E-kitap  ·  " : "PDF  ·  ") + pages + " sayfa  ·  " + Utils.size(e.size) + "  ·  " + Utils.date(e.mtime);
    }

    /** Klasör simgesi: içi boşsa düz; müzik/fotoğraf/belge çoğunluktaysa sağ köşede rozetli. */
    private static int folderIcon(FolderStats.Stat st) {
        switch (FolderStats.dominant(st)) {
            case 0: return IconView.FOLDER2_MUSIC;
            case 1: return IconView.FOLDER2_PHOTO;
            case 3: return IconView.FOLDER2_DOC;
            case 4: return IconView.FOLDER2_EBOOK;
            default: return IconView.FOLDER2;
        }
    }

    private static int tint(int kind) {
        switch (kind) {
            case Utils.K_FOLDER: return Theme.ACCENT;
            case Utils.K_AUDIO: return Theme.ACCENT2;
            case Utils.K_IMAGE: return 0xFF4ADE80;
            case Utils.K_VIDEO: return 0xFFFB7185;
            case Utils.K_ARCHIVE: return Theme.WARN;
            case Utils.K_APK: return 0xFF34D399;
            case Utils.K_TEXT: return 0xFF60A5FA;
            default: return Theme.TEXT2;
        }
    }

    private static Bitmap zipBmp;
    private static boolean zipTried;

    /** assets/ic_zip_file.png: zip dosyalarının liste simgesi. */
    private static Bitmap zipBitmap(android.content.Context c) {
        if (!zipTried) {
            zipTried = true;
            try (java.io.InputStream in = c.getAssets().open("ic_zip_file.png")) {
                zipBmp = android.graphics.BitmapFactory.decodeStream(in);
            } catch (Throwable ignored) { }
        }
        return zipBmp;
    }

    private static int iconFor(int kind) {
        switch (kind) {
            case Utils.K_FOLDER: return IconView.FOLDER;
            case Utils.K_AUDIO: return IconView.NOTE;
            case Utils.K_IMAGE: return IconView.IMAGE;
            case Utils.K_VIDEO: return IconView.VIDEO;
            case Utils.K_ARCHIVE: return IconView.ARCHIVE;
            case Utils.K_APK: return IconView.APK;
            case Utils.K_TEXT: return IconView.TEXTFILE;
            default: return IconView.FILE;
        }
    }

    // ------------------------------------------------------------ ızgara

    /** Sağ kenarda kendi çizdiğimiz kaydırma tutamacı: sütuna dokununca canlanır, kullanım sonrası yavaşça solar, bir kez yanıp sönüp hep soluk kalır. */
    private final class FastThumb extends View {
        private final android.graphics.Paint p = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        private final android.graphics.Paint tp = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        private float frac, live;      // konum 0..1, canlılık 0 (soluk) .. 1 (belirgin)
        private boolean drag, hidden = true;
        private float grab;   // parmağın tutamaç içindeki yeri (tutunca zıplamasın)
        private String label = "";
        private android.animation.ValueAnimator anim;
        private final Runnable fadeStart = () -> fade();

        FastThumb(Context c) {
            super(c);
            tp.setColor(Color.WHITE);
            tp.setTextSize(Theme.dp(18));
            tp.setFakeBoldText(true);
            tp.setTextAlign(android.graphics.Paint.Align.CENTER);
        }

        private int thumbH() { return Theme.dp(64); }

        private void stopAnim() {
            removeCallbacks(fadeStart);
            if (anim != null) { anim.cancel(); anim = null; }
        }

        /** Belirgin yap (kullanılıyor). */
        void wake() { stopAnim(); live = 1f; invalidate(); }

        /** Kullanım bitti: kısa bekle, sonra solmaya başla. */
        void settle() { if (drag) return; stopAnim(); removeCallbacks(fadeStart); postDelayed(fadeStart, 1200); }

        private void fade() {
            if (drag) return;
            final android.animation.ValueAnimator a = android.animation.ValueAnimator.ofFloat(live, 0f);
            anim = a;
            a.setDuration(2600);
            a.addUpdateListener(x -> { live = (Float) x.getAnimatedValue(); invalidate(); });
            a.addListener(new android.animation.AnimatorListenerAdapter() {
                boolean cancelled;
                @Override public void onAnimationCancel(android.animation.Animator an) { cancelled = true; }
                @Override public void onAnimationEnd(android.animation.Animator an) { if (!cancelled) blink(); }
            });
            a.start();
        }

        /** Yerini belli etmek için bir kez parlayıp söner, sonra hep soluk kalır. */
        private void blink() {
            final android.animation.ValueAnimator b = android.animation.ValueAnimator.ofFloat(0f, 0.95f, 0f);
            anim = b;
            b.setDuration(800);
            b.setInterpolator(new android.view.animation.AccelerateDecelerateInterpolator());
            b.addUpdateListener(x -> { live = (Float) x.getAnimatedValue(); invalidate(); });
            b.start();
        }

        void sync() {
            int n = adapter.getCount(), vis = list.getChildCount();
            if (n == 0 || vis == 0) { if (!hidden) { hidden = true; invalidate(); } return; }
            int first = list.getFirstVisiblePosition();
            View c0 = list.getChildAt(0);
            View cl = list.getChildAt(vis - 1);
            boolean fits = first == 0 && list.getLastVisiblePosition() == n - 1 && c0.getTop() >= 0 && cl.getBottom() <= list.getHeight();
            if (fits != hidden) { hidden = fits; invalidate(); }
            if (drag) return;
            float off = c0.getHeight() > 0 ? -c0.getTop() / (float) c0.getHeight() : 0f;
            float f = (first + off) / Math.max(1f, n - vis);
            f = Math.max(0f, Math.min(1f, f));
            if (Math.abs(f - frac) > 0.0005f) { frac = f; invalidate(); }
        }

        private String labelFor(int pos) {
            int k = Math.max(0, Math.min(shown.size() - 1, pos * curCols));
            if (shown.isEmpty()) return "";
            Entry e = shown.get(k);
            int mode = dir == null ? SORT_NAME : sortOf(dir)[0];
            switch (mode) {
                case SORT_DATE: return new java.text.SimpleDateFormat("MMM yyyy", new Locale("tr")).format(new java.util.Date(e.mtime));
                case SORT_SIZE: return e.dir ? "Klasör" : Utils.size(e.size);
                case SORT_TYPE: return e.dir ? "Klasör" : Utils.ext(e.name).toUpperCase(new Locale("tr"));
                default: return e.name.isEmpty() ? "" : e.name.substring(0, 1).toUpperCase(new Locale("tr"));
            }
        }

        private void moveTo(float y) {
            int th = thumbH();
            float f = Math.max(0f, Math.min(1f, (y - grab) / Math.max(1f, getHeight() - th)));
            frac = f;
            int n = adapter.getCount();
            int span = Math.max(1, n - Math.max(1, list.getChildCount()));   // sync() ile aynı eşleme: bırakınca tutamaç zıplamasın
            int pos = Math.max(0, Math.min(n - 1, Math.round(f * span)));
            list.setSelectionFromTop(pos, 0);
            label = labelFor(pos);
            invalidate();
        }

        private boolean pending;
        private float dx0, dy0;

        @Override public boolean onTouchEvent(android.view.MotionEvent ev) {
            if (hidden) return false;
            if (!drag && !pending && ev.getActionMasked() == android.view.MotionEvent.ACTION_DOWN && ev.getX() < getWidth() - Theme.dp(34)) return false;
            switch (ev.getActionMasked()) {
                case android.view.MotionEvent.ACTION_DOWN: {
                    int th = thumbH();
                    float top = frac * (getHeight() - th);
                    float y = ev.getY();
                    dx0 = ev.getX(); dy0 = y;
                    if (y >= top - Theme.dp(10) && y <= top + th + Theme.dp(10)) {
                        // tutamacın kendisine dokunuldu: hemen tut
                        grab = y - top;
                        startDrag(y);
                    } else {
                        pending = true;   // sağa-sola kaydırma olabilir: dikey hareket görene kadar bekle
                    }
                    return true;
                }
                case android.view.MotionEvent.ACTION_MOVE:
                    if (drag) { moveTo(ev.getY()); return true; }
                    if (pending) {
                        float ax = Math.abs(ev.getX() - dx0), ay = Math.abs(ev.getY() - dy0);
                        if (ay > Theme.dp(12) && ay > ax * 1.5f) {
                            pending = false;
                            grab = thumbH() / 2f;
                            startDrag(ev.getY());
                        } else if (ax > Theme.dp(12) && ax > ay) {
                            pending = false;   // yatay kaydırma: bırak, üst görünüm devralsın
                            return false;
                        }
                    }
                    return true;
                case android.view.MotionEvent.ACTION_UP:
                case android.view.MotionEvent.ACTION_CANCEL:
                    pending = false;
                    if (drag) { drag = false; settle(); invalidate(); }
                    return true;
                default: return true;
            }
        }

        private void startDrag(float y) {
            drag = true;
            if (getParent() != null) getParent().requestDisallowInterceptTouchEvent(true);
            wake();
            moveTo(y);
        }

        @Override protected void onDraw(android.graphics.Canvas cv) {
            if (hidden || getHeight() <= 0) return;
            int th = thumbH();
            float top = frac * (getHeight() - th);
            // kenara yaslı yarım hap: solda yuvarlak, sağda düz; içinde ▲ ▼ okları
            float w = Theme.dp(8) + live * Theme.dp(5) + (drag ? Theme.dp(3) : 0);
            float right = getWidth();
            android.graphics.RectF r = new android.graphics.RectF(right - w, top, right + w, top + th);
            float rad = Theme.dp(8) + live * Theme.dp(3);
            p.setShader(new android.graphics.LinearGradient(0, top, 0, top + th, Theme.ACCENT, Theme.ACCENT2, android.graphics.Shader.TileMode.CLAMP));
            p.setAlpha(Math.round(60 + 195 * live));
            cv.drawRoundRect(r, rad, rad, p);
            p.setShader(null);
            // oklar
            p.setStyle(android.graphics.Paint.Style.STROKE);
            p.setStrokeCap(android.graphics.Paint.Cap.ROUND);
            p.setStrokeJoin(android.graphics.Paint.Join.ROUND);
            p.setStrokeWidth(Theme.dp(1.6f));
            p.setColor(Color.WHITE);
            p.setAlpha(Math.round(90 + 165 * live));
            float cx = right - w / 2f, cy = top + th / 2f, a = Theme.dp(3f), g = Theme.dp(4);
            android.graphics.Path up = new android.graphics.Path();
            up.moveTo(cx - a, cy - g + a * 0.6f); up.lineTo(cx, cy - g - a * 0.6f); up.lineTo(cx + a, cy - g + a * 0.6f);
            android.graphics.Path dn = new android.graphics.Path();
            dn.moveTo(cx - a, cy + g - a * 0.6f); dn.lineTo(cx, cy + g + a * 0.6f); dn.lineTo(cx + a, cy + g - a * 0.6f);
            cv.drawPath(up, p);
            cv.drawPath(dn, p);
            p.setStyle(android.graphics.Paint.Style.FILL);
            // tutarken yanında baş harf / tarih / boyut balonu
            if (drag && !label.isEmpty()) {
                float tw = tp.measureText(label);
                float bw = Math.max(Theme.dp(44), tw + Theme.dp(22)), bh = Theme.dp(44);
                float bx = r.left - Theme.dp(12) - bw;
                float by = Math.max(0, Math.min(getHeight() - bh, top + th / 2f - bh / 2f));
                // balon sütunun soluna taşar: bu görünüm dar, bu yüzden balon ayrı katmanda çizilir
                bubble(cv, bx, by, bw, bh, tw);
            }
        }

        private void bubble(android.graphics.Canvas cv, float bx, float by, float bw, float bh, float tw) {
            p.setColor(Theme.ACCENT);
            p.setAlpha(245);
            cv.drawRoundRect(new android.graphics.RectF(bx, by, bx + bw, by + bh), bh / 2f, bh / 2f, p);
            cv.drawText(label, bx + bw / 2f, by + bh / 2f + Theme.dp(6), tp);
        }
    }

    private final class Cell extends LinearLayout {
        final FrameLayout box, chk;
        final ImageView img;
        final IconView icon;
        final TextView name, sub;
        String path = "";

        Cell(Context c) {
            super(c);
            setOrientation(VERTICAL);
            setGravity(Gravity.CENTER_HORIZONTAL);
            setPadding(Theme.dp(3), Theme.dp(3), Theme.dp(3), Theme.dp(3));
            box = new FrameLayout(c);
            img = new ImageView(c);
            img.setScaleType(ImageView.ScaleType.CENTER_CROP);
            box.addView(img, new FrameLayout.LayoutParams(-1, -1));
            icon = new IconView(c, IconView.FILE);
            box.addView(icon, new FrameLayout.LayoutParams(Theme.dp(28), Theme.dp(28), Gravity.CENTER));
            chk = new FrameLayout(c);
            chk.setBackground(Theme.rounded(Theme.ACCENT, 12));
            chk.addView(new IconView(c, IconView.CHECK, Color.WHITE), new FrameLayout.LayoutParams(Theme.dp(16), Theme.dp(16), Gravity.CENTER));
            FrameLayout.LayoutParams kp = new FrameLayout.LayoutParams(Theme.dp(24), Theme.dp(24), Gravity.TOP | Gravity.START);
            kp.setMargins(Theme.dp(6), Theme.dp(6), 0, 0);
            box.addView(chk, kp);
            box.setClipToOutline(true);
            box.setOutlineProvider(new android.view.ViewOutlineProvider() {
                @Override public void getOutline(View v, android.graphics.Outline o) { o.setRoundRect(0, 0, v.getWidth(), v.getHeight(), Theme.dp(12)); }
            });
            addView(box, new LayoutParams(-1, Theme.dp(80)));
            name = Theme.text(c, "", 11, Theme.TEXT, false);
            name.setGravity(Gravity.CENTER);
            name.setMaxLines(2);
            name.setEllipsize(TextUtils.TruncateAt.END);
            name.setPadding(Theme.dp(2), Theme.dp(4), Theme.dp(2), 0);
            addView(name, new LayoutParams(-1, -2));
            sub = Theme.text(c, "", 10, Theme.TEXT3, false);
            sub.setGravity(Gravity.CENTER);
            sub.setSingleLine(true);
            addView(sub, new LayoutParams(-1, -2));
            setOnTouchListener((v, ev) -> { lastX = ev.getRawX(); lastY = ev.getRawY(); return false; });
        }

        void showImg(Bitmap b, boolean crop) {
            img.setScaleType(crop ? ImageView.ScaleType.CENTER_CROP : ImageView.ScaleType.FIT_CENTER);
            img.setImageBitmap(b);
            img.setVisibility(VISIBLE);
            icon.setVisibility(GONE);
        }

        void showIcon(int kind, int color, int sizePx) {
            img.setVisibility(GONE);
            img.setImageDrawable(null);
            icon.set(kind).tint(color);
            FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) icon.getLayoutParams();
            if (lp.width != sizePx) { lp.width = sizePx; lp.height = sizePx; icon.setLayoutParams(lp); }
            icon.setVisibility(VISIBLE);
        }
    }

    private final class GridRow extends LinearLayout {
        final Cell[] cells;
        GridRow(Context c, int n) {
            super(c);
            setOrientation(HORIZONTAL);
            setPadding(Theme.dp(8), Theme.dp(3), Theme.dp(8), Theme.dp(3));
            cells = new Cell[n];
            for (int i = 0; i < n; i++) {
                cells[i] = new Cell(c);
                addView(cells[i], new LayoutParams(0, -2, 1f));
            }
        }
    }

    private View gridRow(int row, View cv, ViewGroup parent) {
        GridRow g = cv instanceof GridRow && ((GridRow) cv).cells.length == curCols ? (GridRow) cv : new GridRow(parent.getContext(), curCols);
        int W = list.getWidth() > 0 ? list.getWidth() : getResources().getDisplayMetrics().widthPixels;
        int cw = (W - Theme.dp(16)) / curCols - Theme.dp(6);
        for (int c = 0; c < curCols; c++) {
            int i = row * curCols + c;
            Cell cell = g.cells[c];
            if (i >= shown.size()) { cell.setVisibility(INVISIBLE); cell.setOnClickListener(null); cell.setOnLongClickListener(null); cell.setClickable(false); cell.path = ""; continue; }
            bindCell(cell, shown.get(i), i, cw);
        }
        return g;
    }

    private void bindCell(final Cell c, final Entry e, final int i, int cw) {
        final String path = e.f.getAbsolutePath();
        c.path = path;
        c.setVisibility(VISIBLE);
        c.setOnClickListener(v -> onClickItem(i));
        c.setOnLongClickListener(v -> { onLongItem(i); return true; });
        boolean sel = selected.contains(path);
        c.setBackground(sel ? Theme.rounded(0x338B6CFF, 14) : null);
        c.chk.setVisibility(sel ? VISIBLE : GONE);
        LinearLayout.LayoutParams bl = (LinearLayout.LayoutParams) c.box.getLayoutParams();
        if (bl.height != cw) { bl.height = cw; c.box.setLayoutParams(bl); }
        c.name.setText(e.name);
        c.name.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, curCols >= 4 ? 10.5f : curCols == 3 ? 11.5f : 13f);
        c.name.setTextColor(Theme.TEXT);
        c.sub.setText(e.album != null ? e.albumSub : (e.dir || curCols >= 4 ? "" : Utils.size(e.size)));
        c.sub.setVisibility(curCols >= 4 ? GONE : VISIBLE);
        final int px = Math.max(Theme.dp(96), cw);
        final int big = Math.round(cw * 0.8f);
        c.box.setBackground(Theme.rounded(Theme.SURFACE2, 12));
        c.showIcon(iconFor(e.kind), tint(e.kind), Math.round(cw * 0.36f));
        if (e.dir) {
            c.box.setBackground(null);
            FolderStats.Stat fs0 = FolderStats.cached(e.f);
            c.showIcon(folderIcon(fs0), 0xFF4FC3F7, big);
            if (fs0 == null) FolderStats.get(e.f, st -> { if (path.equals(c.path)) c.showIcon(folderIcon(st), 0xFF4FC3F7, big); });
        } else if (e.kind == Utils.K_IMAGE || e.kind == Utils.K_VIDEO) {
            Bitmap b = Thumbs.get().cachedBig(e.f, px);
            if (b != null) c.showImg(b, true);
            else Thumbs.get().loadBig(e.f, px, (m, bm) -> { if (bm != null && path.equals(c.path)) c.showImg(bm, true); });
        } else if (e.kind == Utils.K_AUDIO) {
            Thumbs.Meta m = Thumbs.get().cachedMeta(e.f);
            if (m != null && m.cover != null) c.showImg(m.cover, true);
            else if (m == null) Thumbs.get().loadAudio(e.f, (mm, b) -> { Bitmap cv = mm != null && mm.cover != null ? mm.cover : b; if (cv != null && path.equals(c.path)) c.showImg(cv, true); });
        } else if (EbookStats.isPdf(e.f)) {
            Bitmap pc = EbookStats.cachedCover(e.f);
            if (pc != null) c.showImg(pc, true);
            else EbookStats.cover(e.f, Math.max(160, cw), b -> { if (b != null && path.equals(c.path)) c.showImg(b, true); });
        } else if (e.kind == Utils.K_ARCHIVE && Utils.ext(e.name).equals("zip") && zipBitmap(c.getContext()) != null) {
            c.box.setBackground(null);
            c.showImg(zipBitmap(c.getContext()), false);
        }
    }

    private final class Adapter extends BaseAdapter {
        @Override public int getCount() { return curCols == 1 ? shown.size() : (shown.size() + curCols - 1) / curCols; }
        @Override public Object getItem(int i) { int k = i * curCols; return k < shown.size() ? shown.get(k) : null; }
        @Override public long getItemId(int i) { return i; }
        @Override public int getViewTypeCount() { return 2; }
        @Override public int getItemViewType(int i) { return curCols == 1 ? 0 : 1; }

        @Override
        public View getView(int pos, View cv, ViewGroup parent) {
            if (curCols > 1) return gridRow(pos, cv, parent);
            Row r = cv instanceof Row ? (Row) cv : new Row(parent.getContext());
            Entry e = shown.get(pos);
            final String path = e.f.getAbsolutePath();
            r.path = path;
            boolean sel = selected.contains(path);
            boolean playing = false;
            if (e.kind == Utils.K_AUDIO) {
                File cur = Player.get(r.getContext()).current();
                playing = cur != null && cur.getAbsolutePath().equals(path);
            }
            boolean flash = path.equals(highlightPath) && android.os.SystemClock.uptimeMillis() < highlightUntil;
            r.setBackground(flash ? Theme.ripple(Theme.rounded((Theme.ACCENT & 0x00FFFFFF) | 0x66000000, 0), 0) : sel ? Theme.ripple(Theme.rounded(0x338B6CFF, 0), 0)
                    : (playing ? Theme.ripple(Theme.rounded(0x1A22D3EE, 0), 0) : Theme.ripple(Theme.rounded(Color.TRANSPARENT, 0), 0)));
            r.setPressed(false);
            final boolean tr = tree();
            r.setPadding(Theme.dp(12) + (tr ? e.depth * Theme.dp(18) : 0), r.getPaddingTop(), r.getPaddingRight(), r.getPaddingBottom());
            r.setPressed(false);
            final boolean xs = Theme.xplore();
            r.treeDepth = tr ? e.depth : 0;
            r.treeMark = tr ? treeMark(e) : 0;
            r.blockEnd = r.treeMark > 0 && (pos + 1 >= shown.size() || treeMark(shown.get(pos + 1)) == 0);
            if (r.treeMark > 0 && !sel && !flash) r.setBackground(Theme.ripple(Theme.rounded((Theme.ACCENT & 0x00FFFFFF) | (r.treeMark == 2 ? 0x2E000000 : 0x12000000), 0), 0));
            final boolean canDrag = searchMode && listEdit != null && filter.isEmpty();
            r.grip.setVisibility(canDrag ? VISIBLE : GONE);
            if (canDrag) attachGrip(r, pos);
            r.chk.setVisibility(xs ? VISIBLE : GONE);
            if (xs) {
                r.chkIcon.tint(sel ? Theme.ACCENT : 0x44808080);
                r.chk.setOnClickListener(v -> toggle(e));
            }
            {
                final int fp = pos;
                if (tr && e.dir) r.tile.setOnClickListener(v -> { if (selected.isEmpty()) open(e.f); else onClickItem(fp); });
                else r.tile.setOnClickListener(v -> {
                    // albüm kapağına dokunmak: çalan şarkıysa duraklat / devam ettir
                    if (e.kind == Utils.K_AUDIO && selected.isEmpty() && !selectMode) {
                        Player pp = Player.get(v.getContext());
                        File c = pp.current();
                        if (c != null && c.getAbsolutePath().equals(path)) { pp.toggle(); adapter.notifyDataSetChanged(); return; }
                    }
                    onClickItem(fp);
                });
                r.tile.setOnLongClickListener(v -> {
                    // e-kitap (PDF) kapağına uzun basınca tam ekran, yüksek çözünürlüklü göster
                    if (!e.dir && EbookStats.isPdf(e.f) && selected.isEmpty() && !selectMode && EbookStats.cachedCover(e.f) != null) {
                        v.performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS);
                        host.onShowCover(e.f);
                        return true;
                    }
                    onLongTile(fp); return true;
                });
            }
            r.title.setText((tr && e.dir ? (expanded.contains(path) ? "▾  " : "▸  ") : "") + e.name);
            r.title.setTextColor(playing ? Theme.ACCENT2 : Theme.TEXT);
            r.title.setActive(playing || sel);
            r.sub2.setVisibility(GONE);
            r.sub1.setTextColor(Theme.TEXT2);
            r.right.setText("");
            int kc = tint(e.kind);

            if (sel) {
                r.iconSize(26);
                r.tileStyle(Theme.ACCENT, IconView.CHECK, Color.WHITE);
            } else if (e.kind == Utils.K_FOLDER) {
                r.iconSize(46);
                FolderStats.Stat fs0 = FolderStats.cached(e.f);
                r.tileStyle(Color.TRANSPARENT, folderIcon(fs0), 0xFF4FC3F7);
            } else if (e.kind == Utils.K_ARCHIVE && Utils.ext(e.name).equals("zip") && zipBitmap(r.getContext()) != null) {
                r.iconSize(26);
                r.tileStyle(Color.TRANSPARENT, iconFor(e.kind), kc);
                r.showPlain(zipBitmap(r.getContext()));
            } else {
                r.iconSize(26);
                r.tileStyle(Theme.SURFACE2, iconFor(e.kind), kc);
            }

            if (e.dir) {
                String base = Utils.date(e.mtime);
                if (searchMode) base = parentLabel(e.f);
                r.sub1.setText(base);
                Thumbs.Meta m = Thumbs.get().cachedMeta(e.f);
                FolderStats.Stat fsd = FolderStats.cached(e.f);
                if (fsd != null) { r.sub1.setText(FolderStats.text(fsd) + "  ·  " + base); if (!selected.contains(path)) folderThumb(r, fsd, path); }
                else {
                    if (m != null && m.children >= 0) r.sub1.setText(m.children + " öğe  ·  " + base);
                    FolderStats.get(e.f, st -> {
                        if (path.equals(r.path)) {
                            r.sub1.setText(FolderStats.text(st) + "  ·  " + Utils.date(e.mtime));
                            if (!selected.contains(path)) { r.icon.set(folderIcon(st)).tint(0xFF4FC3F7); folderThumb(r, st, path); }
                        }
                    });
                }
            } else if (e.kind == Utils.K_AUDIO) {
                bindAudio(r, e, path, sel);
            } else {
                String s = Utils.size(e.size) + "  ·  " + Utils.date(e.mtime);
                r.sub1.setText(searchMode ? s + "\n" : s);
                if (searchMode) { r.sub1.setText(s); r.sub2.setVisibility(VISIBLE); r.sub2.setText(parentLabel(e.f)); }
                if (EbookStats.isPdf(e.f)) {
                    int pg = EbookStats.cached(e.f);
                    if (pg >= 0) r.sub1.setText(pdfLine(pg, e));
                    else EbookStats.pages(e.f, n -> { if (n >= 0 && path.equals(r.path)) r.sub1.setText(pdfLine(n, e)); });
                    if (!sel) {
                        Bitmap pc = EbookStats.cachedCover(e.f);
                        if (pc != null) r.showBitmap(pc);
                        else EbookStats.cover(e.f, 160, b -> { if (b != null && path.equals(r.path) && !selected.contains(path)) r.showBitmap(b); });
                    }
                }
                if (!sel && (e.kind == Utils.K_IMAGE || e.kind == Utils.K_VIDEO)) {
                    Bitmap cb = Thumbs.get().cachedBitmap(e.f);
                    if (cb != null) r.showBitmap(cb);
                    else Thumbs.get().loadImage(e.f, 160, (m, b) -> {
                        if (b != null && path.equals(r.path) && !selected.contains(path)) r.showBitmap(b);
                    });
                }
            }
            r.setCompact(viewMode() == 0);
            r.jumpDrawablesToCurrentState();
            return r;
        }

        private void bindAudio(Row r, Entry e, String path, boolean sel) {
            Thumbs.Meta m = Thumbs.get().cachedMeta(e.f);
            if (m != null) {
                fillAudio(r, e, m, sel);
            } else {
                r.sub1.setText("Etiket okunuyor…");
                r.sub1.setTextColor(Theme.TEXT3);
                r.sub2.setVisibility(VISIBLE);
                r.sub2.setText(Utils.size(e.size));
                Thumbs.get().loadAudio(e.f, (mm, b) -> {
                    if (path.equals(r.path)) fillAudio(r, e, mm, selected.contains(path));
                });
            }
        }

        private void fillAudio(Row r, Entry e, Thumbs.Meta m, boolean sel) {
            if (e.album != null) {
                r.sub1.setTextColor(Theme.ACCENT2);
                r.sub1.setText(e.albumSub);
                r.sub2.setVisibility(VISIBLE);
                r.sub2.setText(e.albumFiles.size() + " şarkı");
                if (!sel && m.cover != null) r.showBitmap(m.cover);
                return;
            }
            String t;
            if (!m.artist.isEmpty() && !m.title.isEmpty()) {
                t = m.artist + " — " + m.title;
                r.sub1.setTextColor(Theme.ACCENT2);
            } else if (!m.title.isEmpty() || !m.artist.isEmpty()) {
                t = m.title.isEmpty() ? m.artist : m.title;
                r.sub1.setTextColor(Theme.WARN);
            } else {
                t = "Etiket yok";
                r.sub1.setTextColor(Theme.WARN);
            }
            r.sub1.setText(t);
            StringBuilder sb = new StringBuilder();
            if (!m.album.isEmpty()) sb.append(m.album).append("  ·  ");
            if (m.duration > 0) sb.append(Utils.dur(m.duration)).append("  ·  ");
            if (m.bitrate > 0) sb.append(m.bitrate).append(" kbps  ·  ");
            sb.append(Utils.size(e.size));
            if (!m.hasCover) sb.append("  ·  kapak yok");
            r.sub2.setVisibility(VISIBLE);
            r.sub2.setText(searchMode ? parentLabel(e.f) + "  ·  " + sb : sb.toString());
            if (!sel && m.cover != null) r.showBitmap(m.cover);
        }
    }

    private static String parentLabel(File f) {
        File p = f.getParentFile();
        if (p == null) return "";
        String s = p.getAbsolutePath();
        String base = Storage.primary().getAbsolutePath();
        if (s.startsWith(base)) s = "Dahili" + s.substring(base.length());
        return s;
    }
}
