package com.mohamed.monotes;

import android.app.AlarmManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

public class Reminder extends BroadcastReceiver {
    private static PendingIntent alarm(Context c, long id) {
        Intent i = new Intent(c, Reminder.class).putExtra("id", id);
        return PendingIntent.getBroadcast(c, (int) id, i,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    static void set(Context c, Store.Note n) {
        AlarmManager a = c.getSystemService(AlarmManager.class);
        a.cancel(alarm(c, n.id));
        if (n.remind > System.currentTimeMillis() && n.deleted == 0) {
            a.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, n.remind, alarm(c, n.id));
        }
    }

    @Override
    public void onReceive(Context c, Intent intent) {
        Store.Note n = Store.get(c, intent.getLongExtra("id", 0));
        if (n == null || n.deleted > 0) return;
        NotificationManager m = c.getSystemService(NotificationManager.class);
        m.createNotificationChannel(new NotificationChannel("remind", "Reminders", NotificationManager.IMPORTANCE_HIGH));
        PendingIntent open = PendingIntent.getActivity(c, (int) n.id,
                new Intent(c, EditorActivity.class).putExtra("id", n.id),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        m.notify((int) n.id, new Notification.Builder(c, "remind").setSmallIcon(R.drawable.ic_stat)
                .setContentTitle(n.heading()).setContentText(n.body).setContentIntent(open)
                .setStyle(new Notification.BigTextStyle().bigText(n.body)).setAutoCancel(true).build());
        n.remind = 0;
        Store.save(c, n);
    }
}
