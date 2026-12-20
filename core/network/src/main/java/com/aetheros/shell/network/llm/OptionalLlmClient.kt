package com.aetheros.shell.network.llm

import com.aetheros.shell.common.Outcome
import com.aetheros.shell.common.runOutcome
import com.aetheros.shell.security.prefs.SecurePreferences
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class OptionalLlmClient @Inject constructor(
    private val api: OpenAiCompatibleApi,
    private val securePreferences: SecurePreferences
) {
    fun isConfigured(): Boolean = !securePreferences.getString(SecurePreferences.KEY_LLM_API).isNullOrBlank()

    suspend fun complete(system: String, user: String): Outcome<String> = runOutcome {
        val key = securePreferences.getString(SecurePreferences.KEY_LLM_API)
            ?: throw IllegalStateException("No LLM API key. On-device planner will be used instead.")
        val model = securePreferences.getString(SecurePreferences.KEY_LLM_MODEL) ?: "gpt-4o-mini"
        val response = api.chat(
            authorization = "Bearer $key",
            body = ChatRequest(
                model = model,
                messages = listOf(
                    ChatTurn("system", system),
                    ChatTurn("user", user)
                )
            )
        )
        response.choices.firstOrNull()?.message?.content
            ?: throw IllegalStateException("Empty model response")
    }
}
