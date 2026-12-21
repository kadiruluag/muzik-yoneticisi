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
        addView(v, new LayoutParams(-1, -1));
    }
}
