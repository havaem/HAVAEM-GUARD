package com.havaem.guard;

import android.content.ContentResolver;
import android.content.pm.PackageManager;
import android.view.View;
import android.widget.Toast;

/** The Gmail page: what must be on for Gmail to notify, with a tap to fix each. */
final class GmailPanel {
    private final MainActivity activity;
    private final View checks;
    private final View missing;

    GmailPanel(MainActivity activity) {
        this.activity = activity;
        checks = activity.findViewById(R.id.gmailChecks);
        missing = activity.findViewById(R.id.gmailMissing);
        activity.findViewById(R.id.gmailNotificationsBtn).setOnClickListener(v ->
                report(HyperOsSettings.openNotificationSettings(activity, GmailSync.PACKAGE)));
        activity.findViewById(R.id.gmailSyncBtn).setOnClickListener(v ->
                toast(GmailSync.request() ? R.string.gmail_sync_requested : R.string.gmail_sync_unsupported));
    }

    /** Returns how many checks need fixing, or -1 when Gmail was not found. */
    int refresh(String whitelist) {
        boolean installed = isInstalled();
        checks.setVisibility(installed ? View.VISIBLE : View.GONE);
        missing.setVisibility(installed ? View.GONE : View.VISIBLE);
        if (!installed) return -1;

        boolean autoSync = ContentResolver.getMasterSyncAutomatically();
        activity.bindStatusRow(activity.findViewById(R.id.gmailTileSync), R.string.gmail_auto_sync,
                autoSync ? R.string.status_value_enabled : R.string.status_value_disabled,
                autoSync ? MainActivity.TONE_GOOD : MainActivity.TONE_BAD,
                autoSync ? null : v -> report(HyperOsSettings.openSyncSettings(activity)));

        AutostartStatusReader.Status autostart = AutostartStatusReader.check(activity, GmailSync.PACKAGE);
        boolean autostartOn = autostart == AutostartStatusReader.Status.ENABLED;
        activity.bindStatusRow(activity.findViewById(R.id.gmailTileAutostart), R.string.app_settings,
                FcmAppsPanel.autostartStatusText(autostart),
                autostartOn ? MainActivity.TONE_GOOD
                        : autostart == AutostartStatusReader.Status.UNKNOWN ? MainActivity.TONE_NEUTRAL
                        : MainActivity.TONE_BAD,
                autostartOn ? null : v -> report(
                        HyperOsSettings.openAppPermissionEditor(activity, GmailSync.PACKAGE)));

        // HyperOS keeps apps set to battery "No restrictions" on this list.
        boolean unrestricted = SettingsGuard.containsPackage(whitelist, GmailSync.PACKAGE);
        activity.bindStatusRow(activity.findViewById(R.id.gmailTileBattery), R.string.gmail_battery,
                unrestricted ? R.string.status_value_yes : R.string.status_value_no,
                unrestricted ? MainActivity.TONE_GOOD : MainActivity.TONE_BAD,
                unrestricted ? null : v -> report(
                        HyperOsSettings.openBatterySettings(activity, GmailSync.PACKAGE, "Gmail")));

        boolean supported = GmailSync.isSupported();
        activity.bindStatusRow(activity.findViewById(R.id.gmailTileBackup), R.string.gmail_backup_sync,
                supported ? R.string.status_value_yes : R.string.status_value_no,
                supported ? MainActivity.TONE_GOOD : MainActivity.TONE_NEUTRAL, null);

        boolean autostartOff = !autostartOn && autostart != AutostartStatusReader.Status.UNKNOWN;
        return (autoSync ? 0 : 1) + (autostartOff ? 1 : 0) + (unrestricted ? 0 : 1);
    }

    private boolean isInstalled() {
        try {
            activity.getPackageManager().getPackageInfo(GmailSync.PACKAGE, 0);
            return true;
        } catch (PackageManager.NameNotFoundException e) {
            return false;
        }
    }

    private void report(boolean opened) {
        if (!opened) toast(R.string.app_settings_unavailable);
    }

    private void toast(int text) {
        Toast.makeText(activity, text, Toast.LENGTH_SHORT).show();
    }
}
