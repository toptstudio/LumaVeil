package com.luma.veil;

import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.provider.Settings;
import android.view.WindowManager;

public final class OverlayCompat {
    private OverlayCompat() {}

    public static int windowType() {
        final int api = Build.VERSION.SDK_INT;
        if (api >= Build.VERSION_CODES.O) {
            return WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY;
        }
        return WindowManager.LayoutParams.TYPE_SYSTEM_ALERT;
    }

    public static boolean hasPermission(Context context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) {
            return true;
        }
        return Api23.canDrawOverlays(context);
    }

    public static void startService(Context context, Intent intent) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.startForegroundService(intent);
        } else {
            context.startService(intent);
        }
    }

    public static void configureOverlayWindow(WindowManager.LayoutParams params) {
        if (Build.VERSION.SDK_INT >= 30) {
            Api30.configure(params);
        } else if (Build.VERSION.SDK_INT >= 28) {
            Api28.configure(params);
        }
    }

    private static final class Api28 {
        private static void configure(WindowManager.LayoutParams params) {
            params.layoutInDisplayCutoutMode =
                WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
        }
    }

    private static final class Api30 {
        private static void configure(WindowManager.LayoutParams params) {
            params.setFitInsetsTypes(0);
            params.layoutInDisplayCutoutMode =
                WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS;
        }
    }

    private static final class Api23 {
        private static boolean canDrawOverlays(Context context) {
            return Settings.canDrawOverlays(context);
        }
    }
}
