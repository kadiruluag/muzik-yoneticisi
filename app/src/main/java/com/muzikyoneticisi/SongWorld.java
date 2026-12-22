package com.muzikyoneticisi;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.io.File;
import java.text.DecimalFormat;
import java.util.ArrayList;
import java.util.List;

/** Albüm resmine uzun basınca açılan "Şarkı dünyası": büyük kapak, şablonlar, hızlı işlemler, şarkı bilgileri. */
public final class SongWorld extends FrameLayout {
    public static SongWorld current;

    private final Activity a;
    private final PlayerUi ui;
    private final PlayerUi.Host host;
    private final File file;
    private final LinearLayout body;
    private final ScrollView sv;
    private FrameLayout hero;
    private TemplateView heroTpl;
    private ImageView heroCover;
    private int cT, cT2, cT3, cCard, cDiv, cChip;

    public SongWorld(Activity a, PlayerUi ui, PlayerUi.Host host, File file) {
        super(a);
        this.a = a;
        this.ui = ui;
        this.host = host;
        this.file = file;
        current = this;
        boolean photo = ui.cover() != null;
        if (photo) { cT = 0xFFFFFFFF; cT2 = 0xCCFFFFFF; cT3 = 0x99FFFFFF; cCard = 0x2AFFFFFF; cDiv = 0x22FFFFFF; cChip = 0x26FFFFFF; }
        else { cT = Theme.TEXT; cT2 = Theme.TEXT2; cT3 = Theme.TEXT3; cCard = Theme.SURFACE2; cDiv = Theme.SURFACE3; cChip = Theme.SURFACE3; }
        setBackground(Theme.pageBg(a));
        setClickable(true);

        // bulanık arka plan: kapaktan
        Bitmap cv = ui.cover();
        if (cv != null) {
            ImageView bg = new ImageView(a);
            bg.setScaleType(ImageView.ScaleType.CENTER_CROP);
            try { bg.setImageBitmap(Bitmap.createScaledBitmap(cv, 24, Math.max(24, 24 * cv.getHeight() / Math.max(1, cv.getWidth())), true)); } catch (Throwable ignored) { }
            bg.setAlpha(0.55f);
            addView(bg, new FrameLayout.LayoutParams(-1, -1));
            View dim = new View(a);
            dim.setBackgroundColor(0xB3000000);
            addView(dim, new FrameLayout.LayoutParams(-1, -1));
        }

        LinearLayout col = new LinearLayout(a);
        col.setOrientation(LinearLayout.VERTICAL);
        LinearLayout bar = new LinearLayout(a);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(Theme.dp(6), Theme.dp(8), Theme.dp(8), Theme.dp(4));
        FrameLayout back = new FrameLayout(a);
        back.setBackground(Theme.rippleCircle(0));
        back.addView(new IconView(a, IconView.BACK, cT), new FrameLayout.LayoutParams(Theme.dp(24), Theme.dp(24), Gravity.CENTER));
        back.setOnClickListener(v -> back());
        bar.addView(back, new LinearLayout.LayoutParams(Theme.dp(48), Theme.dp(48)));
        TextView t = Theme.text(a, "Şarkı dünyası", 20, cT, true);
        LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(0, -2, 1f);
        tp.leftMargin = Theme.dp(6);
        bar.addView(t, tp);
        col.addView(bar, new LinearLayout.LayoutParams(-1, -2));

        sv = new ScrollView(a);
        sv.setOverScrollMode(View.OVER_SCROLL_NEVER);
        body = new LinearLayout(a);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(Theme.dp(16), Theme.dp(4), Theme.dp(16), Theme.dp(40));
        sv.addView(body);
        col.addView(sv, new LinearLayout.LayoutParams(-1, 0, 1f));
        addView(col, new FrameLayout.LayoutParams(-1, -1));
        build();
    }

    public void back() {
        current = null;
        final ViewGroup p = (ViewGroup) getParent();
        Anim.exit(this, Anim.BOTTOM, Theme.dp(160), () -> { if (p != null) p.removeView(this); ui.applyTemplate(); });
    }

