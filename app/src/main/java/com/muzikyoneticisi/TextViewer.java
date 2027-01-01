package com.muzikyoneticisi;

import android.app.Activity;
import android.graphics.Color;
import android.graphics.Typeface;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;

/** Yerleşik metin görüntüleyici (txt, log, json, xml, csv, md, html, lrc, cue… ve metin gibi görünen her dosya). */
public final class TextViewer extends FrameLayout {
    public interface Host { void close(); void openExternal(File f); void share(File f); }

    private static final int MAX = 600 * 1024;

    /** İlk 8 KB'ta NUL baytı yoksa ve geçerli UTF-8'e yakınsa metin say. */
    public static boolean looksText(File f) {
        if (!f.isFile() || f.length() == 0) return f.isFile();
        try (InputStream in = new FileInputStream(f)) {
            byte[] b = new byte[8192];
            int n = in.read(b);
            if (n <= 0) return false;
            int bad = 0;
            for (int i = 0; i < n; i++) {
                int c = b[i] & 0xFF;
                if (c == 0) return false;
                if (c < 9 || (c > 13 && c < 32)) bad++;
            }
            return bad * 100 < n;
        } catch (Throwable t) { return false; }
    }

    private final Activity a;
    private final Host host;
    private final TextView body;
    private float sp = 13f;
    private boolean wrap = true;
    private final HorizontalScrollView hs;
    private final ScrollView vs;

    public TextViewer(Activity a, File f, Host host) {
        super(a);
        this.a = a;
        this.host = host;
        setBackground(Theme.pageBg(a));
        setClickable(true);
        LinearLayout col = new LinearLayout(a);
        col.setOrientation(LinearLayout.VERTICAL);

        LinearLayout bar = new LinearLayout(a);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(Theme.dp(6), Theme.dp(8), Theme.dp(8), Theme.dp(2));
        bar.addView(btn(IconView.BACK, v -> host.close()), new LinearLayout.LayoutParams(Theme.dp(48), Theme.dp(48)));
        TextView t = Theme.text(a, f.getName(), 17, Theme.TEXT, true);
        t.setSingleLine(true);
        t.setEllipsize(android.text.TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(0, -2, 1f);
        tp.leftMargin = Theme.dp(6);
        bar.addView(t, tp);
        bar.addView(chip("A−", v -> size(-1.5f)), new LinearLayout.LayoutParams(-2, -2));
        bar.addView(chip("A+", v -> size(1.5f)), new LinearLayout.LayoutParams(-2, -2));
        bar.addView(chip("Satır", v -> toggleWrap()), new LinearLayout.LayoutParams(-2, -2));
        bar.addView(btn(IconView.SHARE, v -> host.share(f)), new LinearLayout.LayoutParams(Theme.dp(44), Theme.dp(44)));
        col.addView(bar, new LinearLayout.LayoutParams(-1, -2));

        body = new TextView(a);
        body.setTypeface(Typeface.MONOSPACE);
        body.setTextSize(sp);
        body.setTextColor(Theme.TEXT);
        body.setTextIsSelectable(true);
        body.setPadding(Theme.dp(14), Theme.dp(8), Theme.dp(14), Theme.dp(24));
        hs = new HorizontalScrollView(a);
        vs = new ScrollView(a);
        vs.addView(hs);
        hs.addView(body);
        col.addView(vs, new LinearLayout.LayoutParams(-1, 0, 1f));
        addView(col, new FrameLayout.LayoutParams(-1, -1));
        applyWrap();
        body.setText("Yükleniyor…");

        new Thread(() -> {
            String s;
            boolean cut = false;
            try (InputStream in = new FileInputStream(f)) {
                byte[] b = new byte[(int) Math.min(MAX, f.length())];
                int n = 0, r;
                while (n < b.length && (r = in.read(b, n, b.length - n)) > 0) n += r;
                cut = f.length() > n;
                s = new String(b, 0, n, "UTF-8");
                // UTF-8 değilse (ör. Windows-1254) çok sayıda bozuk karakter olur: Türkçe ANSI'ye dön
                int bad = 0;
                for (int i = 0; i < Math.min(s.length(), 4000); i++) if (s.charAt(i) == '\uFFFD') bad++;
                if (bad > 3) s = new String(b, 0, n, "windows-1254");
            } catch (Throwable e) { s = "Dosya okunamadı."; }
            final String fs = cut ? s + "\n\n… (dosyanın ilk 600 KB'ı gösterildi)" : s;
            a.runOnUiThread(() -> body.setText(fs.isEmpty() ? "(dosya boş)" : fs));
        }).start();
    }

    private View btn(int icon, OnClickListener l) {
        FrameLayout b = new FrameLayout(a);
        b.setBackground(Theme.rippleCircle(0));
        b.addView(new IconView(a, icon, Theme.TEXT), new FrameLayout.LayoutParams(Theme.dp(22), Theme.dp(22), Gravity.CENTER));
        b.setOnClickListener(l);
        return b;
    }

    private TextView chip(String s, OnClickListener l) {
        TextView t = Theme.text(a, s, 13, Theme.TEXT, true);
        t.setGravity(Gravity.CENTER);
        t.setPadding(Theme.dp(10), Theme.dp(7), Theme.dp(10), Theme.dp(7));
        t.setBackground(Theme.rounded(Theme.SURFACE2, 16));
        t.setOnClickListener(l);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
        lp.leftMargin = Theme.dp(4);
        t.setLayoutParams(lp);
        return t;
    }

    private void size(float d) { sp = Math.max(8f, Math.min(34f, sp + d)); body.setTextSize(sp); }

    private void toggleWrap() { wrap = !wrap; applyWrap(); }

    private void applyWrap() {
        body.setHorizontallyScrolling(!wrap);
        ViewGroupFix();
    }

    private void ViewGroupFix() {
        // kaydırma kabı: satır kaydırma açıkken genişlik ekrana sabit
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(wrap ? getResources().getDisplayMetrics().widthPixels : -2, -2);
        body.setLayoutParams(lp);
        body.requestLayout();
    }

    public void back() { host.close(); }
}
