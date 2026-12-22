package com.muzikyoneticisi;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import java.io.BufferedReader;
import java.io.File;
import java.io.InputStreamReader;
import java.lang.ref.WeakReference;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * 100+ dil desteği: arayüz metinleri Türkçe yazılmıştır. Seçilen dile çevrimiçi çevrilir, cihazda saklanır (bir kez çevrilen metin
 * sonraki açılışta internetsiz görünür). Yalnızca uygulamanın kendi arayüz metinleri (assets/ui_strings.txt) çevrilir;
 * dosya adları, sanatçı ve şarkı adları asla çevrilmez.
 */
public final class I18n {
    private I18n() {}

    /** {Google çeviri kodu, ana dildeki ad} */
    public static final String[][] LANGS = {
            {"tr", "Türkçe"}, {"en", "English"}, {"es", "Español"}, {"fr", "Français"}, {"de", "Deutsch"}, {"it", "Italiano"},
            {"pt", "Português"}, {"ru", "Русский"}, {"ar", "العربية"}, {"hi", "हिन्दी"}, {"bn", "বাংলা"}, {"ur", "اردو"},
            {"zh-CN", "中文 (简体)"}, {"zh-TW", "中文 (繁體)"}, {"ja", "日本語"}, {"ko", "한국어"}, {"id", "Bahasa Indonesia"},
            {"ms", "Bahasa Melayu"}, {"vi", "Tiếng Việt"}, {"th", "ไทย"}, {"fa", "فارسی"}, {"he", "עברית"}, {"nl", "Nederlands"},
            {"pl", "Polski"}, {"uk", "Українська"}, {"ro", "Română"}, {"el", "Ελληνικά"}, {"cs", "Čeština"}, {"sv", "Svenska"},
            {"hu", "Magyar"}, {"fi", "Suomi"}, {"da", "Dansk"}, {"no", "Norsk"}, {"sk", "Slovenčina"}, {"bg", "Български"},
            {"sr", "Српски"}, {"hr", "Hrvatski"}, {"bs", "Bosanski"}, {"sl", "Slovenščina"}, {"lt", "Lietuvių"}, {"lv", "Latviešu"},
            {"et", "Eesti"}, {"sq", "Shqip"}, {"mk", "Македонски"}, {"be", "Беларуская"}, {"ka", "ქართული"}, {"hy", "Հայերեն"},
            {"az", "Azərbaycanca"}, {"kk", "Қазақша"}, {"uz", "Oʻzbekcha"}, {"ky", "Кыргызча"}, {"tg", "Тоҷикӣ"}, {"tk", "Türkmençe"},
            {"mn", "Монгол"}, {"ta", "தமிழ்"}, {"te", "తెలుగు"}, {"kn", "ಕನ್ನಡ"}, {"ml", "മലയാളം"}, {"mr", "मराठी"},
            {"gu", "ગુજરાતી"}, {"pa", "ਪੰਜਾਬੀ"}, {"ne", "नेपाली"}, {"si", "සිංහල"}, {"my", "မြန်မာ"}, {"km", "ខ្មែរ"},
            {"lo", "ລາວ"}, {"tl", "Filipino"}, {"jv", "Basa Jawa"}, {"su", "Basa Sunda"}, {"ceb", "Cebuano"}, {"sw", "Kiswahili"},
            {"am", "አማርኛ"}, {"ha", "Hausa"}, {"yo", "Yorùbá"}, {"ig", "Igbo"}, {"zu", "isiZulu"}, {"xh", "isiXhosa"},
            {"af", "Afrikaans"}, {"st", "Sesotho"}, {"sn", "chiShona"}, {"so", "Soomaali"}, {"rw", "Kinyarwanda"}, {"ny", "Chichewa"},
            {"mg", "Malagasy"}, {"ps", "پښتو"}, {"sd", "سنڌي"}, {"ku", "Kurdî"}, {"ug", "ئۇيغۇرچە"}, {"yi", "ייִדיש"},
            {"tt", "Татарча"}, {"ca", "Català"}, {"eu", "Euskara"}, {"gl", "Galego"}, {"cy", "Cymraeg"}, {"ga", "Gaeilge"},
            {"gd", "Gàidhlig"}, {"is", "Íslenska"}, {"mt", "Malti"}, {"lb", "Lëtzebuergesch"}, {"fy", "Frysk"}, {"eo", "Esperanto"},
            {"la", "Latina"}, {"co", "Corsu"}, {"ht", "Kreyòl ayisyen"}, {"haw", "ʻŌlelo Hawaiʻi"}, {"mi", "Māori"}, {"sm", "Gagana Samoa"},
            {"hmn", "Hmoob"}, {"or", "ଓଡ଼ିଆ"}
    };

