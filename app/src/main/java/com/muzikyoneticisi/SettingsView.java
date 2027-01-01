package com.muzikyoneticisi;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.List;

/** Ayarlar sekmesi: her ayarın altında animasyonlu bir gösterim ve açıklama yazısı bulunur. */
public final class SettingsView extends FrameLayout {
    public interface Host {
        void reload();
        void recreateUi();
        void refresh();
        void close();
        void applyTemplate();
    }

    static final java.util.Set<String> OPEN = new java.util.HashSet<>();

    private final Activity a;
    private final Host host;
    private final LinearLayout list;
    private ScrollView sv;

    int scrollPos() { return sv.getScrollY(); }
    void restoreScroll(final int y) {
        sv.getViewTreeObserver().addOnPreDrawListener(new android.view.ViewTreeObserver.OnPreDrawListener() {
            int n = 0;
            @Override public boolean onPreDraw() {
                sv.scrollTo(0, y);
                if (++n >= 3 || sv.getScrollY() == y) { sv.getViewTreeObserver().removeOnPreDrawListener(this); }
                return true;
            }
        });
    }

    public SettingsView(Activity a, Host host) {
        super(a);
        this.a = a;
        this.host = host;
        setBackground(Theme.pageBg(a));
        setClickable(true);
        LinearLayout col = new LinearLayout(a);
        col.setOrientation(LinearLayout.VERTICAL);
        LinearLayout bar = new LinearLayout(a);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(Theme.dp(6), Theme.dp(8), Theme.dp(16), Theme.dp(8));
        FrameLayout back = new FrameLayout(a);
        back.setBackground(Theme.rippleCircle(0));
        back.addView(new IconView(a, IconView.BACK, Theme.TEXT), new FrameLayout.LayoutParams(Theme.dp(24), Theme.dp(24), Gravity.CENTER));
        back.setOnClickListener(v -> { OPEN.clear(); host.close(); });
        bar.addView(back, new LinearLayout.LayoutParams(Theme.dp(48), Theme.dp(48)));
        LinearLayout titles = new LinearLayout(a);
        titles.setOrientation(LinearLayout.VERTICAL);
        titles.addView(Theme.text(a, "Ayarlar", 26, Theme.TEXT, true));
        TextView subt = Theme.text(a, "Uygulamayı kendine göre düzenle", 12, Theme.TEXT3, false);
        LinearLayout.LayoutParams sbp = new LinearLayout.LayoutParams(-2, -2);
        sbp.topMargin = Theme.dp(3);
        titles.addView(subt, sbp);
        LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(-2, -2);
        tp.leftMargin = Theme.dp(6);
        bar.addView(titles, tp);
        col.addView(bar, new LinearLayout.LayoutParams(-1, -2));
        sv = new ScrollView(a);
        sv.setOverScrollMode(View.OVER_SCROLL_NEVER);
        list = new LinearLayout(a);
        list.setOrientation(LinearLayout.VERTICAL);
        list.setPadding(Theme.dp(16), Theme.dp(6), Theme.dp(16), Theme.dp(30));
        sv.addView(list);
        col.addView(sv, new LinearLayout.LayoutParams(-1, 0, 1f));
        addView(col, new FrameLayout.LayoutParams(-1, -1));
        build();
    }

    private void build() {
        list.removeAllViews();
        startGroup("Genel");
        langCard();
        startGroup("Görünüm");
        themeCard();
        lbl = new String[]{"Aydınlık", "Karanlık"};
        toggle(DemoView.THEME, Prefs.flag("light", false) ? "Aydınlık mod" : "Karanlık mod", "light", false,
                "Aydınlık ve karanlık mod arasında geçiş yapar. Aydınlık mod gündüz açık havada okumayı kolaylaştırır, karanlık mod geceleri gözü yormaz. Hazır arka plan stili seçiliyse o sıfırlanır.", () -> { Prefs.put("style_idx", "-1"); host.refresh(); });
        photoCard();
        toggle(DemoView.THEME, "Fotoğrafa göre otomatik renk", "bg_auto", true,
                "Kendi fotoğrafını arka plan yaptığında yazı ve simge renklerini fotoğrafa uydurur: fotoğraf açık renkliyse siyah, koyuysa beyaz yazı kullanır; gerekirse okunabilirlik için fotoğrafın üstüne ince bir örtü ekler. Kapalıyken Aydınlık / Karanlık mod seçimin geçerli olur.", host::refresh);
        toggle(DemoView.VIZ, "Arka plan bass titreşimi", "bass_fx", false,
                "Müzikte bas vurdukça arka plandaki fotoğraf sarsılıp yakınlaşır ve uygulamadaki simgeler titrer. Kendi fotoğrafını koyduysan etkisi en güzel görünür. Pil harcamasını artırır.", host::refresh);
        guard = () -> Theme.light ? "AMOLED için önce Karanlık modu aç" : null;
        toggle(DemoView.THEME, "AMOLED siyah (koyu temada)", "amoled", false,
                "Arka planı tam siyah yapar; OLED ekranlarda pil tasarrufu sağlar ve siyahlar derinleşir.", host::refresh);
        startGroup("Dosyalar");
        toggle(DemoView.MUSIC_ONLY, "X-plore düzeni (deneme)", "xplore", false,
                "Klasörler satırın içinde açılır (ağaç görünümü), iki bölme alt alta durur, sağda dikey araç çubuğu çıkar ve mini oynatıcı üst çubuğa gömülür. Kapalıyken eski düzen kullanılır. Değişince arayüz yeniden kurulur.", host::recreateUi);
        toggle(DemoView.MUSIC_ONLY, "Yalnızca müzikleri göster", "music_only", false,
                "Açıkken klasörlerde sadece müzik dosyaları (mp3, flac, wav…) ve klasörler görünür; resim, belge gibi dosyalar gizlenir.", host::reload);
        toggle(DemoView.MUSIC_ONLY, "PDF seçince karşı panel E-Kitap Arşivi olsun", "ebook_auto", true,
                "Bir PDF seçtiğin anda karşı panel otomatik olarak Books/E-Kitap Arşivi klasörünü açar; kopyalama ve taşıma hedefi hazır olur.", null);
        toggle(DemoView.HIDDEN, "Gizli dosyaları göster", "hidden", false,
                "Adı nokta ile başlayan gizli dosya ve klasörleri (.gizli gibi) listeye ekler.", host::reload);
        toggle(DemoView.RENAME, "Etiket kaydedince dosya adı da değişsin", "rename_on_save", false,
                "Etiketi kaydettiğinde dosya adı otomatik “Sanatçı - Şarkı” olarak güncellenir.", null);
        startGroup("Çalma");
        toggle(DemoView.MUSIC_ONLY, "Boşluksuz geçiş", "gapless", true,
                "Bir şarkı bitip diğeri başlarken araya küçük bir sessizlik girmesini engeller. Canlı albüm ve kesintisiz karışımlarda işe yarar, internet gerekmez. Sorun olursa kapat.", null);
        LinearLayout xf = card(DemoView.MUSIC_ONLY, "Çapraz geçiş", valueText(Prefs.geti("xfade", 0) == 0 ? "Kapalı" : Prefs.geti("xfade", 0) + " sn"),
                "Şarkı biterken sesi kısıp sıradakini aynı anda yükseltir. Kaç saniye iç içe geçeceğini seç. Açıkken boşluksuz geçişe gerek kalmaz.");
        LinearLayout xrow = new LinearLayout(a);
        final int[] xv = {0, 2, 3, 5, 8, 12};
        for (final int v : xv) {
            TextView c = Theme.text(a, v == 0 ? "Kapalı" : v + " sn", 13, Theme.TEXT, true);
            c.setGravity(Gravity.CENTER);
            c.setBackground(Theme.rounded(Prefs.geti("xfade", 0) == v ? Theme.ACCENT : Theme.SURFACE3, 16));
            LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(0, Theme.dp(36), 1f);
            cl.rightMargin = Theme.dp(4);
            xrow.addView(c, cl);
            c.setOnClickListener(x -> { Prefs.puti("xfade", v); Player.get(a).refreshNext(); build(); });
        }
        LinearLayout.LayoutParams xl = new LinearLayout.LayoutParams(-1, -2);
        xl.topMargin = Theme.dp(10);
        xf.addView(xrow, xl);
        toggle(DemoView.VIZ, "Oynatıcıda Listeler düğmesi", "player_lists_btn", true,
                "Oynatıcının tuş satırının başında Listeler düğmesi görünür; basınca tüm şarkılar, çalma listeleri, albümler, sanatçılar ve çalma kuyruğuna hızlıca gidersin.", () -> {});
        toggle(DemoView.VIZ, "Albüm kapağı titreşimi", "cover_pulse", true,
                "Kapalıyken albüm kapağı hiç oynamaz, hareketsiz görünür.", BassPulse::refresh);
        LinearLayout sens = card(DemoView.VIZ, "Albüm kapağı bas hassasiyeti", valueText("%" + Prefs.geti("bass_sens", 100)),
                "Bas yükseldikçe albüm kapağı ne kadar titresin. Düşük değer hafif, yüksek değer sert sarsar.");
        LinearLayout row = new LinearLayout(a);
        final int[] vals = {40, 70, 100, 140, 200};
        for (final int v : vals) {
            TextView c = Theme.text(a, "%" + v, 13, Theme.TEXT, true);
            c.setGravity(Gravity.CENTER);
            c.setBackground(Theme.rounded(Prefs.geti("bass_sens", 100) == v ? Theme.ACCENT : Theme.SURFACE3, 16));
            LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(0, Theme.dp(36), 1f);
            cl.rightMargin = Theme.dp(4);
            row.addView(c, cl);
            c.setOnClickListener(x -> { Prefs.puti("bass_sens", v); build(); });
        }
        LinearLayout.LayoutParams rl = new LinearLayout.LayoutParams(-1, -2);
        rl.topMargin = Theme.dp(10);
        sens.addView(row, rl);
        TextView opt = Theme.text(a, "Uyku zamanlayıcısı, çalma hızı, şarkı sözü…", 14, Color.WHITE, true);
        opt.setGravity(Gravity.CENTER);
        opt.setBackground(Theme.rounded(TEAL, 18));
        LinearLayout.LayoutParams ol = new LinearLayout.LayoutParams(-1, Theme.dp(44));
        ol.topMargin = Theme.dp(12);
        sens.addView(opt, ol);
        opt.setOnClickListener(v -> PlayOptions.show(a));
        startGroup("Görselleştirici");
        toggle(DemoView.VIZ, "Görselleştirici hızlandırma (GPU)", "tpl_gpu", true,
                "Açıkken Avee şablonları ekran kartında çizilir; çok daha akıcıdır. Sorun olursa kendiliğinden işlemci çizicisine döner. Değişiklik şablonu yeniden seçince geçerli olur.", null);
        templateCard();
        animCard();
        miniPosCard();
        startGroup("Müzik kütüphanesi");
        blacklistCard();
        toggle(DemoView.MUSIC_ONLY, "Radyoda albüm resmi göster", "radio_art", true,
                "Canlı Radyo'da çalan şarkının albüm resmini internetten bulup çalar ekranında ve bildirimde gösterir. Kapalıyken kanalın kendi simgesi görünür.", null);
        startGroup("Ses kesme");
        cutCard();
        startGroup("Hakkında");
        changelogCard();
    }

