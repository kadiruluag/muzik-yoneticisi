package com.muzikyoneticisi;

import android.app.Activity;
import java.util.Arrays;

/** Uyku zamanlayıcısı, çalma hızı, boşluksuz geçiş ve şarkı sözü. */
public final class PlayOptions {
    private PlayOptions() {}

    public static void show(final Activity act) {
        final Player pl = Player.get(act);
        Sheet s = new Sheet(act).title("Çalma seçenekleri");
        final java.io.File cur = pl.current();
        if (cur != null && cur.isFile() && Utils.isTaggable(cur) && act instanceof PlayerUi.Host) s.item(IconView.TAG_EDIT, "Etiketleri düzenle", () -> ((PlayerUi.Host) act).editTags(cur));
        if (cur != null && cur.isFile()) {
            s.item(IconView.SHARE, "Dosyayı paylaş", () -> {
                try {
                    android.content.Intent i = new android.content.Intent(android.content.Intent.ACTION_SEND);
                    i.setType("audio/*");
                    i.putExtra(android.content.Intent.EXTRA_STREAM, ShareProvider.uriFor(cur));
                    i.addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION);
                    act.startActivity(android.content.Intent.createChooser(i, "Paylaş"));
                } catch (Exception e) { Utils.toast(act, "Paylaşılamadı"); }
            });
            if (AudioCut.supports(cur)) s.item(IconView.SCISSORS, "Kırparak paylaş", () ->
                    act.startActivity(new android.content.Intent(act, CutActivity.class).putExtra("path", cur.getAbsolutePath())));
        }
        if (cur != null && cur.isFile()) s.item(IconView.TRASH, "Şarkıyı sil", () ->
                Sheet.confirm(act, "Bu şarkı silinsin mi?", cur.getName() + "\n\nÇöp kutusuna atılır; oradan geri alabilirsin.", "Sil", true, () -> {
                    // önce başka şarkıya geç / dur, sonra dosyayı taşı
                    if (pl.queueSize() > 1) pl.next(false); else pl.stop();
                    final java.io.File bin = FileOps.trashDir();
                    FileOps.run(act, "Çöp kutusuna atılıyor", prog -> {
                        prog.total(1);
                        FileOps.move(cur, bin, prog);
                        Thumbs.get().invalidate(cur);
                        prog.add(1);
                    }, () -> {
                        Utils.toast(act, "Şarkı çöp kutusuna atıldı");
                        if (act instanceof PlayerUi.Host) ((PlayerUi.Host) act).filesChanged();
                    });
                }));
        long left = pl.sleepLeftMs();
        String sleepInfo = pl.sleepAtEnd() ? "Bu şarkı bitince durur" : left > 0 ? (left / 60000 + 1) + " dk sonra durur" : "Kapalı";
        final Runnable back = () -> act.getWindow().getDecorView().post(() -> show(act));
        s.item(IconView.CLOCK, "Uyku zamanlayıcısı: " + sleepInfo, () -> sleep(act, pl, back));
        s.item(IconView.SPEED, "Çalma hızı: " + speedLabel(pl.speed()) + (pl.hasTrack() ? "  (bu şarkı için)" : ""), () -> speed(act, pl, back));
        s.item(IconView.GEAR, "Oynatıcı ve uygulama ayarları", () -> { if (act instanceof PlayerUi.Host) ((PlayerUi.Host) act).openSettings(); });
        s.item(IconView.LYRICS, "Şarkı sözü", () -> Lyrics.show(act, pl, back));
        final boolean cp = Prefs.flag("cover_pulse", true);
        s.item(IconView.PULSE, "Kapak titreşimi: " + (cp ? "Açık" : "Kapalı"), () -> {
            Prefs.putFlag("cover_pulse", !cp);
            BassPulse.refresh();
            back.run();
        });
        final boolean cs = Prefs.flag("cover_show", true);
        s.item(IconView.BASS, "Ara ara müzik gösterisi: " + (cs ? "Açık" : "Kapalı"), () -> {
            Prefs.putFlag("cover_show", !cs);
            back.run();
        });
        final boolean cd = Prefs.flag("cover_drift", true);
        s.item(IconView.PULSE, "Kapak süzülme efekti: " + (cd ? "Açık" : "Kapalı"), () -> {
            Prefs.putFlag("cover_drift", !cd);
            back.run();
        });
        s.item(IconView.BASS, "Kapak bas hassasiyeti: %" + Prefs.geti("bass_sens", 100), () -> {
            final int[] v = {40, 70, 100, 140, 200};
            Sheet.choose(act, "Albüm kapağı bas hassasiyeti", Arrays.asList("%40 (hafif)", "%70", "%100 (normal)", "%140", "%200 (çok sert)"), i -> Prefs.puti("bass_sens", v[i]), back);
        });
        int xs = Prefs.geti("xfade", 0);
        s.item(IconView.CROSSFADE, "Çapraz geçiş: " + (xs == 0 ? "Kapalı" : xs + " sn"), () -> crossfade(act, back));
        final boolean gap = Prefs.flag("gapless", true);
        s.item(IconView.GAPLESS, "Boşluksuz geçiş: " + (gap ? "Açık" : "Kapalı"), () -> {
            Prefs.putFlag("gapless", !gap);
            Utils.toast(act, "Boşluksuz geçiş " + (gap ? "kapalı" : "açık") + " — sonraki şarkıdan itibaren");
        });
        s.show();
    }

    private static String speedLabel(float v) {
        return (v == (int) v ? String.valueOf((int) v) : String.valueOf(v)) + "×";
    }

    private static void sleep(final Activity act, final Player pl, final Runnable back) {
        Sheet.choose(act, "Uyku zamanlayıcısı",
                Arrays.asList("Kapat", "Bu şarkı bitince durdur", "15 dakika", "30 dakika", "45 dakika", "60 dakika", "90 dakika"), i -> {
                    int[] m = {0, -1, 15, 30, 45, 60, 90};
                    if (i == 0) { pl.setSleep(0); Utils.toast(act, "Uyku zamanlayıcısı kapatıldı"); }
                    else if (i == 1) { pl.setSleepAtEnd(true); Utils.toast(act, "Bu şarkı bitince duracak"); }
                    else { pl.setSleep(m[i]); Utils.toast(act, m[i] + " dakika sonra yavaşça kısılıp durur"); }
                }, back);
    }

    private static void speed(final Activity act, final Player pl, final Runnable back) {
        final float[] v = {0.75f, 0.9f, 1f, 1.1f, 1.25f, 1.5f, 2f};
        Sheet.choose(act, "Çalma hızı", Arrays.asList("0.75×", "0.9×", "1× (normal)", "1.1×", "1.25×", "1.5×", "2×"), i -> {
            pl.setSpeed(v[i]);
            Utils.toast(act, "Hız " + speedLabel(v[i]));
        }, back);
    }

    static void crossfade(final Activity act) { crossfade(act, null); }

    static void crossfade(final Activity act, final Runnable back) {
        final int[] v = {0, 2, 3, 4, 5, 6, 8, 10, 12};
        Sheet.choose(act, "Çapraz geçiş süresi", Arrays.asList("Kapalı", "2 saniye", "3 saniye", "4 saniye", "5 saniye", "6 saniye", "8 saniye", "10 saniye", "12 saniye"), i -> {
            Prefs.puti("xfade", v[i]);
            Player.get(act).refreshNext();
            Utils.toast(act, v[i] == 0 ? "Çapraz geçiş kapalı" : "Şarkı sonunda " + v[i] + " sn iç içe geçecek");
        }, back);
    }
}
