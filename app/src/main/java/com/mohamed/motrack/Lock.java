package com.mohamed.motrack;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.provider.Settings;

/** Lock screen switch and the ongoing notification. */
final class Lock {
    static final int NOTIFICATION = 5;

    static boolean enabled(Context c) {
        return c.getSharedPreferences("motrack", Context.MODE_PRIVATE).getBoolean("lock", false);
    }

    static void set(Context c, boolean on) {
        c.getSharedPreferences("motrack", Context.MODE_PRIVATE).edit().putBoolean("lock", on).apply();
        if (on) refresh(c);
        else {
            c.stopService(new Intent(c, LockService.class));
            refresh(c);
        }
    }

    static Notification notification(Context c) {
        NotificationManager m = c.getSystemService(NotificationManager.class);
        m.createNotificationChannel(new NotificationChannel("now", "Running timer", NotificationManager.IMPORTANCE_LOW));
        Notification.Builder b = new Notification.Builder(c, "now")
                .setSmallIcon(R.drawable.ic_stat)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setContentIntent(PendingIntent.getActivity(c, 0, new Intent(c, MainActivity.class),
                        PendingIntent.FLAG_IMMUTABLE));
        Db.Rec r = Db.get(c).running();
        String title = "Nothing is being timed";
        if (r != null) {
            for (Db.Act a : Db.get(c).acts(true)) if (a.id == r.act) title = a.emoji + " " + a.name;
            b.setWhen(r.start).setShowWhen(true).setUsesChronometer(true);
            b.addAction(new Notification.Action.Builder(null, "Stop", PendingIntent.getBroadcast(c, 1,
                    new Intent(c, Receiver.class).setAction("stop"), PendingIntent.FLAG_IMMUTABLE)).build());
        }
        b.addAction(new Notification.Action.Builder(null, "Record", PendingIntent.getActivity(c, 2,
                new Intent(c, LockActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                PendingIntent.FLAG_IMMUTABLE)).build());
        return b.setContentTitle(title).build();
    }

    /** Call after every change. */
    static void refresh(Context c) {
        NotificationManager m = c.getSystemService(NotificationManager.class);
        if (enabled(c) && Settings.canDrawOverlays(c)) {
            try {
                c.startForegroundService(new Intent(c, LockService.class));
            } catch (RuntimeException ignored) {
            }
        } else if (Db.get(c).running() != null) {
            m.notify(NOTIFICATION, notification(c));
        } else {
            m.cancel(NOTIFICATION);
        }
    }
}