    private void blacklistCard() {
        final List<String> bl = Blacklist.list();
        TextView val = Theme.text(a, bl.isEmpty() ? "Yok" : bl.size() + " klasör", 13, Theme.ACCENT, true);
        LinearLayout c = card(DemoView.HIDDEN, "Karaliste klasörleri", val,
                "Eklediğin klasörlerdeki (alt klasörler dahil) müzikler müzik çalarda, kütüphanede ve liste aramasında hiç görünmez. Arama kayıtları, ses kayıtları, zil sesleri gibi klasörleri buraya ekleyebilirsin. Dosyalar silinmez, dosya yöneticisinde yine görünür.");
        c.removeViewAt(1);
        LinearLayout.LayoutParams rl;
        for (final String p : bl) {
            LinearLayout row = new LinearLayout(a);
            row.setGravity(Gravity.CENTER_VERTICAL);
            TextView t = Theme.text(a, p.replace(android.os.Environment.getExternalStorageDirectory().getAbsolutePath(), "Telefon"), 13, Theme.TEXT, false);
            t.setSingleLine(true);
            t.setEllipsize(android.text.TextUtils.TruncateAt.MIDDLE);
            row.addView(t, new LinearLayout.LayoutParams(0, Theme.dp(44), 1f));
            TextView del = pill("Kaldır", 0xFFE5484D, () -> { Blacklist.remove(p); host.refresh(); });
            LinearLayout.LayoutParams dl = new LinearLayout.LayoutParams(Theme.dp(78), Theme.dp(40));
            dl.leftMargin = Theme.dp(8);
            row.addView(del, dl);
            rl = new LinearLayout.LayoutParams(-1, -2);
            rl.topMargin = Theme.dp(6);
            c.addView(row, rl);
        }
        for (final String p : Blacklist.suggestions()) {
            TextView s = pill("＋ " + new java.io.File(p).getName() + " klasörünü ekle", Theme.SURFACE3, () -> { Blacklist.add(p); host.refresh(); });
            rl = new LinearLayout.LayoutParams(-1, Theme.dp(40));
            rl.topMargin = Theme.dp(8);
            c.addView(s, rl);
        }
        TextView add = pill("Klasör seç ve karalisteye ekle", TEAL, () -> {
            Intent in = new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE);
            a.startActivityForResult(in, 7703);
        });
        rl = new LinearLayout.LayoutParams(-1, Theme.dp(44));
        rl.topMargin = Theme.dp(12);
        c.addView(add, rl);
    }

    private void templateCard() {
        final List<String> all = Templates.list(a);
        final String cur = Templates.selected(a);
        TextView val = Theme.text(a, cur.isEmpty() ? "Kapalı" : cur, 13, Theme.ACCENT, true);
        val.setSingleLine(true);
        val.setEllipsize(android.text.TextUtils.TruncateAt.END);
        val.setMaxWidth(Theme.dp(150));
        LinearLayout c = card(DemoView.VIZ, "Görselleştirici şablonları", val,
                "Avee Player’ın .viz şablonlarını (.viz veya .viz.zip) uygulamaya ekleyip çalarda müzikle çalıştırır. Dosyayı buradan ya da dosya yöneticisinde dosyaya uzun basıp ekleyebilirsin. Seçtiğin şablon albüm kutusunda ve albüm resmine dokununca tam ekranda oynar. Şablonlar telefonda yavaş çalışabilir; pil harcar.");
        c.removeViewAt(1);
        LinearLayout box = new LinearLayout(a);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setBackground(Theme.rounded(Theme.SURFACE2, 16));
        box.setClipToOutline(true);
        for (int i = -1; i < all.size(); i++) {
            final String nm = i < 0 ? "" : all.get(i);
            boolean on = nm.equals(cur);
            LinearLayout row = new LinearLayout(a);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(Theme.dp(16), 0, Theme.dp(8), 0);
            row.setBackground(Theme.rippleCircle(0));
            TextView ck = Theme.text(a, on ? "✓" : "", 16, TEAL, true);
            row.addView(ck, new LinearLayout.LayoutParams(Theme.dp(24), -2));
            TextView t = Theme.text(a, i < 0 ? "Kapalı" : nm, 15, on ? TEAL : Theme.TEXT, on);
            t.setSingleLine(true);
            t.setEllipsize(android.text.TextUtils.TruncateAt.END);
            row.addView(t, new LinearLayout.LayoutParams(0, -2, 1f));
            row.setOnClickListener(v -> { Templates.select(nm); host.applyTemplate(); host.refresh(); });
            if (i >= 0) {
                TextView del = Theme.text(a, "Sil", 13, 0xFFE5484D, true);
                del.setGravity(Gravity.CENTER);
                del.setBackground(Theme.rippleCircle(0));
                del.setOnClickListener(v -> Sheet.confirm(a, "Şablonu sil", "“" + nm + "” silinsin mi?", "Sil", true, () -> { Templates.remove(a, nm); host.applyTemplate(); host.refresh(); }));
                row.addView(del, new LinearLayout.LayoutParams(Theme.dp(56), Theme.dp(48)));
            }
            box.addView(row, new LinearLayout.LayoutParams(-1, Theme.dp(48)));
            View sep = new View(a);
            sep.setBackgroundColor((Theme.SURFACE3 & 0x00FFFFFF) | 0x80000000);
            box.addView(sep, new LinearLayout.LayoutParams(-1, 1));
        }
        TextView add = Theme.text(a, "+  Şablon ekle (.viz)", 15, TEAL, true);
        add.setGravity(Gravity.CENTER_VERTICAL);
        add.setPadding(Theme.dp(16), 0, Theme.dp(16), 0);
        add.setBackground(Theme.rippleCircle(0));
        add.setOnClickListener(v -> {
            Intent in = new Intent(Intent.ACTION_GET_CONTENT);
            in.setType("*/*");
            a.startActivityForResult(Intent.createChooser(in, "Avee Player şablonu"), 7702);
        });
        box.addView(add, new LinearLayout.LayoutParams(-1, Theme.dp(48)));
        LinearLayout.LayoutParams bl = new LinearLayout.LayoutParams(-1, -2);
        bl.topMargin = Theme.dp(12);
        c.addView(box, bl);
    }

    private String currentLangLabel() {
        String l = Prefs.get("lang", "auto");
        return l.equals("auto") ? "Otomatik · " + I18n.nameOf(I18n.lang()) : I18n.nameOf(l);
    }

    private static final int TEAL = 0xFF62D2CF;
    private LinearLayout curGroup;

    private void startGroup() { startGroup(null); }

    /** Başlıklı grup: küçük renkli başlık + ince çerçeveli yuvarlak kart. */
    private void startGroup(String label) {
        if (label != null) {
            LinearLayout h = new LinearLayout(a);
            h.setGravity(Gravity.CENTER_VERTICAL);
            View bar = new View(a);
            bar.setBackground(Theme.rounded(Theme.ACCENT, 2));
            h.addView(bar, new LinearLayout.LayoutParams(Theme.dp(3), Theme.dp(12)));
            TextView t = Theme.text(a, label.toUpperCase(java.util.Locale.ROOT), 11, Theme.ACCENT, true);
            t.setLetterSpacing(0.12f);
            LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(-2, -2);
            tl.leftMargin = Theme.dp(8);
            h.addView(t, tl);
            LinearLayout.LayoutParams hl = new LinearLayout.LayoutParams(-1, -2);
            hl.leftMargin = Theme.dp(10); hl.topMargin = Theme.dp(10); hl.bottomMargin = Theme.dp(8);
            list.addView(h, hl);
        }
        curGroup = new LinearLayout(a);
        curGroup.setOrientation(LinearLayout.VERTICAL);
        curGroup.setBackground(Theme.outline(Theme.SURFACE, (Theme.SURFACE3 & 0x00FFFFFF) | 0x99000000, 26));
        curGroup.setClipToOutline(true);
        curGroup.setElevation(Theme.dp(2));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.bottomMargin = Theme.dp(10);
        list.addView(curGroup, lp);
    }

    private static int iconOf(int demo) {
        switch (demo) {
            case DemoView.LANG: return IconView.GLOBE;
            case DemoView.THEME: return IconView.STAR;
            case DemoView.MUSIC_ONLY: return IconView.NOTE;
            case DemoView.HIDDEN: return IconView.EYE;
            case DemoView.RENAME: return IconView.EDIT;
            case DemoView.VIZ: return IconView.EQ;
            default: return IconView.PLAY;
        }
    }

    private static int colorOf(int demo) {
        switch (demo) {
            case DemoView.LANG: return TEAL;
            case DemoView.THEME: return 0xFFF6C344;
            case DemoView.MUSIC_ONLY: return 0xFF5DD39E;
            case DemoView.HIDDEN: return 0xFF7FA6F8;
            case DemoView.RENAME: return 0xFFF0883E;
            case DemoView.VIZ: return 0xFFB07CFF;
            default: return 0xFFFF6B8B;
        }
    }

    /** Ayar satırı (simge, başlık, sağ taraf) + dokununca açılan animasyon/açıklama gövdesi. Dönen gövdenin 0. çocuğu boş yer tutucudur. */
    private LinearLayout card(int demo, String title, View right, String desc) {
        boolean isSwitch = "sw".equals(right.getTag());
        if (curGroup.getChildCount() > 0) {
            View div = new View(a);
            div.setBackgroundColor(Theme.SURFACE3);
            div.setAlpha(0.6f);
            LinearLayout.LayoutParams dl = new LinearLayout.LayoutParams(-1, Math.max(1, Theme.dp(0.6f)));
            dl.leftMargin = Theme.dp(72);
            dl.rightMargin = Theme.dp(18);
            curGroup.addView(div, dl);
        }
        LinearLayout item = new LinearLayout(a);
        item.setOrientation(LinearLayout.VERTICAL);
        LinearLayout row = new LinearLayout(a);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setMinimumHeight(Theme.dp(64));
        row.setPadding(Theme.dp(18), Theme.dp(8), Theme.dp(18), Theme.dp(8));
        row.setBackground(Theme.ripple(Theme.rounded(Color.TRANSPARENT, 0), 0));
        FrameLayout tile = new FrameLayout(a);
        int tc = colorOf(demo);
        android.graphics.drawable.GradientDrawable tg = new android.graphics.drawable.GradientDrawable(
                android.graphics.drawable.GradientDrawable.Orientation.TL_BR, new int[]{tc, Color.rgb((int) (Color.red(tc) * 0.62f), (int) (Color.green(tc) * 0.62f), (int) (Color.blue(tc) * 0.62f))});
        tg.setCornerRadius(Theme.dp(12));
        tile.setBackground(tg);
        tile.addView(new IconView(a, iconOf(demo), Color.WHITE), new FrameLayout.LayoutParams(Theme.dp(21), Theme.dp(21), Gravity.CENTER));
        row.addView(tile, new LinearLayout.LayoutParams(Theme.dp(38), Theme.dp(38)));
        TextView t = Theme.text(a, title, 16, Theme.TEXT, false);
        LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(0, -2, 1f);
        tl.leftMargin = Theme.dp(16);
        tl.rightMargin = Theme.dp(8);
        row.addView(t, tl);
        row.addView(right, new LinearLayout.LayoutParams(-2, -2));
        final View chev;
        if (!isSwitch) {
            chev = new IconView(a, IconView.CHEVRON, Theme.TEXT3);
            LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(Theme.dp(18), Theme.dp(18));
            cl.leftMargin = Theme.dp(4);
            row.addView(chev, cl);
        } else chev = null;
        item.addView(row, new LinearLayout.LayoutParams(-1, -2));
        final LinearLayout body = new LinearLayout(a);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(Theme.dp(18), 0, Theme.dp(18), Theme.dp(16));
        body.setVisibility(View.GONE);
        body.addView(new View(a), new LinearLayout.LayoutParams(0, 0));
        LinearLayout.LayoutParams dp = new LinearLayout.LayoutParams(-1, Theme.dp(128));
        body.addView(new DemoView(a, demo), dp);
        TextView d = Theme.text(a, desc, 13, Theme.TEXT2, false);
        d.setLineSpacing(Theme.dp(2), 1f);
        LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(-1, -2);
        tp.topMargin = Theme.dp(12);
        body.addView(d, tp);
        item.addView(body, new LinearLayout.LayoutParams(-1, -2));
        if (!isSwitch && OPEN.contains(title)) {
            body.setVisibility(View.VISIBLE);
            if (chev != null) chev.setRotation(90f);
        }
        row.setOnClickListener(v -> {
            boolean open = body.getVisibility() != View.VISIBLE;
            if (open) OPEN.add(title); else OPEN.remove(title);
            body.setVisibility(open ? View.VISIBLE : View.GONE);
            if (chev != null) chev.animate().rotation(open ? 90f : 0f).setDuration(Anim.dur(160)).start();
            if (open) Anim.enter(body, Anim.TOP, Theme.dp(16));
        });
        curGroup.addView(item, new LinearLayout.LayoutParams(-1, -2));
        return body;
    }

    private String[] lbl;
    private java.util.function.Supplier<String> guard;

    private void toggle(int demo, String title, String key, boolean def, String desc, Runnable after) {
        final String[] labels = lbl;
        lbl = null;
        final java.util.function.Supplier<String> gd = guard;
        guard = null;
        LinearLayout sw = new LinearLayout(a);
        sw.setTag("sw");
        sw.setGravity(Gravity.CENTER_VERTICAL);
        TextView st = Theme.text(a, "", 12, Theme.TEXT3, false);
        LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(-2, -2);
        sp.rightMargin = Theme.dp(10);
        sw.addView(st, sp);
        FrameLayout track = new FrameLayout(a);
        View knob = new View(a);
        track.addView(knob, new FrameLayout.LayoutParams(Theme.dp(22), Theme.dp(22), Gravity.CENTER_VERTICAL | Gravity.START));
        sw.addView(track, new LinearLayout.LayoutParams(Theme.dp(52), Theme.dp(30)));
        Runnable paint = () -> {
            boolean on = Prefs.flag(key, def);
            track.setBackground(Theme.rounded(on ? TEAL : Theme.SURFACE3, 15));
            android.graphics.drawable.GradientDrawable kd = Theme.rounded(Color.WHITE, 11);
            if (!on) kd.setStroke(Theme.dp(1.5f), Theme.TEXT3);
            knob.setBackground(kd);
            st.setText(labels != null ? (on ? labels[0] : labels[1]) : (on ? "Açık" : "Kapalı"));
            st.setTextColor(on ? TEAL : Theme.TEXT3);
            knob.animate().translationX(on ? Theme.dp(27) : Theme.dp(4)).setDuration(Anim.dur(150)).start();
        };
        paint.run();
        card(demo, title, sw, desc);
        sw.setOnClickListener(v -> {
            String block = gd == null ? null : gd.get();
            if (block != null && !Prefs.flag(key, def)) { Utils.toast(a, block); return; }
            Prefs.putFlag(key, !Prefs.flag(key, def));
            paint.run();
            if (after != null) after.run();
        });
    }

    private TextView valueText(String v) {
        TextView x = Theme.text(a, v, 14, Theme.TEXT3, false);
        x.setSingleLine(true);
        x.setEllipsize(android.text.TextUtils.TruncateAt.END);
        x.setMaxWidth(Theme.dp(150));
        return x;
    }

    private void langCard() {
        LinearLayout body = card(DemoView.LANG, "Dil", valueText(currentLangLabel()),
                "Uygulama 100’ü aşkın dile çevrilir. “Otomatik” telefonunun dilini kullanır. Çeviriler internetten bir kez alınır ve cihaza kaydedilir; sonra internetsiz de görünür. Dosya ve şarkı adların hiç değişmez.");
        TextView btn = Theme.text(a, "Dil seç…", 14, Color.WHITE, true);
        btn.setGravity(Gravity.CENTER);
        btn.setBackground(Theme.rounded(TEAL, 18));
        LinearLayout.LayoutParams bl = new LinearLayout.LayoutParams(-1, Theme.dp(44));
        bl.topMargin = Theme.dp(12);
        body.addView(btn, bl);
        btn.setOnClickListener(v -> pickLanguage());
    }


    private int gi(String k, int def) { try { return Integer.parseInt(Prefs.get(k, "" + def)); } catch (Exception e) { return def; } }

    private void setI(String k, int v) { Prefs.put(k, "" + v); }

    private TextView subTitle(LinearLayout body, String s) {
        TextView t = Theme.text(a, s, 13, Theme.TEXT2, true);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = Theme.dp(16);
        lp.bottomMargin = Theme.dp(8);
        body.addView(t, lp);
        return t;
    }

    /** Yatay kaydırmalı renk örnekleri. kind 0: arka plan stili, 1: vurgu rengi. */
    private void swatches(LinearLayout body, int kind) {
        HorizontalScrollView hs = new HorizontalScrollView(a);
        hs.setHorizontalScrollBarEnabled(false);
        LinearLayout row = new LinearLayout(a);
        Object[][] items = kind == 0 ? ThemePresets.STYLES : ThemePresets.ACCENTS;
        String key = kind == 0 ? "style_idx" : "accent_idx";
        int sel = gi(key, -1);
        for (int i = 0; i < items.length; i++) {
            final int idx = i;
            LinearLayout cell = new LinearLayout(a);
            cell.setOrientation(LinearLayout.VERTICAL);
            cell.setGravity(Gravity.CENTER_HORIZONTAL);
            FrameLayout sw = new FrameLayout(a);
            int c1 = (Integer) items[i][1];
            android.graphics.drawable.GradientDrawable g = kind == 0 ? Theme.rounded(c1, 14) : Theme.circle(c1);
            g.setStroke(Theme.dp(sel == i ? 3 : 1), sel == i ? Theme.ACCENT : Theme.SURFACE3);
            sw.setBackground(g);
            if (kind == 0) {
                View bar = new View(a);
                bar.setBackground(Theme.rounded((Integer) STYLE_BAR(i), 4));
                sw.addView(bar, new FrameLayout.LayoutParams(Theme.dp(34), Theme.dp(8), Gravity.CENTER));
            } else {
                View dot = new View(a);
                dot.setBackground(Theme.circle((Integer) items[i][2]));
                sw.addView(dot, new FrameLayout.LayoutParams(Theme.dp(14), Theme.dp(14), Gravity.CENTER));
            }
            cell.addView(sw, new LinearLayout.LayoutParams(Theme.dp(kind == 0 ? 54 : 44), Theme.dp(kind == 0 ? 54 : 44)));
            TextView n = Theme.text(a, (String) items[i][0], 10, sel == i ? Theme.ACCENT : Theme.TEXT3, false);
            n.setSingleLine(true);
            n.setGravity(Gravity.CENTER);
            LinearLayout.LayoutParams nl = new LinearLayout.LayoutParams(Theme.dp(60), -2);
            nl.topMargin = Theme.dp(4);
            cell.addView(n, nl);
            cell.setOnClickListener(v -> {
                setI(key, idx);
                if (kind == 1) setI("accent_hue", -1);
                sw.animate().scaleX(1.3f).scaleY(1.3f).setDuration(110).withEndAction(() ->
                        sw.animate().scaleX(1f).scaleY(1f).setDuration(110).withEndAction(host::refresh).start()).start();
            });
            LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(Theme.dp(62), -2);
            row.addView(cell, cl);
        }
        hs.addView(row);
        body.addView(hs, new LinearLayout.LayoutParams(-1, -2));
    }

    private static int STYLE_BAR(int i) {
        return ((Integer) ThemePresets.STYLES[i][2]) == 1 ? 0xFF8A90A3 : 0xFF5D6378;
    }

    /** Değeri bırakınca uygulanan kaydırıcı. */
    private void slider(LinearLayout body, String title, String key, int min, int max, int def, String unit, boolean recreate) {
        slider(body, title, key, min, max, def, unit, recreate, null, null);
    }

    private void slider(LinearLayout body, String title, String key, int min, int max, int def, String unit, boolean recreate, String explain, String kind) {
        int cur = Math.max(min, Math.min(max, gi(key, def)));
        LinearLayout head = new LinearLayout(a);
        head.setGravity(Gravity.CENTER_VERTICAL);
        TextView t = Theme.text(a, title, 14, Theme.TEXT, false);
        head.addView(t, new LinearLayout.LayoutParams(0, -2, 1f));
        TextView v = Theme.text(a, cur + unit, 13, Theme.ACCENT, true);
        head.addView(v, new LinearLayout.LayoutParams(-2, -2));
        LinearLayout.LayoutParams hl = new LinearLayout.LayoutParams(-1, -2);
        hl.topMargin = Theme.dp(14);
        body.addView(head, hl);
        final java.util.function.IntConsumer upd = kind == null ? null : buildPreview(body, kind, explain);
        android.widget.SeekBar sb = new android.widget.SeekBar(a);
        sb.setMax(max - min);
        sb.setProgress(cur - min);
        sb.setProgressTintList(android.content.res.ColorStateList.valueOf(Theme.ACCENT));
        sb.setThumbTintList(android.content.res.ColorStateList.valueOf(Theme.ACCENT));
        if (upd != null) upd.accept(cur);
        sb.setOnSeekBarChangeListener(new android.widget.SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(android.widget.SeekBar s, int p, boolean user) { v.setText((p + min) + unit); if (upd != null) upd.accept(p + min); }
            @Override public void onStartTrackingTouch(android.widget.SeekBar s) { }
            @Override public void onStopTrackingTouch(android.widget.SeekBar s) {
                setI(key, s.getProgress() + min);
                PhotoBg.invalidate();
                if (recreate) host.refresh();
            }
        });
        body.addView(sb, new LinearLayout.LayoutParams(-1, Theme.dp(34)));
    }


    private static GradientDrawable sceneBg() {
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TL_BR, new int[]{0xFF2B5876, 0xFFFF7E5F, 0xFFFEB47B});
        g.setCornerRadius(Theme.dp(14));
        return g;
    }

    /** Ayarın ne işe yaradığını anlatan yazı + kaydırırken canlı değişen örnek kutu. */
    private java.util.function.IntConsumer buildPreview(LinearLayout body, String kind, String explain) {
        TextView ex = Theme.text(a, explain, 12, Theme.TEXT2, false);
        ex.setLineSpacing(Theme.dp(2), 1f);
        LinearLayout.LayoutParams el = new LinearLayout.LayoutParams(-1, -2);
        el.topMargin = Theme.dp(6);
        body.addView(ex, el);
        final FrameLayout box = new FrameLayout(a);
        box.setBackground(sceneBg());
        box.setClipToOutline(true);
        LinearLayout.LayoutParams bl = new LinearLayout.LayoutParams(-1, Theme.dp(96));
        bl.topMargin = Theme.dp(8);
        bl.bottomMargin = Theme.dp(2);
        body.addView(box, bl);
        final TextView label = Theme.text(a, "", 12, 0xFF1B1D22, true);
        label.setGravity(Gravity.CENTER);
        switch (kind) {
            case "radius": {
                label.setText("Kart · düğme · pencere");
                label.setTextColor(0xFF1B1D22);
                box.addView(label, new FrameLayout.LayoutParams(Theme.dp(190), Theme.dp(54), Gravity.CENTER));
                return v -> { GradientDrawable g = new GradientDrawable(); g.setColor(0xF2FFFFFF); g.setCornerRadius(Theme.dp(27) * v / 200f); label.setBackground(g); };
            }
            case "font": {
                label.setText("Örnek Şarkı Adı\nSanatçı");
                label.setGravity(Gravity.CENTER);
                label.setTextColor(0xFFFFFFFF);
                box.addView(label, new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER));
                return v -> label.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 16f * v / 100f);
            }
            case "density": {
                final LinearLayout col = new LinearLayout(a);
                col.setOrientation(LinearLayout.VERTICAL);
                col.setGravity(Gravity.CENTER);
                final TextView[] rows = new TextView[3];
                for (int i = 0; i < 3; i++) {
                    rows[i] = Theme.text(a, "Dosya satırı " + (i + 1), 12, 0xFF1B1D22, true);
                    GradientDrawable g = new GradientDrawable(); g.setColor(0xE6FFFFFF); g.setCornerRadius(Theme.dp(8));
                    rows[i].setBackground(g);
                    rows[i].setGravity(Gravity.CENTER_VERTICAL);
                    LinearLayout.LayoutParams rl = new LinearLayout.LayoutParams(Theme.dp(190), -2);
                    rl.topMargin = Theme.dp(2);
                    col.addView(rows[i], rl);
                }
                box.addView(col, new FrameLayout.LayoutParams(-1, -1));
                return v -> { int pd = Math.round(Theme.dp(7) * v / 100f); for (TextView r : rows) r.setPadding(Theme.dp(12), pd, Theme.dp(12), pd); };
            }
            case "bg_alpha": {
                label.setText("Fotoğraf");
                final View cover = new View(a);
                box.addView(cover, new FrameLayout.LayoutParams(-1, -1));
                label.setTextColor(Theme.TEXT);
                label.setText("Uygulama ekranı");
                box.addView(label, new FrameLayout.LayoutParams(-1, -1));
                return v -> cover.setBackgroundColor((Theme.BG & 0x00FFFFFF) | ((255 - v * 255 / 100) << 24));
            }
            case "card_alpha": {
                label.setText("Panel");
                label.setTextColor(Theme.TEXT);
                box.addView(label, new FrameLayout.LayoutParams(Theme.dp(190), Theme.dp(54), Gravity.CENTER));
                return v -> { GradientDrawable g = new GradientDrawable(); g.setColor((Theme.SURFACE2 & 0x00FFFFFF) | ((v * 255 / 100) << 24)); g.setCornerRadius(Theme.dp(14)); label.setBackground(g); };
            }
            case "bg_dim": {
                final View cover = new View(a);
                box.addView(cover, new FrameLayout.LayoutParams(-1, -1));
                return v -> cover.setBackgroundColor(Math.min(220, v * 255 / 100) << 24);
            }
            case "bg_blur": {
                final View pic = new View(a);
                GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, new int[]{0xFFFFFFFF, 0xFF111111, 0xFFFFFFFF, 0xFF111111, 0xFFFFFFFF});
                pic.setBackground(g);
                box.addView(pic, new FrameLayout.LayoutParams(-1, -1));
                return v -> { if (android.os.Build.VERSION.SDK_INT >= 31 && v > 0) pic.setRenderEffect(android.graphics.RenderEffect.createBlurEffect(v * 2.5f, v * 2.5f, android.graphics.Shader.TileMode.CLAMP)); else if (android.os.Build.VERSION.SDK_INT >= 31) pic.setRenderEffect(null); pic.setAlpha(1f - Math.min(0.5f, v / 40f)); };
            }
            case "bg_sat": {
                return v -> {
                    android.graphics.ColorMatrix cm = new android.graphics.ColorMatrix();
                    cm.setSaturation(v / 100f);
                    android.graphics.Paint pt = new android.graphics.Paint();
                    pt.setColorFilter(new android.graphics.ColorMatrixColorFilter(cm));
                    box.setLayerType(View.LAYER_TYPE_HARDWARE, pt);
                };
            }
            case "bg_hue": {
                final View cover = new View(a);
                box.addView(cover, new FrameLayout.LayoutParams(-1, -1));
                return v -> cover.setBackgroundColor(Color.HSVToColor(110, new float[]{v, 0.85f, 0.95f}));
            }
            default: { // accent_hue
                label.setText("Düğme · vurgu");
                label.setTextColor(0xFFFFFFFF);
                box.addView(label, new FrameLayout.LayoutParams(Theme.dp(170), Theme.dp(44), Gravity.CENTER));
                return v -> { GradientDrawable g = new GradientDrawable(); g.setColor(Color.HSVToColor(new float[]{v, 0.62f, 1f})); g.setCornerRadius(Theme.dp(22)); label.setBackground(g); };
            }
        }
    }

    private TextView pill(String s, int color, Runnable r) {
        TextView b = Theme.text(a, s, 14, Color.WHITE, true);
        b.setGravity(Gravity.CENTER);
        b.setBackground(Theme.rounded(color, 18));
        b.setOnClickListener(v -> r.run());
        return b;
    }

    private void themeCard() {
        int st = gi("style_idx", -1), ac = gi("accent_idx", -1);
        String cur = (st >= 0 ? (String) ThemePresets.STYLES[st][0] : "Varsayılan") + (ac >= 0 ? " · " + ThemePresets.ACCENTS[ac][0] : "");
        LinearLayout body = card(DemoView.THEME, "Tema", valueText(cur), "");
        body.removeAllViews();
        body.addView(new View(a), new LinearLayout.LayoutParams(0, 0));
        TextView info = Theme.text(a, ThemePresets.total() + " hazır tema: bir arka plan + bir vurgu rengi seç, birleşimleri sen yap. Kaydırarak hepsine bak.", 13, Theme.TEXT2, false);
        info.setLineSpacing(Theme.dp(2), 1f);
        body.addView(info);
        subTitle(body, "Arka plan stili (" + ThemePresets.styleCount() + ")");
        swatches(body, 0);
        subTitle(body, "Vurgu rengi (" + ThemePresets.accentCount() + ")");
        swatches(body, 1);
        slider(body, "Özel vurgu rengi (hue)", "accent_hue", 0, 360, 0, "°", true, "Düğmelerin, seçili öğelerin ve çubukların ana rengini tek tek değil, renk çemberindeki yerine göre seçersin. Bıraktığında bütün uygulamaya uygulanır.", "accent");
        subTitle(body, "Görünüm");
        slider(body, "Köşe yuvarlaklığı", "ui_radius", 0, 200, 100, "%", true, "Kartların, düğmelerin, listelerin ve pencerelerin köşelerini yuvarlar. Sola sürükleyince keskin köşeli, sağa sürükleyince hap gibi yuvarlak olur.", "radius");
        slider(body, "Yazı boyutu", "ui_font", 80, 140, 100, "%", true, "Uygulamadaki bütün yazıları (şarkı adları, menüler, ayarlar) büyütür ya da küçültür. Gözün zorlanıyorsa büyüt.", "font");
        slider(body, "Liste satır aralığı", "ui_density", 60, 160, 100, "%", true, "Dosya listesindeki satırların yüksekliği. Küçültünce ekrana daha çok dosya sığar, büyütünce parmakla dokunması kolaylaşır.", "density");
        slider(body, "Bass titreşim şiddeti", "bass_fx_amt", 0, 200, 100, "%", false);
        LinearLayout.LayoutParams rl = new LinearLayout.LayoutParams(-1, Theme.dp(44));
        rl.topMargin = Theme.dp(18);
        body.addView(pill("Temayı sıfırla", Theme.SURFACE3, () -> {
            for (String k : new String[]{"style_idx", "accent_idx", "accent_hue", "ui_radius", "ui_font", "ui_density"}) Prefs.put(k, "-1");
            setI("ui_radius", 100); setI("ui_font", 100); setI("ui_density", 100);
            host.refresh();
        }), rl);
    }

    private void photoCard() {
        LinearLayout body = card(DemoView.THEME, "Kendi fotoğrafın", valueText(PhotoBg.enabled(a) ? "Açık" : "Kapalı"), "");
        body.removeAllViews();
        body.addView(new View(a), new LinearLayout.LayoutParams(0, 0));
        TextView info = Theme.text(a, "Telefonundan bir fotoğrafı uygulamanın arka planı yap. Görünürlük, bulanıklık, karartma, siyah-beyaz ve renk tonuyla kişiselleştir. Paneller yarı saydam kalır, yazılar okunur.", 13, Theme.TEXT2, false);
        info.setLineSpacing(Theme.dp(2), 1f);
        body.addView(info);
        LinearLayout btns = new LinearLayout(a);
        TextView pick = pill(PhotoBg.file(a).exists() ? "Fotoğrafı değiştir" : "Fotoğraf seç", TEAL, () -> {
            Intent i = new Intent(Intent.ACTION_GET_CONTENT);
            i.setType("image/*");
            a.startActivityForResult(Intent.createChooser(i, "Arka plan fotoğrafı"), 7701);
        });
        btns.addView(pick, new LinearLayout.LayoutParams(0, Theme.dp(44), 1f));
        if (PhotoBg.file(a).exists()) {
            boolean on = PhotoBg.enabled(a);
            TextView sw = pill(on ? "Kapat" : "Aç", Theme.SURFACE3, () -> { Prefs.putFlag("bg_on", !PhotoBg.enabled(a)); PhotoBg.invalidate(); host.refresh(); });
            LinearLayout.LayoutParams sl = new LinearLayout.LayoutParams(Theme.dp(80), Theme.dp(44));
            sl.leftMargin = Theme.dp(8);
            btns.addView(sw, sl);
            TextView rm = pill("Sil", 0xFFE5484D, () -> { PhotoBg.remove(a); host.refresh(); });
            LinearLayout.LayoutParams ml = new LinearLayout.LayoutParams(Theme.dp(64), Theme.dp(44));
            ml.leftMargin = Theme.dp(8);
            btns.addView(rm, ml);
        }
        LinearLayout.LayoutParams bl = new LinearLayout.LayoutParams(-1, -2);
        bl.topMargin = Theme.dp(14);
        body.addView(btns, bl);
        if (!PhotoBg.file(a).exists()) return;
        slider(body, "Fotoğraf görünürlüğü (şeffaflık)", "bg_alpha", 5, 100, 55, "%", true, "Seçtiğin fotoğrafın arka planda ne kadar belirgin görüneceğini ayarlar. Düşük değerde silik, yüksekte net görünür.", "bg_alpha");
        slider(body, "Karartma", "bg_dim", 0, 80, 38, "%", true, "Fotoğrafın üstüne siyah bir tül çeker. Parlak fotoğraflarda yazıların okunmasını kolaylaştırır.", "bg_dim");
        slider(body, "Bulanıklık", "bg_blur", 0, 20, 0, "", true, "Fotoğrafı flulaştırır, detaylar kaybolur ve arkada sadece renkler kalır. Listeler daha rahat okunur.", "bg_blur");
        slider(body, "Renk canlılığı", "bg_sat", 0, 200, 100, "%", true, "Fotoğrafın renklerini soldurur (sola) ya da çok canlı yapar (sağa). Tam sola siyah-beyaz olur.", "bg_sat");
        slider(body, "Panel opaklığı", "card_alpha", 30, 100, 86, "%", true, "Listelerin, kartların ve ayar satırlarının arkasındaki panelin ne kadar dolu olduğunu belirler. Düşükse fotoğraf panellerin arkasından görünür.", "card_alpha");
        slider(body, "Fotoğraf renk tonu filtresi", "bg_hue", 0, 360, 0, "°", true, "Fotoğrafın üstüne seçtiğin renkten yarı saydam bir filtre koyar; fotoğrafı temanın rengine uydurur.", "bg_hue");
        LinearLayout row = new LinearLayout(a);
        TextView gray = pill(Prefs.flag("bg_gray", false) ? "Siyah-beyaz: Açık" : "Siyah-beyaz: Kapalı", Prefs.flag("bg_gray", false) ? TEAL : Theme.SURFACE3,
                () -> { Prefs.putFlag("bg_gray", !Prefs.flag("bg_gray", false)); PhotoBg.invalidate(); host.refresh(); });
        row.addView(gray, new LinearLayout.LayoutParams(0, Theme.dp(44), 1f));
        TextView tintOff = pill("Filtreyi kaldır", Theme.SURFACE3, () -> { Prefs.put("bg_hue", "-1"); PhotoBg.invalidate(); host.refresh(); });
        LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(0, Theme.dp(44), 1f);
        tl.leftMargin = Theme.dp(8);
        row.addView(tintOff, tl);
        LinearLayout.LayoutParams gl = new LinearLayout.LayoutParams(-1, -2);
        gl.topMargin = Theme.dp(18);
        body.addView(row, gl);
    }

    private void cutCard() {
        toggleSimple("Kesince otomatik adlandır", "cut_autoname", true);
    }

    private void toggleSimple(String title, String key, boolean def) {
        toggle(DemoView.RENAME, title, key, def, "Ses keserken kesit hemen “Ad (kesit 0:30-1:00)” diye kaydedilir. Kapalıyken kesmeden önce adını sorar. Kesitten sonra paylaşabilirsin.", null);
    }

    private void changelogCard() {
        TextView hint = Theme.text(a, "Açmak için dokun", 13, Theme.TEXT3, false);
        LinearLayout body = card(DemoView.RENAME, "Güncelleme notları", hint, "");
        body.removeAllViews();
        body.addView(new View(a), new LinearLayout.LayoutParams(0, 0));
        for (String[] e : Changelog.ENTRIES) {
            TextView h = Theme.text(a, e[0], 15, Theme.ACCENT, true);
            LinearLayout.LayoutParams hl = new LinearLayout.LayoutParams(-1, -2);
            hl.topMargin = Theme.dp(14);
            body.addView(h, hl);
            for (String line : e[1].split("\n")) {
                TextView t = Theme.text(a, "•  " + line, 13, Theme.TEXT2, false);
                t.setLineSpacing(Theme.dp(2), 1f);
                LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(-1, -2);
                tl.topMargin = Theme.dp(7);
                body.addView(t, tl);
            }
        }
    }

    private static final String[][] MINI_MODES = {
            {"top", "Üstte"}, {"bottom", "Altta"}, {"card", "Yüzen kart"}, {"bubble", "Balon"}};

    /** Küçük telefon krokisi: mini çaların o konumdaki yerini gösterir. */
    private final class MiniPreview extends View {
        private final int mode;
        private boolean sel;
        private final android.graphics.Paint p = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        MiniPreview(android.content.Context c, int mode) { super(c); this.mode = mode; }
        void setSel(boolean s) { sel = s; invalidate(); }
        @Override protected void onDraw(android.graphics.Canvas c) {
            float W = getWidth(), H = getHeight(), pad = Theme.dp(3);
            android.graphics.RectF r = new android.graphics.RectF(pad, pad, W - pad, H - pad);
            p.setStyle(android.graphics.Paint.Style.FILL);
            p.setColor(Theme.SURFACE2);
            c.drawRoundRect(r, Theme.dp(10), Theme.dp(10), p);
            p.setStyle(android.graphics.Paint.Style.STROKE);
            p.setStrokeWidth(Theme.dp(sel ? 2.5f : 1.2f));
            p.setColor(sel ? TEAL : Theme.SURFACE3);
            c.drawRoundRect(r, Theme.dp(10), Theme.dp(10), p);
            p.setStyle(android.graphics.Paint.Style.FILL);
            float ix = r.left + Theme.dp(6), iw = r.width() - Theme.dp(6) * 2 - Theme.dp(9);
            // yan panel şeridi
            p.setColor(Theme.SURFACE3);
            c.drawRoundRect(r.right - Theme.dp(12), r.top + Theme.dp(6), r.right - Theme.dp(5), r.bottom - Theme.dp(6), Theme.dp(2), Theme.dp(2), p);
            // liste satırları
            float top = r.top + Theme.dp(8), bot = r.bottom - Theme.dp(8);
            if (mode == 0) top += Theme.dp(15);
            if (mode == 1) bot -= Theme.dp(15);
            p.setColor(0x55808080);
            for (float y = top; y + Theme.dp(6) < bot; y += Theme.dp(10)) c.drawRoundRect(ix, y, ix + iw * (0.55f + 0.4f * ((int) (y / Theme.dp(10)) % 2)), y + Theme.dp(5), Theme.dp(2), Theme.dp(2), p);
            p.setColor(Theme.ACCENT);
            if (mode == 0) c.drawRoundRect(r.left + Theme.dp(4), r.top + Theme.dp(4), r.right - Theme.dp(4), r.top + Theme.dp(17), Theme.dp(3), Theme.dp(3), p);
            else if (mode == 1) c.drawRoundRect(r.left + Theme.dp(4), r.bottom - Theme.dp(17), r.right - Theme.dp(4), r.bottom - Theme.dp(4), Theme.dp(3), Theme.dp(3), p);
            else if (mode == 2) c.drawRoundRect(r.left + Theme.dp(8), r.bottom - Theme.dp(22), r.right - Theme.dp(16), r.bottom - Theme.dp(8), Theme.dp(6), Theme.dp(6), p);
            else c.drawRoundRect(r.right - Theme.dp(52), r.bottom - Theme.dp(34), r.right - Theme.dp(16), r.bottom - Theme.dp(18), Theme.dp(8), Theme.dp(8), p);
        }
    }

    private void miniPosCard() {
        final String cur = Prefs.get("mini_pos", "top");
        String curName = "Üstte";
        for (String[] mm : MINI_MODES) if (mm[0].equals(cur)) curName = mm[1];
        TextView name = Theme.text(a, curName, 13, Theme.ACCENT, true);
        LinearLayout c = card(DemoView.MUSIC_ONLY, "Mini çalar konumu", name,
                "Mini müzik çaların ekranda nerede duracağını seç. Üstte: listenin üstünde sabit şerit. Altta: ekranın dibinde sabit şerit. Yüzen kart: listenin üzerinde, kenarlardan boşluklu yuvarlak kart. Balon: küçük bir oynat/duraklat kapsülü; parmakla istediğin yere sürükle, yeri hatırlanır, başlığına dokununca tam ekran oynatıcı açılır.");
        c.removeViewAt(1);   // örnek animasyon yerine konum krokileri
        LinearLayout row = new LinearLayout(a);
        row.setGravity(Gravity.CENTER);
        final List<MiniPreview> pv = new ArrayList<>();
        for (int i = 0; i < MINI_MODES.length; i++) {
            final int k = i;
            LinearLayout cell = new LinearLayout(a);
            cell.setOrientation(LinearLayout.VERTICAL);
            cell.setGravity(Gravity.CENTER_HORIZONTAL);
            MiniPreview mp = new MiniPreview(a, i);
            mp.setSel(MINI_MODES[i][0].equals(cur));
            pv.add(mp);
            cell.addView(mp, new LinearLayout.LayoutParams(Theme.dp(64), Theme.dp(104)));
            TextView lb = Theme.text(a, MINI_MODES[i][1], 12, Theme.TEXT2, true);
            lb.setGravity(Gravity.CENTER);
            LinearLayout.LayoutParams ll = new LinearLayout.LayoutParams(-2, -2);
            ll.topMargin = Theme.dp(4);
            cell.addView(lb, ll);
            cell.setOnClickListener(v -> {
                Prefs.put("mini_pos", MINI_MODES[k][0]);
                name.setText(MINI_MODES[k][1]);
                for (int j = 0; j < pv.size(); j++) pv.get(j).setSel(j == k);
                host.refresh();
                Utils.toast(a, MINI_MODES[k][1] + " seçildi");
            });
            row.addView(cell, new LinearLayout.LayoutParams(0, -2, 1f));
        }
        c.addView(row, 1, new LinearLayout.LayoutParams(-1, -2));
    }

    private void animCard() {
        TextView name = Theme.text(a, Anim.NAMES[Anim.style()], 13, Theme.ACCENT, true);
        LinearLayout c = card(DemoView.ANIM, "Geçiş animasyonları", name,
                "Menülerin, pencerelerin, çekmecenin, Ayarlar’ın, player’ın ve sayfa geçişlerinin açılış-kapanış efektini belirler. Dokunduğun stil önizlemede hemen oynar ve sonrasında uygulamanın her yerinde onunla devam eder. Kapalı seçersen her şey anında açılır.");
        final DemoView demo = (DemoView) c.getChildAt(1);
        demo.setStyle(Anim.style());
        final List<TextView> chips = new ArrayList<>();
        final List<TextView> speeds = new ArrayList<>();
        android.widget.HorizontalScrollView hs = new android.widget.HorizontalScrollView(a);
        hs.setHorizontalScrollBarEnabled(false);
        LinearLayout row = new LinearLayout(a);
        for (int i = 0; i < Anim.NAMES.length; i++) {
            final int k = i;
            TextView ch = Theme.text(a, Anim.NAMES[i], 13, Theme.TEXT2, true);
            ch.setPadding(Theme.dp(14), Theme.dp(8), Theme.dp(14), Theme.dp(8));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
            lp.rightMargin = Theme.dp(8);
            row.addView(ch, lp);
            chips.add(ch);
            ch.setOnClickListener(v -> {
                Anim.setStyle(k);
                demo.setStyle(k);
                name.setText(Anim.NAMES[k]);
                paintAnim(chips, speeds);
            });
        }
        hs.addView(row);
        LinearLayout.LayoutParams hp = new LinearLayout.LayoutParams(-1, -2);
        hp.topMargin = Theme.dp(12);
        c.addView(hs, 2, hp);
        LinearLayout sr = new LinearLayout(a);
        sr.setGravity(Gravity.CENTER_VERTICAL);
        TextView lbl = Theme.text(a, "Hız", 13, Theme.TEXT3, true);
        LinearLayout.LayoutParams ll = new LinearLayout.LayoutParams(-2, -2);
        ll.rightMargin = Theme.dp(12);
        sr.addView(lbl, ll);
        for (int i = 0; i < Anim.SPEEDS.length; i++) {
            final int k = i;
            TextView ch = Theme.text(a, Anim.SPEEDS[i], 13, Theme.TEXT2, true);
            ch.setPadding(Theme.dp(14), Theme.dp(8), Theme.dp(14), Theme.dp(8));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
            lp.rightMargin = Theme.dp(8);
            sr.addView(ch, lp);
            speeds.add(ch);
            ch.setOnClickListener(v -> { Anim.setSpeed(k); paintAnim(chips, speeds); });
        }
        LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(-1, -2);
        sp.topMargin = Theme.dp(8);
        c.addView(sr, 3, sp);
        paintAnim(chips, speeds);
    }

    private void paintAnim(List<TextView> chips, List<TextView> speeds) {
        for (int i = 0; i < chips.size(); i++) {
            boolean on = i == Anim.style();
            chips.get(i).setBackground(Theme.rounded(on ? Theme.ACCENT : Theme.SURFACE3, 16));
            chips.get(i).setTextColor(on ? Color.WHITE : Theme.TEXT2);
        }
        for (int i = 0; i < speeds.size(); i++) {
            boolean on = i == Anim.speed();
            speeds.get(i).setBackground(Theme.rounded(on ? Theme.ACCENT : Theme.SURFACE3, 16));
            speeds.get(i).setTextColor(on ? Color.WHITE : Theme.TEXT2);
        }
    }


    private void pickLanguage() {
        Sheet s = new Sheet(a).title("Dil / Language");
        String cur = Prefs.get("lang", "auto");
        s.item(IconView.WAND, (cur.equals("auto") ? "● " : "") + "Otomatik (telefonun dili)", () -> setLang("auto"));
        for (String[] l : I18n.LANGS) {
            s.item(IconView.NOTE, (cur.equals(l[0]) ? "● " : "") + l[1], () -> setLang(l[0]));
        }
        s.show();
    }

    private void setLang(String code) {
        Prefs.put("lang", code);
        final String eff = code.equals("auto") ? I18n.detectCode() : code;
        if (I18n.hasPack(eff)) { host.recreateUi(); return; }
        final TextView msg = Theme.text(a, "0 / …", 14, Theme.TEXT2, false);
        final Sheet sh = new Sheet(a).title("Dil paketi indiriliyor");
        sh.add(msg);
        sh.setCancelable(false);
        sh.show();
        I18n.downloadPack(eff, (d, t) -> msg.setText(d + " / " + t), () -> {
            sh.dismiss();
            if (!I18n.hasPack(eff)) Utils.toastLong(a, "Dil paketi tamamlanamadı. İnternete bağlanıp tekrar seç; indirilen kısım kaydedildi.");
            host.recreateUi();
        });
    }
}
