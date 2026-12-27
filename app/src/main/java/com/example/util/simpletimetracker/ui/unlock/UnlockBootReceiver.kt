package com.example.util.simpletimetracker.ui.unlock

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** Turns the unlock screen back on after a restart or an app update. */
class UnlockBootReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED ||
            intent.action == Intent.ACTION_MY_PACKAGE_REPLACED
        ) {
            UnlockPrefs.start(context)
        }
    }
}
