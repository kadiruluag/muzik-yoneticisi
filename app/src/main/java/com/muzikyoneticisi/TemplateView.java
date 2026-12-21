package com.muzikyoneticisi;

import android.content.Context;
import android.view.View;
import android.widget.FrameLayout;

/** Şablon görünümü: varsayılan GPU (OpenGL) çizici; hata olursa ya da ayardan kapatılırsa CPU çizicisi. */
public final class TemplateView extends FrameLayout {
    private final boolean fit;
    private String want = "";
    private View child;

    public TemplateView(Context c, boolean fit) {
        super(c);
        this.fit = fit;
    }

    public void setTemplate(String name) {
        want = name == null ? "" : name;
        boolean gpu = Prefs.flag("tpl_gpu", true) && !GlTemplateView.broken;
        if (want.isEmpty()) {
            if (child instanceof GlTemplateView) ((GlTemplateView) child).setTemplate("");
            else if (child instanceof TemplateViewCpu) ((TemplateViewCpu) child).setTemplate("");
            if (child != null) { removeView(child); child = null; }
            return;
        }
        if (gpu) {
            if (!(child instanceof GlTemplateView)) {
                swap(new GlTemplateView(getContext(), fit, () -> post(this::fallback)));
            }
            ((GlTemplateView) child).setTemplate(want);
        } else {
            if (!(child instanceof TemplateViewCpu)) swap(new TemplateViewCpu(getContext(), fit));
            ((TemplateViewCpu) child).setTemplate(want);
        }
    }

    private void fallback() {
        GlTemplateView.broken = true;
        swap(new TemplateViewCpu(getContext(), fit));
        ((TemplateViewCpu) child).setTemplate(want);
    }

    private void swap(View v) {
        if (child != null) removeView(child);
        child = v;
        addView(v, 0, new LayoutParams(-1, -1));
    }

    /** Şablon adı albüm resminin üstünde alttan yukarı süzülüp kaybolur. */
    public void flashName(String name) {
        final android.widget.TextView tv = new android.widget.TextView(getContext());
        tv.setText(name == null || name.isEmpty() ? "Şablon: Kapalı" : name);
        tv.setTextColor(0xFFFFFFFF);
        tv.setTextSize(17);
        tv.setTypeface(null, android.graphics.Typeface.BOLD);
        tv.setGravity(android.view.Gravity.CENTER);
        tv.setSingleLine(true);
        tv.setEllipsize(android.text.TextUtils.TruncateAt.END);
        tv.setShadowLayer(10f, 0f, 2f, 0xFF000000);
        tv.setLetterSpacing(0.05f);
        FrameLayout.LayoutParams lp = new LayoutParams(-1, -2, android.view.Gravity.BOTTOM);
        int pad = Theme.dp(12);
        lp.leftMargin = pad; lp.rightMargin = pad; lp.bottomMargin = Theme.dp(10);
        addView(tv, lp);
        tv.setAlpha(0f);
        tv.setTranslationY(Theme.dp(36));
        tv.animate().alpha(1f).translationY(-Theme.dp(30)).setDuration(Anim.dur(600))
                .setInterpolator(new android.view.animation.DecelerateInterpolator(1.6f))
                .withEndAction(() -> tv.animate().alpha(0f).translationY(-Theme.dp(90)).setStartDelay(Anim.dur(500)).setDuration(Anim.dur(700))
                        .withEndAction(() -> removeView(tv)).start()).start();
    }
}
