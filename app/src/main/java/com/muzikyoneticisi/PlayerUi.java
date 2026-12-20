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
    }

    private final Activity act;
    private final Host host;
    private final Player pl;
    private final Handler h = new Handler(Looper.getMainLooper());

    public final LinearLayout compact;
    public final FrameLayout popup;

    // şerit
    private final ImageView cCover;
    private final TextView cTitle, cSub;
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
    private final TextView shuffleChip, repeatChip;
    private boolean dragging;
    private boolean popupShown;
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
        compact = new LinearLayout(a);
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
        row.addView(cCover, new LinearLayout.LayoutParams(Theme.dp(42), Theme.dp(42)));
        LinearLayout col = new LinearLayout(a);
        col.setOrientation(LinearLayout.VERTICAL);
        cTitle = Theme.text(a, "", 14, Theme.TEXT, true);
        cTitle.setSingleLine(true);
        cTitle.setEllipsize(TextUtils.TruncateAt.END);
        cSub = Theme.text(a, "", 12, Theme.TEXT2, false);
        cSub.setSingleLine(true);
        cSub.setEllipsize(TextUtils.TruncateAt.END);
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
        row.setOnClickListener(v -> showPopup());
        compact.addView(row, new LinearLayout.LayoutParams(-1, -2));
        // şeritte doğrudan ilerletme: -10 sn · süre · çubuk · süre · +10 sn
        LinearLayout srow = new LinearLayout(a);
        srow.setGravity(Gravity.CENTER_VERTICAL);
        srow.setPadding(Theme.dp(8), 0, Theme.dp(8), Theme.dp(4));
        srow.addView(smallSkip(IconView.SKIP_BACK, -10000), new LinearLayout.LayoutParams(Theme.dp(32), Theme.dp(32)));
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
        srow.addView(smallSkip(IconView.SKIP_FWD, 10000), new LinearLayout.LayoutParams(Theme.dp(32), Theme.dp(32)));
        compact.addView(srow, new LinearLayout.LayoutParams(-1, -2));

        // ---------- pop-up ----------
        popup = new FrameLayout(a);
        popup.setVisibility(View.GONE);
        View scrim = new View(a);
        scrim.setBackgroundColor(0x99000000);
        scrim.setOnClickListener(v -> hidePopup());
        popup.addView(scrim, new FrameLayout.LayoutParams(-1, -1));

        card = new LinearLayout(a);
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
        top.addView(pCover, new LinearLayout.LayoutParams(Theme.dp(84), Theme.dp(84)));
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
        tc.addView(pTitle);
        tc.addView(pArtist, mt(5));
        tc.addView(pInfo, mt(5));
        LinearLayout.LayoutParams tcp = new LinearLayout.LayoutParams(0, -2, 1f);
        tcp.leftMargin = Theme.dp(14);
        top.addView(tc, tcp);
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
        shuffleChip = chip("Karışık");
        shuffleChip.setOnClickListener(v -> pl.toggleShuffle());
        repeatChip = chip("Tekrar: kapalı");
        repeatChip.setOnClickListener(v -> pl.cycleRepeat());
        TextView tags = chip("Etiket");
        tags.setOnClickListener(v -> { File f = pl.current(); if (f != null) { hidePopup(); host.editTags(f); } });
        TextView where = chip("Klasörü aç");
        where.setOnClickListener(v -> { File f = pl.current(); if (f != null) { hidePopup(); host.locate(f); } });
        pQueue = Theme.text(a, "", 12, Theme.TEXT3, false);
        pQueue.setGravity(Gravity.END);
        sec.addView(shuffleChip, lpm(-2, -2, 0));
        sec.addView(repeatChip, lpm(-2, -2, 6));
        sec.addView(tags, lpm(-2, -2, 6));
        sec.addView(where, lpm(-2, -2, 6));
        LinearLayout.LayoutParams sp2 = new LinearLayout.LayoutParams(-1, -2);
        sp2.topMargin = Theme.dp(12);
        HorizontalWrap wrap = new HorizontalWrap(a, sec);
        card.addView(wrap, sp2);
        TextView stop = Theme.text(a, "Durdur ve kapat", 13, Theme.DANGER, true);
        stop.setGravity(Gravity.CENTER);
        stop.setPadding(0, Theme.dp(12), 0, Theme.dp(2));
        stop.setOnClickListener(v -> { hidePopup(); pl.stop(); });
        card.addView(stop, new LinearLayout.LayoutParams(-1, -2));
        card.addView(pQueue, new LinearLayout.LayoutParams(-1, -2));

        FrameLayout.LayoutParams cardLp = new FrameLayout.LayoutParams(-1, -2, Gravity.TOP);
        popup.addView(card, cardLp);

        pl.addListener(this);
        refresh();
        h.post(ticker);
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
        TextView t = Theme.text(act, "10", 7, Theme.TEXT2, true);
        f.addView(t, new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER));
        f.setOnClickListener(v -> pl.seekBy(deltaMs));
        f.setOnLongClickListener(v -> { pl.seekBy(deltaMs * 3); return true; });
        return f;
    }

    /** ±10 sn sarma düğmesi (uzun basınca ±30 sn). */
    private View skip(int icon, int deltaMs) {
        FrameLayout f = new FrameLayout(act);
        f.setBackground(Theme.rippleCircle(0));
        f.addView(new IconView(act, icon, Theme.TEXT), new FrameLayout.LayoutParams(Theme.dp(32), Theme.dp(32), Gravity.CENTER));
        TextView t = Theme.text(act, "10", 9, Theme.TEXT, true);
        t.setGravity(Gravity.CENTER);
        f.addView(t, new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER));
        f.setOnClickListener(v -> pl.seekBy(deltaMs));
        f.setOnLongClickListener(v -> { pl.seekBy(deltaMs * 3); Utils.toast(act, (deltaMs > 0 ? "+" : "-") + "30 sn"); return true; });
        return f;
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
        popupShown = true;
        popup.setVisibility(View.VISIBLE);
        popup.setAlpha(0f);
        popup.animate().alpha(1f).setDuration(160).start();
        card.setTranslationY(-Theme.dp(60));
        card.animate().translationY(0).setDuration(220).start();
        refresh();
    }

    public void hidePopup() {
        if (!popupShown) return;
        popupShown = false;
        card.animate().translationY(-Theme.dp(60)).setDuration(160).start();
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
        compact.setVisibility(has && !popupShown ? View.VISIBLE : View.GONE);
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
        shuffleChip.setTextColor(pl.shuffle() ? Color.WHITE : Theme.TEXT2);
        shuffleChip.setBackground(pl.shuffle() ? Theme.rippleRound(Theme.ACCENT, 16) : Theme.rippleRound(Theme.SURFACE3, 16));
        String[] rep = {"Tekrar: kapalı", "Tekrar: liste", "Tekrar: tek şarkı"};
        repeatChip.setText(rep[pl.repeat()]);
        repeatChip.setTextColor(pl.repeat() != 0 ? Color.WHITE : Theme.TEXT2);
        repeatChip.setBackground(pl.repeat() != 0 ? Theme.rippleRound(Theme.ACCENT, 16) : Theme.rippleRound(Theme.SURFACE3, 16));
        pQueue.setText((pl.index() + 1) + " / " + pl.queue().size() + (pl.error() != null ? "   ·   " + pl.error() : ""));
        pQueue.setGravity(Gravity.CENTER);
        pQueue.setPadding(0, Theme.dp(6), 0, 0);

        if (!path.equals(loadedPath)) {
            loadedPath = path;
            String base = Utils.baseName(f.getName());
            curTitle = base;
            curArtist = "";
            setTexts(base, "", Utils.ext(f.getName()).toUpperCase() + " · " + Utils.size(f.length()));
            cCover.setImageDrawable(null);
            pCover.setImageDrawable(null);
            Thumbs.get().loadAudio(f, (m, b) -> {
                if (!path.equals(loadedPath)) return;
                String t = m.title.isEmpty() ? Utils.baseName(f.getName()) : m.title;
                curTitle = t;
                curArtist = m.artist;
                StringBuilder info = new StringBuilder();
                if (!m.album.isEmpty()) info.append(m.album).append(" · ");
                info.append(Utils.ext(f.getName()).toUpperCase());
                if (m.bitrate > 0) info.append(" · ").append(m.bitrate).append(" kbps");
                info.append(" · ").append(Utils.size(f.length()));
                setTexts(t, m.artist, info.toString());
                Bitmap cb = m.cover;
                if (cb != null) { cCover.setImageBitmap(cb); pCover.setImageBitmap(cb); }
            });
        }
    }

    private void setTexts(String title, String artist, String info) {
        cTitle.setText(title);
        cSub.setText(artist.isEmpty() ? "Bilinmeyen sanatçı" : artist);
        pTitle.setText(title);
        pArtist.setText(artist.isEmpty() ? "Bilinmeyen sanatçı" : artist);
        pInfo.setText(info);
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
    }
}
