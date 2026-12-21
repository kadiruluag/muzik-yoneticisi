package com.muzikyoneticisi;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.util.ArrayList;
import java.util.List;

/** İnternetten müzik bilgisi: iTunes, Deezer, MusicBrainz (anahtar gerektirmez). */
public final class Online {
    private Online() {}

    public static final String UA = "MuzikYoneticisi/1.47 ( https://github.com/kadiruluag/muzik-yoneticisi )";

    public static final class Result {
        public String source = "";
        public String id = "";
        public String title = "", artist = "", album = "", albumArtist = "", date = "", genre = "",
                track = "", disc = "", publisher = "", isrc = "", bpm = "";
        public String coverUrl = "", thumbUrl = "";
        public long durationMs;
        public boolean enriched;
    }

    // ------------------------------------------------------------ HTTP

    public static byte[] getBytes(String url, int maxBytes) throws IOException {
        IOException last = null;
        for (int attempt = 0; attempt < 3; attempt++) {
            try {
                return getOnce(url, maxBytes);
            } catch (IOException e) {
                last = e;
                String m = String.valueOf(e.getMessage());
                if (m.contains("HTTP 404") || m.contains("HTTP 400") || m.contains("çok büyük")) break;
                try { Thread.sleep(attempt == 0 ? 1200 : 2500); } catch (InterruptedException ie) { break; }
            }
        }
        throw last;
    }

    /** Yönlendirmeleri (http/https ve farklı sunucular arası) elle izler. */
    private static byte[] getOnce(String url, int maxBytes) throws IOException {
        String cur = url;
        for (int hop = 0; hop < 8; hop++) {
            HttpURLConnection c = (HttpURLConnection) new URL(cur).openConnection();
            c.setConnectTimeout(15000);
            c.setReadTimeout(25000);
            c.setInstanceFollowRedirects(false);
            c.setRequestProperty("User-Agent", UA);
            c.setRequestProperty("Accept", "*/*");
            int code = c.getResponseCode();
            if (code >= 300 && code < 400) {
                String loc = c.getHeaderField("Location");
                c.disconnect();
                if (loc == null) throw new IOException("HTTP " + code);
                cur = new URL(new URL(cur), loc).toString();
                continue;
            }
            if (code != 200) {
                c.disconnect();
                throw new IOException("HTTP " + code);
            }
            try (InputStream in = c.getInputStream()) {
                ByteArrayOutputStream o = new ByteArrayOutputStream();
                byte[] buf = new byte[16384];
                int n;
                while ((n = in.read(buf)) > 0) {
                    o.write(buf, 0, n);
                    if (o.size() > maxBytes) throw new IOException("Dosya çok büyük");
                }
                return o.toByteArray();
            } finally {
                c.disconnect();
            }
        }
        throw new IOException("Çok fazla yönlendirme");
    }

    private static JSONObject getJson(String url) throws Exception {
        byte[] b = getBytes(url, 4 * 1024 * 1024);
        return new JSONObject(new String(b, "UTF-8"));
    }

    private static String enc(String s) {
        try { return URLEncoder.encode(s, "UTF-8"); } catch (Exception e) { return s; }
    }

    private static String opt(JSONObject o, String k) {
        if (o == null || !o.has(k) || o.isNull(k)) return "";
        return o.optString(k, "");
    }

    // ------------------------------------------------------------ iTunes

    public static List<Result> itunes(String q, String country) throws Exception {
        JSONObject j = getJson("https://itunes.apple.com/search?media=music&entity=song&limit=30&country="
                + country + "&term=" + enc(q));
        JSONArray a = j.optJSONArray("results");
        List<Result> out = new ArrayList<>();
        if (a == null) return out;
        for (int i = 0; i < a.length(); i++) {
            JSONObject o = a.getJSONObject(i);
            Result r = new Result();
            r.source = "iTunes";
            r.id = opt(o, "trackId");
            r.title = opt(o, "trackName");
            r.artist = opt(o, "artistName");
            r.album = opt(o, "collectionName");
            r.albumArtist = opt(o, "collectionArtistName");
            String rd = opt(o, "releaseDate");
            r.date = rd.length() >= 10 ? rd.substring(0, 10) : rd;
            r.genre = opt(o, "primaryGenreName");
            int tn = o.optInt("trackNumber", 0), tc = o.optInt("trackCount", 0);
            r.track = tn > 0 ? (tc > 0 ? tn + "/" + tc : String.valueOf(tn)) : "";
            int dn = o.optInt("discNumber", 0), dc = o.optInt("discCount", 0);
            r.disc = dn > 0 ? (dc > 0 ? dn + "/" + dc : String.valueOf(dn)) : "";
            String art = opt(o, "artworkUrl100");
            r.thumbUrl = art;
            r.coverUrl = art.replace("100x100bb", "1200x1200bb");
            r.durationMs = o.optLong("trackTimeMillis", 0);
            r.enriched = true;
            if (!r.title.isEmpty()) out.add(r);
        }
        return out;
    }