    /** Şablon listesi değişince (içe aktarma) yeniden kurar. */
    public void rebuild() { int y = sv.getScrollY(); build(); sv.post(() -> sv.scrollTo(0, y)); }

    @Override protected void onDetachedFromWindow() { tickH.removeCallbacks(tick); if (current == this) current = null; super.onDetachedFromWindow(); }

    // ------------------------------------------------------------------ içerik

    private void build() {
        body.removeAllViews();
        String tn = Templates.selected(a);
        // kahraman alan
        hero = new FrameLayout(a);
        hero.setBackground(Theme.rounded(0xFF000000, 22));
        hero.setClipToOutline(true);
        int hh = Math.round(getResources().getDisplayMetrics().widthPixels * 0.5625f) - Theme.dp(18);
        if (tn.isEmpty()) {
            heroCover = new ImageView(a);
            heroCover.setScaleType(ImageView.ScaleType.CENTER_CROP);
            if (ui.cover() != null) heroCover.setImageBitmap(ui.cover());
            else heroCover.setImageDrawable(new IconDrawable(IconView.NOTE, cT3));
            hero.addView(heroCover, new FrameLayout.LayoutParams(-1, -1));
            hh = Math.round(getResources().getDisplayMetrics().widthPixels * 0.8f);
        } else {
            heroTpl = new TemplateView(a, false);
            hero.addView(heroTpl, new FrameLayout.LayoutParams(-1, -1));
            heroTpl.setTemplate(tn);
        }
        hero.setOnClickListener(v -> ui.showPhoto());
        body.addView(hero, new LinearLayout.LayoutParams(-1, hh));
        TextView hint = Theme.text(a, tn.isEmpty() ? "Dokun: albüm resmini tam ekran aç" : "", 11, cT3, false);
        if (!tn.isEmpty()) hint.setVisibility(View.GONE);
        hint.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams hl = new LinearLayout.LayoutParams(-1, -2);
        hl.topMargin = Theme.dp(6);
        body.addView(hint, hl);

        TextView title = Theme.text(a, ui.title().isEmpty() ? file.getName() : ui.title(), 22, cT, true);
        title.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams ttl = new LinearLayout.LayoutParams(-1, -2);
        ttl.topMargin = Theme.dp(14);
        body.addView(title, ttl);
        String sub = (ui.artist().isEmpty() ? "" : ui.artist()) + (ui.album().isEmpty() ? "" : (ui.artist().isEmpty() ? "" : "  ·  ") + ui.album());
        if (!sub.isEmpty()) {
            TextView st = Theme.text(a, sub, 14, cT2, false);
            st.setGravity(Gravity.CENTER);
            body.addView(st, new LinearLayout.LayoutParams(-1, -2));
        }

        controls();

        // şablonlar
        section("Görselleştirici şablonları");
        LinearLayout g = group();
        TextView info = Theme.text(a, "Bir şablona dokununca hemen yukarıda ve çalarda oynar. Kendi Avee Player şablonlarını ekleyebilirsin.", 12, cT3, false);
        info.setPadding(Theme.dp(18), Theme.dp(14), Theme.dp(18), Theme.dp(10));
        g.addView(info);
        List<String> all = new ArrayList<>();
        all.add("");
        all.addAll(Templates.list(a));
        for (final String nm : all) {
            boolean on = nm.equals(tn);
            divider(g);
            LinearLayout r = new LinearLayout(a);
            r.setGravity(Gravity.CENTER_VERTICAL);
            r.setMinimumHeight(Theme.dp(50));
            r.setPadding(Theme.dp(16), Theme.dp(6), Theme.dp(14), Theme.dp(6));
            r.setBackground(Theme.ripple(Theme.rounded(Color.TRANSPARENT, 0), 0));
            FrameLayout dot = new FrameLayout(a);
            dot.setBackground(Theme.rounded(on ? Theme.ACCENT : cChip, 11));
            if (on) dot.addView(new IconView(a, IconView.CHECK, Color.WHITE), new FrameLayout.LayoutParams(Theme.dp(15), Theme.dp(15), Gravity.CENTER));
            r.addView(dot, new LinearLayout.LayoutParams(Theme.dp(22), Theme.dp(22)));
            TextView nt = Theme.text(a, nm.isEmpty() ? "Kapalı (albüm resmi)" : shortName(nm), 15, on ? Theme.ACCENT : cT, on);
            nt.setSingleLine(true);
            nt.setEllipsize(android.text.TextUtils.TruncateAt.END);
            LinearLayout.LayoutParams ntl = new LinearLayout.LayoutParams(0, -2, 1f);
            ntl.leftMargin = Theme.dp(14);
            r.addView(nt, ntl);
            r.setOnClickListener(v -> { Templates.select(nm); ui.applyTemplate(); rebuild(); });
            g.addView(r);
        }
        divider(g);
        LinearLayout addRow = new LinearLayout(a);
        addRow.setGravity(Gravity.CENTER_VERTICAL);
        addRow.setMinimumHeight(Theme.dp(50));
        addRow.setPadding(Theme.dp(16), Theme.dp(6), Theme.dp(14), Theme.dp(6));
        addRow.setBackground(Theme.ripple(Theme.rounded(Color.TRANSPARENT, 0), 0));
        FrameLayout plus = new FrameLayout(a);
        plus.setBackground(Theme.rounded((Theme.ACCENT & 0x00FFFFFF) | 0x33000000, 11));
        plus.addView(new IconView(a, IconView.PLUS, Theme.ACCENT), new FrameLayout.LayoutParams(Theme.dp(15), Theme.dp(15), Gravity.CENTER));
        addRow.addView(plus, new LinearLayout.LayoutParams(Theme.dp(22), Theme.dp(22)));
        TextView at = Theme.text(a, "Şablon ekle (.viz)", 15, Theme.ACCENT, true);
        LinearLayout.LayoutParams atl = new LinearLayout.LayoutParams(0, -2, 1f);
        atl.leftMargin = Theme.dp(14);
        addRow.addView(at, atl);
        addRow.setOnClickListener(v -> {
            Intent in = new Intent(Intent.ACTION_GET_CONTENT);
            in.setType("*/*");
            a.startActivityForResult(Intent.createChooser(in, "Avee Player şablonu"), 7702);
        });
        g.addView(addRow);

        // hızlı işlemler
        section("Hızlı işlemler");
        g = group();
        action(g, IconView.SEARCH, "YouTube’da ara", "Şarkıyı YouTube’da bulur", ui::searchYoutube);
        final boolean fav = Playlists.isFav(file.getAbsolutePath());
        action(g, IconView.STAR, fav ? "Favorilerden çıkar" : "Favorilere ekle", null, () -> { PlaylistView.toggleFav(a, file); rebuild(); });
        action(g, IconView.LIST, "Çalma listesine ekle…", null, () -> { List<File> one = new ArrayList<>(); one.add(file); PlaylistView.pickAndAdd(a, one); });
        action(g, IconView.EDIT, "Etiketleri düzenle", "Başlık, sanatçı, albüm, kapak…", () -> { back(); host.editTags(file); });
        if (AudioCut.supports(file)) action(g, IconView.SCISSORS, "Ses kes", "MP3 / WAV / M4A", () -> a.startActivity(new Intent(a, CutActivity.class).putExtra("path", file.getAbsolutePath())));
        action(g, IconView.SHARE, "Paylaş", null, this::share);
        action(g, IconView.FOLDER, "Klasörde göster", file.getParent(), () -> { back(); host.locate(file); });
        if (ui.cover() != null) action(g, IconView.COPY, "Albüm resmini kaydet", "Şarkının klasörüne cover.jpg olarak", this::saveCover);

        // şarkı bilgileri
        section("Şarkı bilgileri");
        g = group();
        info(g, "Dosya", file.getName());
        if (!ui.artist().isEmpty()) info(g, "Sanatçı", ui.artist());
        if (!ui.album().isEmpty()) info(g, "Albüm", ui.album());
        int bpm = ui.bpm();
        if (bpm > 0) info(g, "BPM", String.valueOf(bpm));
        info(g, "Biçim", Utils.ext(file.getName()).toUpperCase());
        info(g, "Boyut", Utils.size(file.length()));
        Player pl = Player.get(a);
        if (pl.dur() > 0) info(g, "Süre", fmt(pl.dur()));
        info(g, "Konum", file.getParent() == null ? "" : file.getParent());

        // çalar
        section("Çalar");
        g = group();
        action(g, IconView.WAND, "Tam ekran çalar teması", null, ui::chooseTheme);
        action(g, IconView.GEAR, "Ayarlar", "Tema, animasyon, şablonlar…", () -> { back(); host.openSettings(); });
    }

