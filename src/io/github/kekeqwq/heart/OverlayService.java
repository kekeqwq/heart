// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.kekeqwq.heart;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.Intent;
import android.os.Build;
import android.os.IBinder;
import android.widget.Toast;

/** Keep-alive + re-inject. The heart itself is drawn by uid-0 RootDaemon. */
public class OverlayService extends Service {

    @Override
    public void onCreate() {
        super.onCreate();
        foreground();
    }

    @Override
    public int onStartCommand(Intent i, int flags, int id) {
        foreground();
        String hint = i != null ? i.getStringExtra("hint") : null;
        if (hint != null && hint.length() > 0) {
            try {
                Toast.makeText(getApplicationContext(), hint, Toast.LENGTH_SHORT).show();
            } catch (Throwable ignored) { }
            return START_STICKY;
        }
        kick();
        return START_STICKY;
    }

    @Override
    public IBinder onBind(Intent i) { return null; }

    private void kick() {
        final String apk = getPackageCodePath();
        new Thread(new Runnable() {
            public void run() { Root.inject(apk); }
        }, "heart-root").start();
    }

    private void foreground() {
        try {
            String id = "n";
            NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
            if (Build.VERSION.SDK_INT >= 26 && nm != null) {
                NotificationChannel ch = new NotificationChannel(id, "Heart",
                        NotificationManager.IMPORTANCE_LOW);
                ch.setShowBadge(false);
                ch.enableLights(false);
                ch.enableVibration(false);
                ch.setSound(null, null);
                nm.createNotificationChannel(ch);
            }
            Notification.Builder b;
            if (Build.VERSION.SDK_INT >= 26) b = new Notification.Builder(this, id);
            else b = new Notification.Builder(this);
            b.setContentTitle("Heart")
                    .setSmallIcon(android.R.drawable.ic_dialog_info)
                    .setOngoing(true)
                    .setPriority(Notification.PRIORITY_LOW);
            startForeground(1, b.build());
        } catch (Throwable t) {
            try {
                Notification n = new Notification();
                n.icon = android.R.drawable.ic_dialog_info;
                startForeground(1, n);
            } catch (Throwable ignored) { }
        }
    }
}
