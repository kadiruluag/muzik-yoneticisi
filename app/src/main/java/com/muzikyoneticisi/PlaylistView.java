package com.muzikyoneticisi;

import android.app.Activity;
import android.database.Cursor;
import android.graphics.Color;
import android.provider.MediaStore;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Çalma listeleri: listeler → bir listenin içi (sırala, çıkar, çal, karışık çal, müzik ara ve ekle). */
public final class PlaylistView extends FrameLayout {
    public interface Host { void close(); }

    private final Activity a;
    private final Host host;
    private final LinearLayout list;
    private final TextView title;
    private String open;   // null = liste seçimi

    public PlaylistView(Activity a, Host host, String openList) {
        super(a);
        this.a = a;
        this.host = host;
        Playlists.init(a);
        setBackground(Theme.pageBg(a));
        setClickable(true);
        LinearLayout col = new LinearLayout(a);
        col.setOrientation(LinearLayout.VERTICAL);
        LinearLayout bar = new LinearLayout(a);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(Theme.dp(6), Theme.dp(8), Theme.dp(8), Theme.dp(8));
        FrameLayout back = new FrameLayout(a);
        back.setBackground(Theme.rippleCircle(0));
        back.addView(new IconView(a, IconView.BACK, Theme.TEXT), new FrameLayout.LayoutParams(Theme.dp(24), Theme.dp(24), Gravity.CENTER));
        back.setOnClickListener(v -> back());
        bar.addView(back, new LinearLayout.LayoutParams(Theme.dp(48), Theme.dp(48)));
        title = Theme.text(a, "Çalma listeleri", 20, Theme.TEXT, true);
        title.setSingleLine(true);
        LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(0, -2, 1f);
        tp.leftMargin = Theme.dp(6);
        bar.addView(title, tp);
        col.addView(bar, new LinearLayout.LayoutParams(-1, -2));
        ScrollView sv = new ScrollView(a);
        sv.setOverScrollMode(View.OVER_SCROLL_NEVER);
        list = new LinearLayout(a);
        list.setOrientation(LinearLayout.VERTICAL);
        list.setPadding(Theme.dp(16), Theme.dp(6), Theme.dp(16), Theme.dp(30));
        sv.addView(list);
        col.addView(sv, new LinearLayout.LayoutParams(-1, 0, 1f));
        addView(col, new FrameLayout.LayoutParams(-1, -1));
        open = "@recent".equals(openList) ? null : openList;
        render();
        if ("@recent".equals(openList)) smartOpen("Son eklenen", recentAdded(100));
    }

    /** Geri tuşu: listenin içindeysen listelere dön, değilse kapat. true = işlendi. */
    public boolean back() {
        if (open != null) { open = null; render(); return true; }
        host.close();
        return true;
    }

    private void render() {
        list.removeAllViews();
        if (open == null) renderLists(); else renderList();
    }

    private TextView pill(String s, boolean primary) {
        TextView t = Theme.text(a, s, 14, primary ? Color.WHITE : Theme.TEXT2, true);
        t.setGravity(Gravity.CENTER);
        t.setPadding(Theme.dp(14), Theme.dp(10), Theme.dp(14), Theme.dp(10));
        t.setBackground(primary ? Theme.ripple(Theme.accentGradient(18), 18) : Theme.rippleRound(Theme.SURFACE2, 18));
        return t;
    }

    private LinearLayout group() {
        LinearLayout g = new LinearLayout(a);
        g.setOrientation(LinearLayout.VERTICAL);
        g.setBackground(Theme.rounded(Theme.SURFACE, 26));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.bottomMargin = Theme.dp(14);
        list.addView(g, lp);
        return g;
    }

