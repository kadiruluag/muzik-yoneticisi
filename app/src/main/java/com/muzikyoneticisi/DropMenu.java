package com.muzikyoneticisi;

import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.PopupWindow;
import android.widget.ScrollView;
import android.widget.TextView;

/** Sade açılır menü: ⋮ düğmesinin altından açılan, yalnızca yazılı satırlardan oluşan beyaz kart. */
public final class DropMenu {
    private final Context ctx;
    private final LinearLayout col;
    private PopupWindow pw;
    private static final android.os.Handler MAIN = new android.os.Handler(android.os.Looper.getMainLooper());

    public DropMenu(Context c) {
        ctx = c;
        col = new LinearLayout(c);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(0, Theme.dp(4), 0, Theme.dp(4));
    }

    public DropMenu header(String s) {
        TextView t = Theme.medium(Theme.text(ctx, s, 14, Theme.TEXT3, false));
        t.setSingleLine(true);
        t.setEllipsize(android.text.TextUtils.TruncateAt.MIDDLE);
        t.setPadding(Theme.dp(20), Theme.dp(8), Theme.dp(20), Theme.dp(4));
        col.addView(t, new LinearLayout.LayoutParams(-1, -2));
        return this;
    }

    public DropMenu divider() {
        View v = new View(ctx);
        v.setBackgroundColor(Theme.SURFACE3);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, Theme.dp(1));
        lp.setMargins(Theme.dp(20), Theme.dp(4), Theme.dp(20), Theme.dp(4));
        col.addView(v, lp);
        return this;
    }

    public DropMenu item(int icon, String label, Runnable r) { return row(icon, label, Theme.TEXT, r); }

    public DropMenu danger(int icon, String label, Runnable r) { return row(icon, label, 0xFFD32F2F, r); }

    private DropMenu row(int icon, String label, int color, Runnable r) {
        LinearLayout row = new LinearLayout(ctx);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(Theme.dp(20), 0, Theme.dp(20), 0);
        row.setBackground(Theme.rippleRound(Color.TRANSPARENT, 0));
        android.widget.ImageView iv = new android.widget.ImageView(ctx);
        iv.setImageDrawable(new IconDrawable(icon, Sheet.tileColor(icon, color)).scale(0.8f));
        row.addView(iv, new LinearLayout.LayoutParams(Theme.dp(32), Theme.dp(32)));
        TextView t = Theme.medium(Theme.text(ctx, label, 15, color, false));
        t.setSingleLine(true);
        LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(0, -2, 1f);
        tp.leftMargin = Theme.dp(14);
        row.addView(t, tp);
        row.setOnClickListener(v -> { dismiss(); if (r != null) MAIN.post(r); });
        col.addView(row, new LinearLayout.LayoutParams(-1, Theme.dp(42)));
        return this;
    }

    private boolean wide;
    public DropMenu wide() { wide = true; return this; }

    public void dismiss() { if (pw != null) pw.dismiss(); }

    /** Düğme verilmeyen yerlerde (oynatıcı seçenekleri): ekranın sağ üstünde, uygulamanın kendi menüleri gibi açılır. */
    public void showTopRight(android.app.Activity act) {
        ScrollView sv = new ScrollView(ctx);
        sv.setOverScrollMode(View.OVER_SCROLL_NEVER);
        sv.addView(col);
        sv.setBackground(Theme.rounded(Theme.SURFACE, 14));
        int sw = ctx.getResources().getDisplayMetrics().widthPixels;
        int sh = ctx.getResources().getDisplayMetrics().heightPixels;
        int w = Math.min(Theme.dp(wide ? 330 : 290), sw - Theme.dp(24));
        sv.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
        int top = Theme.dp(70);
        int h = Math.min(sv.getMeasuredHeight(), sh - top - Theme.dp(24));
        pw = new PopupWindow(sv, w, h, true);
        pw.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        pw.setOutsideTouchable(true);
        pw.setElevation(Theme.dp(10));
        pw.showAtLocation(act.getWindow().getDecorView(), Gravity.TOP | Gravity.END, Theme.dp(12), top);
    }

    public void show(View anchor) {
        ScrollView sv = new ScrollView(ctx);
        sv.setOverScrollMode(View.OVER_SCROLL_NEVER);
        sv.addView(col);
        sv.setBackground(Theme.rounded(Theme.SURFACE, 14));
        int sw = ctx.getResources().getDisplayMetrics().widthPixels;
        int sh = ctx.getResources().getDisplayMetrics().heightPixels;
        int w = Math.min(Theme.dp(290), sw - Theme.dp(24));
        sv.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
        int h = Math.min(sv.getMeasuredHeight(), (int) (sh * 0.8f));
        pw = new PopupWindow(sv, w, h, true);
        pw.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        pw.setOutsideTouchable(true);
        pw.setElevation(Theme.dp(10));
        int[] loc = new int[2];
        anchor.getLocationOnScreen(loc);
        if (loc[1] > sh / 2) {
            // düğme ekranın altındaysa menü düğmenin üstüne açılır
            pw.showAsDropDown(anchor, 0, -(anchor.getHeight() + h + Theme.dp(8)), Gravity.END);
        } else {
            pw.showAsDropDown(anchor, 0, -Theme.dp(8), Gravity.END);
        }
    }
}
