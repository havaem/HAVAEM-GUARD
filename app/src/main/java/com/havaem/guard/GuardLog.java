package com.havaem.guard;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.SystemClock;
import android.text.format.DateUtils;

/** Small on-device record of what the guard actually did. Nothing leaves the phone. */
final class GuardLog {
    static final String KEY_PREFIX = "log_";
    static final String KEY_GAP_AT = "log_gap_at";
    static final String KEY_CHECK_UPTIME = "log_check_uptime";
    private static final String KEY_CHECK_AT = "log_check_at";
    private static final String KEY_GAP_MS = "log_gap_ms";
    private static final String KEY_REPAIR_AT = "log_repair_at";
    private static final String KEY_REPAIR_COUNT = "log_repair_count";
    private static final String KEY_START_ERROR = "log_start_error";
    private static final String KEY_START_ERROR_AT = "log_start_error_at";

    private GuardLog() {}

    /** Called by the service for every check; also notices that checks were missed before it. */
    static void recordCheck(Context context) {
        if (!SettingsGuard.isProtectionEnabled(context)) return;
        SharedPreferences prefs = prefs(context);
        long wallNow = System.currentTimeMillis();
        long uptimeNow = SystemClock.uptimeMillis();
        long gap = unwatchedMs(prefs.getLong(KEY_CHECK_UPTIME, -1L), uptimeNow);
        SharedPreferences.Editor editor = prefs.edit()
                .putLong(KEY_CHECK_UPTIME, uptimeNow)
                .putLong(KEY_CHECK_AT, wallNow);
        if (gap > 2L * SettingsGuard.checkIntervalMs(context)) {
            editor.putLong(KEY_GAP_MS, gap).putLong(KEY_GAP_AT, wallNow);
        }
        editor.apply();
    }

    /**
     * Awake time since the previous check. Uptime is used because the fallback timer also
     * stands still in deep sleep, so a sleeping phone is not an interruption. A smaller
     * uptime means the phone rebooted, and only the time since that boot is known.
     */
    static long unwatchedMs(long previousUptime, long uptimeNow) {
        if (previousUptime < 0L) return 0L;
        return uptimeNow >= previousUptime ? uptimeNow - previousUptime : uptimeNow;
    }

    /** Wall-clock time of the last check, or 0. */
    static long lastCheckAt(Context context) {
        return prefs(context).getLong(KEY_CHECK_AT, 0L);
    }

    static int repairCount(Context context) {
        return prefs(context).getInt(KEY_REPAIR_COUNT, 0);
    }

    static void recordRepair(Context context) {
        SharedPreferences prefs = prefs(context);
        prefs.edit()
                .putInt(KEY_REPAIR_COUNT, repairCount(context) + 1)
                .putLong(KEY_REPAIR_AT, System.currentTimeMillis())
                .apply();
    }

    static void recordStartFailure(Context context, Throwable error) {
        prefs(context).edit()
                .putString(KEY_START_ERROR, error.getClass().getSimpleName())
                .putLong(KEY_START_ERROR_AT, System.currentTimeMillis())
                .apply();
    }

    static void clearStartFailure(Context context) {
        SharedPreferences prefs = prefs(context);
        if (prefs.contains(KEY_START_ERROR)) {
            prefs.edit().remove(KEY_START_ERROR).remove(KEY_START_ERROR_AT).apply();
        }
    }

    /** An interruption noticed in the last 24 hours or a failed start, or null. */
    static String recentProblem(Context context) {
        SharedPreferences prefs = prefs(context);
        if (prefs.contains(KEY_START_ERROR)) return startFailure(context, prefs);
        long age = System.currentTimeMillis() - prefs.getLong(KEY_GAP_AT, 0L);
        return age < DateUtils.DAY_IN_MILLIS ? interruption(context, prefs) : null;
    }

    static String describe(Context context) {
        SharedPreferences prefs = prefs(context);
        StringBuilder out = new StringBuilder();
        long checkAt = prefs.getLong(KEY_CHECK_AT, 0L);
        out.append(checkAt == 0L ? context.getString(R.string.activity_no_check)
                : context.getString(R.string.activity_last_check, formatTime(context, checkAt)));
        int repairs = repairCount(context);
        out.append('\n').append(repairs == 0 ? context.getString(R.string.activity_no_repairs)
                : context.getString(R.string.activity_repairs, repairs,
                        formatTime(context, prefs.getLong(KEY_REPAIR_AT, 0L))));
        if (prefs.contains(KEY_GAP_AT)) out.append('\n').append(interruption(context, prefs));
        if (prefs.contains(KEY_START_ERROR)) out.append('\n').append(startFailure(context, prefs));
        return out.toString();
    }

    static String formatTime(Context context, long wallMs) {
        return DateUtils.formatDateTime(context, wallMs,
                DateUtils.FORMAT_SHOW_DATE | DateUtils.FORMAT_SHOW_TIME | DateUtils.FORMAT_ABBREV_ALL);
    }

    private static String interruption(Context context, SharedPreferences prefs) {
        return context.getString(R.string.activity_interrupted,
                DateUtils.formatElapsedTime(prefs.getLong(KEY_GAP_MS, 0L) / 1000L),
                formatTime(context, prefs.getLong(KEY_GAP_AT, 0L)));
    }

    private static String startFailure(Context context, SharedPreferences prefs) {
        return context.getString(R.string.activity_start_failed,
                formatTime(context, prefs.getLong(KEY_START_ERROR_AT, 0L)),
                prefs.getString(KEY_START_ERROR, ""));
    }

    private static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences(SettingsGuard.PREFS, Context.MODE_PRIVATE);
    }
}
