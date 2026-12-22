package com.havaem.guard;

import android.content.Context;
import android.content.SharedPreferences;
import android.provider.Settings;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Night exemption for HyperOS 4. From 23:00 to 07:59, in deep idle, its freezer ignores
 * MILLET_NO_RESTRICT_APP, but it never freezes packages on the game download allowlist.
 * That list is a Settings.System string separated by underscores and matched exactly.
 */
final class SleepGuard {
    static final String KEY = "com.miui.game.allowlist";
    static final String GMS = "com.google.android.gms";
    private static final String PREF_ENABLED = "sleep_protection";
    private static final String PREF_ADDED = "sleep_added";
    private static final String PREF_LOADED_BOOT = "sleep_loaded_boot";

    private SleepGuard() {}

    static boolean isEnabled(Context context) {
        return prefs(context).getBoolean(PREF_ENABLED, true);
    }

    static void setEnabled(Context context, boolean enabled) {
        prefs(context).edit().putBoolean(PREF_ENABLED, enabled).apply();
    }

    /** Returns true when a missing package was put back. The caller has checked canWrite(). */
    static synchronized boolean repair(Context context) {
        if (!isEnabled(context)) return false;
        try {
            String current = read(context);
            List<String> missing = new ArrayList<>();
            for (String name : new String[] {GMS, context.getPackageName()}) {
                if (!tokens(current).contains(name)) missing.add(name);
            }
            int boot = Settings.Global.getInt(context.getContentResolver(), "boot_count", 0);
            SharedPreferences prefs = prefs(context);
            if (missing.isEmpty()) {
                // The freezer only loads the list when it changes, so a value that survived
                // a reboot is not active until its text changes once.
                if (prefs.getInt(PREF_LOADED_BOOT, -1) != boot && write(context, touched(current))) {
                    prefs.edit().putInt(PREF_LOADED_BOOT, boot).apply();
                }
                return false;
            }
            if (!write(context, with(current, missing))) return false;
            String added = prefs.getString(PREF_ADDED, "");
            for (String name : missing) {
                if (!tokens(added).contains(name)) added = with(added, Arrays.asList(name));
            }
            prefs.edit().putInt(PREF_LOADED_BOOT, boot).putString(PREF_ADDED, added).apply();
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }

    /** Takes out only what this app added; entries of the system's own tools stay. */
    static synchronized void release(Context context) {
        SharedPreferences prefs = prefs(context);
        String added = prefs.getString(PREF_ADDED, "");
        if (added.isEmpty()) return;
        try {
            // An empty string, not a deleted key: deletion leaves the old list loaded.
            if (write(context, without(read(context), tokens(added)))) {
                prefs.edit().remove(PREF_ADDED).apply();
            }
        } catch (Throwable ignored) {}
    }

    static String with(String current, List<String> names) {
        String base = current == null ? "" : current;
        String separator = base.isEmpty() || base.endsWith("_") ? "" : "_";
        return base + separator + String.join("_", names);
    }

    static String without(String current, List<String> names) {
        List<String> left = new ArrayList<>(tokens(current));
        left.removeAll(names);
        return String.join("_", left);
    }

    /** Same members, different text. */
    static String touched(String current) {
        return current.endsWith("_") ? current.substring(0, current.length() - 1) : current + "_";
    }

    private static List<String> tokens(String value) {
        return Arrays.asList((value == null ? "" : value).split("_"));
    }

    private static String read(Context context) {
        return Settings.System.getString(context.getContentResolver(), KEY);
    }

    private static boolean write(Context context, String value) {
        return Settings.System.putString(context.getContentResolver(), KEY, value);
    }

    private static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences(SettingsGuard.PREFS, Context.MODE_PRIVATE);
    }
}
