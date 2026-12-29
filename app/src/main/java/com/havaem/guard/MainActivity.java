package com.havaem.guard;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ActivityInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.text.Spannable;
import android.text.SpannableStringBuilder;
import android.text.style.BackgroundColorSpan;
import android.text.style.StyleSpan;
import android.view.DisplayCutout;
import android.view.View;
import android.view.ViewTreeObserver;
import android.view.Window;
import android.view.WindowManager;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.OvershootInterpolator;
import android.view.inputmethod.InputMethodManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.NumberPicker;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.List;

public class MainActivity extends Activity {
    /** Opens the FCM diagnostics; sent by the button on the notification. */
    static final String ACTION_DIAGNOSTICS = "com.havaem.guard.DIAGNOSTICS";
    private static final String STATE_THEME_PANEL = "theme_panel_open";
    private static final String STATE_THEME_SCROLL = "theme_panel_scroll";
    private static final String[] LANGUAGE_CODES = {
            "system", "en", "vi"
    };

    private static final String STATE_PAGE = "page";
    private static final String STATE_HOME_SCROLL = "home_scroll";
    private static final String STATE_ENABLE_PENDING = "enable_pending";
    // HyperOS hides whether these are set, so opening them once counts as done.
    private static final String KEY_AUTOSTART_SEEN = "autostart_seen";
    private static final String KEY_BATTERY_SEEN = "battery_seen";
    private static final String KEY_PLAY_STORE_SEEN = "play_store_seen";
    private static final String KEY_SETUP_SHOWN = "setup_shown";

    /** Same order as R.array.interval_entries, whose extra last entry asks for a number. */
    private static final int[] CHECK_MINUTES = {15, 30, 60};
    /** Same order as R.array.text_size_entries. */
    private static final int[] TEXT_PERCENTS = {90, 100, 115, 130};

    /** Pages share one scroll view; only one is visible. The first is Home. */
    private static final int[] PAGES = {
            R.id.pageHome, R.id.pageNotification, R.id.pageApps,
            R.id.pageHelp, R.id.pageAppearance, R.id.pageTools, R.id.pageSetup
    };
    private static final int[] PAGE_TITLES = {
            R.string.app_name, R.string.persistent_notification, R.string.fcm_apps_title,
            R.string.help_title, R.string.appearance_title, R.string.tools_title, R.string.setup_title
    };
    private static final int[] PAGE_ROWS = {
            0, R.id.rowNotification, R.id.rowApps, R.id.rowHelp, R.id.rowAppearance, R.id.rowTools,
            R.id.rowSetup // On the help page.
    };
    private static final int[] PAGE_ICONS = {
            0, R.drawable.ic_stat_bell, R.drawable.ic_apps,
            R.drawable.ic_help, R.drawable.ic_palette, R.drawable.ic_tools, 0
    };
    private static final int PAGE_HOME = 0;
    private static final int PAGE_APPS = 2;
    private static final int PAGE_SETUP = 6;

    private EditText keyEdit;
    private EditText itemEdit;
    private ScrollView scroll;
    private View contentRoot;
    private GlassBackdropView headerBackdrop;
    private ImageView statusMark;
    private TextView statusHeadline;
    private TextView statusMessage;
    private Button primaryBtn;
    /** Filled most severe first. */
    private View[] statusTiles;
    private TextView currentValueText;
    private View languageButton;
    private View themeButton;
    private ThemePanel themePanel;
    private FcmAppsPanel fcmAppsPanel;
    private NotificationPanel notificationPanel;
    private UpdatePanel updatePanel;
    private TextView guardActivityText;
    private Switch protectionSwitch;
    private Switch notificationSwitch;
    private Switch sleepSwitch;
    private RadioGroup appearanceGroup;
    private Switch glassSwitch;
    private TextView glassSummary;
    private boolean suppressGlassCallbacks = false;
    private boolean suppressSwitchCallbacks = false;
    private boolean suppressAppearanceCallbacks = false;
    /** Night bit of the configuration this page was built for. */
    private int shownNightMode;
    private boolean notificationAccessPending = false;
    /** Protection was asked for but needs the permission first; turn it on once granted. */
    private boolean enablePending;
    private int page = PAGE_HOME;
    private int homeScroll;
    private int shownTone = -1;

    private final Handler uiHandler = new Handler(Looper.getMainLooper());
    /** The service checks shortly after the page opens; show its result when it arrives. */
    private final SharedPreferences.OnSharedPreferenceChangeListener guardLogListener = (prefs, key) -> {
        if (key == null || GuardLog.KEY_CHECK_UPTIME.equals(key)) return;
        // Protection can also be turned off from the notification while the page is open.
        if (key.startsWith(GuardLog.KEY_PREFIX) || SettingsGuard.PREF_ENABLED.equals(key)) refreshStatus(null);
    };
    private final Runnable notificationAccessFollowUp = new Runnable() {
        @Override public void run() {
            if (!notificationAccessPending || !hasWindowFocus()) return;
            if (SettingsGuard.usePersistentNotification(MainActivity.this) &&
                    !GuardService.canShowPersistentNotification(MainActivity.this)) {
                notificationAccessPending = false;
                openNotificationSettings();
            } else {
                notificationAccessPending = false;
            }
        }
    };

    @Override protected void attachBaseContext(Context newBase) {
        Context localized = LocaleHelper.apply(newBase);
        super.attachBaseContext(ThemeHelper.apply(localized));
    }

