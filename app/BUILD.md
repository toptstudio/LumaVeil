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
- `curl`, `zip`, `unzip`, Bash, and Python 3.
- Optional local ultra compression: `advzip` from the `advancecomp` package. GitHub Actions installs it automatically; local builds fall back to ZIP level 9 if it is unavailable.

Set your SDK location if needed, then run:

```bash
export ANDROID_SDK_ROOT="$HOME/Android/Sdk"
cd app
bash build.sh
```

Before compilation, `minify.py` strips Java comments and formatting, removes unused imports, shortens safe private member names, minifies XML, and prunes unreferenced resource definitions/files using references from Java, the manifest and other resources. Public APIs, Android lifecycle methods, reflection-sensitive files and XML `android:onClick` handlers are protected. `javac -g:none` omits local-variable debug metadata; R8 then performs release shrinking, optimization, obfuscation and debug-log removal with narrow Android component keep rules. AAPT2 compacts and sparsely encodes the live resource table, collapses names and shortens resource paths. The APK is recompressed with Zopfli through `advzip -4` (15 iterations by default), then `resources.arsc` is restored as an uncompressed ZIP entry and `zipalign` verifies four-byte alignment before signing. This standalone `build.sh` pipeline does not use Gradle or `shrinkResources true`; resource reachability is checked before AAPT2 compilation.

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

The project has no AndroidX, Compose, JavaScript runtime, or third-party app runtime dependency. AAPT2 and R8 optimize resources and DEX, while Zopfli reduces ZIP entry sizes without using a nonstandard compression method. The vector logo avoids a bundled bitmap. Keep required runtime code, the manifest, and Android-required uncompressed resource-table alignment intact; an APK that is smaller but cannot install is not a valid optimization.

## Output

```text
app/bin/LumaVeil-Android.apk
```
