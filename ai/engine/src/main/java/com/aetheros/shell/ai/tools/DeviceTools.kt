package com.aetheros.shell.ai.tools

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioManager
import android.net.Uri
import android.provider.AlarmClock
import android.provider.ContactsContract
import androidx.core.content.ContextCompat
import com.aetheros.shell.common.Outcome
import com.aetheros.shell.common.assist.AccessibilityBridge
import com.aetheros.shell.data.repo.NotificationRepository
import com.aetheros.shell.model.PlannedTask
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

interface ShellTool {
    suspend fun execute(task: PlannedTask): Outcome<String>
}

@Singleton
class OpenAppTool @Inject constructor(
    @ApplicationContext private val context: Context
) : ShellTool {
    override suspend fun execute(task: PlannedTask): Outcome<String> {
        val query = task.slots["app"].orEmpty()
        val pm = context.packageManager
        val match = pm.getInstalledApplications(PackageManager.GET_META_DATA)
            .firstOrNull { app ->
                val label = pm.getApplicationLabel(app).toString()
                label.contains(query, ignoreCase = true) || app.packageName.contains(query, ignoreCase = true)
            } ?: return Outcome.Err("No installed app matches \"$query\".")
        val launch = pm.getLaunchIntentForPackage(match.packageName)
            ?: return Outcome.Err("App ${match.packageName} cannot be launched.")
        launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(launch)
        return Outcome.Ok("Opened ${pm.getApplicationLabel(match)}.")
    }
}

@Singleton
class SetAlarmTool @Inject constructor(
    @ApplicationContext private val context: Context
) : ShellTool {
    override suspend fun execute(task: PlannedTask): Outcome<String> {
        val timeStr = task.slots["time"]?.takeIf { it.isNotBlank() } ?: task.raw
        val parsed = parseTime(timeStr)
        return runCatching {
            val intent = Intent(AlarmClock.ACTION_SET_ALARM).apply {
                putExtra(AlarmClock.EXTRA_HOUR, parsed.first)
                putExtra(AlarmClock.EXTRA_MINUTES, parsed.second)
                putExtra(AlarmClock.EXTRA_MESSAGE, "AetherOS")
                putExtra(AlarmClock.EXTRA_SKIP_UI, true)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            Outcome.Ok("Alarm requested for ${parsed.first.toString().padStart(2, '0')}:${parsed.second.toString().padStart(2, '0')}.")
        }.getOrElse { e ->
            Outcome.Err("Failed to set alarm: ${e.message}")
        }
    }

    private fun parseTime(raw: String): Pair<Int, Int> {
        val cleaned = raw.lowercase(Locale.US).replace(".", "")
        val am = cleaned.contains("am")
        val pm = cleaned.contains("pm")
        val nums = Regex("""(\d{1,2})(?::(\d{2}))?""").findAll(cleaned).toList()
        var hour = 6
        var minute = 0
        if (nums.isNotEmpty()) {
            hour = nums[0].groupValues[1].toIntOrNull() ?: 6
            minute = nums[0].groupValues[2].toIntOrNull() ?: 0
        }
        if (pm && hour < 12) hour += 12
        if (am && hour == 12) hour = 0
        return hour.coerceIn(0, 23) to minute.coerceIn(0, 59)
    }
}

@Singleton
class CallContactTool @Inject constructor(
    @ApplicationContext private val context: Context
) : ShellTool {
    override suspend fun execute(task: PlannedTask): Outcome<String> {
        val queryName = task.slots["name"]?.takeIf { it.isNotBlank() } ?: task.raw.replace(Regex("""(?i)(call|dial)\s*"""), "").trim()
        val hasRead = ContextCompat.checkSelfPermission(context, android.Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED
        val hasCall = ContextCompat.checkSelfPermission(context, android.Manifest.permission.CALL_PHONE) == PackageManager.PERMISSION_GRANTED

        var phoneNumber: String? = null
        if (hasRead && queryName.isNotBlank()) {
            runCatching {
                val projection = arrayOf(ContactsContract.CommonDataKinds.Phone.NUMBER, ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME)
                val selection = "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} LIKE ?"
                val selectionArgs = arrayOf("%$queryName%")
                context.contentResolver.query(
                    ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                    projection,
                    selection,
                    selectionArgs,
                    null
                )?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val numIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)
                        if (numIdx != -1) {
                            phoneNumber = cursor.getString(numIdx)
                        }
                    }
                }
            }
        }

        return if (!phoneNumber.isNullOrBlank() && hasCall) {
            val intent = Intent(Intent.ACTION_CALL, Uri.parse("tel:$phoneNumber")).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            runCatching {
                context.startActivity(intent)
                Outcome.Ok("Calling $queryName ($phoneNumber)...")
            }.getOrElse { e ->
                Outcome.Err("Failed to place call: ${e.message}")
            }
        } else {
            val dialIntent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:${Uri.encode(phoneNumber ?: queryName)}")).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            runCatching {
                context.startActivity(dialIntent)
                Outcome.Ok("Opened dialer for \"$queryName\".")
            }.getOrElse { e ->
                Outcome.Err("Could not open dialer: ${e.message}")
            }
        }
    }
}