    private static final String[] RTL = {"ar", "he", "fa", "ur", "ps", "sd", "ug", "yi"};
    private static final Set<String> CATALOG = new HashSet<>();
    private static final Map<String, String> CACHE = new ConcurrentHashMap<>();
    private static final Set<String> PENDING = ConcurrentHashMap.newKeySet();
    private static final List<WeakReference<TView>> VIEWS = new ArrayList<>();
    private static final ExecutorService EX = Executors.newFixedThreadPool(4);
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final Pattern NUM = Pattern.compile("^([\\d.,/%+\\-]+)\\s+(.+)$");
    private static String lang = "tr";
    private static File cacheFile;
    private static boolean refreshQueued, saveQueued;

    public static String lang() { return lang; }
    public static boolean active() { return !"tr".equals(lang); }

    public static boolean isRtl() {
        for (String r : RTL) if (r.equals(lang)) return true;
        return false;
    }

    public static String nameOf(String code) {
        for (String[] l : LANGS) if (l[0].equals(code)) return l[1];
        return code;
    }

    /** Kayıtlı seçim; yoksa cihaz dili (desteklenmiyorsa İngilizce). */
    public static void init(Context c) {
        Context app = c.getApplicationContext();
        String pref = Prefs.get("lang", "auto");
        lang = pref.equals("auto") ? detect() : pref;
        if (CATALOG.isEmpty()) {
            try (BufferedReader br = new BufferedReader(new InputStreamReader(app.getAssets().open("ui_strings.txt"), "UTF-8"))) {
                String ln;
                while ((ln = br.readLine()) != null) if (!ln.isEmpty()) { String u = ln.replace("\\n", "\n"); CATALOG.add(u); CATALOG.add(u.trim()); }
            } catch (Exception ignored) { }
        }
        ctx = app;
        CACHE.clear();
        cacheFile = new File(app.getFilesDir(), "i18n_" + lang + ".json");
        if (active()) {
            loadJson(() -> app.getAssets().open("i18n/" + lang + ".json"));
            if (cacheFile.exists()) loadJson(() -> new java.io.FileInputStream(cacheFile));
        }
    }

    private interface Src { java.io.InputStream open() throws Exception; }

    private static void loadJson(Src src) {
        try (BufferedReader br = new BufferedReader(new InputStreamReader(src.open(), "UTF-8"))) {
            StringBuilder sb = new StringBuilder();
            String ln;
            while ((ln = br.readLine()) != null) sb.append(ln);
            JSONObject o = new JSONObject(sb.toString());
            java.util.Iterator<String> it = o.keys();
            while (it.hasNext()) { String k = it.next(); CACHE.put(k, o.getString(k)); }
        } catch (Exception ignored) { }
    }

    private static Context ctx;

    /** Dil paketi cihazda tamam mı? (uygulamayla gelen paket ya da daha önce indirilmiş) */
    public static boolean hasPack(String code) {
        if ("tr".equals(code)) return true;
        if ("1".equals(Prefs.get("pack_" + code, "0"))) return true;
        try { ctx.getAssets().open("i18n/" + code + ".json").close(); return true; } catch (Exception e) { return false; }
    }

    public interface Progress { void on(int done, int total); }

