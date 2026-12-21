package com.muzikyoneticisi;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.TextView;
import java.io.File;

/** Çöp kutusundaki dosya sayısı ve boyutunu yukarı-aşağı kayan metinle kısa aralıklarla dönüşümlü gösterir. */
public class TrashTicker extends FrameLayout {
    private final TextView[] tv = new TextView[2];
    private final Handler h = new Handler(Looper.getMainLooper());
    private String[] texts = {"…"};
    private int idx = 0, front = 0;
    private boolean running;

    private final Runnable tick = new Runnable() {
        @Override public void run() {
            if (!running) return;
            if (isShown() && texts.length > 1) swap();
            h.postDelayed(this, 2200);
        }
    };

    public TrashTicker(Context c, File dir) {
        super(c);
        for (int i = 0; i < 2; i++) {
            tv[i] = Theme.text(c, "", 13, Theme.ACCENT, true);
            tv[i].setGravity(Gravity.CENTER_VERTICAL | Gravity.END);
            tv[i].setSingleLine(true);
            addView(tv[i], new FrameLayout.LayoutParams(-2, -1, Gravity.END));
        }
        tv[0].setText(texts[0]);
        tv[1].setAlpha(0f);
        setClipChildren(true);
        new Thread(() -> {
            final long[] r = new long[2];
            scan(dir, r);
            h.post(() -> {
                if (r[0] == 0) texts = new String[]{"Boş"};
                else texts = new String[]{r[0] + " dosya", Utils.size(r[1])};
                idx = 0;
                tv[front].setText(texts[0]);
            });
        }).start();
    }

    private static void scan(File f, long[] r) {
        File[] l = f.listFiles();
        if (l == null) return;
        for (File x : l) {
            if (x.isDirectory()) scan(x, r); else { r[0]++; r[1] += x.length(); }
        }
    }

    private void swap() {
        final TextView out = tv[front], in = tv[1 - front];
        idx = (idx + 1) % texts.length;
        in.setText(texts[idx]);
        float d = Theme.dp(18);
        // dönüşümlü olarak yukarı / aşağı kayar
        float dir = idx % 2 == 0 ? -1f : 1f;
        in.setTranslationY(-dir * d);
        in.setAlpha(0f);
        in.animate().translationY(0).alpha(1f).setDuration(Anim.style() == 0 ? 0 : Anim.dur(380)).start();
        out.animate().translationY(dir * d).alpha(0f).setDuration(Anim.style() == 0 ? 0 : Anim.dur(380)).start();
        front = 1 - front;
    }

    @Override protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        running = true;
        h.postDelayed(tick, 1600);
    }

    @Override protected void onDetachedFromWindow() {
        running = false;
        h.removeCallbacks(tick);
        super.onDetachedFromWindow();
    }
}
