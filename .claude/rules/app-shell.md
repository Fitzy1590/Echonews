---
paths:
  - "app/src/main/java/com/fitzy/echonews/*.kt"
  - "app/src/main/AndroidManifest.xml"
---
# App Shell Rules

- `Http` is the only page and feed downloader: https only, 5 MiB cap, disk cache, saved copy when offline.
- The root Gradle project compiles the Android-free files for JVM tests. Add a new one to `build.gradle.kts` so it gets tested.
- Media3 `PlaybackService` is exported for system media controls. Add no other exported component.
