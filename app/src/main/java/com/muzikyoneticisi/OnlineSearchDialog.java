package com.muzikyoneticisi;

import android.app.Activity;
import android.app.Dialog;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.text.TextUtils;
import android.util.LruCache;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.BaseAdapter;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.ProgressBar;
import android.widget.TextView;

import java.net.URLEncoder;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** İnternetten şarkı / kapak arama penceresi. */
public class OnlineSearchDialog extends Dialog {

    public interface Picker {
        /** fields: uygulanması istenen alanlar dolu, diğerleri boş; cover: seçildiyse hazırlanmış {bytes, mime}. */
        void onPick(Online.Result r, Object[] cover);
    }

    private final Activity act;
    private final Picker picker;
    private final boolean coverOnly;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final ExecutorService net = Executors.newFixedThreadPool(4);
    private static final LruCache<String, Bitmap> IMG = new LruCache<String, Bitmap>(12 * 1024 * 1024) {
        @Override protected int sizeOf(String k, Bitmap b) { return b.getByteCount(); }
    };

    private final EditText input;
    private final ListView listView;
    private final TextView status;
    private final ProgressBar spin;
    private final List<Online.Result> results = new ArrayList<>();
    private final List<TextView> chips = new ArrayList<>();
    private int source;   // 0 iTunes, 1 Deezer, 2 MusicBrainz
    private String country = "TR";
    private int searchGen;
    private TextView countryChip;

    public OnlineSearchDialog(Activity a, String query, boolean coverOnly, Picker picker) {
        super(a, android.R.style.Theme_Material_NoActionBar);
        this.act = a;
        this.picker = picker;
        this.coverOnly = coverOnly;
        requestWindowFeature(Window.FEATURE_NO_TITLE);
        Context c = a;

        LinearLayout root = new LinearLayout(c);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Theme.BG);

        // üst çubuk
        LinearLayout bar = new LinearLayout(c);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(Theme.dp(6), Theme.dp(6), Theme.dp(14), Theme.dp(6));
        FrameLayout back = new FrameLayout(c);
        back.setBackground(Theme.rippleCircle(0));
        IconView bi = new IconView(c, IconView.BACK);
        back.addView(bi, new FrameLayout.LayoutParams(Theme.dp(24), Theme.dp(24), Gravity.CENTER));
        back.setOnClickListener(v -> dismiss());
        bar.addView(back, new LinearLayout.LayoutParams(Theme.dp(48), Theme.dp(48)));
        TextView title = Theme.text(c, coverOnly ? "İnternetten kapak ara" : "İnternetten şarkı ara", 18, Theme.TEXT, true);
        LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(0, -2, 1f);
        tp.leftMargin = Theme.dp(6);
        bar.addView(title, tp);
        spin = new ProgressBar(c);
        spin.setVisibility(View.INVISIBLE);
        bar.addView(spin, new LinearLayout.LayoutParams(Theme.dp(22), Theme.dp(22)));
        root.addView(bar, new LinearLayout.LayoutParams(-1, -2));

        // arama kutusu
        LinearLayout sb = new LinearLayout(c);
        sb.setGravity(Gravity.CENTER_VERTICAL);
        sb.setBackground(Theme.rounded(Theme.SURFACE2, 16));
        sb.setPadding(Theme.dp(14), 0, Theme.dp(6), 0);
        input = new EditText(c);
        input.setBackground(null);
        input.setSingleLine(true);
        input.setImeOptions(EditorInfo.IME_ACTION_SEARCH);
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        input.setHint("Sanatçı - Şarkı adı");
        input.setHintTextColor(Theme.TEXT3);
        input.setTextColor(Theme.TEXT);
        input.setTextSize(16);
        input.setText(query == null ? "" : query);
        input.setOnEditorActionListener((v, id, e) -> { search(); return true; });
        sb.addView(input, new LinearLayout.LayoutParams(0, Theme.dp(50), 1f));
        FrameLayout go = new FrameLayout(c);
        go.setBackground(Theme.rippleCircle(Theme.ACCENT));
        go.addView(new IconView(c, IconView.SEARCH, Color.WHITE), new FrameLayout.LayoutParams(Theme.dp(22), Theme.dp(22), Gravity.CENTER));
        go.setOnClickListener(v -> search());
        sb.addView(go, new LinearLayout.LayoutParams(Theme.dp(40), Theme.dp(40)));
        LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(-1, -2);
        sp.setMargins(Theme.dp(14), Theme.dp(4), Theme.dp(14), Theme.dp(8));
        root.addView(sb, sp);