    /** Bütün arayüz metinlerini bir kerede indirip cihaza kaydeder; bundan sonra internetsiz çalışır. Ana iş parçacığından çağrılır. */
    public static void downloadPack(final String code, final Progress p, final Runnable done) {
        final File f = new File(ctx.getFilesDir(), "i18n_" + code + ".json");
        new Thread(() -> {
            final Map<String, String> have = new ConcurrentHashMap<>();
            try { loadInto(have, ctx.getAssets().open("i18n/" + code + ".json")); } catch (Exception ignored) { }
            try { loadInto(have, new java.io.FileInputStream(f)); } catch (Exception ignored) { }
            final List<String> todo = new ArrayList<>();
            for (String k : CATALOG) if (k.length() >= 2 && hasLetter(k) && !have.containsKey(k)) todo.add(k);
            final int total = todo.size();
            final java.util.concurrent.atomic.AtomicInteger cnt = new java.util.concurrent.atomic.AtomicInteger(), fail = new java.util.concurrent.atomic.AtomicInteger();
            ExecutorService pool = Executors.newFixedThreadPool(6);
            for (final String k : todo) pool.execute(() -> {
                try {
                    if (fail.get() < 12) {
                        String r = null;
                        for (int i = 0; i < 2 && r == null; i++) { try { r = fetch(k, code); } catch (Exception ignored) { } }
                        if (r != null && !r.isEmpty()) have.put(k, r); else fail.incrementAndGet();
                    }
                } finally {
                    final int d = cnt.incrementAndGet();
                    if (d % 8 == 0 || d == total) MAIN.post(() -> p.on(d, total));
                }
            });
            pool.shutdown();
            try { pool.awaitTermination(10, java.util.concurrent.TimeUnit.MINUTES); } catch (Exception ignored) { }
            try (java.io.FileOutputStream fo = new java.io.FileOutputStream(f)) { fo.write(new JSONObject(have).toString().getBytes("UTF-8")); } catch (Exception ignored) { }
            boolean complete = true;
            for (String k : todo) if (!have.containsKey(k)) { complete = false; break; }
            if (complete) Prefs.put("pack_" + code, "1");
            if (code.equals(lang)) { CACHE.putAll(have); scheduleRefresh(); }
            MAIN.post(done);
        }).start();
    }

    private static void loadInto(Map<String, String> m, java.io.InputStream in) throws Exception {
        try (BufferedReader br = new BufferedReader(new InputStreamReader(in, "UTF-8"))) {
            StringBuilder sb = new StringBuilder();
            String ln;
            while ((ln = br.readLine()) != null) sb.append(ln);
            JSONObject o = new JSONObject(sb.toString());
            java.util.Iterator<String> it = o.keys();
            while (it.hasNext()) { String k = it.next(); m.put(k, o.getString(k)); }
        }
    }

    public static String detectCode() { return detect(); }

    private static String detect() {
        Locale l = Locale.getDefault();
        String c = l.getLanguage();
        if (c.equals("iw")) c = "he";
        if (c.equals("in")) c = "id";
        if (c.equals("nb") || c.equals("nn")) c = "no";
        if (c.equals("fil")) c = "tl";
        if (c.equals("zh")) c = (l.getCountry().equals("TW") || l.getCountry().equals("HK") || l.getCountry().equals("MO")) ? "zh-TW" : "zh-CN";
        for (String[] x : LANGS) if (x[0].equals(c)) return c;
        return "en";
    }

    private static boolean hasLetter(String s) {
        for (int i = 0; i < s.length(); i++) if (Character.isLetter(s.charAt(i))) return true;
        return false;
    }

    /** Arayüz metnini seçili dile çevirir (önbellekte yoksa Türkçe döner, çeviri gelince görünüm yenilenir). */
    public static String tr(String s) {
        if (!active() || s == null || s.length() < 2 || !hasLetter(s)) return s;
        String num = null, base = s;
        if (!CATALOG.contains(s)) {
            Matcher m = NUM.matcher(s);
            if (m.matches() && CATALOG.contains(m.group(2))) { num = m.group(1); base = m.group(2); }
            else return composite(s);
        }
        String c = CACHE.get(base);
        if (c == null) { enqueue(base); return s; }
        return num == null ? c : num + " " + c;
    }

