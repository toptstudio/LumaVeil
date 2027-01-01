package com.luma.veil;

import android.app.AppOpsManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.ServiceInfo;
import android.graphics.Color;
import android.graphics.PixelFormat;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;

public final class OverlayService extends Service {
    public static final String ACTION_APPLY = "com.luma.veil.action.APPLY";
    public static final String ACTION_REFRESH = "com.luma.veil.action.REFRESH";
    public static final String ACTION_STOP = "com.luma.veil.action.STOP";
    public static final String ACTION_STATE_CHANGED = "com.luma.veil.action.STATE_CHANGED";
    public static final String EXTRA_RUNNING = "R";
    public static final String EXTRA_OVERLAY_PERMISSION = "OP";

    private static final int NOTIFICATION_ID = 41;

    private WindowManager windowManager;
    private AppOpsManager appOpsManager;
    private View filterView;
    private boolean receiverRegistered;
    private boolean appOpsWatcherRegistered;
    private boolean serviceDestroyed;
    private boolean foregroundStarted;
    private boolean hasPublishedState;
    private boolean lastPublishedRunning;
    private boolean lastPublishedPermission;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());

    private final BroadcastReceiver configurationReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            refreshWindows(syncOverlayPermission());
        }
    };

    private final AppOpsManager.OnOpChangedListener overlayPermissionListener =
        (operation, packageName) -> {
            if (packageName != null && !getPackageName().equals(packageName)) {
                return;
            }
            mainHandler.post(this::handleOverlayPermissionChanged);
        };

    @Override
    public void onCreate() {
        super.onCreate();
        windowManager = (WindowManager) getSystemService(WINDOW_SERVICE);

        IntentFilter filter = new IntentFilter(Intent.ACTION_CONFIGURATION_CHANGED);
        if (Build.VERSION.SDK_INT >= 33) {
            registerReceiver(configurationReceiver, filter, Context.RECEIVER_NOT_EXPORTED);
        } else {
            registerReceiver(configurationReceiver, filter);
        }
        receiverRegistered = true;

        appOpsManager = (AppOpsManager) getSystemService(Context.APP_OPS_SERVICE);
        if (appOpsManager != null) {
            try {
                appOpsManager.startWatchingMode(
                    AppOpsManager.OPSTR_SYSTEM_ALERT_WINDOW,
                    getPackageName(),
                    overlayPermissionListener
                );
                appOpsWatcherRegistered = true;
            } catch (RuntimeException ignored) {
            }
        }
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        String action = intent == null ? null : intent.getAction();
        if (ACTION_STOP.equals(action)) {
            FilterSettings settings = FilterSettings.setEnabled(this, false);
            removeFilterWindow();
            publishState(settings);
            stopSelf(startId);
            return START_NOT_STICKY;
        }

        FilterSettings settings = syncOverlayPermission();
        if (!settings.overlayPermissionGranted) {
            removeFilterWindow();
            publishState(settings);
            stopSelf(startId);
            return START_NOT_STICKY;
        }

        if (ACTION_APPLY.equals(action)) {
            settings = settings.withEnabled(true);
            settings.save(this);
        } else if (!settings.enabled) {
            removeFilterWindow();
            publishState(settings);
            stopSelf(startId);
            return START_NOT_STICKY;
        }

        try {
            startAsForeground();
            if (!refreshWindows(settings)) {
                stopSelf(startId);
                return START_NOT_STICKY;
            }
            return START_STICKY;
        } catch (RuntimeException ignored) {
            stopAfterFailure();
            stopSelf(startId);
            return START_NOT_STICKY;
        }
    }

    private FilterSettings syncOverlayPermission() {
        boolean granted = OverlayCompat.hasPermission(this);
        return FilterSettings.setOverlayPermission(this, granted);
    }

    private void handleOverlayPermissionChanged() {
        if (serviceDestroyed) {
            return;
        }
        try {
            FilterSettings settings = syncOverlayPermission();
            if (!settings.overlayPermissionGranted) {
                removeFilterWindow();
                publishState(settings);
                stopSelf();
                return;
            }

            if (settings.enabled) {
                refreshWindows(settings);
            } else {
                publishState(settings);
            }
        } catch (RuntimeException ignored) {
            stopAfterFailure();
        }
    }

    private void startAsForeground() {
        if (foregroundStarted) {
            return;
        }
        String channelId = "lumaveil_filter";
        Notification.Builder builder;
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationManager manager =
                (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
            NotificationChannel channel = new NotificationChannel(
                channelId,
                getString(R.string.notification_channel),
                NotificationManager.IMPORTANCE_LOW
            );
            channel.setDescription(getString(R.string.notification_channel_description));
            manager.createNotificationChannel(channel);
            builder = new Notification.Builder(this, channelId);
        } else {
            builder = new Notification.Builder(this);
        }

        int pendingFlags = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= 23) {
            pendingFlags |= PendingIntent.FLAG_IMMUTABLE;
        }

        Intent openIntent = new Intent(this, MainActivity.class)
            .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP);
        PendingIntent openApp = PendingIntent.getActivity(this, 1, openIntent, pendingFlags);
        Intent stopIntent = new Intent(this, OverlayService.class).setAction(ACTION_STOP);
        PendingIntent stopService = PendingIntent.getService(this, 2, stopIntent, pendingFlags);

        builder.setSmallIcon(R.drawable.ic)
            .setContentTitle(getString(R.string.notification_title))
            .setContentText(getString(R.string.notification_text))
            .setContentIntent(openApp)
            .setOngoing(true)
            .setOnlyAlertOnce(true);

        if (Build.VERSION.SDK_INT >= 21) {
            builder.setCategory(Notification.CATEGORY_SERVICE);
        }
        builder.addAction(0, getString(R.string.action_turn_off), stopService);

        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(
                NOTIFICATION_ID,
                builder.build(),
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            );
        } else {
            startForeground(NOTIFICATION_ID, builder.build());
        }
        foregroundStarted = true;
    }

    private boolean refreshWindows(FilterSettings settings) {
        if (!settings.overlayPermissionGranted) {
            removeFilterWindow();
            publishState(settings);
            stopSelf();
            return false;
        }

        if (!settings.enabled) {
            removeFilterWindow();
            publishState(settings);
            stopSelf();
            return false;
        }

        try {
            if (settings.opacityPercent == 0) {
                removeFilterWindow();
            } else {
                showOrUpdateFilter(settings);
            }
            publishState(settings);
            return true;
        } catch (RuntimeException ignored) {
            stopAfterFailure();
            return false;
        }
    }

    private void showOrUpdateFilter(FilterSettings settings) {
        Integer parsedColor = FilterSettings.parseHex(settings.hexColor);
        int color = parsedColor == null ? Color.BLACK : parsedColor;
        int alpha = settings.opacityPercent * 255 / 100;
        int overlayColor = Color.argb(
            alpha,
            Color.red(color),
            Color.green(color),
            Color.blue(color)
        );

        if (filterView == null) {
            View view = new View(this);
            view.setBackgroundColor(overlayColor);
            view.setContentDescription(getString(R.string.overlay_description));

            WindowManager.LayoutParams params = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.MATCH_PARENT,
                OverlayCompat.windowType(),
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                    | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                    | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT
            );
            if (Build.VERSION.SDK_INT >= 30) {
                // Extend beneath transparent system bars and into the display cutout region.
                // The system still renders protected status/navigation UI above application overlays.
                params.setFitInsetsTypes(0);
                params.layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS;
            } else if (Build.VERSION.SDK_INT >= 28) {
                params.layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
            }
            params.gravity = Gravity.TOP | Gravity.START;
            params.setTitle(getString(R.string.overlay_description));
            windowManager.addView(view, params);
            filterView = view;
        } else {
            filterView.setBackgroundColor(overlayColor);
        }
    }

    private void stopAfterFailure() {
        removeFilterWindow();
        FilterSettings settings = FilterSettings.setEnabled(this, false);
        publishState(settings);
        stopSelf();
    }

    private void publishState(FilterSettings settings) {
        boolean running = settings.enabled;
        boolean permission = settings.overlayPermissionGranted;
        if (hasPublishedState
            && lastPublishedRunning == running
            && lastPublishedPermission == permission) {
            return;
        }
        lastPublishedRunning = running;
        lastPublishedPermission = permission;
        hasPublishedState = true;

        Intent changed = new Intent(ACTION_STATE_CHANGED);
        changed.setPackage(getPackageName());
        changed.putExtra(EXTRA_RUNNING, running ? 1 : 0);
        changed.putExtra(EXTRA_OVERLAY_PERMISSION, permission ? 1 : 0);
        sendBroadcast(changed);
    }

    private void removeFilterWindow() {
        if (filterView == null) {
            return;
        }
        try {
            windowManager.removeView(filterView);
        } catch (RuntimeException ignored) {
        }
        filterView = null;
    }

    @Override
    public void onDestroy() {
        serviceDestroyed = true;

        FilterSettings settings = FilterSettings.load(this);
        if (settings.enabled) {
            settings = FilterSettings.setEnabled(this, false);
            publishState(settings);
        }

        removeFilterWindow();
        if (receiverRegistered) {
            try {
                unregisterReceiver(configurationReceiver);
            } catch (IllegalArgumentException ignored) {
            }
            receiverRegistered = false;
        }
        if (appOpsWatcherRegistered && appOpsManager != null) {
            appOpsManager.stopWatchingMode(overlayPermissionListener);
            appOpsWatcherRegistered = false;
        }
        if (Build.VERSION.SDK_INT >= 24) {
            stopForeground(STOP_FOREGROUND_REMOVE);
        } else {
            stopForeground(true);
        }
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }
}
