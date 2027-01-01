# LumaVeil

LumaVeil is a tiny native Android screen-comfort app with a transparent display overlay, a custom HEX tint, adjustable filter strength, and a floating shortcut.

## Current implementation

- Native Android controls with a fixed dark appearance for nighttime use.
- Transparent, non-touchable overlay shown over other apps after the user grants Android display-over-other-apps access.
- Custom six-digit HEX tint and adjustable filter strength.
- Floating, draggable LumaVeil shortcut.
- Foreground service with a persistent notification and a stop action.
- Local-only settings storage; the app does not capture or upload screen content.

## Night-reading guidance

A black overlay lowers the apparent luminance of on-screen pixels. A warm HEX tint can reduce the blue component relative to a neutral white display. Keep the strength comfortable enough to preserve text contrast and legibility. This is a software pixel overlay, not a hardware brightness or display-white-point control. Its effect can vary by panel technology and device.

## Build and size

The Android project lives directly in [app/](app/). It uses a Java-only build pipeline without Gradle or third-party UI libraries. Most interface copy is already compiled from Java string literals; fixed theme colours are Java constants, avoiding named colour entries in the resource table. AAPT2 compacts and shortens compiled resources, R8 shrinks and minifies DEX, and Zopfli recompresses APK ZIP entries at maximum compatible DEFLATE settings. The build keeps `resources.arsc` uncompressed and aligned as Android requires. Java/XML source remains readable because source whitespace does not affect compiled APK size.

See [app/BUILD.md](app/BUILD.md) for local build instructions.

## GitHub Actions and signing

GitHub Actions builds and verifies the APK on pushes and pull requests targeting `main`. Builds without a persistent signing key remain downloadable as workflow artifacts, but they do not update the public testing release.

For repeatable installs and updates, configure the repository Actions secrets:
- `LUMAVEIL_SIGNING_KEYSTORE_BASE64`
- `LUMAVEIL_KEYSTORE_PASSWORD`
- `LUMAVEIL_KEY_ALIAS`
- `LUMAVEIL_KEY_PASSWORD`

Keep the keystore private and never commit it to the repository. Do not use a keystore that is already publicly exposed. A change of signing key requires uninstalling the previously installed build once; subsequent builds using the same key can update in place.

## Toolchain

The workflow caches and force-stages API 37.0 `android.jar` and pinned R8 9.5.32 in [app/toolchain/](app/toolchain/README.md). Build Tools 37.0.0 and JDK 17+ are required. No Gradle wrapper or additional app library is needed.

## Testing release

The public `v0.1.0-beta.1` pre-release is updated only when the build is signed with the configured persistent LumaVeil key. The release contains the APK only and is marked as a testing preview.

## Current limitations

The overlay applies one user-selected tint to the screen. It does not identify individual apps' visual themes, selectively recolor text/background regions, or control the hardware backlight. Those capabilities would require additional Android permissions or screen-capture processing and are not implemented. LumaVeil is intended as a user-adjustable comfort filter; it does not guarantee eye protection or improved sleep.
