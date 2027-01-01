# R8 toolchain

Optional local/repository path for the pinned R8 build tool:

```text
app/toolchain/r8.jar
```

Use R8 8.1.56 to match the build script. If this file is absent, `app/build.sh` downloads the official artifact from Google's Maven repository. The build can also use a different explicit path through the `R8_JAR` environment variable.

Do not put Android SDK platform files such as `android.jar` in this directory. The Android SDK is installed separately by Android Studio or the GitHub Actions workflow.
