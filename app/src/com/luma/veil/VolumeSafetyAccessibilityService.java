package com.luma.veil;

import android.accessibilityservice.AccessibilityService;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.Color;
import android.graphics.PixelFormat;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.WindowManager;
import android.view.accessibility.AccessibilityEvent;

public final class VolumeSafetyAccessibilityService extends AccessibilityService {
    private static final long HOLD_MS = 1000L;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private int activeKey = KeyEvent.KEYCODE_UNKNOWN;
    private boolean receiverRegistered;

    private final Runnable stopOnHold = () -> {
        int key = activeKey;
        activeKey = KeyEvent.KEYCODE_UNKNOWN;
        if (key != KeyEvent.KEYCODE_UNKNOWN && FilterSettings.load(this).enabled) {
            OverlayCompat.stopFilter(this);
        }
    };

    private final BroadcastReceiver stateReceiver = new BroadcastReceiver() {
        @Override public void onReceive(Context context, Intent intent) {
            refreshFilterWindow();
        }
    };

    static boolean isOverlayAttached() {
        return FilterOverlayController.isAccessibilityWindowActive();
    }

    @Override public void onServiceConnected() {
        super.onServiceConnected();

        IntentFilter filter = new IntentFilter(OverlayService.ACTION_STATE_CHANGED);
        filter.addAction(Intent.ACTION_SCREEN_OFF);
        filter.addAction(Intent.ACTION_SCREEN_ON);
        filter.addAction(Intent.ACTION_USER_PRESENT);
        filter.addAction(Intent.ACTION_CONFIGURATION_CHANGED);
        if (Build.VERSION.SDK_INT >= 33) {
            registerReceiver(stateReceiver, filter, Context.RECEIVER_NOT_EXPORTED);
        } else {
            registerReceiver(stateReceiver, filter);
        }
        receiverRegistered = true;

        FilterOverlayController.accessibilityServiceConnected();
        refreshFilterWindow();
        OverlayCompat.notifyStateChanged(this);
    }

    private boolean isDisplayInteractive() {
        PowerManager manager = (PowerManager) getSystemService(Context.POWER_SERVICE);
        if (manager == null) return true;
        return Build.VERSION.SDK_INT >= 20 ? manager.isInteractive() : manager.isScreenOn();
    }

    private void refreshFilterWindow() {
        FilterSettings settings = FilterSettings.load(this);
        if (!settings.enabled || settings.opacityPercent == 0
            || !isDisplayInteractive()) {
            FilterOverlayController.removeAccessibilityWindow();
            return;
        }

        try {
            if (!FilterOverlayController.show(this, settings, true)) {
                OverlayCompat.notifyStateChanged(this);
            }
        } catch (RuntimeException error) {
            FilterOverlayController.removeAccessibilityWindow();
            android.util.Log.e("LumaVeilFilter",
                "Could not attach the system-level filter window.", error);
            OverlayCompat.notifyStateChanged(this);
        }
    }

    private void cleanup() {
        handler.removeCallbacks(stopOnHold);
        activeKey = KeyEvent.KEYCODE_UNKNOWN;
        if (receiverRegistered) {
            try {
                unregisterReceiver(stateReceiver);
            } catch (IllegalArgumentException ignored) {
            }
            receiverRegistered = false;
        }
        FilterOverlayController.accessibilityServiceDisconnected();
    }

    @Override protected boolean onKeyEvent(KeyEvent event) {
        int key = event.getKeyCode();
        if (key != KeyEvent.KEYCODE_VOLUME_UP && key != KeyEvent.KEYCODE_VOLUME_DOWN) {
            return false;
        }
        if (event.getAction() == KeyEvent.ACTION_DOWN && event.getRepeatCount() == 0) {
            handler.removeCallbacks(stopOnHold);
            activeKey = key;
            handler.postDelayed(stopOnHold, HOLD_MS);
        } else if (event.getAction() == KeyEvent.ACTION_UP && activeKey == key) {
            handler.removeCallbacks(stopOnHold);
            activeKey = KeyEvent.KEYCODE_UNKNOWN;
        }
        return false;
    }

    @Override public void onAccessibilityEvent(AccessibilityEvent event) {
    }

    @Override public void onInterrupt() {
    }

    @Override public boolean onUnbind(Intent intent) {
        cleanup();
        OverlayCompat.notifyStateChanged(this);
        return super.onUnbind(intent);
    }

    @Override public void onDestroy() {
        cleanup();
        OverlayCompat.notifyStateChanged(this);
        super.onDestroy();
    }
}
