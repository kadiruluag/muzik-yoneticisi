package com.muzikyoneticisi;

import android.app.Activity;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.PopupWindow;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.List;

/** Dokunulan yerde açılan, açıklamalı baloncuk menü ("sağ tık" menüsü). */
public final class BubbleMenu {
    private final Activity a;
    private final String title;
    private final List<Object[]> items = new ArrayList<>();

    public BubbleMenu(Activity a, String title) { this.a = a; this.title = title; }

    public BubbleMenu item(int icon, String label, Runnable r) { items.add(new Object[]{icon, label, r, Theme.TEXT}); return this; }
    public BubbleMenu danger(int icon, String label, Runnable r) { items.add(new Object[]{icon, label, r, Theme.DANGER}); return this; }
    public BubbleMenu divider() { items.add(null); return this; }

    public void show(float rawX, float rawY) {
        LinearLayout card = new LinearLayout(a);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(Theme.outline(Theme.SURFACE2, Theme.SURFACE3, 18));
        card.setPadding(0, Theme.dp(6), 0, Theme.dp(6));
        card.setElevation(Theme.dp(12));
        TextView t = Theme.text(a, title, 12, Theme.TEXT3, true);
        t.setSingleLine(true);
        t.setEllipsize(TextUtils.TruncateAt.MIDDLE);
        t.setPadding(Theme.dp(16), Theme.dp(6), Theme.dp(16), Theme.dp(6));
        card.addView(t);
        final PopupWindow[] pw = new PopupWindow[1];
        for (Object[] it : items) {
            if (it == null) {
                View d = new View(a);
                d.setBackgroundColor(Theme.SURFACE3);
                LinearLayout.LayoutParams dp = new LinearLayout.LayoutParams(-1, 1);
                dp.topMargin = Theme.dp(4);
                dp.bottomMargin = Theme.dp(4);
                card.addView(d, dp);
                continue;
            }
            LinearLayout row = new LinearLayout(a);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(Theme.dp(14), 0, Theme.dp(18), 0);
            row.setBackground(Theme.ripple(Theme.rounded(Color.TRANSPARENT, 10), 10));
            IconView ic = new IconView(a, (Integer) it[0], (Integer) it[3]);
            row.addView(ic, new LinearLayout.LayoutParams(Theme.dp(22), Theme.dp(22)));
            TextView lb = Theme.text(a, (String) it[1], 15, (Integer) it[3], false);
            lb.setSingleLine(true);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
            lp.leftMargin = Theme.dp(14);
            row.addView(lb, lp);
            final Runnable r = (Runnable) it[2];
            row.setOnClickListener(v -> { pw[0].dismiss(); if (r != null) r.run(); });
            card.addView(row, new LinearLayout.LayoutParams(-1, Theme.dp(46)));
        }
        int sw = a.getResources().getDisplayMetrics().widthPixels;
        int sh = a.getResources().getDisplayMetrics().heightPixels;
        int w = Math.min(sw - Theme.dp(24), Theme.dp(270));
        card.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
        int h = card.getMeasuredHeight();
        pw[0] = new PopupWindow(card, w, h, true);
        pw[0].setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        pw[0].setOutsideTouchable(true);
        pw[0].setElevation(Theme.dp(12));
        int x = (int) Math.max(Theme.dp(12), Math.min(sw - w - Theme.dp(12), rawX - w / 2f));
        int below = (int) rawY + Theme.dp(10);
        int y = below + h > sh - Theme.dp(24) ? (int) rawY - h - Theme.dp(10) : below;
        y = Math.max(Theme.dp(30), y);
        card.setPivotX(rawX - x);
        card.setPivotY(y < rawY ? h : 0);
        card.setScaleX(0.7f); card.setScaleY(0.7f); card.setAlpha(0f);
        pw[0].showAtLocation(a.getWindow().getDecorView(), Gravity.TOP | Gravity.START, x, y);
        card.animate().scaleX(1f).scaleY(1f).alpha(1f).setDuration(130).start();
    }
}
