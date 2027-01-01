# LumaVeil

LumaVeil is a tiny native Android screen-comfort app with a transparent display overlay, a custom HEX tint, adjustable filter strength, with a persistent foreground notification while the filter is running.

## Current implementation

- Native Android controls with a fixed dark appearance for nighttime use.
- Transparent, non-touchable overlay shown over other apps after the user grants Android display-over-other-apps access.
- Custom six-digit HEX tint and adjustable filter strength.
- Foreground service with a persistent running notification and a stop action; the service keeps the filter active when the app is in the background.
- One local JSON state file in `filesDir/luma-veil.json` containing only `H` (HEX color), `O` (opacity), `OP` (overlay permission) and `R` (running state); no database or SharedPreferences.
- Permission-loss reconciliation keeps JSON `R=0` when overlay access is unavailable and updates the open main screen when the foreground service stops.

## Runtime storage

LumaVeil stores its small settings document at `filesDir/luma-veil.json`. It does not write app data into `cacheDir`. Android may still create its own ART/Dalvik optimized-code artifacts for installed DEX files; those are managed by Android, not by LumaVeil's Java code. Build outputs are separate and live in `app/.build/`, `app/bin/` and the project toolchain directory.

The app contains no application Log calls or cache-inspection code. Android may still produce its own ART-managed verification/optimization artifacts.

## Night-reading guidance

A black overlay lowers the apparent luminance of on-screen pixels. A warm HEX tint can reduce the blue component relative to a neutral white display. Keep the strength comfortable enough to preserve text contrast and legibility. This is a software pixel overlay, not a hardware brightness or display-white-point control. Its effect can vary by panel technology and device.

## Build and size

The Android project lives directly in [app/](app/). It uses a standalone Java build pipeline without Gradle or third-party UI libraries and supports Android API 19 and newer. Its build-time minifier compacts Java/XML source, removes unused imports and unreferenced resources, and shortens safe private identifiers while preserving Android/public entry points. D8 converts compiled Java classes to DEX without R8 shrinking or ProGuard rules; a build-time DEX verifier checks headers and checksums; AAPT2 compacts the live resource set; Zopfli recompresses the resource APK entries. DEX and `resources.arsc` are appended uncompressed and four-byte aligned before APK signing. Java compilation omits local-variable debug metadata. GitHub Actions signs with the stable repository-root `debug.keystore` and keeps v1 signing enabled for Android 4.4.

See [app/BUILD.md](app/BUILD.md) for local build instructions. Python 3 is required by the source/resource minifier.

## GitHub Actions and signing

GitHub Actions uses the repository-root `debug.keystore` copied from the existing WebServer-Android project. The workflow validates this JKS and signs each build with the same alias and credentials, so subsequent APKs can be installed as in-place updates.

This is a shared public debug identity, not a private production key: anyone who downloads the keystore can sign APKs with the same identity. The first install after changing from a differently signed temporary build requires one uninstall/reinstall; later builds signed with the same file update normally.

## Toolchain

The workflow caches and force-stages API 37.0 `android.jar` and pinned D8 9.5.32 in [app/toolchain/](app/toolchain/README.md). Build Tools 37.0.0 and JDK 17+ are required. No Gradle wrapper or additional app library is needed.

## Testing release

The `Android` branch workflow publishes or updates the public `v0.1.0-beta.1` testing pre-release after a successful signed build. The release contains the APK only and is marked as a testing preview.

## Current limitations

The overlay applies one user-selected tint to the screen. It does not identify individual apps' visual themes, selectively recolor text/background regions, or control the hardware backlight. Those capabilities would require additional Android permissions or screen-capture processing and are not implemented. LumaVeil is intended as a user-adjustable comfort filter; it does not guarantee eye protection or improved sleep.


## XML-driven interface and APK packaging

The main screen structure is defined in `app/res/layout/activity_main.xml`; interface text is in `app/res/values/strings.xml`, colors are in `colors.xml`, and reusable panel/button shapes are XML drawables. Java remains responsible for interactions, permission checks, the overlay service and JSON settings state. These Android resources are compiled into the APK and are not separate post-install cache files.

The build compresses resource entries first, then adds `classes.dex` as a stored ZIP entry and restores `resources.arsc` as stored. `zipalign` aligns uncompressed entries before APK signing. This permits direct mapping of aligned APK entries where Android supports it; it does not disable ART verification, JIT/AOT compilation or Android-managed runtime artifacts.


## Resource and state separation

The JSON document contains operational state only: `H`, `O`, `OP` and `R`. Static interface text and colors stay in Android XML resources and are not duplicated in Java string literals or JSON. Java retains the runtime logic and view bindings. The application has no Log calls and no cache-diagnostics code.
