package com.muzikyoneticisi;

import android.app.Activity;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.provider.MediaStore;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Pop-up oynatıcının içine açılan kütüphane paneli: kuyruk, yeni eklenenler, tüm şarkılar, albümler ve
 * çalma listeleri. Arama, tek dokunuşla listeye ekleme ve sürükleyerek sıralama burada.
 */
public final class PopupLibrary extends LinearLayout {
    private static final class Song {
        File f; String title = "", artist = "", album = ""; long dur, added; int track;
    }

    private static final String[] TABS = {"Kuyruk", "Yeni eklenenler", "Şarkılar", "Albümler", "Listeler"};
    private static final int QUEUE = 0, NEWEST = 1, SONGS = 2, ALBUMS = 3, LISTS = 4;

    private final Activity a;
    private final Player pl;
    private final List<Song> all = new ArrayList<>();
    private final Map<String, Song> byPath = new HashMap<>();
    private boolean loaded, loading;
    private long loadedAt;

    private int tab = QUEUE;
    private String q = "";
    private List<Song> detailSongs;
    private String detailTitle;
    private String detailList;
    private String virtual;                 // "recent" / "most": çalma geçmişinden sanal listeler
    private String undoList;
    private List<String> undoItems;
    private int limit = 120;
    private String lastKey = "";

    private final LinearLayout tabRow = new LinearLayout(getContext());
    private final LinearLayout actRow = new LinearLayout(getContext());
    private final LinearLayout body = new LinearLayout(getContext());
    private final ScrollView sv;
    private final LinearLayout searchRow;
    private final EditText searchEt;
    private final FrameLayout lockBtn;
    private final IconView lockIcon;
    private final List<TextView> tabViews = new ArrayList<>();