    // ------------------------------------------------------------------ çalar kontrolleri

    private final android.os.Handler tickH = new android.os.Handler(android.os.Looper.getMainLooper());
    private android.widget.SeekBar cSeek;
    private TextView cPos, cDur;
    private FrameLayout cPlay;
    private boolean cDrag;
    private final Runnable tick = new Runnable() {
        @Override public void run() {
            Player p = Player.get(a);
            int dur = p.dur(), pos = p.pos();
            if (cSeek != null && !cDrag) cSeek.setProgress(dur > 0 ? (int) (pos * 1000L / dur) : 0);
            if (cPos != null) cPos.setText(fmt(pos));
            if (cDur != null) cDur.setText(fmt(Math.max(0, dur)));
            if (cPlay != null) {
                boolean playing = p.isPlaying();
                if (!Boolean.valueOf(playing).equals(cPlay.getTag())) {
                    cPlay.setTag(playing);
                    cPlay.removeAllViews();
                    cPlay.addView(new IconView(a, playing ? IconView.PAUSE : IconView.PLAY, Color.WHITE), new FrameLayout.LayoutParams(Theme.dp(28), Theme.dp(28), Gravity.CENTER));
                }
            }
            tickH.postDelayed(this, 250);
        }
    };

    @Override protected void onAttachedToWindow() { super.onAttachedToWindow(); tickH.removeCallbacks(tick); tickH.post(tick); }

