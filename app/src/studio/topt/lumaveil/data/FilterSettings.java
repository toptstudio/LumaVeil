package studio.topt.lumaveil.data;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Color;

public final class FilterSettings {
    public final String hexColor;
    public final int opacityPercent;
    public final boolean followSystemTheme;
    public final boolean enabled;

    private static final String PREFS_NAME = "lumaveil_settings";
    private static final String KEY_HEX = "filter_hex";
    private static final String KEY_OPACITY = "filter_opacity";
    private static final String KEY_FOLLOW_THEME = "follow_system_theme";
    private static final String KEY_ENABLED = "filter_enabled";

    public FilterSettings(String hexColor, int opacityPercent, boolean followSystemTheme, boolean enabled) {
        this.hexColor = hexColor;
        this.opacityPercent = clampOpacity(opacityPercent);
        this.followSystemTheme = followSystemTheme;
        this.enabled = enabled;
    }

    public static FilterSettings load(Context context) {
        SharedPreferences preferences = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        return new FilterSettings(
            preferences.getString(KEY_HEX, "#FF8C42"),
            preferences.getInt(KEY_OPACITY, 38),
            preferences.getBoolean(KEY_FOLLOW_THEME, true),
            preferences.getBoolean(KEY_ENABLED, false)
        );
    }

    public void save(Context context) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_HEX, hexColor)
            .putInt(KEY_OPACITY, opacityPercent)
            .putBoolean(KEY_FOLLOW_THEME, followSystemTheme)
            .putBoolean(KEY_ENABLED, enabled)
            .apply();
    }

    public static void setEnabled(Context context, boolean enabled) {
        FilterSettings current = load(context);
        new FilterSettings(current.hexColor, current.opacityPercent, current.followSystemTheme, enabled).save(context);
    }

    public static String normalizeHex(String value) {
        if (value == null) return null;
        String digits = value.trim();
        if (digits.startsWith("#")) digits = digits.substring(1);
        if (!digits.matches("(?i)[0-9a-f]{6}")) return null;
        return "#" + digits.toUpperCase(java.util.Locale.ROOT);
    }

    public static Integer parseHex(String value) {
        String normalized = normalizeHex(value);
        if (normalized == null) return null;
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
