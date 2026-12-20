package com.aetheros.shell.network.tts

import com.aetheros.shell.common.Outcome
import com.aetheros.shell.common.runOutcome
import com.aetheros.shell.model.AiProviderConfig
import com.aetheros.shell.security.prefs.SecurePreferences
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class CloudTtsClient @Inject constructor(
    private val openAiTtsApi: OpenAiTtsApi,
    private val elevenLabsApi: ElevenLabsApi,
    private val securePreferences: SecurePreferences
) {
    suspend fun synthesize(text: String): Outcome<ByteArray> = runOutcome {
        val provider = securePreferences.getString(SecurePreferences.KEY_TTS_PROVIDER)
            ?: AiProviderConfig.TtsProvider.ANDROID.name
        val voice = securePreferences.getString(SecurePreferences.KEY_TTS_VOICE) ?: "alloy"
        val key = securePreferences.getString(SecurePreferences.KEY_TTS_API)
            ?: throw IllegalStateException("No TTS API key stored. Add one in Settings or use Android TTS.")
        when (provider) {
            AiProviderConfig.TtsProvider.ELEVENLABS.name -> {
                val json = JSONObject()
                    .put("text", text)
                    .put("model_id", "eleven_multilingual_v2")
                    .toString()
                val body = json.toRequestBody("application/json".toMediaType())
                elevenLabsApi.speech(voice, key, body).bytes()
            }
            else -> {
                openAiTtsApi.speech(
                    authorization = "Bearer $key",
                    body = OpenAiSpeechRequest(voice = voice, input = text)
                ).bytes()
            }
        }
    }
}
