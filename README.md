# Ada Flow for Android

Offline-first Persian and English voice typing for Android.

## Current MVP

- Kotlin + Jetpack Compose setup screen
- Floating microphone overlay service
- Optional custom Android keyboard (IME)
- Accessibility-assisted insertion when another keyboard is active
- Persian, English, and system language-detection preferences
- GitHub Actions debug APK build

## Speech recognition and privacy

This initial MVP uses Android's on-device SpeechRecognizer API and deliberately does not request the INTERNET permission or fall back to a cloud recognizer. The Android device must provide an on-device recognition service and have offline language data available for the selected language. Availability and recognition quality vary by Android build and installed speech provider.

This is not yet a bundled Whisper/TinyASR model. A self-contained model package is a separate integration step and must be validated on the target device before claiming it works offline for Persian and English.

## Build

GitHub Actions builds `app-debug.apk` on pushes and pull requests. Download the `ada-flow-debug-apk` artifact from the Actions run.
