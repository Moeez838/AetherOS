package com.aetheros.shell.network.tts

import okhttp3.RequestBody
import okhttp3.ResponseBody
import retrofit2.http.Body
import retrofit2.http.Header
import retrofit2.http.POST
import retrofit2.http.Path
import retrofit2.http.Streaming

interface OpenAiTtsApi {
    @Streaming
    @POST("v1/audio/speech")
    suspend fun speech(
        @Header("Authorization") authorization: String,
        @Body body: OpenAiSpeechRequest
    ): ResponseBody
}

data class OpenAiSpeechRequest(
    val model: String = "gpt-4o-mini-tts",
    val voice: String,
    val input: String,
    val format: String = "mp3"
)

interface ElevenLabsApi {
    @Streaming
    @POST("v1/text-to-speech/{voiceId}")
    suspend fun speech(
        @Path("voiceId") voiceId: String,
        @Header("xi-api-key") apiKey: String,
        @Body body: RequestBody
    ): ResponseBody
}
