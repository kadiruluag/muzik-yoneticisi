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
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;
import java.io.File;
import java.text.Collator;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Müzik kütüphanesi: şarkılar, albümler, sanatçılar, çalma listeleri ve kuyruk; sıralama ve arama. */
public final class LibraryView extends FrameLayout implements Player.Listener {
    public interface Host { void close(); void openPlaylists(String name); }

    private static final class Song {
        File f; String title, artist, album; long dur, added, size; int track;
    }

    private static final class Row {
        int kind;              // 0 şarkı, 1 grup (albüm/sanatçı), 2 liste, 3 harf başlığı
        String title, sub, right;
        Song song; List<Song> group; String list;
    }

    private static final int SONGS = 0, ALBUMS = 1, ARTISTS = 2, LISTS = 3, QUEUE = 4;
    private static final String[] TABS = {"Şarkılar", "Albümler", "Sanatçılar", "Listeler", "Kuyruk"};
    private static final String[][] SORTS = {
            {"Ad", "Sanatçı", "Albüm", "Süre", "Yeni eklenen", "Boyut"},
            {"Ad", "Sanatçı", "Şarkı sayısı"},
            {"Ad", "Şarkı sayısı"}};

    private final Activity a;
    private final Host host;
    private final Player pl;
    private final List<Song> all = new ArrayList<>();
    private List<Row> rows = new ArrayList<>();
    private final ListView lv;
    private final TextView status, title;
    private final LinearLayout sortRow;
    private final EditText search;
    private final LinearLayout detailBar;
    private final TextView detailName;
    private final Collator col = Collator.getInstance(new Locale("tr", "TR"));
    private int tab = SONGS;
    private final int[] sortIdx = {0, 0, 0};
    private final boolean[] desc = {false, false, false};
    private String q = "";
    private List<Song> detail;      // albüm/sanatçı içi
    private String detailTitle = "";
    private boolean loaded;
    private int dragPos = -1;
    private FrameLayout lockBtn;
    private IconView lockIcon;

    private boolean locked() { return Prefs.flag("queue_lock", false); }

    private void updateLock() {
        if (lockBtn == null) return;
        lockBtn.setVisibility(tab == QUEUE && detail == null ? VISIBLE : GONE);
        lockIcon.set(locked() ? IconView.LOCK : IconView.UNLOCK);
        lockIcon.tint(locked() ? Theme.ACCENT : Theme.TEXT2);
    }
    private final List<TextView> tabViews = new ArrayList<>();
    private final List<View> tabInd = new ArrayList<>();
    private LinearLayout searchBox, metaBtns;