    private void renderLists() {
        title.setText("Çalma listeleri");
        final int ink = Theme.TEXT;
        // en üstte: yeni liste ve çalan kuyruğu tek dokunuşla listeye kaydet
        LinearLayout topRow = new LinearLayout(a);
        TextView add = Theme.text(a, "＋  Yeni liste", 15, 0xFFFFFFFF, true);
        add.setGravity(Gravity.CENTER);
        add.setBackground(Theme.accentGradient(22));
        add.setOnClickListener(v -> Sheet.input(a, "Yeni çalma listesi", "Liste adı", "", "Oluştur", nm -> {
            if (!Playlists.create(nm)) Utils.toast(a, "Bu ad boş ya da zaten var"); else { open = nm.trim(); render(); }   // doğrudan açılır: “Müzik ara ve ekle” hemen orada
        }));
        topRow.addView(add, new LinearLayout.LayoutParams(0, Theme.dp(48), 1f));
        TextView saveQ = Theme.text(a, "Kuyruğu kaydet", 15, Theme.ACCENT, true);
        saveQ.setGravity(Gravity.CENTER);
        saveQ.setBackground(Theme.rounded((Theme.ACCENT & 0x00FFFFFF) | 0x22000000, 22));
        saveQ.setOnClickListener(v -> {
            final List<String> q = new ArrayList<>();
            for (File f : Player.get(a).queue()) q.add(f.getAbsolutePath());
            if (q.isEmpty()) { Utils.toast(a, "Çalan kuyruk boş"); return; }
            File cur = Player.get(a).current();
            Sheet.input(a, "Kuyruğu listeye kaydet", "Liste adı", cur == null ? "" : "Kuyruk", "Kaydet", nm -> {
                if (Playlists.create(nm)) { Playlists.add(nm.trim(), q); open = nm.trim(); render(); Utils.toast(a, q.size() + " şarkı kaydedildi"); }
                else Utils.toast(a, "Bu ad boş ya da zaten var");
            });
        });
        LinearLayout.LayoutParams sql = new LinearLayout.LayoutParams(0, Theme.dp(48), 1f);
        sql.leftMargin = Theme.dp(10);
        topRow.addView(saveQ, sql);
        LinearLayout.LayoutParams trp = new LinearLayout.LayoutParams(-1, -2);
        trp.bottomMargin = Theme.dp(14);
        list.addView(topRow, trp);
        flatRow(IconView.CLOCK_ADD, "Son eklenen şarkılar", ink, () -> smartOpen("Son eklenen", recentAdded(100)));
        flatRow(IconView.HEART_FILL, "Favori şarkılar", ink, () -> { open = Playlists.FAV; render(); });
        TextView sec = Theme.text(a, "Çalma listelerin", 15, Theme.ACCENT, true);
        LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(-1, -2);
        sp.topMargin = Theme.dp(22);
        sp.bottomMargin = Theme.dp(6);
        list.addView(sec, sp);
        for (String n : Playlists.names()) {
            if (n.endsWith(AUTO) || Playlists.FAV.equals(n)) continue;
            final String name = n;
            coverRow(n, ink, () -> { open = name; render(); });
        }
        TextView sec2 = Theme.text(a, "Diğer listeler", 15, Theme.ACCENT, true);
        LinearLayout.LayoutParams sp2 = new LinearLayout.LayoutParams(-1, -2);
        sp2.topMargin = Theme.dp(22);
        sp2.bottomMargin = Theme.dp(6);
        list.addView(sec2, sp2);
        flatRow(IconView.SONGS, "Tüm şarkılar", ink, () -> { if (a instanceof MainActivity) { host.close(); ((MainActivity) a).openLibrary(0); } });
        flatRow(IconView.NOTE, "Albümler", ink, () -> { if (a instanceof MainActivity) { host.close(); ((MainActivity) a).openLibrary(1); } });
        flatRow(IconView.NOTE, "Sanatçılar", ink, () -> { if (a instanceof MainActivity) { host.close(); ((MainActivity) a).openLibrary(2); } });
        flatRow(IconView.CLOCK_PLAY, "Son yürütülen", ink, () -> smartOpen("Son yürütülen", Stats.recentFiles(100)));
        flatRow(IconView.FLAME, "En çok çalınan", ink, () -> smartOpen("En çok çalınan", Stats.mostPlayed(100)));
        flatRow(IconView.BLOCK, "Çalınmaz", ink, () -> { if (a instanceof MainActivity) { host.close(); ((MainActivity) a).openSettings(); } });
        View d = new View(a);
        d.setBackgroundColor(Theme.SURFACE3);
        LinearLayout.LayoutParams dl = new LinearLayout.LayoutParams(-1, Math.max(1, Theme.dp(1)));
        dl.topMargin = Theme.dp(26);
        list.addView(d, dl);
        TextView ext = outline("Harici çalma listeleri", Theme.TEXT2);
        ext.setOnClickListener(v -> Sheet.info(a, "Harici çalma listeleri",
                "Başka uygulamadan aldığın .m3u / .m3u8 dosyasını telefona koy. Dosya yöneticisinde ona dokun, “Çalma listesi olarak içe aktar”ı seç. Kendi listelerini de bir listenin menüsünden “M3U olarak dışa aktar” ile Music/Listeler klasörüne yazabilirsin."));
        LinearLayout.LayoutParams ep = new LinearLayout.LayoutParams(-2, -2);
        ep.topMargin = Theme.dp(22);
        list.addView(ext, ep);
    }

