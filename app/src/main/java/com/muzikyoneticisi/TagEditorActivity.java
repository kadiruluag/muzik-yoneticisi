package com.muzikyoneticisi;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Bitmap;
import android.view.MotionEvent;
import android.graphics.Color;
import android.media.MediaMetadataRetriever;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** MP3 etiket düzenleyici. */
public class TagEditorActivity extends Activity {
    private static final int REQ_IMAGE = 41;

    static final String[] EXTRA_GENRES = {
            "Deep House", "Tech House", "Progressive House", "Afro House", "Melodic House & Techno",
            "Organic House / Downtempo", "Soulful House", "Funky House", "Disco House", "Nu Disco / Indie Dance",
            "Minimal / Deep Tech", "Techno (Peak Time / Driving)", "Hard Techno", "Trance (Main Floor)",
            "Drum & Bass", "Dubstep", "Future House", "Electro House", "Big Room", "Hard Dance", "Breaks",
            "UK Garage", "Bass House", "Jackin House", "Latin House", "Lo-Fi", "Chill Out", "Turkish Pop", "Arabesk",
            "Slap House", "Mainstage", "Amapiano", "Dance / Electro Pop", "Indie Dance"};

    /** En çok seçilen türler üstte; sayaç yoksa yaygın türler önde. */
    private static final String[] POPULAR = {
            "Pop", "Dance", "Electronic", "House", "Deep House", "Techno", "Trance", "Hip-Hop", "Rap", "R&B",
            "Rock", "Folk", "Arabesk", "Turkish Pop", "Chill Out", "Lo-Fi", "Tech House", "Progressive House"};

    /** Elle yazılan türü kalıcı listeye ekler (aynı tür bir kez saklanır). */
    private static void rememberGenre(String g) {
        String cur = Prefs.get("genre_custom", "");
        for (String s : cur.split("\n")) if (s.trim().equalsIgnoreCase(g)) return;
        for (String s : POPULAR) if (s.equalsIgnoreCase(g)) return;
        for (String s : EXTRA_GENRES) if (s.equalsIgnoreCase(g)) return;
        for (String s : Id3.GENRES_V1) if (s.equalsIgnoreCase(g)) return;
        Prefs.put("genre_custom", cur.isEmpty() ? g : cur + "\n" + g);
    }

    private static String[] orderedGenres() {
        java.util.LinkedHashSet<String> all = new java.util.LinkedHashSet<>();
        for (String s : POPULAR) all.add(s);
        for (String s : Prefs.get("genre_custom", "").split("\n")) if (!s.trim().isEmpty()) all.add(s.trim());
        for (String s : EXTRA_GENRES) all.add(s);
        for (String s : Id3.GENRES_V1) all.add(s);
        final java.util.Map<String, Integer> cnt = new java.util.HashMap<>();
        for (String g : all) {
            int c = Prefs.geti("genre_cnt_" + g.toLowerCase(java.util.Locale.ROOT), 0);
            if (c > 0) cnt.put(g, c);
        }
        java.util.List<String> used = new java.util.ArrayList<>(cnt.keySet());
        java.util.Collections.sort(used, (a, b) -> cnt.get(b) - cnt.get(a));
        java.util.LinkedHashSet<String> out = new java.util.LinkedHashSet<>(used);
        out.addAll(all);
        return out.toArray(new String[0]);
    }

    private final Handler main = new Handler(Looper.getMainLooper());
    private String[] paths;
    private int index;
    private File file;
    private TextView nameView;

    /** Uzantısız dosya adını, ortadaki " - " işareti olmadan panoya kopyalar. */
    private void copyFileName() {
        if (file == null) return;
        String n = file.getName();
        int d = n.lastIndexOf('.');
        if (d > 0) n = n.substring(0, d);
        n = n.replaceFirst("\\s+[-–—]\\s+", " ").trim();
        android.content.ClipboardManager cm = (android.content.ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
        cm.setPrimaryClip(android.content.ClipData.newPlainText("dosya adı", n));
        Utils.toast(this, "Kopyalandı: " + n);
    }

    private void updateNameView() {
        if (nameView == null || file == null) return;
        String n = file.getName();
        int d = n.lastIndexOf('.');
        nameView.setText(d > 0 ? n.substring(0, d) : n);
    }
    private Id3.Tag tag;
    private boolean editable = true;
    private boolean dirty;
    private boolean loading;

    private TextView titleView, subView, techView, coverInfo, saveBtn;
    private ImageView coverView;
    private LinearLayout content;
    private Field fTitle, fArtist, fAlbum, fAlbumArtist, fDate, fTrack, fDisc, fGenre, fComposer, fLabel, fBpm, fKey, fIsrc, fCopy, fComment, fLyrics;
    private byte[] coverBytes;
    private String coverMime = "image/jpeg";
    private TextView prevBtn, nextBtn, saveNextBtn;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        Prefs.init(this);
        I18n.init(this);
        Theme.init(this);
        Theme.styleWindow(this);
        getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        paths = getIntent().getStringArrayExtra("paths");
        index = getIntent().getIntExtra("index", 0);
        if (paths == null || paths.length == 0) { finish(); return; }
        buildUi();
        loadFile(index);
    }

