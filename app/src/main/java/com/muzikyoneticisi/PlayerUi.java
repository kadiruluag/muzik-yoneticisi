package com.muzikyoneticisi;

import android.app.Activity;
import android.content.res.ColorStateList;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;

import java.io.File;

/** Üstte açılan çalar penceresi (pop-up) ve küçük kontrol şeridi. */
public final class PlayerUi implements Player.Listener {

    public interface Host {
        void editTags(File f);
        void trackChanged();
        void locate(File f);
        void reveal(File f, boolean navigate);
        void openSettings();
        void openSongWorld();
        void openLibrary();
        default void openLibrary(int tab) { openLibrary(); }
        default void openLibrarySearch() { openLibrary(0); }
        default void filesChanged() { }
        /** Çalan şarkı için dosya işlemi: 0 özellikler, 1 adı kopyala, 2 kopyala, 3 taşı, 4 yeniden adlandır, 5 klasörde göster, 6 sil. */
        default void songAction(int what, File f) { }
        /** Açık klasör (arama değilse); çalan şarkıyı sürükleyip bırakmak için. */
        default File currentDir() { return null; }
        default File dirAt(float rx, float ry) { return null; }
    }

    private final Activity act;
    private final Host host;
    private final Player pl;
    private final Handler h = new Handler(Looper.getMainLooper());

    public final LinearLayout compact;
    public Runnable onCompactVis;
    public Runnable onPopupToggle;
    /** Yan panelin tarafı: 0 sağda, 1 solda, -1 yok. Tam ekran oynatıcı kartı panelin yanında boşluk bırakır, panel de loşlaşır. */
    private int dockSide = -1;
    public void setDock(int side) { if (side != dockSide) { dockSide = side; applyPlayerTheme(); } }

    /** Üst çubuğa gömülürken: karıştır, tekrarla ve kapat düğmeleri gizlenir; başlığa yer açılır. */
    public void slim() {
        if (cShufHolder != null) cShufHolder.setVisibility(View.GONE);
        if (cRepHolder != null) cRepHolder.setVisibility(View.GONE);
        View row = compact.getChildAt(0);
        if (row instanceof LinearLayout) { LinearLayout r = (LinearLayout) row; View last = r.getChildAt(r.getChildCount() - 1); if (last != null) last.setVisibility(View.GONE); }
    }
    /** Oynatıcıya özel, bordo yerine kıpkırmızı vurgu. */
    public static final int RED = 0xFFFF1A1A;

    public final FrameLayout popup;
    private LinearLayout btnRow;

    // şerit
    private final ImageView cCover;
    private final MarqueeText cTitle, cSub;
    private LinearLayout bigCol;
    private final IconView cPlay;
    private final SeekBar cSeek;
    private final TextView cPos, cDur;
    private boolean cDragging;
    // pop-up
    private final LinearLayout card;
    private final ImageView pCover;
    private TemplateView tplView;
    private BassViz bassViz;
    private FrameLayout bgBtn;
    private boolean vizOn;

    /** Kırmızı minik düğme kenardan içeri kayar, birkaç saniye durur ve geri çekilir; basınca arka plan seçilir. */
    private final Runnable peekRun = new Runnable() {
        @Override public void run() {
            if (vizOn && popupShown && bgBtn != null) {
                bgBtn.animate().cancel();
                bgBtn.setTranslationX(Theme.dp(48));
                bgBtn.animate().translationX(0).setDuration(300).setInterpolator(new android.view.animation.OvershootInterpolator(1.3f))
                        .withEndAction(() -> h.postDelayed(() -> { if (bgBtn != null) bgBtn.animate().translationX(Theme.dp(48)).setDuration(240).start(); }, 2600)).start();
            }
            h.postDelayed(this, 7500);
        }
    };

    private void setVizOn(boolean on) {
        vizOn = on;
        if (bassViz != null) bassViz.setVisibility(on ? View.VISIBLE : View.GONE);
        if (bgBtn != null) {
            bgBtn.animate().cancel();
            h.removeCallbacks(peekRun);
            if (on) { bgBtn.setTranslationX(Theme.dp(48)); bgBtn.setVisibility(View.VISIBLE); h.postDelayed(peekRun, 700); }
            else bgBtn.setVisibility(View.GONE);
        }
        if (bassViz != null) bassViz.invalidate();
    }

    /** Kullanıcının seçtiği arka plan fotoğrafını (varsa) görselleştiriciye yükler. */
    public void loadVizBg() {
        if (bassViz == null) return;
        File f = new File(act.getFilesDir(), "viz_bg.jpg");
        Bitmap b = null;
        if (f.exists()) { try { b = android.graphics.BitmapFactory.decodeFile(f.getAbsolutePath()); } catch (Throwable ignored) { } }
        bassViz.setBackgroundPhoto(b);
    }
    private final TextView pTitle, pArtist, pInfo, pPos, pDur, pQueue;
    private final SeekBar seek;
    private final IconView pPlay;
    private final FrameLayout shuffleChip, repeatChip;
    private TextView repeatBadge;
    private boolean dragging;
    private boolean popupShown;
    // dik (yan) çalar
    private int mode = 0; // 0 üst, 1 sol, 2 sağ
    private View scrimView;
    private LinearLayout side;
    private ImageView sCover;
    private TextView sTitle, sArtist, sPos, sDur;
    private VSeek sSeek;
    private IconView sPlay;
    private boolean sDragging;
    private long sDragStamp;
    private FrameLayout sideHandle;
    private boolean sideCollapsed;
    private final Runnable autoHide = this::collapseSide;
    // albüm videosu
    private FrameLayout coverBox;
    private FrameLayout cBox;
    private IconView favIcon, popFav;
    private FrameLayout cShufHolder, cRepHolder, eqChipView;
    private TextView cRepBadge;

    /** Favoriye alınınca kalp büyüyüp sıçrar, etrafında küçük kalpler uçar. */
    private void popHeart() {
        File cf = pl.current();
        popHeartOn(favIcon, cf != null && Playlists.isFav(cf.getAbsolutePath()));
    }

    /** Verilen kalp simgesi için aynı animasyon: sıçrama ve uçuşan küçük kalpler. */
    private void popHeartOn(final IconView icon, boolean fv) {
        if (icon == null) return;
        icon.animate().cancel();
        icon.setScaleX(fv ? 0.4f : 1f); icon.setScaleY(fv ? 0.4f : 1f);
        icon.animate().scaleX(1f).scaleY(1f).setDuration(Anim.dur(fv ? 520 : 180)).setInterpolator(new android.view.animation.OvershootInterpolator(fv ? 4f : 1f)).start();
        if (!fv || !(icon.getParent() instanceof FrameLayout)) return;
        final FrameLayout holder = (FrameLayout) icon.getParent();
        android.view.ViewParent vp = holder;
        for (int up = 0; up < 3 && vp instanceof android.view.ViewGroup; up++) { ((android.view.ViewGroup) vp).setClipChildren(false); vp = vp.getParent(); }
        for (int i = 0; i < 7; i++) {
            final IconView h = new IconView(act, IconView.HEART_FILL, i % 2 == 0 ? 0xFFFF1133 : 0xFFFF6B8B);
            int sz = Theme.dp(8 + (i % 3) * 3);
            holder.addView(h, new FrameLayout.LayoutParams(sz, sz, Gravity.CENTER));
            double ang = -Math.PI / 2 + (i - 3) * 0.5;
            float dist = Theme.dp(34 + (i % 3) * 10);
            h.setAlpha(0.95f);
            h.animate().translationX((float) Math.cos(ang) * dist).translationY((float) Math.sin(ang) * dist).alpha(0f).rotation((i - 3) * 20f)
                    .setDuration(Anim.dur(700)).setStartDelay(i * 25L).withEndAction(() -> holder.removeView(h)).start();
        }
    }

    private void updateFav() {
        File cf = pl.current();
        Playlists.init(act);
        if (favIcon != null) {
            boolean fv = cf != null && Playlists.isFav(cf.getAbsolutePath());
            favIcon.set(fv ? IconView.HEART_FILL : IconView.HEART).tint(fv ? 0xFFFF1133 : Theme.TEXT2);
        }
        if (popFav != null) {
            boolean fv2 = cf != null && Playlists.isFav(cf.getAbsolutePath());
            popFav.set(fv2 ? IconView.HEART_FILL : IconView.HEART).tint(fv2 ? 0xFFFF1133 : Theme.TEXT2);
        }
    }
    private android.graphics.Bitmap curCover;
    private EqPanel eqPanel;
    private int curBpm;
    private android.widget.ScrollView eqScroll;
    private FrameLayout coverHolderF, tcWrapF;
    private LinearLayout tcF;
    private boolean eqCompact;

    /** Ekolayzır açıkken albüm resmi sağa, yazılar sola: üst üste binmesin. */
    private void setEqCompact(boolean on) {
        if (coverHolderF == null || tcWrapF == null || on == eqCompact) return;
        eqCompact = on;
        int gx = on ? Gravity.START : Gravity.CENTER;
        pTitle.setGravity(gx); pArtist.setGravity(gx); pInfo.setGravity(gx);
        if (on) {
            ((android.view.ViewGroup) coverBox.getParent()).removeView(coverBox);
            FrameLayout.LayoutParams cl = new FrameLayout.LayoutParams(Theme.dp(104), Theme.dp(104), Gravity.END | Gravity.CENTER_VERTICAL);
            cl.rightMargin = Theme.dp(8);
            tcWrapF.addView(coverBox, cl);
            tcWrapF.setMinimumHeight(Theme.dp(112));
            tcF.setPadding(Theme.dp(40), 0, Theme.dp(124), 0);
            coverHolderF.setVisibility(View.GONE);
        } else {
            ((android.view.ViewGroup) coverBox.getParent()).removeView(coverBox);
            coverHolderF.addView(coverBox, new FrameLayout.LayoutParams(Theme.dp(200), Theme.dp(200), Gravity.CENTER));
            tcWrapF.setMinimumHeight(0);
            tcF.setPadding(Theme.dp(40), 0, Theme.dp(40), 0);
            coverHolderF.setVisibility(View.VISIBLE);
            coverHolderF.requestLayout();
        }
    }
    private String loadedPath = "";
    private String curTitle = "", curArtist = "", curAlbum = "";

    private final Runnable ticker = new Runnable() {
        @Override public void run() {
            try { tick(); } catch (Throwable ignored) { }
            h.postDelayed(this, 300);
        }
    };

