# Echonews

## Release build
Set `ECHONEWS_KEYSTORE` (path to the release keystore, kept outside this repository) and `ECHONEWS_KEYSTORE_PASSWORD`, then run `./gradlew assembleRelease`. Raise `versionCode` and `versionName` first, and tag the GitHub release `v<versionName>` with the APK attached. The app's updater reads the latest release.

## Third-party components
- [Sherpa-ONNX](https://github.com/k2-fsa/sherpa-onnx) (Apache-2.0), with ONNX Runtime (MIT) and espeak-ng (GPL-3.0) linked into its native library.
- Offline voice: [Piper en_US amy](https://huggingface.co/csukuangfj/vits-piper-en_US-amy-low), downloaded by the user; see its MODEL_CARD for the dataset licence.

