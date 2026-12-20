package com.aetheros.shell.network.search

import retrofit2.http.GET
import retrofit2.http.Query

interface DuckDuckGoApi {
    @GET("/")
    suspend fun instantAnswer(
        @Query("q") query: String,
        @Query("format") format: String = "json",
        @Query("no_html") noHtml: Int = 1,
        @Query("skip_disambig") skipDisambig: Int = 1
    ): DuckDuckGoResponse
}

data class DuckDuckGoResponse(
    val Abstract: String? = null,
    val AbstractText: String? = null,
    val AbstractURL: String? = null,
    val AbstractSource: String? = null,
    val Heading: String? = null,
    val Answer: String? = null,
    val RelatedTopics: List<RelatedTopic> = emptyList()
)

data class RelatedTopic(
    val FirstURL: String? = null,
    val Text: String? = null
)