        // kaynak çipleri
        HorizontalScrollView hs = new HorizontalScrollView(c);
        hs.setHorizontalScrollBarEnabled(false);
        LinearLayout row = new LinearLayout(c);
        row.setPadding(Theme.dp(14), 0, Theme.dp(14), 0);
        String[] names = {"iTunes", "Deezer", "MusicBrainz"};
        for (int i = 0; i < names.length; i++) {
            final int idx = i;
            TextView t = chip(c, names[i]);
            t.setOnClickListener(v -> { source = idx; styleChips(); search(); });
            chips.add(t);
            row.addView(t, chipLp());
        }
        countryChip = chip(c, "Mağaza: TR");
        countryChip.setBackground(Theme.rounded(Theme.SURFACE3, 18));
        countryChip.setOnClickListener(v -> {
            country = country.equals("TR") ? "US" : "TR";
            countryChip.setText("Mağaza: " + country);
            if (source == 0) search();
        });
        row.addView(countryChip, chipLp());
        hs.addView(row);
        root.addView(hs, new LinearLayout.LayoutParams(-1, -2));
        styleChips();

        // web bağlantıları
        if (!coverOnly) {
            TextView l = Theme.text(c, "Tarayıcıda aç", 11, Theme.TEXT3, true);
            l.setPadding(Theme.dp(18), Theme.dp(12), 0, Theme.dp(4));
            root.addView(l);
            HorizontalScrollView hs2 = new HorizontalScrollView(c);
            hs2.setHorizontalScrollBarEnabled(false);
            LinearLayout row2 = new LinearLayout(c);
            row2.setPadding(Theme.dp(14), 0, Theme.dp(14), 0);
            String[][] links = {
                    {"Beatport", "https://www.beatport.com/search?q="},
                    {"Traxsource", "https://www.traxsource.com/search?term="},
                    {"Discogs", "https://www.discogs.com/search/?type=release&q="},
                    {"YouTube", "https://www.youtube.com/results?search_query="},
                    {"Spotify", "https://open.spotify.com/search/"},
                    {"Google", "https://www.google.com/search?q="},
            };
            for (String[] lk : links) {
                TextView t = chip(c, lk[0] + " ↗");
                t.setBackground(Theme.outline(Color.TRANSPARENT, Theme.SURFACE3, 18));
                t.setOnClickListener(v -> openWeb(lk[1]));
                row2.addView(t, chipLp());
            }
            hs2.addView(row2);
            root.addView(hs2, new LinearLayout.LayoutParams(-1, -2));
        }

        status = Theme.text(c, "", 13, Theme.TEXT3, false);
        status.setGravity(Gravity.CENTER);
        status.setPadding(Theme.dp(20), Theme.dp(10), Theme.dp(20), Theme.dp(6));
        root.addView(status, new LinearLayout.LayoutParams(-1, -2));

