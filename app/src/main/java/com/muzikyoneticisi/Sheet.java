package com.muzikyoneticisi;

import android.app.Dialog;
import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.List;
import java.util.function.Consumer;

/** Koyu temalı alt panel / ortada diyalog. */
public class Sheet extends Dialog {
    private final LinearLayout root;
    private final LinearLayout body;
    private final LinearLayout buttons;
    private final ScrollView scroll;
    private final boolean bottom;
    private TextView titleView;

    public Sheet(Context c) { this(c, true); }

    public Sheet(Context c, boolean bottom) {
        super(c, android.R.style.Theme_Material_Dialog_NoActionBar);
        this.bottom = false;   // modern: ortada yüzen kart, kenarlardan boşluklu, arka plan bulanık
        requestWindowFeature(Window.FEATURE_NO_TITLE);
        root = new LinearLayout(c);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackground(Theme.rounded(Theme.SURFACE, 28));
        int pad = Theme.dp(18);
        root.setPadding(pad, Theme.dp(bottom ? 10 : 18), pad, Theme.dp(14));
        if (bottom) {
            View handle = new View(c);
            handle.setBackground(Theme.rounded(Theme.SURFACE3, 3));
            LinearLayout.LayoutParams hp = new LinearLayout.LayoutParams(Theme.dp(38), Theme.dp(4));
            hp.gravity = Gravity.CENTER_HORIZONTAL;
            hp.bottomMargin = Theme.dp(10);
            root.addView(handle, hp);
        }
        scroll = new ScrollView(c);
        scroll.setOverScrollMode(View.OVER_SCROLL_NEVER);
        body = new LinearLayout(c);
        body.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(body, new ViewGroup.LayoutParams(-1, -2));
        root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1f));
        buttons = new LinearLayout(c);
        buttons.setOrientation(LinearLayout.HORIZONTAL);
        buttons.setGravity(Gravity.END);
        setContentView(root);
    }

    @Override
    public void show() {
        if (buttons.getChildCount() > 0 && buttons.getParent() == null) {
            LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(-1, -2);
            bp.topMargin = Theme.dp(12);
            root.addView(buttons, bp);
        }
        super.show();
        Window w = getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            w.setDimAmount(0.38f);
            if (android.os.Build.VERSION.SDK_INT >= 31) {
                try {
                    w.addFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND);
                    w.setBackgroundBlurRadius(0);
                    WindowManager.LayoutParams wp = w.getAttributes();
                    wp.setBlurBehindRadius(34);
                    w.setAttributes(wp);
                } catch (Throwable ignored) { }
            }
            w.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            int sw = getContext().getResources().getDisplayMetrics().widthPixels;
            int sh = getContext().getResources().getDisplayMetrics().heightPixels;
            int width = Math.min(sw - Theme.dp(44), Theme.dp(440));
            w.setLayout(width, -2);
            w.setGravity(bottom ? Gravity.BOTTOM : Gravity.CENTER);
            w.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
            // içerik ekranın %88'inden fazla büyümesin
            root.measure(View.MeasureSpec.makeMeasureSpec(sw, View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
            int max = (int) (sh * 0.80f);
            if (root.getMeasuredHeight() > max) w.setLayout(width, max);
        }
        if (bottom) {
            Anim.enter(root, Anim.BOTTOM, Theme.dp(260));
        } else {
            Anim.enter(root, Anim.CENTER, 0);
        }
    }

    public Sheet title(String s) {
        if (titleView == null) {
            titleView = Theme.text(getContext(), s, 18, Theme.TEXT, true);
            titleView.setSingleLine(true);
            titleView.setEllipsize(android.text.TextUtils.TruncateAt.MIDDLE);
            titleView.setPadding(Theme.dp(4), 0, Theme.dp(4), 0);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
            lp.bottomMargin = Theme.dp(12);
            body.addView(titleView, 0, lp);
        } else {
            titleView.setText(s);
        }
        return this;
    }

    public Sheet message(String s) {
        itemsCard = null;
        TextView t = Theme.text(getContext(), s, 14, Theme.TEXT2, false);
        t.setLineSpacing(Theme.dp(2), 1f);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.bottomMargin = Theme.dp(6);
        body.addView(t, lp);
        return this;
    }

    public Sheet add(View v) {
        itemsCard = null;
        body.addView(v);
        return this;
    }

    public Sheet add(View v, LinearLayout.LayoutParams lp) {
        itemsCard = null;
        body.addView(v, lp);
        return this;
    }

    public LinearLayout body() { return body; }

    public Sheet button(String label, boolean primary, Runnable r) {
        return button(label, primary ? Theme.ACCENT : 0, r);
    }

    public Sheet dangerButton(String label, Runnable r) {
        return button(label, Theme.DANGER, r);
    }

    private Sheet button(String label, int fill, Runnable r) {
        TextView b = Theme.text(getContext(), label, 14, fill == 0 ? Theme.TEXT2 : Color.WHITE, true);
        b.setGravity(Gravity.CENTER);
        b.setPadding(Theme.dp(18), Theme.dp(11), Theme.dp(18), Theme.dp(11));
        b.setBackground(fill == 0 ? Theme.ripple(Theme.rounded(Color.TRANSPARENT, 12), 12) : Theme.rippleRound(fill, 12));
        b.setOnClickListener(v -> {
            dismiss();
            if (r != null) r.run();
        });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
        lp.leftMargin = Theme.dp(8);
        buttons.addView(b, lp);
        return this;
    }

    /** Menü satırı ekler. */
    public Sheet item(int icon, String label, Runnable r) {
        return item(icon, label, Theme.TEXT, r);
    }

    private LinearLayout itemsCard;

    private static int tileColor(int icon, int color) {
        if (color != Theme.TEXT) return color;
        switch (icon) {
            case IconView.FOLDER_PLUS: return 0xFF62D2CF;
            case IconView.REFRESH: return 0xFF60A5FA;
            case IconView.BOOKMARK: return 0xFFFBBF24;
            case IconView.SWAP: return 0xFFA78BFA;
            case IconView.SELECT_ALL: return 0xFF34D399;
            case IconView.NOTE: return 0xFF22D3EE;
            case IconView.PLAY: return 0xFF4ADE80;
            case IconView.INFO: return 0xFF94A3B8;
            case IconView.TRASH: return 0xFFF87171;
            case IconView.COPY: return 0xFFC084FC;
            case IconView.MOVE: return 0xFFFB923C;
            case IconView.EDIT: return 0xFF60A5FA;
            case IconView.SHARE: return 0xFF38BDF8;
            case IconView.STAR: case IconView.HEART: return 0xFFFBBF24;
            case IconView.TAG: return 0xFFF472B6;
            case IconView.TAG_EDIT: return 0xFFF472B6;
            case IconView.SEARCH: return 0xFF2DD4BF;
            case IconView.GEAR: return 0xFF94A3B8;
            case IconView.SCISSORS: return 0xFFF472B6;
            case IconView.LIST: return 0xFF62D2CF;
            default: return Theme.ACCENT;
        }
    }

    public Sheet item(int icon, String label, int color, Runnable r) {
        Context c = getContext();
        if (itemsCard == null) {
            itemsCard = new LinearLayout(c);
            itemsCard.setOrientation(LinearLayout.VERTICAL);
            itemsCard.setBackground(Theme.rounded(Theme.SURFACE2, 18));
            itemsCard.setClipToOutline(true);
            LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(-1, -2);
            cl.topMargin = Theme.dp(2); cl.bottomMargin = Theme.dp(6);
            body.addView(itemsCard, cl);
        } else {
            View sep = new View(c);
            sep.setBackgroundColor((Theme.SURFACE3 & 0x00FFFFFF) | 0x99000000);
            LinearLayout.LayoutParams sl = new LinearLayout.LayoutParams(-1, 1);
            sl.leftMargin = Theme.dp(icon != 0 ? 64 : 16);
            itemsCard.addView(sep, sl);
        }
        LinearLayout row = new LinearLayout(c);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(Theme.dp(14), 0, Theme.dp(14), 0);
        row.setBackground(Theme.ripple(Theme.rounded(Color.TRANSPARENT, 0), 0));
        if (icon != 0) {
            int tc = tileColor(icon, color);
            FrameLayout tile = new FrameLayout(c);
            tile.setBackground(Theme.rounded((tc & 0x00FFFFFF) | 0x2E000000, 11));
            tile.addView(new IconView(c, icon, tc), new FrameLayout.LayoutParams(Theme.dp(20), Theme.dp(20), Gravity.CENTER));
            row.addView(tile, new LinearLayout.LayoutParams(Theme.dp(36), Theme.dp(36)));
        }
        TextView t = Theme.text(c, label, 15, color, false);
        t.setSingleLine(true);
        t.setEllipsize(android.text.TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(0, -2, 1f);
        tp.leftMargin = Theme.dp(icon != 0 ? 14 : 2);
        row.addView(t, tp);
        row.setOnClickListener(v -> {
            dismiss();
            if (r != null) r.run();
        });
        itemsCard.addView(row, new LinearLayout.LayoutParams(-1, Theme.dp(54)));
        return this;
    }

    // ---- hazır kalıplar ----

    public static void confirm(Context c, String title, String msg, String yes, boolean danger, Runnable onYes) {
        Sheet s = new Sheet(c, false).title(title);
        if (msg != null) s.message(msg);
        s.button("Vazgeç", false, null);
        if (danger) s.dangerButton(yes, onYes); else s.button(yes, true, onYes);
        s.show();
    }

    public static void info(Context c, String title, String msg) {
        new Sheet(c, false).title(title).message(msg).button("Tamam", true, null).show();
    }

    public static void input(Context c, String title, String hint, String initial, String ok, Consumer<String> onOk) {
        input(c, title, hint, initial, ok, false, onOk);
    }

    /** capButton: tek tuşla "Tüm Kelimelerin Baş Harfi Büyük" düğmesi gösterir. */
    public static void input(Context c, String title, String hint, String initial, String ok, boolean capButton, Consumer<String> onOk) {
        Sheet s = new Sheet(c, false).title(title);
        EditText e = new EditText(c);
        e.setSingleLine(true);
        e.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        e.setHint(I18n.tr(hint));
        e.setHintTextColor(Theme.TEXT3);
        e.setTextColor(Theme.TEXT);
        e.setTextSize(16);
        e.setText(initial == null ? "" : initial);
        e.setBackground(Theme.rounded(Theme.SURFACE2, 12));
        e.setPadding(Theme.dp(14), Theme.dp(12), Theme.dp(14), Theme.dp(12));
        s.add(e);
        if (capButton) {
            TextView cap = Theme.text(c, "Aa   Tüm Kelimelerin Baş Harfini Büyüt", 14, Theme.ACCENT2, true);
            cap.setGravity(Gravity.CENTER);
            cap.setPadding(Theme.dp(14), Theme.dp(12), Theme.dp(14), Theme.dp(12));
            cap.setBackground(Theme.rippleRound(Theme.SURFACE2, 12));
            cap.setOnClickListener(v -> {
                String t = TextFix.capAllWords(e.getText().toString());
                e.setText(t);
                int dot = t.lastIndexOf('.');
                e.setSelection(dot > 0 ? dot : t.length());
            });
            LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(-1, -2);
            cp.topMargin = Theme.dp(10);
            s.add(cap, cp);
        }
        s.button("Vazgeç", false, null);
        s.button(ok, true, () -> onOk.accept(e.getText().toString().trim()));
        s.show();
        e.requestFocus();
        if (initial != null) {
            int dot = initial.lastIndexOf('.');
            e.setSelection(0, dot > 0 ? dot : initial.length());
        }
        if (s.getWindow() != null) s.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE | WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
    }

    public static void choose(Context c, String title, List<String> labels, Consumer<Integer> onPick) { choose(c, title, labels, onPick, null); }

    /** onClose: seçim yapılsa da geri tuşuyla kapansa da pencere kapanınca çağrılır (üst menüye dönmek için). */
    public static void choose(Context c, String title, List<String> labels, Consumer<Integer> onPick, Runnable onClose) {
        Sheet s = new Sheet(c).title(title);
        if (onClose != null) s.setOnDismissListener(d -> onClose.run());
        for (int i = 0; i < labels.size(); i++) {
            final int idx = i;
            s.item(0, labels.get(i), () -> onPick.accept(idx));
        }
        s.show();
    }
}
