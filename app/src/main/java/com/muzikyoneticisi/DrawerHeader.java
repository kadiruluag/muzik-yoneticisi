package com.muzikyoneticisi;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.net.Uri;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.util.Calendar;

/** Yan menünün tepesi: kendi fotoğrafın (ya da akan, renk değiştiren degrade), selam veren karşılama. */
final class DrawerHeader extends FrameLayout {
    interface Host { void pickPhoto(); void removePhoto(); }

    private static Bitmap photoCache;
    private static long photoStamp;

    static File file(Context c) { return new File(c.getApplicationContext().getFilesDir(), "drawer_header.jpg"); }
    static boolean has(Context c) { return file(c).exists(); }

    static boolean save(Context c, Uri uri) {
        try {
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inJustDecodeBounds = true;
            try (InputStream in = c.getContentResolver().openInputStream(uri)) { BitmapFactory.decodeStream(in, null, o); }
            int s = 1;
            while (o.outWidth / (s * 2) >= 1400 || o.outHeight / (s * 2) >= 1400) s *= 2;
            o = new BitmapFactory.Options();
            o.inSampleSize = s;
            Bitmap b;
            try (InputStream in = c.getContentResolver().openInputStream(uri)) { b = BitmapFactory.decodeStream(in, null, o); }
            if (b == null) return false;
            try (FileOutputStream out = new FileOutputStream(file(c))) { b.compress(Bitmap.CompressFormat.JPEG, 90, out); }
            b.recycle();
            photoCache = null;
            return true;
        } catch (Exception e) { return false; }
    }

    static void remove(Context c) { file(c).delete(); photoCache = null; }

    private static Bitmap photo(Context c) {
        File f = file(c);
        if (!f.exists()) return null;
        if (photoCache != null && photoStamp == f.lastModified()) return photoCache;
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inSampleSize = 2;
        photoCache = BitmapFactory.decodeFile(f.getAbsolutePath(), o);
        photoStamp = f.lastModified();
        return photoCache;
    }

    // ------------------------------------------------------------------ akan arka plan

    private static final class Flow extends View {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint shine = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path clip = new Path();
        private final Matrix m = new Matrix();
        private final float[] h1 = new float[3], h2 = new float[3];
        private final long t0 = System.nanoTime();
        private Bitmap photo;

        Flow(Context c) {
            super(c);
            Color.colorToHSV(Theme.ACCENT, h1);
            Color.colorToHSV(Theme.ACCENT2, h2);
        }

        void setPhoto(Bitmap b) { photo = b; invalidate(); }

        private int hue(float[] base, float shift, float v) {
            float[] x = {(base[0] + shift + 720f) % 360f, Math.min(1f, base[1] * 1.05f), Math.min(1f, base[2] * v)};
            return Color.HSVToColor(x);
        }

        @Override protected void onDraw(Canvas c) {
            int w = getWidth(), h = getHeight();
            if (w == 0 || h == 0) return;
            float t = (System.nanoTime() - t0) / 1e9f;
            float r = Theme.dp(28);
            clip.reset();
            clip.addRoundRect(new RectF(0, 0, w, h), new float[]{0, 0, 0, 0, r, r, r, r}, Path.Direction.CW);
            c.save();
            c.clipPath(clip);
            float sh = 0f;   // renk akışı kapalı: sabit renk
            if (photo != null) {
                // Ken Burns: fotoğraf yavaşça yaklaşıp kayar
                float sc = Math.max(w / (float) photo.getWidth(), h / (float) photo.getHeight()) * (1.12f + 0.05f * (float) Math.sin(t * 0.2f));
                float dx = (w - photo.getWidth() * sc) / 2f + w * 0.04f * (float) Math.sin(t * 0.27f);
                float dy = (h - photo.getHeight() * sc) / 2f + h * 0.04f * (float) Math.cos(t * 0.23f);
                m.reset();
                m.postScale(sc, sc);
                m.postTranslate(dx, dy);
                c.drawBitmap(photo, m, null);
            }
            // renk değiştiren akan degrade (fotoğraf varsa saydam bir ton katmanı)
            int a1 = hue(h1, sh, 1f), a2 = hue(h2, -sh * 0.8f, 1f), a3 = hue(h1, sh + 70f, 0.95f);
            float span = w * 1.6f;
            float off = 0f;
            LinearGradient lg = new LinearGradient(0, 0, span, span * 0.35f, new int[]{a1, a2, a3}, null, Shader.TileMode.MIRROR);
            m.reset();
            m.setTranslate(-off, 0);
            lg.setLocalMatrix(m);
            if (photo == null) {
                p.setShader(lg);
                p.setAlpha(255);
                c.drawRect(0, 0, w, h, p);
                p.setShader(null);
            }
            // aşağıdan yukarı koyu perde: yazılar okunsun
            if (photo != null) {
                p.setShader(new LinearGradient(0, h * 0.25f, 0, h, 0x00000000, 0xB0000000, Shader.TileMode.CLAMP));
                c.drawRect(0, 0, w, h, p);
                p.setShader(null);
            }
            // süzülen ışık şeridi
            float bx = ((t * 0.18f) % 1.6f - 0.3f) * w;
            LinearGradient sg = new LinearGradient(bx - w * 0.18f, 0, bx + w * 0.18f, h * 0.6f, new int[]{0x00FFFFFF, 0x30FFFFFF, 0x00FFFFFF}, null, Shader.TileMode.CLAMP);
            shine.setShader(sg);
            c.drawRect(0, 0, w, h, shine);
            c.restore();
            if (isShown()) postInvalidateOnAnimation();
        }
    }