        listView = new ListView(c);
        listView.setDivider(null);
        listView.setSelector(android.R.color.transparent);
        listView.setOverScrollMode(View.OVER_SCROLL_NEVER);
        listView.setAdapter(new ResultAdapter());
        listView.setOnItemClickListener((p, v, pos, id) -> {
            if (pos >= 0 && pos < results.size()) choose(results.get(pos));
        });
        root.addView(listView, new LinearLayout.LayoutParams(-1, 0, 1f));
        setContentView(root);
    }

    private TextView chip(Context c, String s) {
        TextView t = Theme.text(c, s, 13, Theme.TEXT, true);
        t.setPadding(Theme.dp(14), Theme.dp(8), Theme.dp(14), Theme.dp(8));
        t.setGravity(Gravity.CENTER);
        return t;
    }

    private LinearLayout.LayoutParams chipLp() {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
        lp.rightMargin = Theme.dp(8);
        return lp;
    }

    private void styleChips() {
        for (int i = 0; i < chips.size(); i++) {
            boolean on = i == source;
            chips.get(i).setBackground(on ? Theme.accentGradient(18) : Theme.rounded(Theme.SURFACE2, 18));
            chips.get(i).setTextColor(on ? Color.WHITE : Theme.TEXT2);
        }
        if (countryChip != null) countryChip.setVisibility(source == 0 ? View.VISIBLE : View.GONE);
    }

    @Override
    public void show() {
        super.show(); Blur.dialog(this);
        Window w = getWindow();
        if (w != null) {
            w.setLayout(-1, -1);
            w.setBackgroundDrawable(new ColorDrawable(Theme.BG));
            w.setStatusBarColor(Theme.BG);
            w.setNavigationBarColor(Theme.BG);
            w.getDecorView().setSystemUiVisibility(Theme.light ? (View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR) : 0);
            w.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        }
        if (input.getText().length() > 0) search();
        else input.requestFocus();
    }

    private void openWeb(String base) {
        String q = input.getText().toString().trim();
        try {
            String url = base.contains("spotify") ? base + Uri.encode(q) : base + URLEncoder.encode(q, "UTF-8");
            act.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
        } catch (Exception e) {
            Utils.toast(act, "Tarayıcı açılamadı");
        }
    }

    private void search() {
        final String q = input.getText().toString().trim();
        InputMethodManager imm = (InputMethodManager) act.getSystemService(Context.INPUT_METHOD_SERVICE);
        if (imm != null) imm.hideSoftInputFromWindow(input.getWindowToken(), 0);
        if (q.isEmpty()) return;
        final int gen = ++searchGen;
        final int src = source;
        status.setText("Aranıyor…");
        spin.setVisibility(View.VISIBLE);
        results.clear();
        ((BaseAdapter) listView.getAdapter()).notifyDataSetChanged();
        net.execute(() -> {
            List<Online.Result> res = null;
            String err = null;
            try {
                if (src == 0) res = Online.itunes(q, country);
                else if (src == 1) res = Online.deezer(q);
                else res = Online.musicbrainz(q);
            } catch (Exception e) {
                err = "Bağlantı hatası: " + (e.getMessage() == null ? e.toString() : e.getMessage());
            }
            final List<Online.Result> fr = res;
            final String ferr = err;
            main.post(() -> {
                if (gen != searchGen) return;
                spin.setVisibility(View.INVISIBLE);
                results.clear();
                if (fr != null) results.addAll(fr);
                ((BaseAdapter) listView.getAdapter()).notifyDataSetChanged();
                if (ferr != null) status.setText(ferr + "\nİnternet bağlantını kontrol et.");
                else if (results.isEmpty()) status.setText("Sonuç bulunamadı. Başka bir kaynak ya da daha kısa bir arama dene.");
                else status.setText(results.size() + " sonuç — uygulamak için birine dokun");
            });
        });
    }

    // ------------------------------------------------------------ seçim

    private void choose(Online.Result r) {
        if (coverOnly) {
            Utils.toast(act, "Kapak indiriliyor…");
            spin.setVisibility(View.VISIBLE);
            net.execute(() -> {
                byte[] raw = Online.fetchCover(r);
                Object[] cov = CoverUtil.prepare(raw);
                main.post(() -> {
                    spin.setVisibility(View.INVISIBLE);
                    if (cov == null) { Utils.toast(act, "Kapak indirilemedi"); return; }
                    dismiss();
                    picker.onPick(r, cov);
                });
            });
            return;
        }
        spin.setVisibility(View.VISIBLE);
        status.setText("Ayrıntılar alınıyor…");
        net.execute(() -> {
            Online.enrich(r);
            final byte[][] raw = {null};
            raw[0] = Online.fetchCover(r);
            final Object[] cov = CoverUtil.prepare(raw[0]);
            main.post(() -> {
                spin.setVisibility(View.INVISIBLE);
                status.setText(results.size() + " sonuç — uygulamak için birine dokun");
                showApply(r, cov);
            });
        });
    }

    private void showApply(Online.Result r, Object[] cov) {
        Context c = act;
        Sheet s = new Sheet(c).title("Hangi bilgiler uygulansın?");
        LinearLayout top = new LinearLayout(c);
        top.setGravity(Gravity.CENTER_VERTICAL);
        ImageView iv = new ImageView(c);
        iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
        iv.setBackground(Theme.rounded(Theme.SURFACE3, 12));
        iv.setClipToOutline(true);
        if (cov != null) {
            Bitmap b = Thumbs.decode((byte[]) cov[0], 300);
            if (b != null) iv.setImageBitmap(b);
        }
        top.addView(iv, new LinearLayout.LayoutParams(Theme.dp(84), Theme.dp(84)));
        LinearLayout col = new LinearLayout(c);
        col.setOrientation(LinearLayout.VERTICAL);
        TextView t1 = Theme.text(c, r.title, 15, Theme.TEXT, true);
        t1.setMaxLines(2);
        t1.setEllipsize(TextUtils.TruncateAt.END);
        TextView t2 = Theme.text(c, r.artist, 13, Theme.TEXT2, false);
        t2.setMaxLines(1);
        TextView t3 = Theme.text(c, r.source + (cov != null ? "  ·  " + CoverUtil.describe((byte[]) cov[0]) : "  ·  kapak yok"), 11, Theme.TEXT3, false);
        col.addView(t1);
        col.addView(t2, topMargin(4));
        col.addView(t3, topMargin(4));
        LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(0, -2, 1f);
        cp.leftMargin = Theme.dp(14);
        top.addView(col, cp);
        s.add(top);

        final String[] keys = {"Başlık", "Sanatçı", "Albüm", "Albüm sanatçısı", "Yıl / Tarih", "Parça no", "Disk no", "Tür", "Yayıncı (label)", "ISRC", "BPM"};
        final String[] vals = {r.title, r.artist, r.album, r.albumArtist, r.date, r.track, r.disc, r.genre, r.publisher, r.isrc, r.bpm};
        final CheckBox[] boxes = new CheckBox[keys.length + 1];
        for (int i = 0; i < keys.length; i++) {
            boxes[i] = box(c, keys[i], vals[i]);
            boxes[i].setChecked(!vals[i].isEmpty() && !(i == 5 || i == 6));
            boxes[i].setEnabled(!vals[i].isEmpty());
            s.add(boxes[i]);
        }
        boxes[keys.length] = box(c, "Kapak resmi", cov == null ? "" : "var");
        boxes[keys.length].setChecked(cov != null);
        boxes[keys.length].setEnabled(cov != null);
        s.add(boxes[keys.length]);
        s.button("Vazgeç", false, null);
        s.button("Uygula", true, () -> {
            Online.Result o = new Online.Result();
            o.source = r.source;
            if (boxes[0].isChecked()) o.title = r.title;
            if (boxes[1].isChecked()) o.artist = r.artist;
            if (boxes[2].isChecked()) o.album = r.album;
            if (boxes[3].isChecked()) o.albumArtist = r.albumArtist;
            if (boxes[4].isChecked()) o.date = r.date;
            if (boxes[5].isChecked()) o.track = r.track;
            if (boxes[6].isChecked()) o.disc = r.disc;
            if (boxes[7].isChecked()) o.genre = r.genre;
            if (boxes[8].isChecked()) o.publisher = r.publisher;
            if (boxes[9].isChecked()) o.isrc = r.isrc;
            if (boxes[10].isChecked()) o.bpm = r.bpm;
            Object[] cv = boxes[keys.length].isChecked() ? cov : null;
            dismiss();
            picker.onPick(o, cv);
        });
        s.show();
    }

    private static LinearLayout.LayoutParams topMargin(int dp) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
        lp.topMargin = Theme.dp(dp);
        return lp;
    }

    private CheckBox box(Context c, String key, String val) {
        CheckBox cb = new CheckBox(c);
        cb.setText(val.isEmpty() ? key + "  (yok)" : key + ":  " + (val.length() > 60 ? val.substring(0, 60) + "…" : val));
        cb.setTextColor(val.isEmpty() ? Theme.TEXT3 : Theme.TEXT);
        cb.setTextSize(14);
        cb.setButtonTintList(android.content.res.ColorStateList.valueOf(Theme.ACCENT));
        cb.setPadding(Theme.dp(8), Theme.dp(2), 0, Theme.dp(2));
        return cb;
    }

    // ------------------------------------------------------------ liste

    private final class ResultAdapter extends BaseAdapter {
        @Override public int getCount() { return results.size(); }
        @Override public Object getItem(int i) { return results.get(i); }
        @Override public long getItemId(int i) { return i; }

        @Override
        public View getView(int pos, View cv, ViewGroup parent) {
            LinearLayout row;
            ImageView iv;
            TextView t1, t2, t3;
            if (cv instanceof LinearLayout) {
                row = (LinearLayout) cv;
                iv = (ImageView) row.getChildAt(0);
                LinearLayout col = (LinearLayout) row.getChildAt(1);
                t1 = (TextView) col.getChildAt(0);
                t2 = (TextView) col.getChildAt(1);
                t3 = (TextView) col.getChildAt(2);
            } else {
                Context c = parent.getContext();
                row = new LinearLayout(c);
                row.setGravity(Gravity.CENTER_VERTICAL);
                row.setPadding(Theme.dp(14), Theme.dp(8), Theme.dp(14), Theme.dp(8));
                iv = new ImageView(c);
                iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
                iv.setClipToOutline(true);
                iv.setBackground(Theme.rounded(Theme.SURFACE3, 12));
                row.addView(iv, new LinearLayout.LayoutParams(Theme.dp(56), Theme.dp(56)));
                LinearLayout col = new LinearLayout(c);
                col.setOrientation(LinearLayout.VERTICAL);
                t1 = Theme.text(c, "", 15, Theme.TEXT, true);
                t1.setSingleLine(true);
                t1.setEllipsize(TextUtils.TruncateAt.END);
                t2 = Theme.text(c, "", 12, Theme.TEXT2, false);
                t2.setSingleLine(true);
                t2.setEllipsize(TextUtils.TruncateAt.END);
                t3 = Theme.text(c, "", 11, Theme.TEXT3, false);
                t3.setSingleLine(true);
                col.addView(t1);
                col.addView(t2, topMargin(3));
                col.addView(t3, topMargin(3));
                LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(0, -2, 1f);
                cp.leftMargin = Theme.dp(12);
                row.addView(col, cp);
                row.setBackground(Theme.ripple(Theme.rounded(Color.TRANSPARENT, 0), 0));
            }
            Online.Result r = results.get(pos);
            t1.setText(r.title);
            t2.setText(r.artist + (r.album.isEmpty() ? "" : "  ·  " + r.album));
            StringBuilder sb = new StringBuilder(r.source);
            if (!r.date.isEmpty()) sb.append("  ·  ").append(r.date.length() >= 4 ? r.date.substring(0, 4) : r.date);
            if (!r.genre.isEmpty()) sb.append("  ·  ").append(r.genre);
            if (r.durationMs > 0) sb.append("  ·  ").append(Utils.dur(r.durationMs));
            t3.setText(sb.toString());
            final String url = r.thumbUrl;
            iv.setTag(url);
            iv.setImageDrawable(null);
            if (url != null && !url.isEmpty()) {
                Bitmap b = IMG.get(url);
                if (b != null) iv.setImageBitmap(b);
                else {
                    final ImageView fiv = iv;
                    net.execute(() -> {
                        try {
                            byte[] d = Online.getBytes(url, 2 * 1024 * 1024);
                            Bitmap bm = Thumbs.decode(d, 160);
                            if (bm != null) {
                                IMG.put(url, bm);
                                main.post(() -> { if (url.equals(fiv.getTag())) fiv.setImageBitmap(bm); });
                            }
                        } catch (Exception ignored) { }
                    });
                }
            }
            return row;
        }
    }
}
