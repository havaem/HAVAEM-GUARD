package com.havaem.guard;

import android.Manifest;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.BroadcastReceiver;
import android.content.ContentResolver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.database.ContentObserver;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.SystemClock;
import android.provider.Settings;
import android.widget.Toast;

public class GuardService extends Service {
    // v2 intentionally uses a new channel id. Android does not allow an app to raise
    // an existing channel from IMPORTANCE_MIN to IMPORTANCE_LOW after creation.
    static final String CHANNEL_ID = "fcm_guard_persistent_v2";
    private static final int NOTIFICATION_ID = 426;
    private static final String ACTION_RECONNECT = "com.havaem.guard.RECONNECT";
    private static final String ACTION_TURN_OFF = "com.havaem.guard.TURN_OFF";
    private static final long UNLOCK_RECONNECT_MS = 2L * 60L * 1000L;
    private static final long NETWORK_SETTLE_MS = 20L * 1000L;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private ContentObserver observer;
    private String observedKey;
    private String observedRequiredItem;
    private boolean foreground;
    /** What the automatic text currently says, and whether it must not be hidden. */
    private String statusText;
    private boolean statusIsProblem;
    /** null until the first onStartCommand(); then the notification mode last applied. */
    private Boolean appliedPersistentMode;
    private boolean fallbackScheduled;
    private long fallbackIntervalMs;
    private final RepairBackoff backoff = new RepairBackoff();
    private boolean repairPending;
    private static boolean running;
    private final Runnable reconnect = () -> FcmReconnect.kick(this);
    private ConnectivityManager.NetworkCallback networkCallback;
    private long lastUnlockReconnectAt = -1L;
    private final BroadcastReceiver unlockReceiver = new BroadcastReceiver() {
        @Override public void onReceive(Context context, Intent intent) {
            if (!SettingsGuard.reconnects(context, SettingsGuard.RECONNECT_ON_UNLOCK)) return;
            long now = SystemClock.elapsedRealtime();
            if (!isDue(lastUnlockReconnectAt, now, UNLOCK_RECONNECT_MS)) return;
            lastUnlockReconnectAt = now;
            if (!repair(false)) FcmReconnect.kick(context);
        }
    };

    private final Runnable fallbackCheck = new Runnable() {
        @Override public void run() {
            if (!repair(false)) FcmReconnect.kick(GuardService.this);
            handler.postDelayed(this, fallbackIntervalMs);
        }
    };

    private final Runnable repairDebounced = new Runnable() {
        @Override public void run() {
            repairPending = false;
            repair(true);
        }
    };

    @Override public void onCreate() {
        super.onCreate();
        running = true;
        watchNetwork();
        registerReceiver(unlockReceiver, new IntentFilter(Intent.ACTION_USER_PRESENT));
        SettingsGuard.rememberIfUseful(this);
        // Observer, foreground state and the first check are set up in onStartCommand(),
        // which always follows onCreate() for this started-only service.
    }

