package com.luma.veil;

import android.content.Context;
import android.graphics.Color;
import android.util.AtomicFile;
import android.util.Log;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileNotFoundException;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.Locale;

public final class FilterSettings {
    private static final String TAG = "LumaVeil";
    private static final String FN = "luma-veil.json";
    private static final String DC = "000000";
    private static final int DO = 38;
    private static final int MAX_JSON_BYTES = 1024;

    private static final String H = "H";
    private static final String O = "O";
    private static final String OP = "OP";
    private static final String R = "R";

    public final String hexColor;
    public final int opacityPercent;
    public final boolean enabled;
    public final boolean overlayPermissionGranted;

    public FilterSettings(
        String hexColor,
        int opacityPercent,
        boolean enabled,
        boolean overlayPermissionGranted
    ) {
        String normalized = normalizeHex(hexColor);
        this.hexColor = normalized == null ? DC : normalized;
        this.opacityPercent = clampOpacity(opacityPercent);
        this.overlayPermissionGranted = overlayPermissionGranted;
        this.enabled = enabled && overlayPermissionGranted;
    }

    public static FilterSettings load(Context context) {
        AtomicFile file = settingsFile(context);
        try (FileInputStream input = file.openRead();
             ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            byte[] buffer = new byte[128];
            int count;
            while ((count = input.read(buffer)) != -1) {
                if (output.size() + count > MAX_JSON_BYTES) {
                    Log.w(TAG, "Settings JSON exceeded the size limit; restoring defaults.");
                    return restoreDefaults(context);
                }
                output.write(buffer, 0, count);
            }

            JSONObject json = new JSONObject(new String(output.toByteArray(), "UTF-8"));
            Object storedHex = json.opt(H);
            String rawHex = storedHex instanceof String ? (String) storedHex : null;
            String normalized = normalizeHex(rawHex);
            int rawOpacity = json.optInt(O, DO);
            int rawRunning = json.optInt(R, 0);
            int rawPermission = json.optInt(OP, 0);
            boolean requestedRunning = rawRunning == 1;
            boolean permissionGranted = rawPermission == 1;

            FilterSettings result = new FilterSettings(
                normalized,
                rawOpacity,
                requestedRunning,
                permissionGranted
            );

            if (!json.has(H)
                || normalized == null
                || !normalized.equals(rawHex)
                || !json.has(O)
                || !json.has(OP)
                || !json.has(R)
                || result.opacityPercent != rawOpacity
                || rawRunning != (result.enabled ? 1 : 0)
                || rawPermission != (result.overlayPermissionGranted ? 1 : 0)) {
                result.save(context);
            }
            return result;
        } catch (FileNotFoundException missing) {
            return restoreDefaults(context);
        } catch (Exception invalid) {
            Log.w(TAG, "Settings JSON could not be read; restoring defaults.", invalid);
            return restoreDefaults(context);
        }
    }

    public void save(Context context) {
        AtomicFile file = settingsFile(context);
        FileOutputStream output = null;

        try {
            JSONObject json = new JSONObject();
            json.put(H, hexColor);
            json.put(O, opacityPercent);
            json.put(OP, overlayPermissionGranted ? 1 : 0);
            json.put(R, enabled ? 1 : 0);

            output = file.startWrite();
            output.write(json.toString().getBytes("UTF-8"));
            file.finishWrite(output);
            output = null;

            File settingsPath = new File(context.getFilesDir(), FN);
            Log.i(
                TAG,
                "JSON state saved: R=" + (enabled ? 1 : 0)
                    + ", OP=" + (overlayPermissionGranted ? 1 : 0)
                    + ", bytes=" + settingsPath.length()
            );
        } catch (Exception error) {
            Log.e(TAG, "Unable to save JSON settings.", error);
            if (output != null) {
                file.failWrite(output);
            }
        }
    }

    public static void setEnabled(Context context, boolean enabled) {
        FilterSettings current = load(context);
        boolean permissionGranted = OverlayCompat.hasPermission(context);
        FilterSettings next = new FilterSettings(
            current.hexColor,
            current.opacityPercent,
            enabled && permissionGranted,
            permissionGranted
        );
        if (current.enabled != next.enabled
            || current.overlayPermissionGranted != next.overlayPermissionGranted) {
            next.save(context);
        }
    }

    public static void setOverlayPermission(Context context, boolean granted) {
        FilterSettings current = load(context);
        boolean nextEnabled = granted && current.enabled;
        boolean hasFile = new File(context.getFilesDir(), FN).isFile();
        if (current.overlayPermissionGranted == granted
            && current.enabled == nextEnabled
            && hasFile) {
            return;
        }

        new FilterSettings(
            current.hexColor,
            current.opacityPercent,
            nextEnabled,
            granted
        ).save(context);
    }

    public static String normalizeHex(String value) {
        if (value == null) {
            return null;
        }
        String digits = value.trim();
        if (digits.length() != 6) {
            return null;
        }
        for (int i = 0; i < digits.length(); i++) {
            char c = digits.charAt(i);
            if (!isHexDigit(c)) {
                return null;
            }
        }
        return digits.toUpperCase(Locale.ROOT);
    }

    public static Integer parseHex(String value) {
        String normalized = normalizeHex(value);
        if (normalized == null) {
            return null;
        }
        try {
            return Color.parseColor("#" + normalized);
        } catch (IllegalArgumentException ignored) {
            return null;
        }
    }

    private static boolean isHexDigit(char value) {
        return (value >= '0' && value <= '9')
            || (value >= 'A' && value <= 'F')
            || (value >= 'a' && value <= 'f');
    }

    private static AtomicFile settingsFile(Context context) {
        return new AtomicFile(new File(context.getFilesDir(), FN));
    }

    private static FilterSettings defaults() {
        return new FilterSettings(DC, DO, false, false);
    }

    private static FilterSettings restoreDefaults(Context context) {
        FilterSettings value = defaults();
        value.save(context);
        return value;
    }

    private static int clampOpacity(int value) {
        return Math.max(0, Math.min(80, value));
    }
}
