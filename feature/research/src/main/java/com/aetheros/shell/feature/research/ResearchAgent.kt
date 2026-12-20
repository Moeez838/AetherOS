package com.aetheros.shell.feature.research

import com.aetheros.shell.ai.ports.ResearchPort
import com.aetheros.shell.common.Outcome
import com.aetheros.shell.common.runOutcome
import com.aetheros.shell.common.safety.SafetyPolicy
import com.aetheros.shell.common.safety.SafetyVerdict
import com.aetheros.shell.data.repo.ResearchRepository
import com.aetheros.shell.network.search.DuckDuckGoApi
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ResearchAgent @Inject constructor(
    private val api: DuckDuckGoApi,
    private val repository: ResearchRepository
) : ResearchPort {
    override suspend fun run(query: String): Outcome<String> {
        val blocked = SafetyPolicy.inspect(query)
        if (blocked is SafetyVerdict.Blocked) return Outcome.Err(blocked.reason)
        return runOutcome {
            val response = api.instantAnswer(query)
            val findings = mutableListOf<String>()
            response.AbstractText?.takeIf { it.isNotBlank() }?.let { findings += it }
            response.Answer?.takeIf { it.isNotBlank() }?.let { findings += it }
            response.RelatedTopics.take(6).mapNotNull { it.Text }.forEach { findings += it }
            if (findings.isEmpty()) {
                findings += "No instant-answer card was returned. Open a web search from Command Center for a broader crawl."
            }
            val sources = buildList {
                if (!response.AbstractURL.isNullOrBlank()) {
                    add(response.AbstractSource.orEmpty() to response.AbstractURL.orEmpty())
                }
                response.RelatedTopics.take(5).forEach { topic ->
                    if (!topic.FirstURL.isNullOrBlank()) add((topic.Text ?: "Related") to topic.FirstURL.orEmpty())
                }
            }
            val summary = findings.first()
            val followUps = listOf(
                "What are the main trade-offs?",
                "Which sources disagree?",
                "Summarize this for a beginner."
            )
            val json = JSONObject()
                .put("query", query)
                .put("summary", summary)
                .put("findings", JSONArray(findings))
                .put("sources", JSONArray(sources.map { JSONObject().put("title", it.first).put("url", it.second) }))
                .put("followUps", JSONArray(followUps))
            val id = UUID.randomUUID().toString()
            repository.save(id, query, json.toString())
            buildString {
                appendLine("Executive summary")
                appendLine(summary)
                appendLine()
                appendLine("Key findings")
                findings.forEachIndexed { i, f -> appendLine("${i + 1}. $f") }
                appendLine()
                appendLine("Sources")
                sources.forEach { appendLine("- ${it.first}: ${it.second}") }
                appendLine()
                appendLine("Suggested follow-ups")
                followUps.forEach { appendLine("- $it") }
                appendLine()
                appendLine("Informational only. Not medical, legal, or financial advice.")
            }
        }
    }
}
