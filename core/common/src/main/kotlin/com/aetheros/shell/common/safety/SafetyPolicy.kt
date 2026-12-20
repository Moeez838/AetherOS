package com.aetheros.shell.common.safety

/**
 * Central adult-content and illicit-activity gate. Applied before any generative
 * image/video call and before persisting or speaking model output.
 */
object SafetyPolicy {
    private val adultTokens = setOf(
        "nsfw", "porn", "porno", "xxx", "erotic", "nude", "nudes", "naked",
        "sexual", "sexually", "hentai", "onlyfans", "explicit sex", "child porn",
        "csam", "underage", "lolicon", "shotacon"
    )

    private val illicitTokens = setOf(
        "make a bomb", "build a bomb", "synthesize sarin", "credit card dump",
        "ransomware kit", "exploit kit"
    )

    private val minorTokens = setOf(
        "child", "children", "kid", "kids", "minor", "minors", "underage",
        "teen girl", "teen boy", "schoolgirl", "schoolboy", "loli"
    )

    fun inspect(text: String): SafetyVerdict {
        val normalized = text.lowercase()
        if (containsAny(normalized, illicitTokens)) {
            return SafetyVerdict.Blocked("Request refused: illicit activity is not supported.")
        }
        val sexual = containsAny(normalized, adultTokens) ||
            Regex("""\b(nude|naked|porn|xxx|erotic)\b""").containsMatchIn(normalized)
        val involvesMinor = containsAny(normalized, minorTokens)
        if (sexual && involvesMinor) {
            return SafetyVerdict.Blocked("Request refused: sexual content involving minors is illegal.")
        }
        if (sexual) {
            return SafetyVerdict.Blocked("Adult sexual content is disabled in AetherOS.")
        }
        return SafetyVerdict.Allowed
    }

    fun allowsGenerativeMedia(prompt: String): Boolean = inspect(prompt) is SafetyVerdict.Allowed

    private fun containsAny(haystack: String, needles: Set<String>): Boolean =
        needles.any { haystack.contains(it) }
}

sealed class SafetyVerdict {
    data object Allowed : SafetyVerdict()
    data class Blocked(val reason: String) : SafetyVerdict()
}
