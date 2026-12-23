package com.muzikyoneticisi;

import android.app.Activity;
import android.app.Dialog;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.io.File;
import java.util.Arrays;
import java.util.Comparator;
import java.util.Locale;
import java.util.function.Consumer;

/** Hedef klasör seçici: gezip "Buraya kopyala / taşı" ile bitirilir. */
public final class FolderPicker {
    private final Activity a;
    private final Dialog d;
    private final LinearLayout list;
    private final TextView path, ok;
    private final ScrollView sv;
    private File cur;
    private final Consumer<File> onPick;

    public static void show(Activity a, String title, String action, File start, Consumer<File> onPick) {
        new FolderPicker(a, title, null, action, start, onPick);
    }

    /** subject: taşınan/kopyalanan öğenin adı (ya da “3 öğe”); başlığın altında net görünür. */
    public static void show(Activity a, String title, String subject, String action, File start, Consumer<File> onPick) {
        new FolderPicker(a, title, subject, action, start, onPick);
    }

    private FolderPicker(Activity a, String title, String subject, String action, File start, Consumer<File> onPick) {
        this.a = a;
        this.onPick = onPick;
        d = new Dialog(a);
        d.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout root = new LinearLayout(a);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackground(Theme.rounded(Theme.SURFACE, 22));
        root.setPadding(Theme.dp(16), Theme.dp(16), Theme.dp(16), Theme.dp(14));
        root.addView(Theme.text(a, title, 18, Theme.TEXT, true));
        if (subject != null) {
            TextView sj = Theme.text(a, subject, 14, Theme.ACCENT, true);
            sj.setSingleLine(true);
            sj.setHorizontallyScrolling(true);
            sj.setEllipsize(android.text.TextUtils.TruncateAt.MARQUEE);
            sj.setMarqueeRepeatLimit(-1);
            sj.setSelected(true);
            sj.setPadding(Theme.dp(12), Theme.dp(8), Theme.dp(12), Theme.dp(8));
            sj.setBackground(Theme.rounded(Theme.SURFACE3, 12));
            LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(-1, -2);
            sp.topMargin = Theme.dp(8);
            root.addView(sj, sp);
        }
        // depolama kısayolları
        HorizontalScrollView hs = new HorizontalScrollView(a);
        hs.setHorizontalScrollBarEnabled(false);
        LinearLayout chips = new LinearLayout(a);
        for (Storage.Root r : Storage.roots(a)) {
            TextView c = Theme.text(a, r.label, 12, Theme.ACCENT, true);
            c.setPadding(Theme.dp(12), Theme.dp(6), Theme.dp(12), Theme.dp(6));
            c.setBackground(Theme.rounded(Theme.SURFACE3, 14));
            c.setOnClickListener(v -> go(r.dir));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
            lp.rightMargin = Theme.dp(6);
            chips.addView(c, lp);
        }
        hs.addView(chips);
        LinearLayout.LayoutParams hp = new LinearLayout.LayoutParams(-1, -2);
        hp.topMargin = Theme.dp(8);
        root.addView(hs, hp);
        path = Theme.text(a, "", 12, Theme.TEXT2, false);
        path.setSingleLine(true);
        path.setHorizontallyScrolling(true);
        path.setEllipsize(android.text.TextUtils.TruncateAt.MARQUEE);
        path.setMarqueeRepeatLimit(-1);
        path.setSelected(true);
        path.setPadding(Theme.dp(2), Theme.dp(8), 0, Theme.dp(6));
        root.addView(path);
        list = new LinearLayout(a);
        list.setOrientation(LinearLayout.VERTICAL);
        sv = new ScrollView(a);
        sv.addView(list);
        sv.setBackground(Theme.rounded(Theme.SURFACE2, 14));
        root.addView(sv, new LinearLayout.LayoutParams(-1, Theme.dp(300)));
        LinearLayout btns = new LinearLayout(a);
        btns.setGravity(Gravity.CENTER_VERTICAL);
        TextView nf = Theme.text(a, "+ Yeni klasör", 13, Theme.ACCENT, true);
        nf.setPadding(Theme.dp(8), Theme.dp(10), Theme.dp(8), Theme.dp(10));
        nf.setOnClickListener(v -> Sheet.input(a, "Yeni klasör", "Klasör adı", "", "Oluştur", name -> {
            name = Utils.safeName(name);
            if (name.isEmpty()) return;
            File f = new File(cur, name);
            if (f.exists() || f.mkdirs()) go(f); else Utils.toast(a, "Klasör oluşturulamadı");
        }));
        btns.addView(nf, new LinearLayout.LayoutParams(0, -2, 1f));
        TextView cancel = Theme.text(a, "Vazgeç", 14, Theme.TEXT2, true);
        cancel.setPadding(Theme.dp(14), Theme.dp(10), Theme.dp(14), Theme.dp(10));
        cancel.setOnClickListener(v -> d.dismiss());
        btns.addView(cancel);
        ok = Theme.text(a, action, 14, Color.WHITE, true);
        ok.setGravity(Gravity.CENTER);
        ok.setPadding(Theme.dp(16), Theme.dp(11), Theme.dp(16), Theme.dp(11));
        ok.setBackground(Theme.rippleRound(Theme.ACCENT, 12));
        ok.setOnClickListener(v -> { d.dismiss(); onPick.accept(cur); });
        btns.addView(ok);
        LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(-1, -2);
        bp.topMargin = Theme.dp(10);
        root.addView(btns, bp);
        d.setContentView(root);
        if (d.getWindow() != null) {
            d.getWindow().setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            d.getWindow().setLayout((int) (a.getResources().getDisplayMetrics().widthPixels * 0.94f), -2);
        }
        go(start != null && start.isDirectory() ? start : Storage.primary());
        d.show(); Blur.dialog(d);
    }

    private void go(File dir) {
        cur = dir;
        path.setText(dir.getAbsolutePath());
        list.removeAllViews();
        File up = dir.getParentFile();
        if (up != null && up.canRead() && !dir.equals(new File("/storage"))) row("⤴  Bir üst klasör", up, true);
        File[] fs = dir.listFiles(f -> f.isDirectory() && !f.getName().startsWith("."));
        if (fs != null) {
            Arrays.sort(fs, Comparator.comparing(f -> f.getName().toLowerCase(Locale.ROOT)));
            for (File f : fs) row(f.getName(), f, false);
        }
        if (list.getChildCount() == 0) {
            TextView e = Theme.text(a, "Alt klasör yok", 13, Theme.TEXT3, false);
            e.setPadding(Theme.dp(16), Theme.dp(16), Theme.dp(16), Theme.dp(16));
            list.addView(e);
        }
        sv.scrollTo(0, 0);
    }

    private void row(String label, File target, boolean up) {
        LinearLayout r = new LinearLayout(a);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setPadding(Theme.dp(12), 0, Theme.dp(12), 0);
        r.setBackground(Theme.ripple(Theme.rounded(Color.TRANSPARENT, 10), 10));
        if (!up) r.addView(new IconView(a, IconView.FOLDER, Theme.ACCENT2), new LinearLayout.LayoutParams(Theme.dp(22), Theme.dp(22)));
        TextView t = Theme.text(a, label, 14, up ? Theme.TEXT2 : Theme.TEXT, false);
        t.setSingleLine(true);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1f);
        lp.leftMargin = up ? 0 : Theme.dp(12);
        r.addView(t, lp);
        r.setOnClickListener(v -> go(target));
        list.addView(r, new LinearLayout.LayoutParams(-1, Theme.dp(44)));
    }
}
