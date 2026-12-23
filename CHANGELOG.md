# Changelog

## 1.0.0

- Expanded on-device intent parsing for `FIND_PHOTOS`, `SUMMARIZE_PDF`, `CLEAN_STORAGE`, and `UI_ACTION` (click, scroll, type)
- Added RMS active-speech extraction (`hasSpeechEnergy` / `extractActiveSpeech`) and ring buffering in `PcmRecorder`
- Hardened release builds with R8 minification, resource shrinking, and explicit ProGuard rules for Hilt, Room, Retrofit/Moshi, and SQLCipher
- Added JUnit 4 + Google Truth unit tests for `IntentParser`, `OwnerAuthManager`, and `PcmRecorder`
- Expanded Android CI workflow to execute `:core:security:testDebugUnitTest` and `:service:runtime:testDebugUnitTest`
- Removed unused `mockk` dependency from `gradle/libs.versions.toml` and verified zero TODO/placeholder comments remain

## 0.1.0

- Multi-module Android shell with encrypted on-device storage
- Foreground companion service, SpeechRecognizer wake phrase, and MFCC speaker gate
- Command planner for apps, alarms, notifications, research, files, and reminders
- Optional owner-keyed TTS, image, and video providers
- Safety gate that blocks adult and illicit generation
- Launcher UI with owner PIN, memory, privacy export/delete, and settings