    private static String shortName(String nm) {
        String r = nm.replaceAll("(?i)^avee player\\s*", "").replaceAll("(?i)\\s*template.*$", "").trim();
        return r.isEmpty() ? nm : r;
    }

    private FrameLayout ctl(int icon, int color, int size, int box, Runnable r) {
        FrameLayout f = new FrameLayout(a);
        f.setBackground(Theme.rippleCircle(0));
        f.addView(new IconView(a, icon, color), new FrameLayout.LayoutParams(Theme.dp(size), Theme.dp(size), Gravity.CENTER));
        f.setOnClickListener(v -> { r.run(); tickH.removeCallbacks(tick); tickH.post(tick); rebuildControlsState(); });
        return f;
    }

    private LinearLayout btnRow;

    private void rebuildControlsState() { if (btnRow != null) fillButtons(); }

    private void fillButtons() {
        btnRow.removeAllViews();
        final Player p = Player.get(a);
        btnRow.addView(ctl(IconView.SHUFFLE, p.shuffle() ? Theme.ACCENT : cT2, 24, 48, p::toggleShuffle), new LinearLayout.LayoutParams(Theme.dp(48), Theme.dp(48)));
        btnRow.addView(ctl(IconView.PREV, cT, 28, 56, p::prev), new LinearLayout.LayoutParams(Theme.dp(56), Theme.dp(56)));
        cPlay = new FrameLayout(a);
        cPlay.setBackground(Theme.ripple(Theme.accentGradient(32), 32));
        cPlay.setClickable(true);
        cPlay.setOnClickListener(v -> { p.toggle(); tickH.removeCallbacks(tick); tickH.post(tick); });
        LinearLayout.LayoutParams pp = new LinearLayout.LayoutParams(Theme.dp(64), Theme.dp(64));
        pp.leftMargin = Theme.dp(10); pp.rightMargin = Theme.dp(10);
        btnRow.addView(cPlay, pp);
        btnRow.addView(ctl(IconView.NEXT, cT, 28, 56, () -> p.next(false)), new LinearLayout.LayoutParams(Theme.dp(56), Theme.dp(56)));
        btnRow.addView(ctl(IconView.REPEAT, p.repeat() != 0 ? Theme.ACCENT : cT2, 24, 48, p::cycleRepeat), new LinearLayout.LayoutParams(Theme.dp(48), Theme.dp(48)));
    }

