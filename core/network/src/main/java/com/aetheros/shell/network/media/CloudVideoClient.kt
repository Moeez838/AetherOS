package com.aetheros.shell.network.media

import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import javax.inject.Inject
import javax.inject.Singleton

data class VideoPayload(
    val contentType: String,
    val bytes: ByteArray
)

@Singleton
class CloudVideoClient @Inject constructor(
    private val client: OkHttpClient
) {
    fun submit(endpoint: String, apiKey: String, prompt: String): VideoPayload {
        val json = JSONObject().put("prompt", prompt).toString()
        val request = Request.Builder()
            .url(endpoint)
            .header("Authorization", "Bearer $apiKey")
            .header("Accept", "application/json, video/mp4")
            .post(json.toRequestBody("application/json".toMediaType()))
            .build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                error("Video provider returned HTTP ${response.code}")
            }
            val body = response.body ?: error("Video provider returned an empty body")
            return VideoPayload(
                contentType = body.contentType()?.toString().orEmpty(),
                bytes = body.bytes()
            )
        }
    }
}