    // ------------------------------------------------------------ Deezer

    public static List<Result> deezer(String q) throws Exception {
        JSONObject j = getJson("https://api.deezer.com/search?limit=30&q=" + enc(q));
        JSONArray a = j.optJSONArray("data");
        List<Result> out = new ArrayList<>();
        if (a == null) return out;
        for (int i = 0; i < a.length(); i++) {
            JSONObject o = a.getJSONObject(i);
            Result r = new Result();
            r.source = "Deezer";
            r.id = opt(o, "id");
            r.title = opt(o, "title");
            JSONObject ar = o.optJSONObject("artist");
            JSONObject al = o.optJSONObject("album");
            r.artist = opt(ar, "name");
            r.album = opt(al, "title");
            r.coverUrl = opt(al, "cover_xl");
            if (r.coverUrl.isEmpty()) r.coverUrl = opt(al, "cover_big");
            r.thumbUrl = opt(al, "cover_medium");
            r.durationMs = o.optLong("duration", 0) * 1000;
            r.isrc = "";
            r.enriched = false;
            if (!r.title.isEmpty()) out.add(r);
        }
        return out;
    }

    private static void enrichDeezer(Result r) throws Exception {
        JSONObject t = getJson("https://api.deezer.com/track/" + r.id);
        r.date = opt(t, "release_date");
        int pos = t.optInt("track_position", 0), disk = t.optInt("disk_number", 0);
        if (pos > 0) r.track = String.valueOf(pos);
        if (disk > 0) r.disc = String.valueOf(disk);
        r.isrc = opt(t, "isrc");
        double bpm = t.optDouble("bpm", 0);
        if (bpm > 0) r.bpm = String.valueOf(Math.round(bpm));
        JSONObject al = t.optJSONObject("album");
        String aid = opt(al, "id");
        if (!aid.isEmpty()) {
            try {
                JSONObject a = getJson("https://api.deezer.com/album/" + aid);
                r.publisher = opt(a, "label");
                JSONObject g = a.optJSONObject("genres");
                if (g != null) {
                    JSONArray ga = g.optJSONArray("data");
                    if (ga != null && ga.length() > 0) r.genre = opt(ga.getJSONObject(0), "name");
                }
                String d = opt(a, "release_date");
                if (!d.isEmpty()) r.date = d;
                int n = a.optInt("nb_tracks", 0);
                if (n > 0 && !r.track.isEmpty() && !r.track.contains("/")) r.track = r.track + "/" + n;
                JSONObject aa = a.optJSONObject("artist");
                r.albumArtist = opt(aa, "name");
            } catch (Exception ignored) {
            }
        }
    }

    // ------------------------------------------------------------ MusicBrainz

