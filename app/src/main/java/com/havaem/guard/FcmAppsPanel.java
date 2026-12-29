package com.havaem.guard;

import android.app.Activity;
import android.content.Context;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * The apps page: scans for FCM apps, lists their Autostart state and lets the user keep
 * any of them on the exemption list.
 */
final class FcmAppsPanel {
    private final Activity activity;
    private final TextView fcmAppsStatusText;
    private final LinearLayout fcmAppsContainer;
    private final Button scanFcmAppsBtn;
    private boolean fcmScanInFlight = false;
    private int fcmScanGeneration = 0;
    private List<FcmAppScanner.AppEntry> scannedFcmApps;
    private AutostartStatusReader.Status[] scannedFcmStatuses;

    /**
     * Package-manager and AppOps queries for other apps are binder calls (and label
     * loading touches their resources), so they never run on the UI thread.
     */
    private final ExecutorService backgroundExecutor = Executors.newSingleThreadExecutor(runnable -> {
        Thread thread = new Thread(() -> {
            android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_BACKGROUND);
            runnable.run();
        }, "havaemguard-scan");
        thread.setDaemon(true);
        return thread;
    });

    FcmAppsPanel(Activity activity) {
        this.activity = activity;
        fcmAppsStatusText = activity.findViewById(R.id.fcmAppsStatusText);
        fcmAppsContainer = activity.findViewById(R.id.fcmAppsContainer);
        scanFcmAppsBtn = activity.findViewById(R.id.scanFcmAppsBtn);
        scanFcmAppsBtn.setOnClickListener(v -> scanFcmApps());
    }

    void destroy() {
        fcmScanGeneration++;
        backgroundExecutor.shutdownNow();
    }

    /** The first visit scans by itself; afterwards the list stays until "Scan again". */
    void onShown() {
        if (scannedFcmApps == null && !fcmScanInFlight) scanFcmApps();
    }

    private void scanFcmApps() {
        final int generation = ++fcmScanGeneration;
        final Context appContext = activity.getApplicationContext();
        fcmScanInFlight = true;
        scanFcmAppsBtn.setEnabled(false);
        fcmAppsStatusText.setText(R.string.scanning_fcm_apps);

        boolean queued = runInBackground(() -> {
            List<FcmAppScanner.AppEntry> apps = FcmAppScanner.scan(appContext);
            AutostartStatusReader.Status[] statuses = readAutostartStatuses(appContext, apps);
            activity.runOnUiThread(() -> onFcmScanFinished(generation, apps, statuses));
        });
        if (!queued) {
            fcmScanInFlight = false;
            scanFcmAppsBtn.setEnabled(true);
            fcmAppsStatusText.setText(R.string.no_fcm_apps);
        }
    }

    private void onFcmScanFinished(
            int generation,
            List<FcmAppScanner.AppEntry> apps,
            AutostartStatusReader.Status[] statuses) {
        if (activity.isFinishing() || activity.isDestroyed() || generation != fcmScanGeneration) return;

        fcmScanInFlight = false;
        scanFcmAppsBtn.setEnabled(true);
        scannedFcmApps = apps;
        scannedFcmStatuses = statuses;

        if (apps.isEmpty()) {
            fcmAppsContainer.removeAllViews();
            fcmAppsContainer.setVisibility(View.GONE);
            fcmAppsStatusText.setText(R.string.no_fcm_apps);
            return;
        }

        renderFcmAppStatuses();
    }

    /**
     * Autostart can be changed in HyperOS while HAVAEMGuard is in the background. Re-read
     * the states off the UI thread and rebuild the rows only when something changed.
     */
    void recheckAutostart() {
        if (fcmScanInFlight || scannedFcmApps == null || scannedFcmApps.isEmpty()) {
            return;
        }
        final int generation = ++fcmScanGeneration;
        final List<FcmAppScanner.AppEntry> apps = scannedFcmApps;
        final Context appContext = activity.getApplicationContext();
        runInBackground(() -> {
            AutostartStatusReader.Status[] statuses = readAutostartStatuses(appContext, apps);
            activity.runOnUiThread(() -> {
                if (activity.isFinishing() || activity.isDestroyed() || generation != fcmScanGeneration ||
                        apps != scannedFcmApps) {
                    return;
                }
                if (Arrays.equals(statuses, scannedFcmStatuses)) return;
                scannedFcmStatuses = statuses;
                renderFcmAppStatuses();
            });
        });
    }

    private static AutostartStatusReader.Status[] readAutostartStatuses(
            Context context, List<FcmAppScanner.AppEntry> apps) {
        AutostartStatusReader.Status[] statuses = new AutostartStatusReader.Status[apps.size()];
        for (int i = 0; i < apps.size(); i++) {
            FcmAppScanner.AppEntry app = apps.get(i);
            statuses[i] = AutostartStatusReader.check(context, app.packageName, app.uid);
        }
        return statuses;
    }

    private boolean runInBackground(Runnable task) {
        try {
            backgroundExecutor.execute(task);
            return true;
        } catch (java.util.concurrent.RejectedExecutionException ignored) {
            return false;
        }
    }

    private void renderFcmAppStatuses() {
        if (scannedFcmApps == null || scannedFcmApps.isEmpty()) return;
        AutostartStatusReader.Status[] statuses = scannedFcmStatuses;
        if (statuses == null || statuses.length != scannedFcmApps.size()) return;

        fcmAppsContainer.removeAllViews();
        int enabledCount = 0;
        int attentionCount = 0;
        int unknownCount = 0;

        for (int i = 0; i < scannedFcmApps.size(); i++) {
            AutostartStatusReader.Status status = statuses[i];
            if (status == AutostartStatusReader.Status.ENABLED) {
                enabledCount++;
            } else if (status == AutostartStatusReader.Status.PARTIAL ||
                    status == AutostartStatusReader.Status.DISABLED) {
                attentionCount++;
            } else {
                unknownCount++;
            }
        }

        fcmAppsContainer.setVisibility(View.VISIBLE);
        fcmAppsStatusText.setText(unknownCount == scannedFcmApps.size()
                ? activity.getString(R.string.fcm_autostart_status_unavailable, scannedFcmApps.size())
                : activity.getString(R.string.fcm_apps_status_summary,
                        scannedFcmApps.size(), enabledCount, attentionCount, unknownCount));

        // Attention first (Disabled, Partial), then Unknown, then Enabled; the scan
        // order (alphabetical) is kept inside each group.
        Integer[] order = new Integer[scannedFcmApps.size()];
        for (int i = 0; i < order.length; i++) order[i] = i;
        Arrays.sort(order, (a, b) -> Integer.compare(
                attentionRank(statuses[a]), attentionRank(statuses[b])));
        Set<String> kept = SettingsGuard.keptApps(activity);
        for (int index : order) {
            FcmAppScanner.AppEntry app = scannedFcmApps.get(index);
            addFcmAppRow(app, statuses[index], kept.contains(app.packageName));
        }
    }

    private static int attentionRank(AutostartStatusReader.Status status) {
        if (status == AutostartStatusReader.Status.DISABLED) return 0;
        if (status == AutostartStatusReader.Status.PARTIAL) return 1;
        if (status == AutostartStatusReader.Status.UNKNOWN) return 2;
        return 3;
    }

    private void addFcmAppRow(
            FcmAppScanner.AppEntry app, AutostartStatusReader.Status autostartStatus, boolean kept) {
        LinearLayout row = new LinearLayout(activity);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(4), dp(8), dp(2), dp(8));
        row.setMinimumHeight(dp(52));
        row.setBackground(selectableItemBackground());
        row.setClickable(true);
        row.setContentDescription(app.label + ", " + activity.getString(autostartStatusText(autostartStatus)));
        row.setOnClickListener(v -> {
            if (!HyperOsSettings.openAppPermissionEditor(activity, app.packageName)) {
                Toast.makeText(activity, activity.getString(R.string.app_settings_unavailable), Toast.LENGTH_SHORT).show();
            }
        });

        LinearLayout labels = new LinearLayout(activity);
        labels.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams labelsParams = new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);

        TextView label = new TextView(activity);
        label.setText(app.label);
        label.setTextColor(AppColors.get(activity, R.attr.pal_text_primary));
        label.setTextSize(14f);
        label.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        label.setMaxLines(1);
        label.setEllipsize(android.text.TextUtils.TruncateAt.END);

        TextView packageName = new TextView(activity);
        packageName.setText(app.packageName);
        packageName.setTextColor(AppColors.get(activity, R.attr.pal_text_secondary));
        packageName.setTextSize(12f);
        packageName.setMaxLines(1);
        packageName.setEllipsize(android.text.TextUtils.TruncateAt.MIDDLE);
        packageName.setPadding(0, dp(2), dp(8), 0);

        labels.addView(label);
        labels.addView(packageName);
        row.addView(labels, labelsParams);

        TextView badge = new TextView(activity);
        badge.setText(autostartStatusText(autostartStatus));
        badge.setTextColor(AppColors.get(activity, autostartStatusTextColor(autostartStatus)));
        badge.setTextSize(11.5f);
        badge.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        badge.setGravity(Gravity.CENTER);
        badge.setMinWidth(dp(72));
        badge.setPadding(dp(10), dp(6), dp(10), dp(6));
        badge.setBackground(makeStatusBadgeBackground(autostartStatus));
        row.addView(badge, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT));

        Switch keep = new Switch(activity);
        keep.setChecked(kept);
        keep.setMinimumHeight(dp(48));
        keep.setPadding(dp(10), 0, 0, 0);
        keep.setContentDescription(activity.getString(R.string.keep_app, app.label));
        keep.setOnCheckedChangeListener((view, checked) -> {
            SettingsGuard.Result result = SettingsGuard.setKept(activity, app.packageName, checked);
            if (!result.success) Toast.makeText(activity, result.message, Toast.LENGTH_SHORT).show();
        });
        row.addView(keep);

        fcmAppsContainer.addView(row);

        View divider = new View(activity);
        divider.setBackgroundColor(AppColors.get(activity, R.attr.pal_divider));
        fcmAppsContainer.addView(divider, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(1)));
    }

    private android.graphics.drawable.Drawable selectableItemBackground() {
        android.util.TypedValue value = new android.util.TypedValue();
        activity.getTheme().resolveAttribute(android.R.attr.selectableItemBackground, value, true);
        return activity.getResources().getDrawable(value.resourceId, activity.getTheme());
    }

    static int autostartStatusText(AutostartStatusReader.Status status) {
        if (status == AutostartStatusReader.Status.ENABLED) return R.string.autostart_enabled;
        if (status == AutostartStatusReader.Status.PARTIAL) return R.string.autostart_partial;
        if (status == AutostartStatusReader.Status.DISABLED) return R.string.autostart_disabled;
        return R.string.autostart_unknown;
    }

    private static int autostartStatusTextColor(AutostartStatusReader.Status status) {
        if (status == AutostartStatusReader.Status.ENABLED) return R.attr.pal_badge_text_green;
        if (status == AutostartStatusReader.Status.PARTIAL) return R.attr.pal_badge_text_yellow;
        if (status == AutostartStatusReader.Status.DISABLED) return R.attr.pal_badge_text_red;
        return R.attr.pal_badge_text_neutral;
    }

    private GradientDrawable makeStatusBadgeBackground(AutostartStatusReader.Status status) {
        int color;
        if (status == AutostartStatusReader.Status.ENABLED) {
            color = R.attr.pal_status_value_green_bg;
        } else if (status == AutostartStatusReader.Status.PARTIAL) {
            color = R.attr.pal_status_value_yellow_bg;
        } else if (status == AutostartStatusReader.Status.DISABLED) {
            color = R.attr.pal_status_value_red_bg;
        } else {
            color = R.attr.pal_status_value_neutral_bg;
        }
        GradientDrawable background = new GradientDrawable();
        background.setColor(AppColors.get(activity, color));
        background.setCornerRadius(dp(12));
        return background;
    }

    private int dp(int value) {
        return Math.round(value * activity.getResources().getDisplayMetrics().density);
    }
}
