package com.muzikyoneticisi;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.graphics.drawable.Icon;
import android.os.Build;
import android.os.IBinder;

/** Canlı radyo çalarken uygulama kapansa da yayını arka planda tutar. */
public class RadioService extends Service implements RadioPlayer.Listener {
    private static final String CH = "radio";
    private static final int ID = 7712;

    @Override public IBinder onBind(Intent i) { return null; }

    @Override public void onCreate() {
        super.onCreate();
        NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        NotificationChannel ch = new NotificationChannel(CH, "Canlı Radyo", NotificationManager.IMPORTANCE_LOW);
        ch.setShowBadge(false);
        nm.createNotificationChannel(ch);
        RadioPlayer.add(this);
        show();
    }

    @Override public int onStartCommand(Intent i, int flags, int startId) {
        if (i != null) {
            String ac = i.getAction();
            if ("stop".equals(ac)) RadioPlayer.stop();
            else if ("next".equals(ac)) RadioPlayer.next(getApplicationContext());
            else if ("prev".equals(ac)) RadioPlayer.prev(getApplicationContext());
            else if ("toggle".equals(ac)) RadioPlayer.toggle(getApplicationContext());
        }
        show();
        return START_NOT_STICKY;
    }

    @Override public void onRadioChanged() { show(); }

    private void show() {
        Intent open = new Intent(this, MainActivity.class).setFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_NEW_TASK);
        Intent stop = new Intent(this, RadioService.class).setAction("stop");
        String t = RadioPlayer.name().isEmpty() ? "Canlı Radyo" : RadioPlayer.name();
        Notification.Builder nb = new Notification.Builder(this, CH)
                .setSmallIcon(android.R.drawable.ic_media_play)
                .setContentTitle(t)
                .setLargeIcon(RadioPlayer.art())
                .setContentText(RadioPlayer.paused() ? "Duraklatıldı" : RadioPlayer.ready() ? (RadioPlayer.track().isEmpty() ? "Canlı yayın" : RadioPlayer.track()) : (RadioPlayer.error().isEmpty() ? "Bağlanıyor…" : RadioPlayer.error()))
                .setContentIntent(PendingIntent.getActivity(this, 0, open, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT))
                .setOngoing(true).setOnlyAlertOnce(true).setShowWhen(false)
                .addAction(new Notification.Action.Builder(Icon.createWithResource(this, android.R.drawable.ic_media_previous), "Önceki",
                        PendingIntent.getService(this, 11, new Intent(this, RadioService.class).setAction("prev"), PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT)).build())
                .addAction(new Notification.Action.Builder(Icon.createWithResource(this, RadioPlayer.paused() ? android.R.drawable.ic_media_play : android.R.drawable.ic_media_pause), RadioPlayer.paused() ? "Başlat" : "Duraklat",
                        PendingIntent.getService(this, 12, new Intent(this, RadioService.class).setAction("toggle"), PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT)).build())
                .addAction(new Notification.Action.Builder(Icon.createWithResource(this, android.R.drawable.ic_media_next), "Sonraki",
                        PendingIntent.getService(this, 13, new Intent(this, RadioService.class).setAction("next"), PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT)).build())
                .addAction(new Notification.Action.Builder(Icon.createWithResource(this, android.R.drawable.ic_menu_close_clear_cancel), "Durdur",
                        PendingIntent.getService(this, 9, stop, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT)).build());
        Notification n = nb.build();
        if (Build.VERSION.SDK_INT >= 29) startForeground(ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK);
        else startForeground(ID, n);
        if (!RadioPlayer.active()) { stopForeground(true); stopSelf(); }
    }

    @Override public void onDestroy() { RadioPlayer.remove(this); super.onDestroy(); }
}
