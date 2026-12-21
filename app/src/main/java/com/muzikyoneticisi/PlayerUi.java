package com.muzikyoneticisi;

import android.app.Activity;
import android.content.res.ColorStateList;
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
    }

    private final Activity act;
    private final Host host;
    private final Player pl;
    private final Handler h = new Handler(Looper.getMainLooper());

    public final LinearLayout compact;
    public final FrameLayout popup;

    // şerit
    private final ImageView cCover;
    private final MarqueeText cTitle, cSub;
    private final IconView cPlay;
    private final SeekBar cSeek;
    private final TextView cPos, cDur;
    private boolean cDragging;
    // pop-up
    private final LinearLayout card;
    private final ImageView pCover;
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
    private FrameLayout sideHandle;
    private boolean sideCollapsed;
    private final Runnable autoHide = this::collapseSide;
    // albüm videosu
    private FrameLayout coverBox;
    private android.webkit.WebView vw, mw;
    private FrameLayout cBox;
    private IconView favIcon;

    /** Favoriye alınınca kalp büyüyüp sıçrar, etrafında küçük kalpler uçar. */
    private void popHeart() {
        if (favIcon == null) return;
        File cf = pl.current();
        boolean fv = cf != null && Playlists.isFav(cf.getAbsolutePath());
        favIcon.animate().cancel();
        favIcon.setScaleX(fv ? 0.4f : 1f); favIcon.setScaleY(fv ? 0.4f : 1f);
        favIcon.animate().scaleX(1f).scaleY(1f).setDuration(Anim.dur(fv ? 520 : 180)).setInterpolator(new android.view.animation.OvershootInterpolator(fv ? 4f : 1f)).start();
        if (!fv || !(favIcon.getParent() instanceof FrameLayout)) return;
        FrameLayout holder = (FrameLayout) favIcon.getParent();
        holder.setClipChildren(false);
        if (holder.getParent() instanceof android.view.ViewGroup) ((android.view.ViewGroup) holder.getParent()).setClipChildren(false);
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
    }
    private String mwKey = "";
    private String vwKey = "";
    private android.graphics.Bitmap curCover;
    private EqPanel eqPanel;
    private VizView vizView;
    private int curBpm;
    private android.widget.ScrollView eqScroll;
    private String loadedPath = "";
    private String curTitle = "", curArtist = "";

    private final Runnable ticker = new Runnable() {
        @Override public void run() {
            tick();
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
        cBox.setOnClickListener(v -> {
            String[] sv0 = VideoArt.parse(Prefs.get(savedKey(), ""));
            if (mw != null && mw.getVisibility() == View.VISIBLE && sv0 != null) {
                int st0 = 0;
                try { st0 = Integer.parseInt(sv0[1]); } catch (Exception ignore) { }
                VideoArt.fullscreen(act, sv0[0], st0);
            } else showPopup();
        });
        row.addView(cBox, new LinearLayout.LayoutParams(Theme.dp(42), Theme.dp(42)));
        LinearLayout col = new LinearLayout(a);
        col.setOrientation(LinearLayout.VERTICAL);
        cTitle = new MarqueeText(a);
        cTitle.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 14);
        cTitle.setTextColor(Theme.TEXT);
        cTitle.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        cTitle.setOnClickListener(v -> { File cf = pl.current(); if (cf != null) host.reveal(cf, true); });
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
        row.addView(btn(IconView.PREV, 40, 20, () -> pl.prev()), new LinearLayout.LayoutParams(Theme.dp(40), Theme.dp(40)));
        FrameLayout playHolder = new FrameLayout(a);
        playHolder.setBackground(Theme.rippleCircle(Theme.ACCENT));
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
        cSeek.setProgressTintList(ColorStateList.valueOf(Theme.ACCENT));
        cSeek.setThumbTintList(ColorStateList.valueOf(Theme.ACCENT));
        cSeek.setProgressBackgroundTintList(ColorStateList.valueOf(Theme.SURFACE3));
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
        favHolder.setOnClickListener(v -> { File cf = pl.current(); if (cf != null) { PlaylistView.toggleFav(act, cf); updateFav(); popHeart(); } });
        LongPress.on(favHolder, 400, () -> { File cf = pl.current(); if (cf != null) PlaylistView.pickAndAdd(act, java.util.Collections.singletonList(cf)); });
        srow.addView(favHolder, new LinearLayout.LayoutParams(Theme.dp(34), Theme.dp(32)));
        compact.addView(srow, new LinearLayout.LayoutParams(-1, -2));
        Swipe sc = (Swipe) compact;
        sc.excl = new View[]{srow};
        sc.cbDown = dy -> {
            compact.animate().translationY(0).setDuration(120).start();
            if (dy > Theme.dp(40)) { mode = 0; Utils.toast(act, "Tam ekran player"); showPopup(); }
        };
        sc.cb = dx -> {
            compact.animate().translationX(0).setDuration(120).start();
            if (dx < -Theme.dp(70)) { mode = 1; Utils.toast(act, "Pop up player"); showPopup(); }
            else if (dx > Theme.dp(70)) { mode = 2; Utils.toast(act, "Pop up player"); showPopup(); }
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
        card.setPadding(Theme.dp(18), Theme.dp(14), Theme.dp(18), Theme.dp(16));
        card.setClickable(true);

        LinearLayout top = new LinearLayout(a);
        top.setGravity(Gravity.CENTER_VERTICAL);
        pCover = new ImageView(a);
        pCover.setScaleType(ImageView.ScaleType.CENTER_CROP);
        pCover.setBackground(Theme.rounded(Theme.SURFACE3, 16));
        pCover.setClipToOutline(true);
        coverBox = new FrameLayout(a);
        coverBox.setBackground(Theme.rounded(Theme.SURFACE3, 16));
        coverBox.setClipToOutline(true);
        coverBox.addView(pCover, new FrameLayout.LayoutParams(-1, -1));
        vizView = new VizView(a);
        vizView.setVisibility(View.GONE);
        coverBox.addView(vizView, new FrameLayout.LayoutParams(-1, -1));
        coverBox.setOnClickListener(v -> showPhoto());
        LongPress.on(coverBox, 380, this::toggleVideo);
        top.addView(coverBox, new LinearLayout.LayoutParams(Theme.dp(84), Theme.dp(84)));
        LinearLayout tc = new LinearLayout(a);
        tc.setOrientation(LinearLayout.VERTICAL);
        pTitle = Theme.text(a, "", 18, Theme.TEXT, true);
        pTitle.setMaxLines(2);
        pTitle.setEllipsize(TextUtils.TruncateAt.END);
        pArtist = Theme.text(a, "", 14, Theme.ACCENT2, false);
        pArtist.setSingleLine(true);
        pArtist.setEllipsize(TextUtils.TruncateAt.END);
        pInfo = Theme.text(a, "", 11, Theme.TEXT3, false);
        pInfo.setSingleLine(true);
        pInfo.setEllipsize(TextUtils.TruncateAt.END);
        pTitle.setOnClickListener(v -> { File cf = pl.current(); if (cf != null) host.reveal(cf, true); });
        tc.addView(pTitle);
        tc.addView(pArtist, mt(5));
        tc.addView(pInfo, mt(5));
        LinearLayout.LayoutParams tcp = new LinearLayout.LayoutParams(0, -2, 1f);
        tcp.leftMargin = Theme.dp(14);
        top.addView(tc, tcp);
        top.addView(btn(IconView.MORE, 40, 22, this::coverMenu), new LinearLayout.LayoutParams(Theme.dp(40), Theme.dp(40)));
        top.addView(btn(IconView.UP, 40, 22, this::hidePopup), new LinearLayout.LayoutParams(Theme.dp(40), Theme.dp(40)));
        card.addView(top, new LinearLayout.LayoutParams(-1, -2));

        // arama çubuğu
        LinearLayout seekRow = new LinearLayout(a);
        seekRow.setGravity(Gravity.CENTER_VERTICAL);
        pPos = Theme.text(a, "0:00", 12, Theme.TEXT2, false);
        pDur = Theme.text(a, "0:00", 12, Theme.TEXT2, false);
        seek = new SeekBar(a);
        seek.setMax(1000);
        seek.setProgressTintList(ColorStateList.valueOf(Theme.ACCENT));
        seek.setThumbTintList(ColorStateList.valueOf(Theme.ACCENT));
        seek.setProgressBackgroundTintList(ColorStateList.valueOf(Theme.SURFACE3));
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
        srp.topMargin = Theme.dp(14);
        card.addView(seekRow, srp);

        // kontrol düğmeleri
        LinearLayout ctl = new LinearLayout(a);
        ctl.setGravity(Gravity.CENTER);
        ctl.addView(btn(IconView.PREV, 52, 26, () -> pl.prev()), new LinearLayout.LayoutParams(Theme.dp(52), Theme.dp(52)));
        ctl.addView(skip(IconView.SKIP_BACK, -10000), lpm(Theme.dp(52), Theme.dp(52), 4));
        FrameLayout big = new FrameLayout(a);
        big.setBackground(Theme.rippleCircle(Theme.ACCENT));
        pPlay = new IconView(a, IconView.PLAY, Color.WHITE);
        big.addView(pPlay, new FrameLayout.LayoutParams(Theme.dp(30), Theme.dp(30), Gravity.CENTER));
        big.setOnClickListener(v -> pl.toggle());
        ctl.addView(big, lpm(Theme.dp(68), Theme.dp(68), 8));
        ctl.addView(skip(IconView.SKIP_FWD, 10000), lpm(Theme.dp(52), Theme.dp(52), 4));
        ctl.addView(btn(IconView.NEXT, 52, 26, () -> pl.next(false)), new LinearLayout.LayoutParams(Theme.dp(52), Theme.dp(52)));
        LinearLayout.LayoutParams ctp = new LinearLayout.LayoutParams(-1, -2);
        ctp.topMargin = Theme.dp(6);
        card.addView(ctl, ctp);

        // ikincil satır
        LinearLayout sec = new LinearLayout(a);
        sec.setGravity(Gravity.CENTER_VERTICAL);
        shuffleChip = iconChip(IconView.SHUFFLE, "Karışık çal", () -> pl.toggleShuffle());
        repeatChip = iconChip(IconView.REPEAT, "Tekrar", () -> pl.cycleRepeat());
        repeatBadge = Theme.text(a, "1", 8, Theme.ACCENT, true);
        repeatBadge.setVisibility(View.GONE);
        repeatChip.addView(repeatBadge, new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER));
        FrameLayout eqChip = iconChip(IconView.EQ, "Ekolayzır", () -> toggleEq());
        FrameLayout tags = iconChip(IconView.TAG, "Etiketi düzenle", () -> { File f = pl.current(); if (f != null) { hidePopup(); host.editTags(f); } });
        FrameLayout where = iconChip(IconView.FOLDER, "Klasörü aç", () -> { File f = pl.current(); if (f != null) { hidePopup(); host.locate(f); } });
        pQueue = Theme.text(a, "", 12, Theme.TEXT3, false);
        pQueue.setGravity(Gravity.END);
        sec.setGravity(Gravity.CENTER);
        for (View v : new View[]{shuffleChip, repeatChip, eqChip, tags, where})
            sec.addView(v, new LinearLayout.LayoutParams(0, Theme.dp(46), 1f));
        LinearLayout.LayoutParams sp2 = new LinearLayout.LayoutParams(-1, -2);
        sp2.topMargin = Theme.dp(12);
        View wrap = sec;
        card.addView(wrap, sp2);
        eqPanel = new EqPanel(a);
        eqScroll = new android.widget.ScrollView(a);
        eqScroll.setVerticalScrollBarEnabled(false);
        eqScroll.addView(eqPanel);
        eqScroll.setVisibility(View.GONE);
        LinearLayout.LayoutParams epl = new LinearLayout.LayoutParams(-1, (int) (a.getResources().getDisplayMetrics().heightPixels * 0.40f));
        epl.topMargin = Theme.dp(12);
        card.addView(eqScroll, epl);
        FrameLayout stop = new FrameLayout(a);
        android.graphics.drawable.GradientDrawable sbg = new android.graphics.drawable.GradientDrawable();
        sbg.setCornerRadius(Theme.dp(22));
        sbg.setColor((Theme.DANGER & 0x00FFFFFF) | 0x26000000);
        sbg.setStroke(Theme.dp(1), (Theme.DANGER & 0x00FFFFFF) | 0x66000000);
        stop.setBackground(new android.graphics.drawable.RippleDrawable(
                ColorStateList.valueOf((Theme.DANGER & 0x00FFFFFF) | 0x33000000), sbg, null));
        stop.addView(new IconView(a, IconView.STOP, Theme.DANGER), new FrameLayout.LayoutParams(Theme.dp(20), Theme.dp(20), Gravity.CENTER));
        stop.setContentDescription("Durdur ve kapat");
        stop.setOnClickListener(v -> { hidePopup(); pl.stop(); });
        LinearLayout.LayoutParams stp = new LinearLayout.LayoutParams(Theme.dp(96), Theme.dp(42));
        stp.gravity = Gravity.CENTER_HORIZONTAL;
        stp.topMargin = Theme.dp(12);
        card.addView(stop, stp);
        card.addView(pQueue, new LinearLayout.LayoutParams(-1, -2));

        swCard.excl = new View[]{seekRow, wrap, eqScroll};
        h.post(this::applyPlayerTheme);
        swCard.cbUp = dy -> {
            if (dy < -Theme.dp(60)) collapseToStrip();
            else card.animate().translationY(0).setDuration(150).start();
        };
        swCard.cb = dx -> {
            if (dx < -Theme.dp(70)) dock(1);
            else if (dx > Theme.dp(70)) dock(2);
            else card.animate().translationX(0).setDuration(150).start();
        };
        FrameLayout.LayoutParams cardLp = new FrameLayout.LayoutParams(-1, -2, Gravity.TOP);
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
        SwipeCb cb, cbUp, cbDown;
        Runnable touch;
        private float x0, y0;
        private boolean drag, dragV, blocked;
        private final int slop;

        Swipe(android.content.Context c) {
            super(c);
            slop = android.view.ViewConfiguration.get(c).getScaledTouchSlop();
        }

        private boolean inExcl(MotionEvent e) {
            int[] loc = new int[2];
            for (View v : excl) {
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
                    x0 = e.getRawX(); y0 = e.getRawY(); drag = false; dragV = false; blocked = inExcl(e);
                    break;
                case MotionEvent.ACTION_MOVE:
                    if (!blocked && !drag && !dragV) {
                        float dx = e.getRawX() - x0, dy = e.getRawY() - y0;
                        if (Math.abs(dx) > slop * 2 && Math.abs(dx) > Math.abs(dy) * 1.4f) {
                            drag = true;
                            return true;
                        }
                        if (cbUp != null && dy < -slop * 2 && -dy > Math.abs(dx) * 1.4f) {
                            dragV = true;
                            return true;
                        }
                        if (cbDown != null && dy > slop * 2 && dy > Math.abs(dx) * 1.4f) {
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
            @Override public void onStart() { sDragging = true; }
            @Override public void onStop(int p) { sDragging = false; if (pl.dur() > 0) pl.seekTo((int) ((long) pl.dur() * p / 1000)); }
        });
        side.addView(sSeek, new LinearLayout.LayoutParams(Theme.dp(34), 0, 1f));
        sDur = Theme.text(a, "0:00", 10, Theme.TEXT2, false);
        side.addView(sDur, new LinearLayout.LayoutParams(-2, -2));

        side.addView(btn(IconView.PREV, 32, 18, () -> pl.prev()), new LinearLayout.LayoutParams(Theme.dp(32), Theme.dp(32)));
        side.addView(skip(IconView.SKIP_BACK, -10000), new LinearLayout.LayoutParams(Theme.dp(36), Theme.dp(36)));
        FrameLayout big = new FrameLayout(a);
        big.setBackground(Theme.rippleCircle(Theme.ACCENT));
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
        stop.addView(new IconView(a, IconView.STOP, Theme.DANGER), new FrameLayout.LayoutParams(Theme.dp(20), Theme.dp(20), Gravity.CENTER));
        stop.setOnClickListener(v -> { hidePopup(); pl.stop(); });
        side.addView(stop, new LinearLayout.LayoutParams(Theme.dp(32), Theme.dp(32)));

        sw.excl = new View[]{sSeek};
        sw.cb = dx -> {
            // karşı kenara iterse o tarafa geç; aksi halde yerine dön
            if ((mode == 1 && dx > Theme.dp(70)) || (mode == 2 && dx < -Theme.dp(70))) { Utils.toast(act, "Tam ekran player"); dock(0); }
            else side.animate().translationX(0).setDuration(150).start();
        };
        sw.cbUp = dy -> {
            side.animate().translationY(0).setDuration(150).start();
            if (dy < -Theme.dp(60)) { hidePopup(); Utils.toast(act, "Mini player"); }
        };
        sw.touch = this::scheduleAutoHide;
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(Theme.dp(62),
                (int) (a.getResources().getDisplayMetrics().heightPixels * 0.62f), Gravity.START | Gravity.CENTER_VERTICAL);
        lp.leftMargin = Theme.dp(4);
        lp.rightMargin = Theme.dp(4);
        // otomatik gizlenince kenarda kalan küçük tutamak
        sideHandle = new FrameLayout(a);
        sideHandle.setBackground(Theme.rounded((Theme.ACCENT & 0x00FFFFFF) | 0xCC000000, 12));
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
                d.setStroke(Theme.dp(2), Theme.ACCENT);
                break;
            case 3:
                d.setOrientation(android.graphics.drawable.GradientDrawable.Orientation.TL_BR);
                d.setColors(new int[]{blend(Theme.ACCENT, Theme.SURFACE, 0.35f), blend(0xFFEC4899, Theme.SURFACE, 0.25f), Theme.SURFACE});
                d.setCornerRadius(Theme.dp(30));
                break;
            case 4:
                d.setColors(new int[]{(Theme.SURFACE & 0x00FFFFFF) | 0xE0000000, (Theme.SURFACE & 0x00FFFFFF) | 0xD0000000});
                d.setCornerRadius(Theme.dp(30));
                d.setStroke(Theme.dp(1), Theme.SURFACE3);
                break;
            default:
                d.setCornerRadii(new float[]{0, 0, 0, 0, r, r, r, r});
        }
        card.setBackground(d);
        FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) card.getLayoutParams();
        int m = floating ? Theme.dp(10) : 0;
        lp.setMargins(m, floating ? Theme.dp(34) : 0, m, 0);
        card.setLayoutParams(lp);
        card.setElevation(floating ? Theme.dp(12) : 0);
    }

    /** EQ düğmesi: panel çaların içinde açılır / kapanır. */
    private void toggleEq() {
        if (eqScroll.getVisibility() == View.VISIBLE) {
            eqScroll.animate().alpha(0f).setDuration(120).withEndAction(() -> eqScroll.setVisibility(View.GONE)).start();
        } else {
            eqPanel.rebuild();
            eqScroll.setAlpha(0f);
            eqScroll.setVisibility(View.VISIBLE);
            eqScroll.animate().alpha(1f).setDuration(160).start();
        }
    }

    private String savedKey() {
        File f = pl.current();
        return f == null ? "" : "yt:" + f.getAbsolutePath();
    }

    private boolean videoOn() { return Prefs.flag("ytOn", false); }

    /** Pop-up açık + video modu açık + bu şarkıda video varsa oynatır; aksi halde durdurur. */
    private void syncVideo() {
        String[] sv = VideoArt.parse(Prefs.get(savedKey(), ""));
        // mini player: küçük karede sessiz video; dokununca tam ekran
        boolean wantMini = compact.getVisibility() == View.VISIBLE && videoOn() && sv != null && pl.hasTrack();
        if (!wantMini) {
            if (mw != null) { VideoArt.stop(mw); mw.setVisibility(View.GONE); }
            mwKey = "";
        } else {
            if (mw == null) {
                mw = VideoArt.create(act, null);
                mw.setClickable(false);
                mw.setFocusable(false);
                mw.setOnTouchListener((v, e) -> true);
                cBox.addView(mw, new FrameLayout.LayoutParams(-1, -1));
            }
            mw.setVisibility(View.VISIBLE);
            String mk = sv[0] + "|" + sv[1];
            if (!mk.equals(mwKey)) {
                mwKey = mk;
                int ms = 0;
                try { ms = Integer.parseInt(sv[1]); } catch (Exception ignore) { }
                VideoArt.load(mw, sv[0], ms);
            }
        }
        boolean want = popupShown && mode == 0 && videoOn() && sv != null && pl.hasTrack();
        if (!want) {
            if (vw != null) { VideoArt.stop(vw); vw.setVisibility(View.GONE); }
            vwKey = "";
            return;
        }
        if (vw == null) {
            vw = VideoArt.create(act, null);
            vw.setClickable(false);
            vw.setFocusable(false);
            vw.setOnTouchListener((v, e) -> true);
            coverBox.addView(vw, new FrameLayout.LayoutParams(-1, -1));
        }
        vw.setVisibility(View.VISIBLE);
        String key = sv[0] + "|" + sv[1];
        if (!key.equals(vwKey)) {
            vwKey = key;
            int st = 0;
            try { st = Integer.parseInt(sv[1]); } catch (Exception ignore) {}
            VideoArt.load(vw, sv[0], st);
        }
    }

    /** Uzun basış: video modunu aç/kapat. Videosu yoksa seçtirir. */
    private void toggleVideo() {
        String[] sv = VideoArt.parse(Prefs.get(savedKey(), ""));
        if (sv == null) {
            Utils.toast(act, "Bu şarkıya henüz video seçilmedi");
            pickVideo();
            return;
        }
        boolean on = !videoOn();
        Prefs.putFlag("ytOn", on);
        Utils.toast(act, on ? "Albüm videosu açık (sessiz)" : "Albüm videosu kapalı");
        syncVideo();
    }

    /** Albüm alanındaki görselleştirici stilini uygular (video açıkken gizlenir). */
    public void applyViz() {
        int st = Viz.style();
        boolean videoShown = vw != null && vw.getVisibility() == View.VISIBLE;
        vizView.setStyle(st);
        vizView.setVisibility(st > 0 && !videoShown ? View.VISIBLE : View.GONE);
    }

    private void setViz(int st) {
        Viz.setStyle(st);
        if (st == 0) Viz.detach();
        else Viz.retry(act);
        applyViz();
        if (st > 0) {
            vizView.animate().cancel();
            vizView.setAlpha(0f); vizView.setScaleX(1.18f); vizView.setScaleY(1.18f);
            vizView.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(Anim.dur(450)).setInterpolator(new android.view.animation.DecelerateInterpolator(2f)).start();
        }
    }

    /** Tek dokunuş: albüm fotoğrafı büyük; büyük ekranda dokununca görselleştirici değişir. */
    private void showPhoto() {
        if (curCover == null && Viz.style() == 0) { Utils.toast(act, "Bu şarkıda albüm resmi yok"); return; }
        android.app.Dialog d = new android.app.Dialog(act, android.R.style.Theme_Black_NoTitleBar_Fullscreen);
        FrameLayout root = new FrameLayout(act);
        root.setBackgroundColor(Color.BLACK);
        ImageView iv = new ImageView(act);
        iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
        if (curCover != null) iv.setImageBitmap(curCover);
        root.addView(iv, new FrameLayout.LayoutParams(-1, -1));
        VizView big = new VizView(act);
        big.setCover(curCover);
        big.setStyle(Math.max(1, Viz.style()));
        big.setVisibility(Viz.style() > 0 ? View.VISIBLE : View.GONE);
        root.addView(big, new FrameLayout.LayoutParams(-1, -1));
        TextView hint = Theme.text(act, "Dokun: görselleştirici değiştir", 12, 0xB3FFFFFF, false);
        hint.setGravity(Gravity.CENTER);
        FrameLayout.LayoutParams hp = new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM);
        hp.bottomMargin = Theme.dp(30);
        root.addView(hint, hp);
        FrameLayout x = new FrameLayout(act);
        x.setBackground(Theme.rounded(0x99000000, 22));
        x.addView(new IconView(act, IconView.CLOSE, Color.WHITE), new FrameLayout.LayoutParams(Theme.dp(20), Theme.dp(20), Gravity.CENTER));
        x.setOnClickListener(v -> d.dismiss());
        FrameLayout.LayoutParams xp = new FrameLayout.LayoutParams(Theme.dp(44), Theme.dp(44), Gravity.TOP | Gravity.END);
        xp.topMargin = Theme.dp(36); xp.rightMargin = Theme.dp(14);
        root.addView(x, xp);
        root.setOnClickListener(v -> {
            int st = (Viz.style() + 1) % Viz.NAMES.length;
            setViz(st);
            big.setStyle(Math.max(1, st));
            big.setVisibility(st > 0 ? View.VISIBLE : View.GONE);
            Utils.toast(act, Viz.NAMES[st]);
        });
        d.setContentView(root);
        d.setOnDismissListener(di -> applyViz());
        d.show();
    }

    private void pickVideo() {
        String q = (curArtist + " " + curTitle).trim();
        final String key = savedKey();
        VideoArt.pick(act, q, (id, st) -> {
            Prefs.put(key, id + "|" + st);
            Prefs.putFlag("ytOn", true);
            vwKey = "";
            syncVideo();
            Utils.toast(act, "Video albüm resmi oldu · uzun bas: aç/kapat");
        });
    }

    private void coverMenu() {
        if (!pl.hasTrack()) return;
        final String key = savedKey();
        final String[] sv = VideoArt.parse(Prefs.get(key, ""));
        Sheet sh = new Sheet(act).title("Albüm videosu ve tema");
        sh.item(IconView.SEARCH, "YouTube’da ara, en güzel yeri seç", this::pickVideo);
        sh.item(IconView.PASTE, "YouTube linki yapıştır", () -> Sheet.input(act, "YouTube linki", "https://youtu.be/…", "", "Kaydet", link -> {
            String id = VideoArt.idFrom(link);
            if (id == null) { Utils.toast(act, "Geçerli bir YouTube linki değil"); return; }
            Prefs.put(key, id + "|" + VideoArt.startFrom(link));
            Prefs.putFlag("ytOn", true);
            vwKey = "";
            syncVideo();
        }));
        if (sv != null) {
            sh.item(IconView.PLAY, videoOn() ? "Videoyu kapat (fotoğraf)" : "Videoyu aç", this::toggleVideo);
            sh.item(IconView.IMAGE, "Tam ekran video", () -> {
                int st = 0;
                try { st = Integer.parseInt(sv[1]); } catch (Exception ignore) {}
                VideoArt.fullscreen(act, sv[0], st);
            });
            sh.item(IconView.TRASH, "Bu şarkıdan videoyu kaldır", Theme.DANGER, () -> {
                Prefs.put(key, "");
                vwKey = "";
                syncVideo();
            });
        }
        sh.item(IconView.VOLUME, "Görselleştirici: " + Viz.NAMES[Viz.style()], () -> Sheet.choose(act, "Görselleştirici",
                java.util.Arrays.asList(Viz.NAMES), this::setViz));
        sh.item(IconView.WAND, "Tam ekran çalar teması", () -> Sheet.choose(act, "Tam ekran çalar teması",
                java.util.Arrays.asList("Klasik", "Yüzen kart", "Neon çerçeve", "Gün batımı", "Cam"), i -> {
                    Prefs.put("ptheme", String.valueOf(i));
                    applyPlayerTheme();
                }));
        sh.show();
    }

    /** Dinamik ada gibi: kart yukarı doğru büzülüp üstteki çalar şeridine dönüşür. */
    private void collapseToStrip() {
        if (!popupShown) return;
        popupShown = false;
        Utils.toast(act, "Mini player");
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
        if (m != 0) Utils.toast(act, "Pop up player");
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
                    new int[]{Theme.SURFACE2, Theme.SURFACE});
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
        ((IconView) f.getChildAt(0)).tint(on ? Theme.ACCENT : Theme.TEXT2);
        f.setBackground(on ? Theme.rippleRound(Theme.ACCENT & 0x00FFFFFF | 0x26000000, 22) : Theme.rippleCircle(0));
    }

    private TextView chip(String s) {
        TextView t = Theme.text(act, s, 12, Theme.TEXT2, true);
        t.setPadding(Theme.dp(13), Theme.dp(8), Theme.dp(13), Theme.dp(8));
        t.setBackground(Theme.rippleRound(Theme.SURFACE3, 16));
        return t;
    }

    // ------------------------------------------------------------ davranış

    public boolean isPopupShown() { return popupShown; }

    public void showPopup() {
        if (!pl.hasTrack()) return;
        if (popupShown) { refresh(); return; }   // zaten açık: yeniden animasyon yapma
        popupShown = true;
        popup.setVisibility(View.VISIBLE);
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
        popupShown = false;
        h.removeCallbacks(autoHide);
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
        // pop-up açıkken şerit yerini korur (INVISIBLE) ki arkadaki liste aşağı/yukarı kaymasın
        compact.setVisibility(!has ? View.GONE : (!popupShown ? View.VISIBLE : (mode == 0 ? View.INVISIBLE : View.GONE)));
        if (!has) {
            if (popupShown) { popupShown = false; popup.setVisibility(View.GONE); }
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
            curCover = null;
            vizView.setCover(null);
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
                StringBuilder info = new StringBuilder();
                if (!m.album.isEmpty()) info.append(m.album).append(" · ");
                info.append(Utils.ext(f.getName()).toUpperCase());
                if (m.bitrate > 0) info.append(" · ").append(m.bitrate).append(" kbps");
                info.append(" · ").append(Utils.size(f.length()));
                if (curBpm > 0) info.append(" · ").append(curBpm).append(" BPM");
                setTexts(t, m.artist, info.toString());
                Bitmap cb = m.cover;
                curCover = cb;
                vizView.setCover(cb);
                if (cb != null) { cCover.setImageBitmap(cb); pCover.setImageBitmap(cb); sCover.setImageBitmap(cb); }
            });
        }
        syncVideo();
        applyViz();
    }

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
