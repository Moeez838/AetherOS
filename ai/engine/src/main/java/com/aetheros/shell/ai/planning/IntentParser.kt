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
            lower.contains("volume") || lower.contains("turn up") || lower.contains("turn down") || lower.contains("mute audio") || lower.contains("unmute audio") -> {
                val action = when {
                    lower.contains("mute") && !lower.contains("unmute") -> "mute"
                    lower.contains("unmute") -> "unmute"
                    lower.contains("up") || lower.contains("increase") || lower.contains("raise") -> "up"
                    lower.contains("down") || lower.contains("decrease") || lower.contains("lower") -> "down"
                    else -> "set"
                }
                val stream = if (lower.contains("ring") || lower.contains("call")) "ring" else "media"
                PlannedTask(IntentKind.SET_VOLUME, text, mapOf("action" to action, "stream" to stream))
            }
            lower.contains("ringer") || lower.contains("silent mode") || lower.contains("vibrate mode") || lower.contains("normal mode") || lower.contains("sound mode") -> {
                val mode = when {
                    lower.contains("silent") || lower.contains("mute ringer") -> "silent"
                    lower.contains("vibrate") -> "vibrate"
                    else -> "normal"
                }
                PlannedTask(IntentKind.SET_RINGER_MODE, text, mapOf("mode" to mode))
            }
            lower.contains("skip ad") || lower.contains("skip ads") ->
                PlannedTask(IntentKind.SKIP_AD, text, emptyMap())
            (lower.contains("youtube") || lower.contains("play ")) && (lower.contains("video") || lower.contains("youtube") || lower.contains("song") || lower.contains("music")) -> {
                val query = text.removePrefix("play").removePrefix("on youtube").removePrefix("youtube").trim()
                PlannedTask(IntentKind.PLAY_YOUTUBE, text, mapOf("query" to query.ifBlank { text }))
            }
            lower.startsWith("send message") || lower.startsWith("send msg") || lower.startsWith("message ") || lower.startsWith("whatsapp ") || lower.contains("send whatsapp") || lower.contains("send sms") || lower.contains("text to ") -> {
                val recipient = when {
                    lower.contains(" to ") -> text.substringAfter(" to ").substringBefore(" saying").substringBefore(" text").trim()
                    else -> "contact"
                }
                val messageText = when {
                    lower.contains(" saying ") -> text.substringAfter(" saying ").trim()
                    lower.contains(" message ") -> text.substringAfter(" message ").trim()
                    else -> text
                }
                val targetApp = if (lower.contains("whatsapp")) "whatsapp" else "sms"
                PlannedTask(IntentKind.SEND_MESSAGE, text, mapOf("recipient" to recipient, "text" to messageText, "app" to targetApp))
            }
            lower.startsWith("save this as my home") || lower.contains("save home location") || lower.contains("set home") || lower.contains("save home") -> {
                val address = when {
                    lower.contains(" to ") -> text.substringAfter(" to ").trim()
                    else -> ""
                }
                PlannedTask(IntentKind.SAVE_HOME_LOCATION, text, mapOf("address" to address))
            }
            lower.contains("when i reach home") || lower.contains("when i get home") || lower.contains("reach home") || lower.contains("get home") -> {
                val task = text
                    .replace(Regex("""(?i)(remind me to|remind me|when i reach home|when i get home)\s*"""), "")
                    .trim()
                PlannedTask(IntentKind.SET_LOCATION_REMINDER, text, mapOf("task" to task.ifBlank { text }))
            }
            lower.contains("edit photo") || lower.contains("edit the latest photo") || lower.contains("apply") || lower.contains("grayscale") || lower.contains("sepia") || lower.contains("vivid") || lower.contains("rotate") || lower.contains("brighten") || lower.contains("contrast") || lower.contains("edit picture") ->
                PlannedTask(IntentKind.EDIT_PHOTO, text, mapOf("query" to text))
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
