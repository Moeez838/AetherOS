# Known limitations

These are Android platform, OEM, or licensing limits. AetherOS implements the closest *supported* alternative.

## Always-on companion

- Android may still kill background work on aggressive OEMs (memory, battery savers).
- Mitigation: microphone-typed **foreground service**, persistent notification, optional battery-optimization exemption *requested* from the user (never silently granted).
- True DSP-level “Hey Google” wake-up requires vendor-signed hotword models. AetherOS uses `SpeechRecognizer` plus a local phrase matcher, which is less reliable and uses more battery.

## SpeechRecognizer wake word

- Requires a recognition service on the device (often Google app / OEM speech pack).
- Does not expose raw PCM; speaker verification therefore uses a short `AudioRecord` capture after a wake candidate.
- Continuous listening is interruptible by the OS; the service restarts listening.

## Speaker verification

- This is a **local classical voiceprint** (MFCC + cosine similarity), not a cloud biometric vendor.
- It reduces casual impersonation; it is not a cryptographic identity guarantee.
- Enroll in a quiet room; threshold is configurable by the owner.

## Samsung Knox

- Full Knox MDM / Defense APIs require a Samsung license and Knox SDK.
- AetherOS detects Knox at runtime and uses it when classes exist.
- On non-Samsung devices, Android Keystore + SQLCipher + biometric prompt are the security stack.

## No AetherOS backend

- There is **no** AetherOS account server, remote wipe fleet, or multi-device ban list.
- “Ban / lock” is **on this device**, by the enrolled owner (PIN/biometric).
- App updates are standard APK / Play distribution, not a remote admin console.
- If a hosted admin plane is required later, it must be a separate, explicit product decision.

## Accessibility “takeover”

- Accessibility can click, scroll, and read on-screen text only while enabled.
- Google Play policies restrict accessibility use; AetherOS uses it for *assistive orchestration the user asked for*, not silent surveillance.

## Research, image, and video

- Research uses DuckDuckGo’s public JSON API from the device (informational, not medical/financial advice).
- Image/video generation requires the owner to supply a provider API key.
- Adult/NSFW generation is blocked in `SafetyPolicy` before any network call.

## Medicine and finance

- Output is informational only. The planner prepends a disclaimer and never claims to diagnose, prescribe, or execute trades.
