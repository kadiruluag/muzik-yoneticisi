package com.muzikyoneticisi;

import android.app.Activity;
import android.app.Dialog;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.view.Gravity;
import android.view.Window;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.Callable;
import java.util.function.Consumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Aynı şarkıya diğer platformların verdiği türü bulur; kullanıcı seçer, onaylayınca alana yazılır. */
public final class GenreLookup {
    private GenreLookup() {}

    private static final String BROWSER_UA = "Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120 Mobile Safari/537.36";

    private static String norm(String s) {
        s = s.toLowerCase(Locale.ROOT)
                .replaceAll("\\((original|extended|radio|club)( mix| edit)?\\)", " ")
                .replaceAll("[^\\p{L}\\p{N} ]", " ").replaceAll("\\s+", " ").trim();
        return s;
    }

    private static String enc(String s) {
        try { return URLEncoder.encode(s, "UTF-8"); } catch (Exception e) { return s; }
    }

    private static String page(String url) throws Exception {
        HttpURLConnection c = null;
        int code = 0;
        for (int attempt = 0; attempt < 2; attempt++) {
            c = (HttpURLConnection) new URL(url).openConnection();
            c.setConnectTimeout(15000);
            c.setReadTimeout(25000);
            c.setInstanceFollowRedirects(true);
            c.setRequestProperty("User-Agent", BROWSER_UA);
            c.setRequestProperty("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8");
            c.setRequestProperty("Accept-Language", "en-US,en;q=0.9");
            c.setRequestProperty("Referer", "https://www.google.com/");
            c.setRequestProperty("Upgrade-Insecure-Requests", "1");
            code = c.getResponseCode();
            if (code == 200 || (code != 429 && code != 503 && code != 403)) break;
            c.disconnect();
            try { Thread.sleep(1500); } catch (InterruptedException ignored) { }
        }
        if (code != 200) { c.disconnect(); throw new Exception("HTTP " + code); }
        try (InputStream in = c.getInputStream()) {
            ByteArrayOutputStream o = new ByteArrayOutputStream();
            byte[] buf = new byte[16384];
            int n;
            while ((n = in.read(buf)) > 0) { o.write(buf, 0, n); if (o.size() > 3_000_000) break; }
            return o.toString("UTF-8");
        } finally { c.disconnect(); }
    }

    private static String htmlDecode(String s) {
        return s.replace("&amp;", "&").replace("&#39;", "'").replace("&quot;", "\"").replace("&#x27;", "'").trim();
    }

    private static boolean matches(Online.Result r, String artist, String title) {
        String t = norm(title), rt = norm(r.title);
        if (t.isEmpty() || rt.isEmpty()) return false;
        if (!(rt.contains(t) || t.contains(rt))) return false;
        String a = norm(artist);
        if (a.isEmpty()) return true;
        String first = a.split(" ")[0];
        return norm(r.artist).contains(first);
    }

    private static String fromTraxsource(String artist, String title) throws Exception {
        String h;
        try { h = page("https://www.traxsource.com/search?term=" + enc(artist + " " + title)); }
        catch (Exception e) { h = page("https://www.traxsource.com/search/tracks?term=" + enc(artist + " " + title)); }
        String t = norm(title);
        Matcher m = Pattern.compile("<a[^>]*href=\"/title/[^\"]*\"[^>]*>([^<]+)</a>").matcher(h);
        while (m.find()) {
            if (!norm(htmlDecode(m.group(1))).contains(t)) continue;
            String seg = h.substring(m.end(), Math.min(h.length(), m.end() + 3000));
            Matcher g = Pattern.compile("href=\"/genre/\\d+/[^\"]*\"[^>]*>([^<]+)<").matcher(seg);
            if (g.find()) return htmlDecode(g.group(1));
        }
        return "";
    }

    private static String fromBeatport(String artist, String title) throws Exception {
        String h = page("https://www.beatport.com/search/tracks?q=" + enc(artist + " " + title));
        String t = norm(title);
        Matcher m = Pattern.compile("\"(?:track_name|name)\":\"([^\"]{2,120})\"").matcher(h);
        while (m.find()) {
            String nm = htmlDecode(m.group(1).replace("\\u0026", "&"));
            if (!norm(nm).contains(t)) continue;
            String seg = h.substring(m.end(), Math.min(h.length(), m.end() + 2500));
            Matcher g = Pattern.compile("\"genre_name\":\"([^\"]+)\"|\"genre\":\\[\\{[^}]*?\"(?:genre_name|name)\":\"([^\"]+)\"").matcher(seg);
            if (g.find()) return htmlDecode((g.group(1) != null ? g.group(1) : g.group(2)).replace("\\u0026", "&"));
        }
        return "";
    }

    private static String fromItunes(String artist, String title) throws Exception {
        for (Online.Result r : Online.itunes(artist + " " + title, "us")) if (matches(r, artist, title) && !r.genre.isEmpty()) return r.genre;
        return "";
    }

    private static String fromDeezer(String artist, String title) throws Exception {
        for (Online.Result r : Online.deezer(artist + " " + title)) {
            if (!matches(r, artist, title)) continue;
            Online.enrich(r);
            if (!r.genre.isEmpty()) return r.genre;
        }
        return "";
    }

