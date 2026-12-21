package com.muzikyoneticisi;

import android.app.Activity;
import android.graphics.Color;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.BaseAdapter;
import android.widget.ImageView;
import android.widget.ListView;
import android.view.ViewGroup;
import android.widget.TextView;
import java.io.File;
import java.net.URLEncoder;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.json.JSONArray;
import org.json.JSONObject;

/** Canlı Radyo: açık radyo dizini (radio-browser.info) üzerinden kanal arar ve çalar. */
public final class RadioView extends FrameLayout implements RadioPlayer.Listener {
    public interface Host { void close(); }

    private static final class St { String name, url, url2, info, icon; }

    private static final String[] HOSTS = {"all.api.radio-browser.info", "de1.api.radio-browser.info", "nl1.api.radio-browser.info", "at1.api.radio-browser.info"};

    private final Activity a;
    private final Host host;
    private final ListView list;
    private final EditText search;
    private final TextView status, nowName, nowSub;
    private final LinearLayout nowBar;
    private final List<TextView> chips = new ArrayList<>();
    private int country = 0;   // 0 Türkiye, 1 Dünya
    private String query = "";
    private int gen;
    private final android.os.Handler h = new android.os.Handler(android.os.Looper.getMainLooper());
    private List<St> cur = new ArrayList<>();
    private final Adapter adapter = new Adapter();
    private static final java.util.concurrent.ExecutorService ICO = java.util.concurrent.Executors.newFixedThreadPool(4);
    private static final android.util.LruCache<String, android.graphics.Bitmap> MEM = new android.util.LruCache<>(150);