    public PopupLibrary(Activity act, Player player) {
        super(act);
        a = act; pl = player;
        setOrientation(VERTICAL);
        setPadding(0, Theme.dp(8), 0, 0);

        LinearLayout top = new LinearLayout(a);
        top.setGravity(Gravity.CENTER_VERTICAL);
        HorizontalScrollView ths = new HorizontalScrollView(a);
        ths.setHorizontalScrollBarEnabled(false);
        ths.setOverScrollMode(OVER_SCROLL_NEVER);
        tabRow.setGravity(Gravity.CENTER_VERTICAL);
        for (int i = 0; i < TABS.length; i++) {
            final int k = i;
            TextView t = Theme.text(a, TABS[i], 13, Theme.TEXT2, true);
            t.setSingleLine(true);
            t.setPadding(Theme.dp(13), Theme.dp(7), Theme.dp(13), Theme.dp(7));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
            lp.rightMargin = Theme.dp(6);
            tabRow.addView(t, lp);
            tabViews.add(t);
            t.setOnClickListener(v -> { tab = k; detailSongs = null; detailList = null; virtual = null; limit = 120; render(true); });
        }
        ths.addView(tabRow);
        top.addView(ths, new LinearLayout.LayoutParams(0, -2, 1f));

        lockBtn = new FrameLayout(a);
        lockBtn.setBackground(Theme.rippleCircle(0));
        lockIcon = new IconView(a, IconView.UNLOCK, Theme.TEXT2);
        lockBtn.addView(lockIcon, new FrameLayout.LayoutParams(Theme.dp(22), Theme.dp(22), Gravity.CENTER));
        lockBtn.setOnClickListener(v -> {
            Prefs.putFlag("queue_lock", !locked());
            Utils.toast(a, locked() ? "Sıralama kilitlendi" : "Sıralama kilidi açıldı");
            render(false);
        });
        top.addView(lockBtn, new LinearLayout.LayoutParams(Theme.dp(40), Theme.dp(40)));

        FrameLayout sb = new FrameLayout(a);
        sb.setBackground(Theme.rippleCircle(0));
        sb.addView(new IconView(a, IconView.SEARCH, Theme.TEXT), new FrameLayout.LayoutParams(Theme.dp(22), Theme.dp(22), Gravity.CENTER));
        sb.setOnClickListener(v -> toggleSearch());
        top.addView(sb, new LinearLayout.LayoutParams(Theme.dp(40), Theme.dp(40)));
        addView(top, new LinearLayout.LayoutParams(-1, Theme.dp(40)));

        searchRow = new LinearLayout(a);
        searchRow.setGravity(Gravity.CENTER_VERTICAL);
        searchRow.setVisibility(GONE);
        searchEt = new EditText(a);
        searchEt.setSingleLine(true);
        searchEt.setHint(I18n.tr("Ara: şarkı, sanatçı, albüm, liste…"));
        searchEt.setHintTextColor(Theme.TEXT3);
        searchEt.setTextColor(Theme.TEXT);
        searchEt.setTextSize(14);
        searchEt.setBackground(Theme.rounded(Theme.SURFACE3, 14));
        searchEt.setPadding(Theme.dp(14), Theme.dp(8), Theme.dp(14), Theme.dp(8));
        searchEt.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int st, int c, int af) { }
            @Override public void onTextChanged(CharSequence s, int st, int b, int c) { }
            @Override public void afterTextChanged(Editable e) { q = e.toString().trim().toLowerCase(); limit = 120; render(true); }
        });
        searchRow.addView(searchEt, new LinearLayout.LayoutParams(0, -2, 1f));
        LinearLayout.LayoutParams srp = new LinearLayout.LayoutParams(-1, -2);
        srp.topMargin = Theme.dp(6);
        addView(searchRow, srp);

        HorizontalScrollView ahs = new HorizontalScrollView(a);
        ahs.setHorizontalScrollBarEnabled(false);
        ahs.setOverScrollMode(OVER_SCROLL_NEVER);
        actRow.setGravity(Gravity.CENTER_VERTICAL);
        ahs.addView(actRow);
        LinearLayout.LayoutParams ap = new LinearLayout.LayoutParams(-1, -2);
        ap.topMargin = Theme.dp(6);
        addView(ahs, ap);

        sv = new ScrollView(a);
        sv.setOverScrollMode(OVER_SCROLL_NEVER);
        body.setOrientation(VERTICAL);
        sv.addView(body, new ViewGroupLP());
        LinearLayout.LayoutParams svp = new LinearLayout.LayoutParams(-1, 0, 1f);
        svp.topMargin = Theme.dp(6);
        addView(sv, svp);
    }

    private static final class ViewGroupLP extends android.view.ViewGroup.LayoutParams {
        ViewGroupLP() { super(-1, -2); }
    }

    // ------------------------------------------------------------------ dışarıdan

    public View scroller() { return sv; }

    public void open() {
        render(true);
        if (!loaded || System.currentTimeMillis() - loadedAt > 30000) load();
    }

    /** Çalan şarkı / kuyruk değişince satırları tazele. */
    public void onPlayerChanged() {
        if (getVisibility() != VISIBLE) return;
        String key = (pl.current() == null ? "" : pl.current().getAbsolutePath()) + "|" + pl.queue().size() + "|" + pl.index();
        if (key.equals(lastKey)) return;
        render(false);
    }

    // ------------------------------------------------------------------ veri

    private void load() {
        if (loading) return;
        loading = true;
        new Thread(() -> {
            final List<Song> res = new ArrayList<>();
            String[] pr = {MediaStore.Audio.Media.DATA, MediaStore.Audio.Media.TITLE, MediaStore.Audio.Media.ARTIST, MediaStore.Audio.Media.ALBUM,
                    MediaStore.Audio.Media.DURATION, MediaStore.Audio.Media.DATE_ADDED, MediaStore.Audio.Media.TRACK};
            try (Cursor c = a.getContentResolver().query(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, pr,
                    MediaStore.Audio.Media.IS_MUSIC + "!=0 AND " + MediaStore.Audio.Media.DURATION + ">10000", null, null)) {
                while (c != null && c.moveToNext()) {
                    String p = c.getString(0);
                    if (p == null || p.contains("/.") || Blacklist.blocked(p)) continue;
                    Song s = new Song();
                    s.f = new File(p);
                    s.title = nz(c.getString(1), s.f.getName());
                    s.artist = nz(c.getString(2), "");
                    if (s.artist.equals("<unknown>")) s.artist = "";
                    s.album = nz(c.getString(3), "");
                    if (s.album.equals("<unknown>")) s.album = "";
                    s.dur = c.getLong(4); s.added = c.getLong(5); s.track = c.getInt(6);
                    res.add(s);
                }
            } catch (Throwable ignored) { }
            a.runOnUiThread(() -> {
                all.clear(); all.addAll(res);
                byPath.clear();
                for (Song s : all) byPath.put(s.f.getAbsolutePath(), s);
                loaded = true; loading = false; loadedAt = System.currentTimeMillis();
                render(false);
            });
        }).start();
    }

    private static String nz(String s, String d) { return s == null || s.trim().isEmpty() ? d : s.trim(); }

    private Song songOf(File f) {
        Song s = byPath.get(f.getAbsolutePath());
        if (s != null) return s;
        s = new Song();
        s.f = f;
        s.title = f.getName();
        Thumbs.Meta m = Thumbs.get().cachedMeta(f);
        if (m != null) {
            if (!m.title.isEmpty()) s.title = m.title;
            s.artist = m.artist; s.album = m.album; s.dur = m.duration;
        }
        return s;
    }

    private boolean locked() { return Prefs.flag("queue_lock", false); }

    private String target() {
        String t = Prefs.get("pl_target", "");
        Playlists.init(a);
        return t != null && !t.isEmpty() && Playlists.names().contains(t) ? t : null;
    }

    private boolean match(Song s) {
        return q.isEmpty() || s.title.toLowerCase().contains(q) || s.artist.toLowerCase().contains(q)
                || s.album.toLowerCase().contains(q) || s.f.getName().toLowerCase().contains(q);
    }

    private List<Song> filter(List<Song> src) {
        List<Song> r = new ArrayList<>();
        for (Song s : src) if (match(s)) r.add(s);
        return r;
    }

    private List<File> files(List<Song> l) {
        List<File> r = new ArrayList<>();
        for (Song s : l) r.add(s.f);
        return r;
    }

    // ------------------------------------------------------------------ çizim

    private void toggleSearch() {
        boolean on = searchRow.getVisibility() != VISIBLE;
        searchRow.setVisibility(on ? VISIBLE : GONE);
        if (on) {
            if (tab == QUEUE || tab == LISTS && detailList == null) { tab = SONGS; detailSongs = null; detailList = null; }
            searchEt.requestFocus();
            android.view.inputmethod.InputMethodManager im = (android.view.inputmethod.InputMethodManager) a.getSystemService(android.content.Context.INPUT_METHOD_SERVICE);
            if (im != null) im.showSoftInput(searchEt, 0);
            render(true);
        } else {
            searchEt.setText("");
            q = "";
            android.view.inputmethod.InputMethodManager im = (android.view.inputmethod.InputMethodManager) a.getSystemService(android.content.Context.INPUT_METHOD_SERVICE);
            if (im != null) im.hideSoftInputFromWindow(searchEt.getWindowToken(), 0);
            render(true);
        }
    }

    private TextView chip(String s, boolean accent, Runnable r) {
        TextView t = Theme.text(a, s, 12, accent ? Color.WHITE : Theme.TEXT2, true);
        t.setSingleLine(true);
        t.setPadding(Theme.dp(12), Theme.dp(6), Theme.dp(12), Theme.dp(6));
        t.setBackground(Theme.rippleRound(accent ? Theme.ACCENT : Theme.SURFACE3, 14));
        t.setOnClickListener(v -> r.run());
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
        lp.rightMargin = Theme.dp(6);
        actRow.addView(t, lp);
        return t;
    }

    private boolean reorderable() { return q.isEmpty() && (tab == QUEUE || tab == LISTS && detailList != null); }

    private void render(boolean resetScroll) {
        final int sy = sv.getScrollY();
        File cur = pl.current();
        lastKey = (cur == null ? "" : cur.getAbsolutePath()) + "|" + pl.queue().size() + "|" + pl.index();
        for (int i = 0; i < tabViews.size(); i++) {
            boolean on = i == tab;
            tabViews.get(i).setBackground(Theme.rounded(on ? Theme.ACCENT : Theme.SURFACE3, 16));
            tabViews.get(i).setTextColor(on ? Color.WHITE : Theme.TEXT2);
        }
        lockBtn.setVisibility(reorderable() ? VISIBLE : GONE);
        lockIcon.set(locked() ? IconView.LOCK : IconView.UNLOCK);
        lockIcon.tint(locked() ? Theme.ACCENT : Theme.TEXT2);

        actRow.removeAllViews();
        body.removeAllViews();
        Playlists.init(a);

        if (tab == LISTS && detailList == null && virtual == null) renderLists();
        else if (tab == ALBUMS && detailSongs == null) renderAlbums();
        else renderSongs();

        if (resetScroll) sv.post(() -> sv.scrollTo(0, 0));
        else sv.post(() -> sv.scrollTo(0, sy));
    }

    private void hint(String s) {
        TextView t = Theme.text(a, s, 13, Theme.TEXT3, false);
        t.setGravity(Gravity.CENTER);
        t.setPadding(Theme.dp(10), Theme.dp(26), Theme.dp(10), Theme.dp(26));
        body.addView(t, new LinearLayout.LayoutParams(-1, -2));
    }

    // ---- şarkı listeleri (kuyruk, yeni, tüm, albüm içi, liste içi)

    private List<Song> currentSongs() {
        List<Song> src = new ArrayList<>();
        if (tab == LISTS && virtual != null) {
            for (File f : virtual.equals("recent") ? Stats.recentFiles(100) : Stats.mostPlayed(100)) if (f.exists()) src.add(songOf(f));
        } else if (tab == QUEUE) {
            for (File f : pl.queue()) src.add(songOf(f));
        } else if (tab == LISTS && detailList != null) {
            for (String p : Playlists.get(detailList)) src.add(songOf(new File(p)));
        } else if (tab == ALBUMS && detailSongs != null) {
            src.addAll(detailSongs);
        } else if (tab == NEWEST) {
            src.addAll(all);
            Collections.sort(src, (x, y) -> Long.compare(y.added, x.added));
        } else {
            src.addAll(all);
            Collections.sort(src, (x, y) -> x.title.compareToIgnoreCase(y.title));
        }
        return filter(src);
    }

    private void renderSongs() {
        final boolean inList = tab == LISTS && detailList != null;
        final boolean fromLib = tab == NEWEST || tab == SONGS || tab == ALBUMS;
        if (fromLib && !loaded) { hint("Müzikler taranıyor…"); return; }
        final List<Song> songs = currentSongs();

        if (tab == ALBUMS && detailSongs != null) chip("‹ Albümler", false, () -> { detailSongs = null; render(true); });
        if (inList) chip("‹ Listeler", false, () -> { detailList = null; undoItems = null; render(true); });
        if (tab == LISTS && virtual != null) chip("‹ Listeler", false, () -> { virtual = null; render(true); });
        if (!songs.isEmpty()) {
            chip("▶ Çal", true, () -> { pl.play(files(songs), 0); });
            chip("Karıştır", false, () -> { List<File> l = files(songs); Collections.shuffle(l); pl.play(l, 0); });
            chip("Akıllı karıştır", false, () -> pl.play(smartShuffle(files(songs)), 0));
        }
        if (tab == QUEUE && !songs.isEmpty() && q.isEmpty()) chip("Listeye kaydet", false, () -> saveQueueAsList());
        if (fromLib || q.length() > 0) {
            if (!songs.isEmpty()) chip("＋ Hepsini listeye ekle (" + songs.size() + ")", false, () -> addAllToTarget(songs));
            String t = target();
            chip("Hedef liste: " + (t == null ? "seç" : t) + " ▾", false, () -> chooseTarget(() -> render(false)));
        }
        if (inList) {
            if (undoItems != null && detailList.equals(undoList)) chip("↶ Geri al", true, () -> {
                Playlists.replace(undoList, undoItems);
                undoItems = null;
                render(false);
            });
            chip("Sırala ▾", false, () -> sortMenu());
            chip("Temizle ▾", false, () -> cleanMenu());
            chip("Yeniden adlandır", false, () -> renameList(detailList));
            chip("Sil", false, () -> deleteList(detailList));
        }

        String title = tab == ALBUMS && detailTitle != null ? detailTitle : inList ? detailList : virtual != null ? (virtual.equals("recent") ? "Son çalınanlar" : "En çok çalınanlar") : "";
        if (!title.isEmpty()) {
            TextView h = Theme.text(a, title + "  ·  " + songs.size() + " şarkı", 13, Theme.TEXT, true);
            h.setSingleLine(true);
            h.setEllipsize(android.text.TextUtils.TruncateAt.END);
            h.setPadding(Theme.dp(4), Theme.dp(6), Theme.dp(4), Theme.dp(2));
            body.addView(h, new LinearLayout.LayoutParams(-1, -2));
        }
        if (songs.isEmpty()) {
            hint(tab == QUEUE ? "Kuyruk boş. Yeni eklenenler ya da Şarkılar sekmesinden çalmaya başla." : inList ? "Bu liste boş. Şarkılar sekmesinde ＋ ile ekle." : q.isEmpty() ? "Şarkı yok." : "Sonuç yok.");
            return;
        }

        final boolean reorder = reorderable();
        final boolean lk = locked();
        final Set<String> inTarget = new HashSet<>();
        final String tg = target();
        if (tg != null) inTarget.addAll(Playlists.get(tg));
        final List<View> rows = new ArrayList<>();
        final List<View> grips = new ArrayList<>();
        int n = Math.min(limit, songs.size());
        for (int i = 0; i < n; i++) {
            final int idx = i;
            final Song s = songs.get(i);
            View[] pair = songRow(s, reorder, lk, tab == QUEUE || inList, inTarget.contains(s.f.getAbsolutePath()), i, songs);
            rows.add(pair[0]); grips.add(pair[1]);
            body.addView(pair[0], new LinearLayout.LayoutParams(-1, Theme.dp(54)));
        }
        if (songs.size() > n) {
            TextView more = Theme.text(a, "Daha fazla göster (" + (songs.size() - n) + ")", 13, Theme.ACCENT, true);
            more.setGravity(Gravity.CENTER);
            more.setPadding(0, Theme.dp(12), 0, Theme.dp(12));
            more.setOnClickListener(v -> { limit += 200; render(false); });
            body.addView(more, new LinearLayout.LayoutParams(-1, -2));
        }
        if (reorder && !lk && rows.size() > 1 && songs.size() == rows.size()) {
            final boolean isQ = tab == QUEUE;
            final String ln = detailList;
            DragReorder.attach(rows, grips, 0, (from, to) -> {
                if (isQ) pl.moveInQueue(from, to); else Playlists.move(ln, from, to);
                render(false);
            });
        }
    }

    private View[] songRow(final Song s, boolean reorder, boolean lk, boolean removable, boolean inTarget, final int idx, final List<Song> ctx) {
        LinearLayout row = new LinearLayout(a);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(Theme.dp(2), Theme.dp(3), Theme.dp(2), Theme.dp(3));
        boolean now = pl.current() != null && pl.current().equals(s.f);
        row.setBackground(now ? Theme.rounded(0x1A000000 | (Theme.ACCENT & 0x00FFFFFF), 12) : Theme.ripple(Theme.rounded(Color.TRANSPARENT, 0), 12));

        View grip = null;
        if (reorder) {
            IconView g = new IconView(a, IconView.MENU, lk ? 0x55888888 : Theme.TEXT2);
            FrameLayout gh = new FrameLayout(a);
            gh.addView(g, new FrameLayout.LayoutParams(Theme.dp(22), Theme.dp(22), Gravity.CENTER));
            row.addView(gh, new LinearLayout.LayoutParams(Theme.dp(34), -1));
            grip = lk ? null : gh;
            if (lk) gh.setOnClickListener(v -> Utils.toast(a, "Sıralama kilitli; kilidi açınca sürükleyebilirsin"));
        }
        if (grip == null) grip = new View(a);

        ImageView img = new ImageView(a);
        img.setScaleType(ImageView.ScaleType.CENTER_CROP);
        img.setClipToOutline(true);
        img.setBackground(Theme.rounded(Theme.SURFACE3, 10));
        cover(img, s.f);
        row.addView(img, new LinearLayout.LayoutParams(Theme.dp(42), Theme.dp(42)));

        LinearLayout tx = new LinearLayout(a);
        tx.setOrientation(VERTICAL);
        TextView t1 = Theme.text(a, s.title, 14, now ? Theme.ACCENT : Theme.TEXT, true);
        t1.setSingleLine(true);
        t1.setEllipsize(android.text.TextUtils.TruncateAt.END);
        String sub = (s.artist.isEmpty() ? "" : s.artist + "  ·  ") + (s.dur > 0 ? Utils.dur(s.dur) : "");
        TextView t2 = Theme.text(a, sub, 11, Theme.TEXT3, false);
        t2.setSingleLine(true);
        t2.setEllipsize(android.text.TextUtils.TruncateAt.END);
        tx.addView(t1);
        if (!sub.isEmpty()) tx.addView(t2);
        LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(0, -2, 1f);
        tl.leftMargin = Theme.dp(10);
        row.addView(tx, tl);

        FrameLayout act = new FrameLayout(a);
        act.setBackground(Theme.rippleCircle(0));
        if (removable) {
            act.addView(new IconView(a, IconView.CLOSE, Theme.TEXT3), new FrameLayout.LayoutParams(Theme.dp(20), Theme.dp(20), Gravity.CENTER));
            act.setOnClickListener(v -> removeAt(idx));
        } else {
            act.addView(new IconView(a, inTarget ? IconView.CHECK : IconView.PLUS, inTarget ? 0xFF16A34A : Theme.ACCENT), new FrameLayout.LayoutParams(Theme.dp(24), Theme.dp(24), Gravity.CENTER));
            act.setOnClickListener(v -> toggleInTarget(s));
            act.setOnLongClickListener(v -> { chooseTarget(() -> render(false)); return true; });
        }
        row.addView(act, new LinearLayout.LayoutParams(Theme.dp(42), Theme.dp(42)));

        row.setOnClickListener(v -> {
            if (tab == QUEUE) pl.play(new ArrayList<>(pl.queue()), idx);
            else pl.play(files(ctx), idx);
        });
        row.setOnLongClickListener(v -> { songMenu(s); return true; });
        return new View[]{row, grip};
    }

    private void cover(final ImageView iv, final File f) {
        final String key = f.getAbsolutePath();
        iv.setTag(key);
        iv.setImageDrawable(new IconDrawable(IconView.NOTE, Theme.TEXT3));
        Thumbs.get().loadAudio(f, (m, b) -> {
            if (!key.equals(iv.getTag())) return;
            Bitmap bm = b != null ? b : (m != null ? m.cover : null);
            if (bm != null) iv.setImageBitmap(bm);
        });
    }

    private void removeAt(int idx) {
        if (tab == QUEUE) {
            if (idx == pl.index()) { Utils.toast(a, "Çalan şarkı kuyruktan çıkarılamaz"); return; }
            pl.removeFromQueue(idx);
            render(false);
        } else if (detailList != null) {
            snapshot();
            Playlists.removeAt(detailList, idx);
            render(false);
        }
    }

    private void songMenu(final Song s) {
        Sheet sh = new Sheet(a).title(s.title);
        sh.item(IconView.PLAY, "Sonra çal", () -> { pl.playNext(s.f); Utils.toast(a, "Sıradaki: " + s.title); render(false); });
        sh.item(IconView.LIST, "Kuyruğun sonuna ekle", () -> { pl.enqueue(s.f); Utils.toast(a, "Kuyruğa eklendi"); render(false); });
        sh.item(IconView.PLUS, "Listeye ekle…", () -> {
            List<File> one = new ArrayList<>(); one.add(s.f);
            PlaylistView.pickAndAdd(a, one);
        });
        sh.item(IconView.STAR, Playlists.isFav(s.f.getAbsolutePath()) ? "Favorilerden çıkar" : "Favorilere ekle", () -> { PlaylistView.toggleFavQuiet(a, s.f); render(false); });
        sh.show();
    }

    // ---- hedef liste (tek dokunuşla ekleme)

    private void chooseTarget(final Runnable after) {
        Playlists.init(a);
        final List<String> names = Playlists.names();
        List<String> labels = new ArrayList<>();
        for (String n : names) labels.add((Playlists.FAV.equals(n) ? "♥ " : "") + n + "  (" + Playlists.count(n) + ")");
        labels.add("＋ Yeni liste…");
        Sheet.choose(a, "Şarkılar hangi listeye eklensin?", labels, i -> {
            if (i < names.size()) { Prefs.put("pl_target", names.get(i)); Utils.toast(a, "Hedef liste: " + names.get(i)); if (after != null) after.run(); }
            else Sheet.input(a, "Yeni çalma listesi", "Liste adı", "", "Oluştur", nm -> {
                if (Playlists.create(nm)) { Prefs.put("pl_target", nm.trim()); Utils.toast(a, "Liste oluşturuldu · hedef: " + nm.trim()); if (after != null) after.run(); }
                else Utils.toast(a, "Bu ad boş ya da zaten var");
            });
        });
    }

    private void toggleInTarget(final Song s) {
        final String t = target();
        if (t == null) { chooseTarget(() -> toggleInTarget(s)); return; }
        List<String> cur = Playlists.get(t);
        String p = s.f.getAbsolutePath();
        int at = cur.indexOf(p);
        if (at >= 0) { Playlists.removeAt(t, at); Utils.toast(a, "Listeden çıkarıldı · " + t); }
        else {
            List<String> one = new ArrayList<>(); one.add(p);
            Playlists.add(t, one);
            Utils.toast(a, "Eklendi · " + t);
        }
        render(false);
    }

    private void addAllToTarget(final List<Song> songs) {
        final String t = target();
        if (t == null) { chooseTarget(() -> addAllToTarget(songs)); return; }
        List<String> ps = new ArrayList<>();
        for (Song s : songs) ps.add(s.f.getAbsolutePath());
        int n = Playlists.add(t, ps);
        Utils.toast(a, n + " şarkı eklendi · " + t);
        render(false);
    }

    private void saveQueueAsList() {
        final List<String> ps = new ArrayList<>();
        for (File f : pl.queue()) ps.add(f.getAbsolutePath());
        Sheet.input(a, "Kuyruğu listeye kaydet", "Liste adı", "", "Kaydet", nm -> {
            if (Playlists.create(nm)) { Playlists.add(nm.trim(), ps); Prefs.put("pl_target", nm.trim()); Utils.toast(a, "Liste oluşturuldu · " + ps.size() + " parça"); render(false); }
            else Utils.toast(a, "Bu ad boş ya da zaten var");
        });
    }

    private void renameList(final String name) {
        if (name == null || Playlists.FAV.equals(name)) { Utils.toast(a, "Favoriler yeniden adlandırılamaz"); return; }
        Sheet.input(a, "Yeniden adlandır", "Liste adı", name, "Kaydet", nm -> {
            if (Playlists.rename(name, nm)) {
                if (name.equals(Prefs.get("pl_target", ""))) Prefs.put("pl_target", nm.trim());
                detailList = nm.trim();
                render(false);
            } else Utils.toast(a, "Bu ad boş ya da zaten var");
        });
    }

    private void deleteList(final String name) {
        if (name == null || Playlists.FAV.equals(name)) { Utils.toast(a, "Favoriler silinemez"); return; }
        Sheet.confirm(a, "“" + name + "” silinsin mi?", "Şarkı dosyaları silinmez, yalnızca liste kalkar.", "Sil", true, () -> {
            Playlists.delete(name);
            detailList = null;
            render(true);
        });
    }

    // ---- liste araçları: sıralama, temizleme, geri alma, akıllı karıştırma

    private void snapshot() {
        undoList = detailList;
        undoItems = new ArrayList<>(Playlists.get(detailList));
    }

    private List<Song> listSongs() {
        List<Song> r = new ArrayList<>();
        for (String p : Playlists.get(detailList)) r.add(songOf(new File(p)));
        return r;
    }

    private void applySort(java.util.Comparator<Song> c, boolean reverseOnly, boolean shuffle) {
        List<Song> l = listSongs();
        snapshot();
        if (shuffle) Collections.shuffle(l);
        else if (reverseOnly) Collections.reverse(l);
        else Collections.sort(l, c);
        List<String> ps = new ArrayList<>();
        for (Song s : l) ps.add(s.f.getAbsolutePath());
        Playlists.replace(detailList, ps);
        Utils.toast(a, "Sıralandı · geri almak için ↶");
        render(true);
    }

    private void sortMenu() {
        if (detailList == null) return;
        Sheet sh = new Sheet(a).title("Listeyi sırala");
        sh.item(IconView.SORT, "Ada göre (A → Z)", () -> applySort((x, y) -> x.title.compareToIgnoreCase(y.title), false, false));
        sh.item(IconView.SORT, "Sanatçıya göre", () -> applySort((x, y) -> { int c = x.artist.compareToIgnoreCase(y.artist); return c != 0 ? c : x.title.compareToIgnoreCase(y.title); }, false, false));
        sh.item(IconView.SORT, "Albüme göre", () -> applySort((x, y) -> { int c = x.album.compareToIgnoreCase(y.album); return c != 0 ? c : Integer.compare(x.track, y.track); }, false, false));
        sh.item(IconView.CLOCK, "Süre: kısadan uzuna", () -> applySort((x, y) -> Long.compare(x.dur, y.dur), false, false));
        sh.item(IconView.CLOCK, "Süre: uzundan kısaya", () -> applySort((x, y) -> Long.compare(y.dur, x.dur), false, false));
        sh.item(IconView.SORT, "Yeni eklenenler üstte", () -> applySort((x, y) -> Long.compare(y.added, x.added), false, false));
        sh.item(IconView.SWAP, "Sırayı tersine çevir", () -> applySort(null, true, false));
        sh.item(IconView.SHUFFLE, "Karıştır (kalıcı)", () -> applySort(null, false, true));
        sh.show();
    }

    private void cleanMenu() {
        if (detailList == null) return;
        Sheet sh = new Sheet(a).title("Listeyi temizle");
        sh.item(IconView.COPY, "Kopyaları kaldır", () -> {
            List<String> cur = Playlists.get(detailList);
            List<String> out = new ArrayList<>();
            Set<String> seen = new HashSet<>();
            for (String p : cur) {
                File f = new File(p);
                Song s = songOf(f);
                String key = (s.artist + "|" + s.title).toLowerCase() + "|" + s.dur / 2000;
                if (seen.add(p) && seen.add(key)) out.add(p);
            }
            finishClean(cur, out, "kopya");
        });
        sh.item(IconView.BLOCK, "Bulunamayan dosyaları kaldır", () -> {
            List<String> cur = Playlists.get(detailList);
            List<String> out = new ArrayList<>();
            for (String p : cur) if (new File(p).exists()) out.add(p);
            finishClean(cur, out, "kayıp dosya");
        });
        sh.show();
    }

    private void finishClean(List<String> cur, List<String> out, String what) {
        int n = cur.size() - out.size();
        if (n == 0) { Utils.toast(a, "Temizlenecek " + what + " yok"); return; }
        snapshot();
        Playlists.replace(detailList, out);
        Utils.toast(a, n + " " + what + " kaldırıldı · geri almak için ↶");
        render(false);
    }

    /** Karıştırır ama aynı sanatçının şarkılarını mümkün olduğunca arka arkaya getirmez. */
    private List<File> smartShuffle(List<File> in) {
        List<File> l = new ArrayList<>(in);
        Collections.shuffle(l);
        for (int i = 1; i < l.size(); i++) {
            String prev = songOf(l.get(i - 1)).artist.toLowerCase();
            if (prev.isEmpty() || !songOf(l.get(i)).artist.toLowerCase().equals(prev)) continue;
            for (int j = i + 1; j < l.size(); j++) {
                String aj = songOf(l.get(j)).artist.toLowerCase();
                if (!aj.equals(prev)) { Collections.swap(l, i, j); break; }
            }
        }
        return l;
    }

    // ---- albümler

    private void renderAlbums() {
        if (!loaded) { hint("Müzikler taranıyor…"); return; }
        Map<String, List<Song>> g = new LinkedHashMap<>();
        List<Song> src = new ArrayList<>(all);
        Collections.sort(src, (x, y) -> x.album.compareToIgnoreCase(y.album));
        for (Song s : src) {
            if (s.album.isEmpty()) continue;
            if (!q.isEmpty() && !(s.album.toLowerCase().contains(q) || s.artist.toLowerCase().contains(q))) continue;
            List<Song> l = g.get(s.album);
            if (l == null) { l = new ArrayList<>(); g.put(s.album, l); }
            l.add(s);
        }
        if (g.isEmpty()) { hint(q.isEmpty() ? "Albüm bilgisi olan şarkı yok." : "Sonuç yok."); return; }
        int n = 0;
        for (final Map.Entry<String, List<Song>> e : g.entrySet()) {
            if (n++ >= limit) break;
            final List<Song> l = e.getValue();
            Collections.sort(l, (x, y) -> x.track != y.track ? Integer.compare(x.track, y.track) : x.title.compareToIgnoreCase(y.title));
            LinearLayout row = new LinearLayout(a);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(Theme.dp(4), Theme.dp(3), Theme.dp(2), Theme.dp(3));
            row.setBackground(Theme.ripple(Theme.rounded(Color.TRANSPARENT, 0), 12));
            ImageView img = new ImageView(a);
            img.setScaleType(ImageView.ScaleType.CENTER_CROP);
            img.setClipToOutline(true);
            img.setBackground(Theme.rounded(Theme.SURFACE3, 10));
            cover(img, l.get(0).f);
            row.addView(img, new LinearLayout.LayoutParams(Theme.dp(42), Theme.dp(42)));
            LinearLayout tx = new LinearLayout(a);
            tx.setOrientation(VERTICAL);
            TextView t1 = Theme.text(a, e.getKey(), 14, Theme.TEXT, true);
            t1.setSingleLine(true);
            t1.setEllipsize(android.text.TextUtils.TruncateAt.END);
            String ar = l.get(0).artist;
            TextView t2 = Theme.text(a, (ar.isEmpty() ? "" : ar + "  ·  ") + l.size() + " şarkı", 11, Theme.TEXT3, false);
            t2.setSingleLine(true);
            t2.setEllipsize(android.text.TextUtils.TruncateAt.END);
            tx.addView(t1); tx.addView(t2);
            LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(0, -2, 1f);
            tl.leftMargin = Theme.dp(10);
            row.addView(tx, tl);
            row.addView(playBtn(() -> pl.play(files(l), 0)), new LinearLayout.LayoutParams(Theme.dp(42), Theme.dp(42)));
            row.setOnClickListener(v -> { detailSongs = l; detailTitle = e.getKey(); limit = 120; render(true); });
            body.addView(row, new LinearLayout.LayoutParams(-1, Theme.dp(54)));
        }
        if (g.size() > limit) {
            TextView more = Theme.text(a, "Daha fazla göster (" + (g.size() - limit) + ")", 13, Theme.ACCENT, true);
            more.setGravity(Gravity.CENTER);
            more.setPadding(0, Theme.dp(12), 0, Theme.dp(12));
            more.setOnClickListener(v -> { limit += 200; render(false); });
            body.addView(more, new LinearLayout.LayoutParams(-1, -2));
        }
    }

    private View playBtn(final Runnable r) {
        FrameLayout f = new FrameLayout(a);
        f.setBackground(Theme.rippleCircle(0));
        f.addView(new IconView(a, IconView.PLAY, Theme.ACCENT), new FrameLayout.LayoutParams(Theme.dp(22), Theme.dp(22), Gravity.CENTER));
        f.setOnClickListener(v -> r.run());
        return f;
    }

    // ---- listeler

    private void renderLists() {
        chip("＋ Yeni liste", true, () -> Sheet.input(a, "Yeni çalma listesi", "Liste adı", "", "Oluştur", nm -> {
            if (Playlists.create(nm)) { Prefs.put("pl_target", nm.trim()); Utils.toast(a, "Liste oluşturuldu · şarkı eklemek için Şarkılar sekmesinde ＋ kullan"); render(false); }
            else Utils.toast(a, "Bu ad boş ya da zaten var");
        }));
        chip("Şarkı ekle", false, () -> { tab = NEWEST; limit = 120; render(true); });
        chip("Son çalınanlar", false, () -> { virtual = "recent"; limit = 120; render(true); });
        chip("En çok çalınanlar", false, () -> { virtual = "most"; limit = 120; render(true); });
        final String tg = target();
        List<String> names = Playlists.names();
        int shownN = 0;
        for (final String nm : names) {
            if (!q.isEmpty() && !nm.toLowerCase().contains(q)) continue;
            shownN++;
            LinearLayout row = new LinearLayout(a);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(Theme.dp(4), Theme.dp(3), Theme.dp(2), Theme.dp(3));
            row.setBackground(Theme.ripple(Theme.rounded(Color.TRANSPARENT, 0), 12));
            boolean fav = Playlists.FAV.equals(nm);
            FrameLayout tile = new FrameLayout(a);
            tile.setBackground(Theme.rounded(fav ? 0xFFEAB308 : 0xFF62D2CF, 10));
            tile.addView(new IconView(a, fav ? IconView.STAR : IconView.LIST, Color.WHITE), new FrameLayout.LayoutParams(Theme.dp(22), Theme.dp(22), Gravity.CENTER));
            row.addView(tile, new LinearLayout.LayoutParams(Theme.dp(42), Theme.dp(42)));
            LinearLayout tx = new LinearLayout(a);
            tx.setOrientation(VERTICAL);
            TextView t1 = Theme.text(a, nm, 14, Theme.TEXT, true);
            t1.setSingleLine(true);
            t1.setEllipsize(android.text.TextUtils.TruncateAt.END);
            TextView t2 = Theme.text(a, Playlists.count(nm) + " parça" + (nm.equals(tg) ? "  ·  hedef liste" : ""), 11, nm.equals(tg) ? 0xFF16A34A : Theme.TEXT3, false);
            tx.addView(t1); tx.addView(t2);
            LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(0, -2, 1f);
            tl.leftMargin = Theme.dp(10);
            row.addView(tx, tl);
            row.addView(playBtn(() -> {
                List<String> ps = Playlists.get(nm);
                if (ps.isEmpty()) { Utils.toast(a, "Liste boş"); return; }
                List<File> fl = new ArrayList<>();
                for (String p : ps) fl.add(new File(p));
                pl.play(fl, 0);
            }), new LinearLayout.LayoutParams(Theme.dp(42), Theme.dp(42)));
            row.setOnClickListener(v -> { detailList = nm; limit = 120; render(true); });
            row.setOnLongClickListener(v -> {
                Sheet sh = new Sheet(a).title(nm);
                sh.item(IconView.CHECK, "Hedef liste yap (＋ ile buraya eklenir)", () -> { Prefs.put("pl_target", nm); render(false); });
                if (!fav) {
                    sh.item(IconView.EDIT, "Yeniden adlandır", () -> renameList(nm));
                    sh.item(IconView.TRASH, "Listeyi sil", () -> deleteList(nm));
                }
                sh.show();
                return true;
            });
            body.addView(row, new LinearLayout.LayoutParams(-1, Theme.dp(54)));
        }
        if (shownN == 0) hint("Liste bulunamadı.");
    }
}
