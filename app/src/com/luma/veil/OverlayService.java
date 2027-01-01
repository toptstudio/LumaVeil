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
import android.util.Log;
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

    private static final String TAG = "LumaVeil";
    private static final int NOTIFICATION_ID = 41;

    private WindowManager windowManager;
    private AppOpsManager appOpsManager;
    private View filterView;
    private boolean receiverRegistered;
    private boolean appOpsWatcherRegistered;
    private boolean serviceDestroyed;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());

    private final BroadcastReceiver configurationReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            refreshWindows();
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
            } catch (RuntimeException error) {
                Log.w(TAG, "Overlay permission watcher could not be registered.", error);
            }
        }
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        String action = intent == null ? null : intent.getAction();
        if (ACTION_STOP.equals(action)) {
            FilterSettings.setEnabled(this, false);
            removeFilterWindow();
            publishState();
            stopSelf(startId);
            return START_NOT_STICKY;
        }

        if (!syncOverlayPermission()) {
            removeFilterWindow();
            publishState();
            stopSelf(startId);
            return START_NOT_STICKY;
        }

        if (ACTION_APPLY.equals(action)) {
            FilterSettings.setEnabled(this, true);
        } else if (!FilterSettings.load(this).enabled) {
            removeFilterWindow();
            publishState();
            stopSelf(startId);
            return START_NOT_STICKY;
        }

        try {
            startAsForeground();
            if (!refreshWindows()) {
                stopSelf(startId);
                return START_NOT_STICKY;
            }
            Log.i(TAG, "Foreground filter service is running.");
            return START_STICKY;
        } catch (RuntimeException error) {
            stopAfterFailure("Unable to start or attach the screen filter.", error);
            stopSelf(startId);
            return START_NOT_STICKY;
        }
    }

    private boolean syncOverlayPermission() {
        boolean granted = OverlayCompat.hasPermission(this);
        FilterSettings.setOverlayPermission(this, granted);
        return granted;
    }

    private void handleOverlayPermissionChanged() {
        if (serviceDestroyed) {
            return;
        }
        try {
            boolean granted = syncOverlayPermission();
            if (!granted) {
                Log.w(TAG, "Overlay permission was revoked; setting R=0 and stopping the filter.");
                removeFilterWindow();
                publishState();
                stopSelf();
                return;
            }

            if (FilterSettings.load(this).enabled) {
                refreshWindows();
            } else {
                publishState();
            }
        } catch (RuntimeException error) {
            stopAfterFailure("Unable to reconcile overlay permission state.", error);
        }
    }

    private void startAsForeground() {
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
    }

    private boolean refreshWindows() {
        if (!syncOverlayPermission()) {
            removeFilterWindow();
            publishState();
            stopSelf();
            return false;
        }

        FilterSettings settings = FilterSettings.load(this);
        if (!settings.enabled) {
            removeFilterWindow();
            publishState();
            stopSelf();
            return false;
        }

        try {
            if (settings.opacityPercent == 0) {
                removeFilterWindow();
            } else {
                showOrUpdateFilter(settings);
            }
            publishState();
            return true;
        } catch (RuntimeException error) {
            stopAfterFailure("The screen filter overlay could not be updated.", error);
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
            view.setContentDescription("LumaVeil screen color filter");

            WindowManager.LayoutParams params = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.MATCH_PARENT,
                OverlayCompat.windowType(),
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                    | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                    | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT
            );
            params.gravity = Gravity.TOP | Gravity.START;
            params.setTitle("LumaVeil screen filter");
            windowManager.addView(view, params);
            filterView = view;
        } else {
            filterView.setBackgroundColor(overlayColor);
        }
    }

    private void stopAfterFailure(String message, RuntimeException error) {
        Log.e(TAG, message, error);
        removeFilterWindow();
        FilterSettings.setEnabled(this, false);
        publishState();
        stopSelf();
    }

    private void publishState() {
        FilterSettings settings = FilterSettings.load(this);
        Intent changed = new Intent(ACTION_STATE_CHANGED);
        changed.setPackage(getPackageName());
        changed.putExtra(EXTRA_RUNNING, settings.enabled ? 1 : 0);
        changed.putExtra(EXTRA_OVERLAY_PERMISSION, settings.overlayPermissionGranted ? 1 : 0);
        sendBroadcast(changed);
    }

    private void removeFilterWindow() {
        if (filterView == null) {
            return;
        }
        try {
            windowManager.removeView(filterView);
        } catch (RuntimeException error) {
            Log.w(TAG, "Filter window was already removed.", error);
        }
        filterView = null;
    }

    @Override
    public void onDestroy() {
        serviceDestroyed = true;

        FilterSettings settings = FilterSettings.load(this);
        if (settings.enabled) {
            Log.w(TAG, "Service ended while R=1; correcting persisted state to R=0.");
            FilterSettings.setEnabled(this, false);
            publishState();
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
