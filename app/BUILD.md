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
```

Generated build files are written to `.build/` and `bin/`. Local debug keystores and downloaded toolchain JARs are ignored by Git.

## Requirements

- JDK 17 or newer: `java`, `javac`, `keytool`, and `jar`.
- Android SDK Platform 37.0 (API level 37).
- Android SDK Build Tools 37.0.0: `aapt2`, `zipalign`, and `apksigner`.
- `curl`, `zip`, `unzip`, and Bash.

Set your SDK location if needed, then run:

```bash
export ANDROID_SDK_ROOT="$HOME/Android/Sdk"
cd app
bash build.sh
```

The build compiles resources with AAPT2, optimizes the compiled resource table (compact entries, collapsed names, shortened paths and deduplicated values), compiles Java with `javac`, then uses R8 to shrink, optimize, repackage and obfuscate bytecode. It packages, aligns, signs and verifies the APK.

## Persistent GitHub Actions signing

Do not store a keystore in this public repository. To keep Android update compatibility, configure these **repository Actions secrets**:

| Secret | Value |
|---|---|
| `LUMAVEIL_SIGNING_KEYSTORE_BASE64` | Base64-encoded private JKS keystore |
| `LUMAVEIL_KEYSTORE_PASSWORD` | Keystore password |
| `LUMAVEIL_KEY_ALIAS` | Alias inside the JKS |
| `LUMAVEIL_KEY_PASSWORD` | Private-key password |

The workflow restores and validates the keystore before signing. If the key is not configured, CI still creates a test artifact with a temporary debug key, but it skips updating the public testing release so that an unrepeatable signature is not distributed.

A keystore must be private, unique to LumaVeil, and backed up securely. Never use a key found in a public repository. The first installation after moving away from an old temporary key requires uninstalling that old app; subsequent builds with the same key install as updates.

## APK size

The project has no AndroidX, Compose, JavaScript runtime, or other third-party runtime dependency. AAPT2 optimizes compiled Android resources, while R8 runs in release mode with code shrinking, optimization and obfuscation. The vector logo avoids a bundled bitmap. The previous APK was 25,077 bytes (about 24.5 KiB). A 20 KB result is a stretch goal; preserve required runtime code and resources rather than breaking the app to reach a number.

## Output

```text
app/bin/LumaVeil-Android.apk
```
