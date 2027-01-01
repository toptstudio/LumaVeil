# Local Android build toolchain

Copyright (c) 2027 Topt Studio. All rights reserved for original LumaVeil project material. See [NOTICE.md](../NOTICE.md) for third-party notices.

The build uses two project-local JARs:

```text
app/toolchain/android.jar
app/toolchain/r8.jar
```

- `android.jar` is copied from the installed Android SDK Platform 37.0.0 (API level 37) by the workflow and by `build.sh` when the SDK platform is available. The SDK's original file is left in place.
- `r8.jar` contains Google's R8 shrinker and DEX compiler, pinned to version 9.5.32. It is downloaded from Google's Maven distribution for the R8/D8 toolset; the build invokes only the R8 shrinker and DEX compiler, not the R8 shrinker.
- Both JARs are ignored by Git. The workflow caches them in the project-local directory, but does not commit or upload the raw platform JARs as build artifacts.

Run the build from this directory with:

```bash
bash build.sh
```

A local Android SDK installation is still required for Build Tools 37.0.0 (`aapt2`, `zipalign`, and `apksigner`). Set `ANDROID_SDK_ROOT` or `ANDROID_HOME` if the SDK is not installed in a standard location. JDK 17+, `curl`, `zip`, and `unzip` are also required.

The `R8_JAR` and `ANDROID_JAR` environment variables can override the default JAR paths.
