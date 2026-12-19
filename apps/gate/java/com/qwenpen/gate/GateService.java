package com.qwenpen.gate;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.Build;
import android.os.IBinder;

public class GateService extends Service {

    private ScreenReceiver receiver;

    @Override
    public void onCreate() {
        super.onCreate();
        try {
            NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
            String ch = "gate_lock";
            if (Build.VERSION.SDK_INT >= 26) {
                NotificationChannel c = new NotificationChannel(ch, "屏锁", NotificationManager.IMPORTANCE_MIN);
                c.setShowBadge(false);
                c.setSound(null, null);
                nm.createNotificationChannel(c);
            }
            Notification.Builder nb;
            if (Build.VERSION.SDK_INT >= 26) nb = new Notification.Builder(this, ch);
            else nb = new Notification.Builder(this);
            nb.setContentTitle("屏锁已启用")
              .setContentText("每次亮屏都需要密码")
              .setSmallIcon(android.R.drawable.ic_lock_idle_lock)
              .setOngoing(true);
            startForeground(1001, nb.build());
        } catch (Throwable ignored) {}

        receiver = new ScreenReceiver();
        IntentFilter f = new IntentFilter();
        f.addAction(Intent.ACTION_SCREEN_ON);
        f.addAction(Intent.ACTION_USER_PRESENT);
        registerReceiver(receiver, f);
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        return START_STICKY;
    }

    @Override
    public void onDestroy() {
        try { if (receiver != null) unregisterReceiver(receiver); } catch (Throwable ignored) {}
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) { return null; }

    public static class ScreenReceiver extends BroadcastReceiver {
        @Override
        public void onReceive(Context c, Intent i) {
            String a = i.getAction();
            if (Intent.ACTION_SCREEN_ON.equals(a) || Intent.ACTION_USER_PRESENT.equals(a)) {
                try {
                    Intent gi = new Intent(c, GateActivity.class);
                    gi.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS);
                    c.startActivity(gi);
                } catch (Throwable ignored) {}
            }
        }
    }
}