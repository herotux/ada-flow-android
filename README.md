# Ada Flow for Android

Offline-first Persian and English voice typing for Android.

## Current implementation

- Kotlin + Jetpack Compose setup screen
- Floating microphone overlay service
- Optional custom Android keyboard (IME)
- Accessibility-assisted insertion when another keyboard is active
- TinyASR native Rust/C API compiled for Android ARM64
- Bilingual en-fa model, Silero VAD and TinyLID downloaded once during setup
- GitHub Actions builds an ARM64 debug APK

## Offline speech engine

Ada Flow uses the same TinyASR engine and bilingual en-fa model used by the Ada assistant project. TinyLID selects Persian or English for each recognition turn. TinyASR runs locally on the phone; after the initial model download, speech recognition does not need internet access and audio is not uploaded.

The model pack is downloaded from the upstream TinyASR project and installed into app-private storage. It is not bundled into the APK, keeping the APK small.

## Build

GitHub Actions cross-compiles TinyASR for aarch64-linux-android, links it through JNI, builds app-debug.apk, and uploads the artifact named ada-flow-debug-apk-arm64.

## Permissions

- Microphone: audio capture
- Display over other apps: floating control
- Accessibility: paste into a focused field when another keyboard is active
- Internet: initial model-pack download only
