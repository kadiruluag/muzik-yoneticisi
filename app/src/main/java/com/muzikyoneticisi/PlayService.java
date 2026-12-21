package com.muzikyoneticisi;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.graphics.Bitmap;
import android.graphics.drawable.Icon;
import android.media.MediaMetadata;
import android.media.session.MediaSession;
import android.media.session.PlaybackState;
import android.os.Build;
import android.os.IBinder;

import java.io.File;

/** Sistem çaları gibi: bildirim, kilit ekranı ve Bluetooth/kulaklık tuşlarıyla kontrol. */
public class PlayService extends Service implements Player.Listener {
    private static final String CH = "calar";
    private static final int ID = 7;

    private MediaSession ms;
    private Player pl;
    private String metaPath = "";
    private String title = "", artist = "", album = "";
    private Bitmap cover;

    @Override public IBinder onBind(Intent i) { return null; }

    @Override
    public void onCreate() {
        super.onCreate();
        pl = Player.get(this);
        NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        NotificationChannel ch = new NotificationChannel(CH, "Müzik çalar", NotificationManager.IMPORTANCE_LOW);
        ch.setShowBadge(false);
        ch.setLockscreenVisibility(Notification.VISIBILITY_PUBLIC);
        nm.createNotificationChannel(ch);

        ms = new MediaSession(this, "MuzikYoneticisi");
        ms.setCallback(new MediaSession.Callback() {
            @Override public void onPlay() { pl.resume(); }
            @Override public void onPause() { pl.pause(); }
            @Override public void onSkipToNext() { pl.next(false); }
            @Override public void onSkipToPrevious() { pl.prev(); }
            @Override public void onSeekTo(long pos) { pl.seekTo((int) pos); }
            @Override public void onFastForward() { pl.seekBy(10000); }
            @Override public void onRewind() { pl.seekBy(-10000); }
            @Override public void onStop() { pl.stop(); }
        });
        ms.setActive(true);
        pl.addListener(this);
    }

    @Override
    public int onStartCommand(Intent i, int flags, int startId) {
        String a = i == null ? null : i.getAction();
        if (a != null) {
            switch (a) {
                case "prev": pl.prev(); break;
                case "next": pl.next(false); break;
                case "toggle": pl.toggle(); break;
                case "stop": pl.stop(); break;
            }
        }
        update();
        return START_STICKY;
    }

    @Override public void onPlayerChanged() { update(); }

    /** Uygulama son uygulamalardan kaydırılsa da çalma sürsün. */
    @Override public void onTaskRemoved(Intent rootIntent) { /* bilerek bir şey yapma */ }

    private void update() {
        File f = pl.current();
        if (f == null) {
            stopForeground(true);
            stopSelf();
            return;
        }
        String path = f.getAbsolutePath();
        if (!path.equals(metaPath)) {
            metaPath = path;
            title = f.getName();
            artist = "";
            album = "";
            cover = null;
            Thumbs.get().loadAudio(f, (m, b) -> {
                if (!path.equals(metaPath)) return;
                if (!m.title.isEmpty()) title = m.title;
                artist = m.artist;
                album = m.album;
                cover = m.cover;
                update();
            });
        }
        boolean playing = pl.isPlaying();
        int dur = pl.dur();

        MediaMetadata.Builder mb = new MediaMetadata.Builder()
                .putString(MediaMetadata.METADATA_KEY_TITLE, title)
                .putString(MediaMetadata.METADATA_KEY_ARTIST, artist)
                .putString(MediaMetadata.METADATA_KEY_ALBUM, album)
                .putLong(MediaMetadata.METADATA_KEY_DURATION, dur);
        if (cover != null) mb.putBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART, cover);
        ms.setMetadata(mb.build());
        ms.setPlaybackState(new PlaybackState.Builder()
                .setActions(PlaybackState.ACTION_PLAY | PlaybackState.ACTION_PAUSE | PlaybackState.ACTION_PLAY_PAUSE
                        | PlaybackState.ACTION_SKIP_TO_NEXT | PlaybackState.ACTION_SKIP_TO_PREVIOUS
                        | PlaybackState.ACTION_SEEK_TO | PlaybackState.ACTION_FAST_FORWARD
                        | PlaybackState.ACTION_REWIND | PlaybackState.ACTION_STOP)
                .setState(!pl.isPrepared() ? PlaybackState.STATE_BUFFERING
                                : (playing ? PlaybackState.STATE_PLAYING : PlaybackState.STATE_PAUSED),
                        pl.pos(), 1f)
                .build());

        Intent open = new Intent(this, MainActivity.class).setFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_NEW_TASK);
        Notification.Builder nb = new Notification.Builder(this, CH)
                .setSmallIcon(android.R.drawable.ic_media_play)
                .setContentTitle(title)
                .setContentText(artist.isEmpty() ? "Müzik Yöneticisi" : artist)
                .setSubText(album.isEmpty() ? null : album)
                .setContentIntent(PendingIntent.getActivity(this, 0, open, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT))
                .setVisibility(Notification.VISIBILITY_PUBLIC)
                .setOnlyAlertOnce(true)
                .setShowWhen(false)
                .setOngoing(playing)
                .addAction(act(android.R.drawable.ic_media_previous, "Önceki", "prev", 1))
                .addAction(act(playing ? android.R.drawable.ic_media_pause : android.R.drawable.ic_media_play,
                        playing ? "Duraklat" : "Oynat", "toggle", 2))
                .addAction(act(android.R.drawable.ic_media_next, "Sonraki", "next", 3))
                .addAction(act(android.R.drawable.ic_menu_close_clear_cancel, "Kapat", "stop", 4))
                .setStyle(new Notification.MediaStyle()
                        .setMediaSession(ms.getSessionToken())
                        .setShowActionsInCompactView(0, 1, 2));
        if (cover != null) nb.setLargeIcon(cover);
        Notification n = nb.build();
        if (Build.VERSION.SDK_INT >= 29) startForeground(ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK);
        else startForeground(ID, n);
    }

    private Notification.Action act(int icon, String label, String action, int code) {
        Intent i = new Intent(this, PlayService.class).setAction(action);
        PendingIntent pi = PendingIntent.getService(this, code, i, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        return new Notification.Action.Builder(Icon.createWithResource(this, icon), label, pi).build();
    }

    @Override
    public void onDestroy() {
        pl.removeListener(this);
        try { ms.setActive(false); ms.release(); } catch (Exception ignored) { }
        super.onDestroy();
    }
}
