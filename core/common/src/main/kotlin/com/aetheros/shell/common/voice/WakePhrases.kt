package com.aetheros.shell.common.voice

object WakePhrases {
    val phrases = listOf(
        "hey aether",
        "hi aether",
        "okay aether",
        "ok aether",
        "aether"
    )

    fun containsWakePhrase(transcript: String): Boolean {
        val normalized = transcript.lowercase().trim()
        return phrases.any { normalized.contains(it) }
    }

    fun stripWakePhrase(transcript: String): String {
        var remaining = transcript.lowercase()
        phrases.sortedByDescending { it.length }.forEach { phrase ->
            remaining = remaining.replace(phrase, "")
        }
        return remaining.trim(' ', ',', '.', '!')
    }
}
