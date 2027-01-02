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
import android.util.Log;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.WindowManager;
import android.view.accessibility.AccessibilityEvent;

public final class VolumeSafetyAccessibilityService extends AccessibilityService {
    private static final long HOLD_MS = 1000L;
    private static final String TAG = "LumaVeilAccessibility";
    private static volatile boolean overlayAttached;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private int activeKey = KeyEvent.KEYCODE_UNKNOWN;
    private WindowManager windowManager;
    private View filterView;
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
        return overlayAttached;
    }

    @Override public void onServiceConnected() {
        super.onServiceConnected();
        windowManager = (WindowManager) getSystemService(WINDOW_SERVICE);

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
            || windowManager == null || !isDisplayInteractive()) {
            removeFilterWindow();
            return;
        }

        try {
            if (filterView != null && !filterView.isAttachedToWindow()) {
                filterView = null;
                overlayAttached = false;
            }

            Integer parsed = FilterSettings.parseHex(settings.hexColor);
            int color = parsed == null ? Color.BLACK : parsed;
            int alpha = settings.opacityPercent * 255 / 100;
            int tint = Color.argb(alpha, Color.red(color), Color.green(color), Color.blue(color));

            if (filterView == null) {
                View view = new View(this);
                view.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
                view.setSystemUiVisibility(
                    View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                        | View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                        | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                );
                view.setBackgroundColor(tint);

                int type = Build.VERSION.SDK_INT >= 22
                    ? WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY
                    : OverlayCompat.windowType();
                int flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                    | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                    | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
                    | WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED;

                WindowManager.LayoutParams params = new WindowManager.LayoutParams(
                    WindowManager.LayoutParams.MATCH_PARENT,
                    WindowManager.LayoutParams.MATCH_PARENT,
                    type,
                    flags,
                    PixelFormat.TRANSLUCENT
                );
                OverlayCompat.configureOverlayWindow(params);
                params.gravity = Gravity.TOP | Gravity.START;
                params.setTitle(getString(R.string.overlay_description));
                windowManager.addView(view, params);
                filterView = view;
            } else {
                filterView.setBackgroundColor(tint);
            }

            overlayAttached = filterView != null && filterView.isAttachedToWindow();
        } catch (RuntimeException error) {
            overlayAttached = false;
            Log.e(TAG, "Could not update the system-wide colour overlay.", error);
            removeFilterWindow();
        }
    }

    private void removeFilterWindow() {
        if (filterView == null) {
            overlayAttached = false;
            return;
        }

        View old = filterView;
        try {
            if (old.isAttachedToWindow() && windowManager != null) {
                windowManager.removeViewImmediate(old);
            }
            filterView = null;
            overlayAttached = false;
        } catch (IllegalArgumentException alreadyRemoved) {
            filterView = null;
            overlayAttached = false;
        } catch (RuntimeException error) {
            boolean attached = true;
            try {
                attached = old.isAttachedToWindow();
            } catch (RuntimeException stateError) {
                Log.w(TAG, "Could not inspect the colour overlay after removal failed.", stateError);
            }
            filterView = attached ? old : null;
            overlayAttached = attached;
            Log.w(TAG, "Could not remove the system-wide colour overlay cleanly.", error);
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
        removeFilterWindow();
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
