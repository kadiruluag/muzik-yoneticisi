package com.muzikyoneticisi;

import android.app.Activity;
import android.app.Dialog;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.io.File;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Kapağı olmayan şarkı için internetten albüm resimleri bulur; seçileni dosyaya gömer. */
final class CoverFinder {
    private final Activity a;
    private final File file;
    private final Runnable onSaved;
    private final Handler ui = new Handler(Looper.getMainLooper());
    private final ExecutorService pool = Executors.newFixedThreadPool(4);
    private final List<Online.Result> found = new ArrayList<>();
    private final List<FrameLayout> cells = new ArrayList<>();
    private Dialog d;
    private EditText q;
    private TextView status, save;
    private LinearLayout grid;
    private volatile boolean closed;
    private volatile int gen;
    private int sel = -1;

    private CoverFinder(Activity a, File file, Runnable onSaved) { this.a = a; this.file = file; this.onSaved = onSaved; }

    static void show(Activity a, File file, String artist, String title, Runnable onSaved) {
        String query;
        if (!title.isEmpty() && !artist.isEmpty()) query = artist + " " + title;
        else {
            String[] p = TextFix.parseFileName(Utils.baseName(file.getName()));
            query = ((p[1].isEmpty() ? "" : p[1] + " ") + p[2]).trim();
            if (query.isEmpty()) query = Utils.baseName(file.getName());
        }
        new CoverFinder(a, file, onSaved).open(query);
    }

    private void open(String query) {
        d = new Dialog(a, android.R.style.Theme_Black_NoTitleBar_Fullscreen);
        LinearLayout root = new LinearLayout(a);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Theme.BG);
        root.setPadding(0, Theme.dp(30), 0, 0);

        LinearLayout bar = new LinearLayout(a);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        FrameLayout x = new FrameLayout(a);
        x.setBackground(Theme.rippleCircle(0));
        x.addView(new IconView(a, IconView.CLOSE, Theme.TEXT), new FrameLayout.LayoutParams(Theme.dp(22), Theme.dp(22), Gravity.CENTER));
        x.setOnClickListener(v -> d.dismiss());
        bar.addView(x, new LinearLayout.LayoutParams(Theme.dp(48), Theme.dp(48)));
        TextView t = Theme.text(a, "Albüm resmi bul", 19, Theme.TEXT, true);
        bar.addView(t, new LinearLayout.LayoutParams(0, -2, 1f));
        root.addView(bar, new LinearLayout.LayoutParams(-1, Theme.dp(48)));

        LinearLayout sr = new LinearLayout(a);
        sr.setGravity(Gravity.CENTER_VERTICAL);
        sr.setPadding(Theme.dp(16), Theme.dp(6), Theme.dp(10), Theme.dp(6));
        q = new EditText(a);
        q.setSingleLine(true);
        q.setText(query);
        q.setTextColor(Theme.TEXT);
        q.setTextSize(15);
        q.setHint("Şarkı veya sanatçı");
        q.setHintTextColor(Theme.TEXT3);
        q.setImeOptions(EditorInfo.IME_ACTION_SEARCH);
        q.setInputType(InputType.TYPE_CLASS_TEXT);
        q.setPadding(Theme.dp(16), 0, Theme.dp(16), 0);
        q.setBackground(Theme.rounded(Theme.SURFACE2, 22));
        q.setOnEditorActionListener((v, id, e) -> { search(); return true; });
        sr.addView(q, new LinearLayout.LayoutParams(0, Theme.dp(44), 1f));
        FrameLayout go = new FrameLayout(a);
        go.setBackground(Theme.rippleCircle(0));
        go.addView(new IconView(a, IconView.SEARCH, Theme.ACCENT), new FrameLayout.LayoutParams(Theme.dp(22), Theme.dp(22), Gravity.CENTER));
        go.setOnClickListener(v -> search());
        sr.addView(go, new LinearLayout.LayoutParams(Theme.dp(48), Theme.dp(48)));
        root.addView(sr, new LinearLayout.LayoutParams(-1, -2));

        status = Theme.text(a, "", 12, Theme.TEXT3, false);
        status.setPadding(Theme.dp(20), Theme.dp(2), Theme.dp(20), Theme.dp(6));
        root.addView(status, new LinearLayout.LayoutParams(-1, -2));

        ScrollView sv = new ScrollView(a);
        sv.setOverScrollMode(View.OVER_SCROLL_NEVER);
        grid = new LinearLayout(a);
        grid.setOrientation(LinearLayout.VERTICAL);
        grid.setPadding(Theme.dp(10), 0, Theme.dp(10), Theme.dp(12));
        sv.addView(grid);
        root.addView(sv, new LinearLayout.LayoutParams(-1, 0, 1f));

        save = Theme.text(a, "Bir resim seç", 16, Color.WHITE, true);
        save.setGravity(Gravity.CENTER);
        save.setBackground(Theme.rounded(Theme.SURFACE3, 24));
        save.setOnClickListener(v -> save());
        LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(-1, Theme.dp(50));
        sp.setMargins(Theme.dp(16), Theme.dp(6), Theme.dp(16), Theme.dp(20));
        root.addView(save, sp);

