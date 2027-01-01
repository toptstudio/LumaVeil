package studio.topt.lumaveil.theme;

import android.content.Context;
import android.content.res.Configuration;

public final class ThemeModeDetector {
    private ThemeModeDetector() {}

    public static boolean isSystemDark(Context context) {
        int mode = context.getResources().getConfiguration().uiMode
            & Configuration.UI_MODE_NIGHT_MASK;
        return mode == Configuration.UI_MODE_NIGHT_YES;
    }
}
