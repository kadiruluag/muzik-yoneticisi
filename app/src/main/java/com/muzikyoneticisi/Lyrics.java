package com.muzikyoneticisi;

import android.app.Activity;
import android.app.Dialog;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.InputStreamReader;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Şarkının yanındaki .lrc (senkron) ya da .txt dosyasından sözleri gösterir. */
public final class Lyrics {
    private Lyrics() {}

    private static final Pattern TIME = Pattern.compile("\\[(\\d+):(\\d+)(?:[.:](\\d+))?\\]");

    /** Şarkı ile aynı adlı .lrc/.txt dosyası; yoksa null. */
    public static File find(File song) {
        String n = song.getName();
        int dot = n.lastIndexOf('.');
        String base = dot > 0 ? n.substring(0, dot) : n;
        for (String ext : new String[]{".lrc", ".LRC", ".txt", ".TXT"}) {
            File f = new File(song.getParentFile(), base + ext);
            if (f.exists()) return f;
        }
        return null;
    }

    private static String read(File f) {
        try (BufferedReader r = new BufferedReader(new InputStreamReader(new FileInputStream(f), "UTF-8"))) {
            StringBuilder sb = new StringBuilder();
            String l;
            while ((l = r.readLine()) != null) sb.append(l).append('\n');
            return sb.toString();
        } catch (Exception e) { return ""; }
    }

    public static void show(final Activity act, final Player pl) { show(act, pl, null); }

    public static void show(final Activity act, final Player pl, final Runnable onClose) {
        File song = pl.current();
        if (song == null) { Utils.toast(act, "Çalan dosya yok"); return; }
        File lf = find(song);
        if (lf == null) {
            Sheet.info(act, "Şarkı sözü yok", "Sözleri göstermek için şarkıyla aynı adlı bir .lrc (senkron) ya da .txt dosyasını aynı klasöre koy.\n\nÖrnek:\n" + song.getName().replaceAll("\\.[^.]+$", "") + ".lrc");
            return;
        }
        String text = read(lf);
        final List<Long> times = new ArrayList<>();
        final List<String> lines = new ArrayList<>();
        for (String raw : text.split("\n")) {
            Matcher m = TIME.matcher(raw);
            List<Long> ts = new ArrayList<>();
            int end = 0;
            while (m.find()) {
                long ms = Long.parseLong(m.group(1)) * 60000L + Long.parseLong(m.group(2)) * 1000L;
                if (m.group(3) != null) {
                    String f = m.group(3);
                    long frac = Long.parseLong(f);
                    ms += f.length() == 1 ? frac * 100 : f.length() == 2 ? frac * 10 : frac;
                }
                ts.add(ms);
                end = m.end();
            }
            String body = raw.substring(end).trim();
            if (ts.isEmpty()) {
                if (!raw.trim().isEmpty() && !raw.trim().startsWith("[")) { times.add(-1L); lines.add(raw.trim()); }
            } else {
                for (long t : ts) { times.add(t); lines.add(body); }
            }
        }
        // senkron satırları zamana göre sırala
        boolean synced = false;
        for (long t : times) if (t >= 0) { synced = true; break; }
        if (synced) {
            Integer[] idx = new Integer[times.size()];
            for (int i = 0; i < idx.length; i++) idx[i] = i;
            java.util.Arrays.sort(idx, (a, b) -> Long.compare(times.get(a), times.get(b)));
            List<Long> t2 = new ArrayList<>();
            List<String> l2 = new ArrayList<>();
            for (int i : idx) { if (times.get(i) >= 0) { t2.add(times.get(i)); l2.add(lines.get(i)); } }
            times.clear(); times.addAll(t2);
            lines.clear(); lines.addAll(l2);
        }

        final Dialog d = new Dialog(act, android.R.style.Theme_Black_NoTitleBar_Fullscreen);
        d.getWindow().setBackgroundDrawable(new ColorDrawable(Theme.BG));
        LinearLayout root = new LinearLayout(act);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Theme.BG);
        root.setPadding(Theme.dp(18), Theme.dp(34), Theme.dp(18), Theme.dp(12));
        TextView head = Theme.text(act, song.getName().replaceAll("\\.[^.]+$", ""), 15, Theme.TEXT2, true);
        head.setSingleLine(true);
        head.setEllipsize(android.text.TextUtils.TruncateAt.END);
        head.setGravity(Gravity.CENTER);
        head.setPadding(0, 0, 0, Theme.dp(10));
        root.addView(head);
        final ScrollView sv = new ScrollView(act);
        sv.setVerticalScrollBarEnabled(false);
        LinearLayout col = new LinearLayout(act);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(0, Theme.dp(120), 0, Theme.dp(160));
        final List<TextView> views = new ArrayList<>();
        for (String l : lines) {
            TextView tv = Theme.text(act, l.isEmpty() ? "♪" : l, 20, synced ? Theme.TEXT3 : Theme.TEXT, true);
            tv.setGravity(Gravity.CENTER);
            tv.setPadding(0, Theme.dp(8), 0, Theme.dp(8));
            col.addView(tv);
            views.add(tv);
        }
        sv.addView(col);
        root.addView(sv, new LinearLayout.LayoutParams(-1, 0, 1f));
        TextView close = Theme.text(act, "Kapat", 15, Theme.ACCENT, true);
        close.setGravity(Gravity.CENTER);
        close.setPadding(0, Theme.dp(14), 0, Theme.dp(8));
        close.setOnClickListener(v -> d.dismiss());
        root.addView(close);
        d.setContentView(root);

        if (synced) {
            final Handler h = new Handler(Looper.getMainLooper());
            final int[] cur = {-1};
            final Runnable[] r = new Runnable[1];
            r[0] = () -> {
                if (!d.isShowing()) return;
                long p = pl.pos();
                int k = -1;
                for (int i = 0; i < times.size(); i++) if (times.get(i) <= p + 150) k = i; else break;
                if (k != cur[0]) {
                    cur[0] = k;
                    for (int i = 0; i < views.size(); i++) {
                        TextView tv = views.get(i);
                        boolean on = i == k;
                        tv.setTextColor(on ? Theme.ACCENT : Theme.TEXT3);
                        tv.animate().scaleX(on ? 1.08f : 1f).scaleY(on ? 1.08f : 1f).setDuration(180).start();
                    }
                    if (k >= 0) {
                        final TextView t = views.get(k);
                        sv.post(() -> sv.smoothScrollTo(0, Math.max(0, t.getTop() + col.getTop() - sv.getHeight() / 3 + Theme.dp(120))));
                    }
                }
                h.postDelayed(r[0], 200);
            };
            h.post(r[0]);
        }
        if (onClose != null) d.setOnDismissListener(x -> onClose.run());
        d.show();
    }
}
