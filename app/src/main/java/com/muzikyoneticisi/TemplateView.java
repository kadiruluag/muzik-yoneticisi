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

    /** Şablon adı albüm resminin en tepesinde minik yazıyla alttan yukarı çıkıp kaybolur. */
    public void flashName(String name) {
        final android.widget.TextView tv = new android.widget.TextView(getContext());
        tv.setText(name == null || name.isEmpty() ? "Şablon: Kapalı" : name);
        tv.setTextColor(0xFFFFFFFF);
        tv.setTextSize(10);
        tv.setTypeface(null, android.graphics.Typeface.BOLD);
        tv.setGravity(android.view.Gravity.CENTER);
        tv.setSingleLine(true);
        tv.setEllipsize(android.text.TextUtils.TruncateAt.END);
        tv.setShadowLayer(6f, 0f, 1f, 0xFF000000);
        tv.setLetterSpacing(0.08f);
        FrameLayout.LayoutParams lp = new LayoutParams(-1, -2, android.view.Gravity.TOP);
        lp.leftMargin = Theme.dp(8); lp.rightMargin = Theme.dp(8); lp.topMargin = Theme.dp(6);
        addView(tv, lp);
        float h = Math.max(getHeight(), Theme.dp(80));
        tv.setAlpha(0f);
        tv.setTranslationY(h * 0.75f);
        tv.animate().alpha(1f).translationY(0f).setDuration(Anim.dur(900))
                .setInterpolator(new android.view.animation.DecelerateInterpolator(1.8f))
                .withEndAction(() -> tv.animate().alpha(0f).translationY(-Theme.dp(12)).setStartDelay(Anim.dur(700)).setDuration(Anim.dur(500))
                        .withEndAction(() -> removeView(tv)).start()).start();
    }
}