    /**
     * Idempotent: MainActivity calls startService() on every resume, so a repeated start
     * only re-applies what actually changed instead of re-registering the observer and
     * running a full repair each time.
     */
    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null && ACTION_TURN_OFF.equals(intent.getAction())) {
            turnOff(this);
            Toast.makeText(this, R.string.status_off, Toast.LENGTH_SHORT).show();
            return START_NOT_STICKY;
        }
        SettingsGuard.setProtectionEnabled(this, true);
        applyExecutionMode();
        SleepReceiver.update(this);
        boolean configChanged = registerObserverIfNeeded();
        long intervalMs = SettingsGuard.checkIntervalMs(this);
        if (configChanged || !fallbackScheduled || intervalMs != fallbackIntervalMs) {
            fallbackIntervalMs = intervalMs;
            handler.removeCallbacks(fallbackCheck);
            handler.post(fallbackCheck);
            fallbackScheduled = true;
        }
        if (intent != null && ACTION_RECONNECT.equals(intent.getAction())) {
            if (!repair(true)) FcmReconnect.kick(this);
            Toast.makeText(this, R.string.wake_sent, Toast.LENGTH_SHORT).show();
        }
        return START_STICKY;
    }

    static boolean isDue(long last, long now, long intervalMs) {
        return last < 0L || now - last >= intervalMs;
    }

    static boolean isRunning() {
        return running;
    }

    /** Starts the service from the background and records a failure for the activity log. */
    static void start(Context context) {
        Intent service = new Intent(context, GuardService.class);
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
                    SettingsGuard.usePersistentNotification(context)) {
                context.startForegroundService(service);
            } else {
                context.startService(service);
            }
            GuardLog.clearStartFailure(context);
        } catch (Throwable t) {
            GuardLog.recordStartFailure(context, t);
        }
    }

    static void turnOff(Context context) {
        SettingsGuard.setProtectionEnabled(context, false);
        context.stopService(new Intent(context, GuardService.class));
        SleepReceiver.update(context);
        SleepGuard.release(context);
    }

    /** A network switch drops FCM, and HyperOS 4 may postpone its own reconnect. */
    private void watchNetwork() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.N) return;
        ConnectivityManager manager = (ConnectivityManager) getSystemService(CONNECTIVITY_SERVICE);
        if (manager == null) return;
        ConnectivityManager.NetworkCallback callback = new ConnectivityManager.NetworkCallback() {
            @Override public void onAvailable(Network network) {
                if (!SettingsGuard.reconnects(GuardService.this, SettingsGuard.RECONNECT_ON_NETWORK)) return;
                handler.removeCallbacks(reconnect);
                handler.postDelayed(reconnect, NETWORK_SETTLE_MS);
            }
        };
        try {
            manager.registerDefaultNetworkCallback(callback);
            networkCallback = callback;
        } catch (Throwable ignored) {}
    }

    /** Returns true when something was put back (and FCM was asked to reconnect). */
    private boolean repair(boolean notifyFailure) {
        GuardLog.recordCheck(this);
        SettingsGuard.Result result = SettingsGuard.repair(this);
        if (result.changed) {
            FcmReconnect.kick(this);
            long now = SystemClock.uptimeMillis();
            backoff.onRepair(now);
            boolean repeating = backoff.isRepeating(now);
            int text = repeating ? R.string.notification_repeated : R.string.notification_repaired;
            setStatus(getString(text) + " · " +
                    GuardLog.formatTime(this, System.currentTimeMillis()), repeating);
        } else if (result.success) {
            // Healthy again: drop an old warning, and move the "last check" time on.
            if (statusIsProblem) setStatus(getString(R.string.notification_active), false);
            else if (NotificationStyle.load(this).changesWithChecks()) refreshNotification();
        } else if (notifyFailure) {
            setStatus(result.message, true);
        }
        return result.changed;
    }

    /**
     * Watches the configured key. Returns true when the key or the required item changed
     * since the last call (including the very first call), i.e. when an immediate check
     * is worthwhile.
     */
    private boolean registerObserverIfNeeded() {
        String key = SettingsGuard.getConfiguredKey(this);
        String requiredItem = SettingsGuard.getConfiguredRequiredItem(this);
        boolean keyChanged = observer == null || !key.equals(observedKey);
        boolean changed = keyChanged || !requiredItem.equals(observedRequiredItem);
        observedRequiredItem = requiredItem;
        if (!keyChanged) return changed;

        ContentResolver resolver = getContentResolver();
        try {
            if (observer != null) resolver.unregisterContentObserver(observer);
        } catch (Throwable ignored) {}

        observer = new ContentObserver(handler) {
            @Override public void onChange(boolean selfChange, Uri uri) {
                long delay = backoff.delay(SystemClock.uptimeMillis());
                // Do not let constant changes keep pushing a slowed-down repair back.
                if (repairPending && delay > RepairBackoff.DEBOUNCE_MS) return;
                handler.removeCallbacks(repairDebounced);
                handler.postDelayed(repairDebounced, delay);
                repairPending = true;
            }
        };
        resolver.registerContentObserver(Settings.System.getUriFor(key), false, observer);
        resolver.registerContentObserver(Settings.System.getUriFor(SleepGuard.KEY), false, observer);
        observedKey = key;
        return true;
    }

    private void applyExecutionMode() {
        boolean persistent = SettingsGuard.usePersistentNotification(this);
        boolean modeChanged = appliedPersistentMode == null || appliedPersistentMode != persistent;
        appliedPersistentMode = persistent;

        if (persistent) {
            if (modeChanged) ensureNotificationChannel(this);
            // Always re-enter the foreground: a startForegroundService() call must be
            // answered with startForeground(), and it re-posts the notification after the
            // user re-enables notifications in system settings.
            if (!statusIsProblem) statusText = getString(R.string.notification_active);
            startForeground(NOTIFICATION_ID, buildNotification());
            foreground = true;
        } else if (modeChanged) {
            if (foreground) stopForeground(true);
            NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
            if (nm != null) nm.cancel(NOTIFICATION_ID);
            foreground = false;
        }
    }

    /**
     * Creates the visible-but-silent foreground-service channel. Returns true only
     * when this call created the channel for the first time.
     */
    public static boolean ensureNotificationChannel(Context context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return false;
        NotificationManager nm = (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm == null) return false;

        boolean created = nm.getNotificationChannel(CHANNEL_ID) == null;
        NotificationChannel channel = new NotificationChannel(
                CHANNEL_ID,
                context.getString(R.string.notification_channel_name),
                NotificationManager.IMPORTANCE_LOW
        );
        channel.setDescription(context.getString(R.string.notification_channel_description));
        channel.setShowBadge(false);
        channel.enableVibration(false);
        channel.enableLights(false);
        channel.setSound(null, null);
        channel.setLockscreenVisibility(Notification.VISIBILITY_PRIVATE);
        nm.createNotificationChannel(channel);
        return created;
    }

    /** True when Android will actually place the foreground notification in the shade. */
    public static boolean canShowPersistentNotification(Context context) {
        NotificationManager nm = (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm == null) return false;

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N && !nm.areNotificationsEnabled()) {
            return false;
        }
        if (Build.VERSION.SDK_INT >= 33 &&
                context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            return false;
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel channel = nm.getNotificationChannel(CHANNEL_ID);
            return channel != null && channel.getImportance() != NotificationManager.IMPORTANCE_NONE;
        }
        return true;
    }

    @Override public void onDestroy() {
        running = false;
        unregisterReceiver(unlockReceiver);
        if (networkCallback != null) {
            ((ConnectivityManager) getSystemService(CONNECTIVITY_SERVICE))
                    .unregisterNetworkCallback(networkCallback);
        }
        handler.removeCallbacksAndMessages(null);
        fallbackScheduled = false;
        try {
            if (observer != null) getContentResolver().unregisterContentObserver(observer);
        } catch (Throwable ignored) {}
        super.onDestroy();
    }

    @Override public IBinder onBind(Intent intent) { return null; }

    private void setStatus(String text, boolean problem) {
        statusText = text;
        statusIsProblem = problem;
        refreshNotification();
    }

    private void refreshNotification() {
        if (!foreground) return;
        NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        if (nm != null) nm.notify(NOTIFICATION_ID, buildNotification());
    }

    private Notification buildNotification() {
        NotificationStyle style = NotificationStyle.load(this);
        Intent open = new Intent(this, MainActivity.class);
        PendingIntent pi = PendingIntent.getActivity(
                this, 0, open, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);

        Notification.Builder builder;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            builder = new Notification.Builder(this, CHANNEL_ID);
        } else {
            builder = new Notification.Builder(this).setPriority(Notification.PRIORITY_LOW);
        }

        for (int i = 0; i < style.actions.length; i++) {
            if (!style.actions[i]) continue;
            builder.addAction(new Notification.Action.Builder(
                    0, getString(NotificationStyle.ACTION_LABELS[i]), actionIntent(i)).build());
        }
        long checkedAt = GuardLog.lastCheckAt(this);
        return builder
                .setSmallIcon(NotificationStyle.ICONS[style.icon])
                .setColor(style.color)
                .setContentTitle(style.shownTitle(this))
                .setContentText(style.shownText(this, statusText, statusIsProblem))
                .setContentIntent(pi)
                .setCategory(Notification.CATEGORY_SERVICE)
                .setVisibility(Notification.VISIBILITY_PRIVATE)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setShowWhen(style.showTime && checkedAt > 0L)
                .setWhen(checkedAt)
                .build();
    }

    private PendingIntent actionIntent(int action) {
        int flags = PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT;
        if (action == NotificationStyle.ACTION_DIAGNOSTICS) {
            return PendingIntent.getActivity(this, 1, new Intent(this, MainActivity.class)
                    .setAction(MainActivity.ACTION_DIAGNOSTICS), flags);
        }
        return PendingIntent.getService(this, 1, new Intent(this, GuardService.class).setAction(
                action == NotificationStyle.ACTION_TURN_OFF ? ACTION_TURN_OFF : ACTION_RECONNECT), flags);
    }
}