    private void controls() {
        LinearLayout sr = new LinearLayout(a);
        sr.setGravity(Gravity.CENTER_VERTICAL);
        cPos = Theme.text(a, "0:00", 12, cT2, false);
        cDur = Theme.text(a, "0:00", 12, cT2, false);
        cPos.setGravity(Gravity.CENTER);
        cDur.setGravity(Gravity.CENTER);
        cSeek = new android.widget.SeekBar(a);
        cSeek.setMax(1000);
        cSeek.setProgressTintList(android.content.res.ColorStateList.valueOf(Theme.ACCENT));
        cSeek.setThumbTintList(android.content.res.ColorStateList.valueOf(Theme.ACCENT));
        cSeek.setProgressBackgroundTintList(android.content.res.ColorStateList.valueOf(cChip));
        cSeek.setPadding(Theme.dp(12), 0, Theme.dp(12), 0);
        cSeek.setOnSeekBarChangeListener(new android.widget.SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(android.widget.SeekBar sb, int pr, boolean user) {
                int dur = Player.get(a).dur();
                if (user && dur > 0) cPos.setText(fmt((int) (pr * (long) dur / 1000)));
            }
            @Override public void onStartTrackingTouch(android.widget.SeekBar sb) { cDrag = true; }
            @Override public void onStopTrackingTouch(android.widget.SeekBar sb) {
                int dur = Player.get(a).dur();
                if (dur > 0) Player.get(a).seekTo((int) (sb.getProgress() * (long) dur / 1000));
                cDrag = false;
            }
        });
        sr.addView(cPos, new LinearLayout.LayoutParams(Theme.dp(40), -2));
        sr.addView(cSeek, new LinearLayout.LayoutParams(0, Theme.dp(36), 1f));
        sr.addView(cDur, new LinearLayout.LayoutParams(Theme.dp(40), -2));
        LinearLayout.LayoutParams sl = new LinearLayout.LayoutParams(-1, -2);
        sl.topMargin = Theme.dp(14);
        body.addView(sr, sl);
        btnRow = new LinearLayout(a);
        btnRow.setGravity(Gravity.CENTER);
        fillButtons();
        LinearLayout.LayoutParams bl = new LinearLayout.LayoutParams(-1, -2);
        bl.topMargin = Theme.dp(4);
        body.addView(btnRow, bl);
        tickH.removeCallbacks(tick);
        tickH.post(tick);
    }

    // ------------------------------------------------------------------ yardımcılar

    private static String fmt(int ms) {
        int s = ms / 1000;
        return (s / 60) + ":" + (s % 60 < 10 ? "0" : "") + (s % 60);
    }

    private void section(String s) {
        TextView t = Theme.text(a, s.toUpperCase(), 10.5f, cT3, true);
        t.setLetterSpacing(0.16f);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = Theme.dp(24);
        lp.bottomMargin = Theme.dp(8);
        lp.leftMargin = Theme.dp(8);
        body.addView(t, lp);
    }

    private LinearLayout group() {
        LinearLayout g = new LinearLayout(a);
        g.setOrientation(LinearLayout.VERTICAL);
        g.setBackground(Theme.rounded(cCard, 20));
        g.setClipToOutline(true);
        body.addView(g, new LinearLayout.LayoutParams(-1, -2));
        return g;
    }

    private void divider(LinearLayout g) {
        View d = new View(a);
        d.setBackgroundColor(cDiv);
        LinearLayout.LayoutParams dl = new LinearLayout.LayoutParams(-1, Math.max(1, Theme.dp(0.6f)));
        dl.leftMargin = Theme.dp(64);
        dl.rightMargin = Theme.dp(14);
        g.addView(d, dl);
    }

    private void action(LinearLayout g, int icon, String label, String sub, Runnable r) {
        if (g.getChildCount() > 0) divider(g);
        LinearLayout row = new LinearLayout(a);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setMinimumHeight(Theme.dp(sub != null && !sub.isEmpty() ? 58 : 50));
        row.setPadding(Theme.dp(14), Theme.dp(6), Theme.dp(12), Theme.dp(6));
        row.setBackground(Theme.ripple(Theme.rounded(Color.TRANSPARENT, 0), 0));
        int col = MainActivity.drawerColor(icon);
        FrameLayout tile = new FrameLayout(a);
        tile.setBackground(Theme.rounded((col & 0x00FFFFFF) | 0x2E000000, 11));
        tile.addView(new IconView(a, icon, col), new FrameLayout.LayoutParams(Theme.dp(19), Theme.dp(19), Gravity.CENTER));
        row.addView(tile, new LinearLayout.LayoutParams(Theme.dp(34), Theme.dp(34)));
        LinearLayout tx = new LinearLayout(a);
        tx.setOrientation(LinearLayout.VERTICAL);
        TextView lt = Theme.text(a, label, 15, cT, false);
        lt.setSingleLine(true);
        lt.setEllipsize(android.text.TextUtils.TruncateAt.END);
        tx.addView(lt);
        if (sub != null && !sub.isEmpty()) {
            TextView s = Theme.text(a, sub, 11.5f, cT3, false);
            s.setSingleLine(true);
            s.setEllipsize(android.text.TextUtils.TruncateAt.MIDDLE);
            tx.addView(s);
        }
        LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(0, -2, 1f);
        tl.leftMargin = Theme.dp(14);
        row.addView(tx, tl);
        row.addView(new IconView(a, IconView.CHEVRON, cT3), new LinearLayout.LayoutParams(Theme.dp(16), Theme.dp(16)));
        row.setOnClickListener(v -> r.run());
        g.addView(row);
    }

    private void info(LinearLayout g, String k, String v) {
        if (g.getChildCount() > 0) divider(g);
        LinearLayout row = new LinearLayout(a);
        row.setPadding(Theme.dp(18), Theme.dp(11), Theme.dp(18), Theme.dp(11));
        TextView kk = Theme.text(a, k, 13, cT3, false);
        row.addView(kk, new LinearLayout.LayoutParams(Theme.dp(78), -2));
        TextView vv = Theme.text(a, v, 14, cT, false);
        vv.setTextIsSelectable(true);
        row.addView(vv, new LinearLayout.LayoutParams(0, -2, 1f));
        g.addView(row);
    }

    private void share() {
        try {
            Intent i = new Intent(Intent.ACTION_SEND);
            i.setType("audio/*");
            i.putExtra(Intent.EXTRA_STREAM, ShareProvider.uriFor(file));
            i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            a.startActivity(Intent.createChooser(i, "Paylaş"));
        } catch (Exception e) { Utils.toast(a, "Paylaşılamadı"); }
    }

    private void saveCover() {
        Bitmap b = ui.cover();
        if (b == null) return;
        File out = new File(file.getParentFile(), "cover.jpg");
        if (out.exists()) out = new File(file.getParentFile(), file.getName().replaceAll("\\.[^.]+$", "") + " - kapak.jpg");
        try (java.io.FileOutputStream o = new java.io.FileOutputStream(out)) {
            b.compress(Bitmap.CompressFormat.JPEG, 95, o);
            Utils.toast(a, "Kaydedildi: " + out.getName());
        } catch (Exception e) { Utils.toast(a, "Kaydedilemedi"); }
    }
}