        d.setContentView(root);
        d.setOnDismissListener(di -> { closed = true; pool.shutdownNow(); });
        d.show();
        search();
    }

    private void search() {
        final String query = q.getText().toString().trim();
        if (query.isEmpty()) return;
        if (!RadioDead.online(a)) { status.setText("İnternet bağlantısı yok"); return; }
        final int my = ++gen;
        sel = -1; found.clear(); cells.clear(); grid.removeAllViews();
        setSave(false);
        status.setText("Aranıyor…");
        new Thread(() -> {
            List<Online.Result> all = new ArrayList<>();
            try { all.addAll(Online.itunes(query, "us")); } catch (Throwable ignored) { }
            try { all.addAll(Online.deezer(query)); } catch (Throwable ignored) { }
            final List<Online.Result> out = new ArrayList<>();
            Set<String> seen = new HashSet<>();
            for (Online.Result r : all) {
                if ((r.coverUrl == null || r.coverUrl.isEmpty()) && (r.thumbUrl == null || r.thumbUrl.isEmpty())) continue;
                String key = (r.album + "|" + r.artist).toLowerCase().trim();
                if (r.album.isEmpty()) key = (r.title + "|" + r.artist).toLowerCase().trim();
                if (seen.add(key)) out.add(r);
                if (out.size() >= 18) break;
            }
            ui.post(() -> {
                if (closed || my != gen) return;
                found.addAll(out);
                if (out.isEmpty()) { status.setText("Sonuç bulunamadı. Aramayı değiştirip tekrar dene."); return; }
                status.setText(out.size() + " resim. Birine dokun, sonra Kaydet.");
                buildGrid(my);
            });
        }, "cover-search").start();
    }

    private void buildGrid(final int my) {
        int w = a.getResources().getDisplayMetrics().widthPixels - Theme.dp(20) - Theme.dp(16);
        int cell = w / 2;
        LinearLayout row = null;
        for (int i = 0; i < found.size(); i++) {
            if (i % 2 == 0) {
                row = new LinearLayout(a);
                grid.addView(row, new LinearLayout.LayoutParams(-1, -2));
            }
            final int idx = i;
            Online.Result r = found.get(i);
            FrameLayout holder = new FrameLayout(a);
            holder.setPadding(Theme.dp(4), Theme.dp(4), Theme.dp(4), Theme.dp(4));
            LinearLayout col = new LinearLayout(a);
            col.setOrientation(LinearLayout.VERTICAL);
            final ImageView iv = new ImageView(a);
            iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
            iv.setBackground(Theme.rounded(Theme.SURFACE3, 12));
            iv.setClipToOutline(true);
            col.addView(iv, new LinearLayout.LayoutParams(cell - Theme.dp(16), cell - Theme.dp(16)));
            TextView cap = Theme.text(a, (r.album.isEmpty() ? r.title : r.album) + (r.artist.isEmpty() ? "" : "\n" + r.artist), 11, Theme.TEXT2, false);
            cap.setMaxLines(2);
            cap.setEllipsize(android.text.TextUtils.TruncateAt.END);
            cap.setPadding(Theme.dp(4), Theme.dp(4), Theme.dp(4), Theme.dp(2));
            col.addView(cap);
            holder.addView(col);
            holder.setOnClickListener(v -> select(idx));
            cells.add(holder);
            row.addView(holder, new LinearLayout.LayoutParams(cell, -2));
            final String url = !r.thumbUrl.isEmpty() ? r.thumbUrl : r.coverUrl;
            pool.execute(() -> {
                try {
                    byte[] b = Online.getBytes(url, 4 * 1024 * 1024);
                    final Bitmap bm = Thumbs.decode(b, 360);
                    ui.post(() -> { if (!closed && my == gen && bm != null) iv.setImageBitmap(bm); });
                } catch (Throwable ignored) { }
            });
        }
    }

    private void select(int i) {
        sel = i;
        for (int k = 0; k < cells.size(); k++) cells.get(k).setBackground(k == i ? Theme.rounded((Theme.ACCENT & 0x00FFFFFF) | 0x55000000, 16) : null);
        setSave(true);
    }

    private void setSave(boolean on) {
        save.setText(on ? "Kaydet (dosyaya göm)" : "Bir resim seç");
        save.setBackground(on ? Theme.accentGradient(24) : Theme.rounded(Theme.SURFACE3, 24));
        save.setClickable(on);
    }

    private void save() {
        if (sel < 0 || sel >= found.size()) return;
        final Online.Result r = found.get(sel);
        save.setText("Kaydediliyor…");
        save.setClickable(false);
        new Thread(() -> {
            String err = null;
            try {
                byte[] raw = Online.fetchCover(r);
                if (raw == null) throw new Exception("Resim indirilemedi");
                Object[] c = CoverUtil.prepare(raw);
                if (c == null) throw new Exception("Resim kullanılamadı");
                Id3.Tag t = Id3.readAny(file);
                t.cover = (byte[]) c[0];
                t.coverMime = (String) c[1];
                Id3.writeAny(file, t, false);
                FileOps.scan(a, file);
            } catch (Throwable e) { err = e.getMessage() == null ? e.toString() : e.getMessage(); }
            final String fe = err;
            ui.post(() -> {
                if (fe != null) { Utils.toast(a, "Kaydedilemedi: " + fe); setSave(true); return; }
                Utils.toast(a, "Albüm resmi dosyaya gömüldü");
                d.dismiss();
                if (onSaved != null) onSaved.run();
            });
        }, "cover-save").start();
    }
}