    public static List<Result> musicbrainz(String q) throws Exception {
        JSONObject j = getJson("https://musicbrainz.org/ws/2/recording?fmt=json&limit=25&query=" + enc(q));
        JSONArray a = j.optJSONArray("recordings");
        List<Result> out = new ArrayList<>();
        if (a == null) return out;
        for (int i = 0; i < a.length(); i++) {
            JSONObject o = a.getJSONObject(i);
            String title = opt(o, "title");
            StringBuilder artist = new StringBuilder();
            JSONArray ac = o.optJSONArray("artist-credit");
            if (ac != null) {
                for (int k = 0; k < ac.length(); k++) {
                    JSONObject c = ac.getJSONObject(k);
                    String nm = opt(c, "name");
                    if (nm.isEmpty()) nm = opt(c.optJSONObject("artist"), "name");
                    artist.append(nm).append(opt(c, "joinphrase"));
                }
            }
            String genre = "";
            JSONArray tags = o.optJSONArray("tags");
            if (tags != null && tags.length() > 0) {
                int best = -1;
                for (int k = 0; k < tags.length(); k++) {
                    JSONObject tg = tags.getJSONObject(k);
                    if (tg.optInt("count", 0) > best) { best = tg.optInt("count", 0); genre = opt(tg, "name"); }
                }
            }
            JSONArray rel = o.optJSONArray("releases");
            int added = 0;
            if (rel != null) {
                for (int k = 0; k < rel.length() && added < 3; k++) {
                    JSONObject rj = rel.getJSONObject(k);
                    Result r = new Result();
                    r.source = "MusicBrainz";
                    r.id = opt(rj, "id");
                    r.title = title;
                    r.artist = artist.toString();
                    r.album = opt(rj, "title");
                    r.date = opt(rj, "date");
                    r.genre = genre;
                    r.durationMs = o.optLong("length", 0);
                    JSONArray media = rj.optJSONArray("media");
                    if (media != null && media.length() > 0) {
                        JSONObject m = media.getJSONObject(0);
                        JSONArray tr = m.optJSONArray("track");
                        String num = tr != null && tr.length() > 0 ? opt(tr.getJSONObject(0), "number") : "";
                        int cnt = rj.optInt("track-count", 0);
                        if (num.matches("\\d+")) r.track = cnt > 0 ? num + "/" + cnt : num;
                        int pos = m.optInt("position", 0);
                        if (pos > 0) r.disc = String.valueOf(pos);
                    }
                    r.coverUrl = "https://coverartarchive.org/release/" + r.id + "/front-500";
                    r.thumbUrl = "https://coverartarchive.org/release/" + r.id + "/front-250";
                    out.add(r);
                    added++;
                }
            } else {
                Result r = new Result();
                r.source = "MusicBrainz";
                r.title = title;
                r.artist = artist.toString();
                r.genre = genre;
                r.durationMs = o.optLong("length", 0);
                r.enriched = true;
                out.add(r);
            }
        }
        return out;
    }

    private static void enrichMb(Result r) throws Exception {
        if (r.id.isEmpty()) return;
        JSONObject j = getJson("https://musicbrainz.org/ws/2/release/" + r.id + "?fmt=json&inc=labels+artist-credits");
        JSONArray li = j.optJSONArray("label-info");
        if (li != null && li.length() > 0) {
            JSONObject l = li.getJSONObject(0).optJSONObject("label");
            r.publisher = opt(l, "name");
        }
        JSONArray ac = j.optJSONArray("artist-credit");
        if (ac != null && ac.length() > 0) {
            StringBuilder sb = new StringBuilder();
            for (int k = 0; k < ac.length(); k++) {
                JSONObject c = ac.getJSONObject(k);
                String nm = opt(c, "name");
                if (nm.isEmpty()) nm = opt(c.optJSONObject("artist"), "name");
                sb.append(nm).append(opt(c, "joinphrase"));
            }
            r.albumArtist = sb.toString();
        }
        String d = opt(j, "date");
        if (!d.isEmpty()) r.date = d;
    }

    /** Seçilen sonuç için ek ayrıntıları (tür, yayıncı, ISRC, BPM) getirir. */
    public static void enrich(Result r) {
        if (r.enriched) return;
        try {
            if (r.source.equals("Deezer")) enrichDeezer(r);
            else if (r.source.equals("MusicBrainz")) enrichMb(r);
        } catch (Exception ignored) {
        }
        r.enriched = true;
    }

    /** Kapak resmini indirir; yüksek çözünürlük olmazsa küçüğüne düşer. */
    public static byte[] fetchCover(Result r) {
        java.util.List<String> urls = new java.util.ArrayList<>();
        if (r.source.equals("MusicBrainz") && !r.id.isEmpty()) {
            String base = "https://coverartarchive.org/release/" + r.id;
            urls.add(base + "/front-1200");
            urls.add(base + "/front-500");
            urls.add(base + "/front");
            try {
                JSONObject j = getJson("https://musicbrainz.org/ws/2/release/" + r.id + "?fmt=json&inc=release-groups");
                String rg = opt(j.optJSONObject("release-group"), "id");
                if (!rg.isEmpty()) {
                    urls.add("https://coverartarchive.org/release-group/" + rg + "/front-500");
                    urls.add("https://coverartarchive.org/release-group/" + rg + "/front");
                }
            } catch (Exception ignored) { }
        } else {
            urls.add(r.coverUrl);
        }
        urls.add(r.thumbUrl);
        for (String u : urls) {
            if (u == null || u.isEmpty()) continue;
            try {
                return getBytes(u, 12 * 1024 * 1024);
            } catch (Exception ignored) {
            }
        }
        return null;
    }
}
