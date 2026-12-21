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
        list.setPadding(Theme.dp(16), Theme.dp(6), Theme.dp(16), Theme.dp(30));
        sv.addView(list);
        col.addView(sv, new LinearLayout.LayoutParams(-1, 0, 1f));
        addView(col, new FrameLayout.LayoutParams(-1, -1));
        build();
    }

    private void build() {
        list.removeAllViews();
        startGroup();
        langCard();
        toggle(DemoView.THEME, "Beyaz tema", "light", false,
                "Uygulamayı koyu temadan beyaz temaya çevirir. Gündüz açık havada okumayı kolaylaştırır.", host::recreateUi);
        startGroup();
        toggle(DemoView.MUSIC_ONLY, "Yalnızca müzikleri göster", "music_only", true,
                "Açıkken klasörlerde sadece müzik dosyaları (mp3, flac, wav…) ve klasörler görünür; resim, belge gibi dosyalar gizlenir.", host::reload);
        toggle(DemoView.HIDDEN, "Gizli dosyaları göster", "hidden", false,
                "Adı nokta ile başlayan gizli dosya ve klasörleri (.gizli gibi) listeye ekler.", host::reload);
        toggle(DemoView.RENAME, "Etiket kaydedince dosya adını güncelle", "rename_on_save", false,
                "Etiketi kaydettiğinde dosya adı otomatik “Sanatçı - Şarkı” olarak güncellenir.", null);
        startGroup();
        vizCard();
        animCard();
    }

    private String currentLangLabel() {
        String l = Prefs.get("lang", "auto");
        return l.equals("auto") ? "Otomatik · " + I18n.nameOf(I18n.lang()) : I18n.nameOf(l);
    }

    private static final int TEAL = 0xFF62D2CF;
    private LinearLayout curGroup;

    private void startGroup() {
        curGroup = new LinearLayout(a);
        curGroup.setOrientation(LinearLayout.VERTICAL);
        curGroup.setBackground(Theme.rounded(Theme.SURFACE, 26));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.bottomMargin = Theme.dp(14);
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
            dl.leftMargin = Theme.dp(64);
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
        row.addView(new IconView(a, iconOf(demo), colorOf(demo)), new LinearLayout.LayoutParams(Theme.dp(26), Theme.dp(26)));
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
        row.setOnClickListener(v -> {
            boolean open = body.getVisibility() != View.VISIBLE;
            body.setVisibility(open ? View.VISIBLE : View.GONE);
            if (chev != null) chev.animate().rotation(open ? 90f : 0f).setDuration(Anim.dur(160)).start();
            if (open) Anim.enter(body, Anim.TOP, Theme.dp(16));
        });
        curGroup.addView(item, new LinearLayout.LayoutParams(-1, -2));
        return body;
    }

    private void toggle(int demo, String title, String key, boolean def, String desc, Runnable after) {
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
            st.setText(on ? "Açık" : "Kapalı");
            st.setTextColor(on ? TEAL : Theme.TEXT3);
            knob.animate().translationX(on ? Theme.dp(27) : Theme.dp(4)).setDuration(Anim.dur(150)).start();
        };
        paint.run();
        card(demo, title, sw, desc);
        sw.setOnClickListener(v -> {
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
