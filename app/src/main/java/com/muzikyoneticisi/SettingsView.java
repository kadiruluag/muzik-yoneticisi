package com.muzikyoneticisi;

import android.app.Activity;
import android.graphics.Color;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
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
        void applyViz();
        void close();
    }

    private final Activity a;
    private final Host host;
    private final LinearLayout list;
    private ScrollView sv;

    int scrollPos() { return sv.getScrollY(); }
    void restoreScroll(int y) { sv.post(() -> sv.scrollTo(0, y)); }

    public SettingsView(Activity a, Host host) {
        super(a);
        this.a = a;
        this.host = host;
        setBackgroundColor(Theme.BG);
        setClickable(true);
        LinearLayout col = new LinearLayout(a);
        col.setOrientation(LinearLayout.VERTICAL);
        LinearLayout bar = new LinearLayout(a);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(Theme.dp(6), Theme.dp(8), Theme.dp(16), Theme.dp(8));
        FrameLayout back = new FrameLayout(a);
        back.setBackground(Theme.rippleCircle(0));
        back.addView(new IconView(a, IconView.BACK, Theme.TEXT), new FrameLayout.LayoutParams(Theme.dp(24), Theme.dp(24), Gravity.CENTER));
        back.setOnClickListener(v -> host.close());
        bar.addView(back, new LinearLayout.LayoutParams(Theme.dp(48), Theme.dp(48)));
        TextView t = Theme.text(a, "Ayarlar", 20, Theme.TEXT, true);
        LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(-2, -2);
        tp.leftMargin = Theme.dp(6);
        bar.addView(t, tp);
        col.addView(bar, new LinearLayout.LayoutParams(-1, -2));
        sv = new ScrollView(a);
        sv.setOverScrollMode(View.OVER_SCROLL_NEVER);
        list = new LinearLayout(a);
        list.setOrientation(LinearLayout.VERTICAL);
        list.setPadding(Theme.dp(14), Theme.dp(4), Theme.dp(14), Theme.dp(30));
        sv.addView(list);
        col.addView(sv, new LinearLayout.LayoutParams(-1, 0, 1f));
        addView(col, new FrameLayout.LayoutParams(-1, -1));
        build();
    }

    private void build() {
        list.removeAllViews();
        choice(DemoView.LANG, "Dil", currentLangLabel(),
                "Uygulama 100’ü aşkın dile çevrilir. “Otomatik” telefonunun dilini kullanır. Çeviriler internetten bir kez alınır ve cihaza kaydedilir; sonra internetsiz de görünür. Dosya ve şarkı adların hiç değişmez.",
                this::pickLanguage);
        toggle(DemoView.THEME, "Beyaz tema", "light", false,
                "Uygulamayı koyu temadan beyaz temaya çevirir. Gündüz açık havada okumayı kolaylaştırır.", host::recreateUi);
        toggle(DemoView.MUSIC_ONLY, "Yalnızca müzikleri göster", "music_only", true,
                "Açıkken klasörlerde sadece müzik dosyaları (mp3, flac, wav…) ve klasörler görünür; resim, belge gibi dosyalar gizlenir.", host::reload);
        toggle(DemoView.HIDDEN, "Gizli dosyaları göster", "hidden", false,
                "Adı nokta ile başlayan gizli dosya ve klasörleri (.gizli gibi) listeye ekler.", host::reload);
        toggle(DemoView.RENAME, "Etiket kaydedince dosya adını güncelle", "rename_on_save", false,
                "Etiketi kaydettiğinde dosya adı otomatik “Sanatçı - Şarkı” olarak güncellenir.", null);
        vizCard();
        animCard();
    }

    private String currentLangLabel() {
        String l = Prefs.get("lang", "auto");
        return l.equals("auto") ? "Otomatik · " + I18n.nameOf(I18n.lang()) : I18n.nameOf(l);
    }

    private LinearLayout card(int demo, String title, View right, String desc) {
        LinearLayout c = new LinearLayout(a);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setBackground(Theme.rounded(Theme.SURFACE, 18));
        c.setPadding(Theme.dp(14), Theme.dp(14), Theme.dp(14), Theme.dp(14));
        LinearLayout head = new LinearLayout(a);
        head.setGravity(Gravity.CENTER_VERTICAL);
        TextView t = Theme.text(a, title, 16, Theme.TEXT, true);
        head.addView(t, new LinearLayout.LayoutParams(0, -2, 1f));
        head.addView(right, new LinearLayout.LayoutParams(-2, -2));
        c.addView(head, new LinearLayout.LayoutParams(-1, -2));
        LinearLayout.LayoutParams dp = new LinearLayout.LayoutParams(-1, Theme.dp(128));
        dp.topMargin = Theme.dp(12);
        c.addView(new DemoView(a, demo), dp);
        TextView d = Theme.text(a, desc, 13, Theme.TEXT2, false);
        d.setLineSpacing(Theme.dp(2), 1f);
        LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(-1, -2);
        tp.topMargin = Theme.dp(12);
        c.addView(d, tp);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.bottomMargin = Theme.dp(12);
        list.addView(c, lp);
        return c;
    }

    private void toggle(int demo, String title, String key, boolean def, String desc, Runnable after) {
        LinearLayout sw = new LinearLayout(a);
        sw.setGravity(Gravity.CENTER_VERTICAL);
        TextView st = Theme.text(a, "", 12, Theme.TEXT3, true);
        LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(-2, -2);
        sp.rightMargin = Theme.dp(8);
        sw.addView(st, sp);
        FrameLayout track = new FrameLayout(a);
        View knob = new View(a);
        knob.setBackground(Theme.rounded(Color.WHITE, 12));
        track.addView(knob, new FrameLayout.LayoutParams(Theme.dp(20), Theme.dp(20), Gravity.CENTER_VERTICAL | Gravity.START));
        sw.addView(track, new LinearLayout.LayoutParams(Theme.dp(48), Theme.dp(28)));
        Runnable paint = () -> {
            boolean on = Prefs.flag(key, def);
            track.setBackground(Theme.rounded(on ? Theme.OK : Theme.SURFACE3, 14));
            st.setText(on ? "Açık" : "Kapalı");
            st.setTextColor(on ? Theme.OK : Theme.TEXT3);
            knob.animate().translationX(on ? Theme.dp(25) : Theme.dp(3)).setDuration(140).start();
        };
        paint.run();
        LinearLayout c = card(demo, title, sw, desc);
        sw.setOnClickListener(v -> {
            Prefs.putFlag(key, !Prefs.flag(key, def));
            paint.run();
            if (after != null) after.run();
        });
        c.setOnClickListener(v -> sw.performClick());
    }

    private void choice(int demo, String title, String value, String desc, Runnable r) {
        LinearLayout chip = new LinearLayout(a);
        chip.setGravity(Gravity.CENTER_VERTICAL);
        chip.setBackground(Theme.rounded(Theme.SURFACE3, 16));
        chip.setPadding(Theme.dp(12), Theme.dp(6), Theme.dp(8), Theme.dp(6));
        TextView v = Theme.text(a, value, 13, Theme.ACCENT, true);
        v.setSingleLine(true);
        chip.addView(v);
        chip.addView(new IconView(a, IconView.CHEVRON, Theme.ACCENT), new LinearLayout.LayoutParams(Theme.dp(16), Theme.dp(16)));
        LinearLayout c = card(demo, title, chip, desc);
        chip.setOnClickListener(x -> r.run());
        c.setOnClickListener(x -> r.run());
    }

    private void vizCard() {
        TextView name = Theme.text(a, Viz.NAMES[Viz.style()], 13, Theme.ACCENT, true);
        LinearLayout c = card(DemoView.VIZ, "Görselleştirici", name,
                "Albüm resminin üstünde müzikle birlikte hareket eden efekt. Aşağıdan bir tanesine dokununca hemen önizlemesi görünür ve o seçilir. Kapalı seçersen albüm resmi sade kalır.");
        final DemoView demo = (DemoView) c.getChildAt(1);
        demo.setStyle(Viz.style());
        android.widget.HorizontalScrollView hs = new android.widget.HorizontalScrollView(a);
        hs.setHorizontalScrollBarEnabled(false);
        LinearLayout row = new LinearLayout(a);
        final List<TextView> chips = new ArrayList<>();
        for (int i = 0; i < Viz.NAMES.length; i++) {
            final int k = i;
            TextView ch = Theme.text(a, Viz.NAMES[i], 13, Theme.TEXT2, true);
            ch.setPadding(Theme.dp(14), Theme.dp(8), Theme.dp(14), Theme.dp(8));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
            lp.rightMargin = Theme.dp(8);
            row.addView(ch, lp);
            chips.add(ch);
            ch.setOnClickListener(v -> {
                Viz.setStyle(k);
                host.applyViz();
                demo.setStyle(k);
                name.setText(Viz.NAMES[k]);
                paintChips(chips);
            });
        }
        paintChips(chips);
        hs.addView(row);
        LinearLayout.LayoutParams hp = new LinearLayout.LayoutParams(-1, -2);
        hp.topMargin = Theme.dp(12);
        c.addView(hs, 2, hp);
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

    private void paintChips(List<TextView> chips) {
        for (int i = 0; i < chips.size(); i++) {
            boolean on = i == Viz.style();
            chips.get(i).setBackground(Theme.rounded(on ? Theme.ACCENT : Theme.SURFACE3, 16));
            chips.get(i).setTextColor(on ? Color.WHITE : Theme.TEXT2);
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
        host.recreateUi();
    }
}