@Singleton
class NotificationSummaryTool @Inject constructor(
    private val notifications: NotificationRepository
) : ShellTool {
    override suspend fun execute(task: PlannedTask): Outcome<String> {
        val items = notifications.recent(30)
        if (items.isEmpty()) {
            return Outcome.Ok("No cached notifications. Enable notification access in Settings to build a digest.")
        }
        val grouped = items.groupBy { it.packageName }
        val summary = grouped.entries.joinToString("\n") { (pkg, rows) ->
            "$pkg (${rows.size}): ${rows.first().title} — ${rows.first().text}"
        }
        return Outcome.Ok("Notification digest:\n$summary")
    }
}

@Singleton
class ClipboardSummaryTool @Inject constructor(
    @ApplicationContext private val context: Context
) : ShellTool {
    override suspend fun execute(task: PlannedTask): Outcome<String> {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
        val text = clipboard.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString().orEmpty()
        if (text.isBlank()) return Outcome.Ok("Clipboard is empty.")
        val condensed = if (text.length <= 400) text else text.take(400) + "…"
        return Outcome.Ok("Clipboard summary:\n$condensed")
    }
}

@Singleton
class WebSearchTool @Inject constructor(
    @ApplicationContext private val context: Context
) : ShellTool {
    override suspend fun execute(task: PlannedTask): Outcome<String> {
        val q = Uri.encode(task.slots["query"].orEmpty())
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://duckduckgo.com/?q=$q")).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
        return Outcome.Ok("Opened a private search for the query.")
    }
}

@Singleton
class SetVolumeTool @Inject constructor(
    @ApplicationContext private val context: Context
) : ShellTool {
    override suspend fun execute(task: PlannedTask): Outcome<String> {
        val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
            ?: return Outcome.Err("AudioManager service is unavailable.")
        val stream = if (task.slots["stream"] == "ring") AudioManager.STREAM_RING else AudioManager.STREAM_MUSIC
        val streamName = if (stream == AudioManager.STREAM_RING) "Ringer volume" else "Media volume"
        val action = task.slots["action"] ?: "set"
        when (action) {
            "mute" -> audioManager.setStreamVolume(stream, 0, 0)
            "unmute" -> {
                val max = audioManager.getStreamMaxVolume(stream)
                audioManager.setStreamVolume(stream, max / 2, 0)
            }
            "up" -> audioManager.adjustStreamVolume(stream, AudioManager.ADJUST_RAISE, AudioManager.FLAG_SHOW_UI)
            "down" -> audioManager.adjustStreamVolume(stream, AudioManager.ADJUST_LOWER, AudioManager.FLAG_SHOW_UI)
            else -> audioManager.adjustStreamVolume(stream, AudioManager.ADJUST_SAME, AudioManager.FLAG_SHOW_UI)
        }
        return Outcome.Ok("$streamName adjusted.")
    }
}

