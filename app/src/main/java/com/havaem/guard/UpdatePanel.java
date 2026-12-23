package com.havaem.guard;

import android.content.Context;
import android.view.View;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import java.io.IOException;

/** The update row on Home: checks, then downloads and opens the installer. */
final class UpdatePanel {
    private interface Work {
        void run(Context context) throws IOException;
    }

    private final MainActivity activity;
    private final View row;
    private final Switch nightly;
    private boolean busy;

    UpdatePanel(MainActivity activity) {
        this.activity = activity;
        row = activity.findViewById(R.id.rowUpdate);
        row.setOnClickListener(v -> start());
        nightly = activity.findViewById(R.id.nightlySwitch);
        nightly.setChecked(Updater.isNightly(activity));
        nightly.setOnCheckedChangeListener((v, checked) -> {
            Updater.setNightly(activity, checked);
            activity.refreshStatus(null);
            run(R.string.update_checking, Updater::check, null, false);
        });
    }

    /** Checks quietly when the last check is old, so opening the app is enough. */
    void onResume() {
        if (!busy && Updater.isCheckDue(activity)) run(R.string.update_checking, Updater::check, null, false);
    }

    void refresh() {
        if (busy) return;
        String version = Updater.newVersion(activity);
        show(version != null ? activity.getString(R.string.update_available, version)
                : activity.getString(R.string.update_current, Updater.installed(activity).versionName));
    }

    void start() {
        if (busy) return;
        if (Updater.newVersion(activity) != null) {
            run(R.string.update_downloading, Updater::download, () -> Updater.install(activity), true);
        } else {
            run(R.string.update_checking, Updater::check, () -> {
                if (Updater.newVersion(activity) == null) toast(R.string.update_none);
            }, true);
        }
    }

    private void run(int label, Work work, Runnable done, boolean reportFailure) {
        busy = true;
        nightly.setEnabled(false);
        show(activity.getString(label));
        Context app = activity.getApplicationContext();
        new Thread(() -> {
            boolean ok;
            try {
                work.run(app);
                ok = true;
            } catch (IOException | RuntimeException e) {
                ok = false;
            }
            boolean success = ok;
            activity.runOnUiThread(() -> {
                busy = false;
                nightly.setEnabled(true);
                if (activity.isDestroyed()) return;
                activity.refreshStatus(null);
                if (!success) {
                    if (reportFailure) toast(R.string.update_failed);
                } else if (done != null) {
                    try {
                        done.run();
                    } catch (RuntimeException e) {
                        toast(R.string.update_failed);
                    }
                }
            });
        }, "update").start();
    }

    private void show(String text) {
        TextView subtitle = row.findViewById(R.id.rowSubtitle);
        subtitle.setText(text);
        subtitle.setVisibility(View.VISIBLE);
    }

    private void toast(int text) {
        Toast.makeText(activity, text, Toast.LENGTH_SHORT).show();
    }
}
