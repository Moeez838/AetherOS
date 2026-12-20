package com.aetheros.shell.network.llm

import retrofit2.http.Body
import retrofit2.http.Header
import retrofit2.http.POST

interface OpenAiCompatibleApi {
    @POST("v1/chat/completions")
    suspend fun chat(
        @Header("Authorization") authorization: String,
        @Body body: ChatRequest
    ): ChatResponse

    @POST("v1/images/generations")
    suspend fun images(
        @Header("Authorization") authorization: String,
        @Body body: ImageRequest
    ): ImageResponse
}

data class ChatRequest(
    val model: String,
    val messages: List<ChatTurn>,
    val temperature: Double = 0.3
)

data class ChatTurn(val role: String, val content: String)

data class ChatResponse(val choices: List<Choice> = emptyList()) {
    data class Choice(val message: ChatTurn?)
}

data class ImageRequest(
    val model: String = "dall-e-3",
    val prompt: String,
    val size: String = "1024x1024",
    val response_format: String = "b64_json"
)

data class ImageResponse(val data: List<ImageData> = emptyList()) {
    data class ImageData(val b64_json: String? = null, val url: String? = null)
}
