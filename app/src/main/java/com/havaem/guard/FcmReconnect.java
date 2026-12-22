package com.havaem.guard;

import android.content.Context;
import android.content.Intent;
import android.os.Handler;
import android.os.Looper;

/**
 * Best-effort FCM reconnect without ADB, Shizuku or root: unfreezes Google Play services,
 * then asks it to reconnect. A healthy connection only answers one heartbeat.
 */
public final class FcmReconnect {
    private static final long THAW_MS = 1500L;
    private static final String[] TARGET_PACKAGES = {
            "com.google.android.gms",
            "com.google.android.gsf"
    };
    private static final String[] ACTIONS = {
            "com.google.android.intent.action.GCM_RECONNECT",
            "com.google.android.intent.action.GTALK_HEARTBEAT",
            "com.google.android.intent.action.MCS_HEARTBEAT"
    };

    private FcmReconnect() {}

    public static void kick(Context context) {
        kick(context, () -> {});
    }

    static void kick(Context context, Runnable done) {
        Context app = context.getApplicationContext();
        // HyperOS unfreezes pkgName before it reads option; -1 changes no list. Being on an
        // allowlist does not unfreeze a process that is already frozen.
        send(app, new Intent("com.xiaomi.mipush.REFRESH_WHITE_LIST_ACTION")
                .setPackage("android")
                .putExtra("pkgName", SleepGuard.GMS)
                .putExtra("option", -1));
        new Handler(Looper.getMainLooper()).postDelayed(() -> {
            for (String target : TARGET_PACKAGES) {
                for (String action : ACTIONS) send(app, new Intent(action).setPackage(target));
            }
            done.run();
        }, THAW_MS);
    }

    private static void send(Context context, Intent intent) {
        try {
            context.sendBroadcast(intent);
        } catch (Throwable ignored) {}
    }
}
