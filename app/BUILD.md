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
└── src/
    └── studio/topt/lumaveil/
```

Generated build files are written to `.build/` and `bin/`. The debug keystore and downloaded R8 tool are local files ignored by Git.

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

The build script downloads pinned R8 8.1.56 from Google's Maven repository if `.toolchain/r8.jar` is not already present. It compiles resources with AAPT2, compiles Java with `javac`, converts and shrinks bytecode with R8, packages and aligns the APK, signs it with the local debug key, and verifies the resulting package and signature.

The first build creates `debug.keystore` automatically. To create or validate it separately:

```bash
bash gen-debug-key.sh
```

## Output

```text
app/bin/LumaVeil-Android.apk
```

The APK is signed with a local development key. Keep that key safe if you need later builds to install as updates over an existing installation. Do not use this key for production distribution.

## Current implementation limits

The current overlay applies one user-selected color layer and pauses when Android's global system theme is dark. It does not yet detect the theme of each third-party application or preserve text by recoloring image regions. Those are separate milestones requiring explicit MediaProjection consent and on-device visual/text processing. Protected or sensitive screens may not be capturable.
