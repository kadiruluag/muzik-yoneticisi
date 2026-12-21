package com.muzikyoneticisi;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** Uygulama güncellenince (üzerine kurulunca) sistem süreci kapatır; çalıyorsa müziği kaldığı yerden sürdürür. */
public class UpdateReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context c, Intent i) {
        if (!Intent.ACTION_MY_PACKAGE_REPLACED.equals(i.getAction())) return;
        try {
            Prefs.init(c.getApplicationContext());
            Player.get(c).restore(true);
        } catch (Throwable ignored) { }
    }
}
