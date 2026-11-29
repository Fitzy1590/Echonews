#!/usr/bin/env bash
# Run on YOUR machine (needs JDK 17+ and the Android SDK: ANDROID_HOME or local.properties sdk.dir).
# Creates a signing key once (outside the repo), then builds dist/EchoNews-<versionName>.apk.
set -euo pipefail
KS="${ECHONEWS_KEYSTORE:-$HOME/.echonews/echonews-release.jks}"
mkdir -p "$(dirname "$KS")"
if [ ! -f "$KS" ]; then
  read -rsp "Choose a keystore password (store it in a password manager): " PW; echo
  keytool -genkeypair -keystore "$KS" -storetype PKCS12 -alias echonews -keyalg RSA -keysize 2048 \
    -validity 36500 -storepass "$PW" -keypass "$PW" -dname "CN=EchoNews, O=EchoNews"
  echo ">>> BACK UP $KS NOW. If it is lost, installed apps can never be updated."
else
  read -rsp "Keystore password: " PW; echo
fi
export ECHONEWS_KEYSTORE="$KS" ECHONEWS_KEYSTORE_PASSWORD="$PW"
./gradlew :app:exportApk
echo ">>> Attach dist/EchoNews-<versionName>.apk to GitHub release v<versionName> (bump versionCode first)."
