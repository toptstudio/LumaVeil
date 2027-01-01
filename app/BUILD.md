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
├── gen-debug-key.sh
├── proguard-rules.pro
├── res/
├── src/
└── toolchain/
    ├── android.jar
    └── r8.jar
```

Generated build files are written to `.build/` and `bin/`. The debug keystore and downloaded toolchain JARs are local build inputs and are ignored by Git.

## Project-local JARs

The build uses these default paths:

```text
app/toolchain/android.jar
app/toolchain/r8.jar
```

The GitHub Actions workflow caches these exact paths. Every workflow run force-copies the installed API 37.0 `android.jar` into `app/toolchain/android.jar` (without moving or damaging the SDK's own copy). It restores pinned R8 9.5.32 into `app/toolchain/r8.jar` if the cached copy is missing. The jars are validated before the build starts.

When you run `build.sh` locally, it copies the API 37.0 platform JAR from your installed SDK into `app/toolchain/android.jar` and downloads R8 9.5.32 if needed. You do not need to manually place either JAR.

## Requirements

- JDK 17 or newer: `java`, `javac`, `keytool`, and `jar`.
- Android SDK Platform 37.0 (API level 37).
- Android SDK Build Tools 37.0.0: `aapt2`, `zipalign`, and `apksigner`.
- `curl`, `zip`, `unzip`, and Bash.

Set the SDK location if it is not installed in a standard location, then run:

```bash
export ANDROID_SDK_ROOT="$HOME/Android/Sdk"
cd app
bash build.sh
```

The script compiles resources with AAPT2, compiles Java with `javac`, converts and shrinks bytecode with R8, packages and aligns the APK, signs it with the local debug key, and verifies the resulting package, SDK levels, ZIP structure, and signature.

The first build creates `debug.keystore` automatically. To create or validate it separately:

```bash
bash gen-debug-key.sh
```

## GitHub Actions

The workflow at `.github/workflows/android-build.yml` builds on pushes and pull requests targeting `main`, and can also be started manually from the Actions tab. Every successful push to `main` publishes or updates the `v0.1.0-beta.1` testing pre-release with one APK asset. It caches the project-local JARs, installs only missing Android SDK components, force-stages the platform and R8 JARs in `app/toolchain/`, runs shell checks and CodeQL Java security analysis, builds and verifies the APK, and uploads the APK as a workflow artifact.

To retrieve a build, open the repository's **Actions** tab, open the successful **Android Build and Security Review** run, and download the `LumaVeil-Android-<commit>` artifact.

## Output

```text
app/bin/LumaVeil-Android.apk
```

The APK is signed with a local development key. The GitHub workflow publishes `LumaVeil-0.1.0.apk` as a testing pre-release; this is a public testing preview and may contain bugs or incomplete features, so it is not intended for production use. By default, CI generates a temporary key for each run, so a later APK may require uninstalling the earlier build before installation. For repeatable update installs, create a JKS debug keystore with `bash app/gen-debug-key.sh`, base64-encode it (for example, `base64 -w0 app/debug.keystore`), and save the output as the repository Actions secret `LUMAVEIL_DEBUG_KEYSTORE_BASE64`. The workflow restores and validates that key when the secret is configured. Keep this secret private and never use a development key for production distribution.

## Current implementation limits

The current overlay applies one user-selected color layer and pauses when Android's global system theme is dark. It does not yet detect the theme of each third-party application or preserve text by recoloring image regions separately. Those are separate milestones requiring explicit MediaProjection consent and on-device visual/text processing. Protected or sensitive screens may not be capturable.
