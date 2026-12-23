# AetherOS

AI-first Android shell. It runs on top of Android as the home screen and an on-device companion. Conversations, memory, command history, and voiceprints stay in an encrypted database on the phone.

## What it does

- Home launcher with app search and a command line
- Persistent foreground service for “Hey Aether” wake listening
- Speaker verification so commands run only for the enrolled owner
- Android TTS, with optional OpenAI or ElevenLabs playback
- On-device planner for apps, alarms, notifications, files, and research
- Optional image and video calls using keys you store locally
- Adult and illicit prompts are refused before any network call

## Requirements

- JDK 17
- Android SDK with platform API 36 and build-tools 36
- A device or emulator, API 26 or newer

## Build

```bat
set JAVA_HOME=C:\Program Files\Microsoft\jdk-17.0.20.101-hotspot
gradlew.bat :core:common:test :core:security:testDebugUnitTest :ai:engine:testDebugUnitTest :service:runtime:testDebugUnitTest assembleDebug
```

`local.properties` points at the SDK and is not committed. Copy `local.properties.example` if you clone onto another machine.

## First run

1. Install the debug APK and choose AetherOS as the Home app.
2. Create an owner name and a 6–12 digit PIN.
3. Grant microphone and notification permission, then enroll a voiceprint in Settings.
4. Say “Hey Aether” followed by a command, or type one in Command Center.

Optional provider keys live in encrypted preferences. Leave them blank to stay fully offline except for research, which calls DuckDuckGo’s public instant-answer API from the phone.

## Modules

See [docs/architecture.md](docs/architecture.md), [docs/developer-guide.md](docs/developer-guide.md), and [docs/limitations.md](docs/limitations.md).
