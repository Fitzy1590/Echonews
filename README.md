# EchoNews

News reader with 1-tap text-to-speech and a background audio playlist (Android). See `SPEC.md`, `ARCHITECTURE.md`, `FEATURE_PROGRESS.md`.

## Release build and in-app updates
The app's **Updates** button checks this repo's GitHub Releases, downloads the newest `.apk` asset and opens the Android installer.
Android only installs an update signed with the **same key** as the installed app, so keep one keystore and never lose it.

Shortcut: `scripts/release.sh` does steps 1 and 3 (creates the key if missing, then builds).

1. Create a keystore once, on your own machine, and keep it OUT of the repo:
   `keytool -genkeypair -keystore echonews-release.jks -storetype PKCS12 -alias echonews -keyalg RSA -keysize 2048 -validity 36500`
2. Bump `versionCode` (+1) and `versionName` in `app/build.gradle.kts`; the release tag must be `v<versionName>`.
3. Build: `ECHONEWS_KEYSTORE=/path/echonews-release.jks ECHONEWS_KEYSTORE_PASSWORD=... ./gradlew :app:exportApk` -> `dist/EchoNews-<versionName>.apk`
4. On GitHub: create release `v<versionName>` and attach that APK. Installed apps will offer it under **Updates**.
5. First install: on the phone allow "install unknown apps" for your browser/file manager, then open the APK.