    /** Lucene özel karakterlerini kaçırır (parantez, iki nokta, tırnak… 400 hatası verirdi). */
    private static String lucene(String s) {
        return s.replaceAll("([\\\\+\\-!(){}\\[\\]^\"~*?:/&|])", "\\\\$1");
    }

    private static String fromMusicBrainz(String artist, String title) throws Exception {
        for (Online.Result r : Online.musicbrainz("recording:\"" + lucene(title) + "\" AND artist:\"" + lucene(artist) + "\"")) if (matches(r, artist, title) && !r.genre.isEmpty()) return r.genre;
        return "";
    }

    private static final String[] NAMES = {"Traxsource", "Beatport", "iTunes / Apple Music", "Deezer", "MusicBrainz"};

    public static void show(Activity a, String artist, String title, Consumer<String> apply) {
        if (title.trim().isEmpty()) { Utils.toast(a, "Önce şarkı adını yaz"); return; }
        final String ar = artist.trim(), ti = title.trim();
        Dialog d = new Dialog(a);
        d.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout root = new LinearLayout(a);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackground(Theme.rounded(Theme.SURFACE, 22));
        root.setPadding(Theme.dp(16), Theme.dp(16), Theme.dp(16), Theme.dp(14));
        root.addView(Theme.text(a, "Diğer platformlar bu şarkıya ne tür demiş?", 17, Theme.TEXT, true));
        TextView hint = Theme.text(a, "Birini seç, ardından “Uygula”ya bas.", 12, Theme.TEXT3, false);
        hint.setPadding(0, Theme.dp(4), 0, Theme.dp(10));
        root.addView(hint);
        LinearLayout list = new LinearLayout(a);
        list.setOrientation(LinearLayout.VERTICAL);
        ScrollView sv = new ScrollView(a);
        sv.addView(list);
        root.addView(sv, new LinearLayout.LayoutParams(-1, -2));
        final String[] chosen = {null};
        final TextView[] rows = new TextView[NAMES.length];
        final TextView ok = Theme.text(a, "Uygula", 14, Color.WHITE, true);
        ok.setGravity(Gravity.CENTER);
        ok.setPadding(Theme.dp(18), Theme.dp(11), Theme.dp(18), Theme.dp(11));
        ok.setBackground(Theme.rounded(Theme.SURFACE3, 12));
        for (int i = 0; i < NAMES.length; i++) {
            TextView t = Theme.text(a, NAMES[i] + "  ·  aranıyor…", 15, Theme.TEXT2, false);
            t.setPadding(Theme.dp(14), Theme.dp(13), Theme.dp(14), Theme.dp(13));
            t.setBackground(Theme.rounded(Theme.SURFACE2, 14));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
            lp.bottomMargin = Theme.dp(8);
            list.addView(t, lp);
            rows[i] = t;
        }
        LinearLayout btns = new LinearLayout(a);
        btns.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
        TextView cancel = Theme.text(a, "Vazgeç", 14, Theme.TEXT2, true);
        cancel.setPadding(Theme.dp(14), Theme.dp(10), Theme.dp(14), Theme.dp(10));
        cancel.setOnClickListener(v -> d.dismiss());
        btns.addView(cancel);
        btns.addView(ok);
        LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(-1, -2);
        bp.topMargin = Theme.dp(8);
        root.addView(btns, bp);
        ok.setOnClickListener(v -> { if (chosen[0] != null) { d.dismiss(); apply.accept(chosen[0]); } });
        d.setContentView(root);
        if (d.getWindow() != null) {
            d.getWindow().setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            d.getWindow().setLayout((int) (a.getResources().getDisplayMetrics().widthPixels * 0.94f), -2);
        }
        d.show(); Blur.dialog(d);

        @SuppressWarnings("unchecked")
        Callable<String>[] jobs = new Callable[]{
                () -> fromTraxsource(ar, ti), () -> fromBeatport(ar, ti), () -> fromItunes(ar, ti),
                () -> fromDeezer(ar, ti), () -> fromMusicBrainz(ar, ti)};
        for (int i = 0; i < jobs.length; i++) {
            final int idx = i;
            new Thread(() -> {
                String g = "", err = null;
                try { g = jobs[idx].call(); } catch (Exception e) { err = e.getMessage(); }
                final String fg = g == null ? "" : g.trim(), ferr = err;
                a.runOnUiThread(() -> {
                    TextView t = rows[idx];
                    if (!fg.isEmpty()) {
                        t.setText(NAMES[idx] + "  ·  " + fg);
                        t.setTextColor(Theme.TEXT);
                        t.setOnClickListener(v -> {
                            chosen[0] = fg;
                            for (TextView o : rows) o.setBackground(Theme.rounded(Theme.SURFACE2, 14));
                            t.setBackground(Theme.outline(Theme.SURFACE2, Theme.ACCENT, 14));
                            ok.setBackground(Theme.rippleRound(Theme.ACCENT, 12));
                            ok.setText("Uygula: " + fg);
                        });
                    } else {
                        t.setText(NAMES[idx] + "  ·  " + (ferr != null ? "ulaşılamadı" + (ferr.length() > 3 && ferr.length() < 20 ? " (" + ferr + ")" : "") : "bulunamadı"));
                        t.setTextColor(Theme.TEXT3);
                    }
                });
            }).start();
        }
    }
}