@Singleton
class SetRingerModeTool @Inject constructor(
    @ApplicationContext private val context: Context
) : ShellTool {
    override suspend fun execute(task: PlannedTask): Outcome<String> {
        val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
            ?: return Outcome.Err("AudioManager service is unavailable.")
        val mode = task.slots["mode"] ?: "normal"
        when (mode) {
            "silent" -> {
                if (!(context.getSystemService(Context.NOTIFICATION_SERVICE) as android.app.NotificationManager).isNotificationPolicyAccessGranted) {
                    val intent = Intent(android.provider.Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS).apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    runCatching { context.startActivity(intent) }
                    return Outcome.Err("Silent mode requires Do Not Disturb / Notification Policy access. Please grant access in settings.")
                }
                audioManager.ringerMode = AudioManager.RINGER_MODE_SILENT
            }
            "vibrate" -> audioManager.ringerMode = AudioManager.RINGER_MODE_VIBRATE
            else -> audioManager.ringerMode = AudioManager.RINGER_MODE_NORMAL
        }
        return Outcome.Ok("Ringer mode set to $mode.")
    }
}

@Singleton
class PlayYouTubeTool @Inject constructor(
    @ApplicationContext private val context: Context
) : ShellTool {
    override suspend fun execute(task: PlannedTask): Outcome<String> {
        val query = Uri.encode(task.slots["query"].orEmpty())
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://www.youtube.com/results?search_query=$query")).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return if (intent.resolveActivity(context.packageManager) != null) {
            context.startActivity(intent)
            Outcome.Ok("Opening YouTube for \"${task.slots["query"]}\".")
        } else {
            val webIntent = Intent(Intent.ACTION_VIEW, Uri.parse("https://m.youtube.com/results?search_query=$query")).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(webIntent)
            Outcome.Ok("Opening YouTube web search.")
        }
    }
}

@Singleton
class SkipAdTool @Inject constructor() : ShellTool {
    override suspend fun execute(task: PlannedTask): Outcome<String> {
        if (!AccessibilityBridge.isServiceEnabled) {
            return Outcome.Err("AetherOS Accessibility Service is not enabled. Turn it on in Android Settings > Accessibility to skip ads automatically.")
        }
        val skipped = listOf("Skip Ad", "Skip Ads", "Skip").firstNotNullOfOrNull { label ->
            AccessibilityBridge.clickNodeByText(label).takeIf { it is Outcome.Ok }
        }
        return skipped ?: Outcome.Err("No 'Skip Ad' button found on screen.")
    }
}

@Singleton
class SendMessageTool @Inject constructor(
    @ApplicationContext private val context: Context
) : ShellTool {
    override suspend fun execute(task: PlannedTask): Outcome<String> {
        val recipient = task.slots["recipient"].orEmpty()
        val text = task.slots["text"].orEmpty()
        val app = task.slots["app"] ?: "sms"
        return if (app == "whatsapp") {
            val pm = context.packageManager
            val launch = pm.getLaunchIntentForPackage("com.whatsapp")
                ?: return Outcome.Err("WhatsApp is not installed on this device.")
            launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(launch)
            if (AccessibilityBridge.isServiceEnabled) {
                kotlinx.coroutines.delay(800)
                AccessibilityBridge.clickNodeByText(recipient)
                kotlinx.coroutines.delay(400)
                AccessibilityBridge.inputText(text)
                kotlinx.coroutines.delay(300)
                AccessibilityBridge.clickNodeByText("Send")
            }
            Outcome.Ok("Opened WhatsApp for $recipient.")
        } else {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse("sms:${Uri.encode(recipient)}")).apply {
                putExtra("sms_body", text)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            Outcome.Ok("Opened messaging app for $recipient.")
        }
    }
}
