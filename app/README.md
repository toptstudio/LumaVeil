# LumaVeil Android

This directory is the Gradle project root. Open this `app/` directory in Android Studio.

## Current starter

- Native Android settings screen.
- User-granted `SYSTEM_ALERT_WINDOW` permission flow.
- Transparent, non-touchable color overlay.
- Custom six-digit HEX tint and adjustable intensity.
- Draggable floating L shortcut that opens the settings screen.
- Persistent foreground notification with a Turn off action.
- Automatic pause when Android's system theme is dark.
- Settings persisted locally with SharedPreferences.

## Build

Requirements:

- JDK 17
- Android SDK Platform 36
- Android Gradle Plugin 9.6.0
- Gradle 9.9.3 (downloaded automatically by the Gradle wrapper)

From this directory, run:

```bash
./gradlew :app:assembleDebug
```

On Windows, run:

```bat
gradlew.bat :app:assembleDebug
```

The debug APK is generated at:

```
app/build/outputs/apk/debug/app-debug.apk
```

## Important implementation boundaries

The current filter is a color overlay. System theme awareness reads Android's global night-mode configuration; it does not inspect the visual theme of every third-party app.

Text-aware background replacement and per-app visual analysis are not implemented in this starter. A future implementation will need an explicit MediaProjection consent flow, on-device text/region analysis, careful handling of protected content, and performance controls. MediaProjection sessions require user consent and have additional lifecycle restrictions on modern Android versions.

Overlay touch-through is intentionally kept below 80% opacity to reduce the chance of Android obscuring-touch restrictions blocking interaction. Some system surfaces and protected screens may appear above or prevent overlay behavior.

All current settings are stored locally. No screen content is captured or uploaded.
