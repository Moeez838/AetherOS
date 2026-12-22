package com.aetheros.shell.feature.media

import android.content.Context
import android.util.Base64
import com.aetheros.shell.ai.ports.MediaPort
import com.aetheros.shell.common.Outcome
import com.aetheros.shell.common.runOutcome
import com.aetheros.shell.common.safety.SafetyPolicy
import com.aetheros.shell.common.safety.SafetyVerdict
import com.aetheros.shell.data.db.AssetEntity
import com.aetheros.shell.data.repo.AssetRepository
import com.aetheros.shell.network.llm.ImageRequest
import com.aetheros.shell.network.llm.OpenAiCompatibleApi
import com.aetheros.shell.network.media.CloudVideoClient
import com.aetheros.shell.security.prefs.SecurePreferences
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class MediaGenerationController @Inject constructor(
    @ApplicationContext private val context: Context,
    private val api: OpenAiCompatibleApi,
    private val cloudVideoClient: CloudVideoClient,
    private val securePreferences: SecurePreferences,
    private val assetRepository: AssetRepository
) : MediaPort {
    override suspend fun generateImage(prompt: String): Outcome<String> {
        val safety = SafetyPolicy.inspect(prompt)
        if (safety is SafetyVerdict.Blocked) return Outcome.Err(safety.reason)
        val key = securePreferences.getString(SecurePreferences.KEY_IMAGE_API)
            ?: securePreferences.getString(SecurePreferences.KEY_LLM_API)
            ?: return Outcome.Err("Add an image/LLM API key in Settings to generate images on-device storage.")
        return runOutcome {
            val result = api.images("Bearer $key", ImageRequest(prompt = prompt))
            val b64 = result.data.firstOrNull()?.b64_json
                ?: throw IllegalStateException("Provider returned no image payload.")
            val bytes = Base64.decode(b64, Base64.DEFAULT)
            val dir = File(context.filesDir, "generated").apply { mkdirs() }
            val file = File(dir, "${UUID.randomUUID()}.png")
            file.writeBytes(bytes)
            assetRepository.save(
                AssetEntity(UUID.randomUUID().toString(), "IMAGE", prompt, file.absolutePath, System.currentTimeMillis())
            )
            "Saved wallpaper-quality image to ${file.absolutePath}"
        }
    }

    override suspend fun generateVideo(prompt: String): Outcome<String> {
        val safety = SafetyPolicy.inspect(prompt)
        if (safety is SafetyVerdict.Blocked) return Outcome.Err(safety.reason)
        val endpoint = securePreferences.getString(SecurePreferences.KEY_VIDEO_URL)
            ?: return Outcome.Err("Set a video provider URL in Settings. No request was sent.")
        val key = securePreferences.getString(SecurePreferences.KEY_IMAGE_API)
            ?: securePreferences.getString(SecurePreferences.KEY_LLM_API)
            ?: return Outcome.Err("Add an API key before requesting video.")
        return try {
            val payload = withContext(Dispatchers.IO) {
                cloudVideoClient.submit(endpoint, key, prompt)
            }
            val dir = File(context.filesDir, "generated").apply { mkdirs() }
            val videoBytes = payload.contentType.contains("video") ||
                payload.contentType.contains("octet-stream")
            if (!videoBytes) {
                return Outcome.Err("Cloud video provider returned unrecognized content type '${payload.contentType}' instead of a video stream.")
            }
            val file = File(dir, "${UUID.randomUUID()}.mp4").also { it.writeBytes(payload.bytes) }
            assetRepository.save(
                AssetEntity(UUID.randomUUID().toString(), "VIDEO", prompt, file.absolutePath, System.currentTimeMillis())
            )
            Outcome.Ok("Video file saved to ${file.absolutePath}")
        } catch (t: Throwable) {
            Outcome.Err(t.message ?: "Video request failed")
        }
    }
}
