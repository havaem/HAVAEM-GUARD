package com.havaem.guard;

import android.content.ContentResolver;
import android.content.SyncAdapterType;
import android.os.Bundle;
import android.os.SystemClock;

/**
 * Backup for a missed push: asks Android to run Gmail's own sync. Android accepts this
 * from any app for "all accounts", so no account or mail is read here. Android may still
 * hold the sync back in deep sleep, and it is skipped when the user turned Gmail sync off.
 */
final class GmailSync {
    static final String PACKAGE = "com.google.android.gm";
    static final long BACKGROUND_INTERVAL_MS = 30L * 60L * 1000L;
    static final long UNLOCK_INTERVAL_MS = 10L * 60L * 1000L;
    private static final String AUTHORITY = "gmail-ls";
    private static final String ACCOUNT_TYPE = "com.google";
    private static long lastRequestAt = -1L;

    private GmailSync() {}

    static boolean isSupported() {
        try {
            for (SyncAdapterType type : ContentResolver.getSyncAdapterTypes()) {
                if (AUTHORITY.equals(type.authority) && ACCOUNT_TYPE.equals(type.accountType)) return true;
            }
        } catch (Throwable ignored) {}
        return false;
    }

    static void requestIfDue(long intervalMs) {
        if (isDue(lastRequestAt, SystemClock.elapsedRealtime(), intervalMs)) request();
    }

    /** Returns false when this phone's Gmail offers no such sync. */
    static boolean request() {
        lastRequestAt = SystemClock.elapsedRealtime();
        if (!isSupported()) return false;
        try {
            ContentResolver.requestSync(null, AUTHORITY, new Bundle());
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }

    static boolean isDue(long last, long now, long intervalMs) {
        return last < 0L || now - last >= intervalMs;
    }
}
