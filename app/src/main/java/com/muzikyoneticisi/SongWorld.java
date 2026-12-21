package com.muzikyoneticisi;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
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

    public SongWorld(Activity a, PlayerUi ui, PlayerUi.Host host, File file) {
        super(a);
        this.a = a;
        this.ui = ui;
        this.host = host;
        this.file = file;
        current = this;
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
            dim.setBackgroundColor(0x99000000);
            addView(dim, new FrameLayout.LayoutParams(-1, -1));
        }

        LinearLayout col = new LinearLayout(a);
        col.setOrientation(LinearLayout.VERTICAL);
        LinearLayout bar = new LinearLayout(a);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(Theme.dp(6), Theme.dp(8), Theme.dp(8), Theme.dp(4));
        FrameLayout back = new FrameLayout(a);
        back.setBackground(Theme.rippleCircle(0));
        back.addView(new IconView(a, IconView.BACK, Theme.TEXT), new FrameLayout.LayoutParams(Theme.dp(24), Theme.dp(24), Gravity.CENTER));
        back.setOnClickListener(v -> back());
        bar.addView(back, new LinearLayout.LayoutParams(Theme.dp(48), Theme.dp(48)));
        TextView t = Theme.text(a, "Şarkı dünyası", 20, Theme.TEXT, true);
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

    @Override protected void onDetachedFromWindow() { if (current == this) current = null; super.onDetachedFromWindow(); }

    // ------------------------------------------------------------------ içerik

    private void build() {
        body.removeAllViews();
        String tn = Templates.selected(a);
        // kahraman alan
        hero = new FrameLayout(a);
        hero.setBackground(Theme.rounded(0xFF000000, 26));
        hero.setClipToOutline(true);
        int hh = Math.round(getResources().getDisplayMetrics().widthPixels * 0.5625f) - Theme.dp(18);
        if (tn.isEmpty()) {
            heroCover = new ImageView(a);
            heroCover.setScaleType(ImageView.ScaleType.CENTER_CROP);
            if (ui.cover() != null) heroCover.setImageBitmap(ui.cover());
            else heroCover.setImageDrawable(new IconDrawable(IconView.NOTE, Theme.TEXT3));
            hero.addView(heroCover, new FrameLayout.LayoutParams(-1, -1));
            hh = Math.round(getResources().getDisplayMetrics().widthPixels * 0.8f);
        } else {
            heroTpl = new TemplateView(a, false);
            hero.addView(heroTpl, new FrameLayout.LayoutParams(-1, -1));
            heroTpl.setTemplate(tn);
        }
        hero.setOnClickListener(v -> ui.showPhoto());
        body.addView(hero, new LinearLayout.LayoutParams(-1, hh));
        TextView hint = Theme.text(a, tn.isEmpty() ? "Dokun: albüm resmini tam ekran aç" : "Dokun: şablonu tam ekran aç", 11, Theme.TEXT3, false);
        hint.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams hl = new LinearLayout.LayoutParams(-1, -2);
        hl.topMargin = Theme.dp(6);
        body.addView(hint, hl);

        TextView title = Theme.text(a, ui.title().isEmpty() ? file.getName() : ui.title(), 22, Theme.TEXT, true);
        title.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams ttl = new LinearLayout.LayoutParams(-1, -2);
        ttl.topMargin = Theme.dp(14);
        body.addView(title, ttl);
        String sub = (ui.artist().isEmpty() ? "" : ui.artist()) + (ui.album().isEmpty() ? "" : (ui.artist().isEmpty() ? "" : "  ·  ") + ui.album());
        if (!sub.isEmpty()) {
            TextView st = Theme.text(a, sub, 14, Theme.TEXT2, false);
            st.setGravity(Gravity.CENTER);
            body.addView(st, new LinearLayout.LayoutParams(-1, -2));
        }

        // şablonlar
        section("Görselleştirici şablonları");
        LinearLayout g = group();
        TextView info = Theme.text(a, "Bir şablona dokununca hemen yukarıda ve çalarda oynar. Kendi Avee Player şablonlarını ekleyebilirsin.", 12, Theme.TEXT3, false);
        info.setPadding(Theme.dp(18), Theme.dp(14), Theme.dp(18), Theme.dp(4));
        g.addView(info);
        HorizontalScrollView hs = new HorizontalScrollView(a);
        hs.setHorizontalScrollBarEnabled(false);
        LinearLayout row = new LinearLayout(a);
        row.setPadding(Theme.dp(14), Theme.dp(8), Theme.dp(14), Theme.dp(8));
        List<String> all = new ArrayList<>();
        all.add("");
        all.addAll(Templates.list(a));
        for (final String nm : all) {
            boolean on = nm.equals(tn);
            TextView c = Theme.text(a, nm.isEmpty() ? "Kapalı" : nm, 13, on ? Color.WHITE : Theme.TEXT2, true);
            c.setSingleLine(true);
            c.setPadding(Theme.dp(16), Theme.dp(10), Theme.dp(16), Theme.dp(10));
            c.setBackground(Theme.rounded(on ? Theme.ACCENT : Theme.SURFACE3, 16));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
            lp.rightMargin = Theme.dp(8);
            row.addView(c, lp);
            c.setOnClickListener(v -> { Templates.select(nm); ui.applyTemplate(); rebuild(); });
        }
        hs.addView(row);
        g.addView(hs);
        TextView add = Theme.text(a, "Şablon ekle (.viz)", 14, Color.WHITE, true);
        add.setGravity(Gravity.CENTER);
        add.setBackground(Theme.rounded(0xFF62D2CF, 18));
        add.setOnClickListener(v -> {
            Intent in = new Intent(Intent.ACTION_GET_CONTENT);
            in.setType("*/*");
            a.startActivityForResult(Intent.createChooser(in, "Avee Player şablonu"), 7702);
        });
        LinearLayout.LayoutParams al = new LinearLayout.LayoutParams(-1, Theme.dp(44));
        al.setMargins(Theme.dp(14), Theme.dp(4), Theme.dp(14), Theme.dp(14));
        g.addView(add, al);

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

    // ------------------------------------------------------------------ yardımcılar

    private static String fmt(int ms) {
        int s = ms / 1000;
        return (s / 60) + ":" + (s % 60 < 10 ? "0" : "") + (s % 60);
    }

    private void section(String s) {
        TextView t = Theme.text(a, s, 13, Theme.TEXT2, true);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = Theme.dp(22);
        lp.bottomMargin = Theme.dp(8);
        lp.leftMargin = Theme.dp(6);
        body.addView(t, lp);
    }

    private LinearLayout group() {
        LinearLayout g = new LinearLayout(a);
        g.setOrientation(LinearLayout.VERTICAL);
        g.setBackground(Theme.rounded(Theme.SURFACE, 26));
        body.addView(g, new LinearLayout.LayoutParams(-1, -2));
        return g;
    }

    private void divider(LinearLayout g) {
        View d = new View(a);
        d.setBackgroundColor(Theme.SURFACE3);
        d.setAlpha(0.6f);
        LinearLayout.LayoutParams dl = new LinearLayout.LayoutParams(-1, Math.max(1, Theme.dp(0.6f)));
        dl.leftMargin = Theme.dp(18);
        dl.rightMargin = Theme.dp(18);
        g.addView(d, dl);
    }

    private void action(LinearLayout g, int icon, String label, String sub, Runnable r) {
        if (g.getChildCount() > 0) divider(g);
        LinearLayout row = new LinearLayout(a);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setMinimumHeight(Theme.dp(58));
        row.setPadding(Theme.dp(18), Theme.dp(8), Theme.dp(14), Theme.dp(8));
        row.setBackground(Theme.ripple(Theme.rounded(Color.TRANSPARENT, 0), 0));
        row.addView(new IconView(a, icon, Theme.ACCENT), new LinearLayout.LayoutParams(Theme.dp(24), Theme.dp(24)));
        LinearLayout tx = new LinearLayout(a);
        tx.setOrientation(LinearLayout.VERTICAL);
        tx.addView(Theme.text(a, label, 16, Theme.TEXT, false));
        if (sub != null && !sub.isEmpty()) {
            TextView s = Theme.text(a, sub, 12, Theme.TEXT3, false);
            s.setSingleLine(true);
            s.setEllipsize(android.text.TextUtils.TruncateAt.MIDDLE);
            tx.addView(s);
        }
        LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(0, -2, 1f);
        tl.leftMargin = Theme.dp(16);
        row.addView(tx, tl);
        row.addView(new IconView(a, IconView.CHEVRON, Theme.TEXT3), new LinearLayout.LayoutParams(Theme.dp(18), Theme.dp(18)));
        row.setOnClickListener(v -> r.run());
        g.addView(row);
    }

    private void info(LinearLayout g, String k, String v) {
        if (g.getChildCount() > 0) divider(g);
        LinearLayout row = new LinearLayout(a);
        row.setPadding(Theme.dp(18), Theme.dp(12), Theme.dp(18), Theme.dp(12));
        TextView kk = Theme.text(a, k, 13, Theme.TEXT3, false);
        row.addView(kk, new LinearLayout.LayoutParams(Theme.dp(78), -2));
        TextView vv = Theme.text(a, v, 14, Theme.TEXT, false);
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
