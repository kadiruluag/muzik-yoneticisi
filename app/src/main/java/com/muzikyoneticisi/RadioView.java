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
import android.widget.ScrollView;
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

    private static final class St { String name, url, info; }

    private static final String[] HOSTS = {"all.api.radio-browser.info", "de1.api.radio-browser.info", "nl1.api.radio-browser.info", "at1.api.radio-browser.info"};

    private final Activity a;
    private final Host host;
    private final LinearLayout list;
    private final EditText search;
    private final TextView status, nowName, nowSub;
    private final LinearLayout nowBar;
    private final List<TextView> chips = new ArrayList<>();
    private int country = 0;   // 0 Türkiye, 1 Dünya
    private String query = "";
    private int gen;
    private final android.os.Handler h = new android.os.Handler(android.os.Looper.getMainLooper());
    private List<St> cur = new ArrayList<>();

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

        ScrollView sv = new ScrollView(a);
        sv.setOverScrollMode(View.OVER_SCROLL_NEVER);
        list = new LinearLayout(a);
        list.setOrientation(LinearLayout.VERTICAL);
        list.setPadding(Theme.dp(16), Theme.dp(4), Theme.dp(16), Theme.dp(16));
        sv.addView(list);
        col.addView(sv, new LinearLayout.LayoutParams(-1, 0, 1f));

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

    private void load() {
        final int my = ++gen;
        status.setText("Kanallar yükleniyor…");
        final String q = query;
        final int ct = country;
        final File cf = cacheFile();
        new Thread(() -> {
            String json = null;
            for (String hst : HOSTS) {
                try {
                    String u = "https://" + hst + "/json/stations/search?hidebroken=true&lastcheckok=1&order=clickcount&reverse=true&limit=300"
                            + (ct == 0 ? "&countrycode=TR" : "") + (q.isEmpty() ? "" : "&name=" + enc(q));
                    json = new String(Online.getBytes(u, 6 * 1024 * 1024), "UTF-8");
                    break;
                } catch (Throwable ignored) { }
            }
            boolean cached = false;
            if (json != null) { try (java.io.FileOutputStream o = new java.io.FileOutputStream(cf)) { o.write(json.getBytes("UTF-8")); } catch (Throwable ignored) { } }
            else if (cf.exists()) {
                try (java.io.FileInputStream in = new java.io.FileInputStream(cf)) {
                    java.io.ByteArrayOutputStream bo = new java.io.ByteArrayOutputStream();
                    byte[] b = new byte[8192]; int n;
                    while ((n = in.read(b)) > 0) bo.write(b, 0, n);
                    json = bo.toString("UTF-8"); cached = true;
                } catch (Throwable ignored) { }
            }
            final List<St> res = parse(json);
            final boolean fromCache = cached, fail = json == null;
            a.runOnUiThread(() -> {
                if (my != gen) return;
                cur = res;
                status.setText(fail ? "Kanal listesi alınamadı. İnternet bağlantını kontrol et."
                        : res.isEmpty() ? "Sonuç yok." : res.size() + " kanal" + (fromCache ? " (çevrimdışı kayıt)" : ""));
                render();
            });
        }).start();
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
                if (url.isEmpty()) url = o.optString("url", "").trim();
                String nm = o.optString("name", "").trim().replaceAll("\\s+", " ");
                if (url.isEmpty() || nm.isEmpty() || !url.startsWith("http")) continue;
                if (!seen.add(nm.toLowerCase())) continue;
                St s = new St();
                s.name = nm; s.url = url;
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

    private void render() {
        list.removeAllViews();
        LinearLayout g = new LinearLayout(a);
        g.setOrientation(LinearLayout.VERTICAL);
        g.setBackground(Theme.rounded(Theme.SURFACE, 26));
        if (cur.isEmpty()) return;
        list.addView(g, new LinearLayout.LayoutParams(-1, -2));
        boolean first = true;
        for (final St s : cur) {
            if (!first) {
                View d = new View(a);
                d.setBackgroundColor(Theme.SURFACE3);
                d.setAlpha(0.6f);
                LinearLayout.LayoutParams dl = new LinearLayout.LayoutParams(-1, 1);
                dl.leftMargin = Theme.dp(18);
                g.addView(d, dl);
            }
            first = false;
            boolean on = RadioPlayer.active() && s.url.equals(RadioPlayer.url());
            LinearLayout row = new LinearLayout(a);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setMinimumHeight(Theme.dp(60));
            row.setPadding(Theme.dp(18), Theme.dp(8), Theme.dp(14), Theme.dp(8));
            row.setBackground(Theme.ripple(Theme.rounded(Color.TRANSPARENT, 0), 0));
            row.addView(new IconView(a, on ? IconView.VOLUME : IconView.PLAY, on ? Theme.ACCENT : Theme.TEXT3), new LinearLayout.LayoutParams(Theme.dp(24), Theme.dp(24)));
            LinearLayout tx = new LinearLayout(a);
            tx.setOrientation(LinearLayout.VERTICAL);
            TextView n = Theme.text(a, s.name, 16, on ? Theme.ACCENT : Theme.TEXT, on);
            n.setSingleLine(true);
            n.setEllipsize(android.text.TextUtils.TruncateAt.END);
            tx.addView(n);
            if (!s.info.isEmpty()) {
                TextView i = Theme.text(a, s.info, 12, Theme.TEXT3, false);
                i.setSingleLine(true);
                i.setEllipsize(android.text.TextUtils.TruncateAt.END);
                tx.addView(i);
            }
            LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(0, -2, 1f);
            tl.leftMargin = Theme.dp(16);
            row.addView(tx, tl);
            row.setOnClickListener(v -> RadioPlayer.play(a, s.name, s.url));
            g.addView(row);
        }
    }
}
