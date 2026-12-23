# AetherOS Architecture

AetherOS is an **AI-first Android shell** that runs *on top of* Android. It does not replace the Linux kernel, HALs, or system services. It becomes the user’s primary interface by acting as:

1. The **default Home launcher** (user must choose it in Android settings).
2. An **optional Accessibility Service** for assisted app orchestration (user must enable it).
3. An **optional Notification Listener** for notification intelligence.
4. A **foreground companion service** so voice wake-up can continue while the screen is off, within Android’s background limits.

## Design goals

| Goal | How it is achieved |
| --- | --- |
| AI is the primary interface | Command Center + on-device planner + tool execution |
| Data stays on the phone | Encrypted Room (SQLCipher) + no AetherOS cloud account |
| Owner-only access | PIN / biometric + speaker verification gate |
| No adult generative media | Central `SafetyPolicy` blocks NSFW prompts and outputs |
| Samsung Knox when present | Runtime Knox adapter; Android Keystore fallback otherwise |

## Module map

```
app                    Application, Hilt graph, HOME activity, service wiring
core:common            Pure Kotlin: Result types, DSP (MFCC), safety lexicon
core:model             Shared domain models
core:security          Keystore, owner auth, Knox gateway, encrypted prefs
core:network           Retrofit/OkHttp: LLM, TTS, image, search (user keys only)
core:data              Room + repositories (all user data on-device)
ai:engine              Conversation, intent, planning, tool registry
service:runtime        Foreground service, wake-word, speaker ID, TTS playback
feature:shell          Launcher, command center, memory UI, privacy dashboard
feature:research       On-device research workflow + local reports
feature:media          Image/video generation via user-configured providers
feature:automation     Routines (battery, time, connectivity) via WorkManager
feature:files          Local file intelligence
feature:notifications  Notification listener + digest
```

## Data flow

```
User (voice or text)
    -> WakeWordController / CommandCenter
    -> SpeakerVerifier (if enrolled)
    -> OwnerAuthManager (session)
    -> SafetyPolicy
    -> AiOrchestrator (plan + tools)
    -> Android Intents / Accessibility / APIs
    -> Encrypted local repositories
```

Cloud providers (OpenAI, ElevenLabs, etc.) are **optional**. When used, the phone talks to *the user’s* endpoint with *the user’s* key. AetherOS does not operate a data center or sync service.

## Layering (Clean Architecture)

- **Presentation**: Jetpack Compose + MVVM (`*ViewModel` in feature modules).
- **Domain**: use cases in `ai:engine` and feature packages; no Android UI types.
- **Data**: Room DAOs, EncryptedSharedPreferences, network DTOs mapped to domain.
- **Device**: Accessibility, SpeechRecognizer, AudioRecord, TTS, Knox reflection.

## Persistence

All of the following live only on the device, encrypted with a SQLCipher key stored in Android Keystore (and Knox wrapping when available):

- Conversations and command logs
- Long-term memory items
- Voiceprints
- Research threads
- Automation rules
- Owner profile and audit log

Export and delete are owner-authenticated operations in the Privacy Dashboard.

## Security boundaries

- API keys never leave EncryptedSharedPreferences except as `Authorization` headers to the configured host.
- Speaker verification runs locally (MFCC embeddings + cosine similarity) with RMS active-speech extraction (`PcmRecorder.hasSpeechEnergy` / `extractActiveSpeech`).
- Command execution is denied when the shell is owner-locked or speaker mismatch is detected.
- Generative image/video paths refuse adult content regardless of provider.
- Release builds enable R8 minification and resource shrinking with explicit keep rules for Hilt, Room entities/DAOs, Retrofit/Moshi models, and SQLCipher.

## What “taking over apps” means on Android

Android does not allow a third-party app to silently control other apps. AetherOS uses **user-granted** mechanisms:

- `ACTION_MAIN` / `CATEGORY_HOME` to become the launcher.
- Explicit `Intent`s (`ACTION_VIEW`, app launch, alarm clock, dialer).
- Accessibility actions only after the user enables `AetherAccessibilityService`.
- Notification access only after the user enables the listener.

There is no system-privileged “replace the OS” mode.
