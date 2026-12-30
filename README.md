# Ada Flow for Android

Offline-first Persian and English voice typing for Android.

## Build

The project is built by GitHub Actions. Open the repository Actions tab and download the `ada-flow-debug-apk` artifact after a successful run.

## Product goals

- System-wide floating voice control
- Optional dedicated keyboard (IME)
- On-device speech recognition for Persian and English
- Live partial transcription and insertion into the active text field
- No audio upload or cloud transcription

## Recognition engine

The app uses Android's on-device SpeechRecognizer provider when available. Recognition is local to the device and requires the corresponding offline language packs/provider to be installed. The app does not silently switch to a network recognizer.

## Status

Initial implementation in progress.
