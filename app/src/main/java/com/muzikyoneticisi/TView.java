package com.muzikyoneticisi;

import android.content.Context;
import android.widget.TextView;

/** Arayüz metinlerini seçili dile çeviren TextView. Çeviri gelince kendini yeniler. */
public class TView extends TextView {
    private String src;
    private boolean internal;

    public TView(Context c) { super(c); }

    @Override
    public void setText(CharSequence text, BufferType type) {
        if (internal || !I18n.active() || text == null) { super.setText(text, type); return; }
        src = text.toString();
        I18n.register(this);
        super.setText(I18n.tr(src), type);
    }

    void refresh() {
        if (src == null) return;
        internal = true;
        super.setText(I18n.tr(src), BufferType.NORMAL);
        internal = false;
    }
}
