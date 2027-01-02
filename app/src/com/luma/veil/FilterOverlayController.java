package com.luma.veil;

import android.content.Context;
import android.graphics.Color;
import android.graphics.PixelFormat;
import android.hardware.input.InputManager;
import android.os.Build;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;

final class FilterOverlayController {
    private static View filterView;
    private static WindowManager windowManager;
    private static boolean accessibilityConnected;
    private static boolean accessibilityAttachAttempted;
    private static boolean accessibilityOwner;

    private FilterOverlayController() {
    }

    static synchronized void accessibilityServiceConnected() {
        accessibilityConnected = true;
        accessibilityAttachAttempted = false;
        if (Build.VERSION.SDK_INT >= 22 && filterView != null && !accessibilityOwner) {
            removeWindow();
        }
    }

    static synchronized void accessibilityServiceDisconnected() {
        accessibilityConnected = false;
        accessibilityAttachAttempted = false;
        if (accessibilityOwner) {
            removeWindow();
        }
    }

    static synchronized boolean isAccessibilityWindowActive() {
        return accessibilityOwner && isAttached();
    }

    static synchronized boolean show(Context context, FilterSettings settings,
                                     boolean accessibilityCaller) {
        if (!settings.enabled || settings.opacityPercent <= 0) {
            return accessibilityCaller
                ? removeAccessibilityWindow()
                : removeApplicationWindow();
        }

        boolean canUseAccessibilityWindow =
            accessibilityConnected && Build.VERSION.SDK_INT >= 22;
        if (!accessibilityCaller && canUseAccessibilityWindow
            && !accessibilityAttachAttempted) {
            return false;
        }
        if (accessibilityCaller && !canUseAccessibilityWindow) {
            return false;
        }
        if (!accessibilityCaller && isAccessibilityWindowActive()) {
            return true;
        }

        boolean useAccessibilityWindow = accessibilityCaller && canUseAccessibilityWindow;
        if (accessibilityCaller) {
            accessibilityAttachAttempted = true;
        }
        if (filterView != null && !isAttached()) {
            filterView = null;
            windowManager = null;
            accessibilityOwner = false;
        }
        if (filterView != null && accessibilityOwner != useAccessibilityWindow) {
            if (!removeWindow()) {
                return false;
            }
        }

        Integer parsed = FilterSettings.parseHex(settings.hexColor);
        int baseColor = parsed == null ? Color.BLACK : parsed;
        int alpha = settings.opacityPercent * 255 / 100;
        int tint = Color.argb(alpha, Color.red(baseColor), Color.green(baseColor),
            Color.blue(baseColor));

        if (filterView == null) {
            View view = new View(context);
            view.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            view.setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                    | View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                    | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
            );
            view.setBackgroundColor(tint);

            int type = useAccessibilityWindow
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
            if (!useAccessibilityWindow && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                InputManager inputManager =
                    (InputManager) context.getSystemService(Context.INPUT_SERVICE);
                float maxOpacity = inputManager != null
                    ? inputManager.getMaximumObscuringOpacityForTouch()
                    : 0.8f;
                params.alpha = Math.max(0.0f, Math.min(1.0f, maxOpacity));
            }
            OverlayCompat.configureOverlayWindow(params);
            params.gravity = Gravity.TOP | Gravity.START;
            params.setTitle(context.getString(R.string.overlay_description));

            WindowManager manager =
                (WindowManager) context.getSystemService(Context.WINDOW_SERVICE);
            if (manager == null) {
                throw new IllegalStateException("Window manager is unavailable.");
            }
            try {
                manager.addView(view, params);
            } catch (RuntimeException error) {
                try {
                    if (view.isAttachedToWindow()) {
                        manager.removeViewImmediate(view);
                    }
                } catch (RuntimeException ignored) {
                }
                throw error;
            }
            filterView = view;
            windowManager = manager;
            accessibilityOwner = useAccessibilityWindow;
        } else {
            filterView.setBackgroundColor(tint);
        }
        return isAttached();
    }

    static synchronized boolean removeApplicationWindow() {
        return accessibilityOwner || removeWindow();
    }

    static synchronized boolean removeAccessibilityWindow() {
        return !accessibilityOwner || removeWindow();
    }

    private static boolean isAttached() {
        try {
            return filterView != null && filterView.isAttachedToWindow();
        } catch (RuntimeException ignored) {
            return false;
        }
    }

    private static boolean removeWindow() {
        if (filterView == null) {
            windowManager = null;
            accessibilityOwner = false;
            return true;
        }

        View old = filterView;
        WindowManager manager = windowManager;
        try {
            if (old.isAttachedToWindow() && manager != null) {
                manager.removeViewImmediate(old);
            }
            filterView = null;
            windowManager = null;
            accessibilityOwner = false;
            return true;
        } catch (IllegalArgumentException alreadyRemoved) {
            filterView = null;
            windowManager = null;
            accessibilityOwner = false;
            return true;
        } catch (RuntimeException error) {
            boolean attached = true;
            try {
                attached = old.isAttachedToWindow();
            } catch (RuntimeException ignored) {
            }
            if (!attached) {
                filterView = null;
                windowManager = null;
                accessibilityOwner = false;
                return true;
            }
            return false;
        }
    }
}
