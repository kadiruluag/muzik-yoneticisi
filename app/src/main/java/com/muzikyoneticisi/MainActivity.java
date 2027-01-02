package com.muzikyoneticisi;

import android.Manifest;
import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public class MainActivity extends Activity implements PaneView.Host, PlayerUi.Host {
    private static final int REQ_TAG = 51, REQ_PERM = 52;

    private final Handler main = new Handler(Looper.getMainLooper());
    private FrameLayout rootFrame;
    private LinearLayout column;
    private Pager pager;
    private boolean xp;                 // X-plore düzeni: iki bölme alt alta, sağ araç çubuğu, üst çubukta mini oynatıcı
    private int xpActive;
    private final FrameLayout[] xpHolders = new FrameLayout[2];
    private FrameLayout xpMini;
    private LinearLayout topTc;
    private PaneView[] panes = new PaneView[2];
    private TextView[] tabs = new TextView[2];
    private TextView title, subtitle;
    private LinearLayout topBar, searchBar, selBar, pasteBar;
    private IconView navIcon, sortIcon;
    private FrameLayout sortBtn;
    private EditText searchInput;
    private TextView pasteText;
    private PlayerUi playerUi;
    private FrameLayout drawerHost;
    private LinearLayout drawerPanel;
    private boolean drawerOpen;
    private boolean uiBuilt;
    private List<Storage.Root> roots = new ArrayList<>();
    private final List<File> clip = new ArrayList<>();
    private boolean clipCut;
    private android.widget.CheckBox pasteMove;
    private boolean pasteSync;
    private boolean searchShown;
    private View permView;

    // ------------------------------------------------------------ yaşam döngüsü

    @Override
    protected void onCreate(Bundle b) {
        final Thread.UncaughtExceptionHandler prevH = Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler((t, e) -> {
            try (java.io.PrintWriter w = new java.io.PrintWriter(new java.io.FileWriter(new File(getFilesDir(), "crash.log"), true))) {
                w.println("=== " + new java.util.Date() + " ===");
                e.printStackTrace(w);
            } catch (Throwable ignored) { }
            if (prevH != null) prevH.uncaughtException(t, e);
        });
        super.onCreate(b);
        Prefs.init(this);
        if (!Prefs.flag("sort_reset_306", false)) {   // tek seferlik: tüm klasörler ada göre A-Z, yalnız Download ayrı
            Prefs.putFlag("sort_reset_306", true);
            Prefs.clearPrefix("fsort:", null);
            Prefs.puti("sort", PaneView.SORT_NAME);
            Prefs.putFlag("asc", true);
        }
        Templates.seedBuiltin(this);
        I18n.init(this);
        Playlists.init(this);
        if (I18n.active() && !I18n.hasPack(I18n.lang())) I18n.downloadPack(I18n.lang(), (d, t) -> { }, () -> { });
        Theme.init(this);
        Theme.styleWindow(this);
        rootFrame = new FrameLayout(this);
        rootFrame.setBackground(Theme.pageBg(this));
        if (I18n.isRtl()) rootFrame.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        setContentView(rootFrame);
        if (hasAccess()) buildUi(); else showPermissionScreen();
    }

    private boolean hasAccess() {
        if (Build.VERSION.SDK_INT >= 30) return Environment.isExternalStorageManager();
        return checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED;
    }

    private void showPermissionScreen() {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setGravity(Gravity.CENTER);
        l.setPadding(Theme.dp(32), 0, Theme.dp(32), 0);
        FrameLayout badge = new FrameLayout(this);
        badge.setBackground(Theme.accentGradient(36));
        badge.addView(new IconView(this, IconView.FOLDER, Color.WHITE), new FrameLayout.LayoutParams(Theme.dp(44), Theme.dp(44), Gravity.CENTER));
        l.addView(badge, new LinearLayout.LayoutParams(Theme.dp(96), Theme.dp(96)));
        TextView t = Theme.text(this, "Müzik Yöneticisi", 24, Theme.TEXT, true);
        t.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(-2, -2);
        tp.topMargin = Theme.dp(24);
        l.addView(t, tp);
        TextView d = Theme.text(this, "Müziklerini gezmek, taşımak ve etiketlerini düzenlemek için tüm dosyalara erişim izni gerekiyor.", 14, Theme.TEXT2, false);
        d.setGravity(Gravity.CENTER);
        d.setLineSpacing(Theme.dp(3), 1f);
        LinearLayout.LayoutParams dp = new LinearLayout.LayoutParams(-2, -2);
        dp.topMargin = Theme.dp(10);
        l.addView(d, dp);
        TextView btn = Theme.text(this, "İzin ver", 16, Color.WHITE, true);
        btn.setGravity(Gravity.CENTER);
        btn.setBackground(Theme.ripple(Theme.accentGradient(18), 18));
        btn.setOnClickListener(v -> requestAccess());
        LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(Theme.dp(220), Theme.dp(54));
        bp.topMargin = Theme.dp(30);
        l.addView(btn, bp);
        permView = l;
        rootFrame.addView(l, new FrameLayout.LayoutParams(-1, -1));
    }

    private void requestAccess() {
        if (Build.VERSION.SDK_INT >= 30) {
            try {
                startActivity(new Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, Uri.parse("package:" + getPackageName())));
            } catch (Exception e) {
                startActivity(new Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION));
            }
        } else {
            requestPermissions(new String[]{Manifest.permission.READ_EXTERNAL_STORAGE, Manifest.permission.WRITE_EXTERNAL_STORAGE}, REQ_PERM);
        }
    }

    @Override
    public void onRequestPermissionsResult(int code, String[] perms, int[] res) {
        super.onRequestPermissionsResult(code, perms, res);
        if (hasAccess() && !uiBuilt) {
            if (permView != null) rootFrame.removeView(permView);
            buildUi();
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (rootFrame != null) BassFx.sync(rootFrame);
        if (playerUi != null) playerUi.resumeIfPending();
        if (!uiBuilt && hasAccess()) {
            if (permView != null) rootFrame.removeView(permView);
            buildUi();
        } else if (uiBuilt) {
            roots = Storage.roots(this);
            for (PaneView p : panes) p.reload();
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        BassFx.stop();
        if (uiBuilt) {
            for (int i = 0; i < 2; i++) if (panes[i].dir() != null) Prefs.put("pane" + i, panes[i].dir().getAbsolutePath());
            Prefs.puti("page", xp ? xpActive : pager.page());
        }
    }

    @Override
    protected void onDestroy() {
        if (isChangingConfigurations()) keepSettings();
        super.onDestroy();
        if (playerUi != null) playerUi.destroy();
    }

    // ------------------------------------------------------------ arayüz kurulumu

    private void buildUi() {
        uiBuilt = true; uiBuiltAt = System.currentTimeMillis();
        roots = Storage.roots(this);
        column = new LinearLayout(this);
        column.setOrientation(LinearLayout.VERTICAL);
        rootFrame.addView(column, new FrameLayout.LayoutParams(-1, -1));

        xp = false;   // X-plore düzeni kaldırıldı
        buildTopBar();
        buildSearchBar();
        if (!xp) buildTabs();

        playerUi = new PlayerUi(this, this);
        if (xp) {
            playerUi.slim();
            playerUi.compact.setBackgroundColor(0);
            xpMini = new FrameLayout(this);
            xpMini.addView(playerUi.compact, new FrameLayout.LayoutParams(-1, -2));
            topBar.addView(xpMini, 1, new LinearLayout.LayoutParams(0, -2, 1f));
            playerUi.onCompactVis = this::xpSync;
        } else {
            column.addView(playerUi.compact, 0, new LinearLayout.LayoutParams(-1, -2));   // mini oynatıcı en üstte
        }

        if (xp) {
            LinearLayout body = new LinearLayout(this);
            LinearLayout left = new LinearLayout(this);
            left.setOrientation(LinearLayout.VERTICAL);
            for (int i = 0; i < 2; i++) {
                final int idx = i;
                panes[i] = new PaneView(this, this);
                xpHolders[i] = new FrameLayout(this) {
                    @Override public boolean dispatchTouchEvent(android.view.MotionEvent e) {
                        if (e.getActionMasked() == android.view.MotionEvent.ACTION_DOWN && xpActive != idx) { xpActive = idx; xpMark(); updateBars(); }
                        return super.dispatchTouchEvent(e);
                    }
                };
                xpHolders[i].addView(panes[i], new FrameLayout.LayoutParams(-1, -1));
                LinearLayout.LayoutParams hp = new LinearLayout.LayoutParams(-1, 0, 1f);
                if (i == 1) hp.topMargin = Theme.dp(3);
                left.addView(xpHolders[i], hp);
            }
            body.addView(left, new LinearLayout.LayoutParams(0, -1, 1f));
            body.addView(buildXpTools(), new LinearLayout.LayoutParams(Theme.dp(60), -1));
            column.addView(body, new LinearLayout.LayoutParams(-1, 0, 1f));
            xpActive = Math.max(0, Math.min(1, Prefs.geti("page", 0)));
            xpMark();
        } else {
            pager = new Pager(this);
            pager.listsActive = () -> active().inList();
            pager.listSwipe = this::swipeList;
            for (int i = 0; i < 2; i++) {
                panes[i] = new PaneView(this, this);
                pager.addView(panes[i], new FrameLayout.LayoutParams(-1, -1));
            }
            // iki ayrı klasör sistemi: 1. panel çubuk sağdayken, 2. panel çubuk soldayken; ilk geçişte diğer taraf ana dizinden başlar
            final boolean[] sideSeen = new boolean[2];
            sideSeen[DockMenu.sideRight() ? 0 : 1] = true;
            // çubuğun bulunduğu kenarda panellerin içeriği çubuğun altında kalmasın
            panes[0].setPadding(0, 0, Theme.dp(46), 0);
            panes[1].setPadding(Theme.dp(46), 0, 0, 0);
            pager.setPage(DockMenu.sideRight() ? 0 : 1, false);   // dinleyiciler bağlanmadan: açılışta yarım kurulu arayüze dokunmasın
            pager.setListener(p -> {
                Prefs.put("dock_side", p == 0 ? "right" : "left");
                if (!sideSeen[p]) { sideSeen[p] = true; panes[p].open(Storage.primary()); }
                updateTabs(); updateBars();
            });
            pager.setScrollListener(pos -> {
                if (paneTabs != null) paneTabs.setPos(pos);
                DockMenu.setPos(pos);   // çubuk, paneller parmakla kayarken onlarla birlikte kenardan kenara akar
            });
            DockMenu.tabSel = i -> pager.setPage(1 - pager.page(), true);
            DockMenu.toggle = () -> pager.setPage(1 - pager.page(), true);
            DockMenu.tabLong = i -> { panes[i].open(Storage.primary()); Utils.toast(this, "Kök klasör (0)"); };
            column.addView(pager, new LinearLayout.LayoutParams(-1, 0, 1f));
        }

        DockMenu.anchor = pager != null ? pager : column.getChildAt(column.getChildCount() - 1);
        DockMenu.topView = xp ? null : playerUi.compact;
        DockMenu.popupProbe = playerUi::isPopupShown;
        playerUi.onPopupToggle = DockMenu::refit;
        if (!xp) playerUi.onCompactVis = DockMenu::refit;
        final int[] popSide = {-1};
        DockMenu.follow = pos -> {
            int w = Theme.dp(46);
            // üst çubuklar çubuğun yanında kalır; pozisyonla birlikte kayar
            for (int ci = 0; ci < column.getChildCount(); ci++) {
                View t = column.getChildAt(ci);
                if (t == pager) continue;                      // paneller kendi iç boşluklarıyla çubuğa yer açar
                if (!xp && t == playerUi.compact) continue;    // mini oynatıcı tam genişlik kalır
                if (t == topBar) continue;                     // üst çubuk (şimdi çalıyor şeridi) sağa sola kaydırmadan etkilenmez, sabit kalır
                if (!(t.getLayoutParams() instanceof LinearLayout.LayoutParams)) continue;
                LinearLayout.LayoutParams lp = (LinearLayout.LayoutParams) t.getLayoutParams();
                int r = Math.round(w * (1f - pos)), l = Math.round(w * pos);
                if (lp.rightMargin != r || lp.leftMargin != l) { lp.rightMargin = r; lp.leftMargin = l; t.setLayoutParams(lp); }
            }
            cardMargins(pos);
            // tam ekran oynatıcı pop-up'ı çubuğun karşı tarafındaki alanda açılır
            int side = pos < 0.5f ? 0 : 1;
            if (side != popSide[0] && playerUi != null) { popSide[0] = side; playerUi.setDock(side); }
        };
        buildPasteBar();
        buildSelectionBar();
        buildDrawer();
        rootFrame.addView(playerUi.popup, new FrameLayout.LayoutParams(-1, -1));
        placeMini();

        File music = new File(Storage.primary(), "Music");
        File dl = new File(Storage.primary(), "Download");
        File dMusic = music.isDirectory() ? music : Storage.primary();
        File dDown = dl.isDirectory() ? dl : Storage.primary();
        // açılışta önce görünen panel Download klasörünü gösterir; diğer panel Music klasöründe bekler
        int first = xp ? xpActive : (DockMenu.sideRight() ? 0 : 1);
        panes[first].open(dDown, false);
        panes[1 - first].open(dMusic, false);
        if (!xp) pager.setPage(DockMenu.sideRight() ? 0 : 1, false);   // panel, çubuğun olduğu kenara bağlı
        askNotifPermission();   // izinler yalnızca girişte istenir
        if (reopenSettings) { reopenSettings = false; openSettings(); settingsView.restoreScroll(settingsScroll); }
        updateTabs();
        updateBars();
    }

    private File pick(String saved, File def) {
        if (!saved.isEmpty()) {
            File f = new File(saved);
            if (f.isDirectory()) return f;
        }
        return def;
    }

    private int curPage() { return xp ? xpActive : pager.page(); }
    private PaneView active() { return panes[curPage()]; }
    private PaneView other() { return panes[1 - curPage()]; }

    private void setPage(int i) {
        if (xp) { xpActive = i; xpMark(); updateBars(); } else pager.setPage(i, true);
    }

    private void xpMark() {
        for (int i = 0; i < 2; i++) {
            if (xpHolders[i] == null) continue;
            if (i == xpActive) {
                android.graphics.drawable.GradientDrawable g = new android.graphics.drawable.GradientDrawable();
                g.setColor(Color.TRANSPARENT);
                g.setStroke(Math.max(2, Theme.dp(2)), 0xFFE8821E);
                xpHolders[i].setForeground(g);
            } else xpHolders[i].setForeground(null);
        }
    }

    /** Üst çubuk: mini oynatıcı görünürse başlık gizlenir; seçim modunda ya da çalan yokken başlık görünür. */
    private void xpSync() {
        if (!xp || xpMini == null || topTc == null || panes[curPage()] == null) return;
        boolean mini = playerUi.compact.getVisibility() == View.VISIBLE && !active().inSelection();
        int mv = mini ? View.VISIBLE : View.GONE, tv = mini ? View.GONE : View.VISIBLE;
        if (xpMini.getVisibility() != mv) xpMini.setVisibility(mv);
        if (topTc.getVisibility() != tv) topTc.setVisibility(tv);
    }

    private View xpTool(int icon, String label, int color, Runnable r) {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setGravity(Gravity.CENTER_HORIZONTAL);
        c.setPadding(0, Theme.dp(7), 0, Theme.dp(5));
        c.setBackground(Theme.ripple(Theme.rounded(Color.TRANSPARENT, 10), 10));
        c.addView(new IconView(this, icon, color), new LinearLayout.LayoutParams(Theme.dp(24), Theme.dp(24)));
        TextView t = Theme.text(this, label, 10, Theme.TEXT, false);
        t.setSingleLine(true);
        t.setGravity(Gravity.CENTER);
        t.setEllipsize(android.text.TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(-2, -2);
        tl.topMargin = Theme.dp(2);
        c.addView(t, tl);
        c.setOnClickListener(v -> r.run());
        return c;
    }

    private View buildXpTools() {
        ScrollView sv = new ScrollView(this);
        sv.setVerticalScrollBarEnabled(false);
        sv.setOverScrollMode(View.OVER_SCROLL_NEVER);
        sv.setBackgroundColor(Theme.xpToolBg());
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(Theme.dp(2), Theme.dp(4), Theme.dp(2), Theme.dp(8));
        col.addView(xpTool(IconView.REFRESH, "Yenile", 0xFF60A5FA, () -> { Thumbs.get().clear(); for (PaneView x : panes) x.reload(); }));
        col.addView(xpTool(IconView.UP, "Üst klasör", 0xFF4ADE80, () -> { if (!active().goUp()) Utils.toast(this, "Üstte klasör yok"); }));
        col.addView(xpTool(IconView.SWAP, "Panel değiş", 0xFFA78BFA, () -> setPage(1 - curPage())));
        col.addView(xpTool(IconView.FOLDER_PLUS, "Yeni", 0xFF62D2CF, this::newFolder));
        col.addView(xpTool(IconView.SEARCH, "Ara", Theme.TEXT, this::toggleSearch));
        col.addView(xpTool(IconView.SORT, "Sırala", Theme.TEXT, this::sortMenu));
        col.addView(xpTool(IconView.MAP, "Görünüm", Theme.TEXT, this::viewMenu));
        col.addView(xpTool(IconView.NOTE, "Kütüphane", 0xFF22D3EE, () -> openLibrary()));
        col.addView(xpTool(IconView.HEART, "Listeler", 0xFFFF2D95, this::listsInPane));
        col.addView(xpTool(IconView.CLOCK, "Çalma ayar", 0xFFFBBF24, () -> PlayOptions.show(this)));
        col.addView(xpTool(IconView.GEAR, "Ayarlar", 0xFF94A3B8, this::openSettings));
        sv.addView(col, new ViewGroup.LayoutParams(-1, -2));
        return sv;
    }

    private View iconButton(int icon, Runnable r) {
        FrameLayout f = new FrameLayout(this);
        f.setBackground(Theme.rippleCircle(0));
        f.addView(new IconView(this, icon, Theme.TEXT), new FrameLayout.LayoutParams(Theme.dp(23), Theme.dp(23), Gravity.CENTER));
        f.setOnClickListener(v -> r.run());
        return f;
    }

    private void buildTopBar() {
        topBar = new LinearLayout(this);
        topBar.setGravity(Gravity.CENTER_VERTICAL);
        topBar.setPadding(Theme.dp(4), Theme.dp(4), Theme.dp(4), Theme.dp(2));
        FrameLayout nav = new FrameLayout(this);
        nav.setBackground(Theme.rippleCircle(0));
        navIcon = new IconView(this, IconView.MENU, Theme.TEXT);
        nav.addView(navIcon, new FrameLayout.LayoutParams(Theme.dp(24), Theme.dp(24), Gravity.CENTER));
        // üç çizgi artık yan çubuğun tutamacında (DockMenu); üst çubukta yer açılır
        DockMenu.navIcon = navIcon;
        DockMenu.menuLong = this::listsInPane;
        installListBar();
        DockMenu.menuTap = () -> { if (active().inSelection()) active().clearSelection(); else openDrawer(); };
        topBar.addView(new View(this), new LinearLayout.LayoutParams(Theme.dp(2), Theme.dp(48)));
        LinearLayout tc = new LinearLayout(this);
        topTc = tc;
        tc.setOrientation(LinearLayout.VERTICAL);
        title = Theme.text(this, "Müzik Yöneticisi", 18, Theme.TEXT, true);
        title.setSingleLine(true);
        title.setEllipsize(android.text.TextUtils.TruncateAt.END);
        subtitle = Theme.text(this, "", 12, Theme.TEXT3, false);
        subtitle.setSingleLine(true);
        subtitle.setEllipsize(android.text.TextUtils.TruncateAt.START);
        subtitle.setMovementMethod(android.text.method.LinkMovementMethod.getInstance());
        subtitle.setHighlightColor(0);
        tc.addView(title);
        LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(-2, -2);
        sp.topMargin = Theme.dp(2);
        tc.addView(subtitle, sp);
        LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(0, -2, 1f);
        tp.leftMargin = Theme.dp(4);
        LongPress.on(tc, 450, () -> { active().open(Storage.primary()); Utils.toast(this, "Kök klasör (0)"); });
        FrameLayout tcWrap = new FrameLayout(this);
        tcWrap.addView(tc, new FrameLayout.LayoutParams(-1, -2, Gravity.CENTER_VERTICAL));
        buildNowStrip(tcWrap);
        topBar.addView(tcWrap, tp);
        topBar.post(this::npTick);
        if (!xp) {
            sortBtn = new FrameLayout(this);
            sortBtn.setBackground(Theme.rippleCircle(0));
            sortIcon = new IconView(this, IconView.SORT, Theme.TEXT);
            sortBtn.addView(sortIcon, new FrameLayout.LayoutParams(Theme.dp(23), Theme.dp(23), Gravity.CENTER));
            sortBtn.setOnClickListener(v -> { if (active().inSelection()) advancedSelectionMenu(v); else sortMenu(); });
            topBar.addView(sortBtn, new LinearLayout.LayoutParams(Theme.dp(48), Theme.dp(48)));
        }
        moreBtn = iconButton(IconView.MORE, this::moreMenu);
        topBar.addView(moreBtn, new LinearLayout.LayoutParams(Theme.dp(48), Theme.dp(48)));
        column.addView(topBar, new LinearLayout.LayoutParams(-1, -2));
        npSeek = new View(this) {   // şeridin altında ince arama çubuğu: dokun / sürükle ile sar
            private final android.graphics.Paint pt = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
            private boolean seeking;
            private float seekFrac;
            @Override protected void onDraw(android.graphics.Canvas cv) {
                float w = getWidth(), h = getHeight();
                if (w <= 0) return;
                Player pl = Player.get(getContext());
                int dur = pl.dur();
                float prog = seeking ? seekFrac : (dur > 0 ? Math.min(1f, pl.pos() / (float) dur) : 0f);
                float pad = Theme.dp(14), tw = w - 2 * pad, cy = h / 2f, th = Theme.dp(3);
                pt.setColor(Theme.TEXT3);
                pt.setAlpha(70);
                cv.drawRoundRect(new android.graphics.RectF(pad, cy - th / 2, pad + tw, cy + th / 2), th, th, pt);
                pt.setColor(PlayerUi.RED);
                pt.setAlpha(255);
                cv.drawRoundRect(new android.graphics.RectF(pad, cy - th / 2, pad + tw * prog, cy + th / 2), th, th, pt);
                cv.drawCircle(pad + tw * prog, cy, seeking ? Theme.dp(6) : Theme.dp(4.5f), pt);
                if (isShown()) postInvalidateOnAnimation();
            }
            @Override public boolean onTouchEvent(android.view.MotionEvent ev) {
                if (getAlpha() < 0.5f) return false;
                float pad = Theme.dp(14);
                float f = Math.max(0f, Math.min(1f, (ev.getX() - pad) / Math.max(1f, getWidth() - 2 * pad)));
                switch (ev.getActionMasked()) {
                    case android.view.MotionEvent.ACTION_DOWN:
                        seeking = true; seekFrac = f;
                        if (getParent() != null) getParent().requestDisallowInterceptTouchEvent(true);
                        invalidate();
                        return true;
                    case android.view.MotionEvent.ACTION_MOVE: seekFrac = f; invalidate(); return true;
                    case android.view.MotionEvent.ACTION_UP: {
                        Player pl = Player.get(getContext());
                        if (pl.dur() > 0) pl.seekTo((int) (pl.dur() * f));
                        seeking = false; invalidate(); return true;
                    }
                    case android.view.MotionEvent.ACTION_CANCEL: seeking = false; invalidate(); return true;
                    default: return true;
                }
            }
        };
        npSeek.setVisibility(View.GONE);
        column.addView(npSeek, new LinearLayout.LayoutParams(-1, Theme.dp(16)));
        DockMenu.barView = topBar;
    }

    // ---- üst çubukta "şimdi çalıyor" şeridi: müzik çalarken klasör adının yerine kayarak gelir
    private LinearLayout npStrip;
    private VizTile npCover;
    private TextView npTitle, npArtist;
    private View npEq, npSeek;
    private IconView npPlay;
    private long npLastPlay;
    private boolean npShown;
    private String npKey = "";

    private View npBtn(int icon, int sizeDp, int iconDp, final Runnable r) {
        FrameLayout f = new FrameLayout(this);
        f.setBackground(Theme.rippleCircle(0));
        f.addView(new IconView(this, icon, Theme.TEXT), new FrameLayout.LayoutParams(Theme.dp(iconDp), Theme.dp(iconDp), Gravity.CENTER));
        f.setOnClickListener(v -> r.run());
        return f;
    }

    private void buildNowStrip(FrameLayout wrap) {
        npStrip = new LinearLayout(this);
        npStrip.setOrientation(LinearLayout.HORIZONTAL);
        npStrip.setGravity(Gravity.CENTER_VERTICAL);
        npStrip.setVisibility(View.INVISIBLE);
        npStrip.setAlpha(0f);
        npCover = new VizTile(this);
        npStrip.addView(npCover, new LinearLayout.LayoutParams(Theme.dp(52), Theme.dp(52)));
        LinearLayout col2 = new LinearLayout(this);
        col2.setOrientation(LinearLayout.VERTICAL);
        npTitle = Theme.text(this, "", 15, Theme.TEXT, true);
        npArtist = Theme.text(this, "", 12, Theme.ACCENT2, false);
        for (TextView t : new TextView[]{npTitle, npArtist}) {
            t.setSingleLine(true);
            t.setEllipsize(android.text.TextUtils.TruncateAt.MARQUEE);
            t.setMarqueeRepeatLimit(-1);
            t.setHorizontallyScrolling(true);
            t.setSelected(true);
        }
        col2.addView(npTitle);
        col2.addView(npArtist);
        LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(0, -2, 1f);
        cp.leftMargin = Theme.dp(10);
        npStrip.addView(col2, cp);
        // tam ekran oynatıcıdaki temel kontroller sağda: önceki · oynat/duraklat · sonraki (başlık kalan genişliği kullanır)
        npStrip.addView(npBtn(IconView.PREV, 34, 18, () -> Player.get(this).prev()), new LinearLayout.LayoutParams(Theme.dp(34), Theme.dp(40)));
        FrameLayout npPh = new FrameLayout(this);
        npPh.setBackground(Theme.rippleCircle(PlayerUi.RED));
        npPlay = new IconView(this, IconView.PAUSE, 0xFFFFFFFF);
        npPh.addView(npPlay, new FrameLayout.LayoutParams(Theme.dp(16), Theme.dp(16), Gravity.CENTER));
        npPh.setOnClickListener(v -> { Player.get(this).toggle(); npLastPlay = android.os.SystemClock.uptimeMillis(); });
        LinearLayout.LayoutParams npp = new LinearLayout.LayoutParams(Theme.dp(36), Theme.dp(36));
        npp.leftMargin = Theme.dp(2); npp.rightMargin = Theme.dp(2);
        npStrip.addView(npPh, npp);
        npStrip.addView(npBtn(IconView.NEXT, 34, 18, () -> Player.get(this).next(false)), new LinearLayout.LayoutParams(Theme.dp(34), Theme.dp(40)));
        npEq = new View(this) {   // SoundCloud tarzı dalga formu: çalınan kısım renkli, kalanı soluk; dokun/sürükle ile sar
            private final android.graphics.Paint pt = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
            private boolean seeking;
            private float seekFrac;
            @Override protected void onDraw(android.graphics.Canvas cv) {
                float w = getWidth(), h = getHeight();
                if (w <= 0) return;
                Player pl = Player.get(getContext());
                File cf = pl.current();
                Wave.Result r = cf == null ? null : Wave.cached(cf);
                int dur = pl.dur();
                float prog = seeking ? seekFrac : (dur > 0 ? Math.min(1f, pl.pos() / (float) dur) : 0f);
                float bw = Theme.dp(2.2f), gap = Theme.dp(1.3f);
                int n = Math.max(8, (int) (w / (bw + gap)));
                float mid = h * 0.66f;
                float mx = 0.0001f;
                if (r != null && r.peaks != null) for (float v : r.peaks) if (v > mx) mx = v;
                for (int i = 0; i < n; i++) {
                    float a;
                    if (r != null && r.peaks != null && r.peaks.length > 0) {
                        int b0 = (int) ((long) i * r.peaks.length / n), b1 = Math.max(b0 + 1, (int) ((long) (i + 1) * r.peaks.length / n));
                        float m = 0;
                        for (int k = b0; k < b1 && k < r.peaks.length; k++) m = Math.max(m, r.peaks[k]);
                        a = Math.max(0.08f, Math.min(1f, m / mx));
                    } else a = 0.12f + 0.1f * (float) Math.abs(Math.sin(i * 0.7));
                    float x = i * (bw + gap);
                    boolean played = (i + 0.5f) / n <= prog;
                    int col = PlayerUi.RED;
                    float up = mid * a, dn = (h - mid) * a * 0.7f;
                    pt.setColor(col);
                    pt.setAlpha(played ? 255 : 120);
                    cv.drawRoundRect(new android.graphics.RectF(x, mid - up, x + bw, mid), bw / 2, bw / 2, pt);
                    pt.setAlpha(played ? 110 : 60);   // alttaki yansıma
                    cv.drawRoundRect(new android.graphics.RectF(x, mid + Theme.dp(0.6f), x + bw, mid + Theme.dp(0.6f) + dn), bw / 2, bw / 2, pt);
                }
                if (isShown()) postInvalidateOnAnimation();
            }
            @Override public boolean onTouchEvent(android.view.MotionEvent ev) {
                float f = Math.max(0f, Math.min(1f, ev.getX() / Math.max(1f, getWidth())));
                switch (ev.getActionMasked()) {
                    case android.view.MotionEvent.ACTION_DOWN:
                        seeking = true; seekFrac = f;
                        if (getParent() != null) getParent().requestDisallowInterceptTouchEvent(true);
                        return true;
                    case android.view.MotionEvent.ACTION_MOVE: seekFrac = f; invalidate(); return true;
                    case android.view.MotionEvent.ACTION_UP: {
                        Player pl = Player.get(getContext());
                        if (pl.dur() > 0) pl.seekTo((int) (pl.dur() * f));
                        seeking = false; invalidate(); return true;
                    }
                    case android.view.MotionEvent.ACTION_CANCEL: seeking = false; return true;
                    default: return true;
                }
            }
        };
        LinearLayout.LayoutParams ep = new LinearLayout.LayoutParams(Theme.dp(104), Theme.dp(34));
        ep.leftMargin = Theme.dp(8);
        npStrip.setOnClickListener(v -> { playerUi.popup.bringToFront(); playerUi.showPopup(); });
        wrap.addView(npStrip, new FrameLayout.LayoutParams(-1, -2, Gravity.CENTER_VERTICAL));
    }

    private void npTick() {
        if (npStrip == null || topBar == null) return;
        try {
            Player pl = Player.get(this);
            if (pl.isPlaying()) npLastPlay = android.os.SystemClock.uptimeMillis();
            if (npPlay != null) npPlay.set(pl.isPlaying() ? IconView.PAUSE : IconView.PLAY);
            // duraklatınca şerit ~30 sn daha kalır ki yeniden başlatılabilsin
            boolean recent = pl.isPlaying() || android.os.SystemClock.uptimeMillis() - npLastPlay < 30000;
            boolean want = playerUi != null && pl.hasTrack() && recent && !active().inSelection() && !playerUi.isPopupShown();
            if (want) {
                File cf = pl.current();
                String key = (cf == null ? "" : cf.getAbsolutePath()) + "|" + playerUi.nowTitle() + "|" + (playerUi.nowCover() != null);
                if (!key.equals(npKey)) {
                    npKey = key;
                    String t = playerUi.nowTitle();
                    npTitle.setText(t.isEmpty() && cf != null ? cf.getName().replaceAll("\\.[^.]+$", "") : t);
                    String ar = playerUi.nowArtist();
                    npArtist.setText(ar.isEmpty() ? "Şimdi çalıyor" : ar);
                    npCover.setCover(playerUi.nowCover());
                    npTitle.setSelected(false); npTitle.setSelected(true);
                }
            }
            if (npSeek != null) {   // parça yüklü olduğu sürece görünür; yer kaplamaya devam eder (düzen zıplamasın)
                boolean seekOn = playerUi != null && pl.hasTrack() && recent && !playerUi.isPopupShown();
                if (seekOn) { if (npSeek.getVisibility() != View.VISIBLE) npSeek.setVisibility(View.VISIBLE); if (npSeek.getAlpha() < 1f) npSeek.setAlpha(1f); }
                else if (npSeek.getVisibility() == View.VISIBLE && npSeek.getAlpha() > 0f) npSeek.setAlpha(0f);
            }
            if (want != npShown) {
                npShown = want;
                final View tcv = topTc;
                if (want) {
                    npStrip.setVisibility(View.VISIBLE);
                    npStrip.setTranslationY(Theme.dp(10));
                    npStrip.animate().alpha(1f).translationY(0).setDuration(Anim.dur(260)).start();
                    tcv.animate().alpha(0f).translationY(-Theme.dp(10)).setDuration(Anim.dur(200)).withEndAction(() -> { if (npShown) tcv.setVisibility(View.INVISIBLE); }).start();
                    npCover.invalidate();
                } else {
                    tcv.setVisibility(View.VISIBLE);
                    tcv.setTranslationY(-Theme.dp(10));
                    tcv.animate().alpha(1f).translationY(0).setDuration(Anim.dur(260)).start();
                    npStrip.animate().alpha(0f).translationY(Theme.dp(10)).setDuration(Anim.dur(200)).withEndAction(() -> { if (!npShown) npStrip.setVisibility(View.INVISIBLE); }).start();
                }
            }
        } catch (Throwable ignored) { }
        topBar.postDelayed(this::npTick, 400);
    }

    private void buildSearchBar() {
        searchBar = new LinearLayout(this);
        searchBar.setGravity(Gravity.CENTER_VERTICAL);
        searchBar.setPadding(Theme.dp(12), Theme.dp(1), Theme.dp(12), Theme.dp(0));
        searchBar.setVisibility(View.GONE);
        LinearLayout box = new LinearLayout(this);
        box.setGravity(Gravity.CENTER_VERTICAL);
        box.setBackground(Theme.rounded(Theme.SURFACE2, 16));
        box.setPadding(Theme.dp(14), 0, Theme.dp(4), 0);
        searchInput = new EditText(this);
        searchInput.setBackground(null);
        searchInput.setSingleLine(true);
        searchInput.setHint("Bu klasörde filtrele…");
        searchInput.setHintTextColor(Theme.TEXT3);
        searchInput.setTextColor(Theme.TEXT);
        searchInput.setTextSize(15);
        searchInput.setImeOptions(EditorInfo.IME_ACTION_SEARCH);
        searchInput.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        searchInput.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) { }
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) { }
            @Override public void afterTextChanged(Editable e) {
                if (!active().isSearch() || active().inList()) active().setFilter(e.toString());
            }
        });
        final long[] lastTap = {0};
        searchInput.setOnTouchListener((v, ev) -> {
            if (ev.getActionMasked() == android.view.MotionEvent.ACTION_UP) {
                long now = android.os.SystemClock.uptimeMillis();
                if (now - lastTap[0] < 350 && searchInput.getText().length() > 0) {
                    lastTap[0] = 0;
                    searchInput.setText("");   // iki kez hızlı dokununca yazıyı temizle
                    return true;
                }
                lastTap[0] = now;
            }
            return false;
        });
        searchInput.setOnEditorActionListener((v, id, ev) -> { deepSearch(); return true; });
        box.addView(searchInput, new LinearLayout.LayoutParams(0, Theme.dp(40), 1f));
        TextView deep = Theme.text(this, "Alt klasörler", 12, Color.WHITE, true);
        deep.setGravity(Gravity.CENTER);
        deep.setPadding(Theme.dp(12), Theme.dp(6), Theme.dp(12), Theme.dp(6));
        deep.setBackground(Theme.rippleRound(Theme.ACCENT, 14));
        deep.setOnClickListener(v -> deepSearch());
        box.addView(deep, new LinearLayout.LayoutParams(-2, -2));
        searchBar.addView(box, new LinearLayout.LayoutParams(-1, -2));
        column.addView(searchBar, new LinearLayout.LayoutParams(-1, -2));
    }

    private void toggleSearch() {
        searchShown = !searchShown;
        searchBar.setVisibility(searchShown ? View.VISIBLE : View.GONE);
        if (searchShown) {
            searchInput.requestFocus();
            InputMethodManager imm = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
            if (imm != null) imm.showSoftInput(searchInput, 0);
        } else {
            searchInput.setText("");
            active().setFilter("");
            InputMethodManager imm = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
            if (imm != null) imm.hideSoftInputFromWindow(searchInput.getWindowToken(), 0);
        }
    }

    private void deepSearch() {
        String q = searchInput.getText().toString().trim();
        if (q.isEmpty()) return;
        InputMethodManager imm = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
        if (imm != null) imm.hideSoftInputFromWindow(searchInput.getWindowToken(), 0);
        active().setFilter("");
        active().searchRecursive(q);
    }

    private PaneTabs paneTabs;
    private View swapBtn;
    private IconView selBtnIcon;

    private void buildTabs() {
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(Theme.dp(12), Theme.dp(2), Theme.dp(8), Theme.dp(8));
        paneTabs = new PaneTabs(this);
        paneTabs.setListener(new PaneTabs.Listener() {
            @Override public void onSelect(int idx) { pager.setPage(idx, true); }
            @Override public void onLong(int idx) { panes[idx].open(Storage.primary()); Utils.toast(MainActivity.this, "Kök klasör (0)"); }
        });
        row.addView(paneTabs, new LinearLayout.LayoutParams(0, -2, 1f));
        FrameLayout sb = new FrameLayout(this);
        sb.setBackground(Theme.rippleCircle(0));
        selBtnIcon = new IconView(this, IconView.SELECT_ALL, Theme.TEXT);
        sb.addView(selBtnIcon, new FrameLayout.LayoutParams(Theme.dp(23), Theme.dp(23), Gravity.CENTER));
        sb.setOnClickListener(v -> {
            PaneView pp = active();
            boolean on = !pp.selectMode();
            if (!on) pp.clearSelection();
            pp.setSelectMode(on);
            if (on) Utils.toast(this, "Çoklu seçim açık: seçmek için öğelere dokun");
        });
        swapBtn = sb;
        row.addView(swapBtn, lpWH(Theme.dp(44), Theme.dp(40), 4));
        row.setVisibility(View.GONE);   // sekmeler artık kenar çubuğunda
        column.addView(row, new LinearLayout.LayoutParams(-1, -2));
    }

    private LinearLayout.LayoutParams lpWH(int w, int h, int leftDp) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(w, h);
        lp.leftMargin = Theme.dp(leftDp);
        return lp;
    }

    private void updateTabs() {
        if (paneTabs == null) return;
        String[] n = new String[2];
        for (int i = 0; i < 2; i++) {
            File d = panes[i] == null ? null : panes[i].dir();
            String name = d == null ? "…" : (d.getParentFile() == null ? "/" : d.getName());
            if (d != null && d.equals(Storage.primary())) name = "Dahili";
            if (panes[i] != null && panes[i].inList()) name = "♫ " + panes[i].listTitle();
            n[i] = name;
        }
        paneTabs.setNames(n[0], n[1]);
        DockMenu.tabNames = n;
        DockMenu.tabActive = pager == null ? 0 : pager.page();
        DockMenu.renderTabs();
    }

    private void buildPasteBar() {
        pasteBar = new LinearLayout(this);
        pasteBar.setGravity(Gravity.CENTER_VERTICAL);
        pasteBar.setBackground(Theme.roundedTop(Theme.SURFACE3, 18));
        pasteBar.setPadding(Theme.dp(18), Theme.dp(8), Theme.dp(10), Theme.dp(8));
        pasteBar.setVisibility(View.GONE);
        pasteText = Theme.text(this, "", 13, Theme.TEXT, true);
        pasteMove = new android.widget.CheckBox(this);
        pasteMove.setText("Taşıma modu (kaynak dosyaları sil)");
        pasteMove.setTextSize(12);
        pasteMove.setTextColor(Theme.TEXT2);
        pasteMove.setOnCheckedChangeListener((b, on) -> { if (pasteSync) return; clipCut = on; updateBars(); });
        LinearLayout pasteCol = new LinearLayout(this);
        pasteCol.setOrientation(LinearLayout.VERTICAL);
        pasteCol.addView(pasteText, new LinearLayout.LayoutParams(-1, -2));
        pasteCol.addView(pasteMove, new LinearLayout.LayoutParams(-1, -2));
        pasteBar.addView(pasteCol, new LinearLayout.LayoutParams(0, -2, 1f));
        FrameLayout cancel = new FrameLayout(this);
        cancel.setBackground(Theme.rippleCircle(0));
        cancel.addView(new IconView(this, IconView.CLOSE, Theme.TEXT2), new FrameLayout.LayoutParams(Theme.dp(22), Theme.dp(22), Gravity.CENTER));
        cancel.setOnClickListener(v -> { clip.clear(); updateBars(); });
        hint(cancel, "İptal");
        FrameLayout paste = new FrameLayout(this);
        paste.setBackground(Theme.rippleRound(Theme.ACCENT, 22));
        paste.addView(new IconView(this, IconView.PASTE, Color.WHITE), new FrameLayout.LayoutParams(Theme.dp(24), Theme.dp(24), Gravity.CENTER));
        paste.setOnClickListener(v -> paste());
        hint(paste, "Buraya yapıştır");
        pasteBar.addView(cancel, new LinearLayout.LayoutParams(Theme.dp(48), Theme.dp(48)));
        LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(Theme.dp(52), Theme.dp(44));
        plp.leftMargin = Theme.dp(6);
        pasteBar.addView(paste, plp);
        column.addView(pasteBar, new LinearLayout.LayoutParams(-1, -2));
    }

    private LinearLayout selRow;
    private TextView selInfo;
    private View selAdvBtn;
    /** Seçenekler penceresindeki satırlar: simge, ad, eylem. */
    private final List<Object[]> selActs = new ArrayList<>();

    private void buildSelectionBar() {
        selBar = new LinearLayout(this);
        selBar.setOrientation(LinearLayout.VERTICAL);
        selBar.setBackground(Theme.rounded(Theme.SURFACE, 14));
        selBar.setVisibility(View.GONE);
        selInfo = Theme.text(this, "", 13, Theme.TEXT2, true);
        selInfo.setPadding(Theme.dp(16), Theme.dp(10), Theme.dp(16), Theme.dp(2));
        selBar.addView(selInfo, new LinearLayout.LayoutParams(-1, -2));
        selRow = new LinearLayout(this);
        selRow.setGravity(Gravity.CENTER_VERTICAL);
        selRow.setPadding(Theme.dp(4), Theme.dp(2), Theme.dp(4), Theme.dp(6));
        selBar.addView(selRow, new LinearLayout.LayoutParams(-1, -2));
        LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(-1, -2);
        bp.setMargins(Theme.dp(8), Theme.dp(4), Theme.dp(8), Theme.dp(4));
        column.addView(selBar, bp);
    }

    private void selButton(int icon, String label, boolean danger, View.OnClickListener l, boolean adv) {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setGravity(Gravity.CENTER_HORIZONTAL);
        c.setPadding(0, Theme.dp(6), 0, Theme.dp(6));
        c.setBackground(Theme.ripple(Theme.rounded(Color.TRANSPARENT, 14), 14));
        c.addView(new IconView(this, icon, danger ? Theme.DANGER : Theme.TEXT), new LinearLayout.LayoutParams(Theme.dp(24), Theme.dp(24)));
        TextView t = Theme.text(this, label, 10, danger ? Theme.DANGER : Theme.TEXT2, true);
        t.setSingleLine(true);
        t.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(-2, -2);
        tp.topMargin = Theme.dp(3);
        c.addView(t, tp);
        final boolean dg = danger;
        c.setOnClickListener(v -> { if (!dg) TextFill.flash(t, Theme.TEXT2, Theme.ACCENT); l.onClick(v); });
        selRow.addView(c, new LinearLayout.LayoutParams(0, -2, 1f));
        if (adv) selAdvBtn = c;
    }

    private void selectionOptionsSheet(final int count, View anchor) {
        DropMenu dm = new DropMenu(this).header("Seçili " + count + " öğe için seçenekler");
        for (Object[] a : selActs) {
            if (a[0] == null) { dm.divider(); continue; }
            final Runnable r = (Runnable) a[2];
            if ((Integer) a[0] == IconView.TRASH) dm.danger((Integer) a[0], (String) a[1], r);
            else dm.item((Integer) a[0], (String) a[1], r);
        }
        dm.show(anchor);
    }

    private void advancedSelectionMenu(View anchor) {
        final PaneView p = active();
        new DropMenu(this)
                .item(IconView.SELECT_ALL, "Bu listedeki hepsini seç", p::selectAll)
                .item(IconView.CLOSE, "Listedeki tüm seçimleri kaldır", p::clearSelection)
                .item(IconView.MOVE, "İlk ve son seçilen öğelerin arasını seç", p::selectRange)
                .item(IconView.SWAP, "Seçimi tersine çevir", p::invertSelection)
                .item(IconView.NOTE, "Bu klasördeki müzikleri seç", () -> p.selectWhere(Utils.K_AUDIO))
                .item(IconView.INFO, "Seçilenlerin özellikleri", () -> showProperties(p.selectedFiles()))
                .show(anchor);
    }

    private void rebuildSelectionBar() {
        selRow.removeAllViews();
        selActs.clear();
        final PaneView p = active();
        final List<File> sel = p.selectedFiles();
        long totalMs = 0;
        for (File sf : sel) {
            Thumbs.Meta tm = sf.isFile() ? Thumbs.get().cachedMeta(sf) : null;
            if (tm != null && tm.duration > 0) totalMs += tm.duration;
        }
        selInfo.setText(sel.size() + " öğe seçildi" + (totalMs > 0 ? "   ⏱ " + Utils.dur(totalMs) : ""));
        boolean anyMp3 = false, anyAudio = false, single = sel.size() == 1;
        for (File f : sel) {
            if (Utils.isTaggable(f)) anyMp3 = true;
            if (Utils.kindOf(f) == Utils.K_AUDIO) anyAudio = true;
        }
        boolean inTrash = FileOps.inTrash(p.dir());
        // ---- seçim araçları (en üstte)
        addSelAction(IconView.SELECT_ALL, "Tümünü seç", "Tümü", p::selectAll);
        addSelAction(IconView.SWAP, "Seçimi ters çevir", "Ters", p::invertSelection);
        boolean anyAud = false;
        for (File sf : sel) if (sf.isFile() && Utils.kindOf(sf) == Utils.K_AUDIO) anyAud = true;
        // ---- çalma
        if (anyAudio || (single && sel.get(0).isDirectory())) addSelDivider();
        if (anyAudio) {
            addSelAction(IconView.PLAY, "Seçili müzikleri çal", "Çal", () -> {
                List<File> q = new ArrayList<>();
                for (File f : sel) if (Utils.kindOf(f) == Utils.K_AUDIO) q.add(f);
                Player.get(this).play(q, 0);
                p.clearSelection();
            });
            addSelAction(IconView.PLAY, "Seçim sırasıyla çal (seçtiğin sıra)", "Sıra", () -> {
                List<File> q = new ArrayList<>();
                for (File f : p.selectedInOrder()) if (f.isFile() && Utils.kindOf(f) == Utils.K_AUDIO) q.add(f);
                if (!q.isEmpty()) Player.get(this).play(q, 0);
                p.clearSelection();
            });
            addSelAction(IconView.NEXT, "Sonra çal", "Sonra", () -> {
                Player pp = Player.get(this);
                List<File> q = new ArrayList<>();
                for (File f : p.selectedInOrder()) if (f.isFile() && Utils.kindOf(f) == Utils.K_AUDIO) q.add(f);
                for (int i = q.size() - 1; i >= 0; i--) pp.playNext(q.get(i));
                Utils.toast(this, q.size() + " şarkı sıradaki olarak eklendi");
                p.clearSelection();
            });
            addSelAction(IconView.LIST, "Kuyruğun sonuna ekle", "Kuyruk", () -> {
                Player pp = Player.get(this);
                int n = 0;
                for (File f : p.selectedInOrder()) if (f.isFile() && Utils.kindOf(f) == Utils.K_AUDIO) { pp.enqueue(f); n++; }
                Utils.toast(this, n + " şarkı kuyruğa eklendi");
                p.clearSelection();
            });
        }
        if (anyAud) addSelAction(IconView.LIST, "Çalma listesine ekle", "Listeye", () -> {
            List<File> au = new ArrayList<>();
            for (File sf : sel) if (sf.isFile() && Utils.kindOf(sf) == Utils.K_AUDIO) au.add(sf);
            PlaylistView.pickAndAdd(this, au);
            p.clearSelection();
        });
        if (single && sel.get(0).isDirectory()) {
            final File dd = sel.get(0);
            addSelAction(IconView.PLAY, "Klasörü çal", "Çal", () -> {
                List<File> q = audioIn(dd);
                if (q.isEmpty()) { Utils.toast(this, "Bu klasörde müzik yok"); return; }
                Player.get(this).play(q, 0);
                p.clearSelection();
            });
            addSelAction(IconView.LIST, "Klasörü kuyruğa ekle", "Kuyruk", () -> {
                List<File> q = audioIn(dd);
                Player pp = Player.get(this);
                for (File f : q) pp.enqueue(f);
                Utils.toast(this, q.size() + " şarkı kuyruğa eklendi");
                p.clearSelection();
            });
        }
        // ---- dosya işlemleri
        addSelDivider();
        addSelAction(IconView.COPY, "Klasöre kopyala", "Kopyala", () -> pickAndTransfer(sel, false));
        addSelAction(IconView.MOVE, "Klasöre taşı", "Taşı", () -> pickAndTransfer(sel, true));
        if (single) addSelAction(IconView.EDIT, "Yeniden adlandır", "Ad", () -> rename(sel.get(0)));
        if (anyAudio) addSelAction(IconView.WAND, "Toplu yeniden adlandır / klasörle", "Toplu", () -> BatchTools.renameDialog(this, sel, () -> { p.clearSelection(); reloadAll(); }));
        if (anyMp3) addSelAction(IconView.TAG_EDIT, "Etiket düzenle", "Etiket", this::tagAction);
        addSelAction(IconView.COPY, sel.size() > 1 ? "Dosya adlarını kopyala" : "Dosya adını kopyala", "Ad", () -> { Utils.copyNames(this, sel); p.clearSelection(); });
        // ---- paylaş / arşiv / diğer
        addSelDivider();
        addSelAction(IconView.SHARE, "Paylaş", "Paylaş", this::shareSelected);
        addSelAction(IconView.ARCHIVE, "ZIP olarak sıkıştır", "ZIP", () -> zip(sel));
        if (single && sel.get(0).getName().toLowerCase(Locale.ROOT).endsWith(".zip"))
            addSelAction(IconView.ARCHIVE, "ZIP’i buraya çıkar", "Çıkar", () -> unzip(sel.get(0)));
        if (single && M3u.isM3u(sel.get(0)))
            addSelAction(IconView.LIST, "Çalma listesi olarak içe aktar", "Listeye", () -> { M3u.importFile(this, sel.get(0)); p.clearSelection(); });
        if (single && sel.get(0).isDirectory()) addSelAction(IconView.BOOKMARK, "Yer imine ekle", "Yer imi", () -> {
            List<String> l = Prefs.bookmarks();
            if (!l.contains(sel.get(0).getAbsolutePath())) l.add(sel.get(0).getAbsolutePath());
            Prefs.saveBookmarks(l);
            Utils.toast(this, "Yer imine eklendi");
        });
        addSelAction(IconView.INFO, "Özellikler", "Bilgi", () -> showProperties(sel));
        // ---- silme en altta
        addSelDivider();
        if (p.inList()) {
            addSelAction(IconView.CLOSE, "Listeden kaldır (dosya silinmez)", "Kaldır", () -> { p.removeFromList(p.selectedFiles()); p.clearSelection(); });
            addSelAction(IconView.TRASH, "Dosyayı çöp kutusuna at", "Sil", this::trashSelected);
        } else if (inTrash) addSelAction(IconView.TRASH, "Kalıcı sil", "Sil", this::deleteSelected);
        else addSelAction(IconView.TRASH, "Sil", "Sil", this::trashSelected);
        hintLabels = false;
        final int cnt = sel.size();
        // kenara gömülü çubuk: İptal en üstte, silme en altta
        List<Object[]> dock = new ArrayList<>();
        dock.add(new Object[]{IconView.CLOSE, "Seçimi bırak", "Bırak", (Runnable) p::clearSelection, false});
        dock.add(new Object[]{IconView.SEARCH, "Ara", "Ara", (Runnable) this::toggleSearch, false});
        for (Object[] a : selActs) {
            if (a[0] == null) continue;
            boolean del = (Integer) a[0] == IconView.TRASH;
            dock.add(new Object[]{a[0], a[1], a[3], a[2], del});
        }
        if (single) {
            final File f1 = sel.get(0);
            final List<File> one = Collections.singletonList(f1);
            dock.add(dock.size() - 1, new Object[]{IconView.COPY, "Panoya kopyala", "Pano", (Runnable) () -> setClip(one, false), false});
            dock.add(dock.size() - 1, new Object[]{IconView.MOVE, "Panoya kes (taşımak için)", "Kes", (Runnable) () -> setClip(one, true), false});
            if (!f1.isDirectory() && Utils.kindOf(f1) == Utils.K_AUDIO) {
                dock.add(dock.size() - 1, new Object[]{IconView.SEARCH, "YouTube’da ara", "YouTube", (Runnable) () -> Utils.youtubeSearch(this, f1), false});
                dock.add(dock.size() - 1, new Object[]{IconView.STAR, "Favorilere ekle / çıkar", "Favori", (Runnable) () -> PlaylistView.toggleFav(this, f1), false});
            }
            if (!f1.isDirectory() && AudioCut.supports(f1))
                dock.add(dock.size() - 1, new Object[]{IconView.SCISSORS, "Ses kes", "Ses kes", (Runnable) () -> startActivity(new Intent(this, CutActivity.class).putExtra("path", f1.getAbsolutePath())), false});
        }
        DockMenu.sync(this, rootFrame, String.valueOf(cnt), dock);
    }

    /** Kenar çubuğu: her zaman tüm işlemler görünür; seçili öğelere uygulanır. */
    private void syncDock() {
        final PaneView p = active();
        if (dockLists) { DockMenu.sync(this, rootFrame, "", listsDock()); return; }
        if (p.inList()) listPending = false;
        if (p.inList() || listPending) { DockMenu.sync(this, rootFrame, p.selectedFiles().isEmpty() ? "" : String.valueOf(p.selectedFiles().size()), listManageDock(p)); return; }
        final List<File> sel = p.selectedFiles();
        final boolean none = sel.isEmpty();
        boolean inTrash = FileOps.inTrash(p.dir());
        List<Object[]> d = new ArrayList<>();
        d.add(dk(IconView.LIST, "Çalma listeleri", "Listeler", false, this::listsInPane));
        d.add(dk(IconView.SEARCH, "Ara", "Ara", false, this::toggleSearch));
        d.add(dk(IconView.MAP, "Depolama haritası (krokisi)", "Harita", false, this::openStorageMap));
        d.add(dk(IconView.PLAY, "Sırayla çal (seçili ya da klasördeki tümü)", "Sırayla", false, () -> {
            List<File> s = p.selectedFiles();
            if (s.size() == 1 && (s.get(0).isDirectory() || Utils.kindOf(s.get(0)) != Utils.K_AUDIO)) { p.openItem(s.get(0)); return; }
            List<File> q = audioForPlay(p);
            if (q.isEmpty()) { Utils.toast(this, "Müzik yok"); return; }
            Player.get(this).play(q, 0);
            p.clearSelection();
        }));
        d.add(dk(IconView.SHUFFLE, "Karışık çal (seçili ya da klasördeki tümü)", "Karışık", false, () -> {
            List<File> q = audioForPlay(p);
            if (q.isEmpty()) { Utils.toast(this, "Müzik yok"); return; }
            Collections.shuffle(q);
            Player.get(this).play(q, 0);
            p.clearSelection();
        }));
        d.add(new Object[]{IconView.CHECK, "Seç (çoklu seçim)", "Seç", (Runnable) () -> {
            final PaneView q = active();
            boolean on = !q.selectMode();
            if (!on) q.clearSelection();
            q.setSelectMode(on);
            Utils.toast(this, on ? "Çoklu seçim açık: seçmek için dosyalara dokun" : "Çoklu seçim kapandı");
            updateBars();
        }, false, p.selectMode() || p.inSelection()});
        if (p.inList()) d.add(dk(IconView.TRASH, "Listeden çıkar (dosya silinmez)", "Çıkar", true,
                () -> need(p, s -> { p.removeFromList(s); p.clearSelection(); })));
        else d.add(dk(IconView.TRASH, inTrash ? "Kalıcı olarak sil" : "Çöp kutusuna at", "Sil", true,
                () -> need(p, s -> { if (inTrash) deleteSelected(); else trashSelected(); })));
        d.add(dk(IconView.COPY, "Panoya kopyala", "Kopyala", false, () -> need(p, s -> setClip(s, false))));
        d.add(dk(IconView.MOVE, "Panoya kes (taşımak için)", "Kes", false, () -> need(p, s -> setClip(s, true))));
        d.add(dk(IconView.COPY, "Klasöre kopyala…", "Kl. kopya", false, () -> need(p, s -> pickAndTransfer(s, false))));
        d.add(dk(IconView.MOVE, "Klasöre taşı…", "Kl. taşı", false, () -> need(p, s -> pickAndTransfer(s, true))));
        d.add(dk(IconView.EDIT, "Yeniden adlandır", "Ad ver", false, () -> need(p, s -> {
            if (s.size() == 1) rename(s.get(0));
            else BatchTools.renameDialog(this, s, () -> { p.clearSelection(); reloadAll(); });
        })));
        d.add(dk(IconView.COPY, "Dosya adını kopyala", "Ad kopya", false, () -> need(p, s -> { Utils.copyNames(this, s); p.clearSelection(); })));
        d.add(dk(IconView.SEARCH, "YouTube’da ara", "YouTube", false, () -> need(p, s -> {
            File f = s.get(0);
            if (f.isDirectory()) { Utils.toast(this, "Müzik dosyası seç"); return; }
            Utils.youtubeSearch(this, f);
        })));
        d.add(dk(IconView.STAR, "Favorilere ekle", "Favori", false, () -> need(p, s -> {
            int n = 0;
            for (File f : s) if (f.isFile() && Utils.kindOf(f) == Utils.K_AUDIO) { PlaylistView.toggleFav(this, f); n++; }
            if (n == 0) Utils.toast(this, "Müzik dosyası seç");
        })));
        d.add(dk(IconView.LIST, "Çalma listesine ekle…", "Liste", false, () -> need(p, s -> {
            List<File> au = new ArrayList<>();
            for (File f : s) if (f.isFile() && Utils.kindOf(f) == Utils.K_AUDIO) au.add(f);
            if (au.isEmpty()) { Utils.toast(this, "Müzik dosyası seç"); return; }
            PlaylistView.pickAndAdd(this, au);
            p.clearSelection();
        })));
        d.add(dk(IconView.SCISSORS, "Ses kes (MP3 / WAV / M4A)", "Ses kes", false, () -> need(p, s -> {
            File f = s.get(0);
            if (f.isDirectory() || !AudioCut.supports(f)) { Utils.toast(this, "Kesilebilir bir ses dosyası seç"); return; }
            startActivity(new Intent(this, CutActivity.class).putExtra("path", f.getAbsolutePath()));
        })));
        d.add(dk(IconView.TAG_EDIT, "Etiketi düzenle", "Etiket", false, () -> need(p, s -> {
            boolean any = false;
            for (File f : s) if (Utils.isTaggable(f)) any = true;
            if (!any) { Utils.toast(this, "MP3 / FLAC / AIFF dosyası seç"); return; }
            tagAction();
        })));
        d.add(dk(IconView.SHARE, "Paylaş", "Paylaş", false, () -> need(p, s -> shareSelected())));
        d.add(dk(IconView.SELECT_ALL, "Tümünü seç", "Tümü", false, p::selectAll));
        d.add(dk(IconView.SWAP, "Seçimi ters çevir", "Ters", false, p::invertSelection));
        d.add(dk(IconView.ARCHIVE, "ZIP olarak sıkıştır", "ZIP", false, () -> need(p, s -> zip(s))));
        d.add(dk(IconView.CLOSE, "Seçimi bırak", "Bırak", false, p::clearSelection));
        DockMenu.sync(this, rootFrame, none ? "" : String.valueOf(sel.size()), d);
    }

    private static Object[] dk(int icon, String label, String shortLabel, boolean danger, Runnable r) {
        return new Object[]{icon, label, shortLabel, r, danger};
    }

    private interface WithSel { void run(List<File> sel); }

    /** Seçili müzikler; seçim yoksa gösterilen klasördeki tüm müzikler. */
    private List<File> audioForPlay(PaneView p) {
        List<File> q = new ArrayList<>();
        List<File> base = p.selectedFiles().isEmpty() ? p.shownFiles() : p.selectedInOrder();
        for (File f : base) if (f.isFile() && Utils.kindOf(f) == Utils.K_AUDIO) q.add(f);
        return q;
    }

    private void need(PaneView p, WithSel w) {
        List<File> s = p.selectedFiles();
        if (s.isEmpty()) { Utils.toast(this, "Önce bir dosya seç (dosyaya uzun bas)"); return; }
        w.run(s);
    }

    private List<File> audioIn(File dir) {
        List<File> r = new ArrayList<>();
        File[] fs = dir.listFiles();
        if (fs == null) return r;
        java.util.Arrays.sort(fs, (x, y) -> x.getName().compareToIgnoreCase(y.getName()));
        for (File f : fs) if (f.isFile() && Utils.kindOf(f) == Utils.K_AUDIO) r.add(f);
        return r;
    }

    /** Yalnızca simge; uzun basınca işlevin adı görünür. */
    private boolean hintLabels;

    private void addSelAction(int icon, String label, String shortLabel, Runnable r) {
        selActs.add(new Object[]{icon, label, r, shortLabel});
    }

    private void addSelDivider() { selActs.add(new Object[]{null, null, null}); }

    /** Uzun basınca işlev adını gösterir. */
    private void hint(View v, String label) {
        v.setContentDescription(label);
        v.setTooltipText(label);
        LongPress.on(v, 350, () -> {
            android.widget.Toast t = android.widget.Toast.makeText(this, I18n.tr(label), android.widget.Toast.LENGTH_SHORT);
            t.setGravity(Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL, 0, Theme.dp(120));
            t.show();
        });
    }

    // ------------------------------------------------------------ çekmece (drawer)

    private void buildDrawer() {
        drawerHost = new FrameLayout(this);
        drawerHost.setVisibility(View.GONE);
        View scrim = new View(this);
        scrim.setBackgroundColor(0x99000000);
        scrim.setOnClickListener(v -> closeDrawer());
        drawerHost.addView(scrim, new FrameLayout.LayoutParams(-1, -1));
        drawerPanel = new LinearLayout(this);
        drawerPanel.setOrientation(LinearLayout.VERTICAL);
        drawerPanel.setBackgroundColor(Theme.SURFACE);
        drawerPanel.setClickable(true);
        drawerHost.addView(drawerPanel, new FrameLayout.LayoutParams(Theme.dp(300), -1, Gravity.START));
        rootFrame.addView(drawerHost, new FrameLayout.LayoutParams(-1, -1));
    }

    private void openDrawer() {
        rebuildDrawer();
        drawerOpen = true;
        drawerHost.setVisibility(View.VISIBLE);
        drawerHost.animate().cancel();
        drawerHost.setAlpha(Anim.style() == 0 ? 1f : 0f);
        if (Anim.style() != 0) drawerHost.animate().alpha(1f).setDuration(Anim.dur(160)).start();
        Anim.enter(drawerPanel, Anim.LEFT, Theme.dp(300));
    }

    private void closeDrawer() {
        if (!drawerOpen) return;
        drawerOpen = false;
        if (drawerEdit) { drawerEdit = false; rebuildDrawer(); }
        Anim.exit(drawerPanel, Anim.LEFT, Theme.dp(300), null);
        drawerHost.animate().alpha(0f).setDuration(Anim.style() == 0 ? 0 : Anim.dur(170)).withEndAction(() -> drawerHost.setVisibility(View.GONE)).start();
    }

    private void drawerHeader(String s) {
        TextView t = Theme.text(this, s.toUpperCase(), 11, Theme.ACCENT, true);
        t.setLetterSpacing(0.1f);
        t.setPadding(Theme.dp(22), Theme.dp(20), 0, Theme.dp(6));
        drawerPanel.addView(t);
    }

    private ViewGroup drawerScroll;

    private static int musicCount = -1;

    private String musicCountText(int n) { return n < 0 ? "♪ …" : "♪ " + n + " müzik"; }

    /** Telefonda taranmış (MediaStore) müzik sayısını arka planda sayar. */
    private void countMusic(final TextView tv) {
        if (musicCount >= 0) tv.setText(musicCountText(musicCount));
        new Thread(() -> {
            int n = -1;
            try (android.database.Cursor c = getContentResolver().query(android.provider.MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                    new String[]{android.provider.MediaStore.Audio.Media.DATA}, android.provider.MediaStore.Audio.Media.IS_MUSIC + "!=0", null, null)) {
                if (c != null) { n = 0; while (c.moveToNext()) if (!Blacklist.blocked(c.getString(0))) n++; }
            } catch (Throwable ignored) { }
            final int fn = n;
            if (fn >= 0) musicCount = fn;
            runOnUiThread(() -> { if (fn >= 0) tv.setText(musicCountText(fn)); else tv.setVisibility(View.GONE); });
        }).start();
    }

    private boolean drawerEdit;

    /** Düzenleme modu: satırlar sallanır, solda tutamaç (sürükle), sağda kırmızı eksi (sil). */
    private void editifyRows(final List<View> rows, final List<String> keys, final java.util.function.Consumer<List<String>> save,
                             final java.util.function.Consumer<String> remove, final List<Runnable> menus) {
        if (rows.isEmpty()) return;
        final List<View> handles = new ArrayList<>();
        for (int i = 0; i < rows.size(); i++) {
            final int idx = i;
            final LinearLayout row = (LinearLayout) rows.get(i);
            FrameLayout grip = new FrameLayout(this);
            grip.addView(new IconView(this, IconView.MENU, Theme.TEXT3), new FrameLayout.LayoutParams(Theme.dp(22), Theme.dp(22), Gravity.CENTER));
            row.addView(grip, 0, new LinearLayout.LayoutParams(Theme.dp(34), -1));
            row.setPadding(Theme.dp(6), 0, Theme.dp(10), 0);
            handles.add(grip);
            TextView minus = Theme.text(this, "−", 18, Color.WHITE, true);
            minus.setGravity(Gravity.CENTER);
            minus.setIncludeFontPadding(false);
            android.graphics.drawable.GradientDrawable mg = new android.graphics.drawable.GradientDrawable();
            mg.setShape(android.graphics.drawable.GradientDrawable.OVAL);
            mg.setColor(0xFFFF1A1A);
            minus.setBackground(mg);
            LinearLayout.LayoutParams mp = new LinearLayout.LayoutParams(Theme.dp(22), Theme.dp(22));
            mp.leftMargin = Theme.dp(8);
            row.addView(minus, mp);
            minus.setOnClickListener(v -> { remove.accept(keys.get(idx)); rebuildDrawer(); });
            row.setOnLongClickListener(null);
            row.setLongClickable(false);
            if (menus != null) row.setOnClickListener(v -> menus.get(idx).run()); else row.setOnClickListener(null);
            android.animation.ObjectAnimator j = android.animation.ObjectAnimator.ofFloat(row, View.ROTATION, -0.9f, 0.9f);
            j.setDuration(95 + (idx % 3) * 17);
            j.setRepeatMode(android.animation.ValueAnimator.REVERSE);
            j.setRepeatCount(android.animation.ValueAnimator.INFINITE);
            row.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
                @Override public void onViewAttachedToWindow(View x) { if (!j.isStarted()) j.start(); }
                @Override public void onViewDetachedFromWindow(View x) { j.cancel(); x.setRotation(0f); }
            });
            if (row.isAttachedToWindow()) j.start();
        }
        DragReorder.attach(rows, handles, 0, (from, to) -> {
            List<String> k = new ArrayList<>(keys);
            String it = k.remove(from);
            k.add(to, it);
            save.accept(k);
            drawerPanel.post(this::rebuildDrawer);
        });
    }

    private void editEnter(View v) {
        v.performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS);
        drawerEdit = true;
        rebuildDrawer();
    }

    private void editDoneRow() {
        TextView done = Theme.text(this, "Bitti", 14, Theme.ACCENT, true);
        done.setGravity(Gravity.END);
        done.setPadding(Theme.dp(22), Theme.dp(2), Theme.dp(22), Theme.dp(2));
        done.setOnClickListener(v -> { drawerEdit = false; rebuildDrawer(); });
        drawerPanel.addView(done, new LinearLayout.LayoutParams(-1, Theme.dp(34)));
    }

    private int drawerScrollY = 0;
    private ScrollView drawerSv;

    private void rebuildDrawer() {
        if (drawerSv != null && drawerSv.getChildCount() > 0 && drawerSv.isAttachedToWindow()) drawerScrollY = drawerSv.getScrollY();
        drawerPanel.removeAllViews();
        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.VERTICAL);
        head.setPadding(Theme.dp(22), Theme.dp(34), Theme.dp(22), Theme.dp(18));
        head.setBackground(Theme.accentGradient(0));
        TextView t = Theme.text(this, "Müzik Yöneticisi", 20, Color.WHITE, true);
        TextView st = Theme.text(this, "Arşivle · etiketle · çal", 12, 0xCCFFFFFF, false);
        head.addView(t);
        LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(-2, -2);
        sp.topMargin = Theme.dp(4);
        head.addView(st, sp);
        drawerPanel.addView(head, new LinearLayout.LayoutParams(-1, -2));

        ScrollView sv = new ScrollView(this);
        drawerSv = sv;
        LinearLayout inner = new LinearLayout(this);
        inner.setOrientation(LinearLayout.VERTICAL);
        sv.addView(inner, new ViewGroup.LayoutParams(-1, -2));
        drawerPanel.addView(sv, new LinearLayout.LayoutParams(-1, 0, 1f));
        // içerik inner'a eklenir
        LinearLayout saved = drawerPanel;
        drawerPanel = inner;

        drawerHeader("Depolama");
        for (Storage.Root r : roots) {
            long[] sp2 = Storage.space(r.dir);
            LinearLayout c = new LinearLayout(this);
            c.setOrientation(LinearLayout.VERTICAL);
            c.setPadding(Theme.dp(22), Theme.dp(8), Theme.dp(22), Theme.dp(8));
            c.setBackground(Theme.ripple(Theme.rounded(Color.TRANSPARENT, 0), 0));
            TextView n = Theme.text(this, r.label, 15, Theme.TEXT, true);
            if (r.dir.equals(Storage.primary())) {
                LinearLayout top = new LinearLayout(this);
                top.setGravity(Gravity.CENTER_VERTICAL);
                top.addView(n, new LinearLayout.LayoutParams(0, -2, 1f));
                final TextView cnt = Theme.text(this, musicCountText(-1), 12, Theme.ACCENT, true);
                cnt.setPadding(Theme.dp(10), Theme.dp(3), Theme.dp(10), Theme.dp(3));
                cnt.setBackground(Theme.rounded((Theme.ACCENT & 0x00FFFFFF) | 0x26000000, 10));
                top.addView(cnt);
                c.addView(top, new LinearLayout.LayoutParams(-1, -2));
                countMusic(cnt);
            } else c.addView(n);
            if (sp2[1] > 0) {
                View bar = new View(this);
                bar.setBackground(Theme.rounded(Theme.SURFACE3, 3));
                FrameLayout barF = new FrameLayout(this);
                barF.addView(bar, new FrameLayout.LayoutParams(-1, -1));
                View fill = new View(this);
                fill.setBackground(Theme.accentGradient(3));
                float used = 1f - sp2[0] / (float) sp2[1];
                final int totalW = Theme.dp(256);
                barF.addView(fill, new FrameLayout.LayoutParams(Math.max(Theme.dp(6), (int) (totalW * used)), -1));
                LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(-1, Theme.dp(5));
                bp.topMargin = Theme.dp(8);
                c.addView(barF, bp);
                TextView info = Theme.text(this, Utils.size(sp2[0]) + " boş / " + Utils.size(sp2[1]), 11, Theme.TEXT3, false);
                LinearLayout.LayoutParams ip = new LinearLayout.LayoutParams(-2, -2);
                ip.topMargin = Theme.dp(6);
                c.addView(info, ip);
            }
            c.setOnClickListener(v -> { closeDrawer(); active().open(r.dir); });
            drawerPanel.addView(c);
        }

        drawerHeader("Canlı Radyo");
        drawerItem2(IconView.VOLUME, "Canlı Radyo", RadioPlayer.active() ? RadioPlayer.name() + " çalıyor" : "İnternet radyo kanalları", this::openRadio, null);
        drawerHeader("Müzik");
        drawerItem2(IconView.LIST, "Müzik kütüphanesi", "Son eklenenler, favoriler, listeler", () -> openLibrary(), null);

        List<Storage.Place> places = new ArrayList<>(Storage.places());
        final List<String> hidden = new ArrayList<>(java.util.Arrays.asList(Prefs.get("places_hidden", "").split("\n")));
        for (java.util.Iterator<Storage.Place> it = places.iterator(); it.hasNext();) if (hidden.contains(it.next().label)) it.remove();
        if (!places.isEmpty() || drawerEdit) {
            drawerHeader("Hızlı erişim");
            if (drawerEdit) editDoneRow();
            final List<Storage.Place> ordered = new ArrayList<>(places);
            final List<String> pOrd = new ArrayList<>(java.util.Arrays.asList(Prefs.get("places_order", "").split("\n")));
            java.util.Collections.sort(ordered, (x, y) -> {
                int ix = pOrd.indexOf(x.label), iy = pOrd.indexOf(y.label);
                return Integer.compare(ix < 0 ? 999 : ix, iy < 0 ? 999 : iy);
            });
            final List<View> prow = new ArrayList<>();
            final List<String> pkeys = new ArrayList<>();
            for (Storage.Place p : ordered) {
                drawerItem(p.icon, p.label, () -> active().open(p.dir), null);
                prow.add(drawerPanel.getChildAt(drawerPanel.getChildCount() - 1));
                pkeys.add(p.label);
            }
            if (drawerEdit) {
                editifyRows(prow, pkeys, order -> Prefs.put("places_order", String.join("\n", order)), key -> {
                    List<String> hl = new ArrayList<>(java.util.Arrays.asList(Prefs.get("places_hidden", "").split("\n")));
                    hl.remove("");
                    hl.add(key);
                    Prefs.put("places_hidden", String.join("\n", hl));
                }, null);
                if (!Prefs.get("places_hidden", "").isEmpty())
                    drawerItem(IconView.REFRESH, "Gizlenen hızlı erişimleri geri getir", () -> { Prefs.put("places_hidden", ""); rebuildDrawer(); }, null);
            } else {
                for (View rw : prow) rw.setOnLongClickListener(v -> { editEnter(v); return true; });
            }
        }
        List<String> bm = Prefs.bookmarks();
        drawerHeader("Yer imleri");
        if (bm.isEmpty()) {
            TextView h = Theme.text(this, "Klasördeyken ⋮ menüsünden “Yer imi ekle” de.", 12, Theme.TEXT3, false);
            h.setPadding(Theme.dp(22), 0, Theme.dp(22), Theme.dp(6));
            drawerPanel.addView(h);
        }
        final List<View> brow = new ArrayList<>();
        final List<String> bkeys = new ArrayList<>();
        final List<Runnable> bmenus = new ArrayList<>();
        for (String p : bm) {
            final File f = new File(p);
            String par = f.getParent() == null ? "" : f.getParent();
            final TextView[] stv = new TextView[1];
            stv[0] = drawerItem2(IconView.BOOKMARK, bmLabel(p), f.isDirectory() ? par : "Klasör bulunamadı", () -> active().open(f), () -> bookmarkMenu(p));
            if (f.isDirectory() && stv[0] != null) FolderStats.get(f, fst -> stv[0].setText(FolderStats.text(fst) + "  ·  " + par));
            brow.add(drawerPanel.getChildAt(drawerPanel.getChildCount() - 1));
            bkeys.add(p);
            bmenus.add(() -> bookmarkMenu(p));
        }
        if (drawerEdit) {
            editifyRows(brow, bkeys, order -> Prefs.saveBookmarks(order), key -> {
                List<String> bl = Prefs.bookmarks();
                bl.remove(key);
                Prefs.saveBookmarks(bl);
            }, bmenus);
        } else {
            for (int bi = 0; bi < brow.size(); bi++) {
                final int bj = bi;
                brow.get(bi).setOnLongClickListener(v -> { editEnter(v); return true; });
            }
        }
        drawerHeader("Çalma listeleri");
        drawerItem2(IconView.STAR, "Favoriler", Playlists.count(Playlists.FAV) + " parça", () -> openPlaylists(Playlists.FAV), null);
        drawerItem2(IconView.LIST, "Çalma listelerim", (Playlists.names().size() - 1) + " liste", () -> openPlaylists(null), null);
        drawerHeader("Araçlar");
        File[] binItems = FileOps.trashDir().listFiles();
        int binCount = binItems == null ? 0 : binItems.length;
        drawerItem2(IconView.TRASH, "Çöp kutusu", binCount == 0 ? "Boş" : binCount + " öğe", () -> active().open(FileOps.trashDir()), null);
        {
            View trow = drawerPanel.getChildAt(drawerPanel.getChildCount() - 1);
            if (trow instanceof LinearLayout) {
                LinearLayout tr = (LinearLayout) trow;
                trashRow = tr;
                // satırın sonunda kırmızı, hafifçe aşağı yukarı sallanan boşaltma düğmesi; basılı tutunca boşaltır
                final FrameLayout bin = new FrameLayout(this);
                bin.setBackground(Theme.rippleCircle(0));
                bin.addView(new IconView(this, IconView.BIN_CLEAR, 0xFFFF1A1A), new FrameLayout.LayoutParams(Theme.dp(22), Theme.dp(22), Gravity.CENTER));
                bin.setContentDescription("Çöp kutusunu boşalt (basılı tut)");
                bin.setOnClickListener(v -> Utils.toast(this, "Boşaltmak için basılı tut"));
                bin.setOnLongClickListener(v -> {
                    v.performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS);
                    emptyTrash();
                    return true;
                });
                final android.animation.ObjectAnimator wob = android.animation.ObjectAnimator.ofFloat(bin, View.TRANSLATION_Y, 0f, -Theme.dp(3), Theme.dp(3), 0f);
                wob.setDuration(900);
                wob.setRepeatCount(android.animation.ValueAnimator.INFINITE);
                bin.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
                    @Override public void onViewAttachedToWindow(View x) { if (!wob.isStarted()) wob.start(); }
                    @Override public void onViewDetachedFromWindow(View x) { wob.cancel(); }
                });
                tr.addView(bin, new LinearLayout.LayoutParams(Theme.dp(40), Theme.dp(40)));
            }
        }
        drawerItem(IconView.COPY, "Kopya müzikleri bul", () -> findDuplicates(), null);
        if (new File(getFilesDir(), "crash.log").exists()) drawerItem(IconView.INFO, "Çökme kaydı", this::showCrashLog, null);
        drawerItem(IconView.CLOCK, "Çalma seçenekleri", () -> PlayOptions.show(this), null);
        drawerItem(IconView.GEAR, "Ayarlar", this::openSettings, null);
        View pad = new View(this);
        drawerPanel.addView(pad, new LinearLayout.LayoutParams(-1, Theme.dp(24)));
        drawerPanel = saved;
        final ScrollView svf = sv;
        final int keepY = drawerScrollY;
        svf.getViewTreeObserver().addOnPreDrawListener(new android.view.ViewTreeObserver.OnPreDrawListener() {
            @Override public boolean onPreDraw() { svf.getViewTreeObserver().removeOnPreDrawListener(this); svf.scrollTo(0, keepY); return true; }
        });
    }

    /** Açık/kapalı anahtarlı çekmece satırı: açıkken yeşil ve "Açık", kapalıyken gri ve "Kapalı". */
    private void drawerToggle(int icon, String label, String key, boolean def, Runnable after) {
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(Theme.dp(22), 0, Theme.dp(16), 0);
        row.setBackground(Theme.ripple(Theme.rounded(Color.TRANSPARENT, 0), 0));
        row.addView(new IconView(this, icon, Theme.TEXT2), new LinearLayout.LayoutParams(Theme.dp(22), Theme.dp(22)));
        TextView t = Theme.text(this, label, 15, Theme.TEXT, false);
        t.setSingleLine(true);
        t.setEllipsize(android.text.TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(0, -2, 1f);
        tp.leftMargin = Theme.dp(16);
        row.addView(t, tp);
        TextView st = Theme.text(this, "", 12, Theme.TEXT3, true);
        LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(-2, -2);
        sp.rightMargin = Theme.dp(8);
        row.addView(st, sp);
        FrameLayout track = new FrameLayout(this);
        View knob = new View(this);
        knob.setBackground(Theme.rounded(Color.WHITE, 12));
        track.addView(knob, new FrameLayout.LayoutParams(Theme.dp(20), Theme.dp(20), Gravity.CENTER_VERTICAL | Gravity.START));
        row.addView(track, new LinearLayout.LayoutParams(Theme.dp(46), Theme.dp(26)));
        Runnable paint = () -> {
            boolean on = Prefs.flag(key, def);
            track.setBackground(Theme.rounded(on ? Theme.OK : Theme.SURFACE3, 13));
            st.setText(on ? "Açık" : "Kapalı");
            st.setTextColor(on ? Theme.OK : Theme.TEXT3);
            knob.animate().translationX(on ? Theme.dp(23) : Theme.dp(3)).setDuration(140).start();
        };
        paint.run();
        row.setOnClickListener(v -> {
            Prefs.putFlag(key, !Prefs.flag(key, def));
            paint.run();
            if (after != null) after.run();
        });
        drawerPanel.addView(row, new LinearLayout.LayoutParams(-1, Theme.dp(52)));
    }

    private RadioView radioView;

    private void openRadio() {
        if (radioView != null) return;
        closeDrawer();
        radioView = new RadioView(this, new RadioView.Host() {
            @Override public void close() { closeRadio(); }
            @Override public void openRecordings(File dir) { closeRadio(); active().open(dir); }
        });
        rootFrame.addView(radioView, new FrameLayout.LayoutParams(-1, -1));
        Anim.enter(radioView, Anim.RIGHT, Theme.dp(120));
    }

    private void closeRadio() {
        if (radioView == null) return;
        final RadioView rv = radioView;
        radioView = null;
        Anim.exit(rv, Anim.RIGHT, Theme.dp(120), () -> rootFrame.removeView(rv));
    }

    private PlaylistView playlistView;

    private void showCrashLog() {
        File f = new File(getFilesDir(), "crash.log");
        String t = "";
        try (java.io.BufferedReader r = new java.io.BufferedReader(new java.io.FileReader(f))) {
            StringBuilder sb = new StringBuilder(); String l; int n = 0;
            while ((l = r.readLine()) != null && n++ < 60) sb.append(l).append('\n');
            t = sb.toString();
        } catch (Exception ignored) { }
        new Sheet(this).title("Çökme kaydı").message(t.isEmpty() ? "Boş" : t)
                .item(IconView.TRASH, "Kaydı sil", () -> { f.delete(); Utils.toast(this, "Silindi"); }).show();
    }

    private boolean dockLists;

    /** Üç çizgiye uzun basış / Listeler düğmesi: liste gezinti çubuğunu açar, tekrar basınca klasöre döner. */
    private boolean listPending;

    private void listsInPane() {
        Playlists.init(this);
        PaneView p = active();
        if (p.inList()) { p.exitSearch(); return; }
        openListKey(Prefs.get("lists_key", "@recent"));
    }

    /** Listeler modunda yana kaydırma: sıradaki / önceki listeye geçer. */
    private void swipeList(int dir) {
        List<String[]> it = PaneView.listBar.items();
        String cur = Prefs.get("lists_key", "@recent");
        int i = 0;
        for (int k = 0; k < it.size(); k++) if (it.get(k)[0].equals(cur)) i = k;
        int n = i + dir;
        if (n < 0 || n >= it.size()) return;
        openListKey(it.get(n)[0]);
    }

    private void installListBar() {
        PaneView.listBar = new PaneView.ListBar() {
            @Override public List<String[]> items() {
                List<String[]> l = new ArrayList<>();
                l.add(new String[]{"@recent", "Son eklenenler"});
                l.add(new String[]{"@played", "Son çalınanlar"});
                l.add(new String[]{"@top", "En çok çalınanlar"});
                l.add(new String[]{"pl:" + Playlists.FAV, "♥ Favoriler"});
                l.add(new String[]{"@all", "Tüm şarkılar"});
                l.add(new String[]{"@albums", "Albümler"});
                for (String n : Playlists.names()) {
                    if (n.endsWith(" (otomatik)") || Playlists.FAV.equals(n)) continue;
                    l.add(new String[]{"pl:" + n, n});
                }
                return l;
            }
            @Override public void pick(String key) { openListKey(key); }
            @Override public void search() { toggleSearch(); }
        };
    }

    private void openListKey(final String key) {
        final PaneView p = active();
        List<String[]> its = PaneView.listBar.items();
        int from = -1, to = -1;
        String prev = p.inList() ? Prefs.get("lists_key", "@recent") : "";
        for (int k = 0; k < its.size(); k++) { if (its.get(k)[0].equals(prev)) from = k; if (its.get(k)[0].equals(key)) to = k; }
        final int dir = from < 0 || to < 0 || from == to ? (from == to && from >= 0 ? 1 : 0) : (to > from ? 1 : -1);
        Prefs.put("lists_key", key);
        p.clearSelection();
        if (!p.inList()) {   // dosyalar yüklenmeden yan panel hemen liste düğmelerine geçsin (animasyonla)
            listPending = true;
            syncDock();
            rootFrame.postDelayed(() -> listPending = false, 1500);
        }
        if (key.startsWith("pl:")) {
            final String n = key.substring(3);
            final List<File> fs = new ArrayList<>();
            for (String q : Playlists.get(n)) fs.add(new File(q));
            p.slideSwitch(dir, () -> { p.setListsMode(key); p.showList(n, fs, n); });
            return;
        }
        if ("@played".equals(key)) { final List<File> r = Stats.recentFiles(200); p.slideSwitch(dir, () -> { p.setListsMode(key); p.showList("Son çalınanlar", r); }); return; }
        if ("@top".equals(key)) { final List<File> r = Stats.mostPlayed(200); p.slideSwitch(dir, () -> { p.setListsMode(key); p.showList("En çok çalınanlar", r); }); return; }
        new Thread(() -> {
            if ("@all".equals(key)) {
                final List<File> r = recentAddedFiles(Integer.MAX_VALUE);
                final java.text.Collator col = java.text.Collator.getInstance(new java.util.Locale("tr", "TR"));
                Collections.sort(r, (x, y) -> col.compare(x.getName(), y.getName()));
                runOnUiThread(() -> p.slideSwitch(dir, () -> { p.setListsMode(key); p.showList("Tüm şarkılar", r); }));
            } else if ("@albums".equals(key)) {
                final List<Object[]> al = queryAlbums();
                runOnUiThread(() -> p.slideSwitch(dir, () -> { p.setListsMode(key); p.showAlbums(al); }));
            } else {
                final List<File> r = recentAddedFiles(100);
                runOnUiThread(() -> p.slideSwitch(dir, () -> { p.setListsMode(key); p.showList("Son eklenenler", r); }));
            }
        }).start();
    }

    /** {albüm adı, sanatçı, dosyalar} — albüm adına göre sıralı. */
    private List<Object[]> queryAlbums() {
        java.util.TreeMap<String, Object[]> map = new java.util.TreeMap<>(java.text.Collator.getInstance(new java.util.Locale("tr", "TR")));
        try (android.database.Cursor c = getContentResolver().query(android.provider.MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                new String[]{android.provider.MediaStore.Audio.Media.DATA, android.provider.MediaStore.Audio.Media.ALBUM, android.provider.MediaStore.Audio.Media.ARTIST},
                android.provider.MediaStore.Audio.Media.IS_MUSIC + "!=0", null,
                android.provider.MediaStore.Audio.Media.ALBUM + ", " + android.provider.MediaStore.Audio.Media.TRACK)) {
            while (c != null && c.moveToNext()) {
                String path = c.getString(0), al = c.getString(1), ar = c.getString(2);
                if (path == null || Blacklist.blocked(path)) continue;
                File f = new File(path);
                if (!f.isFile()) continue;
                if (al == null || al.trim().isEmpty() || al.equals("<unknown>")) al = "Bilinmeyen albüm";
                if (ar == null || ar.equals("<unknown>")) ar = "";
                Object[] o = map.get(al);
                if (o == null) { o = new Object[]{al, ar, new ArrayList<File>()}; map.put(al, o); }
                else if (!((String) o[1]).equals(ar) && !((String) o[1]).equals("Çeşitli sanatçılar")) o[1] = "Çeşitli sanatçılar";
                @SuppressWarnings("unchecked") List<File> fl = (List<File>) o[2];
                fl.add(f);
            }
        } catch (Throwable ignored) { }
        return new ArrayList<>(map.values());
    }

    private void openListInPane(final String n) {
        dockLists = false;
        if (n == null) {
            new Thread(() -> {
                final List<File> r = recentAddedFiles(100);
                runOnUiThread(() -> { active().showList("Son eklenen", r); syncDock(); });
            }).start();
            return;
        }
        final List<File> fs = new ArrayList<>();
        for (String p : Playlists.get(n)) fs.add(new File(p));
        active().showList(n, fs, n);
        syncDock();
    }

    /** Oynatma listesi açıkken yan çubuk: dosya gezgini işlemleri yok, liste yönetimi var. */
    private List<Object[]> listManageDock(final PaneView p) {
        final String edit = p.listEditName();
        List<Object[]> d = new ArrayList<>();
        d.add(dk(IconView.PLAY, "Çal (seçili ya da tümü)", "Çal", false, () -> {
            List<File> q = new ArrayList<>();
            List<File> base = p.selectedFiles().isEmpty() ? p.shownFiles() : p.selectedInOrder();
            for (File f : base) if (f.isFile() && Utils.kindOf(f) == Utils.K_AUDIO) q.add(f);
            if (q.isEmpty()) { Utils.toast(this, "Listede müzik yok"); return; }
            Player.get(this).play(q, 0);
            p.clearSelection();
        }));
        d.add(dk(IconView.SHUFFLE, "Karıştırarak çal", "Karıştır", false, () -> {
            List<File> q = new ArrayList<>();
            for (File f : p.shownFiles()) if (f.isFile() && Utils.kindOf(f) == Utils.K_AUDIO) q.add(f);
            if (q.isEmpty()) { Utils.toast(this, "Listede müzik yok"); return; }
            Collections.shuffle(q);
            Player.get(this).play(q, 0);
        }));
        d.add(dk(IconView.CLOSE, "Listeden kaldır (dosya silinmez)", "Kaldır", false, () -> need(p, s -> { p.removeFromList(s); p.clearSelection(); })));
        d.add(dk(IconView.TRASH, "Dosyayı çöp kutusuna at (diskten)", "Sil", true, () -> need(p, s -> trashSelected())));
        d.add(dk(IconView.LIST, "Başka listeye ekle…", "Ekle", false, () -> need(p, s -> { PlaylistView.pickAndAdd(this, s); })));
        d.add(dk(IconView.MOVE, "Başka listeye taşı…", "Taşı", false, () -> need(p, s -> {
            final List<String> names = new ArrayList<>();
            for (String n : Playlists.names()) if (!n.endsWith(" (otomatik)") && !n.equals(edit)) names.add(n);
            if (names.isEmpty()) { Utils.toast(this, "Başka liste yok"); return; }
            Sheet.choose(this, "Hangi listeye taşınsın?", names, i -> {
                List<String> ps = new ArrayList<>();
                for (File f : s) ps.add(f.getAbsolutePath());
                Playlists.add(names.get(i), ps);
                p.removeFromList(s);
                p.clearSelection();
            });
        })));
        d.add(dk(IconView.FOLDER_PLUS, "Seçilenlerden yeni liste oluştur", "Liste yap", false, () -> need(p, s -> {
            Sheet.input(this, "Yeni çalma listesi", "Liste adı", "", "Oluştur", nm -> {
                if (Playlists.create(nm)) {
                    List<String> ps = new ArrayList<>();
                    for (File f : s) ps.add(f.getAbsolutePath());
                    Playlists.add(nm.trim(), ps);
                    Utils.toast(this, "Liste oluşturuldu · " + ps.size() + " parça");
                    p.clearSelection();
                } else Utils.toast(this, "Bu ad boş ya da zaten var");
            });
        })));
        d.add(dk(IconView.FOLDER_PLUS, "Yeni boş liste", "Yeni", false, () ->
            Sheet.input(this, "Yeni çalma listesi", "Liste adı", "", "Oluştur", nm -> {
                if (Playlists.create(nm)) { Utils.toast(this, "Liste oluşturuldu"); syncDock(); }
                else Utils.toast(this, "Bu ad boş ya da zaten var");
            })));
        if (edit != null && !Playlists.FAV.equals(edit)) {
            d.add(dk(IconView.EDIT, "Listeyi yeniden adlandır", "Ad ver", false, () ->
                Sheet.input(this, "Liste adı", "Liste adı", edit, "Kaydet", nm -> {
                    if (Playlists.rename(edit, nm.trim())) { p.setListName(nm.trim()); syncDock(); }
                    else Utils.toast(this, "Bu ad boş ya da zaten var");
                })));
            d.add(dk(IconView.TRASH, "Listeyi sil (müzik dosyaları silinmez)", "Listeyi sil", true, () ->
                Sheet.confirm(this, "Liste silinsin mi?", edit + " silinir (müzik dosyaları silinmez).", "Sil", true, () -> {
                    Playlists.delete(edit);
                    p.exitSearch();
                })));
        }
        d.add(dk(IconView.SELECT_ALL, "Tümünü seç", "Tümü", false, p::selectAll));
        d.add(dk(IconView.CLOSE, "Seçimi bırak", "Bırak", false, p::clearSelection));
        d.add(dk(IconView.BACK, "Listeden çık, klasöre dön", "Klasör", false, p::exitSearch));
        return d;
    }

    private List<Object[]> listsDock() {
        List<Object[]> d = new ArrayList<>();
        d.add(dk(IconView.BACK, "Listelerden çık", "Geri", false, () -> { dockLists = false; syncDock(); }));
        d.add(new Object[]{IconView.CLOCK_ADD, "Son eklenen şarkılar", "Son", (Runnable) () -> openListInPane(null), false, active().inList() && "Son eklenen".equals(active().listTitle())});
        for (final String n : Playlists.names()) {
            if (n.endsWith(" (otomatik)")) continue;
            String sh = n.length() > 8 ? n.substring(0, 7) + "…" : n;
            d.add(new Object[]{Playlists.FAV.equals(n) ? IconView.HEART_FILL : IconView.LIST, n + "  (" + Playlists.count(n) + ")", sh, (Runnable) () -> openListInPane(n), false, active().inList() && n.equals(active().listTitle())});
        }
        return d;
    }

    private List<File> recentAddedFiles(int n) {
        List<File> out = new ArrayList<>();
        try (android.database.Cursor c = getContentResolver().query(android.provider.MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                new String[]{android.provider.MediaStore.Audio.Media.DATA}, android.provider.MediaStore.Audio.Media.IS_MUSIC + "!=0", null,
                android.provider.MediaStore.Audio.Media.DATE_ADDED + " DESC")) {
            while (c != null && c.moveToNext() && out.size() < n) {
                String p = c.getString(0);
                if (p == null || Blacklist.blocked(p)) continue;
                File f = new File(p);
                if (f.isFile()) out.add(f);
            }
        } catch (Throwable ignored) { }
        return out;
    }

    private void openPlaylists(String name) {
        if (playlistView != null) return;
        playlistView = new PlaylistView(this, () -> closePlaylists(), name);
        rootFrame.addView(playlistView, new FrameLayout.LayoutParams(-1, -1));
        Anim.enter(playlistView, Anim.RIGHT, Theme.dp(120));
    }

    private void closePlaylists() {
        if (playlistView == null) return;
        final PlaylistView pv = playlistView;
        playlistView = null;
        Anim.exit(pv, Anim.RIGHT, Theme.dp(120), () -> rootFrame.removeView(pv));
    }

    private SettingsView settingsView;
    private static boolean reopenSettings;
    private static int settingsScroll;

    /** Tema/dil değişince etkinlik yeniden kurulur; Ayarlar açık kalsın, kaydırma yeri korunsun. */
    private void keepSettings() {
        reopenSettings = settingsView != null;
        settingsScroll = settingsView != null ? settingsView.scrollPos() : 0;
    }


    // ------------------------------------------------------------ mini çalar konumu
    private String miniMode = "top";
    private FrameLayout miniCard;
    private LinearLayout miniBubble;
    private TextView bubTitle, bubArtist;
    private IconView bubIcon;
    private final Runnable bubTick = new Runnable() {
        @Override public void run() {
            if (miniBubble == null) return;
            Player pl = Player.get(MainActivity.this);
            File cur = pl.current();
            boolean show = cur != null && playerUi != null && !playerUi.isPopupShown();
            if (miniFloat != null && (!show)) collapseBubble();
            miniBubble.setVisibility(show && miniFloat == null ? View.VISIBLE : View.GONE);
            if (show) {
                Thumbs.Meta mt = Thumbs.get().cachedMeta(cur);
                String t = mt != null && !mt.title.isEmpty() ? mt.title : cur.getName();
                if (!t.contentEquals(bubTitle.getText())) bubTitle.setText(t);
                String ar = mt != null ? mt.artist : "";
                bubArtist.setText(ar);
                bubArtist.setVisibility(ar.isEmpty() ? View.GONE : View.VISIBLE);
                bubIcon.set(pl.isPlaying() ? IconView.PAUSE : IconView.PLAY);
            }
            miniBubble.postDelayed(this, 500);
        }
    };

    /** Mini çaları ayardaki konuma taşır: top (üstte), bottom (altta), card (yüzen kart), bubble (sürüklenebilir balon). */
    private void placeMini() {
        if (xp || playerUi == null) return;
        String mode = Prefs.get("mini_pos", "top");
        miniMode = mode;
        View c = playerUi.compact;
        if (c.getParent() instanceof ViewGroup) ((ViewGroup) c.getParent()).removeView(c);
        if (miniCard != null) { rootFrame.removeView(miniCard); miniCard = null; }
        collapseBubble();
        if (miniBubble != null) { miniBubble.removeCallbacks(bubTick); rootFrame.removeView(miniBubble); miniBubble = null; }
        DockMenu.bottomView = null;
        DockMenu.topView = null;
        int at = rootFrame.indexOfChild(column) + 1;
        if (mode.equals("bottom")) {
            c.setBackground(Theme.roundedTop(Theme.SURFACE, 0));
            column.addView(c, new LinearLayout.LayoutParams(-1, -2));
            DockMenu.bottomView = c;
        } else if (mode.equals("card")) {
            c.setBackground(Theme.rounded(Theme.SURFACE2, 18));
            miniCard = new FrameLayout(this);
            miniCard.setElevation(Theme.dp(8));
            miniCard.addView(c, new FrameLayout.LayoutParams(-1, -2));
            FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM);
            lp.bottomMargin = Theme.dp(10);
            rootFrame.addView(miniCard, Math.min(at, rootFrame.getChildCount()), lp);
            cardMargins(DockMenu.posF);
        } else if (mode.equals("bubble")) {
            buildBubble(at);
        } else {
            c.setBackground(Theme.roundedTop(Theme.SURFACE, 0));
            column.addView(c, 0, new LinearLayout.LayoutParams(-1, -2));
            DockMenu.topView = c;
        }
        DockMenu.refit();
    }

    private FrameLayout miniFloat;

    /** Balona dokununca: mini çalar, balonun durduğu yerde yüzen kart olarak açılır; dışına dokununca balona döner. */
    private void expandBubble() {
        if (miniBubble == null || miniFloat != null || playerUi == null) return;
        final View c = playerUi.compact;
        if (c.getParent() instanceof ViewGroup) ((ViewGroup) c.getParent()).removeView(c);
        miniFloat = new FrameLayout(this);
        miniFloat.setClickable(true);
        miniFloat.setOnClickListener(v -> collapseBubble());
        final FrameLayout card = new FrameLayout(this);
        card.setBackground(Theme.rounded(Theme.SURFACE2, 18));
        card.setElevation(Theme.dp(12));
        c.setBackground(Theme.rounded(Theme.SURFACE2, 18));
        card.setClickable(true);
        card.addView(c, new FrameLayout.LayoutParams(-1, -2));
        int w = Theme.dp(46), pad = Theme.dp(10);
        float pos = DockMenu.posF;
        final FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(-1, -2, Gravity.TOP);
        lp.rightMargin = pad + Math.round(w * (1f - pos));
        lp.leftMargin = pad + Math.round(w * pos);
        final int y0 = Math.round(miniBubble.getTop() + miniBubble.getTranslationY());
        lp.topMargin = y0;
        miniFloat.addView(card, lp);
        rootFrame.addView(miniFloat, Math.min(rootFrame.indexOfChild(miniBubble) + 1, rootFrame.getChildCount()), new FrameLayout.LayoutParams(-1, -1));
        miniBubble.setVisibility(View.GONE);
        card.post(() -> {
            int maxY = rootFrame.getHeight() - card.getHeight() - Theme.dp(10);
            lp.topMargin = Math.max(Theme.dp(10), Math.min(y0, maxY));
            card.setLayoutParams(lp);
        });
        Anim.enter(card, Anim.BOTTOM, Theme.dp(24));
    }

    private void collapseBubble() {
        if (miniFloat == null) return;
        FrameLayout f = miniFloat;
        miniFloat = null;
        View c = playerUi.compact;
        if (c.getParent() instanceof ViewGroup) ((ViewGroup) c.getParent()).removeView(c);
        rootFrame.removeView(f);
        if (miniBubble != null) miniBubble.setVisibility(View.VISIBLE);
    }

    private void cardMargins(float pos) {
        if (miniCard == null || !(miniCard.getLayoutParams() instanceof FrameLayout.LayoutParams)) return;
        FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) miniCard.getLayoutParams();
        int w = Theme.dp(46), pad = Theme.dp(10);
        lp.rightMargin = pad + Math.round(w * (1f - pos));
        lp.leftMargin = pad + Math.round(w * pos);
        miniCard.setLayoutParams(lp);
    }

    private void buildBubble(int at) {
        final Player pl = Player.get(this);
        miniBubble = new LinearLayout(this) {
            private float dx, dy, sx, sy; private boolean drag;
            @Override public boolean onInterceptTouchEvent(android.view.MotionEvent e) {
                switch (e.getActionMasked()) {
                    case android.view.MotionEvent.ACTION_DOWN: sx = e.getRawX(); sy = e.getRawY(); dx = getTranslationX() - sx; dy = getTranslationY() - sy; drag = false; break;
                    case android.view.MotionEvent.ACTION_MOVE:
                        if (!drag && (Math.abs(e.getRawX() - sx) > Theme.dp(8) || Math.abs(e.getRawY() - sy) > Theme.dp(8))) { drag = true; return true; }
                        break;
                    default: break;
                }
                return false;
            }
            @Override public boolean onTouchEvent(android.view.MotionEvent e) {
                switch (e.getActionMasked()) {
                    case android.view.MotionEvent.ACTION_DOWN: return true;
                    case android.view.MotionEvent.ACTION_MOVE: {
                        int pw = ((View) getParent()).getWidth(), ph = ((View) getParent()).getHeight();
                        float nx = Math.max(-getLeft(), Math.min(pw - getWidth() - getLeft(), e.getRawX() + dx));
                        float ny = Math.max(-getTop(), Math.min(ph - getHeight() - getTop(), e.getRawY() + dy));
                        setTranslationX(nx); setTranslationY(ny);
                        return true;
                    }
                    case android.view.MotionEvent.ACTION_UP: case android.view.MotionEvent.ACTION_CANCEL: {
                        int pw = ((View) getParent()).getWidth(), ph = ((View) getParent()).getHeight();
                        float fx = (getLeft() + getTranslationX()) / Math.max(1f, pw - getWidth());
                        float fy = (getTop() + getTranslationY()) / Math.max(1f, ph - getHeight());
                        Prefs.puti("mini_bx", Math.round(Math.max(0, Math.min(1, fx)) * 1000));
                        Prefs.puti("mini_by", Math.round(Math.max(0, Math.min(1, fy)) * 1000));
                        return true;
                    }
                    default: return true;
                }
            }
        };
        miniBubble.setOrientation(LinearLayout.HORIZONTAL);
        miniBubble.setGravity(Gravity.CENTER_VERTICAL);
        miniBubble.setBackground(Theme.rounded(Theme.SURFACE2, 26));
        miniBubble.setElevation(Theme.dp(10));
        miniBubble.setPadding(Theme.dp(4), Theme.dp(4), Theme.dp(14), Theme.dp(4));
        FrameLayout pb = new FrameLayout(this);
        pb.setBackground(Theme.rounded(Theme.ACCENT, 22));
        bubIcon = new IconView(this, IconView.PLAY, Color.WHITE);
        pb.addView(bubIcon, new FrameLayout.LayoutParams(Theme.dp(24), Theme.dp(24), Gravity.CENTER));
        pb.setOnClickListener(v -> expandBubble());
        pb.setOnLongClickListener(v -> { pl.toggle(); return true; });
        miniBubble.addView(pb, new LinearLayout.LayoutParams(Theme.dp(44), Theme.dp(44)));
        bubTitle = Theme.text(this, "", 13, Theme.TEXT, true);
        bubTitle.setSingleLine(true);
        bubTitle.setEllipsize(android.text.TextUtils.TruncateAt.END);
        bubTitle.setMaxWidth(Theme.dp(150));
        bubArtist = Theme.text(this, "", 11, Theme.TEXT2, false);
        bubArtist.setSingleLine(true);
        bubArtist.setEllipsize(android.text.TextUtils.TruncateAt.END);
        bubArtist.setMaxWidth(Theme.dp(150));
        bubArtist.setVisibility(View.GONE);
        LinearLayout tcol = new LinearLayout(this);
        tcol.setOrientation(LinearLayout.VERTICAL);
        tcol.addView(bubTitle, new LinearLayout.LayoutParams(-2, -2));
        tcol.addView(bubArtist, new LinearLayout.LayoutParams(-2, -2));
        tcol.setOnClickListener(v -> expandBubble());
        bubTitle.setOnClickListener(v -> expandBubble());
        bubArtist.setOnClickListener(v -> expandBubble());
        LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(-2, -2);
        tl.leftMargin = Theme.dp(10);
        miniBubble.addView(tcol, tl);
        miniBubble.setVisibility(View.GONE);
        rootFrame.addView(miniBubble, Math.min(at, rootFrame.getChildCount()), new FrameLayout.LayoutParams(-2, -2, Gravity.TOP | Gravity.START));
        miniBubble.post(() -> {
            int pw = rootFrame.getWidth(), ph = rootFrame.getHeight();
            float fx = Prefs.geti("mini_bx", 500) / 1000f, fy = Prefs.geti("mini_by", 880) / 1000f;
            miniBubble.setTranslationX(fx * Math.max(0, pw - miniBubble.getWidth()));
            miniBubble.setTranslationY(fy * Math.max(0, ph - miniBubble.getHeight()));
        });
        miniBubble.post(bubTick);
    }

    private VideoViewer videoViewer;
    private TextViewer textViewer;

    private void openVideo(File f) {
        if (videoViewer != null) return;
        videoViewer = new VideoViewer(this, f, new VideoViewer.Host() {
            @Override public void close() { closeVideo(); }
            @Override public void openExternal(File x) { MainActivity.this.openExternal(x); }
            @Override public void share(File x) { shareOne(x); }
        });
        rootFrame.addView(videoViewer, new FrameLayout.LayoutParams(-1, -1));
        Anim.enter(videoViewer, Anim.RIGHT, Theme.dp(120));
    }

    private void closeVideo() {
        if (videoViewer == null) return;
        final VideoViewer v = videoViewer;
        videoViewer = null;
        Anim.exit(v, Anim.RIGHT, Theme.dp(120), () -> rootFrame.removeView(v));
    }

    private void openText(File f) {
        if (textViewer != null) return;
        textViewer = new TextViewer(this, f, new TextViewer.Host() {
            @Override public void close() { closeText(); }
            @Override public void openExternal(File x) { MainActivity.this.openExternal(x); }
            @Override public void share(File x) { shareOne(x); }
        });
        rootFrame.addView(textViewer, new FrameLayout.LayoutParams(-1, -1));
        Anim.enter(textViewer, Anim.RIGHT, Theme.dp(120));
    }

    private void closeText() {
        if (textViewer == null) return;
        final TextViewer v = textViewer;
        textViewer = null;
        Anim.exit(v, Anim.RIGHT, Theme.dp(120), () -> rootFrame.removeView(v));
    }

    private PdfViewer pdfViewer;
    private PhotoViewer photoViewer;

    private FrameLayout coverView;

    @Override
    public void onShowCover(File pdf) {
        if (coverView != null) return;
        final FrameLayout fl = new FrameLayout(this);
        fl.setBackgroundColor(0xFF000000);
        fl.setClickable(true);
        final ZoomImageView z = new ZoomImageView(this);
        z.setMaxZoom(6f);
        fl.addView(z, new FrameLayout.LayoutParams(-1, -1));
        final TextView st = Theme.text(this, "Yüksek çözünürlük hazırlanıyor…", 12, 0xFFFFFFFF, false);
        st.setPadding(Theme.dp(12), Theme.dp(6), Theme.dp(12), Theme.dp(6));
        st.setBackground(Theme.rounded(0x99000000, 14));
        FrameLayout.LayoutParams sl = new FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        sl.bottomMargin = Theme.dp(28);
        fl.addView(st, sl);
        TextView name = Theme.text(this, pdf.getName(), 13, 0xFFFFFFFF, true);
        name.setSingleLine(true);
        name.setEllipsize(android.text.TextUtils.TruncateAt.MIDDLE);
        name.setPadding(Theme.dp(16), Theme.dp(34), Theme.dp(16), Theme.dp(8));
        fl.addView(name, new FrameLayout.LayoutParams(-1, -2, Gravity.TOP));
        z.setListener(new ZoomImageView.Listener() {
            @Override public void onTap() { closeCover(); }
            @Override public void onSwipe(int dir) { }
            @Override public void onSettled() { }
        });
        android.graphics.Bitmap small = EbookStats.cachedCover(pdf);
        if (small != null) z.setBitmap(small);
        coverView = fl;
        rootFrame.addView(fl, new FrameLayout.LayoutParams(-1, -1));
        Anim.enter(fl, Anim.BOTTOM, Theme.dp(60));
        int w = Math.min(2400, Math.max(1080, getResources().getDisplayMetrics().widthPixels * 2));
        EbookStats.coverHd(pdf, w, b -> {
            if (coverView != fl) return;
            if (b != null) { z.setBitmap(b); st.setVisibility(View.GONE); }
            else st.setText("Kapak yüklenemedi");
        });
    }

    private void closeCover() {
        if (coverView == null) return;
        final FrameLayout v = coverView;
        coverView = null;
        Anim.exit(v, Anim.BOTTOM, Theme.dp(60), () -> rootFrame.removeView(v));
    }

    private void openPdf(File f) {
        if (pdfViewer != null) return;
        pdfViewer = new PdfViewer(this, f, new PdfViewer.Host() {
            @Override public void close() { closePdf(); }
            @Override public void openExternal(File x) { MainActivity.this.openExternal(x); }
            @Override public void share(File x) { shareOne(x); }
        });
        rootFrame.addView(pdfViewer, new FrameLayout.LayoutParams(-1, -1));
        Anim.enter(pdfViewer, Anim.RIGHT, Theme.dp(120));
    }

    private void closePdf() {
        if (pdfViewer == null) return;
        final PdfViewer v = pdfViewer;
        pdfViewer = null;
        Anim.exit(v, Anim.RIGHT, Theme.dp(120), () -> rootFrame.removeView(v));
    }

    private void openPhotos(List<File> imgs, int idx) {
        if (photoViewer != null) return;
        photoViewer = new PhotoViewer(this, imgs, idx, new PhotoViewer.Host() {
            @Override public void close() { closePhotos(); }
            @Override public void openExternal(File x) { MainActivity.this.openExternal(x); }
            @Override public void share(File x) { shareOne(x); }
            @Override public void trash(File x, Runnable done) { trashOne(x, done); }
        });
        rootFrame.addView(photoViewer, new FrameLayout.LayoutParams(-1, -1));
        Anim.enter(photoViewer, Anim.RIGHT, Theme.dp(120));
    }

    private void closePhotos() {
        if (photoViewer == null) return;
        final PhotoViewer v = photoViewer;
        photoViewer = null;
        Anim.exit(v, Anim.RIGHT, Theme.dp(120), () -> rootFrame.removeView(v));
    }

    private void shareOne(File x) {
        Intent i = new Intent(Intent.ACTION_SEND);
        i.setType(Utils.mime(x.getName()));
        i.putExtra(Intent.EXTRA_STREAM, ShareProvider.uriFor(x));
        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        try { startActivity(Intent.createChooser(i, "Paylaş")); } catch (Exception e) { Utils.toast(this, "Paylaşılamadı"); }
    }

    private StorageMap storageMap;

    private void openStorageMap() {
        if (storageMap != null) return;
        storageMap = new StorageMap(this, new StorageMap.Host() {
            @Override public void close() { closeStorageMap(); }
            @Override public void openFolder(File dir) { closeStorageMap(); active().open(dir); }
        });
        rootFrame.addView(storageMap, new FrameLayout.LayoutParams(-1, -1));
        Anim.enter(storageMap, Anim.RIGHT, Theme.dp(120));
    }

    private void closeStorageMap() {
        if (storageMap == null) return;
        final StorageMap sm = storageMap;
        storageMap = null;
        Anim.exit(sm, Anim.RIGHT, Theme.dp(120), () -> rootFrame.removeView(sm));
    }

    private LibraryView libraryView;

    @Override public void openLibrarySearch() {
        openLibrary(0);
        if (libraryView != null) libraryView.focusSearch();
    }

    @Override public void openLibrary(int tab) {
        if (libraryView != null) { libraryView.setTab(tab); return; }
        openLibrary();
        if (libraryView != null) libraryView.setTab(tab);
    }

    @Override public void openLibrary() {
        if (libraryView != null) return;
        libraryView = new LibraryView(this, new LibraryView.Host() {
            @Override public void close() { closeLibrary(); }
            @Override public void openPlaylists(String name) { MainActivity.this.openPlaylists(name); }
        });
        rootFrame.addView(libraryView, new FrameLayout.LayoutParams(-1, -1));
        Anim.enter(libraryView, Anim.RIGHT, Theme.dp(120));
    }

    private void closeLibrary() {
        if (libraryView == null) return;
        final LibraryView lv = libraryView;
        libraryView = null;
        Anim.exit(lv, Anim.RIGHT, Theme.dp(120), () -> rootFrame.removeView(lv));
    }

    @Override public void openSongWorld() {
        if (SongWorld.current != null || playerUi == null) return;
        File f = Player.get(this).current();
        if (f == null) return;
        SongWorld w = new SongWorld(this, playerUi, this, f);
        rootFrame.addView(w, new FrameLayout.LayoutParams(-1, -1));
        Anim.enter(w, Anim.BOTTOM, Theme.dp(160));
    }

    @Override public void openSettings() {
        if (settingsView != null) return;
        settingsView = new SettingsView(this, settingsHost());
        rootFrame.addView(settingsView, new FrameLayout.LayoutParams(-1, -1));
        Anim.enter(settingsView, Anim.RIGHT, Theme.dp(120));
    }

    private boolean themeDirty;

    /** Temayı yeniden kurar ama Ayarlar ekranını kapatıp açmadan, olduğu yerde yeniler. */
    private void refreshSettingsInPlace() {
        if (settingsView == null) { keepSettings(); recreate(); return; }
        themeDirty = true;
        Theme.init(this);
        Theme.styleWindow(this);
        rootFrame.setBackground(Theme.pageBg(this));
        BassFx.sync(rootFrame);
        int y = settingsView.scrollPos();
        rootFrame.removeView(settingsView);
        settingsView = new SettingsView(this, settingsHost());
        rootFrame.addView(settingsView, new FrameLayout.LayoutParams(-1, -1));
        settingsView.restoreScroll(y);
    }

    private SettingsView.Host settingsHost() {
        return new SettingsView.Host() {
            @Override public void reload() { reloadAll(); }
            @Override public void refresh() { if (!Prefs.get("mini_pos", "top").equals(miniMode)) placeMini(); refreshSettingsInPlace(); }
            @Override public void recreateUi() { keepSettings(); recreate(); }
            @Override public void close() { closeSettings(); }
            @Override public void applyTemplate() { if (playerUi != null) playerUi.applyTemplate(); }
        };
    }

    private boolean settingsFromDrawer;

    private void closeSettings() {
        if (settingsView == null) return;
        final boolean back = settingsFromDrawer;
        settingsFromDrawer = false;
        final SettingsView sv = settingsView;
        settingsView = null;
        final boolean dirty = themeDirty;
        themeDirty = false;
        Anim.exit(sv, Anim.RIGHT, Theme.dp(120), () -> { rootFrame.removeView(sv); if (dirty) recreate(); else if (back) openDrawer(); });
    }

    static int drawerColor(int icon) {
        switch (icon) {
            case IconView.HOME: return 0xFF62D2CF;
            case IconView.PHONE: return 0xFF60A5FA;
            case IconView.SDCARD: return 0xFFF59E0B;
            case IconView.DOWNLOAD: return 0xFF34D399;
            case IconView.CLOCK: return 0xFFA78BFA;
            case IconView.IMAGE: return 0xFF4ADE80;
            case IconView.VIDEO: return 0xFFFB7185;
            case IconView.NOTE: return 0xFF22D3EE;
            case IconView.BOOKMARK: return 0xFFFBBF24;
            case IconView.TRASH: return 0xFFF87171;
            case IconView.BIN_CLEAR: return 0xFFFB923C;
            case IconView.COPY: return 0xFFC084FC;
            case IconView.GEAR: return 0xFF94A3B8;
            case IconView.STAR: return 0xFFFBBF24;
            case IconView.LIST: return 0xFF62D2CF;
            case IconView.SCISSORS: return 0xFFF472B6;
            case IconView.PALETTE: return 0xFFFF6B8B;
            case IconView.SEARCH: return 0xFF60A5FA;
            case IconView.SHARE: return 0xFF34D399;
            case IconView.EDIT: return 0xFFA78BFA;
            case IconView.FOLDER: return 0xFFF59E0B;
            case IconView.WAND: return 0xFFFF6B8B;
            default: return Theme.ACCENT;
        }
    }

    private void drawerItem(int icon, String label, Runnable r, Runnable longPress) { drawerItem2(icon, label, null, r, longPress); }

    /** İki satırlı çekmece satırı (altta küçük açıklama); renkli simge karosu. Alt satırı döndürür. */
    private TextView drawerItem2(int icon, String label, String subText, Runnable r, Runnable longPress) {
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(Theme.dp(18), 0, Theme.dp(16), 0);
        row.setBackground(Theme.ripple(Theme.rounded(Color.TRANSPARENT, 0), 0));
        int col = drawerColor(icon);
        FrameLayout tile = new FrameLayout(this);
        if (DrawerGlyph.has(icon)) {
            tile.setBackground(DrawerGlyph.tile(col, 12));
            tile.addView(new DrawerGlyph(this, icon, col), new FrameLayout.LayoutParams(Theme.dp(26), Theme.dp(26), Gravity.CENTER));
        } else {
            tile.setBackground(Theme.rounded((col & 0x00FFFFFF) | 0x2A000000, 12));
            tile.addView(new IconView(this, icon, col), new FrameLayout.LayoutParams(Theme.dp(20), Theme.dp(20), Gravity.CENTER));
        }
        row.addView(tile, new LinearLayout.LayoutParams(Theme.dp(38), Theme.dp(38)));
        LinearLayout tcol = new LinearLayout(this);
        tcol.setOrientation(LinearLayout.VERTICAL);
        TextView t = Theme.medium(Theme.text(this, label, 15, Theme.TEXT, false));
        t.setSingleLine(true);
        t.setEllipsize(android.text.TextUtils.TruncateAt.END);
        tcol.addView(t);
        TextView st = null;
        if (subText != null) {
            st = Theme.text(this, subText, 11, Theme.TEXT3, false);
            st.setSingleLine(true);
            st.setEllipsize(android.text.TextUtils.TruncateAt.MIDDLE);
            tcol.addView(st);
        }
        LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(0, -2, 1f);
        tp.leftMargin = Theme.dp(14);
        row.addView(tcol, tp);
        final boolean keep = "Çalma seçenekleri".equals(label) || "Çökme kaydı".equals(label) || "Çöp kutusunu boşalt".equals(label);
        final boolean toSettings = "Ayarlar".equals(label);
        row.setOnClickListener(v -> {
            if (keep) { r.run(); return; }          // pencere açılır, menü açık kalır; geri tuşu yalnız pencereyi kapatır
            if (toSettings) settingsFromDrawer = true;
            closeDrawer();
            r.run();
        });
        drawerPanel.addView(row, new LinearLayout.LayoutParams(-1, subText == null ? Theme.dp(52) : Theme.dp(60)));
        return st;
    }

    /**
     * Uzun basıp sürükleyerek sıra değiştirme. Parmak çekildikten kısa süre sonra yeni sıra kendiliğinden kaydedilir.
     * Sürüklemeden bırakılırsa (menu verilmişse) düzenleme menüsü açılır.
     */
    private void attachReorder(final List<View> rows, final List<String> keys, final java.util.function.Consumer<List<String>> save, final List<Runnable> menus) {
        if (rows.isEmpty()) return;
        final int slop = android.view.ViewConfiguration.get(this).getScaledTouchSlop();
        final Runnable[] pending = new Runnable[1];
        for (int idx = 0; idx < rows.size(); idx++) {
            final int start = idx;
            final View row = rows.get(idx);
            final float[] d = new float[2];
            final boolean[] st = new boolean[3];   // 0 sürükleme modu, 1 hareket etti, 2 yer değişti
            final int[] target = {start};
            final Runnable fire = () -> {
                st[0] = true;
                row.performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS);
                row.setElevation(Theme.dp(10));
                row.setBackground(Theme.rounded(Theme.SURFACE3, 14));
                row.animate().scaleX(1.04f).scaleY(1.04f).setDuration(120).start();
                if (row.getParent() != null) row.getParent().requestDisallowInterceptTouchEvent(true);
            };
            row.setOnTouchListener((v, e) -> {
                switch (e.getActionMasked()) {
                    case android.view.MotionEvent.ACTION_DOWN:
                        st[0] = false; st[1] = false; st[2] = false; target[0] = start;
                        d[0] = e.getRawX(); d[1] = e.getRawY();
                        v.postDelayed(fire, 380);
                        return false;
                    case android.view.MotionEvent.ACTION_MOVE: {
                        float dy = e.getRawY() - d[1];
                        if (!st[0]) {
                            if (Math.abs(dy) > slop * 2 || Math.abs(e.getRawX() - d[0]) > slop * 2) v.removeCallbacks(fire);
                            return false;
                        }
                        if (Math.abs(dy) > slop) st[1] = true;
                        if (row.getParent() != null) row.getParent().requestDisallowInterceptTouchEvent(true);
                        row.setTranslationY(dy);
                        float h = row.getHeight();
                        int nt = Math.max(0, Math.min(rows.size() - 1, Math.round(start + dy / h)));
                        if (nt != target[0]) { target[0] = nt; row.performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK); }
                        for (int j = 0; j < rows.size(); j++) {
                            if (j == start) continue;
                            float to = 0;
                            if (start < j && j <= nt) to = -h;
                            else if (nt <= j && j < start) to = h;
                            rows.get(j).animate().translationY(to).setDuration(110).start();
                        }
                        return true;
                    }
                    case android.view.MotionEvent.ACTION_UP:
                    case android.view.MotionEvent.ACTION_CANCEL: {
                        v.removeCallbacks(fire);
                        if (!st[0]) return false;
                        st[0] = false;
                        row.animate().scaleX(1f).scaleY(1f).setDuration(100).start();
                        row.setElevation(0);
                        row.setBackground(Theme.ripple(Theme.rounded(Color.TRANSPARENT, 0), 0));
                        for (View o : rows) o.animate().translationY(0).setDuration(100).start();
                        if (!st[1] || target[0] == start) {
                            if (!st[1] && menus != null && e.getActionMasked() == android.view.MotionEvent.ACTION_UP) menus.get(start).run();
                            return true;
                        }
                        final List<String> order = new ArrayList<>(keys);
                        String k = order.remove(start);
                        order.add(target[0], k);
                        if (pending[0] != null) drawerPanel.removeCallbacks(pending[0]);
                        pending[0] = () -> { save.accept(order); Utils.toast(this, "Sıra kaydedildi"); rebuildDrawer(); };
                        drawerPanel.postDelayed(pending[0], 600);
                        return true;
                    }
                }
                return false;
            });
        }
    }

    private String bmLabel(String path) {
        String l = Prefs.get("bm_" + path, "");
        if (!l.isEmpty()) return l;
        File f = new File(path);
        return f.getName().isEmpty() ? path : f.getName();
    }

    private void bookmarkMenu(String p) {
        Sheet s = new Sheet(this).title(bmLabel(p));
        s.item(IconView.EDIT, "Yer imini yeniden adlandır", () -> Sheet.input(this, "Yer imi adı", "Ad", bmLabel(p), "Kaydet", v -> {
            Prefs.put("bm_" + p, v.trim().equals(new File(p).getName()) ? "" : v.trim());
            rebuildDrawer();
        }));
        s.item(IconView.UP, "Yukarı taşı", () -> {
            List<String> l = Prefs.bookmarks();
            int i = l.indexOf(p);
            if (i > 0) { l.remove(i); l.add(i - 1, p); Prefs.saveBookmarks(l); rebuildDrawer(); }
        });
        s.item(IconView.FOLDER, "Diğer panelde aç", () -> { closeDrawer(); other().open(new File(p)); setPage(1 - curPage()); });
        s.item(IconView.TRASH, "Yer imini sil", () -> {
            List<String> l = Prefs.bookmarks();
            l.remove(p);
            Prefs.saveBookmarks(l);
            rebuildDrawer();
        });
        s.show();
    }

    // ------------------------------------------------------------ PaneView.Host

    @Override public List<Storage.Root> roots() { return roots; }

    @Override
    public void onSelectionChanged(PaneView p) {
        if (p == active()) { updateBars(); autoEbookTarget(p); }
    }

    private final boolean[] pickedPane = new boolean[2];
    private boolean autoOpening;
    private long uiBuiltAt = System.currentTimeMillis();
    private boolean ebookAuto;   // bu seçim için karşı panel zaten hazırlandı mı

    /** PDF seçilince karşı paneli Books/E-Kitap Arşivi klasörüne açar (kopyala/taşı hedefi hazır olsun). */
    private void autoEbookTarget(PaneView p) {
        if (!uiBuilt || panes[0] == null || panes[1] == null) return;
        boolean pdf = false;
        for (File f : p.selectedFiles()) if (EbookStats.isPdf(f)) { pdf = true; break; }
        if (!pdf) { ebookAuto = false; return; }
        if (ebookAuto || !Prefs.flag("ebook_auto", true)) return;
        ebookAuto = true;
        File arch = null;
        File base = Storage.primary();
        String[] names = {"Books/E-Kitap Arşivi", "Books/E-Kitap Arsivi", "Books/E-Kitap arşivi", "Books/E-kitap Arşivi"};
        for (String n : names) { File c = new File(base, n); if (c.isDirectory()) { arch = c; break; } }
        if (arch == null) return;
        PaneView o = other();
        if (o == p || o.isSearch()) return;
        if (pickedPane[1 - curPage()]) return;   // karşı panelde kendi seçtiği klasör kalsın
        if (o.dir() != null) {   // karşı panel zaten Books içinde (alt klasör dahil) ise dokunma
            String od = o.dir().getAbsolutePath(), bk = new File(base, "Books").getAbsolutePath();
            if (od.equals(bk) || od.startsWith(bk + "/")) return;
        }
        if (p.dir() != null && p.dir().equals(arch)) return;
        autoOpening = true;
        try { o.open(arch, false); } finally { autoOpening = false; }
        Utils.toast(this, "Karşı panel: E-Kitap Arşivi hazır");
    }

    @Override
    public void onLocationChanged(PaneView p) {
        if (uiBuilt && !autoOpening && System.currentTimeMillis() - uiBuiltAt > 2500) {
            for (int i = 0; i < 2; i++) if (panes[i] == p) pickedPane[i] = true;   // klasörü kendi seçti: dokunulmasın
        }
        if (!p.inList()) dockLists = false;
        updateTabs();
        if (p == active()) updateBars();
    }

    @Override
    public void onOpenFile(PaneView p, File f, List<File> same) {
        int kind = Utils.kindOf(f);
        if (kind == Utils.K_AUDIO) {
            int idx = same.indexOf(f);
            Player.get(this).play(same, Math.max(0, idx));
        } else if (kind == Utils.K_IMAGE) {
            List<File> imgs = new java.util.ArrayList<>();
            for (File x : same) if (Utils.kindOf(x) == Utils.K_IMAGE) imgs.add(x);
            if (!imgs.contains(f)) imgs.add(f);
            openPhotos(imgs, imgs.indexOf(f));
        } else if (EbookStats.isPdf(f)) {
            openPdf(f);
        } else if (kind == Utils.K_APK) {
            installApk(f);
        } else if (kind == Utils.K_VIDEO) {
            openVideo(f);
        } else if ((kind == Utils.K_TEXT || kind == Utils.K_OTHER) && !Utils.ext(f.getName()).matches("docx?|xlsx?|pptx?|odt|ods|epub|mobi") && TextViewer.looksText(f)) {
            openText(f);
        } else if (M3u.isM3u(f)) {
            Sheet s = new Sheet(this).title(f.getName());
            s.item(IconView.LIST, "Çalma listesi olarak içe aktar", () -> M3u.importFile(this, f));
            s.item(IconView.FILE, "Başka uygulamayla aç", () -> openExternal(f));
            s.show();
        } else if (f.getName().toLowerCase(Locale.ROOT).endsWith(".zip")) {
            Sheet s = new Sheet(this).title(f.getName());
            s.item(IconView.ARCHIVE, "Buraya çıkar (klasör açarak)", () -> unzip(f));
            s.item(IconView.FILE, "Başka uygulamayla aç", () -> openExternal(f));
            s.show();
        } else {
            openExternal(f);
        }
    }

    /** Android 13+: bildirimde / kilit ekranında çalar kontrolü için izin. */
    private void askNotifPermission() {
        java.util.List<String> need = new java.util.ArrayList<>();
        if (android.os.Build.VERSION.SDK_INT >= 33
                && checkSelfPermission("android.permission.POST_NOTIFICATIONS") != android.content.pm.PackageManager.PERMISSION_GRANTED)
            need.add("android.permission.POST_NOTIFICATIONS");
        if (!need.isEmpty()) requestPermissions(need.toArray(new String[0]), 78);
    }

    /** APK'ya dokununca doğrudan paket yükleyiciye aktarır. Gerekirse önce “bilinmeyen kaynaklar” izni istenir. */
    private void installApk(File f) {
        try {
            if (android.os.Build.VERSION.SDK_INT >= 26 && !getPackageManager().canRequestPackageInstalls()) {
                Utils.toast(this, "Önce bu uygulamaya “bu kaynaktan yükle” izni ver, sonra APK’ya tekrar dokun");
                Intent st = new Intent(android.provider.Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + getPackageName()));
                startActivity(st);
                return;
            }
            Intent i = new Intent(Intent.ACTION_VIEW);
            i.setDataAndType(ShareProvider.uriFor(f), "application/vnd.android.package-archive");
            i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(i);
        } catch (Throwable t) {
            Utils.toast(this, "Yükleyici açılamadı, başka uygulamayla deniyorum");
            openExternal(f);
        }
    }

    private void openExternal(File f) {
        Intent i = new Intent(Intent.ACTION_VIEW);
        i.setDataAndType(ShareProvider.uriFor(f), Utils.mime(f.getName()));
        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        try {
            startActivity(Intent.createChooser(i, "Şununla aç"));
        } catch (Exception e) {
            Utils.toast(this, "Bu dosyayı açabilecek uygulama bulunamadı");
        }
    }

    // ------------------------------------------------------------ PlayerUi.Host

    @Override
    public void editTags(File f) {
        openTagEditor(Collections.singletonList(f), 0);
    }

    @Override
    public void trackChanged() {
        if (uiBuilt && panes[0] != null && panes[1] != null) for (PaneView p : panes) p.refreshVisible();
    }

    @Override
    public void reveal(File f, boolean navigate) {
        if (!uiBuilt || panes[0] == null || panes[1] == null || f.getParentFile() == null) return;
        PaneView target = null;
        if (f.getParentFile().equals(active().dir())) target = active();
        else for (PaneView q : panes) if (f.getParentFile().equals(q.dir())) target = q;
        if (target == null) {
            if (!navigate) return;
            target = active();
            target.open(f.getParentFile());
        }
        if (navigate) target.markReveal(f); else target.markHighlightOnly(f);
    }

    @Override
    public void locate(File f) {
        if (f.getParentFile() != null) active().open(f.getParentFile());
    }

    // ------------------------------------------------------------ çubukları güncelle

    /** Yol göstergesi: her parçaya dokununca o klasör açılır. */
    private CharSequence crumbs(File dir) {
        File root = Storage.primary();
        String rp = root == null ? "" : root.getAbsolutePath();
        java.util.ArrayList<File> chain = new java.util.ArrayList<>();
        for (File f = dir; f != null; f = f.getParentFile()) {
            chain.add(0, f);
            if (f.getAbsolutePath().equals(rp)) break;
        }
        boolean underRoot = !chain.isEmpty() && chain.get(0).getAbsolutePath().equals(rp);
        android.text.SpannableStringBuilder sb = new android.text.SpannableStringBuilder();
        for (int i = 0; i < chain.size(); i++) {
            final File f = chain.get(i);
            String name = i == 0 ? (underRoot ? "Depolama" : (f.getParentFile() == null ? "Kök" : f.getName())) : f.getName();
            if (i > 0) sb.append("  ›  ");
            int st = sb.length();
            sb.append(name);
            sb.setSpan(new android.text.style.ClickableSpan() {
                @Override public void onClick(View w) { active().open(f); }
                @Override public void updateDrawState(android.text.TextPaint tp) { tp.setUnderlineText(false); tp.setColor(Theme.TEXT2); }
            }, st, sb.length(), android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
        return sb;
    }

    private void updateBars() {
        if (!uiBuilt || pasteBar == null || title == null) return;   // arayüz henüz tam kurulmadıysa dokunma
        if (selBtnIcon != null) selBtnIcon.tint(active().selectMode() || active().inSelection() ? Theme.ACCENT : Theme.TEXT);
        PaneView p = active();
        boolean sel = p.inSelection();
        if (sel) {
            long tot = 0;
            boolean unk = false;
            for (File sf : p.selectedFiles()) {
                if (sf.isDirectory()) {
                    FolderStats.Stat st = FolderStats.cached(sf);
                    if (st != null) tot += st.bytes; else unk = true;
                } else tot += sf.length();
            }
            title.setText(p.selectedCount() + " seçili · " + Utils.size(tot) + (unk ? "+" : ""));
            subtitle.setText("Eylem seç ya da ✕ ile bırak");
            navIcon.set(IconView.CLOSE);
            if (sortIcon != null) { sortIcon.set(IconView.SELECT_ALL); sortIcon.tint(Theme.ACCENT); }
        } else {
            if (sortIcon != null) { sortIcon.set(IconView.SORT); sortIcon.tint(Theme.TEXT); }
            File d = p.dir();
            title.setText(p.isSearch() ? "Arama sonuçları" : (d == null ? "" : (d.getParentFile() == null ? "Kök" : d.getName())));
            subtitle.setText(d == null ? "" : crumbs(d));
            navIcon.set(IconView.MENU);

        }
        syncDock();
        xpSync();
        if (!clip.isEmpty()) {
            pasteBar.setVisibility(View.VISIBLE);
            File src = clip.get(0).getParentFile();
            File dstDir = active().dir();
            pasteText.setText("📋 " + (clip.size() == 1 ? clip.get(0).getName() : clip.size() + " öğe")
                    + "\n" + (src == null ? "" : src.getName()) + "  →  " + (dstDir == null ? "?" : dstDir.getName())
                    + "  (" + (clipCut ? "taşınacak" : "kopyalanacak") + ")");
            pasteSync = true; pasteMove.setChecked(clipCut); pasteSync = false;
        } else {
            pasteBar.setVisibility(View.GONE);
        }
    }

    // ------------------------------------------------------------ menüler

    private void sortMenu() {
        final File sd = active().dir();
        final int[] cs = PaneView.sortOf(sd);
        final int cur = cs[0];
        final boolean asc = cs[1] == 1;
        final Sheet s = new Sheet(this).title("Sırala");
        if (sd != null) {
            TextView sub = Theme.text(this, "“" + sd.getName() + "” klasörü için, hatırlanır", 12, Theme.TEXT3, false);
            sub.setPadding(Theme.dp(4), 0, Theme.dp(4), Theme.dp(8));
            s.add(sub);
        }
        String[] names = {"Ada göre", "Tarihe göre", "Boyuta göre", "Türe göre"};
        for (int i2 = 0; i2 < names.length; i2++) {
            final int idx = i2;
            final boolean on = cur == i2;
            LinearLayout row = new LinearLayout(this);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(Theme.dp(14), Theme.dp(13), Theme.dp(14), Theme.dp(13));
            row.setBackground(on ? Theme.rounded((Theme.ACCENT & 0x00FFFFFF) | 0x26000000, 12) : Theme.ripple(Theme.rounded(Color.TRANSPARENT, 12), 12));
            TextView t = Theme.text(this, names[i2], 16, on ? Theme.ACCENT : Theme.TEXT, on);
            row.addView(t, new LinearLayout.LayoutParams(0, -2, 1f));
            if (on) row.addView(Theme.text(this, "✓", 18, Theme.ACCENT, true));
            row.setOnClickListener(v -> {
                s.dismiss();
                PaneView.setSort(sd, idx, asc);
                for (PaneView p : panes) p.resort();
            });
            s.add(row);
        }
        // yön: seçili ölçüte göre anlaşılır ifadelerle
        String[][] dirs = {{"A → Z", "Z → A"}, {"Eskiden yeniye", "Yeniden eskiye"}, {"Küçükten büyüğe", "Büyükten küçüğe"}, {"A → Z", "Z → A"}};
        TextView dl = Theme.text(this, "Yön", 12, Theme.TEXT3, true);
        dl.setPadding(Theme.dp(4), Theme.dp(14), Theme.dp(4), Theme.dp(6));
        s.add(dl);
        LinearLayout seg = new LinearLayout(this);
        seg.setBackground(Theme.rounded(Theme.SURFACE2, 12));
        seg.setPadding(Theme.dp(3), Theme.dp(3), Theme.dp(3), Theme.dp(3));
        for (int k = 0; k < 2; k++) {
            final boolean up = k == 0;
            final boolean on = asc == up;
            TextView b = Theme.text(this, dirs[Math.max(0, Math.min(3, cur))][k], 14, on ? Color.WHITE : Theme.TEXT2, true);
            b.setGravity(Gravity.CENTER);
            b.setPadding(Theme.dp(6), Theme.dp(10), Theme.dp(6), Theme.dp(10));
            if (on) b.setBackground(Theme.rounded(Theme.ACCENT, 10));
            b.setOnClickListener(v -> {
                s.dismiss();
                PaneView.setSort(sd, cur, up);
                for (PaneView p : panes) p.resort();
            });
            seg.addView(b, new LinearLayout.LayoutParams(0, -2, 1f));
        }
        s.add(seg);
        TextView def = Theme.text(this, "Bu sıralamayı tüm klasörlere uygula (Download hariç)", 13, Theme.TEXT2, false);
        def.setPadding(Theme.dp(4), Theme.dp(16), Theme.dp(4), Theme.dp(6));
        def.setOnClickListener(v -> {
            s.dismiss();
            Prefs.puti("sort", cur);
            Prefs.putFlag("asc", asc);
            Prefs.clearPrefix("fsort:", "fsort:" + new File(Storage.primary(), "Download").getAbsolutePath());
            for (PaneView p : panes) p.resort();
            Utils.toast(this, "Download hariç tüm klasörlerde bu sıralama kullanılacak");
        });
        s.add(def);
        s.show();
    }

    /** Görünüm seçenekleri (parmakla yakınlaştırıp uzaklaştırarak da değişir). */
    private void viewMenu() {
        final int cur = PaneView.viewMode();
        Sheet s = new Sheet(this).title("Görünüm");
        int[] icons = {IconView.MENU, IconView.FILE, IconView.MAP, IconView.MAP, IconView.MAP, IconView.FOLDER};
        for (int i = 0; i < PaneView.VIEW_NAMES.length; i++) {
            final int idx = i;
            s.item(icons[i], (cur == i ? "✓  " : "     ") + PaneView.VIEW_NAMES[i], () -> PaneView.setViewModeAll(idx));
        }
        s.item(IconView.INFO, "İpucu: listede iki parmağınla açıp kapatarak da değiştirebilirsin", () -> { });
        s.show();
    }

    private View moreBtn;

    private void moreMenu() {
        final PaneView p = active();
        DropMenu s = new DropMenu(this);
        s.header(p.dir() == null ? "Menü" : p.dir().getName());
        s.item(IconView.FOLDER_PLUS, "Yeni klasör", this::newFolder);
        s.item(IconView.MAP, "Görünüm: " + PaneView.VIEW_NAMES[PaneView.viewMode()], this::viewMenu);
        s.item(IconView.REFRESH, "Yenile", () -> { Thumbs.get().clear(); for (PaneView x : panes) x.reload(); });
        s.item(IconView.BOOKMARK, "Bu klasörü yer imine ekle", () -> {
            if (p.dir() == null) return;
            List<String> l = Prefs.bookmarks();
            if (!l.contains(p.dir().getAbsolutePath())) l.add(p.dir().getAbsolutePath());
            Prefs.saveBookmarks(l);
            Utils.toast(this, "Yer imine eklendi");
        });
        s.item(IconView.SWAP, "Diğer paneli bu klasöre aç", () -> { if (p.dir() != null) other().open(p.dir()); });
        s.item(IconView.SELECT_ALL, "Tümünü seç", p::selectAll);
        s.item(IconView.NOTE, "Bu klasördeki müzikleri seç", () -> p.selectWhere(Utils.K_AUDIO));
        s.item(IconView.PLAY, "Bu klasördeki müzikleri çal", () -> {
            List<File> q = new ArrayList<>();
            for (File f : p.shownFiles()) if (Utils.kindOf(f) == Utils.K_AUDIO) q.add(f);
            if (q.isEmpty()) { Utils.toast(this, "Burada müzik yok"); return; }
            Player.get(this).play(q, 0);
        });
        s.divider();
        s.item(IconView.INFO, "Klasör özellikleri", () -> { if (p.dir() != null) showProperties(Collections.singletonList(p.dir())); });
        final Player pl = Player.get(this);
        final File cur = pl.current();
        if (cur != null && cur.isFile()) {
            s.divider();
            s.header("Çalan şarkı: " + Utils.baseName(cur.getName()));
            final List<File> one = Collections.singletonList(cur);
            s.item(IconView.INFO, "Şarkı özellikleri", () -> showProperties(one));
            if (Utils.isTaggable(cur)) s.item(IconView.TAG_EDIT, "Etiketleri düzenle", () -> editTags(cur));
            s.item(IconView.EDIT, "Yeniden adlandır", () -> rename(cur));
            s.item(IconView.COPY, "Klasöre kopyala…", () -> pickAndTransfer(one, false));
            s.item(IconView.MOVE, "Klasöre taşı…", () -> pickAndTransfer(one, true));
            s.item(IconView.COPY, "Dosya adını kopyala", () -> Utils.copyNames(this, one));
            s.item(IconView.FOLDER, "Klasöründe göster", () -> { active().open(cur.getParentFile()); active().markReveal(cur); });
            s.danger(IconView.TRASH, "Çalan şarkıyı sil", () -> deletePlaying(cur));
        }
        s.item(IconView.GEAR, "Ayarlar", this::openSettings);
        s.show(moreBtn);
    }

    private void selectionMenu() {
        final PaneView p = active();
        final List<File> sel = p.selectedFiles();
        boolean anyAudio = false, single = sel.size() == 1;
        for (File f : sel) if (Utils.kindOf(f) == Utils.K_AUDIO) anyAudio = true;
        Sheet s = new Sheet(this).title(sel.size() + " öğe seçili");
        if (single) s.item(IconView.EDIT, "Yeniden adlandır", () -> rename(sel.get(0)));
        if (anyAudio) {
            s.item(IconView.PLAY, "Seçili müzikleri çal", () -> {
                List<File> q = new ArrayList<>();
                for (File f : sel) if (Utils.kindOf(f) == Utils.K_AUDIO) q.add(f);
                Player.get(this).play(q, 0);
                p.clearSelection();
            });
            s.item(IconView.WAND, "Toplu yeniden adlandır / klasörle", () -> BatchTools.renameDialog(this, sel, () -> { p.clearSelection(); reloadAll(); }));
        }
        s.item(IconView.COPY, "Diğer panele kopyala", () -> copyOther(sel, false));
        s.item(IconView.MOVE, "Diğer panele taşı", () -> copyOther(sel, true));
        s.item(IconView.ARCHIVE, "ZIP olarak sıkıştır", () -> zip(sel));
        if (single && sel.get(0).getName().toLowerCase(Locale.ROOT).endsWith(".zip")) s.item(IconView.ARCHIVE, "ZIP’i buraya çıkar", () -> unzip(sel.get(0)));
        if (single && sel.get(0).isDirectory()) s.item(IconView.BOOKMARK, "Yer imine ekle", () -> {
            List<String> l = Prefs.bookmarks();
            if (!l.contains(sel.get(0).getAbsolutePath())) l.add(sel.get(0).getAbsolutePath());
            Prefs.saveBookmarks(l);
            Utils.toast(this, "Yer imine eklendi");
        });
        s.item(IconView.SELECT_ALL, "Tümünü seç", p::selectAll);
        s.item(IconView.SWAP, "Seçimi ters çevir", p::invertSelection);
        s.item(IconView.INFO, "Özellikler", () -> showProperties(sel));
        s.show();
    }

    // ------------------------------------------------------------ dosya işlemleri

    @Override public void filesChanged() { reloadAll(); rebuildDrawer(); }

    /** Kütüphane / liste ekranlarından şarkı başlatılınca oynatıcı en öne gelsin (arka planda kalmasın). */
    public void showPlayerOnTop() {
        if (playerUi == null) return;
        playerUi.popup.bringToFront();
        playerUi.showPopup();
    }

    @Override public void songAction(int what, File f) {
        if (f == null || !f.exists()) return;
        List<File> one = Collections.singletonList(f);
        switch (what) {
            case 0: showProperties(one); break;
            case 1: Utils.copyNames(this, one); break;
            case 2: pickAndTransfer(one, false); break;
            case 3: pickAndTransfer(one, true); break;
            case 4: rename(f); break;
            case 5: reveal(f, true); break;
            case 6: deletePlaying(f); break;
            default: break;
        }
    }

    @Override public File dirAt(float rx, float ry) {
        if (!uiBuilt || panes[0] == null || panes[1] == null) return null;
        PaneView p = active();
        return p.isSearch() ? null : p.dirAtScreen(rx, ry);
    }

    @Override public File currentDir() {
        if (!uiBuilt || panes[0] == null || panes[1] == null) return null;
        PaneView p = active();
        return p.isSearch() ? null : p.dir();
    }

    private void reloadAll() {
        for (PaneView p : panes) p.reload();
    }

    private void newFolder() {
        final PaneView p = active();
        if (p.dir() == null || p.isSearch()) return;
        Sheet.input(this, "Yeni klasör", "Klasör adı", "", "Oluştur", name -> {
            name = Utils.safeName(name);
            if (name.isEmpty()) return;
            File f = new File(p.dir(), name);
            if (f.exists()) { Utils.toast(this, "Bu ad zaten var"); return; }
            if (f.mkdirs()) { p.reload(); } else Utils.toast(this, "Klasör oluşturulamadı");
        });
    }

    private void rename(File f) {
        Sheet.input(this, "Yeniden adlandır", "Yeni ad", f.getName(), "Kaydet", true, name -> {
            name = Utils.safeName(name);
            if (name.isEmpty() || name.equals(f.getName())) return;
            File dst = new File(f.getParentFile(), name);
            boolean caseOnly = name.equalsIgnoreCase(f.getName());
            if (dst.exists() && !caseOnly) { Utils.toast(this, "Bu ad zaten var"); return; }
            if (Utils.renameFile(f, dst)) {
                Thumbs.get().invalidate(f);
                FileOps.scan(this, f, dst);
                active().clearSelection();
                reloadAll();
                active().markReveal(dst);
                Utils.toast(this, "Yeni ad: " + dst.getName());
            } else {
                Utils.toast(this, "Yeniden adlandırılamadı");
            }
        });
    }

    /** Hedef klasörü seçtirip doğrudan kopyalar/taşır. */
    private void pickAndTransfer(List<File> items, boolean cut) {
        final List<File> list = new ArrayList<>(items);
        File start = other().dir() != null ? other().dir() : active().dir();
        String subject;
        if (list.size() == 1) subject = (list.get(0).isDirectory() ? "📁 " : "🎵 ") + list.get(0).getName();
        else subject = list.size() + " öğe: " + list.get(0).getName() + " ve diğerleri";
        FolderPicker.show(this, cut ? "Hangi klasöre taşınsın?" : "Hangi klasöre kopyalansın?", subject,
                cut ? "Buraya taşı" : "Buraya kopyala", start, dst -> confirmTransfer(list, dst, cut));
    }

    /** Hedef seçilince: kaç öğe / toplam boyut, “taşıma modu” kutusu ve hedef yolu ile onay penceresi. */
    private void confirmTransfer(final List<File> list, final File dst, final boolean cut) {
        final Sheet s = new Sheet(this, false).title(cut ? "Taşı" : "Kopyala");
        final TextView info = Theme.text(this, list.size() + " öğe  ·  boyut hesaplanıyor…", 15, Theme.TEXT, true);
        info.setPadding(Theme.dp(4), Theme.dp(6), Theme.dp(4), Theme.dp(6));
        s.add(info);
        final android.widget.CheckBox cb = new android.widget.CheckBox(this);
        cb.setText("Taşıma modu (kaynak dosyaları sil)");
        cb.setTextColor(Theme.TEXT);
        cb.setTextSize(14);
        cb.setChecked(cut);
        if (android.os.Build.VERSION.SDK_INT >= 21) cb.setButtonTintList(android.content.res.ColorStateList.valueOf(Theme.ACCENT));
        s.add(cb);
        String abs = dst.getAbsolutePath(), base = Storage.primary().getAbsolutePath();
        String rel = abs.equals(base) ? "Dahili depolama" : abs.startsWith(base + "/") ? abs.substring(base.length() + 1) : abs;
        TextView to = Theme.text(this, "Hedef:", 13, Theme.TEXT2, false);
        to.setPadding(Theme.dp(4), Theme.dp(10), Theme.dp(4), 0);
        s.add(to);
        TextView path = Theme.text(this, "📁  " + rel, 15, Theme.TEXT, true);
        path.setPadding(Theme.dp(4), Theme.dp(2), Theme.dp(4), Theme.dp(6));
        s.add(path);
        s.button("İptal", false, null);
        s.button("Tamam", true, () -> {
            active().clearSelection();
            transfer(list, dst, cb.isChecked());
        });
        s.show();
        new Thread(() -> {
            long total = 0;
            try { for (File f : list) total += FileOps.sizeOf(f); } catch (Throwable ignored) { }
            final long t = total;
            runOnUiThread(() -> info.setText(list.size() + " öğe  ·  " + Utils.size(t)));
        }, "boyut").start();
    }

    @Override
    public void onItemMenu(PaneView p, File f, float x, float y) {
        // dosya menüsü kenara gömülü çubuktur: dosyayı seçince çubuk kendiliğinden açılır
        if (!p.selectedFiles().contains(f)) p.selectOnly(f);
    }

    private void setClip(boolean cut) { setClip(active().selectedFiles(), cut); }

    private void setClip(List<File> files, boolean cut) {
        clip.clear();
        clip.addAll(files);
        clipCut = cut;
        active().clearSelection();
        updateBars();
        Utils.toast(this, clip.size() + " öğe " + (cut ? "kesildi" : "kopyalandı") + " — hedef klasöre gidip yapıştır");
    }

    private void paste() {
        final PaneView p = active();
        if (p.dir() == null || p.isSearch()) { Utils.toast(this, "Önce bir klasöre git"); return; }
        final List<File> items = new ArrayList<>(clip);
        final boolean cut = clipCut;
        final File dst = p.dir();
        clip.clear();
        updateBars();
        transfer(items, dst, cut);
    }

    private void copyOther(List<File> items, boolean cut) {
        File dst = other().dir();
        if (dst == null || other().isSearch()) { Utils.toast(this, "Diğer panel bir klasörde değil"); return; }
        active().clearSelection();
        transfer(new ArrayList<>(items), dst, cut);
    }

    private void transfer(List<File> items, File dst, boolean cut) {
        FileOps.run(this, cut ? "Taşınıyor" : "Kopyalanıyor", prog -> {
            long total = 0;
            for (File f : items) total += FileOps.sizeOf(f);
            prog.total(Math.max(1, total));
            for (File f : items) {
                if (prog.cancelled()) break;
                if (cut) FileOps.move(f, dst, prog); else FileOps.copy(f, dst, prog);
            }
        }, this::reloadAll);
    }

    /** Onay sormadan çöp kutusu klasörüne taşır. */
    /** Çalan şarkıyı çöp kutusuna atar; önce sıradakine geçer, kuyruktan çıkarır. */
    private void deletePlaying(final File f) {
        Sheet.confirm(this, "Çalan şarkı silinsin mi?", f.getName() + "\nÇöp kutusuna atılır, oradan geri alabilirsin.", "Sil", true, () -> {
            final Player pl = Player.get(this);
            File c = pl.current();
            if (c != null && c.equals(f)) {
                if (pl.queueSize() > 1) pl.next(false); else pl.stop();
            }
            int qi = pl.queue().indexOf(f);
            if (qi >= 0) pl.removeFromQueue(qi);
            final File bin = FileOps.trashDir();
            FileOps.run(this, "Çöp kutusuna atılıyor", prog -> {
                prog.total(1);
                prog.text(f.getName());
                FileOps.move(f, bin, prog);
                Thumbs.get().invalidate(f);
                prog.add(1);
            }, () -> { Utils.toast(this, "Çöp kutusuna atıldı"); reloadAll(); rebuildDrawer(); });
        });
    }

    /** Tek dosyayı onay sormadan çöp kutusuna atar (geri alınabilir). */
    private void trashOne(final File f, final Runnable done) {
        final File bin = FileOps.trashDir();
        FileOps.run(this, "Çöp kutusuna atılıyor", prog -> {
            prog.total(1);
            prog.text(f.getName());
            FileOps.move(f, bin, prog);
            Thumbs.get().invalidate(f);
            prog.add(1);
        }, () -> {
            Utils.toast(this, "Çöp kutusuna atıldı");
            if (done != null) done.run();
            reloadAll();
            rebuildDrawer();
        });
    }

    private void trashSelected() {
        final PaneView tp = active();
        final List<File> sel = tp.selectedFiles();
        if (sel.isEmpty()) return;
        active().clearSelection();
        final File bin = FileOps.trashDir();
        FileOps.run(this, "Çöp kutusuna atılıyor", prog -> {
            prog.total(sel.size());
            for (File f : sel) {
                if (prog.cancelled()) break;
                prog.text(f.getName());
                FileOps.move(f, bin, prog);
                Thumbs.get().invalidate(f);
                prog.add(1);
            }
        }, () -> {
            Utils.toast(this, sel.size() + " öğe çöp kutusuna atıldı");
            if (tp.inList()) tp.removeFromList(sel);
            reloadAll();
            rebuildDrawer();
        });
    }

    /** Çöp kutusundaki her şeyi onaysız kalıcı siler. */
    private void emptyTrash() {
        File bin = FileOps.trashDir();
        final File[] items = bin.listFiles();
        if (items == null || items.length == 0) { Utils.toast(this, "Çöp kutusu zaten boş"); return; }
        FileOps.run(this, "Çöp kutusu boşaltılıyor", prog -> {
            prog.total(items.length);
            for (File f : items) {
                if (prog.cancelled()) break;
                prog.text(f.getName());
                FileOps.delete(f);
                prog.touch(f);
                prog.add(1);
            }
        }, () -> {
            final java.util.List<String> names = new java.util.ArrayList<>();
            for (File f : items) names.add(f.getName());
            reloadAll();
            rebuildDrawer();
            drawerPanel.post(() -> rollTrash(names));
        });
    }

    private LinearLayout trashRow;

    /** Çekmecedeki çöp satırında, satırı aşmadan: dosya adları alttan yukarı kayar, sonra “Çöp kutusu boşaltıldı” yazıp kaybolur. */
    private void rollTrash(java.util.List<String> names) {
        final LinearLayout row = trashRow;
        if (row == null || row.getChildCount() < 2 || row.getParent() == null) { Utils.toast(this, "Çöp kutusu boşaltıldı"); return; }
        final View tcol = row.getChildAt(1);
        final FrameLayout roll = new FrameLayout(this);
        roll.setClipChildren(true);
        roll.setClipToPadding(true);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -1, 1f);
        lp.leftMargin = Theme.dp(14);
        tcol.setVisibility(View.GONE);
        row.addView(roll, 1, lp);
        final java.util.List<String> seq = new java.util.ArrayList<>(names.subList(0, Math.min(6, names.size())));
        seq.add(null);   // null = son yazı
        rollStep(row, roll, tcol, seq, 0);
    }

    private void rollStep(final LinearLayout row, final FrameLayout roll, final View tcol, final java.util.List<String> seq, final int i) {
        if (i >= seq.size() || roll.getParent() == null) {
            row.removeView(roll);
            tcol.setVisibility(View.VISIBLE);
            return;
        }
        final boolean last = seq.get(i) == null;
        final TextView t = Theme.medium(Theme.text(this, last ? "Çöp kutusu boşaltıldı" : seq.get(i), 15, last ? 0xFF16A34A : Theme.TEXT2, false));
        t.setSingleLine(true);
        t.setEllipsize(android.text.TextUtils.TruncateAt.END);
        t.setGravity(Gravity.CENTER_VERTICAL);
        roll.addView(t, new FrameLayout.LayoutParams(-1, -1));
        final float hgt = roll.getHeight() > 0 ? roll.getHeight() : Theme.dp(56);
        t.setTranslationY(hgt);
        t.animate().translationY(0).setDuration(230).setStartDelay(0).withEndAction(() ->
                t.animate().setStartDelay(last ? 1500 : 220).setDuration(230).translationY(-hgt)
                        .withEndAction(() -> { roll.removeView(t); rollStep(row, roll, tcol, seq, i + 1); }).start()).start();
    }

    private void deleteSelected() {
        final List<File> sel = active().selectedFiles();
        if (sel.isEmpty()) return;
        String msg = sel.size() == 1 ? sel.get(0).getName() : sel.size() + " öğe kalıcı olarak silinecek. Geri alınamaz.";
        Sheet.confirm(this, "Silinsin mi?", msg, "Sil", true, () -> {
            active().clearSelection();
            FileOps.run(this, "Siliniyor", prog -> {
                prog.total(sel.size());
                for (File f : sel) {
                    if (prog.cancelled()) break;
                    prog.text(f.getName());
                    FileOps.delete(f);
                    prog.touch(f);
                    Thumbs.get().invalidate(f);
                    prog.add(1);
                }
            }, this::reloadAll);
        });
    }

    private void shareSelected() {
        List<File> sel = active().selectedFiles();
        ArrayList<Uri> uris = new ArrayList<>();
        boolean allAudio = true;
        for (File f : sel) {
            if (f.isFile()) {
                uris.add(ShareProvider.uriFor(f));
                if (Utils.kindOf(f) != Utils.K_AUDIO) allAudio = false;
            }
        }
        if (uris.isEmpty()) { Utils.toast(this, "Klasörler paylaşılamaz; ZIP yap"); return; }
        Intent i = new Intent(uris.size() == 1 ? Intent.ACTION_SEND : Intent.ACTION_SEND_MULTIPLE);
        i.setType(allAudio ? "audio/*" : "*/*");
        if (uris.size() == 1) i.putExtra(Intent.EXTRA_STREAM, uris.get(0));
        else i.putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris);
        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        try {
            startActivity(Intent.createChooser(i, "Paylaş"));
        } catch (Exception e) {
            Utils.toast(this, "Paylaşılamadı");
        }
    }

    private void zip(List<File> items) {
        final File dir = active().dir();
        if (dir == null || items.isEmpty()) return;
        String base = items.size() == 1 ? Utils.baseName(items.get(0).getName()) : "Arsiv";
        final File out = Utils.uniqueFile(dir, base + ".zip");
        final List<File> copy = new ArrayList<>(items);
        active().clearSelection();
        FileOps.run(this, "ZIP hazırlanıyor", prog -> {
            long total = 0;
            for (File f : copy) total += FileOps.sizeOf(f);
            prog.total(Math.max(1, total));
            FileOps.zip(copy, out, prog);
        }, this::reloadAll);
    }

    private void unzip(File zip) {
        final File dir = Utils.uniqueFile(zip.getParentFile(), Utils.baseName(zip.getName()));
        active().clearSelection();
        FileOps.run(this, "ZIP çıkarılıyor", prog -> {
            prog.total(Math.max(1, zip.length()));
            FileOps.unzip(zip, dir, prog);
        }, this::reloadAll);
    }

    // ------------------------------------------------------------ etiket

    private void tagAction() {
        final List<File> mp3 = new ArrayList<>();
        for (File f : active().selectedFiles()) if (Utils.isTaggable(f)) mp3.add(f);
        if (mp3.isEmpty()) return;
        if (mp3.size() == 1) { openTagEditor(mp3, 0); return; }
        Sheet s = new Sheet(this).title(mp3.size() + " dosya seçili");
        s.item(IconView.EDIT, "Tek tek düzenle (sırayla)", () -> openTagEditor(mp3, 0));
        s.item(IconView.TAG_EDIT, "Toplu düzenle (hepsine aynı bilgi)", () -> BatchTools.tagDialog(this, mp3, () -> { active().clearSelection(); reloadAll(); }));
        s.item(IconView.WAND, "Toplu yeniden adlandır / klasörle", () -> BatchTools.renameDialog(this, mp3, () -> { active().clearSelection(); reloadAll(); }));
        s.show();
    }

    private void openTagEditor(List<File> files, int index) {
        String[] paths = new String[files.size()];
        for (int i = 0; i < paths.length; i++) paths[i] = files.get(i).getAbsolutePath();
        Intent i = new Intent(this, TagEditorActivity.class);
        i.putExtra("paths", paths);
        i.putExtra("index", index);
        startActivityForResult(i, REQ_TAG);
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req == 7701 && res == RESULT_OK && data != null && data.getData() != null) {
            if (PhotoBg.save(this, data.getData())) refreshSettingsInPlace();
            else Utils.toastLong(this, "Fotoğraf okunamadı.");
            return;
        }
        if (req == 7703) {
            if (res == RESULT_OK && data != null && data.getData() != null) {
                String p = Blacklist.fromTree(data.getData());
                if (p == null) Utils.toast(this, "Klasör okunamadı");
                else {
                    boolean ok = Blacklist.add(p);
                    Utils.toast(this, ok ? "Karalisteye eklendi" : "Bu klasör zaten listede");
                    musicCount = -1;
                    if (settingsView != null) refreshSettingsInPlace();
                }
            }
            return;
        }
        if (req == 7710 && res == RESULT_OK && data != null && data.getData() != null) {
            final android.net.Uri u = data.getData();
            new Thread(() -> {
                boolean ok = false;
                try {
                    android.graphics.BitmapFactory.Options o = new android.graphics.BitmapFactory.Options();
                    o.inJustDecodeBounds = true;
                    try (java.io.InputStream in = getContentResolver().openInputStream(u)) { android.graphics.BitmapFactory.decodeStream(in, null, o); }
                    int ss = 1;
                    while (o.outWidth / ss > 2000 || o.outHeight / ss > 2000) ss *= 2;
                    o = new android.graphics.BitmapFactory.Options();
                    o.inSampleSize = ss;
                    android.graphics.Bitmap bm;
                    try (java.io.InputStream in = getContentResolver().openInputStream(u)) { bm = android.graphics.BitmapFactory.decodeStream(in, null, o); }
                    if (bm != null) {
                        try (java.io.FileOutputStream fo = new java.io.FileOutputStream(new java.io.File(getFilesDir(), "viz_bg.jpg"))) { bm.compress(android.graphics.Bitmap.CompressFormat.JPEG, 90, fo); }
                        ok = true;
                    }
                } catch (Throwable ignored) { }
                final boolean fok = ok;
                runOnUiThread(() -> {
                    if (fok && playerUi != null) { playerUi.loadVizBg(); Utils.toast(this, "Arka plan değişti"); }
                    else Utils.toast(this, "Fotoğraf eklenemedi");
                });
            }).start();
            return;
        }
        if (req == 7702 && res == RESULT_OK && data != null && data.getData() != null) {
            final android.net.Uri u = data.getData();
            Utils.toast(this, "Şablon ekleniyor…");
            new Thread(() -> {
                final String n = Templates.importUri(this, u);
                runOnUiThread(() -> {
                    if (n == null) { Utils.toastLong(this, "Bu dosya geçerli bir Avee Player şablonu değil."); return; }
                    Templates.select(n);
                    if (playerUi != null) playerUi.applyTemplate();
                    Utils.toast(this, "Şablon eklendi: " + n);
                    if (SongWorld.current != null) SongWorld.current.rebuild();
                    if (settingsView != null) refreshSettingsInPlace();
                });
            }).start();
            return;
        }
        if (req == REQ_TAG && uiBuilt) {
            active().clearSelection();
            reloadAll();
        }
    }

    // ------------------------------------------------------------ özellikler

    private void showProperties(List<File> files) {
        final StringBuilder sb = new StringBuilder();
        Sheet s = new Sheet(this).title(files.size() == 1 ? files.get(0).getName() : files.size() + " öğe");
        final TextView tv = Theme.text(this, "Hesaplanıyor…", 13, Theme.TEXT2, false);
        tv.setLineSpacing(Theme.dp(4), 1f);
        tv.setTextIsSelectable(true);
        s.add(tv);
        s.button("Tamam", true, null);
        s.show();
        final List<File> copy = new ArrayList<>(files);
        new Thread(() -> {
            long size = 0;
            int nf = 0, nd = 0;
            for (File f : copy) {
                size += FileOps.sizeOf(f);
                if (f.isDirectory()) nd++; else nf++;
            }
            StringBuilder o = new StringBuilder();
            if (copy.size() == 1) {
                File f = copy.get(0);
                o.append("Yol:  ").append(f.getAbsolutePath()).append("\n");
                o.append("Tür:  ").append(f.isDirectory() ? "Klasör" : Utils.mime(f.getName())).append("\n");
                o.append("Değiştirilme:  ").append(Utils.dateTime(f.lastModified())).append("\n");
                if (f.isDirectory()) {
                    String[] l = f.list();
                    o.append("İçindeki öğe:  ").append(l == null ? 0 : l.length).append("\n");
                }
                if (Utils.kindOf(f) == Utils.K_AUDIO) {
                    Id3.Tag t = Patterns.tagOf(f);
                    o.append("\nBaşlık:  ").append(t.title).append("\nSanatçı:  ").append(t.artist)
                            .append("\nAlbüm:  ").append(t.album).append("\nTür:  ").append(t.genre)
                            .append("\nYıl:  ").append(t.date).append("\nParça:  ").append(t.track).append("\n");
                    if (t.version > 0) o.append("Etiket sürümü:  ID3v2.").append(t.version).append("\n");
                }
            } else {
                o.append("Dosya: ").append(nf).append("   Klasör: ").append(nd).append("\n");
            }
            o.append("Boyut:  ").append(Utils.size(size)).append(" (").append(size).append(" bayt)");
            final String res = o.toString();
            main.post(() -> tv.setText(res));
        }).start();
    }

    // ------------------------------------------------------------ kopya bulucu

    private void findDuplicates() {
        final File root = active().dir();
        if (root == null) return;
        final Sheet wait = new Sheet(this, false).title("Kopya müzikler aranıyor…");
        wait.message(root.getName() + " ve alt klasörleri taranıyor. Büyük arşivlerde birkaç dakika sürebilir.");
        wait.setCancelable(true);
        wait.show();
        final boolean[] cancelled = {false};
        wait.setOnDismissListener(d -> cancelled[0] = true);
        new Thread(() -> {
            List<File> audio = new ArrayList<>();
            collectAudio(root, audio, cancelled);
            Map<String, List<File>> groups = new HashMap<>();
            for (File f : audio) {
                if (cancelled[0]) return;
                Id3.Tag t = Patterns.tagOf(f);
                String key;
                if (!t.title.isEmpty() && !t.artist.isEmpty()) key = Utils.normKey(t.artist) + "|" + Utils.normKey(t.title);
                else key = "ad|" + Utils.normKey(Utils.baseName(f.getName()));
                List<File> l = groups.get(key);
                if (l == null) { l = new ArrayList<>(); groups.put(key, l); }
                l.add(f);
            }
            final List<List<File>> dups = new ArrayList<>();
            for (List<File> l : groups.values()) if (l.size() > 1) dups.add(l);
            Collections.sort(dups, (a, b) -> Utils.natural(a.get(0).getName(), b.get(0).getName()));
            main.post(() -> {
                if (cancelled[0]) return;
                wait.dismiss();
                showDuplicates(dups, audio.size());
            });
        }, "kopya-bul").start();
    }

    private void collectAudio(File d, List<File> out, boolean[] cancelled) {
        if (cancelled[0] || out.size() > 30000) return;
        File[] l = d.listFiles();
        if (l == null) return;
        for (File f : l) {
            if (f.getName().startsWith(".")) continue;
            if (f.isDirectory()) collectAudio(f, out, cancelled);
            else if (Utils.kindOfName(f.getName()) == Utils.K_AUDIO) out.add(f);
        }
    }

    private void showDuplicates(List<List<File>> dups, int total) {
        if (dups.isEmpty()) {
            Sheet.info(this, "Kopya bulunamadı", total + " müzik dosyası tarandı.");
            return;
        }
        Sheet s = new Sheet(this).title(dups.size() + " kopya grubu");
        s.message("Her grupta en büyük dosya korunur, diğerleri işaretlidir. İşaretlediklerin silinir.");
        final List<File> marked = new ArrayList<>();
        final List<android.widget.CheckBox> boxes = new ArrayList<>();
        final List<File> boxFiles = new ArrayList<>();
        int shown = 0;
        for (List<File> g : dups) {
            if (shown++ >= 60) break;
            File keep = g.get(0);
            for (File f : g) if (f.length() > keep.length()) keep = f;
            TextView h = Theme.text(this, Utils.baseName(keep.getName()), 13, Theme.ACCENT2, true);
            h.setSingleLine(true);
            h.setEllipsize(android.text.TextUtils.TruncateAt.END);
            LinearLayout.LayoutParams hp = new LinearLayout.LayoutParams(-1, -2);
            hp.topMargin = Theme.dp(14);
            s.add(h, hp);
            for (File f : g) {
                android.widget.CheckBox cb = new android.widget.CheckBox(this);
                String rel = f.getParent() == null ? "" : f.getParent();
                cb.setText(f.getName() + "\n" + Utils.size(f.length()) + "  ·  " + rel);
                cb.setTextSize(12);
                cb.setTextColor(Theme.TEXT2);
                cb.setChecked(f != keep);
                cb.setButtonTintList(android.content.res.ColorStateList.valueOf(Theme.DANGER));
                s.add(cb);
                boxes.add(cb);
                boxFiles.add(f);
            }
        }
        s.button("Kapat", false, null);
        s.dangerButton("İşaretlileri sil", () -> {
            for (int i = 0; i < boxes.size(); i++) if (boxes.get(i).isChecked()) marked.add(boxFiles.get(i));
            if (marked.isEmpty()) return;
            Sheet.confirm(this, marked.size() + " dosya silinsin mi?", "Bu işlem geri alınamaz.", "Sil", true, () ->
                    FileOps.run(this, "Siliniyor", prog -> {
                        prog.total(marked.size());
                        for (File f : marked) {
                            if (prog.cancelled()) break;
                            prog.text(f.getName());
                            FileOps.delete(f);
                            prog.touch(f);
                            prog.add(1);
                        }
                    }, this::reloadAll));
        });
        s.show();
    }

    // ------------------------------------------------------------ geri tuşu

    @Override
    public void onBackPressed() {
        if (settingsView != null) { closeSettings(); return; }
        if (coverView != null) { closeCover(); return; }
        if (miniFloat != null) { collapseBubble(); return; }
        if (videoViewer != null) { videoViewer.back(); return; }
        if (textViewer != null) { textViewer.back(); return; }
        if (photoViewer != null) { photoViewer.back(); return; }
        if (pdfViewer != null) { pdfViewer.back(); return; }
        if (storageMap != null) { storageMap.back(); return; }
        if (SongWorld.current != null) { SongWorld.current.back(); return; }
        if (playlistView != null) { playlistView.back(); return; }
        if (libraryView != null) { libraryView.back(); return; }
        if (radioView != null) { radioView.back(); return; }
        if (playlistView != null) { playlistView.back(); return; }
        if (!uiBuilt) { super.onBackPressed(); return; }
        if (playerUi.isPopupShown()) { playerUi.hidePopup(); return; }
        if (drawerOpen && drawerEdit) { drawerEdit = false; rebuildDrawer(); return; }
        if (drawerOpen) { closeDrawer(); return; }
        if (active().inSelection()) { active().clearSelection(); return; }
        if (searchShown) { toggleSearch(); return; }
        // geri = bir üst klasör (geçmiş listesi iki klasör arasında gidip gelmeye yol açıyordu)
        if (active().isSearch() && active().goBack()) return;
        if (active().goUp()) return;
        super.onBackPressed();
    }
}
