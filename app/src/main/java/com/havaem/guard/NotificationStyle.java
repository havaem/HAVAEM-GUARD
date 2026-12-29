package com.havaem.guard;

import android.content.Context;
import android.content.SharedPreferences;

/** How the user wants the ongoing notification to look. Empty text means "automatic". */
final class NotificationStyle {
    static final String[] ICON_IDS = {
            "bell", "shield", "moon", "heart", "check", "dot",
            "star", "bolt", "lock", "cloud", "flag", "ring"
    };
    static final int[] ICONS = {
            R.drawable.ic_stat_bell, R.drawable.ic_stat_shield, R.drawable.ic_stat_moon,
            R.drawable.ic_stat_heart, R.drawable.ic_stat_check, R.drawable.ic_stat_dot,
            R.drawable.ic_stat_star, R.drawable.ic_stat_bolt, R.drawable.ic_stat_lock,
            R.drawable.ic_stat_cloud, R.drawable.ic_stat_flag, R.drawable.ic_stat_ring
    };
    static final int[] ICON_NAMES = {
            R.string.notif_icon_bell, R.string.notif_icon_shield, R.string.notif_icon_moon,
            R.string.notif_icon_heart, R.string.notif_icon_check, R.string.notif_icon_dot,
            R.string.notif_icon_star, R.string.notif_icon_bolt, R.string.notif_icon_lock,
            R.string.notif_icon_cloud, R.string.notif_icon_flag, R.string.notif_icon_ring
    };

    /** Accent colours, all dark enough for a white icon; 0 leaves the choice to Android. */
    static final int[] COLORS = {0, 0xFF1F6FEB, 0xFF137A43, 0xFFB45309, 0xFFC4291F, 0xFF7C3AED};
    static final int[] COLOR_NAMES = {
            R.string.notif_color_default, R.string.notif_color_blue, R.string.notif_color_green,
            R.string.notif_color_orange, R.string.notif_color_red, R.string.notif_color_purple
    };

    static final int ACTION_RECONNECT = 0;
    static final int ACTION_DIAGNOSTICS = 1;
    static final int ACTION_TURN_OFF = 2;
    /** Button labels, in the order of the ACTION_* constants. */
    static final int[] ACTION_LABELS = {
            R.string.notif_reconnect, R.string.notif_diagnostics, R.string.notif_turn_off
    };

    /** Replaced in the user's title and text by the last check time and the repair count. */
    static final String TIME = "{time}";
    static final String REPAIRS = "{repairs}";

    private static final String KEY_TITLE = "notif_title";
    private static final String KEY_TEXT = "notif_text";
    private static final String KEY_ICON = "notif_icon";
    private static final String KEY_TIME = "notif_time";
    private static final String KEY_COLOR = "notif_color";
    private static final String[] KEY_ACTIONS = {
            "notif_action", "notif_action_diagnostics", "notif_action_turn_off"
    };

    String title;
    String text;
    int icon;
    int color;
    boolean showTime;
    final boolean[] actions = new boolean[KEY_ACTIONS.length];

    static NotificationStyle load(Context context) {
        SharedPreferences prefs = prefs(context);
        NotificationStyle style = new NotificationStyle();
        style.title = prefs.getString(KEY_TITLE, "");
        style.text = prefs.getString(KEY_TEXT, "");
        style.icon = Math.max(0, java.util.Arrays.asList(ICON_IDS).indexOf(prefs.getString(KEY_ICON, "")));
        style.color = prefs.getInt(KEY_COLOR, 0);
        style.showTime = prefs.getBoolean(KEY_TIME, false);
        for (int i = 0; i < KEY_ACTIONS.length; i++) style.actions[i] = prefs.getBoolean(KEY_ACTIONS[i], false);
        return style;
    }

    void save(Context context) {
        SharedPreferences.Editor editor = prefs(context).edit()
                .putString(KEY_TITLE, title.trim())
                .putString(KEY_TEXT, text.trim())
                .putString(KEY_ICON, ICON_IDS[icon])
                .putInt(KEY_COLOR, color)
                .putBoolean(KEY_TIME, showTime);
        for (int i = 0; i < KEY_ACTIONS.length; i++) editor.putBoolean(KEY_ACTIONS[i], actions[i]);
        editor.apply();
    }

    static void reset(Context context) {
        SharedPreferences.Editor editor = prefs(context).edit().remove(KEY_TITLE).remove(KEY_TEXT)
                .remove(KEY_ICON).remove(KEY_COLOR).remove(KEY_TIME);
        for (String key : KEY_ACTIONS) editor.remove(key);
        editor.apply();
    }

    String shownTitle(Context context) {
        return pick(fill(context, title), context.getString(R.string.app_name), false);
    }

    String shownText(Context context, String automatic, boolean problem) {
        return pick(fill(context, text), automatic, problem);
    }

    /** Whether a check that found nothing to repair still changes what is shown. */
    boolean changesWithChecks() {
        String own = title + text;
        return showTime || own.contains(TIME) || own.contains(REPAIRS);
    }

    private static String fill(Context context, String own) {
        long checkedAt = GuardLog.lastCheckAt(context);
        String time = checkedAt == 0L ? "–"
                : android.text.format.DateFormat.getTimeFormat(context).format(checkedAt);
        return fill(own, time, GuardLog.repairCount(context));
    }

    static String fill(String own, String time, int repairs) {
        return own.replace(TIME, time).replace(REPAIRS, String.valueOf(repairs));
    }

    /** The user's own text replaces routine messages, but never hides a problem. */
    static String pick(String custom, String automatic, boolean problem) {
        return problem || custom.trim().isEmpty() ? automatic : custom.trim();
    }

    private static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences(SettingsGuard.PREFS, Context.MODE_PRIVATE);
    }
}
