package com.luma.veil.overlay;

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
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.IBinder;
import android.provider.Settings;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.WindowManager;
import android.widget.TextView;

import com.luma.veil.MainActivity;
import com.luma.veil.R;
import com.luma.veil.data.FilterSettings;

public final class OverlayService extends Service {
    public static final String ACTION_APPLY = "com.luma.veil.action.APPLY";
    public static final String ACTION_REFRESH = "com.luma.veil.action.REFRESH";
    public static final String ACTION_STOP = "com.luma.veil.action.STOP";

    private static final int NOTIFICATION_ID = 41;

    private WindowManager windowManager;
    private View filterView;
    private TextView bubbleView;
    private boolean receiverRegistered;

    private final BroadcastReceiver configurationReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            refreshWindows();
        }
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
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        String action = intent == null ? null : intent.getAction();
        if (ACTION_STOP.equals(action)) {
            FilterSettings.setEnabled(this, false);
            stopSelf();
            return START_NOT_STICKY;
        }

        startAsForeground();
        if (!hasOverlayPermission()) {
            FilterSettings.setEnabled(this, false);
            stopSelf();
            return START_NOT_STICKY;
        }

        if (ACTION_APPLY.equals(action)) {
            FilterSettings.setEnabled(this, true);
        }
        refreshWindows();
        return START_STICKY;
    }

    private boolean hasOverlayPermission() {
        boolean granted = OverlayCompat.hasPermission(this);
        FilterSettings.setOverlayPermission(this, granted);
        if (!granted) {
            FilterSettings.setEnabled(this, false);
        }
        return granted;
    }

    private int overlayWindowType() {
        return OverlayCompat.windowType();
    }

    private void startAsForeground() {
        String channelId = "lumaveil_filter";
        Notification.Builder builder;
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationManager manager = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
            NotificationChannel channel = new NotificationChannel(channelId,"LumaVeil screen filter",NotificationManager.IMPORTANCE_LOW);
            channel.setDescription("Keeps the active screen filter available.");
            manager.createNotificationChannel(channel);
            builder = new Notification.Builder(this, channelId);
        } else {
            builder = new Notification.Builder(this);
        }
        int pendingFlags = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= 23) pendingFlags |= PendingIntent.FLAG_IMMUTABLE;
        Intent openIntent = new Intent(this, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP);
        PendingIntent openApp = PendingIntent.getActivity(this,1,openIntent,pendingFlags);
        Intent stopIntent = new Intent(this, OverlayService.class).setAction(ACTION_STOP);
        PendingIntent stopService = PendingIntent.getService(this,2,stopIntent,pendingFlags);
        builder.setSmallIcon(R.drawable.ic).setContentTitle("LumaVeil is active")
            .setContentText("Tap the floating L to adjust your screen filter.")
            .setContentIntent(openApp).setOngoing(true);
        if (Build.VERSION.SDK_INT >= 21) builder.setCategory(Notification.CATEGORY_SERVICE);
        builder.addAction(0,"Turn off",stopService);
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(NOTIFICATION_ID,builder.build(),ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
        } else {
            startForeground(NOTIFICATION_ID,builder.build());
        }
    }

    private void refreshWindows() {
        boolean hasPermission = hasOverlayPermission();
        FilterSettings settings = FilterSettings.load(this);
        if (!settings.enabled || !hasPermission) {
            removeFilterWindow();
            removeBubbleWindow();
            if (!hasPermission) {
                stopSelf();
            }
            return;
        }

        ensureBubbleWindow();
        if (settings.opacityPercent == 0) {
            removeFilterWindow();
        } else {
            showOrUpdateFilter(settings);
        }
    }

    private void showOrUpdateFilter(FilterSettings settings) {
        Integer parsedColor = FilterSettings.parseHex(settings.hexColor);
        int color = parsedColor == null ? Color.BLACK : parsedColor;
        int alpha = settings.opacityPercent * 255 / 100;
        int overlayColor = Color.argb(alpha, Color.red(color), Color.green(color), Color.blue(color));

        if (filterView == null) {
            View view = new View(this);
            view.setBackgroundColor(overlayColor);
            view.setContentDescription("LumaVeil screen color filter");

            WindowManager.LayoutParams params = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.MATCH_PARENT,
                overlayWindowType(),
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

    private void ensureBubbleWindow() {
        if (bubbleView != null) {
            return;
        }

        final TextView bubble = new TextView(this);
        bubble.setText("L");
        bubble.setTextSize(18f);
        bubble.setTextColor(Color.rgb(25, 24, 28));
        bubble.setGravity(Gravity.CENTER);
        bubble.setContentDescription("Open LumaVeil controls");
        GradientDrawable background = new GradientDrawable();
        background.setShape(GradientDrawable.OVAL);
        background.setColor(Color.rgb(240, 180, 107));
        background.setStroke(dp(1), Color.rgb(255, 224, 181));
        bubble.setBackground(background);
        if (Build.VERSION.SDK_INT >= 21) bubble.setElevation(dp(8));

        bubble.setOnClickListener(view -> {
            Intent launch = new Intent(OverlayService.this, MainActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
            startActivity(launch);
        });

        WindowManager.LayoutParams params = new WindowManager.LayoutParams(
            dp(48),
            dp(48),
            overlayWindowType(),
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                | WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
            PixelFormat.TRANSLUCENT
        );
        params.gravity = Gravity.TOP | Gravity.START;
        params.x = dp(16);
        params.y = dp(180);
        params.setTitle("LumaVeil floating controls");

        attachDragBehavior(bubble, params);
        windowManager.addView(bubble, params);
        bubbleView = bubble;
    }

    private void attachDragBehavior(final TextView view, final WindowManager.LayoutParams params) {
        final int touchSlop = ViewConfiguration.get(this).getScaledTouchSlop();
        view.setOnTouchListener(new View.OnTouchListener() {
            private float downX;
            private float downY;
            private int originX;
            private int originY;
            private boolean moved;

            @Override
            public boolean onTouch(View touchedView, MotionEvent event) {
                switch (event.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                        downX = event.getRawX();
                        downY = event.getRawY();
                        originX = params.x;
                        originY = params.y;
                        moved = false;
                        return true;
                    case MotionEvent.ACTION_MOVE:
                        float deltaX = event.getRawX() - downX;
                        float deltaY = event.getRawY() - downY;
                        if (Math.abs(deltaX) > touchSlop || Math.abs(deltaY) > touchSlop) {
                            moved = true;
                        }
                        if (moved) {
                            params.x = originX + Math.round(deltaX);
                            params.y = originY + Math.round(deltaY);
                            try {
                                windowManager.updateViewLayout(touchedView, params);
                            } catch (IllegalArgumentException ignored) {
                                return true;
                            }
                        }
                        return true;
                    case MotionEvent.ACTION_UP:
                        if (!moved) {
                            touchedView.performClick();
                        }
                        return true;
                    case MotionEvent.ACTION_CANCEL:
                        return true;
                    default:
                        return false;
                }
            }
        });
    }

    private void removeFilterWindow() {
        if (filterView == null) {
            return;
        }
        try {
            windowManager.removeView(filterView);
        } catch (IllegalArgumentException ignored) {
        }
        filterView = null;
    }

    private void removeBubbleWindow() {
        if (bubbleView == null) {
            return;
        }
        try {
            windowManager.removeView(bubbleView);
        } catch (IllegalArgumentException ignored) {
        }
        bubbleView = null;
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    @Override
    public void onDestroy() {
        FilterSettings.setEnabled(this, false);
        removeFilterWindow();
        removeBubbleWindow();
        if (receiverRegistered) {
            try {
                unregisterReceiver(configurationReceiver);
            } catch (IllegalArgumentException ignored) {
            }
            receiverRegistered = false;
        }
        if (Build.VERSION.SDK_INT >= 24) stopForeground(STOP_FOREGROUND_REMOVE);
        else stopForeground(true);
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }
}
