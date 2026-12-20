# Contributing

1. Fork the repository and create a branch from `main`.
2. Keep changes inside the module that owns the behavior.
3. Do not add a cloud account, sync service, or remote ban list. User data stays on device.
4. Run `gradlew.bat :core:common:test :ai:engine:testDebugUnitTest assembleDebug` before opening a pull request.
5. Describe platform limits in `docs/limitations.md` when Android blocks a capability.

Safety policy changes belong in `core/common` and need a unit test.
