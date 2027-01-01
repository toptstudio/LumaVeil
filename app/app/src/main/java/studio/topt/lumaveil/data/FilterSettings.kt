package studio.topt.lumaveil.data

import android.content.Context
import android.graphics.Color

data class FilterSettings(
    val hexColor: String = "#FF8C42",
    val opacityPercent: Int = 38,
    val followSystemTheme: Boolean = true,
    val enabled: Boolean = false
) {
    companion object {
        private const val PREFS_NAME = "lumaveil_settings"
        private const val KEY_HEX = "filter_hex"
        private const val KEY_OPACITY = "filter_opacity"
        private const val KEY_FOLLOW_THEME = "follow_system_theme"
        private const val KEY_ENABLED = "filter_enabled"

        fun load(context: Context): FilterSettings {
            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            return FilterSettings(
                hexColor = prefs.getString(KEY_HEX, "#FF8C42") ?: "#FF8C42",
                opacityPercent = prefs.getInt(KEY_OPACITY, 38).coerceIn(0, 80),
                followSystemTheme = prefs.getBoolean(KEY_FOLLOW_THEME, true),
                enabled = prefs.getBoolean(KEY_ENABLED, false)
            )
        }

        fun save(context: Context, settings: FilterSettings) {
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY_HEX, settings.hexColor)
                .putInt(KEY_OPACITY, settings.opacityPercent.coerceIn(0, 80))
                .putBoolean(KEY_FOLLOW_THEME, settings.followSystemTheme)
                .putBoolean(KEY_ENABLED, settings.enabled)
                .apply()
        }

        fun setEnabled(context: Context, enabled: Boolean) {
            val current = load(context)
            save(context, current.copy(enabled = enabled))
        }

        fun normalizeHex(value: String): String? {
            val digits = value.trim().removePrefix("#")
            if (!digits.matches(Regex("^[0-9a-fA-F]{6}$"))) return null
            return "#" + digits.uppercase()
        }

        fun parseHex(value: String): Int? {
            val normalized = normalizeHex(value) ?: return null
            return runCatching { Color.parseColor(normalized) }.getOrNull()
        }
    }
}
