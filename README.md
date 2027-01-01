# LumaVeil

LumaVeil is an Android screen-comfort application with a floating screen filter, custom HEX tint, adjustable intensity, and automatic awareness of Android's system light/dark setting.

The Android project lives directly in [app/](app/). This directory is the project root; there is no nested `app/app` module and no Gradle wrapper.

## Current implementation

- Native Android settings interface.
- Android-approved display-over-other-apps permission flow.
- Transparent, non-touchable screen color overlay.
- Custom six-digit HEX tint and adjustable overlay intensity.
- Draggable floating LumaVeil shortcut.
- Foreground service with a persistent notification and stop action.
- Automatic pause when Android's global system theme is dark.
- Local-only settings storage.

## Build

Read [app/BUILD.md](app/BUILD.md) for Android SDK requirements and build instructions. The project uses the Android SDK command-line build tools and JDK directly.

## Current limitations

The current filter is a color overlay. It does not yet identify individual third-party apps' visual themes or recolor text/background pixels separately. Those capabilities require an explicit screen-capture consent flow and on-device image/text analysis. Protected screens may not be capturable. No screen content is currently captured or uploaded.

LumaVeil is intended to improve nighttime viewing comfort; it does not guarantee eye protection or battery savings on every display.
