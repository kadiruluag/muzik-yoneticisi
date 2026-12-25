package com.muzikyoneticisi;

import android.content.Context;
import android.content.res.ColorStateList;
import android.view.Gravity;
import android.view.View;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

/** Çalar pop-up'ının içine gömülen ekolayzır paneli. */
public final class EqPanel extends LinearLayout {
    private final Context ctx;
    private final List<VSeek> seeks = new ArrayList<>();
    private final List<TextView> dbLabels = new ArrayList<>();
    private final List<TextView> chips = new ArrayList<>();
    private final List<SeekBar> extraBars = new ArrayList<>();   // bas, surround, yükseltme kaydırıcıları
    private TextView power;
    private short[] levels;
    private boolean building;

    public EqPanel(Context c) {
        super(c);
        ctx = c;
        setOrientation(VERTICAL);
        rebuild();
    }

    /** Panel her açıldığında cihazın güncel bant bilgisiyle yeniden kurulur. */
    public void rebuild() {
        removeAllViews();
        seeks.clear(); dbLabels.clear(); chips.clear(); extraBars.clear();
        building = true;

        // başlık satırı
        LinearLayout head = new LinearLayout(ctx);
        head.setGravity(Gravity.CENTER_VERTICAL);
        TextView t = Theme.text(ctx, "Ekolayzır", 15, Theme.TEXT, true);
        head.addView(t, new LayoutParams(0, -2, 1f));
        power = Theme.text(ctx, "", 12, Color_WHITE, true);
        power.setPadding(Theme.dp(14), Theme.dp(7), Theme.dp(14), Theme.dp(7));
        power.setOnClickListener(v -> { Eq.setOn(!Eq.on()); refreshPower(); });
        head.addView(power);
        TextView reset = Theme.text(ctx, "Sıfırla", 12, Theme.TEXT2, true);
        reset.setPadding(Theme.dp(14), Theme.dp(7), Theme.dp(4), Theme.dp(7));
        reset.setOnClickListener(v -> resetAll());
        head.addView(reset);
        addView(head, new LayoutParams(-1, -2));

        if (!Eq.supported()) {
            TextView n = Theme.text(ctx, "Bu cihaz ekolayzır efektini desteklemiyor.", 12, Theme.TEXT2, false);
            addView(n, mt(10));
            building = false;
            return;
        }

        // hazır ayarlar
        // iki satır: birinci satır çift, ikinci satır tek sıralı ayarlar (çok ayar yan yana kaydırılır)
        LinearLayout rows = new LinearLayout(ctx);
        rows.setOrientation(VERTICAL);
        LinearLayout[] rr = {new LinearLayout(ctx), new LinearLayout(ctx)};
        rows.addView(rr[0]);
        LayoutParams rlp = new LayoutParams(-2, -2);
        rlp.topMargin = Theme.dp(6);
        rows.addView(rr[1], rlp);
        for (int i = 0; i < Eq.NAMES.length; i++) {
            final int idx = i;
            TextView c = Theme.text(ctx, Eq.NAMES[i], 12, Theme.TEXT2, true);
            c.setPadding(Theme.dp(13), Theme.dp(7), Theme.dp(13), Theme.dp(7));
            c.setOnClickListener(v -> applyPreset(idx));
            chips.add(c);
            LayoutParams lp = new LayoutParams(-2, -2);
            lp.rightMargin = Theme.dp(6);
            rr[i % 2].addView(c, lp);
        }
        HorizontalScrollView hs = new HorizontalScrollView(ctx);
        hs.setHorizontalScrollBarEnabled(false);
        hs.addView(rows);
        addView(hs, mt(10));

        // bant kaydırıcıları
        int n = Eq.bandCount();
        levels = Eq.levels(n);
        final short min = Eq.minLevel(), max = Eq.maxLevel();
        LinearLayout bands = new LinearLayout(ctx);
        for (int b = 0; b < n; b++) {
            final int bi = b;
            LinearLayout col = new LinearLayout(ctx);
            col.setOrientation(VERTICAL);
            col.setGravity(Gravity.CENTER_HORIZONTAL);
            TextView db = Theme.text(ctx, "0", 10, Theme.TEXT2, true);
            db.setGravity(Gravity.CENTER);
            col.addView(db, new LayoutParams(-2, -2));
            VSeek vs = new VSeek(ctx);
            vs.setProgress(toProgress(levels[b], min, max));
            vs.setListener(new VSeek.Listener() {
                @Override public void onChange(int p, boolean u) {
                    if (!u || building) return;
                    levels[bi] = fromProgress(p, min, max);
                    showDb(bi);
                    if (!Eq.on()) { Prefs.putFlag("eq_on", true); refreshPower(); }
                    Eq.saveLevels(levels, "Özel");
                    markPreset("Özel");
                }
                @Override public void onStart() { }
                @Override public void onStop(int p) { }
            });
            col.addView(vs, new LayoutParams(Theme.dp(34), Theme.dp(150)));
            float hz = Eq.centerHz(b);
            TextView fl = Theme.text(ctx, hz >= 1000 ? trim(hz / 1000f) + "k" : "" + Math.round(hz), 10, Theme.TEXT3, false);
            fl.setGravity(Gravity.CENTER);
            col.addView(fl, new LayoutParams(-2, -2));
            seeks.add(vs);
            dbLabels.add(db);
            bands.addView(col, new LayoutParams(0, -2, 1f));
            showDb(b);
        }
        addView(bands, mt(8));

        addSlider("Bas güçlendirme", 1000, Eq.bass(), v -> Eq.setBass(v), false);
        addSlider("Sanal surround", 1000, Eq.virt(), v -> Eq.setVirt(v), false);
        addSlider("Ses yükseltme", 2000, Eq.loud(), v -> Eq.setLoud(v), true);

        refreshPower();
        markPreset(Eq.preset());
        building = false;
    }