    private static android.graphics.Typeface medium() { return android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.NORMAL); }
    private static android.graphics.Typeface regular() { return android.graphics.Typeface.create("sans-serif", android.graphics.Typeface.NORMAL); }
    private static android.graphics.Typeface heavy() { return android.graphics.Typeface.create("sans-serif-black", android.graphics.Typeface.NORMAL); }
    private final Adapter adapter = new Adapter();
    private final android.os.Handler h = new android.os.Handler(android.os.Looper.getMainLooper());

    /** Dışarıdan sekme seç (0 şarkılar, 1 albümler, 2 sanatçılar, 3 listeler, 4 kuyruk). */
    /** Arama kutusuna odaklanır ve klavyeyi açar. */
    public void focusSearch() {
        search.postDelayed(() -> {
            search.requestFocus();
            android.view.inputmethod.InputMethodManager im = (android.view.inputmethod.InputMethodManager) search.getContext().getSystemService(android.content.Context.INPUT_METHOD_SERVICE);
            if (im != null) im.showSoftInput(search, 0);
        }, 350);
    }

    public void setTab(int k) { tab = k; detail = null; rebuild(); }

    public LibraryView(Activity a, Host host) {
        super(a);
        this.a = a;
        this.host = host;
        this.pl = Player.get(a);
        Playlists.init(a);
        setBackground(Theme.pageBg(a));
        setClickable(true);
        LinearLayout colv = new LinearLayout(a);
        colv.setOrientation(LinearLayout.VERTICAL);

        LinearLayout bar = new LinearLayout(a);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(Theme.dp(6), Theme.dp(8), Theme.dp(8), Theme.dp(2));
        FrameLayout back = new FrameLayout(a);
        back.setBackground(Theme.rippleCircle(0));
        back.addView(new IconView(a, IconView.BACK, Theme.TEXT), new FrameLayout.LayoutParams(Theme.dp(24), Theme.dp(24), Gravity.CENTER));
        back.setOnClickListener(v -> back());
        bar.addView(back, new LinearLayout.LayoutParams(Theme.dp(48), Theme.dp(48)));
        title = Theme.text(a, "Müzik kütüphanesi", 30, Theme.TEXT, false);
        title.setTypeface(heavy());
        title.setLetterSpacing(-0.02f);
        title.setSingleLine(true);
        title.setEllipsize(android.text.TextUtils.TruncateAt.END);
        bar.addView(new View(a), new LinearLayout.LayoutParams(0, 1, 1f));
        lockBtn = new FrameLayout(a);
        lockBtn.setBackground(Theme.rippleCircle(0));
        lockIcon = new IconView(a, IconView.UNLOCK, Theme.TEXT2);
        lockBtn.addView(lockIcon, new FrameLayout.LayoutParams(Theme.dp(26), Theme.dp(26), Gravity.CENTER));
        lockBtn.setOnClickListener(v -> {
            Prefs.putFlag("queue_lock", !Prefs.flag("queue_lock", false));
            updateLock();
            adapter.notifyDataSetChanged();
            Utils.toast(a, Prefs.flag("queue_lock", false) ? "Sıralama kilitlendi" : "Sıralama kilidi açıldı");
        });
        bar.addView(lockBtn, new LinearLayout.LayoutParams(Theme.dp(48), Theme.dp(48)));
        colv.addView(bar, new LinearLayout.LayoutParams(-1, -2));
        title.setPadding(Theme.dp(20), Theme.dp(0), Theme.dp(20), Theme.dp(6));
        colv.addView(title, new LinearLayout.LayoutParams(-1, -2));

        HorizontalScrollView ths = new HorizontalScrollView(a);
        ths.setHorizontalScrollBarEnabled(false);
        LinearLayout tr = new LinearLayout(a);
        tr.setPadding(Theme.dp(12), Theme.dp(2), Theme.dp(12), 0);
        for (int i = 0; i < TABS.length; i++) {
            final int k = i;
            LinearLayout cell = new LinearLayout(a);
            cell.setOrientation(LinearLayout.VERTICAL);
            cell.setGravity(Gravity.CENTER_HORIZONTAL);
            TextView t = Theme.text(a, TABS[i], 16, Theme.TEXT3, false);
            t.setTypeface(medium());
            t.setPadding(Theme.dp(10), Theme.dp(10), Theme.dp(10), Theme.dp(8));
            cell.addView(t, new LinearLayout.LayoutParams(-2, -2));
            View ind = new View(a);
            cell.addView(ind, new LinearLayout.LayoutParams(Theme.dp(22), Theme.dp(3)));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
            lp.rightMargin = Theme.dp(6);
            tr.addView(cell, lp);
            tabViews.add(t);
            tabInd.add(ind);
            cell.setOnClickListener(v -> { tab = k; detail = null; rebuild(); });
        }
        ths.addView(tr);
        colv.addView(ths, new LinearLayout.LayoutParams(-1, -2));
        View hair = new View(a);
        hair.setBackgroundColor((Theme.TEXT3 & 0x00FFFFFF) | 0x26000000);
        colv.addView(hair, new LinearLayout.LayoutParams(-1, Math.max(1, Theme.dp(1) / 2)));

        search = new EditText(a);
        search.setHint("Şarkı, sanatçı veya albüm ara");
        search.setHintTextColor(Theme.TEXT3);
        search.setTextColor(Theme.TEXT);
        search.setTextSize(15);
        search.setTypeface(regular());
        search.setSingleLine(true);
        search.setBackground(null);
        search.setPadding(Theme.dp(10), 0, Theme.dp(14), 0);
        searchBox = new LinearLayout(a);
        searchBox.setGravity(Gravity.CENTER_VERTICAL);
        searchBox.setBackground(Theme.rounded(Theme.SURFACE2, 22));
        searchBox.setPadding(Theme.dp(14), 0, 0, 0);
        searchBox.addView(new IconView(a, IconView.SEARCH, Theme.TEXT3), new LinearLayout.LayoutParams(Theme.dp(20), Theme.dp(20)));
        searchBox.addView(search, new LinearLayout.LayoutParams(0, -1, 1f));
        LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(-1, Theme.dp(44));
        sp.setMargins(Theme.dp(16), Theme.dp(12), Theme.dp(16), Theme.dp(2));
        colv.addView(searchBox, sp);
        search.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int x, int y, int z) { }
            @Override public void onTextChanged(CharSequence s, int x, int y, int z) { }
            @Override public void afterTextChanged(Editable s) { q = s.toString().trim().toLowerCase(Locale.getDefault()); rebuildRows(); }
        });

        HorizontalScrollView shs = new HorizontalScrollView(a);
        shs.setHorizontalScrollBarEnabled(false);
        sortRow = new LinearLayout(a);
        sortRow.setPadding(Theme.dp(16), Theme.dp(10), Theme.dp(12), Theme.dp(2));
        shs.addView(sortRow);
        colv.addView(shs, new LinearLayout.LayoutParams(-1, -2));

        detailBar = new LinearLayout(a);
        detailBar.setGravity(Gravity.CENTER_VERTICAL);
        detailBar.setPadding(Theme.dp(16), Theme.dp(6), Theme.dp(16), Theme.dp(4));
        detailName = Theme.text(a, "", 16, Theme.TEXT, true);
        detailName.setSingleLine(true);
        detailBar.addView(detailName, new LinearLayout.LayoutParams(0, -2, 1f));
        detailBar.addView(pill("Çal", true, () -> playGroup(false)), new LinearLayout.LayoutParams(-2, -2));
        LinearLayout.LayoutParams shl = new LinearLayout.LayoutParams(-2, -2);
        shl.leftMargin = Theme.dp(8);
        detailBar.addView(pill("Karışık", false, () -> playGroup(true)), shl);
        colv.addView(detailBar, new LinearLayout.LayoutParams(-1, -2));

        status = Theme.text(a, "", 13, Theme.TEXT3, false);
        status.setTypeface(regular());
        LinearLayout metaRow = new LinearLayout(a);
        metaRow.setGravity(Gravity.CENTER_VERTICAL);
        metaRow.setPadding(Theme.dp(20), Theme.dp(8), Theme.dp(16), Theme.dp(6));
        metaRow.addView(status, new LinearLayout.LayoutParams(0, -2, 1f));
        metaBtns = new LinearLayout(a);
        metaBtns.addView(pill("▶  Çal", true, () -> playAll(false)), new LinearLayout.LayoutParams(-2, -2));
        LinearLayout.LayoutParams mb2 = new LinearLayout.LayoutParams(-2, -2);
        mb2.leftMargin = Theme.dp(8);
        metaBtns.addView(pill("⤮  Karıştır", false, () -> playAll(true)), mb2);
        metaRow.addView(metaBtns, new LinearLayout.LayoutParams(-2, -2));
        colv.addView(metaRow, new LinearLayout.LayoutParams(-1, -2));

        lv = new ListView(a);
        lv.setDivider(null);
        lv.setSelector(new android.graphics.drawable.ColorDrawable(Color.TRANSPARENT));
        lv.setOverScrollMode(View.OVER_SCROLL_NEVER);
        lv.setVerticalScrollBarEnabled(true);
        lv.setScrollBarStyle(View.SCROLLBARS_OUTSIDE_OVERLAY);
        lv.setScrollBarSize(Theme.dp(4));
        lv.setScrollbarFadingEnabled(true);
        lv.setScrollBarDefaultDelayBeforeFade(600);
        lv.setFastScrollEnabled(true);
        lv.setFastScrollAlwaysVisible(false);
        lv.setClipToPadding(false);
        lv.setPadding(0, 0, 0, Theme.dp(24));
        lv.setAdapter(adapter);
        lv.setOnItemClickListener((p, v, pos, id) -> click(rows.get(pos)));
        final int slopL = android.view.ViewConfiguration.get(a).getScaledTouchSlop();
        final int[] dstate = {-1, 0};   // sürüklenecek konum, başlangıç y
        final Runnable[] fireL = new Runnable[1];
        lv.setOnTouchListener((v, e) -> {
            if (tab != QUEUE || detail != null) return false;
            switch (e.getActionMasked()) {
                case android.view.MotionEvent.ACTION_DOWN: {
                    int p = lv.pointToPosition((int) e.getX(), (int) e.getY());
                    dstate[0] = p; dstate[1] = (int) e.getY();
                    dragPos = -1;
                    if (fireL[0] != null) lv.removeCallbacks(fireL[0]);
                    if (locked()) return false;
                    boolean onGrip = e.getX() < lv.getPaddingLeft() + Theme.dp(44);
                    if (p >= 0 && onGrip) {
                        dragPos = p;
                        lv.performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS);
                        lv.requestDisallowInterceptTouchEvent(true);
                        adapter.notifyDataSetChanged();
                        return true;
                    }
                    if (p >= 0) {
                        fireL[0] = () -> {
                            dragPos = dstate[0];
                            lv.performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS);
                            lv.requestDisallowInterceptTouchEvent(true);
                            adapter.notifyDataSetChanged();
                        };
                        lv.postDelayed(fireL[0], 380);
                    }
                    return false;
                }
                case android.view.MotionEvent.ACTION_MOVE: {
                    if (dragPos < 0) {
                        if (Math.abs(e.getY() - dstate[1]) > slopL * 2 && fireL[0] != null) lv.removeCallbacks(fireL[0]);
                        return false;
                    }
                    int y = (int) e.getY();
                    int tpos = lv.pointToPosition(lv.getWidth() / 2, Math.max(0, Math.min(lv.getHeight() - 1, y)));
                    if (tpos >= 0 && tpos != dragPos && tpos < rows.size()) {
                        pl.moveInQueue(dragPos, tpos);
                        Row r = rows.remove(dragPos);
                        rows.add(tpos, r);
                        dragPos = tpos;
                        lv.performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK);
                        adapter.notifyDataSetChanged();
                    }
                    if (y < Theme.dp(70)) lv.scrollListBy(-Theme.dp(10));
                    else if (y > lv.getHeight() - Theme.dp(70)) lv.scrollListBy(Theme.dp(10));
                    return true;
                }
                case android.view.MotionEvent.ACTION_UP:
                case android.view.MotionEvent.ACTION_CANCEL: {
                    if (fireL[0] != null) lv.removeCallbacks(fireL[0]);
                    if (dragPos < 0) return false;
                    dragPos = -1;
                    adapter.notifyDataSetChanged();
                    android.view.MotionEvent cn = android.view.MotionEvent.obtain(e);
                    cn.setAction(android.view.MotionEvent.ACTION_CANCEL);
                    lv.onTouchEvent(cn);
                    cn.recycle();
                    rebuildRows();
                    return true;
                }
            }
            return false;
        });
        lv.setOnItemLongClickListener((p, v, pos, id) -> { longClick(rows.get(pos)); return true; });
        colv.addView(lv, new LinearLayout.LayoutParams(-1, 0, 1f));
        addView(colv, new FrameLayout.LayoutParams(-1, -1));

        load();
    }

    @Override protected void onAttachedToWindow() { super.onAttachedToWindow(); pl.addListener(this); }
    @Override protected void onDetachedFromWindow() { pl.removeListener(this); super.onDetachedFromWindow(); }
    @Override public void onPlayerChanged() { if (tab == QUEUE || tab == SONGS || detail != null) adapter.notifyDataSetChanged(); }

    public void back() {
        if (detail != null) { detail = null; rebuild(); return; }
        host.close();
    }

    private TextView pill(String s, boolean primary, Runnable r) {
        TextView t = Theme.text(a, s, 13, primary ? Color.WHITE : Theme.TEXT2, false);
        t.setTypeface(medium());
        t.setGravity(Gravity.CENTER);
        t.setPadding(Theme.dp(14), Theme.dp(7), Theme.dp(14), Theme.dp(7));
        t.setBackground(primary ? Theme.ripple(Theme.accentGradient(16), 16) : Theme.rippleRound(Theme.SURFACE3, 16));
        t.setOnClickListener(v -> r.run());
        return t;
    }

    // ------------------------------------------------------------------ veri

    private void load() {
        status.setText("Müzikler taranıyor…");
        new Thread(() -> {
            final List<Song> res = new ArrayList<>();
            String[] pr = {MediaStore.Audio.Media.DATA, MediaStore.Audio.Media.TITLE, MediaStore.Audio.Media.ARTIST, MediaStore.Audio.Media.ALBUM,
                    MediaStore.Audio.Media.DURATION, MediaStore.Audio.Media.DATE_ADDED, MediaStore.Audio.Media.SIZE, MediaStore.Audio.Media.TRACK};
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
                    s.dur = c.getLong(4); s.added = c.getLong(5); s.size = c.getLong(6); s.track = c.getInt(7);
                    res.add(s);
                }
            } catch (Throwable ignored) { }
            a.runOnUiThread(() -> { all.clear(); all.addAll(res); loaded = true; rebuild(); });
        }).start();
    }

    private static String nz(String s, String d) { return s == null || s.trim().isEmpty() ? d : s.trim(); }

    // ------------------------------------------------------------------ liste kurma

    private void rebuild() {
        updateLock();
        for (int i = 0; i < tabViews.size(); i++) {
            boolean on = i == tab && detail == null || (detail != null && i == tab);
            tabViews.get(i).setTextColor(on ? Theme.TEXT : Theme.TEXT3);
            tabViews.get(i).setTypeface(on ? android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.BOLD) : medium());
            tabInd.get(i).setBackground(Theme.rounded(on ? Theme.ACCENT : Color.TRANSPARENT, 2));
        }
        title.setText(detail != null ? detailTitle : "Müzik kütüphanesi");
        detailBar.setVisibility(detail != null ? VISIBLE : GONE);
        detailName.setText(detailTitle);
        searchBox.setVisibility(tab == LISTS || tab == QUEUE ? GONE : VISIBLE);
        metaBtns.setVisibility(tab == SONGS && detail == null ? VISIBLE : GONE);
        // sıralama çipleri
        sortRow.removeAllViews();
        int si = tab == SONGS || detail != null ? 0 : tab == ALBUMS ? 1 : tab == ARTISTS ? 2 : -1;
        if (si >= 0 && detail == null) {
            String[] names = SORTS[si];
            for (int i = 0; i < names.length; i++) {
                final int k = i, sidx = si;
                boolean on = sortIdx[si] == i;
                TextView c = Theme.text(a, names[i] + (on ? (desc[si] ? "  ↓" : "  ↑") : ""), 13, on ? Theme.ACCENT : Theme.TEXT2, false);
                c.setTypeface(medium());
                c.setPadding(Theme.dp(14), Theme.dp(7), Theme.dp(14), Theme.dp(7));
                c.setBackground(Theme.rounded(on ? ((Theme.ACCENT & 0x00FFFFFF) | 0x26000000) : Theme.SURFACE2, 16));
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
                lp.rightMargin = Theme.dp(8);
                sortRow.addView(c, lp);
                c.setOnClickListener(v -> {
                    if (sortIdx[sidx] == k) desc[sidx] = !desc[sidx]; else { sortIdx[sidx] = k; desc[sidx] = k == 3 || k == 4 || k == 5 && sidx == 0; }
                    rebuild();
                });
            }
        }
        sortRow.setVisibility(sortRow.getChildCount() > 0 ? VISIBLE : GONE);
        rebuildRows();
    }

    private List<Song> filtered(List<Song> src) {
        if (q.isEmpty()) return new ArrayList<>(src);
        List<Song> r = new ArrayList<>();
        for (Song s : src) if (s.title.toLowerCase().contains(q) || s.artist.toLowerCase().contains(q) || s.album.toLowerCase().contains(q)) r.add(s);
        return r;
    }

    private void sortSongs(List<Song> l, int by, boolean d) {
        Comparator<Song> cmp;
        switch (by) {
            case 1: cmp = (x, y) -> col.compare(x.artist, y.artist); break;
            case 2: cmp = (x, y) -> col.compare(x.album, y.album); break;
            case 3: cmp = (x, y) -> Long.compare(x.dur, y.dur); break;
            case 4: cmp = (x, y) -> Long.compare(x.added, y.added); break;
            case 5: cmp = (x, y) -> Long.compare(x.size, y.size); break;
            default: cmp = (x, y) -> col.compare(x.title, y.title); break;
        }
        Collections.sort(l, d ? Collections.reverseOrder(cmp) : cmp);
    }

    /** Ada (ya da sanatçıya) göre sıralıyken A, B, C… harf başlıkları ekler. */
    private List<Row> withHeaders(List<Row> in, java.util.function.Function<Row, String> key) {
        List<Row> out = new ArrayList<>();
        String last = null;
        for (Row r : in) {
            String k = key.apply(r);
            String L = k == null || k.trim().isEmpty() ? "#" : k.trim().substring(0, 1).toUpperCase(new Locale("tr", "TR"));
            if (!Character.isLetter(L.charAt(0))) L = "#";
            if (!L.equals(last)) { Row h = new Row(); h.kind = 3; h.title = L; out.add(h); last = L; }
            out.add(r);
        }
        return out;
    }

    private void playAll(boolean shuffle) {
        List<Song> src = new ArrayList<>();
        for (Row x : rows) if (x.kind == 0 && x.song != null) src.add(x.song);
        if (src.isEmpty()) return;
        List<File> fl = files(src);
        if (shuffle) Collections.shuffle(fl);
        pl.play(fl, 0);
        if (a instanceof MainActivity) ((MainActivity) a).showPlayerOnTop();
    }

    private static String dur(long ms) { long s = ms / 1000; return (s / 60) + ":" + (s % 60 < 10 ? "0" : "") + (s % 60); }

    private Row songRow(Song s) {
        Row r = new Row();
        r.kind = 0; r.song = s; r.title = s.title;
        r.sub = (s.artist.isEmpty() ? "" : s.artist) + (s.album.isEmpty() ? "" : (s.artist.isEmpty() ? "" : "  ·  ") + s.album);
        r.right = dur(s.dur);
        return r;
    }

    private void rebuildRows() {
        List<Row> out = new ArrayList<>();
        String st = "";
        if (!loaded && tab != LISTS && tab != QUEUE) { rows = out; adapter.notifyDataSetChanged(); return; }
        if (detail != null) {
            List<Song> l = filtered(detail);
            Collections.sort(l, (x, y) -> x.track != y.track && x.track > 0 && y.track > 0 ? Integer.compare(x.track, y.track) : col.compare(x.title, y.title));
            for (Song s : l) out.add(songRow(s));
            st = l.size() + " şarkı";
        } else if (tab == SONGS) {
            List<Song> l = filtered(all);
            sortSongs(l, sortIdx[0], desc[0]);
            for (Song s : l) out.add(songRow(s));
            if (q.isEmpty() && (sortIdx[0] == 0 || sortIdx[0] == 1)) out = withHeaders(out, r -> sortIdx[0] == 1 ? r.song.artist : r.song.title);
            st = l.size() + " şarkı";
        } else if (tab == ALBUMS || tab == ARTISTS) {
            Map<String, List<Song>> g = new LinkedHashMap<>();
            for (Song s : filtered(all)) {
                String k = tab == ALBUMS ? (s.album.isEmpty() ? "Bilinmeyen albüm" : s.album) : (s.artist.isEmpty() ? "Bilinmeyen sanatçı" : s.artist);
                List<Song> l = g.get(k);
                if (l == null) { l = new ArrayList<>(); g.put(k, l); }
                l.add(s);
            }
            List<Map.Entry<String, List<Song>>> es = new ArrayList<>(g.entrySet());
            final int si = tab == ALBUMS ? 1 : 2, by = sortIdx[si];
            final boolean d = desc[si];
            Comparator<Map.Entry<String, List<Song>>> cmp;
            if (tab == ALBUMS && by == 1) cmp = (x, y) -> col.compare(x.getValue().get(0).artist, y.getValue().get(0).artist);
            else if ((tab == ALBUMS && by == 2) || (tab == ARTISTS && by == 1)) cmp = (x, y) -> Integer.compare(x.getValue().size(), y.getValue().size());
            else cmp = (x, y) -> col.compare(x.getKey(), y.getKey());
            Collections.sort(es, d ? Collections.reverseOrder(cmp) : cmp);
            for (Map.Entry<String, List<Song>> e : es) {
                Row r = new Row();
                r.kind = 1; r.title = e.getKey(); r.group = e.getValue();
                String ar = e.getValue().get(0).artist;
                r.sub = (tab == ALBUMS && !ar.isEmpty() ? ar + "  ·  " : "") + e.getValue().size() + " şarkı";
                out.add(r);
            }
            if (q.isEmpty() && sortIdx[si] == 0) out = withHeaders(out, r -> r.title);
            st = es.size() + (tab == ALBUMS ? " albüm" : " sanatçı");
        } else if (tab == LISTS) {
            for (String n : Playlists.names()) {
                Row r = new Row();
                r.kind = 2; r.list = n; r.title = n; r.sub = Playlists.count(n) + " parça";
                out.add(r);
            }
            st = "Dokununca liste açılır; sıralama ve düzenleme orada.";
        } else {
            List<File> qf = pl.queue();
            for (int i = 0; i < qf.size(); i++) {
                File f = qf.get(i);
                Song s = null;
                for (Song x : all) if (x.f.equals(f)) { s = x; break; }
                if (s == null) { s = new Song(); s.f = f; s.title = f.getName(); s.artist = ""; s.album = ""; }
                out.add(songRow(s));
            }
            st = qf.isEmpty() ? "Kuyruk boş." : qf.size() + " şarkı  ·  sıralamak için soldaki ≡ çubuğunu sürükle" + (locked() ? "  ·  kilitli" : "");
        }
        rows = out;
        status.setText(st);
        adapter.notifyDataSetChanged();
        if (detail == null) lv.setSelection(0);
    }

    // ------------------------------------------------------------------ eylemler

    private List<File> files(List<Song> l) { List<File> r = new ArrayList<>(); for (Song s : l) r.add(s.f); return r; }

    private void playGroup(boolean shuffle) {
        if (detail == null || detail.isEmpty()) return;
        List<File> q = new ArrayList<>(files(detail));
        Collections.sort(q, (x, y) -> 0);
        if (shuffle) Collections.shuffle(q);
        pl.play(q, 0);
        Utils.toast(a, shuffle ? "Karışık çalıyor" : "Çalıyor");
        if (a instanceof MainActivity) ((MainActivity) a).showPlayerOnTop();
    }

    private void click(Row r) {
        if (r.kind == 3) return;
        if (r.kind == 2) { host.openPlaylists(r.list); return; }
        if (r.kind == 1) { detail = r.group; detailTitle = r.title; q = ""; search.setText(""); rebuild(); return; }
        if (tab == QUEUE) {
            int i = rows.indexOf(r);
            pl.play(new ArrayList<>(pl.queue()), i);
            return;
        }
        List<Song> src = new ArrayList<>();
        for (Row x : rows) if (x.kind == 0 && x.song != null) src.add(x.song);
        pl.play(files(src), src.indexOf(r.song));
        if (a instanceof MainActivity) ((MainActivity) a).showPlayerOnTop();
    }

    private void longClick(final Row r) {
        if (r.kind != 0 || r.song == null || tab == QUEUE) return;
        final File f = r.song.f;
        Sheet sh = new Sheet(a).title(r.title);
        sh.item(IconView.PLAY, "Çal", () -> click(r));
        sh.item(IconView.STAR, Playlists.isFav(f.getAbsolutePath()) ? "Favorilerden çıkar" : "Favorilere ekle", () -> { PlaylistView.toggleFav(a, f); adapter.notifyDataSetChanged(); });
        sh.item(IconView.LIST, "Çalma listesine ekle…", () -> { List<File> one = new ArrayList<>(); one.add(f); PlaylistView.pickAndAdd(a, one); });
        sh.item(IconView.SEARCH, "YouTube’da ara", () -> Utils.youtubeSearch(a, f));
        sh.show();
    }

    // ------------------------------------------------------------------ adaptör

    private final class Adapter extends BaseAdapter {
        @Override public int getCount() { return rows.size(); }
        @Override public Object getItem(int i) { return rows.get(i); }
        @Override public long getItemId(int i) { return i; }
        @Override public int getViewTypeCount() { return 2; }
        @Override public int getItemViewType(int i) { return rows.get(i).kind == 3 ? 1 : 0; }
        @Override public boolean isEnabled(int i) { return rows.get(i).kind != 3; }

        @Override public View getView(int pos, View cv, ViewGroup parent) {
            final Row r = rows.get(pos);
            if (r.kind == 3) {
                TextView h = cv instanceof TextView ? (TextView) cv : null;
                if (h == null) {
                    h = Theme.text(a, "", 13, Theme.ACCENT, false);
                    h.setTypeface(android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.BOLD));
                    h.setLetterSpacing(0.12f);
                    h.setPadding(Theme.dp(22), Theme.dp(18), Theme.dp(20), Theme.dp(6));
                }
                h.setText(r.title);
                return h;
            }
            LinearLayout outer;
            LinearLayout row;
            ImageView img;
            TextView t1, t2, rt;
            if (cv == null) {
                outer = new LinearLayout(a);
                outer.setOrientation(LinearLayout.VERTICAL);
                row = new LinearLayout(a);
                row.setGravity(Gravity.CENTER_VERTICAL);
                row.setPadding(Theme.dp(14), Theme.dp(8), Theme.dp(4), Theme.dp(8));
                IconView grip = new IconView(a, IconView.MENU, Theme.TEXT3);
                row.addView(grip, new LinearLayout.LayoutParams(Theme.dp(34), Theme.dp(34)));
                img = new ImageView(a);
                img.setScaleType(ImageView.ScaleType.CENTER_CROP);
                img.setClipToOutline(true);
                row.addView(img, new LinearLayout.LayoutParams(Theme.dp(56), Theme.dp(56)));
                LinearLayout tx = new LinearLayout(a);
                tx.setOrientation(LinearLayout.VERTICAL);
                t1 = Theme.text(a, "", 16, Theme.TEXT, false);
                t1.setTypeface(medium());
                t1.setSingleLine(true);
                t1.setEllipsize(android.text.TextUtils.TruncateAt.END);
                t2 = Theme.text(a, "", 13, Theme.TEXT3, false);
                t2.setTypeface(regular());
                t2.setSingleLine(true);
                t2.setEllipsize(android.text.TextUtils.TruncateAt.END);
                tx.addView(t1);
                LinearLayout.LayoutParams t2p = new LinearLayout.LayoutParams(-2, -2);
                t2p.topMargin = Theme.dp(3);
                tx.addView(t2, t2p);
                LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(0, -2, 1f);
                tl.leftMargin = Theme.dp(14);
                row.addView(tx, tl);
                rt = Theme.text(a, "", 13, Theme.TEXT3, false);
                rt.setTypeface(regular());
                LinearLayout.LayoutParams rtp = new LinearLayout.LayoutParams(-2, -2);
                rtp.leftMargin = Theme.dp(8);
                row.addView(rt, rtp);
                FrameLayout more = new FrameLayout(a);
                more.setBackground(Theme.rippleCircle(0));
                more.addView(new IconView(a, IconView.MORE, Theme.TEXT3), new FrameLayout.LayoutParams(Theme.dp(20), Theme.dp(20), Gravity.CENTER));
                row.addView(more, new LinearLayout.LayoutParams(Theme.dp(44), Theme.dp(44)));
                outer.addView(row, new LinearLayout.LayoutParams(-1, -2));
                View div = new View(a);
                div.setBackgroundColor((Theme.TEXT3 & 0x00FFFFFF) | 0x1F000000);
                LinearLayout.LayoutParams dvp = new LinearLayout.LayoutParams(-1, Math.max(1, Theme.dp(1) / 2));
                dvp.leftMargin = Theme.dp(84);
                outer.addView(div, dvp);
                outer.setTag(new Object[]{img, t1, t2, rt, grip, more, row});
            } else outer = (LinearLayout) cv;
            Object[] hs = (Object[]) outer.getTag();
            img = (ImageView) hs[0]; t1 = (TextView) hs[1]; t2 = (TextView) hs[2]; rt = (TextView) hs[3];
            final IconView gripV = (IconView) hs[4];
            final FrameLayout moreV = (FrameLayout) hs[5];
            row = (LinearLayout) hs[6];
            final boolean showGrip = tab == QUEUE && detail == null;
            gripV.setVisibility(showGrip ? VISIBLE : GONE);
            gripV.tint(locked() ? (Theme.TEXT3 & 0x00FFFFFF) | 0x55000000 : Theme.TEXT2);
            boolean now = r.kind == 0 && pl.current() != null && r.song != null && pl.current().equals(r.song.f);
            t1.setText(r.title);
            t1.setTextColor(now ? Theme.ACCENT : Theme.TEXT);
            outer.setBackground(pos == dragPos ? Theme.rounded(Theme.SURFACE3, 14) : Theme.ripple(Theme.rounded(Color.TRANSPARENT, 0), 0));
            t2.setText(r.sub == null ? "" : r.sub);
            t2.setVisibility(r.sub == null || r.sub.isEmpty() ? GONE : VISIBLE);
            boolean fav = r.kind == 0 && Playlists.isFav(r.song.f.getAbsolutePath());
            rt.setText(r.kind == 0 ? (fav ? "♥  " : "") + r.right : "›");
            rt.setTextColor(fav ? 0xFFFF1133 : Theme.TEXT3);
            boolean songMenu = r.kind == 0 && tab != QUEUE;
            moreV.setVisibility(songMenu ? VISIBLE : GONE);
            moreV.setOnClickListener(songMenu ? v -> longClick(r) : null);
            ((LinearLayout.LayoutParams) rt.getLayoutParams()).rightMargin = songMenu ? 0 : Theme.dp(14);
            boolean circ = tab == ARTISTS && r.kind == 1;
            img.setBackground(Theme.rounded(Theme.SURFACE3, circ ? 28 : 11));
            File cf = r.kind == 0 ? r.song.f : r.kind == 1 && !r.group.isEmpty() ? r.group.get(0).f : null;
            if (cf == null) {
                img.setTag(null);
                img.setImageDrawable(new IconDrawable(r.kind == 2 ? (Playlists.FAV.equals(r.list) ? IconView.STAR : IconView.LIST) : IconView.NOTE, Theme.ACCENT));
            } else {
                final String key = cf.getAbsolutePath();
                img.setTag(key);
                img.setImageDrawable(new IconDrawable(IconView.NOTE, Theme.TEXT3));
                final ImageView fi = img;
                Thumbs.get().loadAudio(cf, (m, b) -> {
                    if (!key.equals(fi.getTag())) return;
                    Bitmap bm = b != null ? b : (m != null ? m.cover : null);
                    if (bm != null) fi.setImageBitmap(bm);
                });
            }
            return outer;
        }
    }
}
