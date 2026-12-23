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

    public DropMenu(Context c) {
        ctx = c;
        col = new LinearLayout(c);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(0, Theme.dp(6), 0, Theme.dp(6));
    }

    public DropMenu item(String label, Runnable r) {
        TextView t = Theme.text(ctx, label, 16, Theme.TEXT, false);
        t.setSingleLine(true);
        t.setGravity(Gravity.CENTER_VERTICAL);
        t.setPadding(Theme.dp(22), 0, Theme.dp(22), 0);
        t.setBackground(Theme.rippleRound(Color.TRANSPARENT, 0));
        t.setOnClickListener(v -> { dismiss(); if (r != null) v.post(r); });
        col.addView(t, new LinearLayout.LayoutParams(-1, Theme.dp(50)));
        return this;
    }

    public void dismiss() { if (pw != null) pw.dismiss(); }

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
        pw.showAsDropDown(anchor, 0, -Theme.dp(8), Gravity.END);
    }
}
