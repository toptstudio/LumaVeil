package com.luma.veil;

import android.content.Context;
import android.graphics.Color;
import android.util.AtomicFile;
import org.json.JSONObject;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Locale;

public final class FilterSettings {
    private static final String FILE = "luma-veil.json";
    private static final int LIMIT = 1024;
    private static final String H = "H", O = "O", OP = "OP", R = "R";

    public final String hexColor;
    public final int opacityPercent;
    public final boolean enabled;
    public final boolean overlayPermissionGranted;

    public FilterSettings(String hex, int opacity, boolean running, boolean permission) {
        String normalized = normalizeHex(hex);
        hexColor = normalized == null ? "000000" : normalized;
        opacityPercent = Math.max(0, Math.min(80, opacity));
        overlayPermissionGranted = permission;
        enabled = running && permission;
    }

    private static AtomicFile settingsFile(Context context) {
        return new AtomicFile(new File(context.getFilesDir(), FILE));
    }

    public static FilterSettings load(Context context) {
        AtomicFile file = settingsFile(context);
        try (FileInputStream in = file.openRead()) {
            byte[] data = new byte[LIMIT + 1];
            int count = 0;
            int n;
            while ((n = in.read(data, count, data.length - count)) != -1) {
                count += n;
                if (count > LIMIT) return defaults(context);
            }
            JSONObject json = new JSONObject(new String(data, 0, count, StandardCharsets.UTF_8));
            Object hexValue = json.opt(H);
            String rawHex = hexValue instanceof String ? (String) hexValue : null;
            String normalized = normalizeHex(rawHex);
            int rawOpacity = json.optInt(O, 38);
            int rawPermission = json.optInt(OP, 0);
            int rawRunning = json.optInt(R, 0);
            FilterSettings state = new FilterSettings(
                normalized, rawOpacity, rawRunning == 1, rawPermission == 1
            );
            if (json.length() != 4 || normalized == null || !normalized.equals(rawHex)
                || !json.has(O) || !json.has(OP) || !json.has(R)
                || rawOpacity != state.opacityPercent
                || rawPermission != (state.overlayPermissionGranted ? 1 : 0)
                || rawRunning != (state.enabled ? 1 : 0)) {
                state.save(context);
            }
            return state;
        } catch (Exception invalid) {
            return defaults(context);
        }
    }

    public void save(Context context) {
        AtomicFile file = settingsFile(context);
        FileOutputStream out = null;
        try {
            JSONObject json = new JSONObject();
            json.put(H, hexColor);
            json.put(O, opacityPercent);
            json.put(OP, overlayPermissionGranted ? 1 : 0);
            json.put(R, enabled ? 1 : 0);
            out = file.startWrite();
            out.write(json.toString().getBytes(StandardCharsets.UTF_8));
            file.finishWrite(out);
            out = null;
        } catch (Exception ignored) {
            if (out != null) {
                try {
                    file.failWrite(out);
                } catch (RuntimeException ignoredAgain) {
                }
            }
        }
    }

    public FilterSettings withEnabled(boolean running) {
        return new FilterSettings(
            hexColor, opacityPercent, running, overlayPermissionGranted
        );
    }

    public FilterSettings withHexColor(String hex) {
        return new FilterSettings(hex, opacityPercent, enabled, overlayPermissionGranted);
    }

    public FilterSettings withOpacity(int opacity) {
        return new FilterSettings(hexColor, opacity, enabled, overlayPermissionGranted);
    }

    public FilterSettings withOverlayPermission(boolean granted) {
        return new FilterSettings(hexColor, opacityPercent, enabled && granted, granted);
    }

    public static FilterSettings setEnabled(Context context, boolean enabled) {
        FilterSettings current = load(context);
        boolean permission = OverlayCompat.hasPermission(context);
        FilterSettings next = current.withOverlayPermission(permission).withEnabled(enabled);
        if (current.enabled != next.enabled
            || current.overlayPermissionGranted != next.overlayPermissionGranted) {
            next.save(context);
        }
        return next;
    }

    public static FilterSettings setOverlayPermission(Context context, boolean granted) {
        FilterSettings current = load(context);
        FilterSettings next = current.withOverlayPermission(granted);
        if (current.overlayPermissionGranted == granted && current.enabled == next.enabled
            && settingsFile(context).getBaseFile().isFile()) {
            return current;
        }
        next.save(context);
        return next;
    }

    public static String normalizeHex(String value) {
        if (value == null) return null;
        String digits = value.trim();
        if (digits.length() != 6) return null;
        for (int i = 0; i < digits.length(); i++) {
            char c = digits.charAt(i);
            if (!isHexDigit(c)) return null;
        }
        return digits.toUpperCase(Locale.ROOT);
    }

    public static Integer parseHex(String value) {
        String normalized = normalizeHex(value);
        if (normalized == null) return null;
        try {
            return Color.parseColor("#" + normalized);
        } catch (IllegalArgumentException ignored) {
            return null;
        }
    }

    static boolean isHexDigit(char c) {
        return (c >= '0' && c <= '9') || (c >= 'A' && c <= 'F') || (c >= 'a' && c <= 'f');
    }

    private static FilterSettings defaults(Context context) {
        FilterSettings state = new FilterSettings("000000", 38, false, false);
        state.save(context);
        return state;
    }
}
