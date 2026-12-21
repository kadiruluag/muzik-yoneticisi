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

    public static String key() { return Prefs.get("ai_key", ""); }

    public static void askKey(Activity a) {
        Sheet.input(a, "Claude API anahtarı", "sk-ant-...", key(), "Kaydet", k -> {
            Prefs.put("ai_key", k.trim());
            Utils.toast(a, k.trim().isEmpty() ? "Anahtar silindi" : "Anahtar kaydedildi");
        });
    }

    public static void run(Activity a, String title, String artist, String album, String genre, String year,
                           String label, String bpm, Consumer<String> onPick) {
        Utils.toast(a, "Yorumlar hazırlanıyor…");
        new Thread(() -> {
            List<String> out = null;
            String err = null;
            if (!key().isEmpty()) {
                try { out = fromApi(title, artist, album, genre, year, label, bpm); }
                catch (Exception e) { err = e.getMessage(); }
            }
            final boolean ai = out != null && !out.isEmpty();
            if (!ai) out = templates(title, artist, genre, year, label, bpm);
            final List<String> fo = out;
            final String ferr = err;
            a.runOnUiThread(() -> {
                if (ferr != null) Utils.toast(a, "Yapay zekâ ulaşılamadı, hazır şablonlar gösteriliyor");
                showChooser(a, fo, ai, onPick);
            });
        }).start();
    }

    private static List<String> fromApi(String title, String artist, String album, String genre, String year,
                                        String label, String bpm) throws Exception {
        String info = "Şarkı: " + artist + " - " + title + (album.isEmpty() ? "" : "\nAlbüm/EP: " + album)
                + (genre.isEmpty() ? "" : "\nTür: " + genre) + (year.isEmpty() ? "" : "\nYıl: " + year)
                + (label.isEmpty() ? "" : "\nPlak şirketi: " + label) + (bpm.isEmpty() ? "" : "\nBPM: " + bpm);
        String prompt = "Aşağıdaki şarkı için Türkçe, zengin ve akıcı bir yorum yaz. Her seçenek 3-4 cümle, en çok 550 karakter olsun. "
                + "Yorumda şunlar geçsin: plak şirketinin ve sanatçının sahnedeki yeri/geçmişi (biliyorsan), parçanın BPM'i, "
                + "ritim-bas-synth-vokal gibi müzikal yapısı, katmanlanma ve ses karakteri, dans pistindeki etkisi ve atmosferi. "
                + "Birbirinden farklı 3 seçenek ver: 1) etiket ve sanatçı geçmişini öne çıkaran, 2) müzikal yapıyı ve sesi detaylandıran, "
                + "3) atmosferi ve duyguyu anlatan. Müzikal anahtarı (Do Majör gibi) yazma. Cümleleri \"bekleniyor\" gibi tahmin kalıplarıyla bitirme; "
                + "net ve kendinden emin yaz. Kaynak, site ya da dinleyici yorumuna atıf yapma. Emin olmadığın bilgiyi uydurma, bilmediğin kısmı atla. "
                + "Yalnızca JSON dizi döndür: [\"...\",\"...\",\"...\"]\n\n" + info;
        JSONObject body = new JSONObject();
        body.put("model", "claude-haiku-5-5");
        body.put("max_tokens", 1500);
        body.put("messages", new JSONArray().put(new JSONObject().put("role", "user").put("content", prompt)));
        HttpURLConnection c = (HttpURLConnection) new URL("https://api.anthropic.com/v1/messages").openConnection();
        c.setConnectTimeout(12000);
        c.setReadTimeout(60000);
        c.setRequestMethod("POST");
        c.setDoOutput(true);
        c.setRequestProperty("x-api-key", key());
        c.setRequestProperty("anthropic-version", "2023-06-01");
        c.setRequestProperty("content-type", "application/json");
        try (OutputStream os = c.getOutputStream()) { os.write(body.toString().getBytes("UTF-8")); }
        int code = c.getResponseCode();
        java.io.InputStream is = code < 400 ? c.getInputStream() : c.getErrorStream();
        java.io.ByteArrayOutputStream bo = new java.io.ByteArrayOutputStream();
        byte[] buf = new byte[4096];
        int n;
        while ((n = is.read(buf)) > 0) bo.write(buf, 0, n);
        String resp = bo.toString("UTF-8");
        if (code >= 400) throw new Exception("HTTP " + code);
        String text = new JSONObject(resp).getJSONArray("content").getJSONObject(0).getString("text");
        int a = text.indexOf('['), b = text.lastIndexOf(']');
        JSONArray arr = new JSONArray(text.substring(a, b + 1));
        List<String> list = new ArrayList<>();
        for (int i = 0; i < arr.length(); i++) { String s = arr.getString(i).trim(); if (!s.isEmpty()) list.add(s); }
        return list;
    }

    private static List<String> templates(String title, String artist, String genre, String year, String label, String bpmS) {
        int bpm = 0;
        try { bpm = Integer.parseInt(bpmS.trim()); } catch (Exception ignored) { }
        String g = genre.trim();
        String gl = g.toLowerCase(Locale.ROOT);
        String tempo;
        if (bpm == 0) tempo = "";
        else if (bpm < 90) tempo = "yavaş ve gevşek";
        else if (bpm < 110) tempo = "orta tempolu ve rahat";
        else if (bpm < 124) tempo = "akıcı ve ritmik";
        else if (bpm < 134) tempo = "dans pistine uygun, enerjik";
        else if (bpm < 150) tempo = "hızlı ve sürükleyici";
        else tempo = "çok hızlı ve sert";
        String feel;
        if (gl.contains("deep")) feel = "Yumuşak basslar ve sıcak bir atmosfer öne çıkıyor";
        else if (gl.contains("tech")) feel = "Sert vuruşlar ve kesintisiz bir groove öne çıkıyor";
        else if (gl.contains("house")) feel = "Dolgun bir kick, zıplayan bas hattı ve dans ettiren bir groove öne çıkıyor";
        else if (gl.contains("trap")) feel = "Derin 808 basları ve keskin hi-hat dizilimleri öne çıkıyor";
        else if (gl.contains("hip") || gl.contains("rap")) feel = "Ritim ve vokal akışı öne çıkıyor";
        else if (gl.contains("rock") || gl.contains("metal")) feel = "Gitarlar ve güçlü davul çalışı öne çıkıyor";
        else if (gl.contains("pop")) feel = "Akılda kalan melodi ve parlak bir prodüksiyon öne çıkıyor";
        else if (gl.contains("elec") || gl.contains("dance") || gl.contains("techno")) feel = "Elektronik dokular ve güçlü bir ritim öne çıkıyor";
        else feel = "Melodi ve ritim dengeli biçimde öne çıkıyor";
        String who = artist.isEmpty() ? "Bu parça" : artist + " imzalı bu parça";
        String gpart = g.isEmpty() ? "" : g + " tarzında, ";
        String bpart = bpm == 0 ? "" : bpm + " BPM ";
        List<String> o = new ArrayList<>();
        o.add(gpart.isEmpty() && bpart.isEmpty() ? who + " ritmiyle dikkat çekiyor."
                : who + " " + gpart + bpart + (tempo.isEmpty() ? "temposunda ilerliyor." : "temposuyla " + tempo + " ilerliyor."));
        o.add(feel + ". " + (bpm == 0 ? "" : bpm + " BPM ile " + tempo + " bir tempo tutturuyor. ")
                + (year.isEmpty() ? "" : year + " yapımı bu çalışma ") + (label.isEmpty() ? "" : (year.isEmpty() ? "" : "") + label + " etiketiyle çıktı.").trim());
        o.add((tempo.isEmpty() ? "Parça" : "Parça " + tempo + " bir tempoda") + " ilerlerken " + feel.toLowerCase(new Locale("tr"))
                + "; baştan sona tutarlı bir ses karakteri taşıyor.");
        List<String> clean = new ArrayList<>();
        for (String s : o) clean.add(s.replaceAll("\\s+", " ").trim());
        return clean;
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
