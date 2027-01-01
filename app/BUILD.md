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

Generated build files are written to `.build/` and `bin/`. The shared debug keystore is stored at the repository root; downloaded toolchain JARs are ignored by Git.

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

Before compilation, `minify.py` strips Java comments and formatting, removes unused imports, shortens safe private member names, minifies XML, and prunes unreferenced resource definitions/files using references from Java, the manifest and other resources. Public APIs, Android lifecycle methods, reflection-sensitive files and XML `android:onClick` handlers are protected. `javac -g:none` omits local-variable debug metadata; D8 converts compiled Java classes to DEX in release mode without whole-program shrinking or ProGuard rules. The build-time `verify_dex.py` checker validates each DEX file's magic, header, file size, endian marker, SHA-1 signature and Adler-32 checksum before packaging. AAPT2 compacts and sparsely encodes the live resource table, collapses names and shortens resource paths. Resource APK entries are recompressed with Zopfli through `advzip -4` (15 iterations by default). DEX files are then appended uncompressed, `resources.arsc` is restored as an uncompressed ZIP entry, and `zipalign` verifies four-byte alignment before signing. This standalone `build.sh` pipeline does not use Gradle or `shrinkResources true`; resource reachability is checked before AAPT2 compilation. Only runtime state is stored in `filesDir/luma-veil.json` using the keys `H`, `O`, `OP` and `R`. Static UI copy and colors remain in XML resources; they are not copied into Java string literals or JSON. The app contains no Android Log calls, cache scanning or application-written cache data.

## Stable testing signing

The repository-root `debug.keystore` is copied from the existing WebServer-Android debug keystore. Local builds and GitHub Actions use this same JKS file, alias `androiddebugkey`, and the standard Android debug-key password. The key is committed at the repository root so CI does not generate a new signing identity for each run.

This is a shared development/testing key because its source file is in a public repository. Anyone who downloads it can sign an APK with the same identity. It is not a private production signing key. Moving from the old temporary CI key to this key requires one uninstall/reinstall; after that transition, builds using this exact file can install as updates.

API 19 devices require APK v1 (JAR) signing. The build enables v1 alongside v2 and v3 so older Android releases can verify the package while newer devices retain their stronger signature schemes.

## APK size

The project has no AndroidX, Compose, JavaScript runtime, or third-party app runtime dependency. AAPT2 compacts resources and D8 converts Java bytecode to DEX, while Zopfli reduces ZIP entry sizes without using a nonstandard compression method. The editable source mark is `design/ic.svg` (48 × 48 viewBox, three flat shapes). The app uses its compact Android `VectorDrawable` conversion at `res/drawable-v21/ic.xml`; Android 4.4 (API 19–20) uses the shape-only `res/drawable/ic.xml` fallback because framework `VectorDrawable` support begins at API 21. Keep required runtime code, the manifest, and Android-required uncompressed resource-table alignment intact; an APK that is smaller but cannot install is not a valid optimization.

## Output

```text
app/bin/LumaVeil-Android.apk
```


## XML interface resources and DEX packaging

The app's static screen is declared in `res/layout/activity_main.xml`. Text, colors, theme values and card/input/button shapes live in XML resources. `MainActivity.java` binds views and handles input, permission and service actions; it no longer assembles the screen hierarchy programmatically.

The packaging order is deliberate: the resource APK is optimized first, then DEX files are appended with ZIP method `Stored`, followed by the stored `resources.arsc`. The build checks the compression method of every DEX entry and checks four-byte ZIP alignment before signing. Stored, aligned DEX entries can be directly mapped from the APK where supported, but ART may still create verification or compiled-code artifacts according to the Android version and compilation policy.


## Compact state and quiet runtime

The only persistent application state document is `filesDir/luma-veil.json`. Its four keys are `H` (HEX tint), `O` (opacity), `OP` (overlay permission state) and `R` (running state). Visible labels, help text, notification copy and palette values remain in Android XML resources, avoiding duplication in DEX strings or JSON. Runtime Java code contains no Log calls or cache-inspection routines.
