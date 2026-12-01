package com.fadhilmarzuki.myqiblat;

import android.app.NotificationManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

public class AzanReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context c, Intent i) {
        String a = i.getAction();
        if (AzanScheduler.STOP.equals(a)) {
            NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm != null) nm.cancel(i.getIntExtra("nid", 0));
            return;
        }
        if (AzanScheduler.FIRE.equals(a)) {
            final PendingResult pr = goAsync();
            try { AzanScheduler.fireDue(c); } finally { pr.finish(); }
            return;
        }
        // BOOT_COMPLETED, MY_PACKAGE_REPLACED, TIME_SET, TIMEZONE_CHANGED
        AzanScheduler.scheduleNext(c);
        try { MyqWidget.refreshAll(c); } catch (Exception e) { }
    }
}