    public RadioView(Activity a, Host host) {
        super(a);
        this.a = a;
        this.host = host;
        setBackground(Theme.pageBg(a));
        setClickable(true);
        LinearLayout col = new LinearLayout(a);
        col.setOrientation(LinearLayout.VERTICAL);

        LinearLayout bar = new LinearLayout(a);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(Theme.dp(6), Theme.dp(8), Theme.dp(8), Theme.dp(4));
        FrameLayout back = new FrameLayout(a);
        back.setBackground(Theme.rippleCircle(0));
        back.addView(new IconView(a, IconView.BACK, Theme.TEXT), new FrameLayout.LayoutParams(Theme.dp(24), Theme.dp(24), Gravity.CENTER));
        back.setOnClickListener(v -> host.close());
        bar.addView(back, new LinearLayout.LayoutParams(Theme.dp(48), Theme.dp(48)));
        TextView title = Theme.text(a, "Canlı Radyo", 20, Theme.TEXT, true);
        LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(0, -2, 1f);
        tp.leftMargin = Theme.dp(6);
        bar.addView(title, tp);
        col.addView(bar, new LinearLayout.LayoutParams(-1, -2));

        search = new EditText(a);
        search.setHint("Radyo ara (ör. Power, Kral, Slow…)");
        search.setHintTextColor(Theme.TEXT3);
        search.setTextColor(Theme.TEXT);
        search.setTextSize(15);
        search.setSingleLine(true);
        search.setImeOptions(EditorInfo.IME_ACTION_SEARCH);
        search.setPadding(Theme.dp(16), Theme.dp(10), Theme.dp(16), Theme.dp(10));
        search.setBackground(Theme.rounded(Theme.SURFACE2, 18));
        LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(-1, Theme.dp(46));
        sp.leftMargin = Theme.dp(16); sp.rightMargin = Theme.dp(16); sp.topMargin = Theme.dp(4);
        col.addView(search, sp);

        LinearLayout cr = new LinearLayout(a);
        cr.setPadding(Theme.dp(16), Theme.dp(10), Theme.dp(16), Theme.dp(4));
        String[] cn = {"Türkiye", "Dünya"};
        for (int i = 0; i < cn.length; i++) {
            final int k = i;
            TextView c = Theme.text(a, cn[i], 13, Theme.TEXT2, true);
            c.setPadding(Theme.dp(16), Theme.dp(8), Theme.dp(16), Theme.dp(8));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
            lp.rightMargin = Theme.dp(8);
            cr.addView(c, lp);
            chips.add(c);
            c.setOnClickListener(v -> { country = k; paintChips(); load(); });
        }
        col.addView(cr, new LinearLayout.LayoutParams(-1, -2));

        status = Theme.text(a, "", 13, Theme.TEXT3, false);
        status.setPadding(Theme.dp(20), Theme.dp(4), Theme.dp(20), Theme.dp(4));
        col.addView(status, new LinearLayout.LayoutParams(-1, -2));

        list = new ListView(a);
        list.setDivider(null);
        list.setSelector(new android.graphics.drawable.ColorDrawable(Color.TRANSPARENT));
        list.setOverScrollMode(View.OVER_SCROLL_NEVER);
        list.setClipToPadding(false);
        list.setPadding(Theme.dp(12), Theme.dp(4), Theme.dp(12), Theme.dp(16));
        list.setAdapter(adapter);
        list.setOnItemClickListener((p, v, pos, id) -> { St s = cur.get(pos); RadioPlayer.play(a, s.name, s.url, s.url2); });
        col.addView(list, new LinearLayout.LayoutParams(-1, 0, 1f));

        nowBar = new LinearLayout(a);
        nowBar.setGravity(Gravity.CENTER_VERTICAL);
        nowBar.setPadding(Theme.dp(18), Theme.dp(10), Theme.dp(12), Theme.dp(10));
        nowBar.setBackground(Theme.rounded(Theme.SURFACE, 22));
        LinearLayout nt = new LinearLayout(a);
        nt.setOrientation(LinearLayout.VERTICAL);
        nowName = Theme.text(a, "", 15, Theme.TEXT, true);
        nowName.setSingleLine(true);
        nowSub = Theme.text(a, "", 12, Theme.TEXT3, false);
        nt.addView(nowName);
        nt.addView(nowSub);
        nowBar.addView(nt, new LinearLayout.LayoutParams(0, -2, 1f));
        TextView stop = Theme.text(a, "Durdur", 14, Color.WHITE, true);
        stop.setGravity(Gravity.CENTER);
        stop.setPadding(Theme.dp(18), Theme.dp(10), Theme.dp(18), Theme.dp(10));
        stop.setBackground(Theme.rounded(0xFFE5484D, 18));
        stop.setOnClickListener(v -> RadioPlayer.stop());
        nowBar.addView(stop, new LinearLayout.LayoutParams(-2, -2));
        LinearLayout.LayoutParams nl = new LinearLayout.LayoutParams(-1, -2);
        nl.leftMargin = Theme.dp(12); nl.rightMargin = Theme.dp(12); nl.bottomMargin = Theme.dp(14);
        col.addView(nowBar, nl);
        addView(col, new FrameLayout.LayoutParams(-1, -1));

        search.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int st, int c, int af) { }
            @Override public void onTextChanged(CharSequence s, int st, int b, int c) { }
            @Override public void afterTextChanged(Editable s) {
                final String q = s.toString().trim();
                h.removeCallbacksAndMessages("q");
                h.postAtTime(() -> { query = q; load(); }, "q", android.os.SystemClock.uptimeMillis() + 600);
            }
        });
        paintChips();
        onRadioChanged();
        load();
    }

    @Override protected void onAttachedToWindow() { super.onAttachedToWindow(); RadioPlayer.add(this); onRadioChanged(); }
    @Override protected void onDetachedFromWindow() { RadioPlayer.remove(this); super.onDetachedFromWindow(); }

    public boolean back() { host.close(); return true; }

    private void paintChips() {
        for (int i = 0; i < chips.size(); i++) {
            boolean on = i == country;
            chips.get(i).setBackground(Theme.rounded(on ? Theme.ACCENT : Theme.SURFACE3, 16));
            chips.get(i).setTextColor(on ? Color.WHITE : Theme.TEXT2);
        }
    }

    @Override public void onRadioChanged() {
        boolean on = RadioPlayer.active() || !RadioPlayer.error().isEmpty();
        nowBar.setVisibility(RadioPlayer.active() ? VISIBLE : GONE);
        nowName.setText(RadioPlayer.name());
        nowSub.setText(RadioPlayer.ready() ? "Canlı yayın çalıyor" : "Bağlanıyor…");
        if (!RadioPlayer.error().isEmpty() && !RadioPlayer.active()) Utils.toast(a, RadioPlayer.error() + " — başka bir kanal dene");
        render();
    }

    // ------------------------------------------------------------------ veri

    private static String enc(String s) { try { return URLEncoder.encode(s, "UTF-8"); } catch (Exception e) { return s; } }

    private File cacheFile() { return new File(a.getFilesDir(), "radyo_" + country + "_" + Math.abs(query.hashCode()) + ".json"); }

    private static String fetch(String u) throws java.io.IOException {
        java.net.HttpURLConnection c = (java.net.HttpURLConnection) new java.net.URL(u).openConnection();
        c.setConnectTimeout(4000);
        c.setReadTimeout(8000);
        c.setRequestProperty("User-Agent", "MuzikYoneticisi/1.0");
        if (c.getResponseCode() != 200) { c.disconnect(); throw new java.io.IOException("HTTP"); }
        try (java.io.InputStream in = c.getInputStream()) {
            java.io.ByteArrayOutputStream bo = new java.io.ByteArrayOutputStream();
            byte[] b = new byte[16384]; int n;
            while ((n = in.read(b)) > 0) { bo.write(b, 0, n); if (bo.size() > 8 * 1024 * 1024) break; }
            return bo.toString("UTF-8");
        } finally { c.disconnect(); }
    }

    private static String readFile(File f) {
        try (java.io.FileInputStream in = new java.io.FileInputStream(f)) {
            java.io.ByteArrayOutputStream bo = new java.io.ByteArrayOutputStream();
            byte[] b = new byte[16384]; int n;
            while ((n = in.read(b)) > 0) bo.write(b, 0, n);
            return bo.toString("UTF-8");
        } catch (Throwable t) { return null; }
    }

    private void load() {
        final int my = ++gen;
        final String q = query;
        final int ct = country;
        final File cf = cacheFile();
        // 1) önbellek varsa hemen göster
        final String cachedJson = cf.exists() ? readFile(cf) : null;
        if (cachedJson != null) {
            cur = parse(cachedJson);
            status.setText(cur.size() + " kanal — güncelleniyor…");
            adapter.notifyDataSetChanged();
            list.setSelection(0);
        } else {
            cur = new ArrayList<>();
            adapter.notifyDataSetChanged();
            status.setText("Kanallar yükleniyor…");
        }
        // 2) tüm sunuculara aynı anda sor, ilk gelen kazanır
        final java.util.concurrent.atomic.AtomicBoolean done = new java.util.concurrent.atomic.AtomicBoolean(false);
        final java.util.concurrent.atomic.AtomicInteger fails = new java.util.concurrent.atomic.AtomicInteger(0);
        final String path = "/json/stations/search?hidebroken=true&lastcheckok=1&order=clickcount&reverse=true&limit=250"
                + (ct == 0 ? "&countrycode=TR" : "") + (q.isEmpty() ? "" : "&name=" + enc(q));
        for (final String hst : HOSTS) {
            new Thread(() -> {
                String json = null;
                try { json = fetch("https://" + hst + path); } catch (Throwable ignored) { }
                if (json != null && done.compareAndSet(false, true)) {
                    try (java.io.FileOutputStream o = new java.io.FileOutputStream(cf)) { o.write(json.getBytes("UTF-8")); } catch (Throwable ignored) { }
                    final List<St> res = parse(json);
                    a.runOnUiThread(() -> {
                        if (my != gen) return;
                        cur = res;
                        status.setText(res.isEmpty() ? "Sonuç yok." : res.size() + " kanal");
                        adapter.notifyDataSetChanged();
                        if (cachedJson == null) list.setSelection(0);
                    });
                } else if (json == null && fails.incrementAndGet() == HOSTS.length && !done.get()) {
                    a.runOnUiThread(() -> {
                        if (my != gen) return;
                        status.setText(cachedJson != null ? cur.size() + " kanal (çevrimdışı kayıt)" : "Kanal listesi alınamadı. İnternet bağlantını kontrol et.");
                    });
                }
            }).start();
        }
    }

    private static List<St> parse(String json) {
        List<St> r = new ArrayList<>();
        if (json == null) return r;
        try {
            JSONArray arr = new JSONArray(json);
            Set<String> seen = new HashSet<>();
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.getJSONObject(i);
                String url = o.optString("url_resolved", "").trim();
                String url2 = o.optString("url", "").trim();
                if (url.isEmpty()) { url = url2; url2 = ""; }
                String nm = o.optString("name", "").trim().replaceAll("\\s+", " ");
                if (url.isEmpty() || nm.isEmpty() || !url.startsWith("http")) continue;
                if (!seen.add(nm.toLowerCase())) continue;
                St s = new St();
                s.name = nm; s.url = url; s.url2 = url2.equals(url) ? "" : url2;
                s.icon = o.optString("favicon", "").trim();
                StringBuilder sb = new StringBuilder();
                String tags = o.optString("tags", "");
                if (!tags.isEmpty()) { String[] tg = tags.split(","); for (int k = 0; k < Math.min(3, tg.length); k++) { if (sb.length() > 0) sb.append(", "); sb.append(tg[k].trim()); } }
                int br = o.optInt("bitrate", 0);
                String codec = o.optString("codec", "");
                if (br > 0) { if (sb.length() > 0) sb.append("  ·  "); sb.append(br).append(" kbps"); }
                if (!codec.isEmpty() && !codec.equals("UNKNOWN")) sb.append(" ").append(codec);
                s.info = sb.toString();
                r.add(s);
            }
        } catch (Throwable ignored) { }
        return r;
    }

    // ------------------------------------------------------------------ liste

    private void render() { adapter.notifyDataSetChanged(); }

    private static String hash(String s) { return Integer.toHexString(s.hashCode()); }

    private void loadIcon(final ImageView iv, final St s, final TextView ph) {
        final String key = s.icon;
        iv.setTag(key);
        iv.setImageDrawable(null);
        ph.setVisibility(VISIBLE);
        if (key == null || !key.startsWith("http")) return;
        android.graphics.Bitmap m = MEM.get(key);
        if (m != null) { iv.setImageBitmap(m); ph.setVisibility(GONE); return; }
        ICO.execute(() -> {
            android.graphics.Bitmap bm = null;
            File dir = new File(a.getFilesDir(), "radyo_ico");
            dir.mkdirs();
            File f = new File(dir, hash(key) + ".png");
            File bad = new File(dir, hash(key) + ".bad");
            if (bad.exists()) return;
            try {
                if (f.exists()) bm = android.graphics.BitmapFactory.decodeFile(f.getAbsolutePath());
                if (bm == null) {
                    java.net.HttpURLConnection c = (java.net.HttpURLConnection) new java.net.URL(key).openConnection();
                    c.setConnectTimeout(4000); c.setReadTimeout(6000);
                    c.setRequestProperty("User-Agent", "MuzikYoneticisi/1.0");
                    if (c.getResponseCode() == 200) {
                        java.io.ByteArrayOutputStream bo = new java.io.ByteArrayOutputStream();
                        try (java.io.InputStream in = c.getInputStream()) {
                            byte[] b = new byte[8192]; int n;
                            while ((n = in.read(b)) > 0) { bo.write(b, 0, n); if (bo.size() > 400 * 1024) { bo.reset(); break; } }
                        }
                        byte[] d = bo.toByteArray();
                        if (d.length > 0) {
                            android.graphics.BitmapFactory.Options op = new android.graphics.BitmapFactory.Options();
                            op.inJustDecodeBounds = true;
                            android.graphics.BitmapFactory.decodeByteArray(d, 0, d.length, op);
                            int sm = 1;
                            while (op.outWidth / sm > 192) sm *= 2;
                            op = new android.graphics.BitmapFactory.Options();
                            op.inSampleSize = sm;
                            bm = android.graphics.BitmapFactory.decodeByteArray(d, 0, d.length, op);
                            if (bm != null) try (java.io.FileOutputStream o = new java.io.FileOutputStream(f)) { bm.compress(android.graphics.Bitmap.CompressFormat.PNG, 90, o); } catch (Throwable ignored) { }
                        }
                    }
                    c.disconnect();
                }
            } catch (Throwable ignored) { }
            if (bm == null) { try { bad.createNewFile(); } catch (Throwable ignored) { } return; }
            final android.graphics.Bitmap fb = bm;
            MEM.put(key, fb);
            a.runOnUiThread(() -> { if (key.equals(iv.getTag())) { iv.setImageBitmap(fb); ph.setVisibility(GONE); } });
        });
    }

    private final class Adapter extends BaseAdapter {
        @Override public int getCount() { return cur.size(); }
        @Override public Object getItem(int i) { return cur.get(i); }
        @Override public long getItemId(int i) { return i; }

        @Override public View getView(int pos, View cv, ViewGroup parent) {
            LinearLayout row;
            if (cv == null) {
                row = new LinearLayout(a);
                row.setGravity(Gravity.CENTER_VERTICAL);
                row.setPadding(Theme.dp(12), Theme.dp(7), Theme.dp(14), Theme.dp(7));
                FrameLayout ib = new FrameLayout(a);
                ib.setBackground(Theme.rounded(Theme.SURFACE3, 14));
                ImageView iv = new ImageView(a);
                iv.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
                iv.setPadding(Theme.dp(4), Theme.dp(4), Theme.dp(4), Theme.dp(4));
                TextView ph = Theme.text(a, "", 18, Theme.ACCENT, true);
                ph.setGravity(Gravity.CENTER);
                ib.addView(ph, new FrameLayout.LayoutParams(-1, -1));
                ib.addView(iv, new FrameLayout.LayoutParams(-1, -1));
                row.addView(ib, new LinearLayout.LayoutParams(Theme.dp(52), Theme.dp(52)));
                LinearLayout tx = new LinearLayout(a);
                tx.setOrientation(LinearLayout.VERTICAL);
                TextView n = Theme.text(a, "", 16, Theme.TEXT, false);
                n.setSingleLine(true);
                n.setEllipsize(android.text.TextUtils.TruncateAt.END);
                TextView i = Theme.text(a, "", 12, Theme.TEXT3, false);
                i.setSingleLine(true);
                i.setEllipsize(android.text.TextUtils.TruncateAt.END);
                tx.addView(n);
                tx.addView(i);
                LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(0, -2, 1f);
                tl.leftMargin = Theme.dp(14);
                row.addView(tx, tl);
                row.addView(new IconView(a, IconView.PLAY, Theme.TEXT3), new LinearLayout.LayoutParams(Theme.dp(22), Theme.dp(22)));
                row.setTag(new Object[]{iv, ph, n, i});
                row.setBackground(Theme.ripple(Theme.rounded(Color.TRANSPARENT, 0), 0));
            } else row = (LinearLayout) cv;
            Object[] hs = (Object[]) row.getTag();
            ImageView iv = (ImageView) hs[0]; TextView ph = (TextView) hs[1], n = (TextView) hs[2], i = (TextView) hs[3];
            St s = cur.get(pos);
            boolean on = RadioPlayer.active() && s.url.equals(RadioPlayer.url());
            n.setText(s.name);
            n.setTextColor(on ? Theme.ACCENT : Theme.TEXT);
            n.setTypeface(null, on ? android.graphics.Typeface.BOLD : android.graphics.Typeface.NORMAL);
            i.setText(s.info);
            i.setVisibility(s.info.isEmpty() ? GONE : VISIBLE);
            ph.setText(s.name.isEmpty() ? "♪" : s.name.substring(0, 1).toUpperCase(new java.util.Locale("tr", "TR")));
            loadIcon(iv, s, ph);
            return row;
        }
    }
}
