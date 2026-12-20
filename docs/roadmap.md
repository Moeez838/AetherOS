# Roadmap

| Phase | Status | Notes |
| --- | --- | --- |
| 1 Architecture | Complete | See `docs/architecture.md` |
| 2 Repository | Complete | Gradle multi-module + Git + CI |
| 3 AI Core | Complete (on-device planner + tools) | Optional cloud LLM via owner key |
| 4 Launcher | Complete (HOME + drawer + dock + command) | Widgets expand in a later iteration |
| 5 Command Center | Complete | Text + voice routing |
| 6 Voice Assistant | Complete | FGS + SpeechRecognizer + speaker gate + TTS |
| 7 Memory System | Complete | Encrypted, exportable, deletable |
| 8 Automation Engine | Complete | Time / battery / connectivity rules |
| 9 Research Agent | Complete | DuckDuckGo + local reports |
| 10 Image Generation | Complete | Owner-keyed providers + NSFW block |
| 11 Video Generation | Complete | Owner-keyed providers + NSFW block |
| 12 Module integration | Complete | `:app` wires Hilt graph |
| 13 Performance | Baseline | Coroutines, Flow, no blocking UI |
| 14 Automated tests | Unit tests for safety, DSP, planner | Expand Espresso on a device farm |
| 15 Production release | Signing + Play policy review remaining | Owner must create a release keystore |

## Next increments

- Widget host (`AppWidgetHost`) once launcher usage is validated on target devices.
- Optional local GGUF runtime behind the existing `AiProvider` interface.
- Foldable-specific `WindowSizeClass` refinements after device testing.
