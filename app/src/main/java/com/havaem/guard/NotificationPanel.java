package com.havaem.guard;

import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.view.View;
import android.widget.EditText;
import android.widget.GridLayout;
import android.widget.ImageView;
import android.widget.Switch;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

/** The notification page: a live preview, and every choice applied as soon as it is made. */
final class NotificationPanel {
    private static final long TYPING_PAUSE_MS = 600L;

    private final MainActivity activity;
    private final EditText titleEdit;
    private final EditText textEdit;
    private final Switch timeSwitch;
    /** In the order of NotificationStyle.ACTION_LABELS. */
    private final Switch[] actionSwitches;
    private final GridLayout icons;
    private final GridLayout colors;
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
        actionSwitches = new Switch[] {
                activity.findViewById(R.id.notifActionSwitch),
                activity.findViewById(R.id.notifDiagnosticsSwitch),
                activity.findViewById(R.id.notifTurnOffSwitch)
        };
        icons = activity.findViewById(R.id.notifIcons);
        colors = activity.findViewById(R.id.notifColors);
        // They mirror the stored style; a restored copy would only repeat it.
        for (View view : new View[] {titleEdit, textEdit, timeSwitch}) view.setSaveEnabled(false);
        for (View view : actionSwitches) view.setSaveEnabled(false);
        buildChoices();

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
        for (int i = 0; i < actionSwitches.length; i++) {
            final int action = i;
            actionSwitches[i].setOnCheckedChangeListener((view, checked) -> {
                if (binding) return;
                style.actions[action] = checked;
                changed(0L);
            });
        }
        activity.findViewById(R.id.notifInsertTime).setOnClickListener(v -> insert(NotificationStyle.TIME));
        activity.findViewById(R.id.notifInsertRepairs).setOnClickListener(v -> insert(NotificationStyle.REPAIRS));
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
        for (int i = 0; i < actionSwitches.length; i++) actionSwitches[i].setChecked(style.actions[i]);
        binding = false;
        preview();
    }

    /** Puts a placeholder at the cursor of the title, or else into the text. */
    private void insert(String placeholder) {
        EditText field = titleEdit.hasFocus() ? titleEdit : textEdit;
        int from = field.length();
        int to = from;
        if (field.hasFocus()) {
            from = Math.min(field.getSelectionStart(), field.getSelectionEnd());
            to = Math.max(field.getSelectionStart(), field.getSelectionEnd());
        }
        field.getText().replace(from, to, placeholder);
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
        ((TextView) activity.findViewById(R.id.previewTitle)).setText(style.shownTitle(activity));
        ((TextView) activity.findViewById(R.id.previewText)).setText(
                style.shownText(activity, activity.getString(R.string.notification_active), false));
        ImageView icon = activity.findViewById(R.id.previewIcon);
        icon.setImageResource(NotificationStyle.ICONS[style.icon]);
        icon.setBackgroundTintList(style.color == 0 ? null : ColorStateList.valueOf(style.color));
        List<String> labels = new ArrayList<>();
        for (int i = 0; i < style.actions.length; i++) {
            if (style.actions[i]) labels.add(activity.getString(NotificationStyle.ACTION_LABELS[i]));
        }
        TextView action = activity.findViewById(R.id.previewAction);
        action.setText(TextUtils.join("     ", labels));
        action.setVisibility(labels.isEmpty() ? View.GONE : View.VISIBLE);
        TextView time = activity.findViewById(R.id.previewTime);
        time.setVisibility(style.showTime ? View.VISIBLE : View.GONE);
        long checkedAt = GuardLog.lastCheckAt(activity);
        time.setText(android.text.format.DateFormat.getTimeFormat(activity)
                .format(checkedAt == 0L ? System.currentTimeMillis() : checkedAt));

        int unselected = AppColors.get(activity, R.attr.pal_text_primary);
        for (int i = 0; i < NotificationStyle.ICONS.length; i++) {
            ImageView choice = (ImageView) icons.getChildAt(i);
            boolean selected = i == style.icon;
            choice.setSelected(selected);
            choice.setImageTintList(ColorStateList.valueOf(selected ? Color.WHITE : unselected));
        }
        for (int i = 0; i < NotificationStyle.COLORS.length; i++) {
            ImageView choice = (ImageView) colors.getChildAt(i);
            boolean selected = NotificationStyle.COLORS[i] == style.color;
            choice.setSelected(selected);
            choice.setImageResource(selected ? R.drawable.ic_stat_check : 0);
        }
    }

    private void buildChoices() {
        for (int i = 0; i < NotificationStyle.ICONS.length; i++) {
            final int index = i;
            ImageView choice = addChoice(icons, NotificationStyle.ICON_NAMES[i], () -> style.icon = index);
            choice.setImageResource(NotificationStyle.ICONS[i]);
            choice.setBackgroundResource(R.drawable.icon_choice_bg);
        }
        for (int i = 0; i < NotificationStyle.COLORS.length; i++) {
            final int color = NotificationStyle.COLORS[i];
            ImageView choice = addChoice(colors, NotificationStyle.COLOR_NAMES[i], () -> style.color = color);
            GradientDrawable swatch = new GradientDrawable();
            swatch.setColor(color == 0 ? AppColors.get(activity, R.attr.pal_surface_alt) : color);
            swatch.setCornerRadius(activity.dp(16));
            choice.setBackground(swatch);
            choice.setImageTintList(ColorStateList.valueOf(
                    color == 0 ? AppColors.get(activity, R.attr.pal_text_primary) : Color.WHITE));
        }
    }

    private ImageView addChoice(GridLayout grid, int nameRes, Runnable pick) {
        ImageView choice = new ImageView(activity);
        choice.setPadding(0, activity.dp(12), 0, activity.dp(12));
        choice.setContentDescription(activity.getString(nameRes));
        choice.setFocusable(true);
        choice.setOnClickListener(v -> {
            pick.run();
            changed(0L);
        });
        GridLayout.LayoutParams params = new GridLayout.LayoutParams(
                GridLayout.spec(GridLayout.UNDEFINED), GridLayout.spec(GridLayout.UNDEFINED, 1f));
        params.width = 0;
        params.height = activity.dp(48);
        int gap = activity.dp(3);
        params.setMargins(gap, gap, gap, gap);
        grid.addView(choice, params);
        return choice;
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