    // ------------------------------------------------------------ arayüz

    private void buildUi() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackground(Theme.pageBg(this));

        LinearLayout bar = new LinearLayout(this);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(Theme.dp(6), Theme.dp(6), Theme.dp(12), Theme.dp(6));
        FrameLayout back = new FrameLayout(this);
        back.setBackground(Theme.rippleCircle(0));
        back.addView(new IconView(this, IconView.BACK), new FrameLayout.LayoutParams(Theme.dp(24), Theme.dp(24), Gravity.CENTER));
        back.setOnClickListener(v -> onBackPressed());
        bar.addView(back, new LinearLayout.LayoutParams(Theme.dp(48), Theme.dp(48)));
        LinearLayout tcol = new LinearLayout(this);
        tcol.setOrientation(LinearLayout.VERTICAL);
        titleView = Theme.text(this, "", 16, Theme.TEXT, true);
        titleView.setSingleLine(true);
        titleView.setEllipsize(android.text.TextUtils.TruncateAt.MIDDLE);
        subView = Theme.text(this, "", 12, Theme.TEXT3, false);
        tcol.addView(titleView);
        TextView copyName = Theme.text(this, "⧉ Dosya adını kopyala", 12, Theme.ACCENT, true);
        copyName.setPadding(0, Theme.dp(4), Theme.dp(12), Theme.dp(4));
        copyName.setOnClickListener(v -> copyFileName());
        tcol.addView(copyName);
        LongPress.on(titleView, 450, this::copyFileName);
        LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(-2, -2);
        sp.topMargin = Theme.dp(3);
        tcol.addView(subView, sp);
        LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(0, -2, 1f);
        tp.leftMargin = Theme.dp(4);
        bar.addView(tcol, tp);
        saveBtn = pill("Kaydet", true);
        saveBtn.setOnClickListener(v -> save(this::finish));
        LongPress.on(saveBtn, 450, this::onBackPressed);   // uzun bas: çık (kaydedilmemiş değişiklik varsa sorar)
        bar.addView(saveBtn, new LinearLayout.LayoutParams(-2, -2));
        root.addView(bar, new LinearLayout.LayoutParams(-1, -2));

        ScrollView sv = new ScrollView(this);
        sv.setOverScrollMode(View.OVER_SCROLL_NEVER);
        sv.setFillViewport(false);
        content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(Theme.dp(14), Theme.dp(4), Theme.dp(14), Theme.dp(24));
        sv.addView(content, new ViewGroup.LayoutParams(-1, -2));
        root.addView(sv, new LinearLayout.LayoutParams(-1, 0, 1f));

        // teknik bilgi
        techView = Theme.text(this, "", 12, Theme.TEXT2, false);
        techView.setBackground(Theme.rounded(Theme.SURFACE, 12));
        techView.setPadding(Theme.dp(14), Theme.dp(10), Theme.dp(14), Theme.dp(10));
        techView.setLineSpacing(Theme.dp(2), 1f);
        content.addView(techView, new LinearLayout.LayoutParams(-1, -2));

        // kapak
        LinearLayout coverRow = new LinearLayout(this);
        coverRow.setGravity(Gravity.CENTER_VERTICAL);
        coverView = new ImageView(this);
        coverView.setScaleType(ImageView.ScaleType.CENTER_CROP);
        coverView.setBackground(Theme.rounded(Theme.SURFACE2, 18));
        coverView.setClipToOutline(true);
        coverView.setOnClickListener(v -> { if (coverBytes != null) showCoverFull(); else coverMenu(); });
        coverRow.addView(coverView, new LinearLayout.LayoutParams(Theme.dp(140), Theme.dp(140)));
        LinearLayout cc = new LinearLayout(this);
        cc.setOrientation(LinearLayout.VERTICAL);
        coverInfo = Theme.text(this, "", 12, Theme.TEXT2, false);
        cc.addView(coverInfo, new LinearLayout.LayoutParams(-2, -2));
        TextView cb = pill("Kapağı değiştir", false);
        cb.setOnClickListener(v -> coverMenu());
        LinearLayout.LayoutParams cbp = new LinearLayout.LayoutParams(-2, -2);
        cbp.topMargin = Theme.dp(10);
        cc.addView(cb, cbp);
        LinearLayout.LayoutParams ccp = new LinearLayout.LayoutParams(0, -2, 1f);
        ccp.leftMargin = Theme.dp(14);
        coverRow.addView(cc, ccp);
        LinearLayout.LayoutParams crp = new LinearLayout.LayoutParams(-1, -2);
        crp.topMargin = Theme.dp(14);
        content.addView(coverRow, crp);