    private static final java.util.concurrent.ConcurrentHashMap<String, Long> DUR = new java.util.concurrent.ConcurrentHashMap<>();

    private void totalDuration(final List<String> paths, final java.util.function.Consumer<Long> cb) {
        final android.os.Handler main = new android.os.Handler(android.os.Looper.getMainLooper());
        final List<String> copy = new ArrayList<>(paths);
        new Thread(() -> {
            long sum = 0;
            for (String p : copy) {
                Long d = DUR.get(p);
                if (d == null) {
                    long v = 0;
                    android.media.MediaMetadataRetriever r = new android.media.MediaMetadataRetriever();
                    try {
                        r.setDataSource(p);
                        String x = r.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_DURATION);
                        if (x != null) v = Long.parseLong(x);
                    } catch (Throwable ignored) { } finally { try { r.release(); } catch (Throwable ignored) { } }
                    d = v;
                    DUR.put(p, d);
                }
                sum += d;
            }
            final long total = sum;
            main.post(() -> cb.accept(total));
        }).start();
    }

    private static String fmtTotal(long ms) {
        long min = Math.round(ms / 60000.0);
        if (min < 60) return min + " dk";
        return (min / 60) + " sa " + (min % 60) + " dk";
    }

    /** Otomatik kolaj kapaklı liste satırı. */
    private void coverRow(final String name, int color, final Runnable r) {
        LinearLayout row = new LinearLayout(a);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setMinimumHeight(Theme.dp(66));
        row.setPadding(Theme.dp(6), Theme.dp(5), Theme.dp(6), Theme.dp(5));
        row.setBackground(Theme.ripple(Theme.rounded(Color.TRANSPARENT, 0), 14));
        row.addView(new PlaylistCover(a, Playlists.get(name), 8), new LinearLayout.LayoutParams(Theme.dp(54), Theme.dp(54)));
        LinearLayout col = new LinearLayout(a);
        col.setOrientation(LinearLayout.VERTICAL);
        TextView t = Theme.text(a, name, 17, Theme.TEXT, false);
        t.setSingleLine(true);
        col.addView(t);
        TextView sub = Theme.text(a, Playlists.count(name) + " şarkı", 12, Theme.TEXT3, false);
        col.addView(sub);
        LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(0, -2, 1f);
        tl.leftMargin = Theme.dp(16);
        row.addView(col, tl);
        row.setOnClickListener(v -> r.run());
        list.addView(row, new LinearLayout.LayoutParams(-1, -2));
    }

    private void flatRow(int icon, String label, int color, final Runnable r) {
        LinearLayout row = new LinearLayout(a);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setMinimumHeight(Theme.dp(62));
        row.setPadding(Theme.dp(6), Theme.dp(6), Theme.dp(6), Theme.dp(6));
        row.setBackground(Theme.ripple(Theme.rounded(Color.TRANSPARENT, 0), 14));
        row.addView(new IconView(a, icon, color), new LinearLayout.LayoutParams(Theme.dp(30), Theme.dp(30)));
        TextView t = Theme.text(a, label, 17, Theme.TEXT, false);
        t.setSingleLine(true);
        LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(0, -2, 1f);
        tl.leftMargin = Theme.dp(22);
        row.addView(t, tl);
        row.setOnClickListener(v -> r.run());
        list.addView(row, new LinearLayout.LayoutParams(-1, -2));
    }

    private TextView outline(String s, int color) {
        TextView t = Theme.text(a, s, 14, color, true);
        t.setGravity(Gravity.CENTER);
        t.setPadding(Theme.dp(22), Theme.dp(12), Theme.dp(22), Theme.dp(12));
        android.graphics.drawable.GradientDrawable g = new android.graphics.drawable.GradientDrawable();
        g.setColor(Color.TRANSPARENT);
        g.setCornerRadius(Theme.dp(8));
        g.setStroke(Math.max(1, Theme.dp(1)), Theme.SURFACE3);
        t.setBackground(Theme.ripple(g, 8));
        return t;
    }

    /** Son eklenen: MediaStore eklenme tarihine göre, kara listedekiler hariç. */
    private List<File> recentAdded(int n) {
        List<File> out = new ArrayList<>();
        try (android.database.Cursor c = a.getContentResolver().query(android.provider.MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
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

    private void smartOpen(String label, List<File> files) {
        if (files.isEmpty()) { Utils.toast(a, "Henüz parça yok"); return; }
        String nm = label + AUTO;
        Playlists.delete(nm);
        Playlists.create(nm);
        List<String> ps = new ArrayList<>();
        for (File f : files) ps.add(f.getAbsolutePath());
        Playlists.add(nm, ps);
        open = nm;
        render();
    }

    private static final String AUTO = " (otomatik)";

    private void smartRow(LinearLayout g, final String label, String sub, int icon, int color, final List<File> files) {
        LinearLayout row = new LinearLayout(a);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setMinimumHeight(Theme.dp(64));
        row.setPadding(Theme.dp(18), Theme.dp(8), Theme.dp(14), Theme.dp(8));
        row.setBackground(Theme.ripple(Theme.rounded(Color.TRANSPARENT, 0), 0));
        row.addView(new IconView(a, icon, color), new LinearLayout.LayoutParams(Theme.dp(26), Theme.dp(26)));
        LinearLayout tx = new LinearLayout(a);
        tx.setOrientation(LinearLayout.VERTICAL);
        tx.addView(Theme.text(a, label, 16, Theme.TEXT, false));
        tx.addView(Theme.text(a, files.size() + " parça  ·  " + sub, 12, Theme.TEXT3, false));
        LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(0, -2, 1f);
        tl.leftMargin = Theme.dp(16);
        row.addView(tx, tl);
        row.addView(new IconView(a, IconView.CHEVRON, Theme.TEXT3), new LinearLayout.LayoutParams(Theme.dp(18), Theme.dp(18)));
        row.setOnClickListener(v -> {
            if (files.isEmpty()) { Utils.toast(a, "Henüz yeterli çalma kaydı yok"); return; }
            String nm = label + AUTO;
            Playlists.delete(nm);
            Playlists.create(nm);
            List<String> ps = new ArrayList<>();
            for (File f : files) ps.add(f.getAbsolutePath());
            Playlists.add(nm, ps);
            open = nm;
            render();
        });
        g.addView(row);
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

    private List<File> files(List<String> paths) {
        List<File> out = new ArrayList<>();
        for (String p : paths) { File f = new File(p); if (f.exists()) out.add(f); }
        return out;
    }

    private void renderList() {
        final String name = open;
        title.setText((plIcon(name).isEmpty() ? "" : plIcon(name) + "  ") + name);
        final List<String> paths = Playlists.get(name);
        if (!paths.isEmpty()) {
            PlaylistCover big = new PlaylistCover(a, paths, 16);
            int side = Math.min(Theme.dp(190), a.getResources().getDisplayMetrics().widthPixels - Theme.dp(120));
            LinearLayout.LayoutParams bl = new LinearLayout.LayoutParams(side, side);
            bl.gravity = Gravity.CENTER_HORIZONTAL;
            bl.bottomMargin = Theme.dp(14);
            list.addView(big, bl);
        }
        // şarkı sayısı ve toplam süre (süre arka planda hesaplanır, bir kez bulunanlar hatırlanır)
        final TextView info = Theme.text(a, paths.size() + " şarkı", 14, Theme.TEXT2, false);
        info.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams il = new LinearLayout.LayoutParams(-1, -2);
        il.bottomMargin = Theme.dp(12);
        list.addView(info, il);
        totalDuration(paths, ms -> info.setText(paths.size() + " şarkı  •  " + fmtTotal(ms)));
        LinearLayout acts = new LinearLayout(a);
        TextView play = pill("▶  Çal", true), shuf = pill("⤮  Karışık", false), more = pill("⋮", false);
        play.setOnClickListener(v -> playFrom(paths, 0, false));
        shuf.setOnClickListener(v -> playFrom(paths, 0, true));
        more.setOnClickListener(v -> listMenu(name));
        acts.addView(play, new LinearLayout.LayoutParams(0, -2, 1f));
        LinearLayout.LayoutParams sl = new LinearLayout.LayoutParams(0, -2, 1f);
        sl.leftMargin = Theme.dp(8);
        acts.addView(shuf, sl);
        LinearLayout.LayoutParams ml = new LinearLayout.LayoutParams(-2, -2);
        ml.leftMargin = Theme.dp(8);
        acts.addView(more, ml);
        list.addView(acts, new LinearLayout.LayoutParams(-1, -2));
        TextView addBtn = pill("＋  Müzik ara ve ekle", false);
        addBtn.setTextColor(Theme.ACCENT);
        addBtn.setOnClickListener(v -> searchAdd(name));
        LinearLayout.LayoutParams al = new LinearLayout.LayoutParams(-1, -2);
        al.topMargin = Theme.dp(10);
        al.bottomMargin = Theme.dp(14);
        list.addView(addBtn, al);
        if (paths.isEmpty()) {
            list.addView(Theme.text(a, "Liste boş. “Müzik ara ve ekle” ile ya da dosya listesinde bir müziğe uzun basıp ekleyebilirsin.", 13, Theme.TEXT3, false));
            return;
        }
        TextView hint = Theme.text(a, "Sıralamak için soldaki ≡ tutamacına basıp yukarı aşağı sürükle.", 12, Theme.TEXT3, false);
        hint.setPadding(Theme.dp(6), 0, 0, Theme.dp(8));
        list.addView(hint);
        LinearLayout g = group();
        final List<View> trows = new ArrayList<>();
        final List<View> grips = new ArrayList<>();
        for (int i = 0; i < paths.size(); i++) {
            if (i > 0) divider(g);
            View tr = trackRow(name, paths, i);
            trows.add(tr);
            grips.add(tr.findViewWithTag("grip"));
            g.addView(tr);
        }
        DragReorder.attach(trows, grips, 1, (from, to) -> { Playlists.move(name, from, to); render(); });
    }

    private View trackRow(final String name, final List<String> paths, final int i) {
        final File f = new File(paths.get(i));
        LinearLayout row = new LinearLayout(a);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setMinimumHeight(Theme.dp(60));
        row.setPadding(Theme.dp(2), Theme.dp(6), Theme.dp(6), Theme.dp(6));
        row.setBackground(Theme.ripple(Theme.rounded(Color.TRANSPARENT, 0), 0));
        FrameLayout grip = new FrameLayout(a);
        grip.setTag("grip");
        grip.addView(new IconView(a, IconView.MENU, Theme.TEXT3), new FrameLayout.LayoutParams(Theme.dp(22), Theme.dp(22), Gravity.CENTER));
        row.addView(grip, new LinearLayout.LayoutParams(Theme.dp(46), Theme.dp(48)));
        TextView no = Theme.text(a, String.valueOf(i + 1), 13, Theme.ACCENT, true);
        no.setGravity(Gravity.CENTER);
        row.addView(no, new LinearLayout.LayoutParams(Theme.dp(28), -2));
        LinearLayout tx = new LinearLayout(a);
        tx.setOrientation(LinearLayout.VERTICAL);
        String n = f.getName();
        int d = n.lastIndexOf('.');
        TextView t = Theme.text(a, d > 0 ? n.substring(0, d) : n, 14, f.exists() ? Theme.TEXT : Theme.TEXT3, false);
        t.setSingleLine(true);
        t.setEllipsize(android.text.TextUtils.TruncateAt.END);
        tx.addView(t);
        TextView sub = Theme.text(a, f.exists() ? (f.getParentFile() == null ? "" : f.getParentFile().getName()) : "Dosya bulunamadı", 11, Theme.TEXT3, false);
        sub.setSingleLine(true);
        tx.addView(sub);
        LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(0, -2, 1f);
        tl.leftMargin = Theme.dp(6);
        row.addView(tx, tl);
        row.addView(small(IconView.CLOSE, () -> { Playlists.removeAt(name, i); render(); }, null), new LinearLayout.LayoutParams(Theme.dp(38), Theme.dp(38)));
        row.setOnClickListener(v -> playFrom(paths, i, false));
        return row;
    }

    private View small(int icon, Runnable tap, Runnable lp) {
        FrameLayout b = new FrameLayout(a);
        b.setBackground(Theme.rippleCircle(0));
        b.addView(new IconView(a, icon, Theme.TEXT2), new FrameLayout.LayoutParams(Theme.dp(18), Theme.dp(18), Gravity.CENTER));
        b.setOnClickListener(v -> tap.run());
        if (lp != null) b.setOnLongClickListener(v -> { lp.run(); return true; });
        return b;
    }

    private void playFrom(List<String> paths, int idx, boolean shuffle) {
        List<File> fs = new ArrayList<>();
        int start = 0;
        for (int i = 0; i < paths.size(); i++) {
            File f = new File(paths.get(i));
            if (!f.exists()) continue;
            if (i == idx) start = fs.size();
            fs.add(f);
        }
        if (fs.isEmpty()) { Utils.toast(a, "Çalınacak dosya yok"); return; }
        if (shuffle) { Collections.shuffle(fs); start = 0; }
        Player.get(a).play(fs, start);
        Utils.toast(a, shuffle ? "Karışık çalıyor" : "Liste çalıyor");
        if (a instanceof MainActivity) ((MainActivity) a).showPlayerOnTop();
    }

    private static final String[] COLNAMES = {"Turkuaz", "Mavi", "Mor", "Pembe", "Kırmızı", "Turuncu", "Sarı", "Yeşil"};
    private static final int[] COLS = {0xFF62D2CF, 0xFF5B8DEF, 0xFFA66BFF, 0xFFFF6FAE, 0xFFE5484D, 0xFFFF9F43, 0xFFFBBF24, 0xFF4ADE80};
    private static final String[] ICONS = {"♪", "★", "♥", "☀", "☾", "⚡", "☕", "✈", "⚽", "🎧", "🔥", "🎸", "🎉", "🚗", "🏋", "💤"};

    static int plColor(String n) {
        if (Playlists.FAV.equals(n)) return 0xFFFBBF24;
        int i = Prefs.get("plc_" + n, "-1").isEmpty() ? -1 : Integer.parseInt(Prefs.get("plc_" + n, "-1"));
        return i >= 0 && i < COLS.length ? COLS[i] : 0xFF62D2CF;
    }
    static String plIcon(String n) { return Playlists.FAV.equals(n) ? "★" : Prefs.get("pli_" + n, ""); }
    static String plDesc(String n) { return Prefs.get("pld_" + n, ""); }
    private static void moveMeta(String from, String to) {
        for (String k : new String[]{"plc_", "pli_", "pld_"}) { String v = Prefs.get(k + from, ""); if (!v.isEmpty()) Prefs.put(k + to, v); Prefs.put(k + from, ""); }
    }

    private void customize(final String name) {
        Sheet s = new Sheet(a).title("Özelleştir  ·  " + name);
        s.item(IconView.EDIT, "Rengi seç", () -> Sheet.choose(a, "Liste rengi", java.util.Arrays.asList(COLNAMES), i -> { Prefs.put("plc_" + name, String.valueOf(i)); render(); }));
        s.item(IconView.STAR, "Simge seç", () -> Sheet.choose(a, "Liste simgesi", java.util.Arrays.asList(ICONS), i -> { Prefs.put("pli_" + name, ICONS[i]); render(); }));
        s.item(IconView.EDIT, "Açıklama yaz", () -> Sheet.input(a, "Açıklama", "Kısa açıklama", plDesc(name), "Kaydet", t -> { Prefs.put("pld_" + name, t.trim()); render(); }));
        s.item(IconView.CLOSE, "Özelleştirmeyi sıfırla", () -> { Prefs.put("plc_" + name, ""); Prefs.put("pli_" + name, ""); Prefs.put("pld_" + name, ""); render(); });
        s.show();
    }

    private void reorder(String name, List<String> l) {
        List<String> cur = Playlists.get(name);
        for (int i = 0; i < l.size(); i++) { int from = Playlists.get(name).indexOf(l.get(i)); if (from >= 0) Playlists.move(name, from, i); }
        render();
    }

    private void listMenu(final String name) {
        Sheet s = new Sheet(a).title(name);
        if (!Playlists.FAV.equals(name)) {
            s.item(IconView.EDIT, "Listeyi yeniden adlandır", () -> Sheet.input(a, "Yeni ad", "Liste adı", name, "Kaydet", nn -> {
                if (Playlists.rename(name, nn)) { moveMeta(name, nn.trim()); open = nn.trim(); render(); } else Utils.toast(a, "Bu ad boş ya da zaten var");
            }));
            s.item(IconView.TRASH, "Listeyi sil", () -> Sheet.confirm(a, "Liste silinsin mi?", name + " silinir (müzik dosyaları silinmez).", "Sil", true, () -> { Playlists.delete(name); Prefs.put("plc_" + name, ""); Prefs.put("pli_" + name, ""); Prefs.put("pld_" + name, ""); open = null; render(); }));
        }
        if (!Playlists.FAV.equals(name)) s.item(IconView.EDIT, "Özelleştir (renk, simge, açıklama)", () -> customize(name));
        s.item(IconView.LIST, "Bu listeyi çoğalt", () -> {
            String base = name + " kopyası", nn = base;
            int k = 2;
            while (!Playlists.create(nn)) { nn = base + " " + k++; if (k > 50) return; }
            Playlists.add(nn, new ArrayList<>(Playlists.get(name)));
            open = nn; render();
            Utils.toast(a, "Kopya oluşturuldu");
        });
        s.item(IconView.SHARE, "M3U olarak dışa aktar (Music/Listeler)", () -> M3u.export(a, name));
        s.item(IconView.PLAY, "Çalan kuyruğu bu listeye ekle", () -> {
            List<String> q = new ArrayList<>();
            for (File f : Player.get(a).queue()) q.add(f.getAbsolutePath());
            int n = Playlists.add(name, q);
            render();
            Utils.toast(a, n + " şarkı eklendi");
        });
        s.item(IconView.UP, "Sırayı ters çevir", () -> {
            List<String> l = new ArrayList<>(Playlists.get(name));
            Collections.reverse(l);
            reorder(name, l);
        });
        s.item(IconView.TRASH, "Bulunamayan dosyaları temizle", () -> {
            List<String> l = new ArrayList<>(Playlists.get(name));
            int removed = 0;
            for (int i = l.size() - 1; i >= 0; i--) if (!new File(l.get(i)).exists()) { Playlists.removeAt(name, i); removed++; }
            render();
            Utils.toast(a, removed == 0 ? "Eksik dosya yok" : removed + " kayıt silindi");
        });
        s.item(IconView.SORT, "Sanatçıya / klasöre göre sırala", () -> {
            List<String> l = new ArrayList<>(Playlists.get(name));
            Collections.sort(l, (x, y) -> new File(x).getParentFile().getName().compareToIgnoreCase(new File(y).getParentFile().getName()));
            reorder(name, l);
        });
        s.item(IconView.SORT, "Ada göre sırala", () -> {
            List<String> l = Playlists.get(name);
            Collections.sort(l, (x, y) -> new File(x).getName().compareToIgnoreCase(new File(y).getName()));
            for (int i = 0; i < l.size(); i++) { int from = Playlists.get(name).indexOf(l.get(i)); Playlists.move(name, from, i); }
            render();
        });
        s.item(IconView.SHUFFLE, "Sırayı karıştır (kalıcı)", () -> {
            List<String> l = Playlists.get(name);
            Collections.shuffle(l);
            for (int i = 0; i < l.size(); i++) { int from = Playlists.get(name).indexOf(l.get(i)); Playlists.move(name, from, i); }
            render();
        });
        s.show();
    }

    // ------------------------------------------------------------ müzik ara ve ekle
    private void searchAdd(final String name) {
        final android.app.Dialog d = new android.app.Dialog(a, android.R.style.Theme_Black_NoTitleBar);
        d.getWindow().setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(Theme.BG));
        LinearLayout col = new LinearLayout(a);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setBackgroundColor(Theme.BG);
        col.setPadding(Theme.dp(14), Theme.dp(34), Theme.dp(14), Theme.dp(10));
        col.addView(Theme.text(a, "Müzik ara ve ekle  ·  " + name, 17, Theme.TEXT, true));
        final EditText q = new EditText(a);
        q.setHint("Şarkı, sanatçı ya da dosya adı");
        q.setHintTextColor(Theme.TEXT3);
        q.setTextColor(Theme.TEXT);
        q.setSingleLine(true);
        q.setBackground(Theme.rounded(Theme.SURFACE2, 16));
        q.setPadding(Theme.dp(14), Theme.dp(10), Theme.dp(14), Theme.dp(10));
        LinearLayout.LayoutParams qp = new LinearLayout.LayoutParams(-1, -2);
        qp.topMargin = Theme.dp(12);
        col.addView(q, qp);
        final LinearLayout res = new LinearLayout(a);
        res.setOrientation(LinearLayout.VERTICAL);
        ScrollView sv = new ScrollView(a);
        sv.addView(res);
        col.addView(sv, new LinearLayout.LayoutParams(-1, 0, 1f));
        final List<String> picked = new ArrayList<>();
        final TextView addB = pill("Ekle (0)", true);
        TextView closeB = pill("Kapat", false);
        LinearLayout btns = new LinearLayout(a);
        btns.addView(closeB, new LinearLayout.LayoutParams(0, -2, 1f));
        LinearLayout.LayoutParams ab = new LinearLayout.LayoutParams(0, -2, 1f);
        ab.leftMargin = Theme.dp(8);
        btns.addView(addB, ab);
        col.addView(btns, new LinearLayout.LayoutParams(-1, -2));
        closeB.setOnClickListener(v -> d.dismiss());
        addB.setOnClickListener(v -> {
            int n = Playlists.add(name, picked);
            Utils.toast(a, n + " parça eklendi");
            d.dismiss();
            render();
        });
        final Runnable[] run = new Runnable[1];
        run[0] = () -> {
            res.removeAllViews();
            String s = q.getText().toString().trim();
            if (s.length() < 2) { res.addView(Theme.text(a, "En az 2 harf yaz", 13, Theme.TEXT3, false)); return; }
            String like = "%" + s + "%";
            try (Cursor c = a.getContentResolver().query(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                    new String[]{MediaStore.Audio.Media.DATA, MediaStore.Audio.Media.TITLE, MediaStore.Audio.Media.ARTIST},
                    "is_music!=0 AND (title LIKE ? OR artist LIKE ? OR _display_name LIKE ?)", new String[]{like, like, like}, "title COLLATE NOCASE LIMIT 80")) {
                if (c == null || c.getCount() == 0) { res.addView(Theme.text(a, "Sonuç yok", 13, Theme.TEXT3, false)); return; }
                while (c.moveToNext()) {
                    final String path = c.getString(0);
                    if (path == null || Blacklist.blocked(path)) continue;
                    String t = c.getString(1), ar = c.getString(2);
                    LinearLayout row = new LinearLayout(a);
                    row.setGravity(Gravity.CENTER_VERTICAL);
                    row.setPadding(Theme.dp(8), Theme.dp(10), Theme.dp(8), Theme.dp(10));
                    final TextView mark = Theme.text(a, picked.contains(path) ? "✓" : "○", 18, Theme.ACCENT, true);
                    row.addView(mark, new LinearLayout.LayoutParams(Theme.dp(30), -2));
                    LinearLayout tx = new LinearLayout(a);
                    tx.setOrientation(LinearLayout.VERTICAL);
                    TextView tt = Theme.text(a, t == null ? new File(path).getName() : t, 14, Theme.TEXT, false);
                    tt.setSingleLine(true);
                    tt.setEllipsize(android.text.TextUtils.TruncateAt.END);
                    tx.addView(tt);
                    TextView ts = Theme.text(a, ar == null || ar.equals("<unknown>") ? new File(path).getParentFile().getName() : ar, 11, Theme.TEXT3, false);
                    ts.setSingleLine(true);
                    tx.addView(ts);
                    row.addView(tx, new LinearLayout.LayoutParams(0, -2, 1f));
                    row.setOnClickListener(v -> {
                        if (picked.contains(path)) { picked.remove(path); mark.setText("○"); } else { picked.add(path); mark.setText("✓"); }
                        addB.setText("Ekle (" + picked.size() + ")");
                    });
                    res.addView(row);
                }
            } catch (Exception e) { res.addView(Theme.text(a, "Aranamadı", 13, Theme.TEXT3, false)); }
        };
        q.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a1, int b, int c) { }
            @Override public void onTextChanged(CharSequence s, int a1, int b, int c) { }
            @Override public void afterTextChanged(Editable e) { q.removeCallbacks(run[0]); q.postDelayed(run[0], 250); }
        });
        d.setContentView(col);
        d.show();
        run[0].run();
    }

    // ------------------------------------------------------------ dışarıdan kullanılan yardımcılar
    /** Bir ya da birden çok dosyayı bir listeye eklemek için liste seçtirir. */
    public static void pickAndAdd(final Activity a, final List<File> files) {
        Playlists.init(a);
        final List<String> names = Playlists.names();
        List<String> labels = new ArrayList<>();
        for (String n : names) labels.add((Playlists.FAV.equals(n) ? "♥ " : "") + n + "  (" + Playlists.count(n) + ")");
        labels.add(0, "＋ Yeni liste…");
        Sheet.choose(a, "Hangi listeye eklensin?", labels, i0 -> {
            final int i = i0 - 1;   // 0 = yeni liste
            final List<String> ps = new ArrayList<>();
            for (File f : files) ps.add(f.getAbsolutePath());
            if (i >= 0) { int n = Playlists.add(names.get(i), ps); Utils.toast(a, n + " parça eklendi · " + names.get(i)); }
            else Sheet.input(a, "Yeni çalma listesi", "Liste adı", "", "Oluştur", nm -> {
                if (Playlists.create(nm)) { Playlists.add(nm.trim(), ps); Utils.toast(a, "Liste oluşturuldu · " + ps.size() + " parça"); }
                else Utils.toast(a, "Bu ad boş ya da zaten var");
            });
        });
    }

    public static void toggleFav(Activity a, File f) {
        if (toggleFavQuiet(a, f)) HeartFx.screen(a, true);
    }

    /** Animasyonsuz (çağıran kendi kalp animasyonunu oynatır). Favoriye alındıysa true döner. */
    public static boolean toggleFavQuiet(Activity a, File f) {
        Playlists.init(a);
        boolean now = Playlists.toggleFav(f.getAbsolutePath());
        Utils.toast(a, now ? "Favorilere eklendi" : "Favorilerden çıkarıldı");
        return now;
    }
}
