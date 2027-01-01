# LumaVeil

LumaVeil is a native Android screen-comfort app for people who use their phone late at night or in very dim surroundings. It applies an adjustable colour tint over on-screen content, which can help make a display feel less harsh when the lowest Android brightness setting still feels too bright. It is useful as a visual adjustment on LCD/IPS phones too, but it does not control the physical backlight or change hardware flicker behaviour.

## Current implementation

- Native Android controls inflated from `app/res/layout/activity_main.xml`, with shared copy and palette values in XML resources.
- Transparent, non-touchable overlay shown over other apps after the user grants Android display-over-other-apps access.
- Custom six-digit HEX tint and adjustable filter strength.
- Foreground service with a persistent running notification and a stop action; the service keeps the filter active when the app is in the background.
- One local JSON state file in `filesDir/luma-veil.json` containing only `H` (HEX color), `O` (opacity), `OP` (overlay permission) and `R` (running state); no database or SharedPreferences.
- Permission-loss reconciliation keeps JSON `R=0` when overlay access is unavailable and updates the open main screen when the foreground service stops.

## Runtime storage

LumaVeil stores its small settings document at `filesDir/luma-veil.json`. It does not write app data into `cacheDir`. Android may still create its own ART/Dalvik optimized-code artifacts for installed DEX files; those are managed by Android, not by LumaVeil's Java code. Build outputs are separate and live in `app/.build/`, `app/bin/` and the project toolchain directory.

The app contains no application Log calls or cache-inspection code. Android may still produce its own ART-managed verification/optimization artifacts.

## Intended use and late-night comfort

LumaVeil is designed for people who read or use their phones in dim rooms and at night, especially when the display still feels uncomfortably bright after Android brightness has reached its minimum. It applies a user-selected colour tint to the rendered screen image. You can adjust the tint and strength to find a setting that looks comfortable while preserving readable text.

This can be useful on IPS/LCD phones, but the distinction matters: an LCD uses a separate backlight. LumaVeil can darken the image seen through the LCD pixels, but it does not lower the backlight hardware setting, extend the phone's brightness range, or change PWM/backlight flicker. It is not a guaranteed battery saver or a hardware dimmer. Low-brightness flicker behaviour varies by exact device and cannot be inferred from the IPS label alone.

A bright screen against a completely dark room can feel harsh. Where practical, use a small indirect light nearby, reduce glare, keep comfortable text size and contrast, and take regular breaks. Start with a low filter strength and use only as much as needed; if the image becomes difficult to read or causes discomfort, adjust the brightness, reduce the tint or turn the filter off.

Screen use can contribute to temporary digital eye strain, dryness or headaches, especially during long sessions with reduced blinking. Normal blue light from phone screens has not been shown to cause retinal damage. LumaVeil is not a medical treatment, does not prevent eye disease, and cannot guarantee relief or better sleep. Stop using it if symptoms worsen and seek professional eye-care advice for persistent or severe symptoms.

General guidance references: [American Academy of Ophthalmology — Digital devices and your eyes](https://www.aao.org/eye-health/diseases/digital-devices-your-eyes), [Computers, digital devices and eye strain](https://www.aao.org/eye-health/treatments/computer-usage), and [Should you use night mode to reduce blue light?](https://www.aao.org/eye-health/glasses-contacts/should-you-use-night-mode-to-reduce-blue-light). These are general comfort suggestions, not a medical assessment.

## Build and size

The Android project lives directly in [app/](app/). It uses a standalone Java build pipeline without Gradle or third-party UI libraries and supports Android API 19 and newer. Builds use an isolated `.build/work/` copy. The XML/resource optimizer minifies XML and prunes unreachable resources without rewriting Java source. Pinned R8 9.5.32 performs whole-program shrinking, optimization, obfuscation and DEX generation with narrow Android component keep rules; a DEX verifier checks headers and checksums. DEX entries use standard DEFLATE compression and Zopfli recompresses the APK package. Only resources referenced by the app remain in the resource table, including the XML screen layout, static text, colors, drawable shapes, app icon and notification strings; `resources.arsc` is kept uncompressed and aligned before signing. Java compilation omits local-variable debug metadata. GitHub Actions signs with the stable repository-root `debug.keystore` and keeps v1 signing enabled for Android 4.4.

See [app/BUILD.md](app/BUILD.md) for local build instructions. Python 3 is required by the XML/resource optimizer.

## GitHub Actions and signing

GitHub Actions uses the repository-root `debug.keystore` copied from the existing WebServer-Android project. The workflow validates this JKS and signs each build with the same alias and credentials, so subsequent APKs can be installed as in-place updates.

This is a shared public debug identity, not a private production key: anyone who downloads the keystore can sign APKs with the same identity. The first install after changing from a differently signed temporary build requires one uninstall/reinstall; later builds signed with the same file update normally.

## Toolchain

The workflow caches and force-stages API 37.0 `android.jar` and pinned R8 9.5.32 in [app/toolchain/](app/toolchain/README.md). Build Tools 37.0.0 and JDK 17+ are required. No Gradle wrapper or additional app library is needed.

## Testing release

The `Android` branch workflow publishes or updates the public `v0.1.0-beta.1` testing pre-release after a successful signed build. The release contains the APK only and is marked as a testing preview.

## Current limitations

The overlay applies one user-selected tint to the screen. It does not identify individual apps' visual themes, selectively recolor text/background regions, or control the hardware backlight. Those capabilities would require additional Android permissions or screen-capture processing and are not implemented. LumaVeil is intended as a user-adjustable comfort filter; it does not guarantee eye protection or improved sleep.


## XML interface and APK packaging

The main screen is inflated from `app/res/layout/activity_main.xml`. Static text, colors and drawable shapes are maintained in Android resources, while Java binds the controls and handles their behavior. Runtime settings remain in the single JSON state file.

The APK uses standard DEFLATE compression for DEX entries, then Zopfli recompresses the package. `resources.arsc` is restored uncompressed and ZIP alignment is verified before signing. XML/resource optimization occurs only under `app/.build/work`; checked-in Java source remains readable. The R8 mapping is saved under `app/.build/reports/` for retracing and Baseline Profile conversion.


## Resource and state separation

The JSON document contains operational state only: `H`, `O`, `OP` and `R`. Static interface labels and visual resources are defined in Android XML; Java contains interaction and service logic only. The application has no Log calls or cache-diagnostics code.


## Performance measurement

The optional `perf/` Gradle project reuses the same Java, XML and manifest sources without adding benchmark libraries to the production build. It includes cold-start, memory and HEX-editing Macrobenchmarks plus a Baseline Profile generator. See [perf/README.md](perf/README.md). These measurements run on an Android 15/16 emulator or physical device; the production build remains the standalone R8 pipeline.


## System-bar coverage and Android compatibility

The screen tint window is laid out edge-to-edge. On Android 15 and 16, it extends behind transparent status/navigation-bar backgrounds and into display cutouts where the platform permits it; on API 28–29 it uses the short-edge cutout mode, and on API 19–27 it uses the full-screen layout flag.

Android deliberately renders protected system UI above ordinary application overlay windows. LumaVeil can tint the pixels behind a transparent system-bar background, but it cannot cover or recolor the status icons, gesture pill, three-button navigation controls, keyboard, or other protected system windows. Opaque system bars used by another app or OEM may also hide the tint in those regions. The overlay is non-focusable and non-touchable so navigation gestures and buttons continue to work.

The LumaVeil activity itself uses transparent edge-to-edge system bars where supported. The overlay cannot change another application's system-bar color or force that application's navigation bar to be transparent.
