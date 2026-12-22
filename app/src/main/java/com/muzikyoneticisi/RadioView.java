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
    public interface Host { void close(); void openRecordings(java.io.File dir); }

    private static final class St { String name, url, url2, info, icon; }

    private static final String[] HOSTS = {"all.api.radio-browser.info", "de1.api.radio-browser.info", "nl1.api.radio-browser.info", "at1.api.radio-browser.info"};

    private final Activity a;
    private final Host host;
    private final ListView list;
    private final EditText search;
    private final TextView status, nowName, nowSub;
    private ImageView nowArt;
    private TextView scanBtn;
    private volatile boolean scanning;
    private Ctl cPrev, cPlay, cNext, cRec, cStop;
    private TextView cFav, cPlayLbl, cRecLbl;
    private final Runnable this_load = () -> load();
    private final List<View> ctlViews = new ArrayList<>();
    private final LinearLayout nowBar;
    private final List<TextView> chips = new ArrayList<>();
    private int country = 0;   // 0 Türkiye, 1 Dünya, 2 Favoriler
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
        String[] cn = {"Türkiye", "Dünya", "Favoriler", "Kayıtlar"};
        for (int i = 0; i < cn.length; i++) {
            final int k = i;
            TextView c = Theme.text(a, cn[i], 13, Theme.TEXT2, true);
            c.setPadding(Theme.dp(16), Theme.dp(8), Theme.dp(16), Theme.dp(8));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
            lp.rightMargin = Theme.dp(8);
            cr.addView(c, lp);
            chips.add(c);
            c.setOnClickListener(v -> {
                if (k == 3) {
                    java.io.File d = new java.io.File(android.os.Environment.getExternalStoragePublicDirectory(android.os.Environment.DIRECTORY_MUSIC), "Radyo Kayıtları");
                    d.mkdirs();
                    host.openRecordings(d);
                    return;
                }
                country = k; paintChips(); load();
            });
        }
        col.addView(cr, new LinearLayout.LayoutParams(-1, -2));

        scanBtn = Theme.text(a, "Çalışmayanları tara ve sil", 13, Theme.ACCENT, true);
        scanBtn.setGravity(Gravity.CENTER);
        scanBtn.setPadding(Theme.dp(16), Theme.dp(9), Theme.dp(16), Theme.dp(9));
        scanBtn.setBackground(Theme.rippleRound(Theme.SURFACE3, 16));
        scanBtn.setOnClickListener(v -> scan());
        LinearLayout.LayoutParams scp = new LinearLayout.LayoutParams(-2, -2);
        scp.leftMargin = Theme.dp(16); scp.topMargin = Theme.dp(2); scp.bottomMargin = Theme.dp(2);
        col.addView(scanBtn, scp);

        status = Theme.text(a, "", 13, Theme.TEXT3, false);
        status.setPadding(Theme.dp(20), Theme.dp(4), Theme.dp(20), Theme.dp(4));
        col.addView(status, new LinearLayout.LayoutParams(-1, -2));

        list = new ListView(a);
        list.setDivider(null);
        list.setSelector(new android.graphics.drawable.ColorDrawable(Color.TRANSPARENT));
        list.setOverScrollMode(View.OVER_SCROLL_NEVER);
        list.setVerticalScrollBarEnabled(true);
        list.setScrollBarStyle(View.SCROLLBARS_OUTSIDE_OVERLAY);
        list.setScrollBarSize(Theme.dp(4));
        list.setScrollbarFadingEnabled(true);
        list.setScrollBarDefaultDelayBeforeFade(600);
        list.setFastScrollEnabled(true);
        list.setFastScrollAlwaysVisible(false);
        list.setClipToPadding(false);
        list.setPadding(Theme.dp(12), Theme.dp(4), Theme.dp(12), Theme.dp(16));
        list.setAdapter(adapter);
        list.setOnItemClickListener((p, v, pos, id) -> {
            List<String[]> ql = new ArrayList<>();
            for (St x : cur) ql.add(new String[]{x.name, x.url, x.url2 == null ? "" : x.url2, x.icon == null ? "" : x.icon});
            RadioPlayer.setQueue(ql, pos);
            St s = cur.get(pos);
            RadioPlayer.play(a, s.name, s.url, s.url2);
        });
        col.addView(list, new LinearLayout.LayoutParams(-1, 0, 1f));

        nowBar = new LinearLayout(a);
        nowBar.setOrientation(LinearLayout.VERTICAL);
        nowBar.setPadding(Theme.dp(14), Theme.dp(12), Theme.dp(14), Theme.dp(8));
        nowBar.setBackground(Theme.rounded(Theme.SURFACE, 24));
        LinearLayout top = new LinearLayout(a);
        top.setGravity(Gravity.CENTER_VERTICAL);
        nowArt = new ImageView(a);
        nowArt.setScaleType(ImageView.ScaleType.CENTER_CROP);
        nowArt.setBackground(Theme.rounded(Theme.SURFACE3, 14));
        nowArt.setClipToOutline(true);
        top.addView(nowArt, new LinearLayout.LayoutParams(Theme.dp(60), Theme.dp(60)));
        LinearLayout nt = new LinearLayout(a);
        nt.setOrientation(LinearLayout.VERTICAL);
        nowName = Theme.text(a, "", 15, Theme.TEXT, true);
        nowName.setSingleLine(true);
        nowName.setEllipsize(android.text.TextUtils.TruncateAt.END);
        nowSub = Theme.text(a, "", 12, Theme.TEXT3, false);
        nowSub.setSingleLine(true);
        nowSub.setEllipsize(android.text.TextUtils.TruncateAt.END);
        nt.addView(nowName);
        nt.addView(nowSub);
        LinearLayout.LayoutParams ntp = new LinearLayout.LayoutParams(0, -2, 1f);
        ntp.leftMargin = Theme.dp(12);
        top.addView(nt, ntp);
        nowBar.addView(top, new LinearLayout.LayoutParams(-1, -2));
        LinearLayout ctl = new LinearLayout(a);
        ctl.setGravity(Gravity.CENTER);
        ctl.setPadding(0, Theme.dp(6), 0, 0);
        cPrev = new Ctl(a, 0); cPlay = new Ctl(a, 2); cNext = new Ctl(a, 3); cRec = new Ctl(a, 4); cStop = new Ctl(a, 5);
        cFav = Theme.text(a, "♡", 26, Theme.TEXT2, false);
        cFav.setGravity(Gravity.CENTER);
        View[] cs = {cRec, cPrev, cPlay, cNext, cFav, cStop};
        String[] lb = {"Kayıt", "Önceki", "Duraklat", "Sonraki", "Favori", "Durdur"};
        for (int k = 0; k < cs.length; k++) {
            LinearLayout cell = new LinearLayout(a);
            cell.setOrientation(LinearLayout.VERTICAL);
            cell.setGravity(Gravity.CENTER_HORIZONTAL);
            cs[k].setBackground(Theme.rippleCircle(0));
            cell.addView(cs[k], new LinearLayout.LayoutParams(Theme.dp(50), Theme.dp(42)));
            TextView t = Theme.text(a, lb[k], 10, Theme.TEXT3, false);
            t.setGravity(Gravity.CENTER);
            if (k == 2) cPlayLbl = t;
            if (k == 0) cRecLbl = t;
            cell.addView(t, new LinearLayout.LayoutParams(-2, -2));
            ctl.addView(cell, new LinearLayout.LayoutParams(0, -2, 1f));
            ctlViews.add(cell);
        }
        cPrev.setOnClickListener(v -> RadioPlayer.prev(a));
        cNext.setOnClickListener(v -> RadioPlayer.next(a));
        cPlay.setOnClickListener(v -> RadioPlayer.toggle(a));
        cRec.setOnClickListener(v -> RadioPlayer.toggleRecord());
        cStop.setOnClickListener(v -> RadioPlayer.stop());
        cFav.setOnClickListener(v -> {
            String[] c = RadioPlayer.current();
            if (c == null) { c = new String[]{RadioPlayer.name(), RadioPlayer.url(), "", ""}; }
            boolean was = isFav(c[1]);
            toggleFav(c);
            HeartFx.pop(cFav, !was);
            onRadioChanged();
            if (country == 2) load();
        });
        nowBar.addView(ctl, new LinearLayout.LayoutParams(-1, -2));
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
        nowBar.setVisibility(VISIBLE);
        float al = RadioPlayer.active() ? 1f : 0.45f;
        for (View cv : ctlViews) cv.setAlpha(al);
        nowName.setText(RadioPlayer.active() ? RadioPlayer.name() : "Radyo çalmıyor");
        String sub;
        if (!RadioPlayer.active()) sub = "Listeden bir kanal seç";
        else if (RadioPlayer.paused()) sub = "Duraklatıldı";
        else if (!RadioPlayer.ready()) sub = "Bağlanıyor…";
        else if (!RadioPlayer.track().isEmpty()) sub = RadioPlayer.track();
        else sub = "Canlı yayın çalıyor";
        if (RadioPlayer.recording()) sub = "● Kayıtta  ·  " + sub;
        nowSub.setText(sub);
        cPlayLbl.setText(RadioPlayer.paused() ? "Başlat" : "Duraklat");
        cRecLbl.setText(RadioPlayer.recording() ? "Kaydı bitir" : "Kayıt");
        cPlay.type = RadioPlayer.paused() ? 1 : 2;
        cPlay.invalidate();
        cRec.color = RadioPlayer.recording() ? 0xFFE5484D : Theme.TEXT2;
        cRec.invalidate();
        String[] c = RadioPlayer.current();
        String cu = c != null ? c[1] : RadioPlayer.url();
        boolean fv = isFav(cu);
        cFav.setText(fv ? "♥" : "♡");
        cFav.setTextColor(fv ? 0xFFFF2D55 : Theme.TEXT2);
        android.graphics.Bitmap ab = RadioPlayer.art();
        if (ab == null && c != null && c[3] != null && !c[3].isEmpty()) ab = MEM.get(c[3]);
        if (ab != null) nowArt.setImageBitmap(ab); else nowArt.setImageDrawable(new IconDrawable(IconView.VOLUME, Theme.ACCENT));
        String note = RadioPlayer.takeNote();
        if (!note.isEmpty()) Utils.toast(a, note);
        if (!RadioPlayer.error().isEmpty() && !RadioPlayer.active()) Utils.toast(a, RadioPlayer.error() + " — listeden kaldırıldı");
        if (country != 2) { List<St> ok = new ArrayList<>(); for (St x : cur) if (!RadioDead.is(x.url)) ok.add(x); if (ok.size() != cur.size()) { cur = ok; status.setText(cur.size() + " kanal"); } }
        render();
    }

    /** Listedeki kanalları sırayla dener; açılmayanları listeden siler ve bir daha göstermez. */
    private void scan() {
        if (scanning) { scanning = false; return; }
        if (cur.isEmpty()) { Utils.toast(a, "Taranacak kanal yok"); return; }
        if (country == 2) { Utils.toast(a, "Favoriler taranmaz; bir ülke ya da liste seç"); return; }
        if (!RadioDead.online(a)) { Utils.toast(a, "İnternet bağlantısı yok"); return; }
        scanning = true;
        scanBtn.setText("Taramayı durdur");
        status.setText("Taranıyor 0/" + cur.size());
        final List<St> todo = new ArrayList<>(cur);
        final int total = todo.size();
        final java.util.concurrent.atomic.AtomicInteger next = new java.util.concurrent.atomic.AtomicInteger(0);
        final java.util.concurrent.atomic.AtomicInteger doneN = new java.util.concurrent.atomic.AtomicInteger(0);
        final java.util.concurrent.atomic.AtomicInteger dead = new java.util.concurrent.atomic.AtomicInteger(0);
        final int my = gen;
        for (int w = 0; w < 6; w++) {
            new Thread(() -> {
                while (scanning) {
                    int i = next.getAndIncrement();
                    if (i >= total) break;
                    final St s = todo.get(i);
                    boolean ok = RadioDead.works(s.url);
                    if (!ok && s.url2 != null && !s.url2.isEmpty()) ok = RadioDead.works(s.url2);
                    if (!ok) { RadioDead.add(s.url); dead.incrementAndGet(); }
                    final int dn = doneN.incrementAndGet();
                    a.runOnUiThread(() -> {
                        if (my == gen && country != 2 && RadioDead.is(s.url)) { cur.remove(s); adapter.notifyDataSetChanged(); }
                        status.setText("Taranıyor " + dn + "/" + total + "  ·  " + dead.get() + " çalışmayan silindi");
                        if (dn >= total) { scanning = false; }
                        if (!scanning) { scanBtn.setText("Çalışmayanları tara ve sil"); if (dn >= total) status.setText(cur.size() + " kanal  ·  " + dead.get() + " çalışmayan silindi"); }
                    });
                }
            }).start();
        }
    }

    // ------------------------------------------------------------------ favoriler

    private static List<String[]> favs() {
        List<String[]> r = new ArrayList<>();
        for (String l : Prefs.get("radio_favs", "").split("\n")) {
            if (l.trim().isEmpty()) continue;
            String[] p = l.split("\t", -1);
            if (p.length >= 4) r.add(p);
        }
        return r;
    }
    private static boolean isFav(String url) { for (String[] f : favs()) if (f[1].equals(url)) return true; return false; }
    private static void toggleFav(String[] s) {
        List<String[]> l = favs();
        boolean removed = false;
        for (int i = 0; i < l.size(); i++) if (l.get(i)[1].equals(s[1])) { l.remove(i); removed = true; break; }
        if (!removed) l.add(0, new String[]{s[0], s[1], s[2] == null ? "" : s[2], s[3] == null ? "" : s[3]});
        StringBuilder sb = new StringBuilder();
        for (String[] f : l) sb.append(f[0].replace('\t', ' ').replace('\n', ' ')).append('\t').append(f[1]).append('\t').append(f[2]).append('\t').append(f[3]).append('\n');
        Prefs.put("radio_favs", sb.toString());
    }

    /** Oynatma düğmeleri için küçük çizim görünümü. */
    private static final class Ctl extends View {
        int type, color = Theme.TEXT;
        private final android.graphics.Paint p = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        Ctl(android.content.Context c, int t) { super(c); type = t; color = t == 4 ? Theme.TEXT2 : Theme.TEXT; }
        @Override protected void onDraw(android.graphics.Canvas cv) {
            float w = getWidth(), h = getHeight(), cx = w / 2, cy = h / 2, s = Theme.dp(9);
            p.setColor(color);
            p.setStyle(android.graphics.Paint.Style.FILL);
            android.graphics.Path pa = new android.graphics.Path();
            switch (type) {
                case 0: cv.drawRect(cx - s, cy - s, cx - s + Theme.dp(3), cy + s, p);
                    pa.moveTo(cx + s, cy - s); pa.lineTo(cx + s, cy + s); pa.lineTo(cx - s + Theme.dp(4), cy); pa.close(); cv.drawPath(pa, p); break;
                case 1: pa.moveTo(cx - s * 0.7f, cy - s * 1.2f); pa.lineTo(cx - s * 0.7f, cy + s * 1.2f); pa.lineTo(cx + s * 1.1f, cy); pa.close(); cv.drawPath(pa, p); break;
                case 2: cv.drawRect(cx - s * 0.8f, cy - s, cx - s * 0.2f, cy + s, p); cv.drawRect(cx + s * 0.2f, cy - s, cx + s * 0.8f, cy + s, p); break;
                case 3: cv.drawRect(cx + s - Theme.dp(3), cy - s, cx + s, cy + s, p);
                    pa.moveTo(cx - s, cy - s); pa.lineTo(cx - s, cy + s); pa.lineTo(cx + s - Theme.dp(4), cy); pa.close(); cv.drawPath(pa, p); break;
                case 4: cv.drawCircle(cx, cy, s * 0.9f, p); break;
                default: cv.drawRect(cx - s * 0.8f, cy - s * 0.8f, cx + s * 0.8f, cy + s * 0.8f, p);
            }
        }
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
        if (ct == 2) {
            List<St> fl = new ArrayList<>();
            for (String[] f : favs()) {
                if (!q.isEmpty() && !f[0].toLowerCase().contains(q.toLowerCase())) continue;
                St s = new St(); s.name = f[0]; s.url = f[1]; s.url2 = f[2]; s.icon = f[3]; s.info = "Favori";
                fl.add(s);
            }
            cur = fl;
            status.setText(fl.isEmpty() ? "Henüz favori yok. Bir kanalın ♡ simgesine dokun." : fl.size() + " favori");
            adapter.notifyDataSetChanged();
            return;
        }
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
                if (url.isEmpty() || nm.isEmpty() || !url.startsWith("http") || RadioDead.is(url)) continue;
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
                TextView hb = Theme.text(a, "♡", 24, Theme.TEXT3, false);
                hb.setGravity(Gravity.CENTER);
                row.addView(hb, new LinearLayout.LayoutParams(Theme.dp(44), Theme.dp(44)));
                row.setTag(new Object[]{iv, ph, n, i, hb});
                row.setBackground(Theme.ripple(Theme.rounded(Color.TRANSPARENT, 0), 0));
            } else row = (LinearLayout) cv;
            Object[] hs = (Object[]) row.getTag();
            ImageView iv = (ImageView) hs[0]; TextView ph = (TextView) hs[1], n = (TextView) hs[2], i = (TextView) hs[3];
            final St s = cur.get(pos);
            final TextView hb = (TextView) hs[4];
            boolean fav = isFav(s.url);
            hb.setText(fav ? "♥" : "♡");
            hb.setTextColor(fav ? 0xFFFF2D55 : Theme.TEXT3);
            hb.setOnClickListener(v -> {
                boolean was = isFav(s.url);
                toggleFav(new String[]{s.name, s.url, s.url2 == null ? "" : s.url2, s.icon == null ? "" : s.icon});
                boolean nowFav = !was;
                hb.setText(nowFav ? "♥" : "♡");
                hb.setTextColor(nowFav ? 0xFFFF2D55 : Theme.TEXT3);
                HeartFx.pop(hb, nowFav);
                if (country == 2 && !nowFav) hb.postDelayed(this_load, 450);
                onRadioChanged();
            });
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
