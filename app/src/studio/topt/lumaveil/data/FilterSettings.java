package studio.topt.lumaveil.data;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Color;

import java.util.Locale;

public final class FilterSettings {
    private static final String DEFAULT_HEX_COLOR = "#000000";
    private static final String PREFS_NAME = "lumaveil_settings";
    private static final String KEY_HEX = "filter_hex";
    private static final String KEY_OPACITY = "filter_opacity";
    private static final String KEY_ENABLED = "filter_enabled";

    public final String hexColor;
    public final int opacityPercent;
    public final boolean enabled;

    public FilterSettings(String hexColor, int opacityPercent, boolean enabled) {
        String normalized = normalizeHex(hexColor);
        this.hexColor = normalized == null ? DEFAULT_HEX_COLOR : normalized;
        this.opacityPercent = clampOpacity(opacityPercent);
        this.enabled = enabled;
    }

    public static FilterSettings load(Context context) {
        SharedPreferences preferences = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        return new FilterSettings(
            preferences.getString(KEY_HEX, DEFAULT_HEX_COLOR),
            preferences.getInt(KEY_OPACITY, 38),
            preferences.getBoolean(KEY_ENABLED, false)
        );
    }

    public void save(Context context) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_HEX, hexColor)
            .putInt(KEY_OPACITY, opacityPercent)
            .putBoolean(KEY_ENABLED, enabled)
            .apply();
    }

    public static void setEnabled(Context context, boolean enabled) {
        FilterSettings current = load(context);
        new FilterSettings(current.hexColor, current.opacityPercent, enabled).save(context);
    }

    public static String normalizeHex(String value) {
        if (value == null) {
            return null;
        }
        String digits = value.trim();
        if (digits.startsWith("#")) {
            digits = digits.substring(1);
        }
        if (!digits.matches("(?i)[0-9a-f]{6}")) {
            return null;
        }
        return "#" + digits.toUpperCase(Locale.ROOT);
    }

    public static Integer parseHex(String value) {
        String normalized = normalizeHex(value);
        if (normalized == null) {
            return null;
        }
        try {
            return Color.parseColor(normalized);
        } catch (IllegalArgumentException ignored) {
            return null;
        }
    }

    private static int clampOpacity(int value) {
        return Math.max(0, Math.min(80, value));
    }
}