        // internet butonu
        TextView web = Theme.text(this, "İnternetten bilgileri bul", 15, Color.WHITE, true);
        web.setGravity(Gravity.CENTER);
        web.setBackground(Theme.ripple(Theme.accentGradient(16), 16));
        web.setCompoundDrawablePadding(Theme.dp(8));
        web.setOnClickListener(v -> openOnline());
        LinearLayout.LayoutParams wp = new LinearLayout.LayoutParams(-1, Theme.dp(52));
        wp.topMargin = Theme.dp(16);
        content.addView(web, wp);

        TextView fill = Theme.text(this, "Dosya adından doldur  (Sanatçı - Başlık)", 14, Theme.ACCENT, true);
        fill.setGravity(Gravity.CENTER);
        fill.setBackground(Theme.ripple(Theme.outline(Color.TRANSPARENT, Theme.ACCENT, 16), 16));
        fill.setOnClickListener(v -> {
            tool("fromname");
            Utils.toast(this, "Sanatçı ve başlık dosya adından dolduruldu");
        });
        LinearLayout.LayoutParams fp = new LinearLayout.LayoutParams(-1, Theme.dp(48));
        fp.topMargin = Theme.dp(10);
        content.addView(fill, fp);

        // araçlar
        HorizontalScrollView hs = new HorizontalScrollView(this);
        hs.setHorizontalScrollBarEnabled(false);
        LinearLayout tools = new LinearLayout(this);
        String[][] tl = {
                {"Türkçe karakter düzelt", "tr"}, {"Başlık Düzeni", "case"}, {"Dosya adından doldur", "fromname"},
                {"Dosya adını etiketten yap", "toname"}, {"Boşlukları temizle", "trim"}, {"Hepsini temizle", "clear"}};
        for (String[] t : tl) {
            TextView ch = Theme.text(this, t[0], 13, Theme.TEXT2, true);
            ch.setPadding(Theme.dp(14), Theme.dp(9), Theme.dp(14), Theme.dp(9));
            ch.setBackground(Theme.ripple(Theme.outline(Color.TRANSPARENT, Theme.SURFACE3, 18), 18));
            ch.setOnClickListener(v -> tool(t[1]));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
            lp.rightMargin = Theme.dp(8);
            tools.addView(ch, lp);
        }
        hs.addView(tools);
        LinearLayout.LayoutParams hp = new LinearLayout.LayoutParams(-1, -2);
        hp.topMargin = Theme.dp(14);
        content.addView(hs, hp);

        // alanlar
        String[] genres = orderedGenres();

        fTitle = field("Başlık", false, null);
        fArtist = field("Sanatçı", false, null);
        fAlbum = field("Albüm / EP", false, null);
        fAlbumArtist = field("Albüm sanatçısı", false, null);
        fDate = field("Yıl / Tarih", false, null);
        fTrack = field("Parça no", false, null);
        fDisc = field("Disk no", false, null);
        fGenre = field("Tür", false, genres);
        fGenre.addAction("🌐 Diğer yerlere bak", () -> GenreLookup.show(this, fArtist.text(), fTitle.text(), g -> { fGenre.set(g); dirty = true; }), null);
        fLabel = field("Yayıncı (label)", false, null);
        fBpm = field("BPM", false, null);
        fBpm.edit.setEnabled(false);
        fBpm.edit.setAlpha(0.65f);
        fKey = field("Anahtar (key)", false, null);
        fComposer = field("Besteci", false, null);
        fIsrc = field("ISRC", false, null);
        fCopy = field("Telif", false, null);
        fComment = field("Yorum", true, null);
        fComment.addAction("✨ Yapay zekâ yorumu", () -> AiComment.openClaude(this, file == null ? "" : file.getName()),
                () -> AiComment.run(this, fTitle.text().trim(), fArtist.text().trim(),
                fAlbum.text().trim(), fGenre.text().trim(), fDate.text().trim(), fLabel.text().trim(), fBpm.text().trim(), file == null ? "" : file.getName(),
                c -> { fComment.set(c); dirty = true; }));
        fLyrics = field("Söz", true, null);

