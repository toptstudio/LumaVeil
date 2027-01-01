# Copyright and third-party notices

Copyright (c) 2027 Topt Studio. All rights reserved.

Unless a separate notice says otherwise, the original LumaVeil source code, application-specific resources, build scripts, and project documentation in this repository are copyright Topt Studio. No license to reuse, redistribute, or create derivative works from those original materials is granted by this notice. Any additional permission must be obtained from the copyright holder.

## Third-party build components

The build may use the following third-party components. They are not owned by Topt Studio, and this notice does not replace or modify their own licenses or terms:

- **Android SDK Platform 36 (\`android.jar\`)** — supplied by the Android SDK and remains subject to the Android SDK license and the rights of Google and other applicable rights holders. The build workflow copies it into the temporary project workspace for compilation; it is excluded from Git and is not published as a separate workflow artifact.
- **R8 8.1.56 (\`r8.jar\`)** — the Android code shrinker from the R8 project, fetched from Google's Maven repository. It remains subject to its applicable upstream license and notices.

Google, Android, and R8 are third-party names and projects. LumaVeil is not affiliated with or endorsed by Google. Keep applicable third-party license and attribution information with any permitted redistribution of third-party components.

Official references:
- [Android SDK license terms](https://developer.android.com/studio/terms)
- [Official R8 project and prebuilt downloads](https://r8.googlesource.com/r8/)
