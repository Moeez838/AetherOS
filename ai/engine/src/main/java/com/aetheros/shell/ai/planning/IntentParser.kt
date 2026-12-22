package com.aetheros.shell.ai.planning

import com.aetheros.shell.common.safety.SafetyPolicy
import com.aetheros.shell.common.safety.SafetyVerdict
import com.aetheros.shell.model.IntentKind
import com.aetheros.shell.model.PlannedTask
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class IntentParser @Inject constructor() {
    fun parse(raw: String): PlannedTask {
        val safety = SafetyPolicy.inspect(raw)
        if (safety is SafetyVerdict.Blocked) {
            return PlannedTask(IntentKind.BLOCKED, raw, mapOf("reason" to safety.reason))
        }
        val text = raw.trim()
        val lower = text.lowercase()
        return when {
            lower.startsWith("open ") || lower.startsWith("launch ") ->
                PlannedTask(IntentKind.OPEN_APP, text, mapOf("app" to text.substringAfter(" ").trim()))
            lower.startsWith("call ") ->
                PlannedTask(IntentKind.CALL_CONTACT, text, mapOf("name" to text.substringAfter(" ").trim()))
            lower.contains("alarm") -> {
                val time = Regex("""(\d{1,2}(:\d{2})?\s*(am|pm)?)""", RegexOption.IGNORE_CASE)
                    .find(lower)?.value ?: "6:00 am"
                PlannedTask(IntentKind.SET_ALARM, text, mapOf("time" to time))
            }
            lower.contains("notification") && (lower.contains("summar") || lower.contains("digest")) ->
                PlannedTask(IntentKind.SUMMARIZE_NOTIFICATIONS, text, emptyMap())
            lower.contains("clipboard") ->
                PlannedTask(IntentKind.SUMMARIZE_CLIPBOARD, text, emptyMap())
            lower.contains("research") || lower.contains("best laptops") || lower.startsWith("search the web") ->
                PlannedTask(IntentKind.RESEARCH, text, mapOf("query" to text))
            lower.contains("wallpaper") || lower.contains("generate an image") || lower.contains("generate a picture") ->
                PlannedTask(IntentKind.GENERATE_IMAGE, text, mapOf("prompt" to text))
            lower.contains("generate a video") || lower.contains("text to video") ->
                PlannedTask(IntentKind.GENERATE_VIDEO, text, mapOf("prompt" to text))
            lower.contains("reminder") || lower.contains("study plan") || lower.contains("grocery") ->
                PlannedTask(IntentKind.CREATE_REMINDER, text, mapOf("text" to text))
            lower.contains("find photo") || lower.contains("search photo") || lower.contains("pictures of") || lower.contains("photos of") || lower.startsWith("show photos") ->
                PlannedTask(IntentKind.FIND_PHOTOS, text, mapOf("query" to text))
            lower.contains("summarize pdf") || lower.contains("read pdf") || (lower.contains("pdf") && lower.contains("summary")) ->
                PlannedTask(IntentKind.SUMMARIZE_PDF, text, mapOf("query" to text))
            lower.contains("clean storage") || lower.contains("storage clean") || lower.contains("free up space") || lower.contains("storage cleanup") ->
                PlannedTask(IntentKind.CLEAN_STORAGE, text, emptyMap())
            lower.contains("download") && (lower.contains("organize") || lower.contains("clean")) ->
                PlannedTask(IntentKind.ORGANIZE_DOWNLOADS, text, emptyMap())
            lower.startsWith("click ") || lower.startsWith("tap ") || lower.contains("press button") ->
                PlannedTask(IntentKind.UI_ACTION, text, mapOf("action" to "click", "target" to text.substringAfter(" ").trim()))
            lower.startsWith("scroll ") || lower.contains("scroll down") || lower.contains("scroll up") ->
                PlannedTask(IntentKind.UI_ACTION, text, mapOf("action" to "scroll", "target" to text))
            lower.startsWith("type ") || lower.startsWith("input ") ->
                PlannedTask(IntentKind.UI_ACTION, text, mapOf("action" to "type", "text" to text.substringAfter(" ").trim()))
            lower.startsWith("search ") ->
                PlannedTask(IntentKind.WEB_SEARCH, text, mapOf("query" to text.removePrefix("search ").trim()))
            else -> PlannedTask(IntentKind.UNKNOWN, text, emptyMap())
        }
    }
}
