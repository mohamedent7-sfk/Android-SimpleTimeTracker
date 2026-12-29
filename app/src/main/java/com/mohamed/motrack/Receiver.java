package com.mohamed.motrack;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** The Stop button, restarts and updates. */
public class Receiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        if ("stop".equals(intent.getAction())) Db.get(context).stop(System.currentTimeMillis());
        Lock.refresh(context);
    }
}
