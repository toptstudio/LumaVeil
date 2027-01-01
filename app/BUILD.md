# LumaVeil Android Build

Copyright (c) 2027 Topt Studio. All rights reserved for original LumaVeil project material. Third-party build components are covered by their own terms; see [NOTICE.md](NOTICE.md).

This directory is the Android application project root. Keep the manifest, resources, Java source, and build scripts directly inside this directory. There is no nested module directory and no Gradle wrapper.

## Project layout

```text
app/
├── AndroidManifest.xml
├── BUILD.md
├── NOTICE.md
├── build.sh
├── minify.py
├── verify_dex.py
├── gen-debug-key.sh
├── res/
├── src/
└── toolchain/
```

Generated build files are written to `.build/` and `bin/`. The shared debug keystore is stored at the repository root; downloaded R8 toolchain JAR are ignored by Git.

## Requirements

- JDK 17 or newer: `java`, `javac`, `keytool`, and `jar`.
- Android SDK Platform 37.0 (API level 37) for compilation; the minimum supported Android version is API 19.
- Android SDK Build Tools 37.0.0: `aapt2`, `zipalign`, and `apksigner`.
- `curl`, `zip`, `unzip`, Bash, and Python 3.
- Optional local ultra compression: `advzip` from the `advancecomp` package. GitHub Actions installs it automatically; local builds fall back to ZIP level 9 if it is unavailable.

Set your SDK location if needed, then run:

```bash
export ANDROID_SDK_ROOT="$HOME/Android/Sdk"
cd app
bash build.sh
```

Before compilation, `build.sh` copies `src/`, `res/` and the manifest into `.build/work/`; `minify.py` modifies only that disposable copy. It minifies XML and prunes unreferenced resource definitions/files using references from Java, the manifest and other resources. Java source is compiled as-is: removing Java comments or whitespace does not reduce DEX size. `javac -g:none` omits local-variable debug metadata; R8 performs whole-program shrinking, optimization, obfuscation and DEX generation in full mode. Narrow keep rules retain the manifest-instantiated activity/service and their framework callbacks. The build-time `verify_dex.py` checker validates each DEX file's magic, header, file size, endian marker, SHA-1 signature and Adler-32 checksum before packaging. The R8 mapping is retained at `.build/reports/r8-mapping.txt`; it is also uploaded as a separate CI artifact for retracing. AAPT2 compacts and sparsely encodes the live resource table, collapses names and shortens resource paths. Resource APK entries are recompressed with Zopfli through `advzip -4` (15 iterations by default). DEX files are DEFLATE-compressed and recompressed with Zopfli; `resources.arsc` is restored as an uncompressed ZIP entry, and `zipalign` verifies four-byte alignment before signing. This standalone `build.sh` pipeline does not use Gradle or `shrinkResources true`; resource reachability is checked before AAPT2 compilation. Only runtime state is stored in `filesDir/luma-veil.json` using the keys `H`, `O`, `OP` and `R`. The main screen is inflated from `res/layout/activity_main.xml`; interface copy and colors live in `res/values/strings.xml` and `res/values/colors.xml`. Java binds controls and handles behavior without rebuilding the view hierarchy or duplicating visible copy. The app contains no Android Log calls, cache scanning or application-written cache data.

## Stable testing signing

The repository-root `debug.keystore` is copied from the existing WebServer-Android debug keystore. Local builds and GitHub Actions use this same JKS file, alias `androiddebugkey`, and the standard Android debug-key password. The key is committed at the repository root so CI does not generate a new signing identity for each run.

This is a shared development/testing key because its source file is in a public repository. Anyone who downloads it can sign an APK with the same identity. It is not a private production signing key. Moving from the old temporary CI key to this key requires one uninstall/reinstall; after that transition, builds using this exact file can install as updates.

API 19 devices require APK v1 (JAR) signing. The build enables v1 alongside v2 and v3 so older Android releases can verify the package while newer devices retain their stronger signature schemes.


## System-bar overlay behavior

The overlay window is configured to extend into system-bar and display-cutout insets on API 30+, with short-edge cutout support on API 28–29. On API 19–27 it uses `FLAG_LAYOUT_IN_SCREEN`. System UI remains above ordinary `TYPE_APPLICATION_OVERLAY` windows by Android design: the tint can be visible behind transparent bar backgrounds but cannot obscure or recolor protected status/navigation icons or controls. See the project's README for user-facing compatibility details.

## APK size

The project has no AndroidX, Compose, JavaScript runtime, or third-party app runtime dependency. AAPT2 compacts resources and R8 converts Java bytecode to DEX, while Zopfli reduces ZIP entry sizes without using a nonstandard compression method. The editable source mark is `design/ic.svg` (48 × 48 viewBox, three flat shapes). The app uses its compact Android `VectorDrawable` conversion at `res/drawable-v21/ic.xml`; Android 4.4 (API 19–20) uses the shape-only `res/drawable/ic.xml` fallback because framework `VectorDrawable` support begins at API 21. Keep required runtime code, the manifest, and Android-required uncompressed resource-table alignment intact; an APK that is smaller but cannot install is not a valid optimization.

## Output

```text
app/bin/LumaVeil-Android.apk
```


## XML layout and DEX packaging

The main screen uses `res/layout/activity_main.xml`. Static copy, colors and drawable shapes remain in Android resources; Java only binds the declared views and wires interactions. Runtime state remains separate in the compact JSON settings file.

DEX entries use standard ZIP DEFLATE compression (and Zopfli recompression when available), while `resources.arsc` remains stored and four-byte aligned before signing. ART may still create verification or compiled-code artifacts according to the Android version and compilation policy.


## Compact state and quiet runtime

The only persistent application state document is `filesDir/luma-veil.json`. Its four keys are `H` (HEX tint), `O` (opacity), `OP` (overlay permission state) and `R` (running state). Visible labels, help text, notification copy and palette values remain in Android XML resources, avoiding duplication in DEX strings or JSON. Runtime Java code contains no Log calls or cache-inspection routines.


## Automated performance checks

The separate `perf/` Gradle project builds the same source tree for AndroidX Macrobenchmark and Baseline Profile generation. It is intentionally excluded from `app/build.sh` and the production APK. Use an API 28+ physical device for reliable results; emulators are useful for regression tracking but not final device performance claims. See `perf/README.md`. When a device-generated `baseline-prof.txt` is committed as `app/baseline-prof.txt`, the build uses SDK `profgen` and the exact R8 mapping to package the binary Baseline Profile and metadata. Baseline Profile installation depends on the distribution/install path; the optional Gradle performance build includes ProfileInstaller.
