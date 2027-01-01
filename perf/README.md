# LumaVeil performance lab

This optional Gradle project reuses the production Java sources, manifest and XML resources from `../app/`. Macrobenchmark and ProfileInstaller dependencies stay outside the standalone production APK build.

## Toolchain

- JDK 17+
- Android SDK Platform 37 and Build Tools 37.0.0
- Gradle 9.6.0
- Android Gradle Plugin 9.5.0
- AndroidX Macrobenchmark and Baseline Profile 1.5.0

Open this directory in Android Studio, or run Gradle 9.6.0 from this directory.

## Generate a Baseline Profile

Use a physical device running Android 15 or newer for profile generation where possible. The benchmark module supports Android 9 / API 28 and newer.

```bash
gradle -p perf :app:generateReleaseBaselineProfile
```

The profile generator exercises cold launch, HEX editing, filter activation and filter shutdown. Find the generated human-readable profile with:

```bash
find perf/app -path '*baselineProfiles*' -name 'baseline-prof.txt' -print
```

The app's R8 mapping is saved at `app/.build/reports/r8-mapping.txt`. Keep this mapping alongside the exact APK and source revision used for profile generation. When the production build is later configured to consume a profile, map the generated profile through that R8 mapping before packaging it.

ProfileInstaller is included only in this optional Gradle performance build. It is not included in the standalone production APK, so the performance variant is not a release artifact.

## Run Macrobenchmarks

Connect an API 28+ device with USB debugging enabled, then run:

```bash
gradle -p perf :macrobenchmark:connectedCheck
```

The tests compare cold startup with no profile versus a required Baseline Profile, and measure the HEX editing frame path and memory use. Compare medians across repeated runs on the same device, Android build, thermal state and battery level. Do not compare emulator results directly with physical-device results.

## Android 15 and 16 coverage

The `Performance and Edge-to-Edge Checks` GitHub Actions workflow runs the suite on API 35 (Android 15) and API 36 (Android 16) emulators. These jobs are useful for compatibility and regression checks; they are not substitutes for measuring battery, thermal and display behavior on physical devices.

## Measurements and interpretation

- `StartupTimingMetric` reports time to initial display and time to full display.
- `FrameTimingMetric` reports frame timing/jank for HEX editing.
- `MemoryUsageMetric` tracks process memory.
- The profile generator covers startup, HEX editing and the foreground filter service.
- The CI profile generator uses emulator AppOps/notification grants. Test the overlay, navigation gestures and status/navigation bar appearance separately on real devices.

Keep a Baseline Profile only when profile-enabled results improve or at least do not regress the same critical journey. Regenerate after meaningful changes to startup or interaction code.