    private interface IntCb { void run(int v); }

    private void addSlider(String label, int max, int val, IntCb cb, boolean mb) {
        LinearLayout r = new LinearLayout(ctx);
        r.setGravity(Gravity.CENTER_VERTICAL);
        TextView l = Theme.text(ctx, label, 12, Theme.TEXT2, false);
        r.addView(l, new LayoutParams(Theme.dp(112), -2));
        SeekBar sb = new SeekBar(ctx);
        sb.setMax(max);
        sb.setProgress(val);
        extraBars.add(sb);
        sb.setProgressTintList(ColorStateList.valueOf(PlayerUi.RED));
        sb.setThumbTintList(ColorStateList.valueOf(PlayerUi.RED));
        sb.setProgressBackgroundTintList(ColorStateList.valueOf(Theme.SURFACE3));
        TextView v = Theme.text(ctx, fmt(val, max, mb), 11, Theme.TEXT2, true);
        v.setGravity(Gravity.END);
        sb.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar s, int p, boolean u) {
                v.setText(fmt(p, max, mb));
                if (!u || building) return;
                if (!Eq.on()) { Prefs.putFlag("eq_on", true); refreshPower(); }
                cb.run(p);
            }
            @Override public void onStartTrackingTouch(SeekBar s) { }
            @Override public void onStopTrackingTouch(SeekBar s) { }
        });
        r.addView(sb, new LayoutParams(0, Theme.dp(34), 1f));
        r.addView(v, new LayoutParams(Theme.dp(48), -2));
        addView(r, mt(4));
    }

    private static String fmt(int v, int max, boolean mb) {
        return mb ? "+" + String.format(java.util.Locale.US, "%.1f", v / 100f) + " dB" : (v * 100 / max) + "%";
    }

    private void applyPreset(int idx) {
        levels = Eq.presetLevels(idx);
        building = true;
        short min = Eq.minLevel(), max = Eq.maxLevel();
        for (int i = 0; i < seeks.size() && i < levels.length; i++) { seeks.get(i).setProgress(toProgress(levels[i], min, max)); showDb(i); }
        building = false;
        Prefs.putFlag("eq_on", true);
        Eq.saveLevels(levels, Eq.NAMES[idx]);
        int[] ex = Eq.extras(idx);
        if (ex != null) {   // yeni DSP ayarları bas / surround / yükseltmeyi de birlikte getirir
            building = true;
            Eq.setBass(ex[0]); Eq.setVirt(ex[1]); Eq.setLoud(ex[2]);
            for (int k = 0; k < 3 && k < extraBars.size(); k++) extraBars.get(k).setProgress(ex[k]);
            building = false;
        }
        refreshPower();
        markPreset(Eq.NAMES[idx]);
    }

    private void resetAll() {
        applyPreset(0);
        Eq.setBass(0); Eq.setVirt(0); Eq.setLoud(0);
        rebuild();
    }

    private void showDb(int i) {
        float db = levels[i] / 100f;
        dbLabels.get(i).setText((db > 0 ? "+" : "") + trim(db));
    }

    private static String trim(float f) {
        return f == Math.round(f) ? "" + Math.round(f) : String.format(java.util.Locale.US, "%.1f", f);
    }

    private void markPreset(String name) {
        for (int i = 0; i < chips.size(); i++) {
            boolean sel = Eq.NAMES[i].equals(name);
            chips.get(i).setTextColor(sel ? Color_WHITE : Theme.TEXT2);
            chips.get(i).setBackground(Theme.rippleRound(sel ? PlayerUi.RED : Theme.SURFACE3, 16));
        }
    }

    private void refreshPower() {
        boolean on = Eq.on();
        power.setText(on ? "AÇIK" : "KAPALI");
        power.setTextColor(on ? Color_WHITE : Theme.TEXT2);
        power.setBackground(Theme.rippleRound(on ? PlayerUi.RED : Theme.SURFACE3, 16));
    }

    // 0 üst = en yüksek kazanç
    private static int toProgress(short lvl, short min, short max) {
        return (int) (1000f * (max - lvl) / Math.max(1, max - min));
    }

    private static short fromProgress(int p, short min, short max) {
        return (short) Math.round(max - (max - min) * p / 1000f);
    }

    private LayoutParams mt(int dp) {
        LayoutParams lp = new LayoutParams(-1, -2);
        lp.topMargin = Theme.dp(dp);
        return lp;
    }

    private static final int Color_WHITE = 0xFFFFFFFF;
}
