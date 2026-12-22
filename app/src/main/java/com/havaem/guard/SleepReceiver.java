package com.havaem.guard;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.os.SystemClock;

/**
 * Checks the lists and FCM while the phone sleeps. Handler timers stand still then, and
 * HyperOS 4 can postpone Google Play services' own reconnect alarms.
 */
public class SleepReceiver extends BroadcastReceiver {
    // Four short wake-ups an hour; Gmail syncs on every second one at most.
    private static final long INTERVAL_MS = 15L * 60L * 1000L;

    @Override public void onReceive(Context context, Intent intent) {
        if (!isActive(context)) return;
        update(context);
        if (!GuardService.isRunning()) GuardService.start(context);
        GuardLog.recordCheck(context);
        SettingsGuard.repair(context);
        GmailSync.requestIfDue(GmailSync.BACKGROUND_INTERVAL_MS);
        // The alarm keeps the CPU awake until finish(), so the delayed part is sent too.
        PendingResult pending = goAsync();
        FcmReconnect.kick(context, pending::finish);
    }

    /** Sets the next alarm, or cancels it when protection or sleep protection is off. */
    static void update(Context context) {
        AlarmManager alarms = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
        if (alarms == null) return;
        PendingIntent operation = PendingIntent.getBroadcast(context, 0,
                new Intent(context, SleepReceiver.class).addFlags(Intent.FLAG_RECEIVER_FOREGROUND),
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        if (!isActive(context)) {
            alarms.cancel(operation);
            return;
        }
        long at = SystemClock.elapsedRealtime() + INTERVAL_MS;
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) {
            alarms.setExact(AlarmManager.ELAPSED_REALTIME_WAKEUP, at, operation);
            return;
        }
        try {
            alarms.setExactAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, at, operation);
        } catch (SecurityException e) {
            alarms.setAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, at, operation);
        }
    }

    private static boolean isActive(Context context) {
        return SettingsGuard.isProtectionEnabled(context) && SleepGuard.isEnabled(context);
    }
}