    private static final String[] SEPS = {": ", ":\n", "  ·  ", " · ", " — ", " (", "\n"};

    /** “Başlık: değer”, “a · b” gibi birleşik metinleri parça parça çevirir; bilinmeyen parça (dosya adı vb.) olduğu gibi kalır. */
    private static String composite(String s) {
        for (String sep : SEPS) {
            int ix = s.indexOf(sep);
            if (ix <= 0) continue;
            String head = s.substring(0, ix);
            if (!CATALOG.contains(head) && !CATALOG.contains(head.trim())) continue;
            String tail = s.substring(ix + sep.length());
            String th = tr(head), tt = tail.isEmpty() ? tail : tr(tail);
            if (th.equals(head) && tt.equals(tail)) return s;
            return th + sep + tt;
        }
        return s;
    }

    public static void register(TView v) {
        synchronized (VIEWS) {
            if (VIEWS.size() > 600) {
                for (int i = VIEWS.size() - 1; i >= 0; i--) if (VIEWS.get(i).get() == null) VIEWS.remove(i);
            }
            VIEWS.add(new WeakReference<>(v));
        }
    }

    private static void enqueue(String s) {
        if (!PENDING.add(s)) return;
        final String target = lang;
        EX.execute(() -> {
            try {
                String r = fetch(s, target);
                if (r != null && !r.isEmpty() && target.equals(lang)) { CACHE.put(s, r); scheduleRefresh(); scheduleSave(); }
            } catch (Exception ignored) {
            } finally { PENDING.remove(s); }
        });
    }

    private static String fetch(String s, String to) throws Exception {
        String url = "https://translate.googleapis.com/translate_a/single?client=gtx&sl=tr&tl=" + to + "&dt=t&q=" + URLEncoder.encode(s, "UTF-8");
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setConnectTimeout(10000);
        c.setReadTimeout(15000);
        c.setRequestProperty("User-Agent", "Mozilla/5.0");
        if (c.getResponseCode() != 200) return null;
        StringBuilder sb = new StringBuilder();
        try (BufferedReader br = new BufferedReader(new InputStreamReader(c.getInputStream(), "UTF-8"))) {
            String ln;
            while ((ln = br.readLine()) != null) sb.append(ln);
        }
        JSONArray seg = new JSONArray(sb.toString()).getJSONArray(0);
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < seg.length(); i++) {
            JSONArray p = seg.optJSONArray(i);
            if (p != null && !p.isNull(0)) out.append(p.getString(0));
        }
        return out.toString();
    }

    private static void scheduleRefresh() {
        synchronized (VIEWS) {
            if (refreshQueued) return;
            refreshQueued = true;
        }
        MAIN.postDelayed(() -> {
            List<TView> list = new ArrayList<>();
            synchronized (VIEWS) {
                refreshQueued = false;
                for (int i = VIEWS.size() - 1; i >= 0; i--) {
                    TView v = VIEWS.get(i).get();
                    if (v == null) VIEWS.remove(i); else list.add(v);
                }
            }
            for (TView v : list) v.refresh();
        }, 250);
    }

    private static void scheduleSave() {
        synchronized (VIEWS) {
            if (saveQueued) return;
            saveQueued = true;
        }
        MAIN.postDelayed(() -> {
            synchronized (VIEWS) { saveQueued = false; }
            final JSONObject o = new JSONObject(CACHE);
            final File f = cacheFile;
            EX.execute(() -> {
                try (java.io.FileOutputStream fo = new java.io.FileOutputStream(f)) { fo.write(o.toString().getBytes("UTF-8")); }
                catch (Exception ignored) { }
            });
        }, 3000);
    }
}
