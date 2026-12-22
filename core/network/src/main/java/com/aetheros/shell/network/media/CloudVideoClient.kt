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
            .header("Accept", "application/json, video/mp4, video/*")
            .post(json.toRequestBody("application/json".toMediaType()))
            .build()
        client.newCall(request).execute().use { response ->
            val code = response.code
            val body = response.body ?: error("Video provider returned an empty response body (HTTP $code)")
            val contentType = body.contentType()?.toString()?.lowercase().orEmpty()
            val rawBytes = body.bytes()

            if (!response.isSuccessful) {
                val errorMsg = extractErrorMessage(rawBytes, contentType, code)
                error("Video provider error (HTTP $code): $errorMsg")
            }

            if (contentType.contains("json") || contentType.contains("html") || contentType.contains("text")) {
                val errorMsg = extractErrorMessage(rawBytes, contentType, code)
                error("Video provider returned non-video content ($contentType): $errorMsg")
            }

            return VideoPayload(
                contentType = contentType,
                bytes = rawBytes
            )
        }
    }

    private fun extractErrorMessage(bytes: ByteArray, contentType: String, statusCode: Int): String {
        val text = bytes.toString(Charsets.UTF_8).trim()
        if (text.isEmpty()) return "Empty payload returned with HTTP status $statusCode"

        if (contentType.contains("json") || text.startsWith("{") || text.startsWith("[")) {
            runCatching {
                val jsonObj = JSONObject(text)
                if (jsonObj.has("error")) {
                    val errObj = jsonObj.optJSONObject("error")
                    if (errObj != null && errObj.has("message")) {
                        return errObj.getString("message")
                    }
                    return jsonObj.getString("error")
                }
                if (jsonObj.has("message")) {
                    return jsonObj.getString("message")
                }
                if (jsonObj.has("detail")) {
                    return jsonObj.getString("detail")
                }
            }
        }

        if (contentType.contains("html") || text.startsWith("<")) {
            val titleMatch = Regex("""<title>(.*?)</title>""", RegexOption.IGNORE_CASE).find(text)
            if (titleMatch != null) {
                return titleMatch.groupValues[1].trim()
            }
            val bodyText = text.replace(Regex("""<[^>]*>"""), " ").replace(Regex("""\s+"""), " ").trim()
            if (bodyText.isNotEmpty()) {
                return bodyText.take(200)
            }
        }

        return if (text.length > 200) text.take(200) + "…" else text
    }
}