        section("Temel bilgiler");
        nameView = Theme.text(this, "", 15, Theme.TEXT, true);
        nameView.setTextIsSelectable(true);
        nameView.setPadding(Theme.dp(14), Theme.dp(12), Theme.dp(14), Theme.dp(12));
        nameView.setBackground(Theme.rounded(Theme.SURFACE2, 14));
        nameView.setOnClickListener(v -> {
            android.content.ClipboardManager cm = (android.content.ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
            cm.setPrimaryClip(android.content.ClipData.newPlainText("dosya adı", nameView.getText()));
            Utils.toast(this, "Dosya adı kopyalandı");
        });
        TextView nameLabel = Theme.text(this, "Dosya adı · dokun: kopyala", 12, Theme.TEXT3, false);
        LinearLayout.LayoutParams nl = new LinearLayout.LayoutParams(-2, -2);
        nl.topMargin = Theme.dp(10);
        nl.leftMargin = Theme.dp(4);
        content.addView(nameLabel, nl);
        LinearLayout.LayoutParams nv = new LinearLayout.LayoutParams(-1, -2);
        nv.topMargin = Theme.dp(6);
        content.addView(nameView, nv);
        addField(fTitle);
        addField(fArtist);
        addField(fAlbum);
        addField(fAlbumArtist);
        section("Ayrıntılar");
        addRow(fDate, fTrack, fDisc);
        addField(fGenre);
        addField(fLabel);
        addField(fBpm);
        addField(fComposer);
        section("Notlar");
        addField(fComment);

        // alt çubuk
        LinearLayout bottom = new LinearLayout(this);
        bottom.setGravity(Gravity.CENTER_VERTICAL);
        bottom.setBackgroundColor(Theme.SURFACE);
        bottom.setPadding(Theme.dp(10), Theme.dp(8), Theme.dp(10), Theme.dp(8));
        prevBtn = pill("‹ Önceki", false);
        prevBtn.setOnClickListener(v -> go(-1));
        nextBtn = pill("Sonraki ›", false);
        nextBtn.setOnClickListener(v -> go(1));
        saveNextBtn = pill("Kaydet ve sonraki ›", true);
        saveNextBtn.setOnClickListener(v -> save(() -> {
            if (index + 1 < paths.length) loadFile(index + 1); else finish();
        }));
        bottom.addView(prevBtn, new LinearLayout.LayoutParams(-2, -2));
        bottom.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1f));
        if (paths.length > 1) {
            bottom.addView(nextBtn, new LinearLayout.LayoutParams(-2, -2));
            LinearLayout.LayoutParams snp = new LinearLayout.LayoutParams(-2, -2);
            snp.leftMargin = Theme.dp(8);
            bottom.addView(saveNextBtn, snp);
        } else {
            prevBtn.setVisibility(View.GONE);
        }
        root.addView(bottom, new LinearLayout.LayoutParams(-1, -2));
        setContentView(root);
    }

    private TextView pill(String s, boolean primary) {
        TextView t = Theme.text(this, s, 14, primary ? Color.WHITE : Theme.TEXT2, true);
        t.setGravity(Gravity.CENTER);
        t.setPadding(Theme.dp(16), Theme.dp(10), Theme.dp(16), Theme.dp(10));
        t.setBackground(primary ? Theme.ripple(Theme.accentGradient(18), 18) : Theme.rippleRound(Theme.SURFACE2, 18));
        return t;
    }

    private Field field(String label, boolean multi, String[] sugg) {
        Field f = new Field(this, label, multi, sugg);
        f.onChange(() -> { if (!loading) dirty = true; });
        return f;
    }

    private void section(String s) {
        TextView t = Theme.text(this, s.toUpperCase(), 11, Theme.ACCENT, true);
        t.setLetterSpacing(0.1f);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
        lp.topMargin = Theme.dp(22);
        lp.bottomMargin = Theme.dp(2);
        content.addView(t, lp);
    }

    private void addField(Field f) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = Theme.dp(12);
        content.addView(f, lp);
    }

    private void addRow(Field... fs) {
        LinearLayout row = new LinearLayout(this);
        for (int i = 0; i < fs.length; i++) {
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1f);
            if (i > 0) lp.leftMargin = Theme.dp(10);
            row.addView(fs[i], lp);
        }
        LinearLayout.LayoutParams rp = new LinearLayout.LayoutParams(-1, -2);
        rp.topMargin = Theme.dp(12);
        content.addView(row, rp);
    }

    // ------------------------------------------------------------ yükleme

    private void loadFile(int i) {
        index = i;
        file = new File(paths[i]);
        titleView.setText(file.getName());
        updateNameView();
        subView.setText(paths.length > 1 ? (i + 1) + " / " + paths.length : file.getParent());
        prevBtn.setEnabled(i > 0);
        prevBtn.setAlpha(i > 0 ? 1f : 0.4f);
        nextBtn.setEnabled(i + 1 < paths.length);
        nextBtn.setAlpha(i + 1 < paths.length ? 1f : 0.4f);
        saveNextBtn.setText(i + 1 < paths.length ? "Kaydet ve sonraki ›" : "Kaydet ve bitir");
        editable = Utils.isTaggable(file);
        saveBtn.setVisibility(editable ? View.VISIBLE : View.GONE);
        saveNextBtn.setVisibility(editable ? View.VISIBLE : View.GONE);
        final File f = file;
        loading = true;
        techView.setText("Okunuyor…");
        new Thread(() -> {
            Id3.Tag t = null;
            String err = null;
            try {
                t = Utils.isTaggable(f) ? Id3.readAny(f) : Patterns.tagOf(f);
            } catch (Exception e) {
                err = e.getMessage();
                t = new Id3.Tag();
            }
            final String tech = techInfo(f, t);
            final Id3.Tag ft = t;
            final String ferr = err;
            main.post(() -> {
                if (!f.equals(file)) return;
                tag = ft;
                loading = true;
                fTitle.set(ft.title);
                fArtist.set(ft.artist);
                fAlbum.set(ft.album);
                fAlbumArtist.set(ft.albumArtist);
                fDate.set(ft.date);
                fTrack.set(ft.track);
                fDisc.set(ft.disc);
                fGenre.set(ft.genre);
                fComposer.set(ft.composer);
                fLabel.set(ft.publisher);
                fBpm.set(ft.bpm);
                if (ft.bpm == null || ft.bpm.trim().isEmpty()) {
                    final File bf = f;
                    Wave.analyze(f, r -> {
                        if (r != null && r.bpm > 0 && f.equals(file) && fBpm.text().trim().isEmpty()) fBpm.set(String.valueOf(r.bpm));
                    });
                }
                fKey.set(ft.key);
                fIsrc.set(ft.isrc);
                fCopy.set(ft.copyright);
                fComment.set(ft.comment);
                fLyrics.set(ft.lyrics);
                coverBytes = ft.cover;
                coverMime = ft.coverMime;
                showCover();
                for (Field x : new Field[]{fTitle, fArtist, fAlbum, fAlbumArtist, fDate, fTrack, fDisc, fGenre, fComposer, fLabel, fBpm, fKey, fIsrc, fCopy, fComment, fLyrics}) {
                    x.edit.setEnabled(editable);
                }
                techView.setText(tech + (editable ? "" : "\nBu biçimin etiketleri yalnızca görüntülenebilir; düzenleme MP3 için."));
                if (ferr != null) Utils.toastLong(TagEditorActivity.this, "Etiket okunamadı: " + ferr);
                loading = false;
                dirty = false;
            });
        }, "etiket-oku").start();
    }

    private String techInfo(File f, Id3.Tag t) {
        StringBuilder sb = new StringBuilder();
        sb.append(Utils.ext(f.getName()).toUpperCase());
        if (t.version > 0) sb.append(" · ID3v2.").append(t.version);
        if (t.hasV1) sb.append(" + v1");
        MediaMetadataRetriever r = new MediaMetadataRetriever();
        try {
            r.setDataSource(f.getAbsolutePath());
            String br = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_BITRATE);
            String d = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION);
            String sr = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_SAMPLERATE);
            if (br != null) sb.append(" · ").append(Integer.parseInt(br) / 1000).append(" kbps");
            if (sr != null) sb.append(" · ").append(String.format("%.1f", Integer.parseInt(sr) / 1000.0)).append(" kHz");
            if (d != null) sb.append(" · ").append(Utils.dur(Long.parseLong(d)));
        } catch (Throwable ignored) {
        } finally {
            try { r.release(); } catch (Throwable ignored) { }
        }
        sb.append(" · ").append(Utils.size(f.length()));
        sb.append("\n").append(Utils.dateTime(f.lastModified()));
        return sb.toString();
    }

    /** Kapak resmini tam ekran göster: sıkıştırarak yakınlaştır, çift dokun, tek dokununca kapat. */
    private void showCoverFull() {
        Bitmap b = Thumbs.decode(coverBytes, 2400);
        if (b == null) return;
        final android.app.Dialog dlg = new android.app.Dialog(this, android.R.style.Theme_Black_NoTitleBar_Fullscreen);
        final ImageView iv = new ImageView(this);
        iv.setBackgroundColor(0xFF000000);
        iv.setImageBitmap(b);
        iv.setScaleType(ImageView.ScaleType.MATRIX);
        final android.graphics.Matrix base = new android.graphics.Matrix();
        final android.graphics.Matrix cur = new android.graphics.Matrix();
        final float[] sc = {1f};
        final Runnable fit = () -> {
            int vw = iv.getWidth(), vh = iv.getHeight();
            if (vw == 0 || vh == 0) return;
            float s = Math.min((float) vw / b.getWidth(), (float) vh / b.getHeight());
            base.reset();
            base.postScale(s, s);
            base.postTranslate((vw - b.getWidth() * s) / 2f, (vh - b.getHeight() * s) / 2f);
            cur.set(base);
            sc[0] = 1f;
            iv.setImageMatrix(cur);
        };
        iv.addOnLayoutChangeListener((v, l, t, r, bt, ol, ot, or, ob) -> fit.run());
        final android.view.ScaleGestureDetector sg = new android.view.ScaleGestureDetector(this,
                new android.view.ScaleGestureDetector.SimpleOnScaleGestureListener() {
                    @Override public boolean onScale(android.view.ScaleGestureDetector d) {
                        float f = d.getScaleFactor();
                        float ns = Math.max(1f, Math.min(6f, sc[0] * f));
                        f = ns / sc[0];
                        sc[0] = ns;
                        cur.postScale(f, f, d.getFocusX(), d.getFocusY());
                        iv.setImageMatrix(cur);
                        return true;
                    }
                });
        final android.view.GestureDetector gd = new android.view.GestureDetector(this,
                new android.view.GestureDetector.SimpleOnGestureListener() {
                    @Override public boolean onSingleTapConfirmed(MotionEvent e) { dlg.dismiss(); return true; }
                    @Override public boolean onDoubleTap(MotionEvent e) {
                        if (sc[0] > 1.05f) fit.run();
                        else { cur.postScale(2.5f, 2.5f, e.getX(), e.getY()); sc[0] = 2.5f; iv.setImageMatrix(cur); }
                        return true;
                    }
                    @Override public boolean onScroll(MotionEvent e1, MotionEvent e2, float dx, float dy) {
                        if (sc[0] > 1.05f) { cur.postTranslate(-dx, -dy); iv.setImageMatrix(cur); }
                        return true;
                    }
                });
        iv.setOnTouchListener((v, e) -> { sg.onTouchEvent(e); if (!sg.isInProgress()) gd.onTouchEvent(e); return true; });
        dlg.setContentView(iv);
        dlg.show();
    }

    private void showCover() {
        if (coverBytes == null) {
            coverView.setImageDrawable(null);
            coverView.setImageBitmap(null);
            coverInfo.setText("Kapak resmi yok");
            coverView.setBackground(Theme.outline(Theme.SURFACE2, Theme.SURFACE3, 18));
            return;
        }
        Bitmap b = Thumbs.decode(coverBytes, 600);
        coverView.setImageBitmap(b);
        coverView.setBackground(Theme.rounded(Theme.SURFACE2, 18));
        coverInfo.setText(CoverUtil.describe(coverBytes));
    }

    // ------------------------------------------------------------ kapak

    private void coverMenu() {
        if (!editable) return;
        Sheet s = new Sheet(this).title("Kapak resmi");
        s.item(IconView.GLOBE, "İnternetten kapak ara", () -> openOnlineCover());
        s.item(IconView.IMAGE, "Galeriden / dosyalardan seç", () -> {
            Intent i = new Intent(Intent.ACTION_GET_CONTENT);
            i.setType("image/*");
            startActivityForResult(i, REQ_IMAGE);
        });
        File dirCover = findFolderCover();
        if (dirCover != null) s.item(IconView.FOLDER, "Klasördeki resmi kullan (" + dirCover.getName() + ")", () -> readCoverFile(dirCover));
        if (coverBytes != null) s.item(IconView.TRASH, "Kapağı kaldır", Theme.DANGER, () -> {
            coverBytes = null;
            dirty = true;
            showCover();
        });
        s.show();
    }

    private File findFolderCover() {
        File d = file.getParentFile();
        if (d == null) return null;
        String[] names = {"cover.jpg", "cover.png", "folder.jpg", "folder.png", "front.jpg", "front.png", "albumart.jpg", "Cover.jpg", "Folder.jpg"};
        for (String n : names) {
            File c = new File(d, n);
            if (c.isFile()) return c;
        }
        return null;
    }

    private void readCoverFile(File f) {
        new Thread(() -> {
            try (java.io.FileInputStream in = new java.io.FileInputStream(f)) {
                byte[] raw = readAll(in);
                Object[] c = CoverUtil.prepare(raw);
                main.post(() -> setCover(c));
            } catch (Exception e) {
                main.post(() -> Utils.toast(this, "Resim okunamadı"));
            }
        }).start();
    }

    private static byte[] readAll(InputStream in) throws java.io.IOException {
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        byte[] buf = new byte[16384];
        int n;
        while ((n = in.read(buf)) > 0) {
            o.write(buf, 0, n);
            if (o.size() > 30 * 1024 * 1024) throw new java.io.IOException("çok büyük");
        }
        return o.toByteArray();
    }

    private void setCover(Object[] c) {
        if (c == null) { Utils.toast(this, "Bu resim kullanılamadı"); return; }
        coverBytes = (byte[]) c[0];
        coverMime = (String) c[1];
        dirty = true;
        showCover();
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req == REQ_IMAGE && res == RESULT_OK && data != null && data.getData() != null) {
            final Uri u = data.getData();
            new Thread(() -> {
                try (InputStream in = getContentResolver().openInputStream(u)) {
                    byte[] raw = readAll(in);
                    Object[] c = CoverUtil.prepare(raw);
                    main.post(() -> setCover(c));
                } catch (Exception e) {
                    main.post(() -> Utils.toast(this, "Resim okunamadı"));
                }
            }).start();
        }
    }

    // ------------------------------------------------------------ internet

    private String searchQuery() {
        String a = fArtist.text().trim(), t = fTitle.text().trim();
        if (!a.isEmpty() && !t.isEmpty()) return a + " " + t;
        if (!t.isEmpty()) return t;
        String[] p = TextFix.parseFileName(Utils.baseName(file.getName()));
        return (p[1].isEmpty() ? "" : p[1] + " ") + p[2];
    }

    private void openOnline() {
        if (!editable) { Utils.toast(this, "Düzenleme yalnızca MP3 için"); return; }
        new OnlineSearchDialog(this, searchQuery(), false, (r, cover) -> {
            applyResult(r);
            if (cover != null) setCover(cover);
            Utils.toast(this, "Bilgiler forma yazıldı. Kaydet’e basınca dosyaya işlenir.");
        }).show();
    }

    private void openOnlineCover() {
        new OnlineSearchDialog(this, searchQuery(), true, (r, cover) -> setCover(cover)).show();
    }

    private void applyResult(Online.Result r) {
        if (!r.title.isEmpty()) fTitle.set(r.title);
        if (!r.artist.isEmpty()) fArtist.set(r.artist);
        if (!r.album.isEmpty()) fAlbum.set(r.album);
        if (!r.albumArtist.isEmpty()) fAlbumArtist.set(r.albumArtist);
        if (!r.date.isEmpty()) fDate.set(r.date);
        if (!r.track.isEmpty()) fTrack.set(r.track);
        if (!r.disc.isEmpty()) fDisc.set(r.disc);
        if (!r.genre.isEmpty()) fGenre.set(r.genre);
        if (!r.publisher.isEmpty()) fLabel.set(r.publisher);
        if (!r.isrc.isEmpty()) fIsrc.set(r.isrc);
        dirty = true;
    }

    // ------------------------------------------------------------ araçlar

    private Field[] textFields() {
        return new Field[]{fTitle, fArtist, fAlbum, fAlbumArtist, fGenre, fComposer, fLabel, fComment, fLyrics};
    }

    private void tool(String id) {
        if (!editable) return;
        switch (id) {
            case "tr":
                for (Field f : textFields()) f.set(TextFix.fixTurkish(f.text()));
                dirty = true;
                Utils.toast(this, "Türkçe karakterler onarıldı");
                break;
            case "case":
                fTitle.set(TextFix.titleCase(fTitle.text()));
                fArtist.set(TextFix.titleCase(fArtist.text()));
                fAlbum.set(TextFix.titleCase(fAlbum.text()));
                dirty = true;
                break;
            case "trim":
                for (Field f : textFields()) if (f != fLyrics && f != fComment) f.set(TextFix.clean(f.text()));
                dirty = true;
                break;
            case "fromname": {
                String[] p = TextFix.parseFileName(Utils.baseName(file.getName()));
                if (!p[0].isEmpty()) fTrack.set(p[0]);
                if (!p[1].isEmpty()) fArtist.set(p[1]);
                fTitle.set(p[2]);
                dirty = true;
                break;
            }
            case "toname":
                renameFromTags();
                break;
            case "clear":
                Sheet.confirm(this, "Tüm alanlar silinsin mi?", "Kaydet’e basana kadar dosya değişmez.", "Temizle", true, () -> {
                    for (Field f : new Field[]{fTitle, fArtist, fAlbum, fAlbumArtist, fDate, fTrack, fDisc, fGenre, fComposer, fLabel, fKey, fIsrc, fCopy, fComment, fLyrics}) f.set("");
                    coverBytes = null;
                    showCover();
                    dirty = true;
                });
                break;
            default: break;
        }
    }

    private Id3.Tag collect() {
        Id3.Tag t = tag.copy();
        t.title = fTitle.text().trim();
        t.artist = fArtist.text().trim();
        t.album = fAlbum.text().trim();
        t.albumArtist = fAlbumArtist.text().trim();
        t.date = fDate.text().trim();
        t.track = fTrack.text().trim();
        t.disc = fDisc.text().trim();
        t.genre = fGenre.text().trim();
        t.composer = fComposer.text().trim();
        t.publisher = fLabel.text().trim();
        t.bpm = fBpm.text().trim();
        t.key = fKey.text().trim();
        t.isrc = fIsrc.text().trim();
        t.copyright = fCopy.text().trim();
        t.comment = fComment.text();
        t.lyrics = fLyrics.text();
        t.cover = coverBytes;
        t.coverMime = coverMime;
        return t;
    }

    private void renameFromTags() {
        final Id3.Tag t = collect();
        final String pattern = Prefs.get("name_pattern", "{artist} - {title}");
        final File target = Patterns.target(file, pattern, t, index);
        if (target.equals(file)) { Utils.toast(this, "Dosya adı zaten böyle"); return; }
        Sheet s = new Sheet(this, false).title("Dosya adı değişsin mi?");
        s.message("Yeni ad:\n" + target.getName());
        s.button("Vazgeç", false, null);
        s.button("Yeniden adlandır", true, () -> {
            File dst = Utils.uniqueFileFor(file, target.getParentFile(), target.getName());
            dst.getParentFile().mkdirs();
            File old = file;
            if (Utils.renameFile(old, dst)) {
                paths[index] = dst.getAbsolutePath();
                file = dst;
                titleView.setText(dst.getName());
                updateNameView();
                Thumbs.get().invalidate(old);
                FileOps.scan(this, old, dst);
                setResult(RESULT_OK);
                Utils.toast(this, "Ad değişti");
            } else {
                Utils.toast(this, "Dosya yeniden adlandırılamadı");
            }
        });
        s.show();
    }

    // ------------------------------------------------------------ kaydet

    private void save(Runnable after) {
        if (!editable) { if (after != null) after.run(); return; }
        final Id3.Tag t = collect();
        final File f = file;
        final boolean renameOnSave = Prefs.flag("rename_on_save", false);
        saveBtn.setEnabled(false);
        saveBtn.setText("…");
        new Thread(() -> {
            String err = null;
            File result = f;
            try {
                Id3.writeAny(f, t, true);
                if (t.genre != null && !t.genre.trim().isEmpty()) {
                    String gname = t.genre.trim();
                    String gk = "genre_cnt_" + gname.toLowerCase(java.util.Locale.ROOT);
                    Prefs.puti(gk, Prefs.geti(gk, 0) + 1);
                    rememberGenre(gname);
                }
                if (renameOnSave) {
                    File target = Patterns.target(f, Prefs.get("name_pattern", "{artist} - {title}"), t, index);
                    if (!target.equals(f)) {
                        File dst = Utils.uniqueFileFor(f, target.getParentFile(), target.getName());
                        dst.getParentFile().mkdirs();
                        if (Utils.renameFile(f, dst)) result = dst;
                    }
                }
            } catch (Exception e) {
                err = e.getMessage() == null ? e.toString() : e.getMessage();
            }
            final String ferr = err;
            final File fres = result;
            main.post(() -> {
                saveBtn.setEnabled(true);
                saveBtn.setText("Kaydet");
                if (ferr != null) {
                    Sheet.info(this, "Kaydedilemedi", ferr);
                    return;
                }
                Thumbs.get().invalidate(f);
                FileOps.scan(this, f, fres);
                paths[index] = fres.getAbsolutePath();
                file = fres;
                titleView.setText(fres.getName());
                updateNameView();
                dirty = false;
                setResult(RESULT_OK);
                Utils.toast(this, "Etiketler kaydedildi");
                if (after != null) after.run();
            });
        }, "etiket-yaz").start();
    }

    private void go(int delta) {
        final int n = index + delta;
        if (n < 0 || n >= paths.length) return;
        leaveCheck(() -> loadFile(n));
    }

    private void leaveCheck(Runnable proceed) {
        if (!dirty || !editable) { proceed.run(); return; }
        Sheet s = new Sheet(this, false).title("Değişiklikler kaydedilsin mi?");
        s.message(file.getName());
        s.button("Vazgeç", false, null);
        s.button("Kaydetme", false, () -> { dirty = false; proceed.run(); });
        s.button("Kaydet", true, () -> save(proceed));
        s.show();
    }

    @Override
    public void onBackPressed() {
        leaveCheck(this::finish);
    }
}
