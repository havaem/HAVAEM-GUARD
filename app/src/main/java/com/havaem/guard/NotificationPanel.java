package com.havaem.guard;

import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.Space;
import android.widget.Switch;
import android.widget.TextView;

/** The notification page: a live preview, and every choice applied as soon as it is made. */
final class NotificationPanel {
    private static final long TYPING_PAUSE_MS = 600L;

    private final MainActivity activity;
    private final EditText titleEdit;
    private final EditText textEdit;
    private final Switch timeSwitch;
    private final Switch actionSwitch;
    private final LinearLayout icons;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable apply = this::apply;
    private NotificationStyle style;
    private boolean binding;
    private boolean unsaved;

    NotificationPanel(MainActivity activity) {
        this.activity = activity;
        titleEdit = activity.findViewById(R.id.notifTitleEdit);
        textEdit = activity.findViewById(R.id.notifTextEdit);
        timeSwitch = activity.findViewById(R.id.notifTimeSwitch);
        actionSwitch = activity.findViewById(R.id.notifActionSwitch);
        icons = activity.findViewById(R.id.notifIcons);
        // They mirror the stored style; a restored copy would only repeat it.
        for (View view : new View[] {titleEdit, textEdit, timeSwitch, actionSwitch}) view.setSaveEnabled(false);
        buildIcons();

        TextWatcher watcher = new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override public void afterTextChanged(Editable s) {
                if (binding) return;
                style.title = titleEdit.getText().toString();
                style.text = textEdit.getText().toString();
                changed(TYPING_PAUSE_MS);
            }
        };
        titleEdit.addTextChangedListener(watcher);
        textEdit.addTextChangedListener(watcher);
        timeSwitch.setOnCheckedChangeListener((view, checked) -> {
            if (binding) return;
            style.showTime = checked;
            changed(0L);
        });
        actionSwitch.setOnCheckedChangeListener((view, checked) -> {
            if (binding) return;
            style.showAction = checked;
            changed(0L);
        });
        activity.findViewById(R.id.notifResetBtn).setOnClickListener(v -> {
            NotificationStyle.reset(activity);
            bind();
            changed(0L);
        });
        activity.findViewById(R.id.notifSystemBtn).setOnClickListener(v -> openChannelSettings());
        bind();
    }

    /** Saves text still waiting for the typing pause. */
    void flush() {
        if (unsaved) apply();
    }

    void refresh() {
        boolean on = SettingsGuard.usePersistentNotification(activity);
        activity.findViewById(R.id.notifOptions).setVisibility(on ? View.VISIBLE : View.GONE);
        preview();
    }

    private void bind() {
        binding = true;
        style = NotificationStyle.load(activity);
        titleEdit.setText(style.title);
        textEdit.setText(style.text);
        timeSwitch.setChecked(style.showTime);
        actionSwitch.setChecked(style.showAction);
        binding = false;
        preview();
    }

    private void changed(long delayMs) {
        preview();
        unsaved = true;
        handler.removeCallbacks(apply);
        if (delayMs == 0L) apply();
        else handler.postDelayed(apply, delayMs);
    }

    private void apply() {
        handler.removeCallbacks(apply);
        unsaved = false;
        style.save(activity);
        if (SettingsGuard.isProtectionEnabled(activity) &&
                SettingsGuard.usePersistentNotification(activity)) {
            activity.startProtectionService();
        }
    }

    private void preview() {
        String title = style.title.trim();
        ((TextView) activity.findViewById(R.id.previewTitle))
                .setText(title.isEmpty() ? activity.getString(R.string.app_name) : title);
        ((TextView) activity.findViewById(R.id.previewText)).setText(NotificationStyle.pick(
                style.text, activity.getString(R.string.notification_active), false));
        ImageView icon = activity.findViewById(R.id.previewIcon);
        icon.setImageResource(NotificationStyle.ICONS[style.icon]);
        activity.findViewById(R.id.previewAction).setVisibility(style.showAction ? View.VISIBLE : View.GONE);
        TextView time = activity.findViewById(R.id.previewTime);
        time.setVisibility(style.showTime ? View.VISIBLE : View.GONE);
        long checkedAt = GuardLog.lastCheckAt(activity);
        time.setText(android.text.format.DateFormat.getTimeFormat(activity)
                .format(checkedAt == 0L ? System.currentTimeMillis() : checkedAt));

        int unselected = AppColors.get(activity, R.attr.pal_text_primary);
        for (int i = 0; i < NotificationStyle.ICONS.length; i++) {
            ImageView choice = (ImageView) icons.getChildAt(2 * i);
            boolean selected = i == style.icon;
            choice.setSelected(selected);
            choice.setImageTintList(ColorStateList.valueOf(selected ? Color.WHITE : unselected));
        }
    }

    private void buildIcons() {
        for (int i = 0; i < NotificationStyle.ICONS.length; i++) {
            final int index = i;
            if (i > 0) icons.addView(new Space(activity), new LinearLayout.LayoutParams(activity.dp(6), 1));
            ImageView choice = new ImageView(activity);
            choice.setImageResource(NotificationStyle.ICONS[i]);
            choice.setBackgroundResource(R.drawable.icon_choice_bg);
            choice.setPadding(0, activity.dp(12), 0, activity.dp(12));
            choice.setContentDescription(activity.getString(NotificationStyle.ICON_NAMES[i]));
            choice.setFocusable(true);
            choice.setOnClickListener(v -> {
                style.icon = index;
                changed(0L);
            });
            icons.addView(choice, new LinearLayout.LayoutParams(0, activity.dp(48), 1f));
        }
    }

    /** Hiding the icon or the lock-screen copy is up to Android, on the channel's own page. */
    private void openChannelSettings() {
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
            GuardService.ensureNotificationChannel(activity);
            try {
                activity.startActivity(new Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS)
                        .putExtra(Settings.EXTRA_APP_PACKAGE, activity.getPackageName())
                        .putExtra(Settings.EXTRA_CHANNEL_ID, GuardService.CHANNEL_ID));
                return;
            } catch (android.content.ActivityNotFoundException ignored) {}
        }
        activity.openNotificationSettings();
    }
}
