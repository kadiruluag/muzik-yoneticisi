package com.muzikyoneticisi;

import android.media.MediaMetadataRetriever;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

/** Dosya adı kalıpları: {artist} - {title} gibi. */
public final class Patterns {
    private Patterns() {}

    public static final String[][] PRESETS = {
            {"Sanatçı - Başlık", "{artist} - {title}"},
            {"01 Sanatçı - Başlık", "{track} {artist} - {title}"},
            {"01 - Başlık", "{track} - {title}"},
            {"Sanatçı/Albüm/01 - Başlık", "{artist}/{album}/{track} - {title}"},
            {"Albüm/01 - Sanatçı - Başlık", "{album}/{track} - {artist} - {title}"},
            {"Tür/Sanatçı - Başlık", "{genre}/{artist} - {title}"},
    };

    /** MP3 için ID3, diğerleri için sistem okuyucusundan etiket. */
    public static Id3.Tag tagOf(File f) {
        if (Aiff.is(f)) { try { return Aiff.read(f).tag; } catch (Exception ignored) { } }
        if (Utils.isTaggable(f)) {
            try { return Id3.readAny(f); } catch (Exception ignored) { }
        }
        Id3.Tag t = new Id3.Tag();
        MediaMetadataRetriever r = new MediaMetadataRetriever();
        try {
            r.setDataSource(f.getAbsolutePath());
            t.title = nz(r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE));
            t.artist = nz(r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST));
            t.album = nz(r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUM));
            t.albumArtist = nz(r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUMARTIST));
            t.genre = nz(r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_GENRE));
            t.track = nz(r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_CD_TRACK_NUMBER));
            t.date = nz(r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_YEAR));
        } catch (Throwable ignored) {
        } finally {
            try { r.release(); } catch (Throwable ignored) { }
        }
        return t;
    }

    private static String nz(String s) { return s == null ? "" : Id3.fixMojibake(s.trim()); }

    /** Kalıbı uygular; "/" alt klasör demektir. Sonuç uzantısızdır. */
    public static String apply(String pattern, Id3.Tag t, File f, int index) {
        String base = Utils.baseName(f.getName());
        int tn = t.trackNo();
        String track = tn > 0 ? String.format("%02d", tn) : "";
        String out = pattern
                .replace("{artist}", seg(t.artist))
                .replace("{title}", seg(t.title.isEmpty() ? base : t.title))
                .replace("{album}", seg(t.album))
                .replace("{albumartist}", seg(t.albumArtist.isEmpty() ? t.artist : t.albumArtist))
                .replace("{track}", track)
                .replace("{disc}", seg(t.disc))
                .replace("{year}", seg(t.year()))
                .replace("{genre}", seg(t.genre))
                .replace("{label}", seg(t.publisher))
                .replace("{bpm}", seg(t.bpm))
                .replace("{key}", seg(t.key))
                .replace("{name}", seg(base))
                .replace("{n}", String.format("%02d", index + 1));
        String[] parts = out.split("/");
        List<String> segs = new ArrayList<>();
        for (String p : parts) {
            String c = cleanSeg(p);
            if (!c.isEmpty()) segs.add(c);
        }
        if (segs.isEmpty()) return base;
        return String.join("/", segs);
    }

    private static String seg(String s) {
        if (s == null) return "";
        return s.replace("/", "-").replace("\\", "-");
    }

    private static String cleanSeg(String s) {
        String r = s.replaceAll("\\(\\s*\\)|\\[\\s*\\]", "");
        r = Utils.safeName(r);
        r = r.replaceAll("(\\s*-\\s*){2,}", " - ");
        r = r.replaceAll("^[\\s\\-_.]+|[\\s\\-_.]+$", "");
        return r.trim();
    }

    /** Hedef dosyayı hesaplar (aynı klasör temel alınır). */
    public static File target(File src, String pattern, Id3.Tag t, int index) {
        String rel = apply(pattern, t, src, index);
        String ext = Utils.ext(src.getName());
        File parent = src.getParentFile();
        String[] segs = rel.split("/");
        File d = parent;
        for (int i = 0; i < segs.length - 1; i++) d = new File(d, segs[i]);
        String name = segs[segs.length - 1] + (ext.isEmpty() ? "" : "." + ext);
        return new File(d, name);
    }
}
