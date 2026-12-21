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
        open = openList;
        render();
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
        LinearLayout g = group();
        boolean first = true;
        for (String n : Playlists.names()) {
            if (!first) divider(g);
            first = false;
            final String name = n;
            LinearLayout row = new LinearLayout(a);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setMinimumHeight(Theme.dp(64));
            row.setPadding(Theme.dp(18), Theme.dp(8), Theme.dp(14), Theme.dp(8));
            row.setBackground(Theme.ripple(Theme.rounded(Color.TRANSPARENT, 0), 0));
            boolean fav = Playlists.FAV.equals(n);
            row.addView(new IconView(a, fav ? IconView.STAR : IconView.LIST, fav ? 0xFFFBBF24 : 0xFF62D2CF), new LinearLayout.LayoutParams(Theme.dp(26), Theme.dp(26)));
            LinearLayout tx = new LinearLayout(a);
            tx.setOrientation(LinearLayout.VERTICAL);
            tx.addView(Theme.text(a, n, 16, Theme.TEXT, false));
            tx.addView(Theme.text(a, Playlists.count(n) + " parça", 12, Theme.TEXT3, false));
            LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(0, -2, 1f);
            tl.leftMargin = Theme.dp(16);
            row.addView(tx, tl);
            row.addView(new IconView(a, IconView.CHEVRON, Theme.TEXT3), new LinearLayout.LayoutParams(Theme.dp(18), Theme.dp(18)));
            row.setOnClickListener(v -> { open = name; render(); });
            g.addView(row);
        }
        TextView add = pill("＋  Yeni çalma listesi", true);
        add.setOnClickListener(v -> Sheet.input(a, "Yeni çalma listesi", "Liste adı", "", "Oluştur", nm -> {
            if (!Playlists.create(nm)) Utils.toast(a, "Bu ad boş ya da zaten var"); else { open = nm.trim(); render(); }
        }));
        list.addView(add, new LinearLayout.LayoutParams(-1, -2));
        TextView hint = Theme.text(a, "Bir müziğe uzun basıp “Favorilere ekle” ya da “Çalma listesine ekle” de. Listenin içinde ▲▼ ile sırayı değiştirirsin; çalma listedeki sırayla gider.", 12, Theme.TEXT3, false);
        LinearLayout.LayoutParams hp = new LinearLayout.LayoutParams(-1, -2);
        hp.topMargin = Theme.dp(12);
        list.addView(hint, hp);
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
        title.setText(name);
        final List<String> paths = Playlists.get(name);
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
        LinearLayout g = group();
        for (int i = 0; i < paths.size(); i++) {
            if (i > 0) divider(g);
            g.addView(trackRow(name, paths, i));
        }
    }

    private View trackRow(final String name, final List<String> paths, final int i) {
        final File f = new File(paths.get(i));
        LinearLayout row = new LinearLayout(a);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setMinimumHeight(Theme.dp(60));
        row.setPadding(Theme.dp(14), Theme.dp(6), Theme.dp(6), Theme.dp(6));
        row.setBackground(Theme.ripple(Theme.rounded(Color.TRANSPARENT, 0), 0));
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
        row.addView(small(IconView.UP, () -> { Playlists.move(name, i, i - 1); render(); }, () -> { Playlists.move(name, i, 0); render(); }), new LinearLayout.LayoutParams(Theme.dp(38), Theme.dp(38)));
        View down = small(IconView.UP, () -> { Playlists.move(name, i, i + 1); render(); }, () -> { Playlists.move(name, i, paths.size() - 1); render(); });
        down.setRotation(180);
        row.addView(down, new LinearLayout.LayoutParams(Theme.dp(38), Theme.dp(38)));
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
    }

    private void listMenu(final String name) {
        Sheet s = new Sheet(a).title(name);
        if (!Playlists.FAV.equals(name)) {
            s.item(IconView.EDIT, "Listeyi yeniden adlandır", () -> Sheet.input(a, "Yeni ad", "Liste adı", name, "Kaydet", nn -> {
                if (Playlists.rename(name, nn)) { open = nn.trim(); render(); } else Utils.toast(a, "Bu ad boş ya da zaten var");
            }));
            s.item(IconView.TRASH, "Listeyi sil", () -> Sheet.confirm(a, "Liste silinsin mi?", name + " silinir (müzik dosyaları silinmez).", "Sil", true, () -> { Playlists.delete(name); open = null; render(); }));
        }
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
                    if (path == null) continue;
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
        labels.add("＋ Yeni liste…");
        Sheet.choose(a, "Hangi listeye eklensin?", labels, i -> {
            final List<String> ps = new ArrayList<>();
            for (File f : files) ps.add(f.getAbsolutePath());
            if (i < names.size()) { int n = Playlists.add(names.get(i), ps); Utils.toast(a, n + " parça eklendi · " + names.get(i)); }
            else Sheet.input(a, "Yeni çalma listesi", "Liste adı", "", "Oluştur", nm -> {
                if (Playlists.create(nm)) { Playlists.add(nm.trim(), ps); Utils.toast(a, "Liste oluşturuldu · " + ps.size() + " parça"); }
                else Utils.toast(a, "Bu ad boş ya da zaten var");
            });
        });
    }

    public static void toggleFav(Activity a, File f) {
        Playlists.init(a);
        boolean now = Playlists.toggleFav(f.getAbsolutePath());
        Utils.toast(a, now ? "Favorilere eklendi" : "Favorilerden çıkarıldı");
    }
}
