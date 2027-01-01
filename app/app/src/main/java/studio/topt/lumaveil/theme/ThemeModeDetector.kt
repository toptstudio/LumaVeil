package studio.topt.lumaveil.theme

import android.content.Context
import android.content.res.Configuration

object ThemeModeDetector {
    fun isSystemDark(context: Context): Boolean {
        val mode = context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
        return mode == Configuration.UI_MODE_NIGHT_YES
    }
}