    // ------------------------------------------------------------------ üst bölüm

    DrawerHeader(Context c, final Host host) {
        super(c);
        Flow flow = new Flow(c);
        flow.setPhoto(photo(c));
        addView(flow, new FrameLayout.LayoutParams(-1, -1));

        LinearLayout col = new LinearLayout(c);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(Theme.dp(22), Theme.dp(30), Theme.dp(22), Theme.dp(22));

        LinearLayout top = new LinearLayout(c);
        top.setGravity(Gravity.CENTER_VERTICAL);
        FrameLayout logo = new FrameLayout(c);
        logo.setBackground(Theme.rounded(0x33FFFFFF, 14));
        logo.addView(new IconView(c, IconView.NOTE, Color.WHITE), new FrameLayout.LayoutParams(Theme.dp(24), Theme.dp(24), Gravity.CENTER));
        top.addView(logo, new LinearLayout.LayoutParams(Theme.dp(44), Theme.dp(44)));
        View sp = new View(c);
        top.addView(sp, new LinearLayout.LayoutParams(0, 1, 1f));
        FrameLayout cam = new FrameLayout(c);
        cam.setBackground(Theme.ripple(Theme.rounded(0x33FFFFFF, 18), 18));
        cam.addView(new IconView(c, IconView.IMAGE, Color.WHITE), new FrameLayout.LayoutParams(Theme.dp(20), Theme.dp(20), Gravity.CENTER));
        cam.setOnClickListener(v -> {
            Sheet s = new Sheet(c).title("Menü fotoğrafı");
            s.item(IconView.IMAGE, has(c) ? "Başka fotoğraf seç" : "Fotoğraf seç", host::pickPhoto);
            if (has(c)) s.item(IconView.TRASH, "Fotoğrafı kaldır (akan renkler)", host::removePhoto);
            s.show();
        });
        top.addView(cam, new LinearLayout.LayoutParams(Theme.dp(36), Theme.dp(36)));
        col.addView(top, new LinearLayout.LayoutParams(-1, -2));

        // selam
        LinearLayout hi = new LinearLayout(c);
        hi.setGravity(Gravity.CENTER_VERTICAL);
        final TextView hand = new TextView(c);
        hand.setText("\uD83D\uDC4B");
        hand.setTextSize(20);
        hi.addView(hand, new LinearLayout.LayoutParams(-2, -2));
        final TextView gr = Theme.text(c, greeting(), 14, 0xE6FFFFFF, true);
        LinearLayout.LayoutParams gl = new LinearLayout.LayoutParams(-2, -2);
        gl.leftMargin = Theme.dp(8);
        hi.addView(gr, gl);
        LinearLayout.LayoutParams hl = new LinearLayout.LayoutParams(-1, -2);
        hl.topMargin = Theme.dp(14);
        col.addView(hi, hl);

        final TextView t = Theme.text(c, "Müzik Yöneticisi", 22, Color.WHITE, true);
        t.setShadowLayer(Theme.dp(4), 0, Theme.dp(1), 0x66000000);
        final TextView st = Theme.text(c, "Arşivle · etiketle · çal", 12.5f, 0xDDFFFFFF, false);
        st.setShadowLayer(Theme.dp(3), 0, Theme.dp(1), 0x66000000);
        LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(-2, -2);
        tl.topMargin = Theme.dp(2);
        col.addView(t, tl);
        col.addView(st, new LinearLayout.LayoutParams(-2, -2));
        addView(col, new FrameLayout.LayoutParams(-1, -2));

        // açılış hareketi: yazılar soldan süzülür, el sallar
        final View[] seq = {hi, t, st};
        for (int i = 0; i < seq.length; i++) {
            seq[i].setAlpha(0f);
            seq[i].setTranslationX(-Theme.dp(26));
        }
        post(() -> {
            for (int i = 0; i < seq.length; i++)
                seq[i].animate().alpha(1f).translationX(0f).setStartDelay(120L + i * 90L).setDuration(Anim.dur(420))
                        .setInterpolator(new android.view.animation.DecelerateInterpolator(1.6f)).start();
            hand.setPivotX(hand.getWidth() * 0.7f);
            hand.setPivotY(hand.getHeight() * 0.9f);
            android.animation.ObjectAnimator wave = android.animation.ObjectAnimator.ofFloat(hand, View.ROTATION, 0f, 24f, -12f, 22f, -8f, 16f, 0f);
            wave.setStartDelay(450);
            wave.setDuration(Anim.dur(1100));
            wave.start();
        });
    }

    private static String greeting() {
        int h = Calendar.getInstance().get(Calendar.HOUR_OF_DAY);
        if (h >= 5 && h < 11) return "Günaydın";
        if (h >= 11 && h < 17) return "İyi günler";
        if (h >= 17 && h < 22) return "İyi akşamlar";
        return "İyi geceler";
    }
}
