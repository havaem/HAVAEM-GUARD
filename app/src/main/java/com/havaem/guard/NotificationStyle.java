package com.havaem.guard;

import android.content.Context;
import android.content.SharedPreferences;

/** How the user wants the ongoing notification to look. Empty text means "automatic". */
final class NotificationStyle {
    static final String[] ICON_IDS = {"bell", "shield", "moon", "heart", "check", "dot"};
    static final int[] ICONS = {
            R.drawable.ic_stat_bell, R.drawable.ic_stat_shield, R.drawable.ic_stat_moon,
            R.drawable.ic_stat_heart, R.drawable.ic_stat_check, R.drawable.ic_stat_dot
    };
    static final int[] ICON_NAMES = {
            R.string.notif_icon_bell, R.string.notif_icon_shield, R.string.notif_icon_moon,
            R.string.notif_icon_heart, R.string.notif_icon_check, R.string.notif_icon_dot
    };

    private static final String KEY_TITLE = "notif_title";
    private static final String KEY_TEXT = "notif_text";
    private static final String KEY_ICON = "notif_icon";
    private static final String KEY_TIME = "notif_time";
    private static final String KEY_ACTION = "notif_action";

    String title;
    String text;
    int icon;
    boolean showTime;
    boolean showAction;

    static NotificationStyle load(Context context) {
        SharedPreferences prefs = prefs(context);
        NotificationStyle style = new NotificationStyle();
        style.title = prefs.getString(KEY_TITLE, "");
        style.text = prefs.getString(KEY_TEXT, "");
        style.icon = Math.max(0, java.util.Arrays.asList(ICON_IDS).indexOf(prefs.getString(KEY_ICON, "")));
        style.showTime = prefs.getBoolean(KEY_TIME, false);
        style.showAction = prefs.getBoolean(KEY_ACTION, false);
        return style;
    }

    void save(Context context) {
        prefs(context).edit()
                .putString(KEY_TITLE, title.trim())
                .putString(KEY_TEXT, text.trim())
                .putString(KEY_ICON, ICON_IDS[icon])
                .putBoolean(KEY_TIME, showTime)
                .putBoolean(KEY_ACTION, showAction)
                .apply();
    }

    static void reset(Context context) {
        prefs(context).edit().remove(KEY_TITLE).remove(KEY_TEXT).remove(KEY_ICON)
                .remove(KEY_TIME).remove(KEY_ACTION).apply();
    }

    /** The user's own text replaces routine messages, but never hides a problem. */
    static String pick(String custom, String automatic, boolean problem) {
        return problem || custom.trim().isEmpty() ? automatic : custom.trim();
    }

    private static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences(SettingsGuard.PREFS, Context.MODE_PRIVATE);
    }
}
