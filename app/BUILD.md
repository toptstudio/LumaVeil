# LumaVeil Android Build

This directory is the Android application project root. Keep the manifest, resources, Java source, and build scripts directly inside this directory. There is no nested module directory and no Gradle wrapper.

## Project layout

```text
app/
├── AndroidManifest.xml
├── BUILD.md
├── build.sh
├── gen-debug-key.sh
├── proguard-rules.pro
├── res/
├── src/
└── toolchain/
    └── r8.jar (optional; downloaded automatically when absent)
```

Generated build files are written to `.build/` and `bin/`. The debug keystore is a local development key and is ignored by Git.

## R8 tool location

The optional R8 JAR belongs at:

```text
app/toolchain/r8.jar
```

The build script uses that file when it exists. You do not have to upload it: otherwise, `build.sh` downloads the pinned R8 8.1.56 JAR from Google's Maven repository into that exact location. You can override the path with the `R8_JAR` environment variable.

## Requirements

- JDK 17 or newer: `java`, `javac`, `keytool`.
- Android SDK Platform 36.
- Android SDK Build Tools 36.0.0: `aapt2`, `zipalign`, `apksigner`.
- `curl`, `zip`, and `unzip`.
- Bash.

Set the Android SDK location and run:

```bash
export ANDROID_SDK_ROOT="$HOME/Android/Sdk"
bash build.sh
```

The build compiles resources with AAPT2, compiles Java with `javac`, converts and shrinks bytecode with R8, packages and aligns the APK, signs it with the local debug key, and verifies the resulting package, SDK levels, ZIP structure, and signature.

The first build creates `debug.keystore` automatically. To create or validate it separately:

```bash
bash gen-debug-key.sh
```

## GitHub Actions

The workflow at `.github/workflows/android-build.yml` builds on pushes and pull requests targeting `main`, and can also be started manually from the Actions tab. It restores the cached Android platform JAR and R8 JAR, reuses Build Tools 36.0.0 already installed on current GitHub Ubuntu runners, and installs only missing SDK components. It runs shell checks and CodeQL Java security analysis, builds and verifies the APK, and uploads the APK as a workflow artifact.

To retrieve a build, open the repository's **Actions** tab, open the successful **Android Build and Security Review** run, and download the `LumaVeil-Android-<commit>` artifact.

## Output

```text
app/bin/LumaVeil-Android.apk
```

The APK is signed with a local development key. By default, CI generates a temporary key for each run, so a later APK may require uninstalling the earlier build before installation. For repeatable update installs, create a JKS debug keystore with `bash app/gen-debug-key.sh`, base64-encode it (for example, `base64 -w0 app/debug.keystore`), and save the output as the repository Actions secret `LUMAVEIL_DEBUG_KEYSTORE_BASE64`. The workflow restores and validates that key when the secret is configured. Keep this secret private and never use a development key for production distribution.

## Current implementation limits

The current overlay applies one user-selected color layer and pauses when Android's global system theme is dark. It does not yet detect the theme of each third-party application or preserve text by recoloring image regions. Those are separate milestones requiring explicit MediaProjection consent and on-device visual/text processing. Protected or sensitive screens may not be capturable.
