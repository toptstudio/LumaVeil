package com.luma.veil;

import android.content.Context;
import android.graphics.Color;
import android.util.AtomicFile;
import org.json.JSONObject;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileNotFoundException;
import java.io.FileOutputStream;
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
        try (FileInputStream in = file.openRead(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            byte[] buffer = new byte[256];
            int n;
            while ((n = in.read(buffer)) != -1) {
                if (out.size() + n > LIMIT) return defaults(context);
                out.write(buffer, 0, n);
            }
            JSONObject json = new JSONObject(new String(out.toByteArray(), "UTF-8"));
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
        } catch (FileNotFoundException missing) {
            return defaults(context);
        } catch (Exception invalid) {
            return defaults(context);
        }
    }

    public void save(Context context) {
        AtomicFile file = new AtomicFile(new File(context.getFilesDir(), FILE));
        FileOutputStream out = null;
        try {
            JSONObject json = new JSONObject();
            json.put(H, hexColor);
            json.put(O, opacityPercent);
            json.put(OP, overlayPermissionGranted ? 1 : 0);
            json.put(R, enabled ? 1 : 0);
            out = file.startWrite();
            out.write(json.toString().getBytes("UTF-8"));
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

    public static void setEnabled(Context context, boolean enabled) {
        FilterSettings current = load(context);
        boolean permission = OverlayCompat.hasPermission(context);
        FilterSettings next = new FilterSettings(
            current.hexColor, current.opacityPercent, enabled && permission, permission
        );
        if (current.enabled != next.enabled
            || current.overlayPermissionGranted != next.overlayPermissionGranted) {
            next.save(context);
        }
    }

    public static void setOverlayPermission(Context context, boolean granted) {
        FilterSettings current = load(context);
        boolean running = granted && current.enabled;
        if (current.overlayPermissionGranted == granted && current.enabled == running
            && settingsFile(context).getBaseFile().isFile()) return;
        new FilterSettings(
            current.hexColor, current.opacityPercent, running, granted
        ).save(context);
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
