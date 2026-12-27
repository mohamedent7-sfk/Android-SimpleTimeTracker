package com.example.util.simpletimetracker.ui.unlock

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.media.AudioManager
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.example.util.simpletimetracker.R

/** Stays alive to notice when the phone is unlocked and then shows the quick record screen. */
class UnlockService : Service() {

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (!Settings.canDrawOverlays(context)) return
            when (intent.action) {
                // Get the screen ready while it is off, so it is already there on the lock screen.
                Intent.ACTION_SCREEN_OFF -> {
                    if (getSystemService(AudioManager::class.java).mode != AudioManager.MODE_NORMAL) return
                    UnlockActivity.dismissed = false
                }
                // For phones that do not let apps draw over the lock screen.
                Intent.ACTION_USER_PRESENT -> if (UnlockActivity.dismissed) return
                else -> return
            }
            runCatching {
                context.startActivity(
                    Intent(context, UnlockActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                )
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        ContextCompat.registerReceiver(
            this,
            receiver,
            IntentFilter(Intent.ACTION_USER_PRESENT).apply { addAction(Intent.ACTION_SCREEN_OFF) },
            // Sent by the system lock screen; a protected broadcast, so other apps cannot fake it.
            ContextCompat.RECEIVER_EXPORTED,
        )
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
        } else {
            0
        }
        ServiceCompat.startForeground(this, NOTIFICATION_ID, notification(), type)
        return START_STICKY
    }

    override fun onDestroy() {
        unregisterReceiver(receiver)
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun notification(): Notification {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            getSystemService(NotificationManager::class.java).createNotificationChannel(
                NotificationChannel(CHANNEL, "Unlock screen", NotificationManager.IMPORTANCE_MIN),
            )
        }
        val open = PendingIntent.getActivity(
            this,
            0,
            Intent(this, UnlockSetupActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE,
        )
        val record = PendingIntent.getActivity(
            this,
            1,
            Intent(this, UnlockActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_IMMUTABLE,
        )
        return NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_unlock_screen)
            .setContentTitle("Unlock screen is on")
            .setContentIntent(open)
            .addAction(0, "Record now", record)
            .setPriority(NotificationCompat.PRIORITY_MIN)
            .setOngoing(true)
            .build()
    }

    companion object {
        private const val CHANNEL = "unlock_screen"
        private const val NOTIFICATION_ID = 48151
    }
}
