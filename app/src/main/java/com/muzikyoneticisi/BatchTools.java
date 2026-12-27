package com.muzikyoneticisi;

import android.app.Activity;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.view.Gravity;
import android.view.View;
import android.widget.CheckBox;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

/** Toplu işlemler: yeniden adlandır / klasörle, toplu etiket yaz. */
public final class BatchTools {
    private BatchTools() {}

    // ------------------------------------------------------------ yeniden adlandır

    public static void renameDialog(Activity act, List<File> input, Runnable onDone) {
        final List<File> files = new ArrayList<>();
        for (File f : input) if (f.isFile()) files.add(f);
        if (files.isEmpty()) { Utils.toast(act, "Dosya seçilmedi"); return; }
        Sheet s = new Sheet(act).title("Toplu yeniden adlandır / klasörle");
        s.message(files.size() + " dosya. Etiketlerden ad üretir; “/” kullanırsan alt klasörlere dağıtır.");
        final Field pat = new Field(act, "Kalıp", false, null);
        pat.set(Prefs.get("name_pattern", "{artist} - {title}"));
        LinearLayout.LayoutParams fp = new LinearLayout.LayoutParams(-1, -2);
        fp.topMargin = Theme.dp(8);
        s.add(pat, fp);

        HorizontalScrollView hs = new HorizontalScrollView(act);
        hs.setHorizontalScrollBarEnabled(false);
        LinearLayout row = new LinearLayout(act);
        for (String[] p : Patterns.PRESETS) {
            TextView c = Theme.text(act, p[0], 12, Theme.TEXT2, true);
            c.setPadding(Theme.dp(12), Theme.dp(8), Theme.dp(12), Theme.dp(8));
            c.setBackground(Theme.rippleRound(Theme.SURFACE3, 16));
            c.setOnClickListener(v -> pat.set(p[1]));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
            lp.rightMargin = Theme.dp(6);
            row.addView(c, lp);
        }
        hs.addView(row);
        LinearLayout.LayoutParams hp = new LinearLayout.LayoutParams(-1, -2);
        hp.topMargin = Theme.dp(10);
        s.add(hs, hp);

        TextView help = Theme.text(act, "{artist} {title} {album} {albumartist} {track} {disc} {year} {genre} {label} {bpm} {key} {name} {n}", 11, Theme.TEXT3, false);
        help.setLineSpacing(Theme.dp(2), 1f);
        LinearLayout.LayoutParams hl = new LinearLayout.LayoutParams(-1, -2);
        hl.topMargin = Theme.dp(8);
        s.add(help, hl);

        final TextView preview = Theme.text(act, "", 12, Theme.TEXT2, false);
        preview.setLineSpacing(Theme.dp(3), 1f);
        preview.setBackground(Theme.rounded(Theme.SURFACE2, 12));
        preview.setPadding(Theme.dp(12), Theme.dp(10), Theme.dp(12), Theme.dp(10));
        LinearLayout.LayoutParams pp = new LinearLayout.LayoutParams(-1, -2);
        pp.topMargin = Theme.dp(10);
        s.add(preview, pp);

        final int n = Math.min(5, files.size());
        final List<Id3.Tag> tags = new ArrayList<>();
        for (int i = 0; i < n; i++) tags.add(Patterns.tagOf(files.get(i)));
        Runnable upd = () -> {
            StringBuilder sb = new StringBuilder("Önizleme:");
            String p = pat.text().trim();
            for (int i = 0; i < n; i++) {
                File t = Patterns.target(files.get(i), p, tags.get(i), i);
                String rel = t.getAbsolutePath().substring(files.get(i).getParentFile().getAbsolutePath().length() + 1);
                sb.append("\n").append(files.get(i).getName()).append("\n   →  ").append(rel);
            }
            if (files.size() > n) sb.append("\n… ve ").append(files.size() - n).append(" dosya daha");
            preview.setText(sb.toString());
        };
        pat.onChange(upd);
        upd.run();

        s.button("Vazgeç", false, null);
        s.button("Uygula", true, () -> {
            final String p = pat.text().trim();
            if (p.isEmpty()) return;
            Prefs.put("name_pattern", p);
            final int[] counts = {0, 0};
            FileOps.run(act, "Dosyalar yeniden adlandırılıyor", prog -> {
                prog.total(files.size());
                for (int i = 0; i < files.size(); i++) {
                    if (prog.cancelled()) break;
                    File f = files.get(i);
                    prog.text(f.getName());
                    try {
                        Id3.Tag t = Patterns.tagOf(f);
                        File target = Patterns.target(f, p, t, i);
                        if (!target.equals(f)) {
                            File dir = target.getParentFile();
                            if (!dir.isDirectory() && !dir.mkdirs()) throw new java.io.IOException("klasör açılamadı");
                            File dst = Utils.uniqueFileFor(f, dir, target.getName());
                            if (!Utils.renameFile(f, dst)) {
                                FileOps.copy(f, dir, prog);
                                f.delete();
                            } else {
                                prog.touch(dst);
                            }
                            prog.touch(f);
                            counts[0]++;
                        }
                    } catch (Exception e) {
                        counts[1]++;
                    }
                    prog.add(1);
                }
            }, () -> {
                Utils.toastLong(act, counts[0] + " dosya yeniden adlandırıldı" + (counts[1] > 0 ? ", " + counts[1] + " hata" : ""));
                if (onDone != null) onDone.run();
            });
        });
        s.show();
    }

