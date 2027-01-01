package com.luma.veil.data;

import android.content.Context;
import android.graphics.Color;
import android.util.AtomicFile;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.Locale;

public final class FilterSettings {
    private static final String FILE_NAME = "luma-veil.json";
    private static final String DEFAULT_COLOR = "000000";
    private static final int DEFAULT_OPACITY = 38;
    private static final int MAX_JSON_BYTES = 1024;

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
        this.hexColor = normalized == null ? DEFAULT_COLOR : normalized;
        this.opacityPercent = clampOpacity(opacityPercent);
        this.enabled = enabled;
        this.overlayPermissionGranted = overlayPermissionGranted;
    }

    public static FilterSettings load(Context context) {
        AtomicFile file = settingsFile(context);
        try (FileInputStream input = file.openRead();
             ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            byte[] buffer = new byte[128];
            int count;
            while ((count = input.read(buffer)) != -1) {
                if (output.size() + count > MAX_JSON_BYTES) {
                    return defaults();
                }
                output.write(buffer, 0, count);
            }

            JSONObject json = new JSONObject(new String(output.toByteArray(), "UTF-8"));
            return new FilterSettings(
                json.optString("hex", DEFAULT_COLOR),
                json.optInt("opacity", DEFAULT_OPACITY),
                json.optInt("running", 0) == 1,
                json.optInt("overlay_permission", 0) == 1
            );
        } catch (Exception ignored) {
            return defaults();
        }
    }

    public void save(Context context) {
        AtomicFile file = settingsFile(context);
        FileOutputStream output = null;
        String json = "{\"hex\":\"" + hexColor
            + "\",\"opacity\":" + opacityPercent
            + ",\"overlay_permission\":" + (overlayPermissionGranted ? 1 : 0)
            + ",\"running\":" + (enabled ? 1 : 0) + "}";

        try {
            output = file.startWrite();
            output.write(json.getBytes("UTF-8"));
            file.finishWrite(output);
        } catch (IOException ignored) {
            if (output != null) {
                file.failWrite(output);
            }
        }
    }

    public static void setEnabled(Context context, boolean enabled) {
        FilterSettings current = load(context);
        new FilterSettings(
            current.hexColor,
            current.opacityPercent,
            enabled,
            current.overlayPermissionGranted
        ).save(context);
    }

    public static void setOverlayPermission(Context context, boolean granted) {
        FilterSettings current = load(context);
        boolean hasFile = new File(context.getFilesDir(), FILE_NAME).isFile();
        if (current.overlayPermissionGranted == granted && hasFile) {
            return;
        }
        new FilterSettings(
            current.hexColor,
            current.opacityPercent,
            current.enabled,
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
            if (!((c >= '0' && c <= '9')
                || (c >= 'A' && c <= 'F')
                || (c >= 'a' && c <= 'f'))) {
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

    private static AtomicFile settingsFile(Context context) {
        return new AtomicFile(new File(context.getFilesDir(), FILE_NAME));
    }

    private static FilterSettings defaults() {
        return new FilterSettings(DEFAULT_COLOR, DEFAULT_OPACITY, false, false);
    }

    private static int clampOpacity(int value) {
        return Math.max(0, Math.min(80, value));
    }
}