    @Override protected void onCreate(Bundle savedInstanceState) {
        // The palette overlays the pal_* colours of AppTheme before anything is inflated.
        Palettes.apply(this, getTheme(), Palettes.current(this));
        super.onCreate(savedInstanceState);
        shownNightMode = getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK;
        // A recreated activity can keep its window, so set the background explicitly.
        getWindow().setBackgroundDrawable(new ColorDrawable(AppColors.get(this, R.attr.pal_bg)));
        LocaleHelper.migrateLegacyPreference(this);
        configureFullEdgeToEdge();
        setContentView(R.layout.activity_main);
        PageTransition.playPending(this);
        applySystemBarInsets();
        bindViews();
        loadConfigIntoFields();
        setupLanguagePicker();
        setupIntervalPicker();
        setupThemePicker();
        ((TextView) findViewById(R.id.pageTitle)).setTypeface(Fonts.title());
        statusHeadline.setTypeface(Fonts.title());
        setupTextSizePicker();
        setupAppearance();
        setupBlackBackground();
        setupGlassMaterial();
        setupSwitches();
        bindActions();
        setupPages();
        if (savedInstanceState != null) {
            enablePending = savedInstanceState.getBoolean(STATE_ENABLE_PENDING);
            homeScroll = savedInstanceState.getInt(STATE_HOME_SCROLL);
            showPage(savedInstanceState.getInt(STATE_PAGE), false);
        } else if (!isSeen(KEY_SETUP_SHOWN)) {
            markSeen(KEY_SETUP_SHOWN);
            if (!SettingsGuard.isProtectionEnabled(this)) showPage(PAGE_SETUP, false);
        }
        if (savedInstanceState != null && savedInstanceState.getBoolean(STATE_THEME_PANEL)) {
            // Recreated for a theme switch: keep the picker open, scrolled where it was.
            themePanel.restoreScrollX(savedInstanceState.getInt(STATE_THEME_SCROLL, -1));
            themePanel.show(false);
        }
        if (savedInstanceState == null && ACTION_DIAGNOSTICS.equals(getIntent().getAction())) openFcmDiagnostics();
        // refreshStatus() runs in onResume(), which always follows onCreate().
    }

    /**
     * uiMode is handled here (see the manifest) so that a system dark-mode switch while
     * the page follows the system crossfades like an in-app switch instead of flashing.
     */
    @Override public void onConfigurationChanged(Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        int night = newConfig.uiMode & Configuration.UI_MODE_NIGHT_MASK;
        if (night != shownNightMode && ThemeHelper.MODE_SYSTEM.equals(ThemeHelper.getMode(this))) {
            shownNightMode = night;
            PageTransition.recreate(this);
        }
    }

    @Override protected void onPause() {
        notificationPanel.flush();
        getSharedPreferences(SettingsGuard.PREFS, MODE_PRIVATE)
                .unregisterOnSharedPreferenceChangeListener(guardLogListener);
        // Android is about to recreate the page itself (see PageTransition.captureForRelaunch).
        if (isChangingConfigurations()) PageTransition.captureForRelaunch(this);
        super.onPause();
    }

    @Override protected void onResume() {
        super.onResume();
        configureFullEdgeToEdge();
        SharedPreferences prefs = getSharedPreferences(SettingsGuard.PREFS, MODE_PRIVATE);
        prefs.registerOnSharedPreferenceChangeListener(guardLogListener);
        if (enablePending && Settings.System.canWrite(this)) setProtection(true);
        // In every mode: HyperOS may have stopped the service, and a repeated start is cheap.
        if (SettingsGuard.isProtectionEnabled(this)) startProtectionService();
        refreshStatus(null);
        fcmAppsPanel.recheckAutostart();
        updatePanel.onResume();
        // Battery saver may have been toggled while we were away; apply after attach so
        // the vendor blur is set on views that already have a render node.
        headerBackdrop.post(this::updateGlassMaterial);
    }

    @Override protected void onDestroy() {
        fcmAppsPanel.destroy();
        uiHandler.removeCallbacksAndMessages(null);
        super.onDestroy();
    }

