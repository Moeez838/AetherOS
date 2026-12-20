# On-device interfaces

AetherOS does not ship a hosted HTTP API. These are the extension points inside the app.

## AiOrchestrator

`suspend fun handle(threadId: String, utterance: String): String`

Refuses work when the owner session is locked or `SafetyPolicy` blocks the text. Persists the user turn and the reply in the encrypted database.

## IntentKind

`OPEN_APP`, `SET_ALARM`, `CALL_CONTACT`, `SUMMARIZE_NOTIFICATIONS`, `SUMMARIZE_CLIPBOARD`, `WEB_SEARCH`, `CREATE_REMINDER`, `RESEARCH`, `GENERATE_IMAGE`, `GENERATE_VIDEO`, `ORGANIZE_DOWNLOADS`, `UNKNOWN`, `BLOCKED`.

## Ports

- `ResearchPort.run(query)`
- `MediaPort.generateImage(prompt)` / `generateVideo(prompt)`
- `FilePort.organizeDownloads()`

## Optional provider settings

Stored only in encrypted preferences:

| Key | Use |
| --- | --- |
| `llm_api_key` | OpenAI-compatible chat and image bearer token |
| `tts_api_key` | OpenAI or ElevenLabs speech |
| `tts_provider` | `ANDROID`, `OPENAI`, or `ELEVENLABS` |
| `tts_voice` | Voice name or ElevenLabs voice id |
| `video_provider_url` | HTTPS endpoint that accepts `{ "prompt": "..." }` |

Image calls use `POST https://api.openai.com/v1/images/generations` with `response_format=b64_json`. Video calls `POST` the owner-supplied URL and store the response body under the app’s private files directory.