    // ------------------------------------------------------------ toplu etiket

    private static CheckBox box(Activity a, String s, boolean on) {
        CheckBox cb = new CheckBox(a);
        cb.setText(s);
        cb.setTextColor(Theme.TEXT);
        cb.setTextSize(14);
        cb.setChecked(on);
        cb.setButtonTintList(ColorStateList.valueOf(Theme.ACCENT));
        cb.setPadding(Theme.dp(8), Theme.dp(2), 0, Theme.dp(2));
        return cb;
    }

    public static void tagDialog(Activity act, List<File> input, Runnable onDone) {
        final List<File> files = new ArrayList<>();
        for (File f : input) if (f.isFile() && Utils.isTaggable(f)) files.add(f);
        if (files.isEmpty()) { Utils.toast(act, "Seçimde MP3 dosyası yok"); return; }
        Sheet s = new Sheet(act).title("Toplu etiket düzenle");
        s.message(files.size() + " MP3. Boş bıraktığın alanlar değiştirilmez.");
        String[] genres = TagEditorActivity.EXTRA_GENRES;
        final Field fArtist = new Field(act, "Sanatçı", false, null);
        final Field fAlbum = new Field(act, "Albüm / EP", false, null);
        final Field fAA = new Field(act, "Albüm sanatçısı", false, null);
        final Field fDate = new Field(act, "Yıl / Tarih", false, null);
        final Field fGenre = new Field(act, "Tür", false, genres);
        final Field fLabel = new Field(act, "Yayıncı (label)", false, null);
        final Field fComposer = new Field(act, "Besteci", false, null);
        final Field fComment = new Field(act, "Yorum", false, null);
        Field[] all = {fArtist, fAlbum, fAA, fDate, fGenre, fLabel, fComposer, fComment};
        for (Field f : all) {
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
            lp.topMargin = Theme.dp(10);
            s.add(f, lp);
        }
        final CheckBox cbTrack = box(act, "Parça numaralarını sırayla yaz (1/" + files.size() + ")", false);
        final CheckBox cbName = box(act, "Boş başlık / sanatçıyı dosya adından doldur", false);
        final CheckBox cbTr = box(act, "Türkçe karakterleri onar", false);
        final CheckBox cbCase = box(act, "Başlık, sanatçı, albümü Başlık Düzeni yap", false);
        LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(-1, -2);
        cl.topMargin = Theme.dp(12);
        s.add(cbTrack, cl);
        s.add(cbName);
        s.add(cbTr);
        s.add(cbCase);

        final Object[][] cover = {null};
        final TextView coverBtn = Theme.text(act, "Hepsine aynı kapağı ekle (internetten)", 13, Theme.TEXT2, true);
        coverBtn.setGravity(Gravity.CENTER);
        coverBtn.setPadding(Theme.dp(14), Theme.dp(11), Theme.dp(14), Theme.dp(11));
        coverBtn.setBackground(Theme.rippleRound(Theme.SURFACE3, 14));
        coverBtn.setOnClickListener(v -> new OnlineSearchDialog(act, "", true, (r, c) -> {
            cover[0] = c;
            coverBtn.setText("Kapak seçildi ✓  " + CoverUtil.describe((byte[]) c[0]));
            coverBtn.setTextColor(Theme.OK);
        }).show());
        LinearLayout.LayoutParams cbl = new LinearLayout.LayoutParams(-1, -2);
        cbl.topMargin = Theme.dp(10);
        s.add(coverBtn, cbl);

        s.button("Vazgeç", false, null);
        s.button("Uygula", true, () -> {
            final String vArtist = fArtist.text().trim(), vAlbum = fAlbum.text().trim(), vAA = fAA.text().trim(),
                    vDate = fDate.text().trim(), vGenre = fGenre.text().trim(), vLabel = fLabel.text().trim(),
                    vComposer = fComposer.text().trim(), vComment = fComment.text().trim();
            final boolean track = cbTrack.isChecked(), name = cbName.isChecked(), tr = cbTr.isChecked(), cs = cbCase.isChecked();
            final Object[] cov = cover[0];
            final int[] cnt = {0, 0};
            FileOps.run(act, "Etiketler yazılıyor", prog -> {
                prog.total(files.size());
                for (int i = 0; i < files.size(); i++) {
                    if (prog.cancelled()) break;
                    File f = files.get(i);
                    prog.text(f.getName());
                    try {
                        Id3.Tag t = Id3.readAny(f);
                        if (name) {
                            String[] p = TextFix.parseFileName(Utils.baseName(f.getName()));
                            if (t.title.isEmpty()) t.title = p[2];
                            if (t.artist.isEmpty() && !p[1].isEmpty()) t.artist = p[1];
                            if (t.track.isEmpty() && !p[0].isEmpty() && !track) t.track = p[0];
                        }
                        if (!vArtist.isEmpty()) t.artist = vArtist;
                        if (!vAlbum.isEmpty()) t.album = vAlbum;
                        if (!vAA.isEmpty()) t.albumArtist = vAA;
                        if (!vDate.isEmpty()) t.date = vDate;
                        if (!vGenre.isEmpty()) t.genre = vGenre;
                        if (!vLabel.isEmpty()) t.publisher = vLabel;
                        if (!vComposer.isEmpty()) t.composer = vComposer;
                        if (!vComment.isEmpty()) t.comment = vComment;
                        if (track) t.track = (i + 1) + "/" + files.size();
                        if (tr) {
                            t.title = TextFix.fixTurkish(t.title);
                            t.artist = TextFix.fixTurkish(t.artist);
                            t.album = TextFix.fixTurkish(t.album);
                            t.albumArtist = TextFix.fixTurkish(t.albumArtist);
                            t.genre = TextFix.fixTurkish(t.genre);
                            t.publisher = TextFix.fixTurkish(t.publisher);
                            t.comment = TextFix.fixTurkish(t.comment);
                        }
                        if (cs) {
                            t.title = TextFix.titleCase(t.title);
                            t.artist = TextFix.titleCase(t.artist);
                            t.album = TextFix.titleCase(t.album);
                        }
                        if (cov != null) {
                            t.cover = (byte[]) cov[0];
                            t.coverMime = (String) cov[1];
                        }
                        Id3.writeAny(f, t, true);
                        prog.touch(f);
                        Thumbs.get().invalidate(f);
                        cnt[0]++;
                    } catch (Exception e) {
                        cnt[1]++;
                    }
                    prog.add(1);
                }
            }, () -> {
                Utils.toastLong(act, cnt[0] + " dosyanın etiketi güncellendi" + (cnt[1] > 0 ? ", " + cnt[1] + " hata" : ""));
                if (onDone != null) onDone.run();
            });
        });
        s.show();
    }
}
