package com.muzikyoneticisi;

import android.app.Activity;
import android.app.Dialog;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;
import org.json.JSONArray;
import org.json.JSONObject;

/** Şarkı için yorum önerileri üretir. API anahtarı varsa Claude yazar; yoksa etiketten şablonla üretir. */
public final class AiComment {
    private AiComment() {}

    /** Şarkı bilgisiyle hazır bir istem oluşturup Claude sohbetini açar (istem panoya da kopyalanır). */
    public static void openClaude(Activity a, String title, String artist, String album, String genre, String year,
                                  String label, String bpm, String fileName) {
        StringBuilder info = new StringBuilder();
        info.append("Şarkı: ").append(artist.isEmpty() ? "" : artist + " - ").append(title);
        if (!album.isEmpty()) info.append("\nAlbüm/EP: ").append(album);
        if (!genre.isEmpty()) info.append("\nTür: ").append(genre);
        if (!year.isEmpty()) info.append("\nYıl: ").append(year);
        if (!label.isEmpty()) info.append("\nPlak şirketi: ").append(label);
        if (!bpm.isEmpty()) info.append("\nBPM: ").append(bpm);
        if (info.indexOf("Şarkı: ") < 0 || title.isEmpty()) info.append("\nDosya adı: ").append(fileName);
        String prompt = "Aşağıdaki şarkı için Türkçe, şarkının hikâyesini anlatan tek bir yorum yaz. Önce web'de araştır: sanatçıyı, plak şirketini, parçanın çıkış bağlamını. "
                + "Yorum 5-7 cümle, en çok 900 karakter olsun; sanatçının ve etiketin sahnedeki yeri, parçanın nasıl ortaya çıktığı, BPM, "
                + "ritim-bas-synth-vokal yapısı, ses karakteri ve atmosferi akıcı bir anlatıda birleşsin. "
                + "Doğrulayamadığın bilgiyi uydurma, bilmediğini atla. Müzikal anahtarı (Do Majör gibi) yazma. "
                + "\"bekleniyor\" gibi tahmin kalıpları kullanma, net yaz. Kaynak ya da site adı verme. Başlık, madde işareti ya da markdown kullanma. "
                + "Yalnızca yorum metnini ver, başka açıklama ekleme.\n\n" + info;
        try {
            android.content.ClipboardManager cm = (android.content.ClipboardManager) a.getSystemService(android.content.Context.CLIPBOARD_SERVICE);
            cm.setPrimaryClip(android.content.ClipData.newPlainText("istem", prompt));
        } catch (Exception ignored) { }
        try {
            String url = "https://claude.ai/new?q=" + java.net.URLEncoder.encode(prompt, "UTF-8");
            a.startActivity(new android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(url)));
            Utils.toast(a, "Claude açılıyor · istem panoya da kopyalandı");
        } catch (Exception e) {
            Utils.toast(a, "Claude açılamadı · istem panoya kopyalandı, elle yapıştır");
        }
    }

    public static String key() { return Prefs.get("ai_key", ""); }

    public static void askKey(Activity a) {
        Sheet.input(a, "Claude API anahtarı", "sk-ant-...", key(), "Kaydet", k -> {
            Prefs.put("ai_key", k.trim());
            Utils.toast(a, k.trim().isEmpty() ? "Anahtar silindi" : "Anahtar kaydedildi");
        });
    }

    public static void run(Activity a, String title, String artist, String album, String genre, String year,
                           String label, String bpm, String fileName, Consumer<String> onPick) {
        if (key().isEmpty()) {
            Sheet.input(a, "Claude API anahtarı gerekli", "sk-ant-...", "", "Kaydet ve devam et", k -> {
                Prefs.put("ai_key", k.trim());
                if (!k.trim().isEmpty()) run(a, title, artist, album, genre, year, label, bpm, fileName, onPick);
            });
            return;
        }
        Utils.toast(a, "Claude şarkıyı araştırıyor, yarım dakika sürebilir…");
        new Thread(() -> {
            List<String> out = null;
            String err = null;
            try { out = fromApi(title, artist, album, genre, year, label, bpm, fileName, true); }
            catch (Exception e) {
                try { out = fromApi(title, artist, album, genre, year, label, bpm, fileName, false); }
                catch (Exception e2) { err = e2.getMessage(); }
            }
            final List<String> fo = out;
            final String ferr = err;
            a.runOnUiThread(() -> {
                if (fo == null || fo.isEmpty()) { Utils.toast(a, "Yorum alınamadı" + (ferr == null ? "" : " (" + ferr + ")")); return; }
                showChooser(a, fo, true, onPick);
            });
        }).start();
    }

    private static List<String> fromApi(String title, String artist, String album, String genre, String year,
                                        String label, String bpm, String fileName, boolean search) throws Exception {
        String info = "Şarkı: " + artist + " - " + title + (album.isEmpty() ? "" : "\nAlbüm/EP: " + album)
                + (genre.isEmpty() ? "" : "\nTür: " + genre) + (year.isEmpty() ? "" : "\nYıl: " + year)
                + (label.isEmpty() ? "" : "\nPlak şirketi: " + label) + (bpm.isEmpty() ? "" : "\nBPM: " + bpm)
                + "\nDosya adı: " + fileName;
        String prompt = "Aşağıdaki şarkı için Türkçe, uzun ve sürükleyici bir yorum yaz: şarkının HİKAYESİNİ anlat. "
                + (search ? "Önce web aramasıyla parçayı, sanatçıyı, plak şirketini ve çıkış bağlamını araştır. " : "")
                + "Her seçenek 5-7 cümle, yaklaşık 700-950 karakter olsun ve şunları akıcı bir anlatıyla birleştirsin: "
                + "sanatçının ve plak şirketinin sahnedeki yeri, parçanın nasıl ve hangi bağlamda ortaya çıktığı, hangi albüm/derlemede yer aldığı, "
                + "BPM ve süre, ritim-bas-synth-vokal gibi müzikal yapı, parçanın nasıl inşa edildiği ve ses karakteri, dans pistindeki etkisi ve atmosferi. "
                + "Birbirinden farklı 3 seçenek ver: 1) sanatçı ve etiket geçmişini öne çıkaran hikâye, 2) parçanın doğuşu ve müzikal yapısı, "
                + "3) dinleyicide bıraktığı his ve atmosfer. "
                + "Doğrulayamadığın hiçbir bilgiyi (tarih, ödül, liste sırası, hikâye) uydurma; bilmediğin kısmı atla ve bildiğin kadarını zengin anlat. "
                + "Müzikal anahtarı (Do Majör gibi) yazma. Cümleleri \"bekleniyor\" gibi tahmin kalıplarıyla bitirme; net ve kendinden emin yaz. "
                + "Kaynak, site, Wikipedia ya da dinleyici yorumuna atıf yapma; kendi sesinle doğrudan anlat. Madde işareti ve markdown kullanma. "
                + "Çıktıyı yalnızca şu biçimde ver: <json>[\"...\",\"...\",\"...\"]</json>\n\n" + info;
        JSONObject body = new JSONObject();
        body.put("model", "claude-sonnet-5-5");
        body.put("max_tokens", 4000);
        if (search) body.put("tools", new JSONArray().put(new JSONObject()
                .put("type", "web_search_20250305").put("name", "web_search").put("max_uses", 4)));
        body.put("messages", new JSONArray().put(new JSONObject().put("role", "user").put("content", prompt)));
        HttpURLConnection c = (HttpURLConnection) new URL("https://api.anthropic.com/v1/messages").openConnection();
        c.setConnectTimeout(15000);
        c.setReadTimeout(120000);
        c.setRequestMethod("POST");
        c.setDoOutput(true);
        c.setRequestProperty("x-api-key", key());
        c.setRequestProperty("anthropic-version", "2023-06-01");
        c.setRequestProperty("content-type", "application/json");
        try (OutputStream os = c.getOutputStream()) { os.write(body.toString().getBytes("UTF-8")); }
        int code = c.getResponseCode();
        java.io.InputStream is = code < 400 ? c.getInputStream() : c.getErrorStream();
        java.io.ByteArrayOutputStream bo = new java.io.ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        int n;
        while ((n = is.read(buf)) > 0) bo.write(buf, 0, n);
        String resp = bo.toString("UTF-8");
        if (code >= 400) throw new Exception("HTTP " + code);
        JSONArray content = new JSONObject(resp).getJSONArray("content");
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < content.length(); i++) {
            JSONObject blk = content.getJSONObject(i);
            if ("text".equals(blk.optString("type"))) sb.append(blk.optString("text"));
        }
        String text = sb.toString();
        int ja = text.lastIndexOf("<json>");
        if (ja >= 0) text = text.substring(ja + 6);
        int a = text.indexOf('['), b = text.lastIndexOf(']');
        JSONArray arr = new JSONArray(text.substring(a, b + 1));
        List<String> list = new ArrayList<>();
        for (int i = 0; i < arr.length(); i++) { String s = arr.getString(i).trim(); if (!s.isEmpty()) list.add(s); }
        return list;
    }

    private static void showChooser(Activity a, List<String> opts, boolean ai, Consumer<String> onPick) {
        Dialog d = new Dialog(a);
        d.requestWindowFeature(android.view.Window.FEATURE_NO_TITLE);
        LinearLayout root = new LinearLayout(a);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(Theme.dp(16), Theme.dp(16), Theme.dp(16), Theme.dp(12));
        root.setBackground(Theme.rounded(Theme.SURFACE, 22));
        root.addView(Theme.text(a, ai ? "Claude’un önerileri" : "Yorum önerileri", 17, Theme.TEXT, true));
        TextView hint = Theme.text(a, "Birine dokun, yoruma yazılsın; sonra düzenleyebilirsin.", 12, Theme.TEXT3, false);
        hint.setPadding(0, Theme.dp(4), 0, Theme.dp(8));
        root.addView(hint);
        LinearLayout list = new LinearLayout(a);
        list.setOrientation(LinearLayout.VERTICAL);
        for (String s : opts) {
            TextView t = Theme.text(a, s, 14, Theme.TEXT, false);
            t.setPadding(Theme.dp(14), Theme.dp(12), Theme.dp(14), Theme.dp(12));
            t.setBackground(Theme.rounded(Theme.SURFACE2, 14));
            t.setOnClickListener(v -> { d.dismiss(); onPick.accept(s); });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
            lp.bottomMargin = Theme.dp(8);
            list.addView(t, lp);
        }
        ScrollView sv = new ScrollView(a);
        sv.addView(list);
        root.addView(sv, new LinearLayout.LayoutParams(-1, -2));
        TextView key = Theme.text(a, ai ? "API anahtarını değiştir" : "Gerçek yapay zekâ için API anahtarı gir", 12, Theme.ACCENT, true);
        key.setGravity(Gravity.CENTER);
        key.setPadding(0, Theme.dp(8), 0, Theme.dp(4));
        key.setOnClickListener(v -> { d.dismiss(); askKey(a); });
        root.addView(key);
        d.setContentView(root);
        if (d.getWindow() != null) {
            d.getWindow().setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            d.getWindow().setLayout((int) (a.getResources().getDisplayMetrics().widthPixels * 0.92f), ViewGroup.LayoutParams.WRAP_CONTENT);
        }
        d.show();
    }
}
