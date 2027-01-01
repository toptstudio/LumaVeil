# Readable source backups

These files are exact copies of the Java and Android XML source files before source-level minification on the Android branch. They are kept for review and recovery only; the build reads `app/src`, `app/res`, and `app/AndroidManifest.xml`, not this directory.

To restore a file, copy its matching path from this directory back to the corresponding path under `app/`. The normal R8 and Android resource optimization steps remain enabled for APK builds.