    public PlayerUi(Activity a, Host host) {
        this.act = a;
        this.host = host;
        this.pl = Player.get(a);

        // ---------- kompakt şerit ----------
        compact = new Swipe(a);
        compact.setOrientation(LinearLayout.VERTICAL);
        compact.setBackground(Theme.roundedTop(Theme.SURFACE, 0));
        compact.setVisibility(View.GONE);
        LinearLayout row = new LinearLayout(a);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(Theme.dp(10), Theme.dp(6), Theme.dp(6), Theme.dp(6));
        cCover = new ImageView(a);
        cCover.setScaleType(ImageView.ScaleType.CENTER_CROP);
        cCover.setBackground(Theme.rounded(Theme.SURFACE3, 10));
        cCover.setClipToOutline(true);
        cBox = new FrameLayout(a);
        cBox.addView(cCover, new FrameLayout.LayoutParams(-1, -1));
        cBox.setClipToOutline(true);
        cBox.setBackground(Theme.rounded(Theme.SURFACE3, 10));
        cBox.setOnClickListener(v -> showPopup());
        row.addView(cBox, new LinearLayout.LayoutParams(Theme.dp(42), Theme.dp(42)));
        LinearLayout col = new LinearLayout(a);
        col.setOrientation(LinearLayout.VERTICAL);
        cTitle = new MarqueeText(a);
        cTitle.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 14);
        cTitle.setTextColor(Theme.TEXT);
        cTitle.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        cSub = new MarqueeText(a);
        cSub.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 12);
        cSub.setTextColor(Theme.TEXT2);
        col.addView(cTitle);
        LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(-2, -2);
        sp.topMargin = Theme.dp(3);
        col.addView(cSub, sp);
        LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(0, -2, 1f);
        cp.leftMargin = Theme.dp(10);
        row.addView(col, cp);
        attachTitleDrag(col);
        row.addView(btn(IconView.PREV, 40, 20, () -> pl.prev()), new LinearLayout.LayoutParams(Theme.dp(40), Theme.dp(40)));
        FrameLayout playHolder = new FrameLayout(a);
        playHolder.setBackground(Theme.rippleCircle(RED));
        cPlay = new IconView(a, IconView.PLAY, Color.WHITE);
        playHolder.addView(cPlay, new FrameLayout.LayoutParams(Theme.dp(20), Theme.dp(20), Gravity.CENTER));
        playHolder.setOnClickListener(v -> pl.toggle());
        LinearLayout.LayoutParams php = new LinearLayout.LayoutParams(Theme.dp(42), Theme.dp(42));
        php.leftMargin = Theme.dp(4);
        php.rightMargin = Theme.dp(4);
        row.addView(playHolder, php);
        row.addView(btn(IconView.NEXT, 40, 20, () -> pl.next(false)), new LinearLayout.LayoutParams(Theme.dp(40), Theme.dp(40)));
        row.addView(btn(IconView.CLOSE, 36, 18, () -> pl.stop()), new LinearLayout.LayoutParams(Theme.dp(36), Theme.dp(40)));
        compact.addView(row, new LinearLayout.LayoutParams(-1, -2));
        // şeritte doğrudan ilerletme: -10 sn · süre · çubuk · süre · +10 sn
        LinearLayout srow = new LinearLayout(a);
        srow.setGravity(Gravity.CENTER_VERTICAL);
        srow.setPadding(Theme.dp(8), 0, Theme.dp(8), Theme.dp(4));
        srow.addView(smallSkip(IconView.REWIND, -10000), new LinearLayout.LayoutParams(Theme.dp(32), Theme.dp(32)));
        cPos = Theme.text(a, "0:00", 11, Theme.TEXT2, false);
        cPos.setGravity(Gravity.CENTER);
        srow.addView(cPos, new LinearLayout.LayoutParams(Theme.dp(36), -2));
        cSeek = new SeekBar(a);
        cSeek.setMax(1000);
        cSeek.setThumbTintList(ColorStateList.valueOf(RED));
        styleSeek(cSeek);
        cSeek.setPadding(Theme.dp(10), 0, Theme.dp(10), 0);
        cSeek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar sb, int p, boolean fromUser) {
                if (fromUser && pl.dur() > 0) cPos.setText(Utils.dur((long) pl.dur() * p / 1000));
            }
            @Override public void onStartTrackingTouch(SeekBar sb) { cDragging = true; }
            @Override public void onStopTrackingTouch(SeekBar sb) {
                cDragging = false;
                if (pl.dur() > 0) pl.seekTo((int) ((long) pl.dur() * sb.getProgress() / 1000));
            }
        });
        srow.addView(cSeek, new LinearLayout.LayoutParams(0, Theme.dp(30), 1f));
        cDur = Theme.text(a, "0:00", 11, Theme.TEXT2, false);
        cDur.setGravity(Gravity.CENTER);
        srow.addView(cDur, new LinearLayout.LayoutParams(Theme.dp(36), -2));
        srow.addView(smallSkip(IconView.FORWARD, 10000), new LinearLayout.LayoutParams(Theme.dp(32), Theme.dp(32)));
        FrameLayout favHolder = new FrameLayout(a);
        favHolder.setBackground(Theme.rippleCircle(0));
        favIcon = new IconView(a, IconView.HEART, Theme.TEXT2);
        favHolder.addView(favIcon, new FrameLayout.LayoutParams(Theme.dp(22), Theme.dp(22), Gravity.CENTER));
        favHolder.setOnClickListener(v -> { File cf = pl.current(); if (cf != null) { PlaylistView.toggleFavQuiet(act, cf); updateFav(); popHeart(); } });
        LongPress.on(favHolder, 400, () -> { File cf = pl.current(); if (cf != null) PlaylistView.pickAndAdd(act, java.util.Collections.singletonList(cf)); });
        cShufHolder = new FrameLayout(a);
        cShufHolder.addView(new IconView(a, IconView.SHUFFLE, Theme.TEXT2), new FrameLayout.LayoutParams(Theme.dp(20), Theme.dp(20), Gravity.CENTER));
        cShufHolder.setContentDescription("Karışık çal");
        cShufHolder.setOnClickListener(v -> pl.toggleShuffle());
        cRepHolder = new FrameLayout(a);
        cRepHolder.addView(new IconView(a, IconView.REPEAT, Theme.TEXT2), new FrameLayout.LayoutParams(Theme.dp(20), Theme.dp(20), Gravity.CENTER));
        cRepBadge = Theme.text(a, "1", 8, RED, true);
        cRepBadge.setVisibility(View.GONE);
        cRepHolder.addView(cRepBadge, new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER));
        cRepHolder.setContentDescription("Tekrar");
        cRepHolder.setOnClickListener(v -> pl.cycleRepeat());
        srow.addView(favHolder, new LinearLayout.LayoutParams(Theme.dp(36), Theme.dp(32)));
        compact.addView(srow, new LinearLayout.LayoutParams(-1, -2));
        // karıştır ve tekrarla: üst sırada, başlık ile geri düğmesi arasında
        int at = row.indexOfChild(col) + 1;
        row.addView(cShufHolder, at, new LinearLayout.LayoutParams(Theme.dp(34), Theme.dp(40)));
        row.addView(cRepHolder, at + 1, new LinearLayout.LayoutParams(Theme.dp(34), Theme.dp(40)));
        // mini oynatıcıda yer açmak için gizli; karıştır/tekrarla tam ekran oynatıcıdan ve ⋮ menüsünden
        cShufHolder.setVisibility(View.GONE);
        cRepHolder.setVisibility(View.GONE);
        Swipe sc = (Swipe) compact;
        sc.excl = new View[]{srow};
        sc.exclV = new View[]{col};   // başlığı aşağı sürükleme dosyayı taşır; yatay kaydırma yine çalışır
        sc.cbDown = dy -> {
            compact.animate().translationY(0).setDuration(120).start();
            if (dy > Theme.dp(40)) { mode = 0; Utils.toast(act, "Tam ekran oynatıcı"); showPopup(); }
        };
        sc.cb = dx -> {
            compact.animate().translationX(0).setDuration(120).start();
            // açılır (yan) oynatıcı kaldırıldı: yatay kaydırma bir şey yapmaz
        };

        // ---------- pop-up ----------
        popup = new FrameLayout(a);
        popup.setVisibility(View.GONE);
        View scrim = new View(a);
        scrim.setBackgroundColor(0x99000000);
        scrim.setOnClickListener(v -> hidePopup());
        scrimView = scrim;
        popup.addView(scrim, new FrameLayout.LayoutParams(-1, -1));

        Swipe swCard = new Swipe(a);
        card = swCard;
        card.setOrientation(LinearLayout.VERTICAL);
        GradientBg bg = new GradientBg();
        card.setBackground(bg.make());
        card.setPadding(Theme.dp(16), Theme.dp(6), Theme.dp(16), Theme.dp(18));
        card.setClickable(true);

        LinearLayout top = new LinearLayout(a);   // tam ekran: üst düğmeler / büyük kapak / başlık
        top.setOrientation(LinearLayout.VERTICAL);
        pCover = new ImageView(a);
        pCover.setScaleType(ImageView.ScaleType.CENTER_CROP);
        pCover.setBackground(Theme.rounded(Theme.SURFACE3, 16));
        pCover.setClipToOutline(true);
        coverBox = new FrameLayout(a);
        coverBox.setBackground(Theme.rounded(Theme.SURFACE3, 24));
        coverBox.setClipToOutline(true);
        coverBox.addView(pCover, new FrameLayout.LayoutParams(-1, -1));
        tplView = new TemplateView(a, false);
        tplView.setVisibility(View.GONE);
        coverBox.addView(tplView, new FrameLayout.LayoutParams(-1, -1));
        bassViz = new BassViz(a);
        bassViz.setVisibility(View.GONE);
        coverBox.addView(bassViz, new FrameLayout.LayoutParams(-1, -1));
        bgBtn = new FrameLayout(a);
        bgBtn.setBackground(Theme.rounded(0xFFFF1133, 5));   // minik kıpkırmızı dikdörtgen
        bgBtn.addView(new IconView(a, IconView.IMAGE, 0xFFFFFFFF), new FrameLayout.LayoutParams(Theme.dp(11), Theme.dp(11), Gravity.CENTER));
        bgBtn.setContentDescription("Arka plan fotoğrafı");
        bgBtn.setVisibility(View.GONE);
        bgBtn.setOnClickListener(v -> {
            Intent in = new Intent(Intent.ACTION_GET_CONTENT);
            in.setType("image/*");
            act.startActivityForResult(Intent.createChooser(in, "Arka plan fotoğrafı"), 7710);
        });
        bgBtn.setOnLongClickListener(v -> { new File(act.getFilesDir(), "viz_bg.jpg").delete(); loadVizBg(); Utils.toast(act, "Arka plan sıfırlandı"); return true; });
        FrameLayout.LayoutParams bgp = new FrameLayout.LayoutParams(Theme.dp(38), Theme.dp(16), Gravity.BOTTOM | Gravity.END);
        bgp.setMargins(0, 0, 0, Theme.dp(18));
        coverBox.addView(bgBtn, bgp);
        setVizOn("1".equals(Prefs.get("bviz", "0")));
        loadVizBg();
        coverBox.setOnClickListener(v -> { setVizOn(!vizOn); Prefs.put("bviz", vizOn ? "1" : "0"); });
        bassViz.setStyle(Integer.parseInt(Prefs.get("bvstyle", "0")));
        coverBox.setOnLongClickListener(v -> {
            if (!vizOn) return false;
            String nm = bassViz.cycleStyle();
            Prefs.put("bvstyle", String.valueOf(bassViz.style()));
            Utils.toast(act, "Stil: " + nm);
            return true;
        });
        LongPress.on(coverBox, 380, this::coverMenu, null, this::findCover);
        final FrameLayout coverHolder = new FrameLayout(a);
        coverHolder.addView(coverBox, new FrameLayout.LayoutParams(Theme.dp(200), Theme.dp(200), Gravity.CENTER));
        coverHolder.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or2, ob) -> {
            int side2 = Math.max(Theme.dp(72), Math.min(r - l, b - t));
            FrameLayout.LayoutParams cl = (FrameLayout.LayoutParams) coverBox.getLayoutParams();
            if (cl.width != side2 || cl.height != side2) { cl.width = side2; cl.height = side2; coverBox.post(coverBox::requestLayout); }
        });
        coverHolder.setMinimumHeight(Theme.dp(72));
        coverHolder.setClipChildren(true);
        BassPulse.attach(coverBox, 0.06f);
        LinearLayout tc = new LinearLayout(a);
        tc.setOrientation(LinearLayout.VERTICAL);
        pTitle = Theme.text(a, "", 22, Theme.TEXT, true);
        pTitle.setGravity(Gravity.CENTER);
        pTitle.setMaxLines(2);
        pTitle.setEllipsize(TextUtils.TruncateAt.END);
        pArtist = Theme.text(a, "", 16, Theme.ACCENT2, false);
        pArtist.setGravity(Gravity.CENTER);
        pArtist.setSingleLine(true);
        pArtist.setEllipsize(TextUtils.TruncateAt.MARQUEE);
        pArtist.setMarqueeRepeatLimit(-1);
        pArtist.setHorizontallyScrolling(true);
        pArtist.setSelected(true);
        pInfo = Theme.text(a, "", 11, Theme.TEXT3, false);
        pInfo.setGravity(Gravity.CENTER);
        pInfo.setSingleLine(true);
        pInfo.setEllipsize(TextUtils.TruncateAt.END);
        pTitle.setOnClickListener(v -> { File cf = pl.current(); if (cf != null) host.reveal(cf, true); });
        btnRow = new LinearLayout(a);
        btnRow.setGravity(Gravity.CENTER_VERTICAL);
        top.addView(btnRow, new LinearLayout.LayoutParams(-1, Theme.dp(44)));
        LinearLayout.LayoutParams chp = new LinearLayout.LayoutParams(-1, 0, 1f);
        chp.topMargin = Theme.dp(6);
        top.addView(coverHolder, chp);
        tc.setGravity(Gravity.CENTER_HORIZONTAL);
        tc.addView(pTitle);
        tc.addView(pArtist, mt(4));
        tc.addView(pInfo, mt(4));
        LinearLayout.LayoutParams tcp = new LinearLayout.LayoutParams(-1, -2);
        tcp.topMargin = Theme.dp(14);
        FrameLayout tcWrap = new FrameLayout(a);
        tc.setPadding(Theme.dp(40), 0, Theme.dp(40), 0);
        tcWrap.addView(tc, new FrameLayout.LayoutParams(-1, -2));
        tcWrap.addView(btn(IconView.INFO, 40, 22, this::showFileInfo), new FrameLayout.LayoutParams(Theme.dp(40), Theme.dp(40), Gravity.START | Gravity.TOP));
        top.addView(tcWrap, tcp);
        coverHolderF = coverHolder; tcWrapF = tcWrap; tcF = tc;
        FrameLayout popFavHolder = new FrameLayout(a);
        popFavHolder.setBackground(Theme.rippleCircle(0));
        popFav = new IconView(a, IconView.HEART, Theme.TEXT2);
        popFavHolder.addView(popFav, new FrameLayout.LayoutParams(Theme.dp(24), Theme.dp(24), Gravity.CENTER));
        popFavHolder.setOnClickListener(v -> { File cf = pl.current(); if (cf != null) { boolean nf = PlaylistView.toggleFavQuiet(act, cf); updateFav(); popHeartOn(popFav, nf); } });
        LongPress.on(popFavHolder, 400, () -> { File cf = pl.current(); if (cf != null) PlaylistView.pickAndAdd(act, java.util.Collections.singletonList(cf)); });
        btnRow.addView(btn(IconView.UP, 44, 24, this::hidePopup), new LinearLayout.LayoutParams(Theme.dp(44), Theme.dp(44)));
        btnRow.addView(new View(a), new LinearLayout.LayoutParams(0, 1, 1f));
        btnRow.addView(btn(IconView.MORE, 44, 24, () -> PlayOptions.show(act)), new LinearLayout.LayoutParams(Theme.dp(44), Theme.dp(44)));
        card.addView(top, new LinearLayout.LayoutParams(-1, 0, 1f));

        // arama çubuğu
        LinearLayout seekRow = new LinearLayout(a);
        seekRow.setGravity(Gravity.CENTER_VERTICAL);
        pPos = Theme.text(a, "0:00", 12, Theme.TEXT2, false);
        pDur = Theme.text(a, "0:00", 12, Theme.TEXT2, false);
        seek = new SeekBar(a);
        seek.setMax(1000);
        seek.setThumbTintList(ColorStateList.valueOf(RED));
        styleSeek(seek);
        seek.setPadding(Theme.dp(14), 0, Theme.dp(14), 0);
        seek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar s, int p, boolean fromUser) {
                if (fromUser && pl.dur() > 0) pPos.setText(Utils.dur((long) pl.dur() * p / 1000));
            }
            @Override public void onStartTrackingTouch(SeekBar s) { dragging = true; }
            @Override public void onStopTrackingTouch(SeekBar s) {
                dragging = false;
                if (pl.dur() > 0) pl.seekTo((int) ((long) pl.dur() * s.getProgress() / 1000));
            }
        });
        seekRow.addView(pPos, new LinearLayout.LayoutParams(Theme.dp(42), -2));
        seekRow.addView(seek, new LinearLayout.LayoutParams(0, Theme.dp(36), 1f));
        pDur.setGravity(Gravity.END);
        seekRow.addView(pDur, new LinearLayout.LayoutParams(Theme.dp(42), -2));
        LinearLayout.LayoutParams srp = new LinearLayout.LayoutParams(-1, -2);
        srp.topMargin = Theme.dp(12);
        card.addView(seekRow, srp);

        // kontrol düğmeleri
        LinearLayout ctl = new LinearLayout(a);
        ctl.setGravity(Gravity.CENTER);
        ctl.addView(btn(IconView.PREV, 52, 26, () -> pl.prev()), new LinearLayout.LayoutParams(Theme.dp(52), Theme.dp(52)));
        ctl.addView(skip(IconView.SKIP_BACK, -10000), lpm(Theme.dp(52), Theme.dp(52), 4));
        FrameLayout big = new FrameLayout(a);
        big.setBackground(Theme.rippleCircle(RED));
        pPlay = new IconView(a, IconView.PLAY, Color.WHITE);
        big.addView(pPlay, new FrameLayout.LayoutParams(Theme.dp(30), Theme.dp(30), Gravity.CENTER));
        big.setOnClickListener(v -> pl.toggle());
        bigCol = new LinearLayout(a);
        bigCol.setOrientation(LinearLayout.VERTICAL);
        bigCol.setGravity(Gravity.CENTER_HORIZONTAL);
        bigCol.addView(big, new LinearLayout.LayoutParams(Theme.dp(68), Theme.dp(68)));
        ctl.addView(bigCol, lpm(Theme.dp(68), -2, 8));
        ctl.addView(skip(IconView.SKIP_FWD, 10000), lpm(Theme.dp(52), Theme.dp(52), 4));
        ctl.addView(btn(IconView.NEXT, 52, 26, () -> pl.next(false)), new LinearLayout.LayoutParams(Theme.dp(52), Theme.dp(52)));
        LinearLayout.LayoutParams ctp = new LinearLayout.LayoutParams(-1, -2);
        ctp.topMargin = Theme.dp(8);
        card.addView(ctl, ctp);

        // ikincil satır
        LinearLayout sec = new LinearLayout(a);
        sec.setGravity(Gravity.CENTER_VERTICAL);
        shuffleChip = iconChip(IconView.SHUFFLE, "Karışık çal", () -> pl.toggleShuffle());
        repeatChip = iconChip(IconView.REPEAT, "Tekrar", () -> pl.cycleRepeat());
        repeatBadge = Theme.text(a, "1", 8, RED, true);
        repeatBadge.setVisibility(View.GONE);
        FrameLayout.LayoutParams rbp = new FrameLayout.LayoutParams(-2, -2, Gravity.TOP | Gravity.CENTER_HORIZONTAL);
        rbp.topMargin = Theme.dp(14);
        repeatChip.addView(repeatBadge, rbp);
        FrameLayout eqChip = iconChip(IconView.EQ, "Ekolayzır", "Ekolayzır", () -> toggleEq());
        eqChipView = eqChip;
        FrameLayout tags = iconChip(IconView.TAG_EDIT, "Etiketi düzenle", "Etiket", () -> { File f = pl.current(); if (f != null) { returnToPlayer = true; hidePopup(); host.editTags(f); } });
        FrameLayout where = iconChip(IconView.MP3_CUT, "MP3 kes ve paylaş", "Kes", () -> {
            File f = pl.current();
            if (f == null) return;
            if (!AudioCut.supports(f)) { Utils.toast(act, "Bu biçim kesilemez (MP3 / WAV / M4A)"); return; }
            returnToPlayer = true;
            hidePopup();
            act.startActivity(new android.content.Intent(act, CutActivity.class).putExtra("path", f.getAbsolutePath()));
        });
        where.setOnLongClickListener(v -> { cutMenu(); return true; });
        pQueue = Theme.text(a, "", 12, Theme.TEXT3, false);
        pQueue.setGravity(Gravity.END);
        sec.setGravity(Gravity.CENTER);
        listsChip = iconChip(IconView.LIST, "Listeler", "Listeler", () -> { hidePopup(); host.openLibrary(3); });   // ayrı sayfa: şarkılar, albümler, listeler sekmeleriyle
        listsChip.setVisibility(View.GONE);
        for (View v : new View[]{eqChip, tags, where})
            sec.addView(v, new LinearLayout.LayoutParams(0, Theme.dp(56), 1f));
        LinearLayout.LayoutParams sp2 = new LinearLayout.LayoutParams(-1, -2);
        sp2.topMargin = Theme.dp(14);
        View wrap = sec;
        card.addView(wrap, sp2);
        eqPanel = new EqPanel(a);
        eqScroll = new android.widget.ScrollView(a);
        eqScroll.setVerticalScrollBarEnabled(false);
        eqScroll.setOutlineProvider(android.view.ViewOutlineProvider.BOUNDS);
        eqScroll.setClipToOutline(true);
        eqScroll.addView(eqPanel);
        eqScroll.setVisibility(View.GONE);
        LinearLayout.LayoutParams epl = new LinearLayout.LayoutParams(-1, (int) (a.getResources().getDisplayMetrics().heightPixels * 0.40f));
        epl.topMargin = Theme.dp(12);
        card.addView(eqScroll, epl);
        LinearLayout.LayoutParams stl = new LinearLayout.LayoutParams(Theme.dp(52), Theme.dp(36));
        stl.topMargin = Theme.dp(2);
        // oynat düğmesinin altı: karıştır · favori · tekrar
        LinearLayout under = new LinearLayout(a);
        under.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams ul = new LinearLayout.LayoutParams(Theme.dp(56), Theme.dp(36));
        under.addView(shuffleChip, ul);
        LinearLayout.LayoutParams ul2 = new LinearLayout.LayoutParams(Theme.dp(56), Theme.dp(36));
        ul2.leftMargin = Theme.dp(22); ul2.rightMargin = Theme.dp(22);
        under.addView(popFavHolder, ul2);
        under.addView(repeatChip, new LinearLayout.LayoutParams(Theme.dp(56), Theme.dp(36)));
        LinearLayout.LayoutParams ulp = new LinearLayout.LayoutParams(-2, -2);
        ulp.topMargin = Theme.dp(4);
        ulp.gravity = Gravity.CENTER_HORIZONTAL;
        card.addView(under, card.indexOfChild(ctl) + 1, ulp);   // oynat düğmesinin altında, tam genişlikte
        // kalp, oynat düğmesinin tam altında dursun (yan düğmelerin genişliği farklı olsa bile)
        final View heartV = popFavHolder, playV = big;
        card.getViewTreeObserver().addOnGlobalLayoutListener(() -> {
            if (heartV.getWidth() == 0 || playV.getWidth() == 0) return;
            int[] l1 = new int[2], l2 = new int[2];
            playV.getLocationInWindow(l1); heartV.getLocationInWindow(l2);
            float want = (l1[0] + playV.getWidth() / 2f) - (l2[0] - heartV.getTranslationX() + heartV.getWidth() / 2f);
            if (Math.abs(want - heartV.getTranslationX()) > 0.5f) heartV.setTranslationX(want);
        });
        card.addView(pQueue, new LinearLayout.LayoutParams(-1, -2));
        lib = new PopupLibrary(act, pl);
        lib.setVisibility(View.GONE);
        card.addView(lib, new LinearLayout.LayoutParams(-1, Theme.dp(300)));

        swCard.excl = new View[]{seekRow, wrap, eqScroll, lib};
        h.post(this::applyPlayerTheme);
        h.post(this::applyTemplate);
        swCard.cbUp = dy -> {
            if (dy < -Theme.dp(60)) collapseToStrip();
            else card.animate().translationY(0).setDuration(150).start();
        };
        swCard.cb = dx -> {
            card.animate().translationX(0).setDuration(150).start();
        };
        FrameLayout.LayoutParams cardLp = new FrameLayout.LayoutParams(-1, -1, Gravity.TOP);   // tam ekran
        popup.addView(card, cardLp);
        buildSide(a);

        pl.addListener(this);
        refresh();
        h.post(ticker);
    }

    // ------------------------------------------------------------ dik çalar

    private interface SwipeCb { void done(float dx); }

    /** Yatay sürüklemeyi yakalayan kart. */
    private static final class Swipe extends LinearLayout {
        View[] excl = new View[0];
        View[] exclV = new View[0];
        private boolean blockedV;
        SwipeCb cb, cbUp, cbDown;
        Runnable touch;
        private float x0, y0;
        private boolean drag, dragV, blocked;
        private final int slop;

        Swipe(android.content.Context c) {
            super(c);
            slop = android.view.ViewConfiguration.get(c).getScaledTouchSlop();
        }

        private boolean inExcl(MotionEvent e) { return inExcl(e, excl); }

        private boolean inExcl(MotionEvent e, View[] arr) {
            int[] loc = new int[2];
            for (View v : arr) {
                if (v == null || v.getVisibility() != View.VISIBLE) continue;
                v.getLocationOnScreen(loc);
                if (e.getRawX() >= loc[0] && e.getRawX() <= loc[0] + v.getWidth()
                        && e.getRawY() >= loc[1] && e.getRawY() <= loc[1] + v.getHeight()) return true;
            }
            return false;
        }

        @Override
        public boolean dispatchTouchEvent(MotionEvent e) {
            if (touch != null) touch.run();
            return super.dispatchTouchEvent(e);
        }

        @Override
        public boolean onInterceptTouchEvent(MotionEvent e) {
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    x0 = e.getRawX(); y0 = e.getRawY(); drag = false; dragV = false; blocked = inExcl(e); blockedV = inExcl(e, exclV);
                    break;
                case MotionEvent.ACTION_MOVE:
                    if (!blocked && !drag && !dragV) {
                        float dx = e.getRawX() - x0, dy = e.getRawY() - y0;
                        if (Math.abs(dx) > slop * 2 && Math.abs(dx) > Math.abs(dy) * 1.4f) {
                            drag = true;
                            return true;
                        }
                        if (!blockedV && cbUp != null && dy < -slop * 2 && -dy > Math.abs(dx) * 1.4f) {
                            dragV = true;
                            return true;
                        }
                        if (!blockedV && cbDown != null && dy > slop * 2 && dy > Math.abs(dx) * 1.4f) {
                            dragV = true;
                            return true;
                        }
                    }
                    break;
            }
            return false;
        }

        @Override
        public boolean onTouchEvent(MotionEvent e) {
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    x0 = e.getRawX(); y0 = e.getRawY();
                    return true;
                case MotionEvent.ACTION_MOVE:
                    if (!drag && !blocked && Math.abs(e.getRawX() - x0) > slop * 2
                            && Math.abs(e.getRawX() - x0) > Math.abs(e.getRawY() - y0) * 1.4f) drag = true;
                    if (!drag && !dragV && !blocked && cbUp != null && e.getRawY() - y0 < -slop * 2
                            && y0 - e.getRawY() > Math.abs(e.getRawX() - x0) * 1.4f) dragV = true;
                    if (!drag && !dragV && !blocked && cbDown != null && e.getRawY() - y0 > slop * 2
                            && e.getRawY() - y0 > Math.abs(e.getRawX() - x0) * 1.4f) dragV = true;
                    if (drag) setTranslationX(e.getRawX() - x0);
                    if (dragV) {
                        float dyy = e.getRawY() - y0;
                        setTranslationY(dyy > 0 ? (cbDown != null ? Math.min(dyy, Theme.dp(90)) : 0) : (cbUp != null ? dyy : 0));
                    }
                    return true;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    if (drag) {
                        drag = false;
                        if (cb != null) cb.done(e.getRawX() - x0);
                    }
                    if (dragV) {
                        dragV = false;
                        float dyy = e.getRawY() - y0;
                        if (dyy > 0 && cbDown != null) cbDown.done(dyy);
                        else if (cbUp != null) cbUp.done(dyy);
                    }
                    return true;
            }
            return super.onTouchEvent(e);
        }
    }

    private void buildSide(Activity a) {
        Swipe sw = new Swipe(a);
        side = sw;
        side.setOrientation(LinearLayout.VERTICAL);
        side.setGravity(Gravity.CENTER_HORIZONTAL);
        side.setPadding(Theme.dp(4), Theme.dp(6), Theme.dp(4), Theme.dp(6));
        side.setClickable(true);
        side.setVisibility(View.GONE);
        android.graphics.drawable.GradientDrawable bgd = new android.graphics.drawable.GradientDrawable(
                android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM, new int[]{Theme.SURFACE2, Theme.SURFACE});
        bgd.setCornerRadius(Theme.dp(26));
        bgd.setStroke(Theme.dp(1), Theme.SURFACE3);
        side.setBackground(bgd);
        side.setElevation(Theme.dp(10));

        side.addView(btn(IconView.UP, 30, 18, () -> dock(0)), new LinearLayout.LayoutParams(Theme.dp(30), Theme.dp(30)));
        sCover = new ImageView(a);
        sCover.setScaleType(ImageView.ScaleType.CENTER_CROP);
        sCover.setBackground(Theme.rounded(Theme.SURFACE3, 14));
        sCover.setClipToOutline(true);
        LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(Theme.dp(42), Theme.dp(42));
        cp.topMargin = Theme.dp(2);
        side.addView(sCover, cp);
        BassPulse.attach(sCover, 0.08f);
        sTitle = Theme.text(a, "", 10, Theme.TEXT, true);
        sTitle.setGravity(Gravity.CENTER);
        sTitle.setMaxLines(3);
        sTitle.setEllipsize(TextUtils.TruncateAt.END);

        sArtist = Theme.text(a, "", 9, Theme.ACCENT2, false);
        sArtist.setGravity(Gravity.CENTER);
        sArtist.setMaxLines(2);
        sArtist.setEllipsize(TextUtils.TruncateAt.END);

        sPos = Theme.text(a, "0:00", 10, Theme.TEXT2, false);
        side.addView(sPos, mt(6));
        sSeek = new VSeek(a);
        sSeek.setListener(new VSeek.Listener() {
            @Override public void onChange(int p, boolean u) { if (u && pl.dur() > 0) sPos.setText(Utils.dur((long) pl.dur() * p / 1000)); }
            @Override public void onStart() { sDragging = true; sDragStamp = System.currentTimeMillis(); }
            @Override public void onStop(int p) { sDragging = false; if (pl.dur() > 0) pl.seekTo((int) ((long) pl.dur() * p / 1000)); }
        });
        side.addView(sSeek, new LinearLayout.LayoutParams(Theme.dp(34), 0, 1f));
        sDur = Theme.text(a, "0:00", 10, Theme.TEXT2, false);
        side.addView(sDur, new LinearLayout.LayoutParams(-2, -2));

        side.addView(btn(IconView.PREV, 32, 18, () -> pl.prev()), new LinearLayout.LayoutParams(Theme.dp(32), Theme.dp(32)));
        side.addView(skip(IconView.SKIP_BACK, -10000), new LinearLayout.LayoutParams(Theme.dp(36), Theme.dp(36)));
        FrameLayout big = new FrameLayout(a);
        big.setBackground(Theme.rippleCircle(RED));
        sPlay = new IconView(a, IconView.PLAY, Color.WHITE);
        big.addView(sPlay, new FrameLayout.LayoutParams(Theme.dp(26), Theme.dp(26), Gravity.CENTER));
        big.setOnClickListener(v -> pl.toggle());
        LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(Theme.dp(46), Theme.dp(46));
        bp.topMargin = Theme.dp(2); bp.bottomMargin = Theme.dp(2);
        side.addView(big, bp);
        side.addView(skip(IconView.SKIP_FWD, 10000), new LinearLayout.LayoutParams(Theme.dp(36), Theme.dp(36)));
        side.addView(btn(IconView.NEXT, 32, 18, () -> pl.next(false)), new LinearLayout.LayoutParams(Theme.dp(32), Theme.dp(32)));
        FrameLayout stop = new FrameLayout(a);
        stop.setBackground(Theme.rippleCircle(0));
        stop.addView(new IconView(a, IconView.STOP, Theme.TEXT), new FrameLayout.LayoutParams(Theme.dp(20), Theme.dp(20), Gravity.CENTER));
        stop.setOnClickListener(v -> { hidePopup(); pl.stop(); });
        side.addView(stop, new LinearLayout.LayoutParams(Theme.dp(32), Theme.dp(32)));

        sw.excl = new View[]{sSeek};
        sw.cb = dx -> {
            // karşı kenara iterse o tarafa geç; aksi halde yerine dön
            if ((mode == 1 && dx > Theme.dp(70)) || (mode == 2 && dx < -Theme.dp(70))) { Utils.toast(act, "Tam ekran oynatıcı"); dock(0); }
            else side.animate().translationX(0).setDuration(150).start();
        };
        sw.cbUp = dy -> {
            side.animate().translationY(0).setDuration(150).start();
            if (dy < -Theme.dp(60)) { hidePopup(); Utils.toast(act, "Mini oynatıcı"); }
        };
        sw.touch = this::scheduleAutoHide;
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(Theme.dp(62),
                (int) (a.getResources().getDisplayMetrics().heightPixels * 0.62f), Gravity.START | Gravity.CENTER_VERTICAL);
        lp.leftMargin = Theme.dp(4);
        lp.rightMargin = Theme.dp(4);
        // otomatik gizlenince kenarda kalan küçük tutamak
        sideHandle = new FrameLayout(a);
        sideHandle.setBackground(Theme.rounded((RED & 0x00FFFFFF) | 0xCC000000, 12));
        sideHandle.addView(new IconView(a, IconView.CHEVRON, Color.WHITE), new FrameLayout.LayoutParams(Theme.dp(14), Theme.dp(14), Gravity.CENTER));
        sideHandle.setVisibility(View.GONE);
        sideHandle.setOnClickListener(v -> expandSide());
        FrameLayout.LayoutParams hlp = new FrameLayout.LayoutParams(Theme.dp(18), Theme.dp(64), Gravity.START | Gravity.CENTER_VERTICAL);
        popup.addView(sideHandle, hlp);
        popup.addView(side, lp);
    }

    // ------------------------------------------------------------ albüm videosu

    private static int blend(int a, int b, float t) {
        int r = (int) (Color.red(a) * t + Color.red(b) * (1 - t));
        int g = (int) (Color.green(a) * t + Color.green(b) * (1 - t));
        int bl = (int) (Color.blue(a) * t + Color.blue(b) * (1 - t));
        return Color.rgb(r, g, bl);
    }

    /** Pop-up çalar teması: biçim ve renk. */
    private void applyPlayerTheme() {
        int t = 0;
        try { t = Integer.parseInt(Prefs.get("ptheme", "0")); } catch (Exception ignore) {}
        android.graphics.drawable.GradientDrawable d = new android.graphics.drawable.GradientDrawable(
                android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM, new int[]{Theme.SURFACE2, Theme.SURFACE});
        float r = Theme.dp(26);
        boolean floating = t != 0;
        switch (t) {
            case 1:
                d.setCornerRadius(Theme.dp(30));
                d.setStroke(Theme.dp(1), Theme.SURFACE3);
                break;
            case 2:
                d.setColors(new int[]{Theme.SURFACE, Theme.SURFACE});
                d.setCornerRadius(Theme.dp(30));
                d.setStroke(Theme.dp(2), RED);
                break;
            case 3:
                d.setOrientation(android.graphics.drawable.GradientDrawable.Orientation.TL_BR);
                d.setColors(new int[]{blend(RED, Theme.SURFACE, 0.35f), blend(0xFFEC4899, Theme.SURFACE, 0.25f), Theme.SURFACE});
                d.setCornerRadius(Theme.dp(30));
                break;
            case 4:
                d.setColors(new int[]{(Theme.SURFACE & 0x00FFFFFF) | 0xE0000000, (Theme.SURFACE & 0x00FFFFFF) | 0xD0000000});
                d.setCornerRadius(Theme.dp(30));
                d.setStroke(Theme.dp(1), Theme.SURFACE3);
                break;
            default:
                if (dockSide >= 0) d.setCornerRadii(new float[]{r, r, r, r, r, r, r, r});   // yan panel yanında: dört köşe yuvarlak, aralıklı
                else d.setCornerRadii(new float[]{0, 0, 0, 0, 0, 0, 0, 0});   // tam ekran: köşe yok
        }
        d.setCornerRadii(new float[]{0, 0, 0, 0, 0, 0, 0, 0});   // her temada tam ekran: köşe ve çerçeve yok
        d.setStroke(0, 0);
        card.setBackground(d);
        FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) card.getLayoutParams();
        int m = floating ? Theme.dp(10) : 0;
        int gap = dockSide >= 0 ? Theme.dp(46) + Theme.dp(10) : 0;
        int ml = m + (dockSide == 1 ? gap : 0) + (dockSide >= 0 && !floating ? Theme.dp(10) : 0);
        int mr = m + (dockSide == 0 ? gap : 0) + (dockSide >= 0 && !floating ? Theme.dp(10) : 0);
        lp.setMargins(0, 0, 0, 0);   // tam ekran: kenarlarda boşluk yok
        card.setLayoutParams(lp);
        card.setElevation(0);
    }

    /** EQ düğmesi: panel çaların içinde açılır / kapanır. */
    private void toggleEq() {
        if (eqChipView != null) setChipOn(eqChipView, eqScroll.getVisibility() != View.VISIBLE);
        setEqCompact(eqScroll.getVisibility() != View.VISIBLE);
        if (eqScroll.getVisibility() == View.VISIBLE) {
            eqScroll.animate().alpha(0f).setDuration(120).withEndAction(() -> eqScroll.setVisibility(View.GONE)).start();
        } else {
            eqPanel.rebuild();
            eqScroll.setAlpha(0f);
            eqScroll.setVisibility(View.VISIBLE);
            eqScroll.animate().alpha(1f).setDuration(160).start();
        }
    }

    /** Seçili Avee şablonunu albüm kutusuna uygular (boşsa albüm resmi görünür). */
    public void applyTemplate() { tplView.setVisibility(View.GONE); tplView.setTemplate(""); }
    private String lastFlash = "";

    /** Albüm resmine dokununca açılan tam ekran "Şimdi çalıyor" penceresi. */
    /** Kendi ses penceremiz: sistem sesi paneli yeni Android’lerde uygulamadan açılmıyor. */
    private void volumeSheet(final android.media.AudioManager am) {
        if (am == null) return;
        final int max = Math.max(1, am.getStreamMaxVolume(android.media.AudioManager.STREAM_MUSIC));
        final TextView val = Theme.text(act, "", 14, Theme.TEXT2, false);
        final android.widget.SeekBar sb = new android.widget.SeekBar(act);
        sb.setMax(max);
        sb.setProgress(am.getStreamVolume(android.media.AudioManager.STREAM_MUSIC));
        sb.setProgressTintList(android.content.res.ColorStateList.valueOf(RED));
        sb.setThumbTintList(android.content.res.ColorStateList.valueOf(RED));
        val.setText("%" + Math.round(sb.getProgress() * 100f / max));
        sb.setOnSeekBarChangeListener(new android.widget.SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(android.widget.SeekBar s, int p, boolean user) {
                if (!user) return;
                try { am.setStreamVolume(android.media.AudioManager.STREAM_MUSIC, p, 0); } catch (Exception ignored) { }
                val.setText("%" + Math.round(p * 100f / max));
            }
            @Override public void onStartTrackingTouch(android.widget.SeekBar s) { }
            @Override public void onStopTrackingTouch(android.widget.SeekBar s) { }
        });
        LinearLayout box = new LinearLayout(act);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(Theme.dp(4), Theme.dp(8), Theme.dp(4), Theme.dp(8));
        box.addView(val);
        box.addView(sb, new LinearLayout.LayoutParams(-1, Theme.dp(44)));
        new Sheet(act).title("Ses").add(box).show();
    }

    public void showNowPlaying() {
        if (!pl.hasTrack()) { Utils.toast(act, "Çalan şarkı yok"); return; }
        final android.app.Dialog d = new android.app.Dialog(act, android.R.style.Theme_Black_NoTitleBar_Fullscreen);
        final Handler h = new Handler(Looper.getMainLooper());
        LinearLayout root = new LinearLayout(act);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Theme.BG);
        root.setPadding(Theme.dp(18), Theme.dp(34), Theme.dp(18), Theme.dp(18));

        LinearLayout top = new LinearLayout(act);
        FrameLayout closeBtn = new FrameLayout(act);
        closeBtn.setBackground(Theme.rippleCircle(0));
        closeBtn.addView(new IconView(act, IconView.CHEVRON, Theme.TEXT), new FrameLayout.LayoutParams(Theme.dp(22), Theme.dp(22), Gravity.CENTER));
        closeBtn.setRotation(90f);
        closeBtn.setOnClickListener(v -> d.dismiss());
        top.addView(closeBtn, new LinearLayout.LayoutParams(Theme.dp(44), Theme.dp(44)));
        android.widget.HorizontalScrollView ths = new android.widget.HorizontalScrollView(act);
        ths.setHorizontalScrollBarEnabled(false);
        ths.setOverScrollMode(View.OVER_SCROLL_NEVER);
        LinearLayout tabRow = new LinearLayout(act);
        tabRow.setGravity(Gravity.CENTER_VERTICAL);
        String[] tabNames = {"Şarkılar", "Albümler", "Sanatçılar", "Listeler"};
        for (int ti = 0; ti < tabNames.length; ti++) {
            final int tk = ti;
            TextView tt = Theme.text(act, tabNames[ti], 13, Theme.TEXT2, true);
            tt.setSingleLine(true);
            tt.setPadding(Theme.dp(14), Theme.dp(8), Theme.dp(14), Theme.dp(8));
            tt.setBackground(Theme.ripple(Theme.rounded(Theme.SURFACE3, 16), 16));
            tt.setOnClickListener(v -> { d.dismiss(); host.openLibrary(tk == 3 ? 4 : tk); });   // “Listeler” = şu an çalan liste (kuyruk), düzenlenebilir
            LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(-2, -2);
            tl.rightMargin = Theme.dp(8);
            tabRow.addView(tt, tl);
        }
        ths.addView(tabRow);
        top.addView(ths, new LinearLayout.LayoutParams(0, -1, 1f));
        FrameLayout srch = new FrameLayout(act);
        srch.setBackground(Theme.rippleCircle(0));
        srch.addView(new IconView(act, IconView.SEARCH, Theme.TEXT), new FrameLayout.LayoutParams(Theme.dp(22), Theme.dp(22), Gravity.CENTER));
        srch.setOnClickListener(v -> { d.dismiss(); host.openLibrarySearch(); });
        top.addView(srch, new LinearLayout.LayoutParams(Theme.dp(44), Theme.dp(44)));
        top.setGravity(Gravity.CENTER_VERTICAL);
        root.addView(top, new LinearLayout.LayoutParams(-1, Theme.dp(44)));

        FrameLayout artBox = new FrameLayout(act);
        artBox.setBackground(Theme.rounded(Theme.SURFACE3, 12));
        artBox.setClipToOutline(true);
        final ImageView art = new ImageView(act);
        art.setScaleType(ImageView.ScaleType.CENTER_CROP);
        artBox.addView(art, new FrameLayout.LayoutParams(-1, -1));
        final TemplateView tv = new TemplateView(act, false);
        artBox.addView(tv, new FrameLayout.LayoutParams(-1, -1));
        tv.setTemplate(Templates.selected(act));
        tplView.setVisibility(View.GONE);
        artBox.setOnClickListener(v -> showPhoto());
        LongPress.on(artBox, 380, () -> { d.dismiss(); coverMenu(); }, dir -> cycleTemplate(dir, tv), this::findCover);
        LinearLayout.LayoutParams ap = new LinearLayout.LayoutParams(-1, 0, 1f);
        ap.topMargin = Theme.dp(8); ap.bottomMargin = Theme.dp(16); ap.gravity = Gravity.CENTER_HORIZONTAL;
        root.addView(artBox, ap);
        BassPulse.attach(artBox, 0.03f);
        artBox.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, orr, ob) -> {
            int side = Math.min(r - l, b - t);
            android.view.ViewGroup.LayoutParams lp = v.getLayoutParams();
            if (lp.width != side && side > 0 && (r - l) > side) { lp.width = side; v.post(() -> v.setLayoutParams(lp)); }
        });

        final TextView title = Theme.text(act, "", 22, Theme.TEXT, true);
        title.setGravity(Gravity.CENTER); title.setSingleLine(true); title.setEllipsize(android.text.TextUtils.TruncateAt.MARQUEE); title.setSelected(true);
        final TextView artist = Theme.text(act, "", 16, Theme.TEXT2, false);
        artist.setGravity(Gravity.CENTER); artist.setSingleLine(true); artist.setEllipsize(android.text.TextUtils.TruncateAt.MARQUEE); artist.setSelected(true);
        final TextView album = Theme.text(act, "", 14, Theme.TEXT3, false);
        album.setGravity(Gravity.CENTER); album.setSingleLine(true); album.setEllipsize(android.text.TextUtils.TruncateAt.MARQUEE); album.setSelected(true);
        root.addView(title, new LinearLayout.LayoutParams(-1, -2));
        root.addView(artist, new LinearLayout.LayoutParams(-1, -2));
        root.addView(album, new LinearLayout.LayoutParams(-1, -2));

        // eylem sırası
        LinearLayout acts = new LinearLayout(act);
        acts.setGravity(Gravity.CENTER);
        final IconView heart = new IconView(act, IconView.HEART, Theme.TEXT2);
        final IconView shuf = new IconView(act, IconView.SHUFFLE, Theme.TEXT2);
        final IconView rep = new IconView(act, IconView.REPEAT, Theme.TEXT2);
        acts.addView(actCell(heart, () -> { File cf = pl.current(); if (cf != null) { boolean nf = PlaylistView.toggleFavQuiet(act, cf); updateFav(); heart.set(nf ? IconView.HEART_FILL : IconView.HEART).tint(nf ? 0xFFFF1133 : Theme.TEXT2); popHeartOn(heart, nf); } }), new LinearLayout.LayoutParams(0, Theme.dp(48), 1f));
        View infoCell = actCell(new IconView(act, IconView.INFO, Theme.TEXT2), () -> showFileInfo());
        infoCell.setOnLongClickListener(v -> {
            File cf = pl.current();
            if (cf == null) return true;
            if (!Utils.isTaggable(cf)) { Utils.toast(act, "Etiket düzenleme yalnızca MP3, FLAC ve AIFF için"); return true; }
            v.performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS);
            d.dismiss();
            host.editTags(cf);
            return true;
        });
        acts.addView(infoCell, new LinearLayout.LayoutParams(0, Theme.dp(48), 1f));
        acts.addView(actCell(new IconView(act, IconView.LIST, Theme.TEXT2), () -> { d.dismiss(); host.openLibrary(); }), new LinearLayout.LayoutParams(0, Theme.dp(48), 1f));
        acts.addView(actCell(new IconView(act, IconView.DOTS_H, Theme.TEXT2), () -> PlayOptions.show(act)), new LinearLayout.LayoutParams(0, Theme.dp(48), 1f));
        acts.addView(actCell(new IconView(act, IconView.YT_SEARCH, Theme.TEXT2), this::searchYoutube), new LinearLayout.LayoutParams(0, Theme.dp(48), 1f));
        acts.addView(actCell(shuf, () -> pl.toggleShuffle()), new LinearLayout.LayoutParams(0, Theme.dp(48), 1f));
        acts.addView(actCell(rep, () -> pl.cycleRepeat()), new LinearLayout.LayoutParams(0, Theme.dp(48), 1f));
        LinearLayout.LayoutParams acp = new LinearLayout.LayoutParams(-1, -2);
        acp.topMargin = Theme.dp(10);
        root.addView(acts, acp);

        // ilerleme
        LinearLayout seekRow = new LinearLayout(act);
        seekRow.setGravity(Gravity.CENTER_VERTICAL);
        final TextView tp = Theme.text(act, "0:00", 12, Theme.TEXT2, false);
        final TextView td = Theme.text(act, "0:00", 12, Theme.TEXT2, false);
        td.setGravity(Gravity.END);
        final boolean[] drag = {false};
        final SeekBar sb = new SeekBar(act);
        sb.setMax(1000);
        sb.setThumbTintList(ColorStateList.valueOf(RED));
        styleSeek(sb);
        sb.setPadding(Theme.dp(14), 0, Theme.dp(14), 0);
        sb.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar s2, int p, boolean u) { if (u && pl.dur() > 0) tp.setText(Utils.dur((long) pl.dur() * p / 1000)); }
            @Override public void onStartTrackingTouch(SeekBar s2) { drag[0] = true; }
            @Override public void onStopTrackingTouch(SeekBar s2) { drag[0] = false; if (pl.dur() > 0) pl.seekTo((int) ((long) pl.dur() * s2.getProgress() / 1000)); }
        });
        seekRow.addView(tp, new LinearLayout.LayoutParams(Theme.dp(42), -2));
        seekRow.addView(sb, new LinearLayout.LayoutParams(0, Theme.dp(36), 1f));
        seekRow.addView(td, new LinearLayout.LayoutParams(Theme.dp(42), -2));
        LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(-1, -2);
        sp.topMargin = Theme.dp(8);
        root.addView(seekRow, sp);

        // kontroller
        LinearLayout ctl = new LinearLayout(act);
        ctl.setGravity(Gravity.CENTER_VERTICAL);
        final android.media.AudioManager am = (android.media.AudioManager) act.getSystemService(android.content.Context.AUDIO_SERVICE);
        ctl.addView(btn(IconView.VOLUME, 48, 24, () -> volumeSheet(am)), new LinearLayout.LayoutParams(0, Theme.dp(56), 1f));
        ctl.addView(btn(IconView.PREV, 56, 30, () -> pl.prev()), new LinearLayout.LayoutParams(0, Theme.dp(56), 1f));
        FrameLayout big = new FrameLayout(act);
        big.setBackground(Theme.rippleCircle(RED));
        final IconView bp = new IconView(act, IconView.PLAY, Color.WHITE);
        big.addView(bp, new FrameLayout.LayoutParams(Theme.dp(34), Theme.dp(34), Gravity.CENTER));
        big.setOnClickListener(v -> pl.toggle());
        ctl.addView(big, new LinearLayout.LayoutParams(Theme.dp(72), Theme.dp(72)));
        ctl.addView(btn(IconView.NEXT, 56, 30, () -> pl.next(false)), new LinearLayout.LayoutParams(0, Theme.dp(56), 1f));
        ctl.addView(btn(IconView.STOP, 48, 22, () -> { d.dismiss(); pl.stop(); }), new LinearLayout.LayoutParams(0, Theme.dp(56), 1f));
        LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(-1, -2);
        cp.topMargin = Theme.dp(6);
        root.addView(ctl, cp);

        final Runnable fill = () -> {
            File cf = pl.current();
            title.setText(curTitle != null && !curTitle.isEmpty() ? curTitle : (cf != null ? cf.getName().replaceAll("\\.[^.]+$", "") : ""));
            artist.setText(curArtist == null ? "" : curArtist);
            artist.setVisibility(curArtist == null || curArtist.isEmpty() ? View.GONE : View.VISIBLE);
            album.setText(curAlbum == null ? "" : curAlbum);
            album.setVisibility(curAlbum == null || curAlbum.isEmpty() ? View.GONE : View.VISIBLE);
            if (curCover != null) art.setImageBitmap(curCover); else art.setImageDrawable(new IconDrawable(IconView.NOTE, Theme.TEXT3));
            if (cf != null && curCover != null) {
                final File hf = cf;
                Thumbs.get().loadCoverHi(hf, 1200, bm -> { if (bm != null && hf.equals(pl.current())) art.setImageBitmap(bm); });
            }
            boolean fv = cf != null && Playlists.isFav(cf.getAbsolutePath());
            heart.set(fv ? IconView.HEART_FILL : IconView.HEART).tint(fv ? 0xFFFF1133 : Theme.TEXT2);
            shuf.tint(pl.shuffle() ? RED : Theme.TEXT2);
            rep.tint(pl.repeat() != 0 ? RED : Theme.TEXT2);
            bp.set(pl.isPlaying() ? IconView.PAUSE : IconView.PLAY);
        };
        final Player.Listener ls = () -> h.post(fill);
        pl.addListener(ls);
        final Runnable tick = new Runnable() {
            @Override public void run() {
                if (!d.isShowing()) return;
                int du = pl.dur();
                if (!drag[0]) {
                    sb.setProgress(du > 0 ? (int) ((long) pl.pos() * 1000 / du) : 0);
                    tp.setText(Utils.dur(pl.pos()));
                }
                td.setText(Utils.dur(du));
                h.postDelayed(this, 250);
            }
        };
        fill.run();
        tick.run();
        // kapak "canlıymış" gibi: çalarken çok yavaş yaklaşıp uzaklaşır, süzülür ve hafifçe sallanır
        final android.animation.ValueAnimator drift = android.animation.ValueAnimator.ofFloat(0f, 1f);
        drift.setDuration(32000);
        drift.setRepeatCount(android.animation.ValueAnimator.INFINITE);
        drift.setInterpolator(new android.view.animation.LinearInterpolator());
        final float[] ph = {0f};
        final long[] last = {0};
        drift.addUpdateListener(an -> {
            long now = System.nanoTime();
            float dt = last[0] == 0 ? 0f : Math.min(0.1f, (now - last[0]) / 1e9f);
            last[0] = now;
            if (art.getWidth() == 0 || !Prefs.flag("cover_drift", true) || Anim.style() == 0) {
                art.setScaleX(1f); art.setScaleY(1f); art.setTranslationX(0f); art.setTranslationY(0f); art.setRotation(0f);
                return;
            }
            if (pl.isPlaying()) ph[0] += dt / 32f;          // yalnızca çalarken ilerler, durunca olduğu yerde kalır
            double t = ph[0] * 2 * Math.PI;
            float s = 1.12f + 0.02f * (float) Math.sin(t * 2);
            float amp = art.getWidth() * 0.03f;
            art.setScaleX(s); art.setScaleY(s);
            art.setTranslationX(amp * (float) Math.sin(t));
            art.setTranslationY(amp * 0.8f * (float) Math.cos(t * 1.0 + 0.9));
            art.setRotation(0.8f * (float) Math.sin(t + 2.0));
        });
        drift.start();
        d.setOnDismissListener(di -> { drift.cancel(); pl.removeListener(ls); h.removeCallbacksAndMessages(null); applyTemplate(); });
        d.setContentView(root);
        d.show();
    }

    /** Sağa/sola kaydırınca bir sonraki / önceki şablona geçer (başta "Kapalı" var). */
    private void cycleTemplate(int dir, TemplateView tv) {
        java.util.List<String> all = new java.util.ArrayList<>();
        all.add("");
        all.addAll(Templates.list(act));
        if (all.size() < 2) { Utils.toast(act, "Henüz şablon yok"); return; }
        int i = all.indexOf(Templates.selected(act));
        if (i < 0) i = 0;
        i = (i + dir + all.size()) % all.size();
        String n = all.get(i);
        Templates.select(n);
        tv.setTemplate(n);
        tv.flashName(n);
    }

    // ---------------------------------------------------------- başlığı sürükleyip klasöre bırak

    private TextView ghost;
    private boolean ghostOver;
    private File ghostTarget;   // üzerinde durulan alt klasör (yoksa null)
    private File dropTarget;    // son hesaplanan bırakma klasörü
    private final int[] contentLoc = new int[2];

    private boolean overList(float rawY) {
        if (compact.getParent() == null || !compact.isShown()) return true;
        int[] l = new int[2];
        compact.getLocationOnScreen(l);
        int sh = act.getResources().getDisplayMetrics().heightPixels;
        if (l[1] > sh / 2) return rawY < l[1] - Theme.dp(8);   // mini çalar altta: liste onun üstünde
        return rawY > l[1] + compact.getHeight() + Theme.dp(8);
    }

    /** Başlık/sanatçı alanı: uzun bas = klasörde göster; aşağı sürükleyip listeye bırak = dosyayı o klasöre taşı. */
    private void attachTitleDrag(final View col) {
        final int slop = android.view.ViewConfiguration.get(act).getScaledTouchSlop();
        final float[] d = new float[2];
        final boolean[] st = new boolean[2];   // 0: sürükleniyor, 1: uzun basış çalıştı
        final Runnable lp = () -> {
            st[1] = true;
            col.performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS);
            File cf = pl.current();
            if (cf != null) host.reveal(cf, true);
        };
        col.setOnTouchListener((v, e) -> {
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    d[0] = e.getRawX(); d[1] = e.getRawY(); st[0] = false; st[1] = false;
                    h.postDelayed(lp, 450);
                    return true;
                case MotionEvent.ACTION_MOVE: {
                    float dx = e.getRawX() - d[0], dy = e.getRawY() - d[1];
                    if (!st[0] && !st[1]) {
                        if (dy > slop * 2 && dy > Math.abs(dx) * 1.2f && pl.current() != null) {
                            st[0] = true;
                            h.removeCallbacks(lp);
                            v.getParent().requestDisallowInterceptTouchEvent(true);
                            startGhost();
                        } else if (Math.abs(dx) > slop * 2 || Math.abs(dy) > slop * 2) {
                            h.removeCallbacks(lp);
                        }
                    }
                    if (st[0]) moveGhost(e.getRawX(), e.getRawY());
                    return true;
                }
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    h.removeCallbacks(lp);
                    if (st[0]) { st[0] = false; endGhost(e.getActionMasked() == MotionEvent.ACTION_UP, e.getRawY()); }
                    return true;
                default: return true;
            }
        });
    }

    private void startGhost() {
        File cf = pl.current();
        if (cf == null) return;
        android.view.ViewGroup content = act.findViewById(android.R.id.content);
        if (ghost != null && ghost.getParent() != null) ((android.view.ViewGroup) ghost.getParent()).removeView(ghost);
        ghost = Theme.text(act, "♪  " + cf.getName(), 13, Color.WHITE, true);
        ghost.setSingleLine(true);
        ghost.setEllipsize(android.text.TextUtils.TruncateAt.MIDDLE);
        ghost.setMaxWidth(Theme.dp(300));
        ghost.setPadding(Theme.dp(14), Theme.dp(9), Theme.dp(14), Theme.dp(9));
        ghost.setBackground(Theme.rounded(Theme.ACCENT, 20));
        ghost.setElevation(Theme.dp(16));
        ghostOver = false;
        content.addView(ghost, new FrameLayout.LayoutParams(-2, -2));
        content.getLocationOnScreen(contentLoc);
        ghost.setAlpha(0.95f);
        ghost.setScaleX(1.04f); ghost.setScaleY(1.04f);
        ghost.setVisibility(View.INVISIBLE);   // ilk konumlandırmadan sonra görünür
    }

    private void moveGhost(float rx, float ry) {
        if (ghost == null) return;
        if (ghost.getWidth() == 0) ghost.measure(View.MeasureSpec.UNSPECIFIED, View.MeasureSpec.UNSPECIFIED);
        int gw = ghost.getWidth() > 0 ? ghost.getWidth() : ghost.getMeasuredWidth();
        int gh = ghost.getHeight() > 0 ? ghost.getHeight() : ghost.getMeasuredHeight();
        ghost.setX(Math.max(Theme.dp(6), rx - contentLoc[0] - gw / 2f));
        ghost.setY(ry - contentLoc[1] - gh - Theme.dp(26));
        ghost.setVisibility(View.VISIBLE);
        boolean over = overList(ry);
        File sub = over ? host.dirAt(rx, ry) : null;
        if (over != ghostOver || (sub == null ? ghostTarget != null : !sub.equals(ghostTarget))) {
            boolean wasOver = ghostOver;
            ghostOver = over;
            ghostTarget = sub;
            File dir = sub != null ? sub : host.currentDir();
            File cf = pl.current();
            if (over && dir != null && cf != null) {
                ghost.setText("⬇  “" + dir.getName() + "” klasörüne taşı");
                ghost.setBackground(Theme.rounded(sub != null ? 0xFF0EA5E9 : 0xFF16A34A, 20));
            } else {
                ghost.setText("♪  " + (cf == null ? "" : cf.getName()));
                ghost.setBackground(Theme.rounded(Theme.ACCENT, 20));
            }
            if (over != wasOver) ghost.animate().scaleX(over ? 1.12f : 1.04f).scaleY(over ? 1.12f : 1.04f).setDuration(120).start();
        }
    }

    private void endGhost(boolean up, float ry) {
        final TextView g = ghost;
        ghost = null;
        if (g == null) return;
        final File cf = pl.current();
        final File dir = ghostTarget != null ? ghostTarget : host.currentDir();
        ghostTarget = null;
        final boolean drop = up && cf != null && overList(ry);
        final Runnable remove = () -> { if (g.getParent() != null) ((android.view.ViewGroup) g.getParent()).removeView(g); };
        if (drop && dir == null) {
            Utils.toast(act, "Önce bir klasör aç (aramadayken taşınmaz)");
            g.animate().alpha(0f).translationYBy(-Theme.dp(30)).setDuration(180).withEndAction(remove).start();
        } else if (drop) {
            // aşağı çekilip listeye “emilme” animasyonu
            g.animate().translationYBy(Theme.dp(90)).scaleX(0.25f).scaleY(0.25f).alpha(0f)
                    .setDuration(280).setInterpolator(new android.view.animation.AccelerateInterpolator(1.2f))
                    .withEndAction(() -> { remove.run(); dropFile(cf, dir); }).start();
        } else {
            g.animate().translationYBy(-Theme.dp(40)).alpha(0f).setDuration(180).withEndAction(remove).start();
        }
    }

    private void dropFile(final File cf, final File dir) {
        if (cf == null || dir == null || !cf.isFile()) return;
        if (dir.equals(cf.getParentFile())) { Utils.toast(act, "Dosya zaten bu klasörde"); return; }
        final File[] res = new File[1];
        FileOps.run(act, "Dosya taşınıyor", prog -> {
            prog.total(1);
            res[0] = FileOps.move(cf, dir, prog);
            Thumbs.get().invalidate(cf);
            prog.add(1);
        }, () -> {
            if (res[0] != null) {
                java.util.List<File> q = pl.queue();
                for (int i = 0; i < q.size(); i++) if (q.get(i).equals(cf)) q.set(i, res[0]);
                Utils.toast(act, "Taşındı: " + res[0].getName() + " → " + dir.getName());
                host.filesChanged();
                host.reveal(res[0], false);
            }
        });
    }

    private View actCell(IconView ic, Runnable r) {
        FrameLayout f = new FrameLayout(act);
        f.setBackground(Theme.rippleCircle(0));
        f.addView(ic, new FrameLayout.LayoutParams(Theme.dp(24), Theme.dp(24), Gravity.CENTER));
        f.setOnClickListener(v -> r.run());
        return f;
    }

    /** Tek dokunuş: albüm fotoğrafı büyük; büyük ekranda dokununca görselleştirici değişir. */
    public void showPhoto() {
        final String tn = Templates.selected(act);
        if (!tn.isEmpty()) return;   // şablon açıkken siyah tam ekran gösterme
        if (curCover == null) { Utils.toast(act, "Bu şarkıda albüm resmi yok"); return; }
        android.app.Dialog d = new android.app.Dialog(act, android.R.style.Theme_Black_NoTitleBar_Fullscreen);
        FrameLayout root = new FrameLayout(act);
        root.setBackgroundColor(Color.BLACK);
        ImageView iv = new ImageView(act);
        iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
        if (curCover != null) iv.setImageBitmap(curCover);
        root.addView(iv, new FrameLayout.LayoutParams(-1, -1));
        final TemplateView big = new TemplateView(act, true);
        root.addView(big, new FrameLayout.LayoutParams(-1, -1));
        big.setTemplate(tn);
        tplView.setVisibility(View.GONE);
        FrameLayout x = new FrameLayout(act);
        x.setBackground(Theme.rounded(0x99000000, 22));
        x.addView(new IconView(act, IconView.CLOSE, Color.WHITE), new FrameLayout.LayoutParams(Theme.dp(20), Theme.dp(20), Gravity.CENTER));
        x.setOnClickListener(v -> d.dismiss());
        FrameLayout.LayoutParams xp = new FrameLayout.LayoutParams(Theme.dp(44), Theme.dp(44), Gravity.TOP | Gravity.END);
        xp.topMargin = Theme.dp(36); xp.rightMargin = Theme.dp(14);
        root.addView(x, xp);
        root.setOnClickListener(v -> d.dismiss());
        LongPress.on(root, 100000, () -> { }, dir -> cycleTemplate(dir, big));
        d.setOnDismissListener(di -> applyTemplate());
        d.setContentView(root);
        d.show();
    }

    /** Albüm resmine uzun basınca çalan şarkıyı YouTube'da arar (YouTube uygulaması ya da tarayıcı açılır). */
    public void searchYoutube() {
        if (!pl.hasTrack()) return;
        String q = (curArtist + " " + curTitle).trim();
        if (q.isEmpty() && pl.current() != null) q = pl.current().getName().replaceAll("\\.[^.]+$", "");
        try {
            android.content.Intent i = new android.content.Intent(android.content.Intent.ACTION_VIEW,
                    android.net.Uri.parse("https://www.youtube.com/results?search_query=" + android.net.Uri.encode(q)));
            i.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK);
            act.startActivity(i);
            Utils.toast(act, "YouTube’da aranıyor");
        } catch (Exception e) { Utils.toast(act, "YouTube açılamadı"); }
    }

    /** Çalan dosya hakkında bilgi: ad, etiketler, biçim, boyut, süre, bit hızı, tarih, konum. */
    public void showFileInfo() {
        File f = pl.current();
        if (f == null) { Utils.toast(act, "Çalan dosya yok"); return; }
        StringBuilder sb = new StringBuilder();
        sb.append("Dosya: ").append(f.getName());
        if (curTitle != null && !curTitle.isEmpty()) sb.append("\nŞarkı: ").append(curTitle);
        if (curArtist != null && !curArtist.isEmpty()) sb.append("\nSanatçı: ").append(curArtist);
        if (curAlbum != null && !curAlbum.isEmpty()) sb.append("\nAlbüm: ").append(curAlbum);
        sb.append("\nBiçim: ").append(Utils.ext(f.getName()).toUpperCase());
        sb.append("\nBoyut: ").append(Utils.size(f.length()));
        int dur = pl.dur();
        if (dur > 0) {
            int sec = dur / 1000;
            sb.append("\nSüre: ").append(sec / 60).append(":").append(sec % 60 < 10 ? "0" : "").append(sec % 60);
            long kbps = f.length() * 8L / Math.max(1, dur);
            sb.append("\nBit hızı: ≈ ").append(kbps).append(" kbps");
        }
        int bpm = bpm();
        if (bpm > 0) sb.append("\nBPM: ").append(bpm);
        sb.append("\nDeğiştirilme: ").append(new java.text.SimpleDateFormat("d MMM yyyy HH:mm", new java.util.Locale("tr")).format(new java.util.Date(f.lastModified())));
        sb.append("\nKonum: ").append(f.getParent() == null ? "" : f.getParent());
        new Sheet(act).title("Dosya bilgisi").message(sb.toString()).show();
    }

    /** Seek çubuğu: varsayılan ince iz, vurgu renginde dolgu. */
    private static void styleSeek(SeekBar bar) {
        bar.setProgressTintList(ColorStateList.valueOf(RED));
        bar.setProgressBackgroundTintList(ColorStateList.valueOf(Theme.SURFACE3));
    }

    public Bitmap cover() { return curCover; }
    public String title() { return curTitle == null ? "" : curTitle; }
    public String artist() { return curArtist == null ? "" : curArtist; }
    public String album() { return curAlbum == null ? "" : curAlbum; }
    public int bpm() { return curBpm; }

    public void chooseTheme() {
        Sheet.choose(act, "Tam ekran çalar teması",
                java.util.Arrays.asList("Klasik", "Yüzen kart", "Neon çerçeve", "Gün batımı", "Cam"), i -> {
                    Prefs.put("ptheme", String.valueOf(i));
                    applyPlayerTheme();
                });
    }

    /** Albüm resmine uzun basış: "Şarkı dünyası" ekranı. */
    /** Kapak yokken kapağı yukarı kaydırınca: internetten albüm resmi bul ve dosyaya göm. */
    public void findCover() {
        if (!pl.hasTrack() || curCover != null) return;
        File f = pl.current();
        if (f == null) return;
        if (!Utils.isTaggable(f)) { Utils.toast(act, "Albüm resmi yalnızca MP3 ve FLAC dosyalarına gömülür"); return; }
        CoverFinder.show(act, f, curArtist == null ? "" : curArtist, (curTitle == null || curTitle.equals(f.getName())) ? "" : curTitle, () -> { loadedPath = ""; refresh(); });
    }

    private FrameLayout listsChip;

    /** Listelere hızlı erişim: tüm şarkılar, çalma listeleri, albümler, sanatçılar, kuyruk. */
    private void cutMenu() {
        final File f = pl.current();
        if (f == null) return;
        Sheet s = new Sheet(act).title("Kes ve paylaş");
        if (AudioCut.supports(f)) {
            s.item(IconView.SCISSORS, "Ses kes (MP3 / WAV / M4A)", () -> { returnToPlayer = true; hidePopup(); act.startActivity(new android.content.Intent(act, CutActivity.class).putExtra("path", f.getAbsolutePath())); });
            s.item(IconView.SHARE, "Kırparak hızlı paylaş", () -> { returnToPlayer = true; hidePopup(); act.startActivity(new android.content.Intent(act, CutActivity.class).putExtra("path", f.getAbsolutePath())); });
        }
        s.item(IconView.SHARE, "Dosyayı olduğu gibi paylaş", () -> {
            try {
                android.content.Intent i = new android.content.Intent(android.content.Intent.ACTION_SEND);
                i.setType("audio/*");
                i.putExtra(android.content.Intent.EXTRA_STREAM, ShareProvider.uriFor(f));
                i.addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION);
                act.startActivity(android.content.Intent.createChooser(i, "Paylaş"));
            } catch (Exception e) { Utils.toast(act, "Paylaşılamadı"); }
        });
        s.item(IconView.FOLDER, "Klasörde göster", () -> { hidePopup(); host.locate(f); });
        s.show();
    }

    private PopupLibrary lib;

    private void listsMenu() {
        if (lib.getVisibility() == View.VISIBLE) {
            lib.setVisibility(View.GONE);
            setChipOn(listsChip, false);
            return;
        }
        lib.getLayoutParams().height = Math.max(Theme.dp(180), Math.min(Theme.dp(340), Math.round(popup.getHeight() * 0.36f)));
        lib.requestLayout();
        lib.setAlpha(0f);
        lib.setVisibility(View.VISIBLE);
        lib.animate().alpha(1f).setDuration(Anim.dur(160)).start();
        lib.open();
        setChipOn(listsChip, true);
    }

    private void coverMenu() {
        if (!pl.hasTrack()) return;
        host.openSongWorld();
    }

    /** Dinamik ada gibi: kart yukarı doğru büzülüp üstteki çalar şeridine dönüşür. */
    public void collapse() { if (popupShown) collapseToStrip(); }

    private void collapseToStrip() {
        if (!popupShown) return;
        popupShown = false;
        immersive(false);
        Utils.toast(act, "Mini oynatıcı");
        card.setPivotX(card.getWidth() / 2f);
        card.setPivotY(0f);
        card.animate().scaleX(0.55f).scaleY(0.08f).alpha(0f).translationY(-Theme.dp(24))
                .setDuration(170).setInterpolator(new android.view.animation.AccelerateDecelerateInterpolator())
                .withEndAction(() -> {
                    popup.setVisibility(View.GONE);
                    card.setScaleX(1f); card.setScaleY(1f); card.setAlpha(1f);
                    card.setTranslationX(0); card.setTranslationY(0);
                }).start();
        popup.animate().alpha(0f).setDuration(170).start();
        refresh();
        // şerit "ada" gibi açılır
        compact.setPivotX(compact.getWidth() / 2f);
        compact.setPivotY(0f);
        compact.setScaleX(0.6f);
        compact.setAlpha(0f);
        compact.animate().scaleX(1f).alpha(1f).setDuration(200).setStartDelay(60)
                .setInterpolator(new android.view.animation.OvershootInterpolator(1.1f)).start();
    }

    private void scheduleAutoHide() {
        h.removeCallbacks(autoHide);
        if (mode != 0 && popupShown && !sideCollapsed) h.postDelayed(autoHide, 4000);
    }

    /** Dik çalar bir süre dokunulmazsa kenara çekilir, geriye küçük bir tutamak kalır. */
    private void collapseSide() {
        if (mode == 0 || !popupShown || sideCollapsed) return;
        sideCollapsed = true;
        float off = (mode == 1 ? -1 : 1) * (side.getWidth() + Theme.dp(16));
        side.animate().translationX(off).setDuration(220).withEndAction(() -> {
            if (sideCollapsed) { side.setVisibility(View.GONE); sideHandle.setVisibility(View.VISIBLE); }
        }).start();
    }

    private void expandSide() {
        if (mode == 0) return;
        sideCollapsed = false;
        sideHandle.setVisibility(View.GONE);
        side.setVisibility(View.VISIBLE);
        side.animate().translationX(0).setDuration(200).start();
        scheduleAutoHide();
    }

    /** 0 üstte, 1 solda, 2 sağda dik çalar. */
    private void dock(int m) {
        int old = mode;
        mode = m;
        if (m != 0) Utils.toast(act, "Açılır oynatıcı");
        applyMode(old);
    }

    private void applyMode(int from) {
        h.removeCallbacks(autoHide);
        sideHandle.setVisibility(View.GONE);
        sideCollapsed = false;
        if (mode == 0) {
            side.setVisibility(View.GONE);
            scrimView.setVisibility(View.VISIBLE);
            card.setVisibility(View.VISIBLE);
            card.setTranslationX(0);
            if (from != 0) {
                card.setTranslationY(-Theme.dp(60));
                card.animate().translationY(0).setDuration(200).start();
            }
        } else {
            card.setVisibility(View.GONE);
            card.setTranslationX(0);
            scrimView.setVisibility(View.GONE);   // yan çalar açıkken arkadaki uygulama kullanılabilir
            FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) side.getLayoutParams();
            lp.gravity = (mode == 1 ? Gravity.START : Gravity.END) | Gravity.CENTER_VERTICAL;
            side.setLayoutParams(lp);
            side.setVisibility(View.VISIBLE);
            float startX = (mode == 1 ? -1 : 1) * Theme.dp(110);
            side.setTranslationX(startX);
            side.animate().translationX(0).setDuration(200).start();
            FrameLayout.LayoutParams hl = (FrameLayout.LayoutParams) sideHandle.getLayoutParams();
            hl.gravity = (mode == 1 ? Gravity.START : Gravity.END) | Gravity.CENTER_VERTICAL;
            sideHandle.setLayoutParams(hl);
            sideHandle.getChildAt(0).setRotation(mode == 1 ? 0f : 180f);
            scheduleAutoHide();
        }
        refresh();
    }

    private static final class GradientBg {
        android.graphics.drawable.Drawable make() {
            android.graphics.drawable.GradientDrawable d = new android.graphics.drawable.GradientDrawable(
                    android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM,
                    new int[]{0xFF000000 | Theme.SURFACE2, 0xFF000000 | Theme.SURFACE});   // asla şeffaf olmasın: arkadaki dosya adları görünmesin
            float r = Theme.dp(26);
            d.setCornerRadii(new float[]{0, 0, 0, 0, r, r, r, r});
            return d;
        }
    }

    /** Yatay kaydırılabilir sarmalayıcı. */
    private static final class HorizontalWrap extends android.widget.HorizontalScrollView {
        HorizontalWrap(android.content.Context c, View child) {
            super(c);
            setHorizontalScrollBarEnabled(false);
            addView(child);
        }
    }

    private LinearLayout.LayoutParams mt(int dp) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
        lp.topMargin = Theme.dp(dp);
        return lp;
    }

    private LinearLayout.LayoutParams lpm(int w, int hh, int leftDp) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(w, hh);
        lp.leftMargin = Theme.dp(leftDp);
        return lp;
    }

    private View btn(int icon, int sizeDp, int iconDp, Runnable r) {
        FrameLayout f = new FrameLayout(act);
        f.setBackground(Theme.rippleCircle(0));
        f.addView(new IconView(act, icon, Theme.TEXT), new FrameLayout.LayoutParams(Theme.dp(iconDp), Theme.dp(iconDp), Gravity.CENTER));
        f.setOnClickListener(v -> r.run());
        return f;
    }

    private View smallSkip(int icon, int deltaMs) {
        FrameLayout f = new FrameLayout(act);
        f.setBackground(Theme.rippleCircle(0));
        f.addView(new IconView(act, icon, Theme.TEXT2), new FrameLayout.LayoutParams(Theme.dp(24), Theme.dp(24), Gravity.CENTER));
        f.setOnClickListener(v -> pl.seekBy(deltaMs));
        LongPress.on(f, 380, () -> pl.seekBy(deltaMs * 3));
        return f;
    }

    /** ±10 sn sarma düğmesi (uzun basınca ±30 sn). */
    private View skip(int icon, int deltaMs) {
        FrameLayout f = new FrameLayout(act);
        f.setBackground(Theme.rippleCircle(0));
        f.addView(new IconView(act, icon, Theme.TEXT), new FrameLayout.LayoutParams(Theme.dp(32), Theme.dp(32), Gravity.CENTER));
        TextView t = Theme.text(act, "10", 8.5f, Theme.TEXT, true);
        t.setGravity(Gravity.CENTER);
        t.setPadding(0, Theme.dp(2), 0, 0);
        f.addView(t, new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER));
        f.setOnClickListener(v -> pl.seekBy(deltaMs));
        LongPress.on(f, 380, () -> { pl.seekBy(deltaMs * 3); Utils.toast(act, (deltaMs > 0 ? "+" : "-") + "30 sn"); });
        return f;
    }

    /** Yalnızca simge; uzun basınca işlevin adı görünür. */
    private FrameLayout iconChip(int icon, String label, String cap, Runnable r) {
        FrameLayout f = iconChip(icon, label, r);
        FrameLayout.LayoutParams ip = (FrameLayout.LayoutParams) f.getChildAt(0).getLayoutParams();
        ip.gravity = Gravity.TOP | Gravity.CENTER_HORIZONTAL;
        ip.topMargin = Theme.dp(6);
        TextView t = Theme.text(act, cap, 10, Theme.TEXT2, false);
        t.setSingleLine(true);
        t.setGravity(Gravity.CENTER);
        f.addView(t, new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM));
        ((FrameLayout.LayoutParams) t.getLayoutParams()).bottomMargin = Theme.dp(3);
        // durum düğmesi olmayanlarda (Etiket, Kes...) dokunuşta yazı kısaca kırmızıya dolup geri döner
        f.setOnClickListener(v -> { r.run(); if (t.getTag(0x7f0a0003) == null) TextFill.flash(t, Theme.TEXT2, RED); });
        return f;
    }

    private FrameLayout iconChip(int icon, String label, Runnable r) {
        FrameLayout f = new FrameLayout(act);
        f.setBackground(Theme.rippleCircle(0));
        f.addView(new IconView(act, icon, Theme.TEXT2), new FrameLayout.LayoutParams(Theme.dp(22), Theme.dp(22), Gravity.CENTER));
        f.setContentDescription(label);
        f.setOnClickListener(v -> r.run());
        LongPress.on(f, 350, () -> {
            android.widget.Toast t = android.widget.Toast.makeText(act, I18n.tr(String.valueOf(f.getContentDescription())), android.widget.Toast.LENGTH_SHORT);
            t.setGravity(Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL, 0, Theme.dp(120));
            t.show();
        });
        return f;
    }

    private void setChipOn(FrameLayout f, boolean on) {
        ((IconView) f.getChildAt(0)).tint(on ? RED : Theme.TEXT2);
        f.setBackground(Theme.rippleCircle(0));   // açıkken arka plan boyanmaz, yalnızca simge kırmızı olur
        if (f.getChildCount() > 1 && f.getChildAt(1) instanceof TextView) { f.getChildAt(1).setTag(0x7f0a0003, true); fillCaption((TextView) f.getChildAt(1), on); }
    }

    /** Yazı rengi soldan sağa dolarak değişir (favori kalbinin içinin dolması gibi); yazı yerinden oynamaz. */
    private void fillCaption(final TextView t, final boolean on) {
        Object prev = t.getTag(0x7f0a0001);
        t.setTag(0x7f0a0001, on);
        final int onC = RED, offC = Theme.TEXT2;
        if (prev == null || ((Boolean) prev) == on) {
            if (prev == null) t.setTextColor(on ? onC : offC);
            return;
        }
        android.animation.ValueAnimator old = (android.animation.ValueAnimator) t.getTag(0x7f0a0002);
        if (old != null) old.cancel();
        final android.animation.ValueAnimator an = android.animation.ValueAnimator.ofFloat(0f, 1f);
        an.setDuration(420);
        an.setInterpolator(new android.view.animation.DecelerateInterpolator());
        t.setTag(0x7f0a0002, an);
        final boolean[] cancelled = {false};
        an.addUpdateListener(v -> {
            float fr = (Float) v.getAnimatedValue();
            float w = t.getPaint().measureText(t.getText().toString());
            float x0 = Math.max(0f, (t.getWidth() - w) / 2f);
            int from = on ? offC : onC, to = on ? onC : offC;
            float e = Math.max(0.001f, Math.min(0.999f, fr));
            t.getPaint().setShader(new android.graphics.LinearGradient(x0, 0, x0 + Math.max(1f, w), 0,
                    new int[]{to, to, from, from}, new float[]{0f, e, Math.min(1f, e + 0.001f), 1f}, android.graphics.Shader.TileMode.CLAMP));
            t.invalidate();
        });
        an.addListener(new android.animation.AnimatorListenerAdapter() {
            @Override public void onAnimationCancel(android.animation.Animator x) { cancelled[0] = true; }
            @Override public void onAnimationEnd(android.animation.Animator x) {
                t.getPaint().setShader(null);
                t.setTextColor(on ? onC : offC);
                t.invalidate();
            }
        });
        an.start();
    }

    private TextView chip(String s) {
        TextView t = Theme.text(act, s, 12, Theme.TEXT2, true);
        t.setPadding(Theme.dp(13), Theme.dp(8), Theme.dp(13), Theme.dp(8));
        t.setBackground(Theme.rippleRound(Theme.SURFACE3, 16));
        return t;
    }

    // ------------------------------------------------------------ davranış

    public boolean isPopupShown() { return popupShown; }

    private boolean returnToPlayer;

    /** Etiket düzenleyici / kesme ekranından dönünce tam ekran oynatıcıyı geri açar. */
    public void resumeIfPending() {
        if (!returnToPlayer) return;
        returnToPlayer = false;
        h.postDelayed(() -> { if (!popupShown && pl.hasTrack()) { popup.bringToFront(); showPopup(); } }, 60);
    }

    /** Oynatıcı açıkken durum ve gezinme çubuklarını gizler: gerçek tam ekran. */
    private void immersive(boolean on) {
        try {
            if (on) act.getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY | View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION);
            else Theme.styleWindow(act);
        } catch (Throwable ignored) { }
    }

    public void showPopup() {
        if (listsChip != null) listsChip.setVisibility(View.GONE);
        if (!pl.hasTrack()) return;
        if (popupShown) { refresh(); return; }   // zaten açık: yeniden animasyon yapma
        popupShown = true;
        immersive(true);
        popup.setVisibility(View.VISIBLE);
        popup.bringToFront();   // yan çubuğun da üstüne çık: gerçek tam ekran
        if (onPopupToggle != null) onPopupToggle.run();
        card.setScaleX(1f); card.setScaleY(1f); card.setAlpha(1f);
        popup.setAlpha(Anim.style() == 0 ? 1f : 0f);
        if (Anim.style() != 0) popup.animate().alpha(1f).setDuration(Anim.dur(160)).start();
        if (mode == 0) {
            card.setVisibility(View.VISIBLE);
            side.setVisibility(View.GONE);
            scrimView.setVisibility(View.VISIBLE);
            card.setTranslationX(0);
            Anim.enter(card, Anim.TOP, Theme.dp(60));
        } else {
            applyMode(0);
        }
        refresh();
    }

    public void hidePopup() {
        if (!popupShown) return;
        if (lib != null && lib.getVisibility() == View.VISIBLE) { lib.setVisibility(View.GONE); setChipOn(listsChip, false); }
        popupShown = false;
        immersive(false);
        h.removeCallbacks(autoHide);
        if (onPopupToggle != null) onPopupToggle.run();
        sideHandle.setVisibility(View.GONE);
        if (mode == 0) card.animate().translationY(-Theme.dp(60)).setDuration(160).start();
        popup.animate().alpha(0f).setDuration(160).withEndAction(() -> popup.setVisibility(View.GONE)).start();
        refresh();
    }

    public void destroy() {
        h.removeCallbacksAndMessages(null);
        pl.removeListener(this);
    }

    @Override
    public void onPlayerChanged() {
        refresh();
        host.trackChanged();
    }

    private void refresh() {
        boolean has = pl.hasTrack();
        updateFav();
        if (lib != null) lib.onPlayerChanged();
        // pop-up açıkken şerit yerini korur (INVISIBLE) ki arkadaki liste aşağı/yukarı kaymasın
        compact.setVisibility(!has ? View.GONE : (!popupShown ? View.VISIBLE : (mode == 0 ? View.INVISIBLE : View.GONE)));
        if (onCompactVis != null) onCompactVis.run();
        if (!has) {
            if (popupShown) { popupShown = false; immersive(false); popup.setVisibility(View.GONE); }
            loadedPath = "";
            return;
        }
        File f = pl.current();
        String path = f.getAbsolutePath();
        boolean playing = pl.isPlaying();
        cPlay.set(playing ? IconView.PAUSE : IconView.PLAY);
        pPlay.set(playing ? IconView.PAUSE : IconView.PLAY);
        sPlay.set(playing ? IconView.PAUSE : IconView.PLAY);
        setChipOn(shuffleChip, pl.shuffle());
        setChipOn(cShufHolder, pl.shuffle());
        setChipOn(cRepHolder, pl.repeat() != 0);
        cRepBadge.setVisibility(pl.repeat() == 2 ? View.VISIBLE : View.GONE);
        setChipOn(repeatChip, pl.repeat() != 0);
        repeatBadge.setVisibility(pl.repeat() == 2 ? View.VISIBLE : View.GONE);
        repeatChip.setContentDescription(new String[]{"Tekrar: kapalı", "Tekrar: liste", "Tekrar: tek şarkı"}[pl.repeat()]);
        pQueue.setText((pl.index() + 1) + " / " + pl.queue().size() + (pl.error() != null ? "   ·   " + pl.error() : ""));
        pQueue.setGravity(Gravity.CENTER);
        pQueue.setPadding(0, Theme.dp(6), 0, 0);

        if (!path.equals(loadedPath)) {
            loadedPath = path;
            String base = f.getName();
            curTitle = base;
            curArtist = "";
            curAlbum = "";
            curCover = null;
            if (bassViz != null) bassViz.setCover(null);
            setTexts(base, "", Utils.ext(f.getName()).toUpperCase() + " · " + Utils.size(f.length()));
            cCover.setImageDrawable(new IconDrawable(IconView.NOTE, Theme.TEXT3));
            pCover.setImageDrawable(new IconDrawable(IconView.NOTE, Theme.TEXT3));
            sCover.setImageDrawable(new IconDrawable(IconView.NOTE, Theme.TEXT3));
            curBpm = 0;
            final File wf = f;
            Wave.analyze(f, r -> {
                if (!path.equals(loadedPath)) return;
                curBpm = r == null ? 0 : r.bpm;
                if (curBpm > 0 && !pInfo.getText().toString().contains("BPM")) pInfo.setText(pInfo.getText() + " · " + curBpm + " BPM");
            });
            host.reveal(f, false);
            Thumbs.get().loadAudio(f, (m, b) -> {
                if (!path.equals(loadedPath)) return;
                String t = m.title.isEmpty() ? f.getName() : m.title;
                curTitle = t;
                curArtist = m.artist;
                curAlbum = m.album;
                StringBuilder info = new StringBuilder();
                if (!m.album.isEmpty()) info.append(m.album).append(" · ");
                info.append(Utils.ext(f.getName()).toUpperCase());
                if (m.bitrate > 0) info.append(" · ").append(m.bitrate).append(" kbps");
                info.append(" · ").append(Utils.size(f.length()));
                if (curBpm > 0) info.append(" · ").append(curBpm).append(" BPM");
                setTexts(t, m.artist, info.toString());
                Bitmap cb = m.cover;
                curCover = cb;
                if (bassViz != null) bassViz.setCover(cb);
                if (cb != null) { cCover.setImageBitmap(cb); pCover.setImageBitmap(cb); sCover.setImageBitmap(cb); }
                // tam ekran oynatıcıda küçük önizleme yerine yüksek çözünürlüklü kapak
                final File hf = f;
                Thumbs.get().loadCoverHi(hf, 1600, bm -> { if (bm != null && path.equals(loadedPath)) { pCover.setImageBitmap(bm); sCover.setImageBitmap(bm); if (bassViz != null) bassViz.setCover(bm); } });
            });
        }
    }

    public String nowTitle() { return curTitle == null ? "" : curTitle; }
    public String nowArtist() { return curArtist == null ? "" : curArtist; }
    public Bitmap nowCover() { return curCover; }

    private void setTexts(String title, String artist, String info) {
        cTitle.setText(title);
        cSub.setText(artist.isEmpty() ? "Bilinmeyen sanatçı" : artist);
        cTitle.setActive(true);
        cSub.setActive(true);
        pTitle.setText(title);
        pArtist.setText(artist.isEmpty() ? "Bilinmeyen sanatçı" : artist);
        pInfo.setText(info);
        sTitle.setText(title);
        sArtist.setText(artist);
    }

    private void tick() {
        if (!pl.hasTrack()) return;
        int dur = pl.dur(), pos = pl.pos();
        // sürükleme bitiş olayı kaçarsa çubuk donmasın
        if (dragging && !seek.isPressed()) dragging = false;
        if (cDragging && !cSeek.isPressed()) cDragging = false;
        if (sDragging && System.currentTimeMillis() - sDragStamp > 8000) sDragging = false;
        if (!dragging) {
            seek.setProgress(dur > 0 ? (int) ((long) pos * 1000 / dur) : 0);
            pPos.setText(Utils.dur(pos));
        }
        pDur.setText(Utils.dur(dur));
        if (!cDragging) {
            cSeek.setProgress(dur > 0 ? (int) ((long) pos * 1000 / dur) : 0);
            cPos.setText(Utils.dur(pos));
        }
        cDur.setText(Utils.dur(dur));
        if (!sDragging) {
            sSeek.setProgress(dur > 0 ? (int) ((long) pos * 1000 / dur) : 0);
            sPos.setText(Utils.dur(pos));
        }
        sDur.setText(Utils.dur(dur));
    }
}
