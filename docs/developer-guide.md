# Developer guide

## Layout

| Path | Role |
| --- | --- |
| `core/common` | Safety policy, MFCC, wake phrases. Pure JVM, unit-tested. |
| `core/model` | Shared data classes |
| `core/security` | Keystore sealing, encrypted preferences, owner PIN, Knox detection |
| `core/network` | Retrofit clients for chat, TTS, search, and video |
| `core/data` | SQLCipher Room database and repositories |
| `ai/engine` | Intent parser, Android tools, orchestrator |
| `service/runtime` | Foreground service, wake word, speaker check, playback |
| `feature/shell` | Compose launcher |
| `app` | Manifest, Hilt application, HOME activity |

## Owner session

`OwnerAuthManager.enroll` stores a salted SHA-256 of the PIN in encrypted preferences and marks the process session unlocked. A process restart requires the PIN again because the unlock flag is memory-only. `shellLocked` survives restarts and blocks commands until `unlockWithPin`.

## Voice path

`AetherPersistentService` starts a microphone foreground service. `WakeWordController` restarts `SpeechRecognizer` until it hears a phrase from `WakePhrases`. `SpeakerVerifier` records a short PCM clip, compares an MFCC embedding with the enrolled print, and only then calls `AiOrchestrator`.

## Adding a command

1. Add an `IntentKind` and a pattern in `IntentParser`.
2. Implement a tool or port.
3. Dispatch it from `AiOrchestrator`.
4. Cover the phrase in `IntentParserTest`.