    @Override public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) {
            configureFullEdgeToEdge();
            if (notificationAccessPending) {
                uiHandler.removeCallbacks(notificationAccessFollowUp);
                uiHandler.postDelayed(notificationAccessFollowUp, 250L);
            }
        }
    }

    private void bindViews() {
        keyEdit = findViewById(R.id.keyEdit);
        itemEdit = findViewById(R.id.itemEdit);
        scroll = findViewById(R.id.scroll);
        contentRoot = findViewById(R.id.contentRoot);
        headerBackdrop = findViewById(R.id.headerBackdrop);
        statusMark = findViewById(R.id.statusMark);
        statusHeadline = findViewById(R.id.statusHeadline);
        statusMessage = findViewById(R.id.statusMessage);
        primaryBtn = findViewById(R.id.primaryBtn);
        statusTiles = new View[] {
                findViewById(R.id.statusTile1), findViewById(R.id.statusTile2),
                findViewById(R.id.statusTile3), findViewById(R.id.statusTile4),
                findViewById(R.id.statusTile5), findViewById(R.id.statusTile6)
        };
        currentValueText = findViewById(R.id.currentValueText);
        languageButton = findViewById(R.id.languageButton);
        themeButton = findViewById(R.id.themeButton);
        fcmAppsPanel = new FcmAppsPanel(this);
        notificationPanel = new NotificationPanel(this);
        updatePanel = new UpdatePanel(this);
        guardActivityText = findViewById(R.id.guardActivityText);
        protectionSwitch = findViewById(R.id.protectionSwitch);
        notificationSwitch = findViewById(R.id.notificationSwitch);
        sleepSwitch = findViewById(R.id.sleepSwitch);
        appearanceGroup = findViewById(R.id.appearanceGroup);
        glassSwitch = findViewById(R.id.glassSwitch);
        glassSummary = findViewById(R.id.glassSummary);
    }

    private void loadConfigIntoFields() {
        keyEdit.setText(SettingsGuard.getConfiguredKey(this));
        itemEdit.setText(SettingsGuard.getConfiguredRequiredItem(this));
    }

    private void setupLanguagePicker() {
        String languageName = currentLanguageName();
        View setupRow = findViewById(R.id.setupLanguage);
        bindMenuRow(languageButton, R.drawable.ic_language, R.string.language, languageName);
        bindMenuRow(setupRow, R.drawable.ic_language, R.string.language, languageName);
        setupRow.setOnClickListener(v -> languageButton.performClick());
        languageButton.setOnClickListener(v -> {
            if (Build.VERSION.SDK_INT >= 33) {
                try {
                    Intent intent = new Intent(
                            Settings.ACTION_APP_LOCALE_SETTINGS,
                            Uri.parse("package:" + getPackageName())
                    );
                    startActivity(intent);
                    return;
                } catch (Throwable ignored) {}
            }
            showLegacyLanguagePicker();
        });
    }

    /** Native name of the language the UI is actually shown in (resolves "system"). */
    private String currentLanguageName() {
        String code = LocaleHelper.getLanguage(this);
        if ("system".equals(code)) {
            java.util.Locale shown = Build.VERSION.SDK_INT >= Build.VERSION_CODES.N
                    ? getResources().getConfiguration().getLocales().get(0)
                    : getResources().getConfiguration().locale;
            code = LocaleHelper.normalize(shown == null ? null : shown.toLanguageTag());
            if ("system".equals(code)) code = "en"; // Unsupported locales fall back to English.
        }
        String[] names = getResources().getStringArray(R.array.language_entries);
        for (int i = 1; i < LANGUAGE_CODES.length && i < names.length; i++) {
            if (LANGUAGE_CODES[i].equals(code)) return names[i];
        }
        return getString(R.string.language);
    }

    private void showLegacyLanguagePicker() {
        String lang = LocaleHelper.getLanguage(this);
        int checked = 0;
        for (int i = 0; i < LANGUAGE_CODES.length; i++) {
            if (LANGUAGE_CODES[i].equals(lang)) {
                checked = i;
                break;
            }
        }

        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle(R.string.language)
                .setSingleChoiceItems(R.array.language_entries, checked, (d, which) -> {
                    d.dismiss();
                    if (which < 0 || which >= LANGUAGE_CODES.length || LANGUAGE_CODES[which].equals(lang)) {
                        return;
                    }
                    LocaleHelper.setLanguage(this, LANGUAGE_CODES[which]);
                    if (Build.VERSION.SDK_INT < 33) PageTransition.recreate(this);
                })
                .setNegativeButton(android.R.string.cancel, null)
                .create();
        dialog.show();
    }

    private void setupIntervalPicker() {
        View row = findViewById(R.id.intervalRow);
        row.findViewById(R.id.rowIcon).setVisibility(View.GONE);
        row.setPadding(0, row.getPaddingTop(), 0, row.getPaddingBottom());
        String[] names = getResources().getStringArray(R.array.interval_entries);
        int minutes = SettingsGuard.checkMinutes(this);
        int custom = CHECK_MINUTES.length;
        int selected = custom;
        for (int i = 0; i < CHECK_MINUTES.length; i++) {
            if (CHECK_MINUTES[i] == minutes) selected = i;
        }
        int checked = selected;
        String shown = checked == custom ? getString(R.string.interval_minutes, minutes) : names[checked];
        bindMenuRow(row, 0, R.string.check_interval, shown);
        View setupRow = findViewById(R.id.setupInterval);
        bindMenuRow(setupRow, R.drawable.ic_tools, R.string.check_interval, shown);
        setupRow.setOnClickListener(v -> row.performClick());
        row.setOnClickListener(v -> new AlertDialog.Builder(this)
                .setTitle(R.string.check_interval)
                .setSingleChoiceItems(names, checked, (d, which) -> {
                    d.dismiss();
                    if (which == custom) askCheckMinutes(minutes);
                    else if (which != checked) applyCheckMinutes(CHECK_MINUTES[which]);
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show());
    }

    private void askCheckMinutes(int current) {
        NumberPicker picker = new NumberPicker(this);
        picker.setMinValue(SettingsGuard.MIN_CHECK_MINUTES);
        picker.setMaxValue(SettingsGuard.MAX_CHECK_MINUTES);
        picker.setValue(current);
        picker.setWrapSelectorWheel(false);
        new AlertDialog.Builder(this)
                .setTitle(R.string.interval_custom_title)
                .setView(picker)
                .setPositiveButton(android.R.string.ok, (d, which) -> {
                    picker.clearFocus(); // Takes over a number that is still being typed.
                    applyCheckMinutes(picker.getValue());
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    private void applyCheckMinutes(int minutes) {
        SettingsGuard.setCheckMinutes(this, minutes);
        if (SettingsGuard.isProtectionEnabled(this)) startProtectionService();
        setupIntervalPicker();
    }

    private void setupThemePicker() {
        bindMenuRow(themeButton, R.drawable.ic_palette, R.string.theme_title,
                getString(Palettes.NAMES[Palettes.current(this)]));
        themePanel = new ThemePanel(this, themeButton, this::onThemePicked);
        themeButton.setOnClickListener(v -> themePanel.show(true));
    }

    private void setupTextSizePicker() {
        View row = findViewById(R.id.textSizeButton);
        String[] names = getResources().getStringArray(R.array.text_size_entries);
        int selected = 1;
        for (int i = 0; i < TEXT_PERCENTS.length; i++) {
            if (TEXT_PERCENTS[i] == ThemeHelper.getTextPercent(this)) selected = i;
        }
        int checked = selected;
        bindMenuRow(row, R.drawable.ic_text_size, R.string.text_size, names[checked]);
        row.setOnClickListener(v -> new AlertDialog.Builder(this)
                .setTitle(R.string.text_size)
                .setSingleChoiceItems(names, checked, (d, which) -> {
                    d.dismiss();
                    if (which == checked) return;
                    ThemeHelper.setTextPercent(this, TEXT_PERCENTS[which]);
                    PageTransition.recreate(this);
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show());
    }

    /**
     * Applies a theme with the panel left open: the page is recreated under the same
     * crossfade and the panel comes back, so themes can be compared one after another.
     */
    private void onThemePicked(int index) {
        if (index == Palettes.current(this)) return;
        ThemeHelper.setPalette(this, Palettes.IDS[index]);
        themePanel.select(index);
        PageTransition.recreate(this);
    }

    @Override public void onBackPressed() {
        if (themePanel != null && themePanel.isOpen()) {
            themePanel.dismiss();
            return;
        }
        if (page != PAGE_HOME) {
            showPage(PAGE_HOME, true);
            return;
        }
        super.onBackPressed();
    }

    @Override protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putInt(STATE_PAGE, page);
        outState.putInt(STATE_HOME_SCROLL, homeScroll);
        outState.putBoolean(STATE_ENABLE_PENDING, enablePending);
        outState.putBoolean(STATE_THEME_PANEL, themePanel != null && themePanel.isOpen());
        if (themePanel != null) outState.putInt(STATE_THEME_SCROLL, themePanel.scrollX());
    }

    private void setupPages() {
        findViewById(R.id.backButton).setOnClickListener(v -> showPage(PAGE_HOME, true));
        for (int i = 1; i < PAGES.length; i++) {
            final int target = i;
            bindMenuRow(findViewById(PAGE_ROWS[i]), PAGE_ICONS[i], PAGE_TITLES[i], "");
            findViewById(PAGE_ROWS[i]).setOnClickListener(v -> showPage(target, true));
        }
        bindMenuRow(findViewById(R.id.rowUpdate), R.drawable.ic_update, R.string.update_title, "");
        findViewById(R.id.rowSetup).findViewById(R.id.rowIcon).setVisibility(View.GONE); // Like its neighbours.
        int accent = AppColors.get(this, R.attr.pal_blue);
        ((ImageView) findViewById(R.id.rowNotification).findViewById(R.id.rowIcon))
                .setImageTintList(ColorStateList.valueOf(accent));
        setRowSubtitle(R.id.rowAppearance,
                getString(Palettes.NAMES[Palettes.current(this)]) + " · " + currentLanguageName());
        // The frosted band shows what is behind it, so it is redrawn whenever that moves.
        scroll.getViewTreeObserver().addOnScrollChangedListener(headerBackdrop::invalidate);
    }

    private void showPage(int next, boolean animate) {
        if (page == PAGE_HOME && next != PAGE_HOME && animate) homeScroll = scroll.getScrollY();
        boolean forward = next != PAGE_HOME;
        page = next;
        for (int i = 0; i < PAGES.length; i++) {
            findViewById(PAGES[i]).setVisibility(i == next ? View.VISIBLE : View.GONE);
        }
        TextView title = findViewById(R.id.pageTitle);
        title.setText(PAGE_TITLES[next]);
        findViewById(R.id.backButton).setVisibility(forward ? View.VISIBLE : View.GONE);
        if (next == PAGE_APPS) fcmAppsPanel.onShown();
        if (!animate) return; // Being restored: the scroll view restores its own position.

        contentRoot.requestFocus(); // Leaves a text field, so its keyboard can go.
        InputMethodManager keyboard = (InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
        keyboard.hideSoftInputFromWindow(scroll.getWindowToken(), 0);
        title.announceForAccessibility(title.getText());
        refreshStatus(null);
        final int target = forward ? 0 : homeScroll;
        scroll.getViewTreeObserver().addOnPreDrawListener(new ViewTreeObserver.OnPreDrawListener() {
            @Override public boolean onPreDraw() {
                scroll.getViewTreeObserver().removeOnPreDrawListener(this);
                scroll.scrollTo(0, target);
                return true;
            }
        });
        contentRoot.animate().cancel();
        contentRoot.setAlpha(0f);
        contentRoot.setTranslationX(dp(forward ? 28 : -28));
        contentRoot.animate().alpha(1f).translationX(0f).setDuration(220L)
                .setInterpolator(new DecelerateInterpolator(1.6f)).start();
    }

    private void bindMenuRow(View row, int iconRes, int titleRes, String subtitle) {
        ((ImageView) row.findViewById(R.id.rowIcon)).setImageResource(iconRes);
        ((TextView) row.findViewById(R.id.rowTitle)).setText(titleRes);
        setSubtitle(row, subtitle);
    }

    private void bindHelpRow(int rowId, int titleRes, int hintRes, Runnable action) {
        View row = findViewById(rowId);
        row.findViewById(R.id.rowIcon).setVisibility(View.GONE);
        bindMenuRow(row, 0, titleRes, getString(hintRes));
        row.setOnClickListener(v -> action.run());
    }

    private void bindSetupRow(int rowId, int titleRes, boolean done, int doneRes, Runnable action) {
        View row = findViewById(rowId);
        bindMenuRow(row, done ? R.drawable.ic_stat_check : R.drawable.ic_stat_dot, titleRes,
                getString(done ? doneRes : R.string.setup_row_todo));
        ((ImageView) row.findViewById(R.id.rowIcon)).setImageTintList(ColorStateList.valueOf(
                AppColors.get(this, toneText(done ? TONE_GOOD : TONE_NEUTRAL))));
        row.setOnClickListener(v -> action.run());
    }

    private boolean isSeen(String key) {
        return getSharedPreferences(SettingsGuard.PREFS, MODE_PRIVATE).getBoolean(key, false);
    }

    private void markSeen(String key) {
        getSharedPreferences(SettingsGuard.PREFS, MODE_PRIVATE).edit().putBoolean(key, true).apply();
    }

    private void setRowSubtitle(int rowId, String text) {
        setSubtitle(findViewById(rowId), text);
    }

    private static void setSubtitle(View row, String text) {
        TextView subtitle = row.findViewById(R.id.rowSubtitle);
        subtitle.setText(text);
        subtitle.setVisibility(text.isEmpty() ? View.GONE : View.VISIBLE);
    }

    private void setupAppearance() {
        // Segment labels: primary when selected, secondary otherwise (palette-aware).
        ColorStateList segmentText = new ColorStateList(
                new int[][] {{android.R.attr.state_checked}, {}},
                new int[] {
                        AppColors.get(this, R.attr.pal_text_primary),
                        AppColors.get(this, R.attr.pal_text_secondary)
                });
        for (int id : new int[] {R.id.themeSystem, R.id.themeLight, R.id.themeDark}) {
            ((RadioButton) findViewById(id)).setTextColor(segmentText);
        }

        String mode = ThemeHelper.getMode(this);
        suppressAppearanceCallbacks = true;
        if (ThemeHelper.MODE_DARK.equals(mode)) {
            appearanceGroup.check(R.id.themeDark);
        } else if (ThemeHelper.MODE_LIGHT.equals(mode)) {
            appearanceGroup.check(R.id.themeLight);
        } else {
            appearanceGroup.check(R.id.themeSystem);
        }
        suppressAppearanceCallbacks = false;

        appearanceGroup.setOnCheckedChangeListener((group, checkedId) -> {
            if (suppressAppearanceCallbacks) return;
            String next;
            if (checkedId == R.id.themeDark) next = ThemeHelper.MODE_DARK;
            else if (checkedId == R.id.themeLight) next = ThemeHelper.MODE_LIGHT;
            else next = ThemeHelper.MODE_SYSTEM;

            if (!next.equals(ThemeHelper.getMode(this))) {
                ThemeHelper.setMode(this, next);
                PageTransition.recreate(this);
            }
        });
    }

    private void setupBlackBackground() {
        Switch black = findViewById(R.id.blackSwitch);
        black.setSaveEnabled(false); // Mirrors the stored choice; a restored copy would recreate again.
        black.setChecked(ThemeHelper.isBlackEnabled(this));
        black.setOnCheckedChangeListener((view, checked) -> {
            ThemeHelper.setBlackEnabled(this, checked);
            if (ThemeHelper.isDark(this)) PageTransition.recreate(this);
        });
    }

    private void setupGlassMaterial() {
        boolean supported = HyperOsMaterial.isDeviceSupported();
        suppressGlassCallbacks = true;
        glassSwitch.setChecked(supported && ThemeHelper.isGlassEnabled(this));
        suppressGlassCallbacks = false;
        glassSwitch.setEnabled(supported);
        glassSummary.setVisibility(supported ? View.GONE : View.VISIBLE);

        glassSwitch.setOnCheckedChangeListener((buttonView, checked) -> {
            if (suppressGlassCallbacks) return;
            ThemeHelper.setGlassEnabled(this, checked);
            PageTransition.crossfade(this, headerBackdrop.getHeight(), this::updateGlassMaterial);
        });
    }

    private void updateGlassMaterial() {
        if (isFinishing() || isDestroyed()) return;
        boolean wanted = HyperOsMaterial.isDeviceSupported() &&
                ThemeHelper.isGlassEnabled(this) &&
                HyperOsMaterial.isAllowedNow(this);
        int base = AppColors.get(this, R.attr.pal_bg);
        if (wanted && headerBackdrop.isHardwareAccelerated()) {
            int glass = 0xB8000000 | base & 0xFFFFFF; // 72% of whatever the background is now.
            headerBackdrop.enableGlass(findViewById(R.id.root), dp(30), base, glass, dp(20), contentRoot);
        } else {
            headerBackdrop.showSolid(base, dp(20));
        }
    }

    private void setupSwitches() {
        suppressSwitchCallbacks = true;
        protectionSwitch.setChecked(SettingsGuard.isProtectionEnabled(this));
        notificationSwitch.setChecked(SettingsGuard.usePersistentNotification(this));
        suppressSwitchCallbacks = false;

        protectionSwitch.setOnCheckedChangeListener((buttonView, checked) -> {
            if (suppressSwitchCallbacks) return;

            setProtection(checked);
        });

        sleepSwitch.setChecked(SleepGuard.isEnabled(this));
        sleepSwitch.setOnCheckedChangeListener((buttonView, checked) -> {
            SleepGuard.setEnabled(this, checked);
            SleepReceiver.update(this);
            if (!checked) {
                SleepGuard.release(this);
            } else if (SettingsGuard.isProtectionEnabled(this) && SettingsGuard.repair(this).changed) {
                FcmReconnect.kick(this);
            }
        });

        bindReconnectSwitch(R.id.reconnectUnlockSwitch, SettingsGuard.RECONNECT_ON_UNLOCK);
        bindReconnectSwitch(R.id.reconnectNetworkSwitch, SettingsGuard.RECONNECT_ON_NETWORK);

        notificationSwitch.setOnCheckedChangeListener((buttonView, checked) -> {
            if (suppressSwitchCallbacks) return;
            SettingsGuard.setPersistentNotification(this, checked);
            if (checked) {
                ensurePersistentNotificationAccess();
            } else {
                notificationAccessPending = false;
                uiHandler.removeCallbacks(notificationAccessFollowUp);
            }
            if (SettingsGuard.isProtectionEnabled(this)) startProtectionService();
            refreshStatus(null);
        });
    }

    private void bindReconnectSwitch(int id, String trigger) {
        Switch view = findViewById(id);
        view.setChecked(SettingsGuard.reconnects(this, trigger));
        view.setOnCheckedChangeListener((v, checked) -> SettingsGuard.setReconnects(this, trigger, checked));
    }

    /** Turning protection on without the permission asks for it, then continues on return. */
    private void setProtection(boolean on) {
        enablePending = false;
        if (on && !Settings.System.canWrite(this)) {
            enablePending = true;
            refreshStatus(null);
            openWriteSettings();
            return;
        }
        if (on) {
            SettingsGuard.setProtectionEnabled(this, true);
            if (SettingsGuard.usePersistentNotification(this)) ensurePersistentNotificationAccess();
            startProtectionService();
            if (SettingsGuard.repair(this).changed) FcmReconnect.kick(this);
        } else {
            GuardService.turnOff(this);
        }
        refreshStatus(null);
    }

    private void bindActions() {
        findViewById(R.id.saveBtn).setOnClickListener(v -> {
            SettingsGuard.saveConfig(this, keyEdit.getText().toString(), itemEdit.getText().toString());
            loadConfigIntoFields();
            if (SettingsGuard.isProtectionEnabled(this)) startProtectionService();
            toast(getString(R.string.saved));
            refreshStatus(null);
        });

        findViewById(R.id.protectNowBtn).setOnClickListener(v -> {
            SettingsGuard.Result result = SettingsGuard.repair(this);
            if (result.changed) FcmReconnect.kick(this);
            toast(result.message);
            refreshStatus(null);
        });

        findViewById(R.id.wakeBtn).setOnClickListener(v -> {
            FcmReconnect.kick(this);
            toast(getString(R.string.wake_sent));
        });

        findViewById(R.id.diagBtn).setOnClickListener(v -> openFcmDiagnostics());
        // "No restrictions" on the Play Store is HyperOS's switch for its Play services firewall.
        bindHelpRow(R.id.helpPlayStore, R.string.help_play_store, R.string.help_play_store_hint,
                this::openPlayStoreBatterySettings);
        findViewById(R.id.setupDone).setOnClickListener(v -> showPage(PAGE_HOME, true));
        bindHelpRow(R.id.helpSleepMode, R.string.help_sleep_mode, R.string.help_sleep_mode_hint,
                () -> startActivity(new Intent(Settings.ACTION_SETTINGS)));
        bindHelpRow(R.id.helpDiagnostics, R.string.open_fcm_diag, R.string.help_diagnostics_hint,
                this::openFcmDiagnostics);
        findViewById(R.id.openAutostartBtn).setOnClickListener(v -> {
            if (!HyperOsSettings.openAutoStartManager(this)) {
                toast(getString(R.string.autostart_manager_unavailable));
            }
        });
    }

    void startProtectionService() {
        Intent service = new Intent(this, GuardService.class);
        try {
            boolean persistent = SettingsGuard.usePersistentNotification(this);
            if (persistent) GuardService.ensureNotificationChannel(this);

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && persistent) {
                startForegroundService(service);
            } else {
                startService(service);
            }
        } catch (Throwable t) {
            toast(t.getClass().getSimpleName());
        }
    }

    private void ensurePersistentNotificationAccess() {
        boolean createdNow = GuardService.ensureNotificationChannel(this);
        if (GuardService.canShowPersistentNotification(this)) {
            notificationAccessPending = false;
            return;
        }

        notificationAccessPending = true;
        uiHandler.removeCallbacks(notificationAccessFollowUp);
        if (createdNow) {
            uiHandler.postDelayed(notificationAccessFollowUp, 900L);
        } else {
            notificationAccessPending = false;
            openNotificationSettings();
        }
    }

    void openNotificationSettings() {
        try {
            Intent intent;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                intent = new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS);
                intent.putExtra(Settings.EXTRA_APP_PACKAGE, getPackageName());
            } else {
                intent = new Intent(
                        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        Uri.parse("package:" + getPackageName())
                );
            }
            startActivity(intent);
        } catch (Throwable ignored) {}
    }

    private void openWriteSettings() {
        Intent intent = new Intent(
                Settings.ACTION_MANAGE_WRITE_SETTINGS,
                Uri.parse("package:" + getPackageName())
        );
        startActivity(intent);
    }

    private void openFcmDiagnostics() {
        String[] knownActivities = {
                "com.google.android.gms.gcm.GcmDiagnostics",
                "com.google.android.gms.gtalkservice.diagnostics.GTalkServiceDiagnostics"
        };
        for (String className : knownActivities) {
            if (startGooglePlayServicesActivity(className)) return;
        }

        try {
            PackageInfo info = getPackageManager().getPackageInfo(
                    "com.google.android.gms", PackageManager.GET_ACTIVITIES);
            if (info.activities != null) {
                for (ActivityInfo activity : info.activities) {
                    String name = activity.name;
                    if (name == null) continue;
                    String lower = name.toLowerCase(java.util.Locale.ROOT);
                    if ((lower.contains("gcm") || lower.contains("fcm") || lower.contains("gtalk")) &&
                            lower.contains("diagnostic")) {
                        if (startGooglePlayServicesActivity(name)) return;
                    }
                }
            }
        } catch (Throwable ignored) {}

        toast(getString(R.string.diagnostics_unavailable));
    }

    private boolean startGooglePlayServicesActivity(String className) {
        try {
            Intent intent = new Intent();
            intent.setClassName("com.google.android.gms", className);
            intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP);
            startActivity(intent);
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }

    void refreshStatus(String firstLine) {
        boolean canWrite = Settings.System.canWrite(this);
        boolean enabled = SettingsGuard.isProtectionEnabled(this);
        boolean notification = SettingsGuard.usePersistentNotification(this);
        String current = SettingsGuard.read(this);
        boolean present = SettingsGuard.hasRequiredItem(this, current);

        suppressSwitchCallbacks = true;
        protectionSwitch.setChecked(enabled);
        notificationSwitch.setChecked(notification);
        suppressSwitchCallbacks = false;

        // HAVAEMGuard itself must not be frozen by HyperOS, or nothing repairs the whitelist
        // when GMS is removed: it should be on the no-restrict list (HyperOS keeps apps set
        // to battery "No restrictions" there) and its Autostart must not be off. An
        // unreadable Autostart state is not treated as off.
        String self = getPackageName();
        boolean selfWhitelisted = SettingsGuard.containsPackage(current, self);
        AutostartStatusReader.Status selfAutostart = AutostartStatusReader.check(this, self);
        boolean selfAutostartOff = selfAutostart == AutostartStatusReader.Status.DISABLED ||
                selfAutostart == AutostartStatusReader.Status.PARTIAL;

        boolean visibleForeground = notification && enabled && GuardService.canShowPersistentNotification(this);

        List<Step> steps = new ArrayList<>();
        if (!canWrite) {
            steps.add(new Step(R.string.step_permission, R.string.step_permission_button, () -> setProtection(true)));
        } else if (!enabled) {
            steps.add(new Step(R.string.step_enable, R.string.step_enable_button, () -> setProtection(true)));
        } else if (!present) {
            steps.add(new Step(R.string.step_repair, R.string.step_repair_button, this::checkNow));
        } else if (!selfWhitelisted) {
            steps.add(new Step(R.string.step_battery, R.string.step_battery_button, this::openOwnBatterySettings));
        }
        if (selfAutostartOff) {
            steps.add(new Step(R.string.step_autostart, R.string.step_autostart_button, this::openOwnAutostartSettings));
        }
        if (enabled && notification && !visibleForeground) {
            steps.add(new Step(R.string.step_notification, R.string.step_notification_button, this::openNotificationSettings));
        }
        // HyperOS may hide the state, so ask once for a look instead of nagging.
        boolean askAutostart = selfAutostart == AutostartStatusReader.Status.UNKNOWN &&
                !isSeen(KEY_AUTOSTART_SEEN);
        showHome(enabled, steps, askAutostart, firstLine);
        bindSetupRow(R.id.setupEnable, R.string.step_enable, canWrite && enabled, R.string.setup_row_done,
                () -> setProtection(true));
        bindSetupRow(R.id.setupAutostart, R.string.step_autostart, !selfAutostartOff && !askAutostart,
                selfAutostart == AutostartStatusReader.Status.ENABLED ? R.string.setup_row_done : R.string.setup_row_opened,
                this::openOwnAutostartSettings);
        bindSetupRow(R.id.setupBattery, R.string.step_battery, isSeen(KEY_BATTERY_SEEN),
                R.string.setup_row_opened, this::openOwnBatterySettings);
        bindSetupRow(R.id.setupPlayStore, R.string.help_play_store, isSeen(KEY_PLAY_STORE_SEEN),
                R.string.setup_row_opened, this::openPlayStoreBatterySettings);

        guardActivityText.setText(GuardLog.describe(this));
        int autostartTone = selfAutostart == AutostartStatusReader.Status.ENABLED ? TONE_GOOD
                : selfAutostart == AutostartStatusReader.Status.UNKNOWN ? TONE_NEUTRAL : TONE_BAD;

        List<StatusItem> items = new ArrayList<>();
        items.add(new StatusItem(R.string.status_label_permission,
                canWrite ? R.string.status_value_granted : R.string.status_value_not_granted,
                canWrite ? TONE_GOOD : TONE_BAD,
                canWrite ? null : v -> openWriteSettings()));
        items.add(new StatusItem(R.string.status_label_protection,
                enabled ? R.string.status_value_enabled : R.string.status_value_disabled,
                enabled ? TONE_GOOD : TONE_WARN, null));
        items.add(new StatusItem(R.string.status_label_required_item,
                present ? R.string.status_value_yes : R.string.status_value_no,
                present ? TONE_GOOD : TONE_BAD, null));
        items.add(new StatusItem(R.string.status_label_background_mode,
                visibleForeground ? R.string.status_value_foreground : R.string.status_value_quiet,
                visibleForeground ? TONE_GOOD : notification ? TONE_WARN : TONE_NEUTRAL,
                visibleForeground || !notification ? null : v -> openNotificationSettings()));
        items.add(new StatusItem(R.string.status_label_self_whitelist,
                selfWhitelisted ? R.string.status_value_yes : R.string.status_value_no,
                selfWhitelisted ? TONE_GOOD : TONE_BAD,
                selfWhitelisted ? null : v -> openOwnBatterySettings()));
        items.add(new StatusItem(R.string.status_label_self_autostart,
                FcmAppsPanel.autostartStatusText(selfAutostart), autostartTone,
                autostartTone == TONE_GOOD ? null : v -> openOwnAutostartSettings()));
        java.util.Collections.sort(items, (x, y) -> Integer.compare(severity(x.tone), severity(y.tone)));
        for (int i = 0; i < statusTiles.length && i < items.size(); i++) {
            StatusItem item = items.get(i);
            bindStatusRow(statusTiles[i], item.labelRes, item.valueRes, item.tone, item.action);
        }
        currentValueText.setText(buildWhitelistValue(current));
        setRowSubtitle(R.id.rowNotification,
                getString(notification ? R.string.status_value_enabled : R.string.status_value_disabled));
        notificationPanel.refresh();
        updatePanel.refresh();
    }

    /** One thing the user still has to do, in the order it should be done. */
    private static final class Step {
        final int title;
        final int button;
        final Runnable action;

        Step(int title, int button, Runnable action) {
            this.title = title;
            this.button = button;
            this.action = action;
        }
    }

    /** The big button is always the next step; anything after it waits in the card below. */
    private void showHome(boolean enabled, List<Step> steps, boolean askAutostart, String message) {
        Step next = steps.isEmpty() ? null : steps.get(0);
        int tone = next == null ? TONE_GOOD : enabled ? TONE_WARN : TONE_NEUTRAL;
        statusHeadline.setText(next == null ? R.string.status_protected
                : enabled ? R.string.status_attention : R.string.status_off);
        statusHeadline.setTextColor(AppColors.get(this, R.attr.pal_text_primary));
        statusMark.setImageTintList(ColorStateList.valueOf(AppColors.get(this, toneText(tone))));
        GradientDrawable disc = new GradientDrawable();
        disc.setShape(GradientDrawable.OVAL);
        disc.setColor(AppColors.get(this, toneTint(tone)));
        statusMark.setBackground(disc);
        if (tone == TONE_GOOD && shownTone != TONE_GOOD && shownTone != -1) {
            statusMark.setScaleX(0.8f);
            statusMark.setScaleY(0.8f);
            statusMark.animate().scaleX(1f).scaleY(1f).setDuration(420L)
                    .setInterpolator(new OvershootInterpolator(2.4f)).start();
        }
        shownTone = tone;

        if (message == null && next != null) message = getString(next.title);
        if (message == null) message = GuardLog.recentProblem(this);
        long checkedAt = GuardLog.lastCheckAt(this);
        if (message == null && checkedAt > 0L) {
            message = getString(R.string.activity_last_check, GuardLog.formatTime(this, checkedAt));
        }
        // "Protection is off" and its button already say it all.
        statusMessage.setVisibility(message == null || tone == TONE_NEUTRAL && next.title == R.string.step_enable
                ? View.GONE : View.VISIBLE);
        statusMessage.setText(message);

        primaryBtn.setText(next == null ? R.string.check_now : next.button);
        primaryBtn.setTextColor(next == null ? AppColors.get(this, R.attr.pal_button_tonal_text) : Color.WHITE);
        primaryBtn.setBackgroundResource(next == null ? R.drawable.tonal_button_bg : R.drawable.primary_button_bg);
        primaryBtn.setOnClickListener(v -> {
            if (next == null) checkNow();
            else next.action.run();
        });

        List<Step> later = new ArrayList<>(steps.isEmpty() ? steps : steps.subList(1, steps.size()));
        if (askAutostart) {
            later.add(new Step(R.string.step_autostart_check, 0, this::openOwnAutostartSettings));
        }
        if (Updater.newVersion(this) != null) later.add(new Step(R.string.step_update, 0, updatePanel::start));
        LinearLayout list = findViewById(R.id.stepsList);
        list.removeAllViews();
        findViewById(R.id.stepsCard).setVisibility(later.isEmpty() ? View.GONE : View.VISIBLE);
        for (Step step : later) {
            View row = getLayoutInflater().inflate(R.layout.menu_row, list, false);
            row.findViewById(R.id.rowIcon).setVisibility(View.GONE);
            row.setPadding(0, row.getPaddingTop(), 0, row.getPaddingBottom());
            bindMenuRow(row, 0, step.title, "");
            row.setOnClickListener(v -> step.action.run());
            list.addView(row);
        }
    }

    /** Puts anything missing back and asks FCM to reconnect, in one tap. */
    private void checkNow() {
        SettingsGuard.Result result = SettingsGuard.repair(this);
        if (result.success) {
            GuardLog.recordCheck(this);
            FcmReconnect.kick(this);
        }
        refreshStatus(result.success ? getString(R.string.check_done) : result.message);
    }

    private static int toneTint(int tone) {
        return tone == TONE_GOOD ? R.attr.pal_status_value_green_bg
                : tone == TONE_WARN ? R.attr.pal_status_value_yellow_bg
                : tone == TONE_NEUTRAL ? R.attr.pal_status_value_neutral_bg : R.attr.pal_status_value_red_bg;
    }

    private static int toneText(int tone) {
        return tone == TONE_GOOD ? R.attr.pal_badge_text_green
                : tone == TONE_WARN ? R.attr.pal_badge_text_yellow
                : tone == TONE_NEUTRAL ? R.attr.pal_badge_text_neutral : R.attr.pal_badge_text_red;
    }

    static final int TONE_GOOD = 0;
    static final int TONE_WARN = 1;
    static final int TONE_BAD = 2;
    static final int TONE_NEUTRAL = 3;

    private static final class StatusItem {
        final int labelRes;
        final int valueRes;
        final int tone;
        final View.OnClickListener action;

        StatusItem(int labelRes, int valueRes, int tone, View.OnClickListener action) {
            this.labelRes = labelRes;
            this.valueRes = valueRes;
            this.tone = tone;
            this.action = action;
        }
    }

    private static int severity(int tone) {
        if (tone == TONE_BAD) return 0;
        if (tone == TONE_WARN) return 1;
        if (tone == TONE_NEUTRAL) return 2;
        return 3;
    }

    /** One check: its state as a tinted badge, and a chevron when a tap opens the fix. */
    void bindStatusRow(View row, int labelRes, int valueRes, int tone,
            View.OnClickListener action) {
        TextView value = row.findViewById(R.id.statusRowValue);
        ((TextView) row.findViewById(R.id.statusRowLabel)).setText(labelRes);
        value.setText(valueRes);
        value.setTextColor(AppColors.get(this, toneText(tone)));
        GradientDrawable badge = new GradientDrawable();
        badge.setColor(AppColors.get(this, toneTint(tone)));
        badge.setCornerRadius(dp(10));
        value.setBackground(badge);
        row.findViewById(R.id.statusRowChevron).setVisibility(action != null ? View.VISIBLE : View.GONE);
        row.setBackgroundResource(action != null ? R.drawable.row_bg : 0);
        row.setOnClickListener(action);
        row.setClickable(action != null);
    }

    private void openPlayStoreBatterySettings() {
        markSeen(KEY_PLAY_STORE_SEEN);
        if (!HyperOsSettings.openBatterySettings(this, "com.android.vending", "Google Play Store")) {
            toast(getString(R.string.app_settings_unavailable));
        }
    }

    private void openOwnBatterySettings() {
        markSeen(KEY_BATTERY_SEEN);
        if (!HyperOsSettings.openBatterySettings(this, getPackageName(), getString(R.string.app_name))) {
            toast(getString(R.string.app_settings_unavailable));
        }
    }

    private void openOwnAutostartSettings() {
        markSeen(KEY_AUTOSTART_SEEN);
        if (!HyperOsSettings.openAppPermissionEditor(this, getPackageName()) &&
                !HyperOsSettings.openAutoStartManager(this)) {
            toast(getString(R.string.autostart_manager_unavailable));
        }
    }

    private CharSequence buildWhitelistValue(String current) {
        if (current == null || current.trim().isEmpty()) {
            SpannableStringBuilder missing = new SpannableStringBuilder(getString(R.string.missing_current));
            missing.setSpan(
                    new BackgroundColorSpan(AppColors.get(this, R.attr.pal_status_value_red_bg)),
                    0,
                    missing.length(),
                    Spannable.SPAN_EXCLUSIVE_EXCLUSIVE
            );
            return missing;
        }

        SpannableStringBuilder out = new SpannableStringBuilder();
        String[] packages = current.split(",");
        for (String raw : packages) {
            String packageName = raw.trim();
            if (packageName.isEmpty()) continue;
            if (out.length() > 0) out.append(", ");
            int start = out.length();
            out.append(packageName);
            int end = out.length();

            int colorRes = packageChipColor(packageName);
            if (colorRes != 0) {
                out.setSpan(
                        new BackgroundColorSpan(AppColors.get(this, colorRes)),
                        start,
                        end,
                        Spannable.SPAN_EXCLUSIVE_EXCLUSIVE
                );
                out.setSpan(
                        new StyleSpan(Typeface.BOLD),
                        start,
                        end,
                        Spannable.SPAN_EXCLUSIVE_EXCLUSIVE
                );
            }
        }
        return out;
    }

    private int packageChipColor(String packageName) {
        if ("com.google.android.gms".equals(packageName)) return R.attr.pal_status_value_blue_bg;
        if (getPackageName().equals(packageName)) return R.attr.pal_status_value_purple_bg;
        return 0;
    }

    /**
     * Called from onCreate(), onResume() and onWindowFocusChanged() because HyperOS can
     * reset legacy-target windows after returning from system settings. Every setter is
     * guarded so the common case (nothing changed) costs no window-manager round trip.
     */
    @SuppressWarnings("deprecation")
    private void configureFullEdgeToEdge() {
        Window window = getWindow();

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            int translucent = WindowManager.LayoutParams.FLAG_TRANSLUCENT_STATUS |
                    WindowManager.LayoutParams.FLAG_TRANSLUCENT_NAVIGATION;
            int currentFlags = window.getAttributes().flags;
            if ((currentFlags & translucent) != 0) window.clearFlags(translucent);
            if ((currentFlags & WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS) == 0) {
                window.addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS);
            }
            if (window.getStatusBarColor() != Color.TRANSPARENT) {
                window.setStatusBarColor(Color.TRANSPARENT);
            }
            if (window.getNavigationBarColor() != Color.TRANSPARENT) {
                window.setNavigationBarColor(Color.TRANSPARENT);
            }
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            if (window.isStatusBarContrastEnforced()) window.setStatusBarContrastEnforced(false);
            if (window.isNavigationBarContrastEnforced()) window.setNavigationBarContrastEnforced(false);
        }

        boolean dark = ThemeHelper.isDark(this);
        int flags = View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION;
        if (!dark && Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            flags |= View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
        }
        if (!dark && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            flags |= View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
        }
        View decor = window.getDecorView();
        if (decor.getSystemUiVisibility() != flags) decor.setSystemUiVisibility(flags);
    }

    @SuppressWarnings("deprecation")
    private void applySystemBarInsets() {
        final View topBar = findViewById(R.id.topBar);
        final View content = findViewById(R.id.contentRoot);
        final View backdrop = findViewById(R.id.headerBackdrop);
        final int barHeight = getResources().getDimensionPixelSize(R.dimen.top_bar_height);
        final int bottomPadding = getResources().getDimensionPixelSize(R.dimen.content_bottom_padding);
        View root = findViewById(R.id.root);
        root.setOnApplyWindowInsetsListener((v, insets) -> {
            int top = Math.max(insets.getSystemWindowInsetTop(), insets.getStableInsetTop());
            int bottom = Math.max(insets.getSystemWindowInsetBottom(), insets.getStableInsetBottom());
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                DisplayCutout cutout = insets.getDisplayCutout();
                if (cutout != null) {
                    top = Math.max(top, cutout.getSafeInsetTop());
                    bottom = Math.max(bottom, cutout.getSafeInsetBottom());
                }
            }
            topBar.setPadding(topBar.getPaddingLeft(), top, topBar.getPaddingRight(), 0);
            topBar.setMinimumHeight(top + barHeight);
            backdrop.getLayoutParams().height = top + barHeight + dp(12);
            backdrop.requestLayout();
            content.setPadding(content.getPaddingLeft(), top + barHeight,
                    content.getPaddingRight(), bottom + bottomPadding);
            return insets;
        });
        root.requestApplyInsets();
    }

    int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private void toast(String text) {
        Toast.makeText(this, text, Toast.LENGTH_SHORT).show();
    }
}
