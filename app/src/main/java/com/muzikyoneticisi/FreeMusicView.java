package com.muzikyoneticisi;

import android.app.Activity;
import android.graphics.Color;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.widget.BaseAdapter;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * Özgür Müzik: Internet Archive'daki Creative Commons / kamu malı müziklerde arama ve indirme.
 * Her parça için FLAC varsa FLAC, yoksa en yüksek kaliteli MP3 indirilir.
 */
public final class FreeMusicView extends FrameLayout {
    public interface Host { void close(); void openFolder(File dir); }

    private static final class Item { String id, title, creator; }
    private static final class Track { String name, title, fmt, ext; long size; int rank; }

    private final Activity a;
    private final Host host;
    private final EditText search;
    private final TextView status, dlAll, head;
    private final ListView list;
    private final Handler ui = new Handler(Looper.getMainLooper());
    private final List<Item> items = new ArrayList<>();
    private final List<Track> tracks = new ArrayList<>();
    private Item open;
    private int gen;
    private volatile boolean cancel;
    private volatile boolean downloading;
    private final Adapter adapter = new Adapter();

    public FreeMusicView(Activity a, Host host) {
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
        back.setOnClickListener(v -> back());
        bar.addView(back, new LinearLayout.LayoutParams(Theme.dp(48), Theme.dp(48)));
        head = Theme.text(a, "Özgür Müzik", 20, Theme.TEXT, true);
        head.setSingleLine(true);
        head.setEllipsize(android.text.TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams hp = new LinearLayout.LayoutParams(0, -2, 1f);
        hp.leftMargin = Theme.dp(6);
        bar.addView(head, hp);
        col.addView(bar, new LinearLayout.LayoutParams(-1, -2));

        search = new EditText(a);
        search.setHint("Sanatçı, albüm ya da tür ara");
        search.setHintTextColor(Theme.TEXT3);
        search.setTextColor(Theme.TEXT);
        search.setTextSize(15);
        search.setSingleLine(true);
        search.setImeOptions(EditorInfo.IME_ACTION_SEARCH);
        search.setPadding(Theme.dp(16), Theme.dp(10), Theme.dp(16), Theme.dp(10));
        search.setBackground(Theme.rounded(Theme.SURFACE2, 18));
        search.setOnEditorActionListener((v, id, e) -> { doSearch(search.getText().toString().trim()); return true; });
        LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(-1, Theme.dp(46));
        sp.leftMargin = Theme.dp(16); sp.rightMargin = Theme.dp(16); sp.topMargin = Theme.dp(4);
        col.addView(search, sp);

        status = Theme.text(a, "Creative Commons ve kamu malı müzikleri ara. FLAC varsa FLAC, yoksa en iyi MP3 inecek.", 13, Theme.TEXT3, false);
        status.setPadding(Theme.dp(20), Theme.dp(8), Theme.dp(20), Theme.dp(6));
        col.addView(status, new LinearLayout.LayoutParams(-1, -2));

        dlAll = Theme.text(a, "Hepsini indir", 14, Color.WHITE, true);
        dlAll.setGravity(Gravity.CENTER);
        dlAll.setBackground(Theme.rippleRound(Theme.ACCENT, 20));
        dlAll.setVisibility(View.GONE);
        dlAll.setOnClickListener(v -> downloadAll());
        LinearLayout.LayoutParams dp = new LinearLayout.LayoutParams(-1, Theme.dp(46));
        dp.leftMargin = Theme.dp(16); dp.rightMargin = Theme.dp(16); dp.bottomMargin = Theme.dp(6);
        col.addView(dlAll, dp);

        list = new ListView(a);
        list.setDivider(null);
        list.setSelector(new android.graphics.drawable.ColorDrawable(Color.TRANSPARENT));
        list.setOverScrollMode(View.OVER_SCROLL_NEVER);
        list.setClipToPadding(false);
        list.setPadding(Theme.dp(12), Theme.dp(4), Theme.dp(12), Theme.dp(16));
        list.setAdapter(adapter);
        list.setOnItemClickListener((p, v, pos, id) -> {
            if (open == null) openItem(items.get(pos));
            else downloadTracks(java.util.Collections.singletonList(tracks.get(pos)));
        });
        col.addView(list, new LinearLayout.LayoutParams(-1, 0, 1f));
        addView(col, new FrameLayout.LayoutParams(-1, -1));
    }

    public void back() {
        if (open != null) {
            open = null;
            tracks.clear();
            head.setText("Özgür Müzik");
            dlAll.setVisibility(View.GONE);
            status.setText(items.size() + " sonuç");
            adapter.notifyDataSetChanged();
            return;
        }
        cancel = true;
        host.close();
    }

    // ------------------------------------------------------------------ arama

    private void fetchItems(String url, List<Item> out, boolean filterLicense) throws Exception {
        JSONObject o = new JSONObject(new String(Online.getBytes(url, 2 * 1024 * 1024), "UTF-8"));
        JSONArray docs = o.getJSONObject("response").getJSONArray("docs");
        for (int i = 0; i < docs.length(); i++) {
            JSONObject d = docs.getJSONObject(i);
            if (filterLicense) {
                String lic = flat(d.opt("licenseurl")).toLowerCase();
                if (!(lic.contains("creativecommons") || lic.contains("publicdomain"))) continue;
            }
            Item it = new Item();
            it.id = d.optString("identifier");
            it.title = flat(d.opt("title"));
            it.creator = flat(d.opt("creator"));
            if (!it.id.isEmpty()) out.add(it);
        }
    }

    private void doSearch(String q) {
        if (q.isEmpty()) return;
        if (!RadioDead.online(a)) { Utils.toast(a, "İnternet bağlantısı yok"); return; }
        final int my = ++gen;
        open = null; tracks.clear(); dlAll.setVisibility(View.GONE);
        status.setText("Aranıyor…");
        new Thread(() -> {
            final List<Item> r = new ArrayList<>();
            String err = null;
            try {
                String terms = q.replace("\"", " ").replace(":", " ").replace("(", " ").replace(")", " ");
                String base = "https://archive.org/advancedsearch.php?q=";
                String tail = "&fl%5B%5D=identifier&fl%5B%5D=title&fl%5B%5D=creator&fl%5B%5D=licenseurl&sort%5B%5D=downloads+desc&output=json";
                String q1 = "(" + terms + ") AND mediatype:audio AND licenseurl:(*creativecommons* OR *publicdomain*)";
                String q2 = "(" + terms + ") AND mediatype:audio AND (collection:netlabels OR collection:audio_music OR collection:opensource_audio OR collection:freemusicarchive OR collection:etree)";
                Throwable first = null;
                try { fetchItems(base + URLEncoder.encode(q1, "UTF-8") + "&rows=50" + tail, r, false); } catch (Throwable t1) { first = t1; }
                if (r.isEmpty()) {
                    // yedek arama: lisans filtresi sunucuda çalışmazsa lisansı burada süz
                    try { fetchItems(base + URLEncoder.encode(q2, "UTF-8") + "&rows=100" + tail, r, true); }
                    catch (Throwable t2) { throw first != null ? first : t2; }
                }
            } catch (Throwable t) { err = "Arama başarısız: " + t.getMessage(); }
            final String fe = err;
            ui.post(() -> {
                if (my != gen) return;
                items.clear(); items.addAll(r);
                status.setText(fe != null ? fe : r.isEmpty() ? "Sonuç yok" : r.size() + " sonuç. Bir albüme dokun.");
                adapter.notifyDataSetChanged();
                list.setSelection(0);
            });
        }, "free-search").start();
    }

    private static String flat(Object o) {
        if (o == null) return "";
        if (o instanceof JSONArray) { JSONArray ar = (JSONArray) o; return ar.length() > 0 ? ar.optString(0) : ""; }
        return String.valueOf(o);
    }

    // ------------------------------------------------------------------ albüm

    private static int rank(String fmt) {
        String f = fmt.toLowerCase(java.util.Locale.ROOT);
        if (f.equals("flac")) return 100;
        if (f.contains("320kbps mp3")) return 90;
        if (f.equals("vbr mp3")) return 85;
        if (f.contains("256kbps mp3")) return 80;
        if (f.equals("mp3")) return 70;
        if (f.contains("192kbps mp3")) return 60;
        if (f.contains("128kbps mp3")) return 50;
        if (f.contains("64kbps mp3")) return 40;
        return 0;
    }

    private void openItem(final Item it) {
        if (!RadioDead.online(a)) { Utils.toast(a, "İnternet bağlantısı yok"); return; }
        final int my = ++gen;
        status.setText("Parçalar getiriliyor…");
        new Thread(() -> {
            final List<Track> r = new ArrayList<>();
            String err = null;
            try {
                JSONObject o = new JSONObject(new String(Online.getBytes("https://archive.org/metadata/" + it.id, 4 * 1024 * 1024), "UTF-8"));
                JSONArray fs = o.getJSONArray("files");
                Map<String, Track> best = new HashMap<>();
                List<String> order = new ArrayList<>();
                for (int i = 0; i < fs.length(); i++) {
                    JSONObject f = fs.getJSONObject(i);
                    String name = f.optString("name"), fmt = f.optString("format");
                    int rk = rank(fmt);
                    if (rk == 0 || name.isEmpty() || "derivative".equals(f.optString("source")) && rk < 50) continue;
                    int dot = name.lastIndexOf('.');
                    String key = dot > 0 ? name.substring(0, dot) : name;
                    Track t = new Track();
                    t.name = name; t.fmt = fmt; t.rank = rk; t.size = f.optLong("size", 0);
                    t.ext = dot > 0 ? name.substring(dot + 1).toLowerCase(java.util.Locale.ROOT) : "mp3";
                    String ti = f.optString("title", "");
                    t.title = ti.isEmpty() ? key.substring(key.lastIndexOf('/') + 1) : ti;
                    Track old = best.get(key);
                    if (old == null) { best.put(key, t); order.add(key); }
                    else if (t.rank > old.rank) { if (t.title.equals(key)) t.title = old.title; best.put(key, t); }
                }
                for (String k : order) r.add(best.get(k));
            } catch (Throwable t) { err = "Parçalar alınamadı: " + t.getMessage(); }
            final String fe = err;
            ui.post(() -> {
                if (my != gen) return;
                if (fe != null) { status.setText(fe); return; }
                if (r.isEmpty()) { status.setText("Bu kayıtta indirilebilir ses dosyası yok"); return; }
                open = it;
                tracks.clear(); tracks.addAll(r);
                head.setText(it.title.isEmpty() ? it.id : it.title);
                boolean flac = false;
                for (Track t : r) if (t.rank == 100) flac = true;
                status.setText(r.size() + " parça" + (flac ? " · FLAC var" : " · FLAC yok, en iyi MP3 inecek") + ". Dokununca tek parça iner.");
                dlAll.setVisibility(View.VISIBLE);
                dlAll.setText("Hepsini indir (" + r.size() + ")");
                adapter.notifyDataSetChanged();
                list.setSelection(0);
            });
        }, "free-meta").start();
    }

    // ------------------------------------------------------------------ indirme

    private void downloadAll() { downloadTracks(new ArrayList<>(tracks)); }

    private void downloadTracks(final List<Track> todo) {
        if (open == null || todo.isEmpty()) return;
        if (downloading) { Utils.toast(a, "Bir indirme sürüyor"); return; }
        downloading = true; cancel = false;
        final Item it = open;
        String who = (it.creator.isEmpty() ? "" : it.creator + " - ") + (it.title.isEmpty() ? it.id : it.title);
        final File dir = new File(new File(android.os.Environment.getExternalStoragePublicDirectory(android.os.Environment.DIRECTORY_MUSIC), "Özgür Müzik"), Utils.safeName(who));
        dir.mkdirs();
        new Thread(() -> {
            int ok = 0, n = todo.size();
            final List<String> paths = new ArrayList<>();
            String lastErr = null;
            for (int i = 0; i < n && !cancel; i++) {
                final Track t = todo.get(i);
                final int idx = i + 1;
                ui.post(() -> status.setText("İndiriliyor " + idx + "/" + n + " · " + t.title + " (" + label(t) + ")"));
                File out = new File(dir, Utils.safeName(t.title) + "." + t.ext);
                File part = new File(dir, out.getName() + ".part");
                try {
                    String enc = new URL("https://archive.org/download/" + it.id + "/" + encPath(t.name)).toString();
                    String cur = enc;
                    HttpURLConnection c = null;
                    for (int hop = 0; hop < 6; hop++) {
                        c = (HttpURLConnection) new URL(cur).openConnection();
                        c.setConnectTimeout(15000); c.setReadTimeout(30000);
                        c.setInstanceFollowRedirects(false);
                        c.setRequestProperty("User-Agent", Online.UA);
                        int code = c.getResponseCode();
                        if (code >= 300 && code < 400) { String loc = c.getHeaderField("Location"); c.disconnect(); if (loc == null) throw new Exception("yönlendirme"); cur = new URL(new URL(cur), loc).toString(); continue; }
                        if (code != 200) throw new Exception("HTTP " + code);
                        break;
                    }
                    try (InputStream in = c.getInputStream(); FileOutputStream fo = new FileOutputStream(part)) {
                        byte[] buf = new byte[65536]; int r;
                        while ((r = in.read(buf)) > 0) { if (cancel) throw new Exception("iptal"); fo.write(buf, 0, r); }
                    } finally { c.disconnect(); }
                    if (out.exists()) out.delete();
                    if (!part.renameTo(out)) throw new Exception("kaydedilemedi");
                    paths.add(out.getAbsolutePath());
                    ok++;
                } catch (Throwable e) { lastErr = e.getMessage(); part.delete(); }
            }
            downloading = false;
            if (!paths.isEmpty()) FileOps.scan(a, paths);
            final int fok = ok; final String fe = lastErr;
            ui.post(() -> {
                status.setText(fok + "/" + n + " parça indi" + (fok < n && fe != null ? " (hata: " + fe + ")" : "") + " · Müzik/Özgür Müzik");
                if (fok > 0) {
                    Utils.toast(a, fok + " parça indirildi");
                    Sheet.confirm(a, "İndirme tamam", fok + " parça “Müzik/Özgür Müzik” klasörüne indi. Klasörü açayım mı?", "Aç", false, () -> host.openFolder(dir));
                }
            });
        }, "free-dl").start();
    }

    private static String encPath(String p) throws Exception {
        StringBuilder sb = new StringBuilder();
        for (String seg : p.split("/")) {
            if (sb.length() > 0) sb.append('/');
            sb.append(URLEncoder.encode(seg, "UTF-8").replace("+", "%20"));
        }
        return sb.toString();
    }

    private static String label(Track t) {
        String f = t.fmt;
        if (t.rank == 100) return "FLAC";
        return f.replace("Kbps MP3", " kbps MP3");
    }

    // ------------------------------------------------------------------ liste

    private final class Adapter extends BaseAdapter {
        @Override public int getCount() { return open == null ? items.size() : tracks.size(); }
        @Override public Object getItem(int i) { return null; }
        @Override public long getItemId(int i) { return i; }
        @Override public View getView(int pos, View cv, ViewGroup parent) {
            LinearLayout row = new LinearLayout(a);
            row.setOrientation(LinearLayout.VERTICAL);
            row.setPadding(Theme.dp(14), Theme.dp(10), Theme.dp(14), Theme.dp(10));
            row.setBackground(Theme.ripple(Theme.rounded(Color.TRANSPARENT, 0), 0));
            String t1, t2;
            if (open == null) {
                Item it = items.get(pos);
                t1 = it.title.isEmpty() ? it.id : it.title;
                t2 = it.creator;
            } else {
                Track t = tracks.get(pos);
                t1 = (pos + 1) + ". " + t.title;
                t2 = label(t) + (t.size > 0 ? " · " + Utils.size(t.size) : "");
            }
            TextView a1 = Theme.text(a, t1, 15, Theme.TEXT, true);
            a1.setSingleLine(true);
            a1.setEllipsize(android.text.TextUtils.TruncateAt.END);
            row.addView(a1, new LinearLayout.LayoutParams(-1, -2));
            if (t2 != null && !t2.isEmpty()) {
                TextView b = Theme.text(a, t2, 12, open != null && tracks.get(pos).rank == 100 ? Theme.ACCENT : Theme.TEXT3, false);
                b.setSingleLine(true);
                row.addView(b, new LinearLayout.LayoutParams(-1, -2));
            }
            return row;
        }
    }
}
