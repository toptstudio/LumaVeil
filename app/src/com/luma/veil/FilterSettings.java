package com.luma.veil;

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
    private static final String FN = "luma-veil.json";
    private static final String DC = "000000";
    private static final int DO = 38;
    private static final int MJB = 1024;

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
                if (output.size() + count > MJB) {
                    return restoreDefaults(context);
                }
                output.write(buffer, 0, count);
            }

            JSONObject json = new JSONObject(new String(output.toByteArray(), "UTF-8"));
            Object storedHex = json.opt(H);
            String rawHex = storedHex instanceof String ? (String) storedHex : null;
            String normalized = normalizeHex(rawHex);
            int rawOpacity = json.optInt(O, DO);
            FilterSettings result = new FilterSettings(
                normalized,
                rawOpacity,
                json.optInt(R, 0) == 1,
                json.optInt(OP, 0) == 1
            );

            if (!json.has(H)
                || normalized == null
                || !normalized.equals(rawHex)
                || !json.has(O)
                || !json.has(OP)
                || !json.has(R)
                || result.opacityPercent != rawOpacity) {
                result.save(context);
            }
            return result;
        } catch (Exception ignored) {
            return restoreDefaults(context);
        }
    }

    public void save(Context context) {
        AtomicFile file = settingsFile(context);
        FileOutputStream output = null;
        String json = "{\"H\":\"" + hexColor
            + "\",\"O\":" + opacityPercent
            + ",\"OP\":" + (overlayPermissionGranted ? 1 : 0)
            + ",\"R\":" + (enabled ? 1 : 0) + "}";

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
        boolean hasFile = new File(context.getFilesDir(), FN).isFile();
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
