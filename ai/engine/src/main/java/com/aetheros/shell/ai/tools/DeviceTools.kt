package com.aetheros.shell.ai.tools

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.AlarmClock
import com.aetheros.shell.common.Outcome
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
        val parsed = parseTime(task.slots["time"] ?: "6:00 am")
        val intent = Intent(AlarmClock.ACTION_SET_ALARM).apply {
            putExtra(AlarmClock.EXTRA_HOUR, parsed.first)
            putExtra(AlarmClock.EXTRA_MINUTES, parsed.second)
            putExtra(AlarmClock.EXTRA_MESSAGE, "AetherOS")
            putExtra(AlarmClock.EXTRA_SKIP_UI, false)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return if (intent.resolveActivity(context.packageManager) != null) {
            context.startActivity(intent)
            Outcome.Ok("Alarm requested for ${parsed.first}:${parsed.second.toString().padStart(2, '0')}.")
        } else {
            Outcome.Err("No clock app on this device accepts AlarmClock intents.")
        }
    }

    private fun parseTime(raw: String): Pair<Int, Int> {
        val cleaned = raw.lowercase(Locale.US).replace(".", "")
        val am = cleaned.contains("am")
        val pm = cleaned.contains("pm")
        val nums = Regex("""(\d{1,2})(?::(\d{2}))?""").find(cleaned)
        var hour = nums?.groupValues?.get(1)?.toIntOrNull() ?: 6
        val minute = nums?.groupValues?.get(2)?.toIntOrNull() ?: 0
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
        val name = Uri.encode(task.slots["name"].orEmpty())
        val intent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:")).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
        return Outcome.Ok("Opened the dialer. Search contacts for \"$name\" to complete the call.")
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
class ReminderTool @Inject constructor(
    @ApplicationContext private val context: Context
) : ShellTool {
    override suspend fun execute(task: PlannedTask): Outcome<String> {
        val message = task.slots["text"].orEmpty()
        val intent = Intent(AlarmClock.ACTION_SET_TIMER).apply {
            putExtra(AlarmClock.EXTRA_LENGTH, 3600)
            putExtra(AlarmClock.EXTRA_MESSAGE, message.take(80))
            putExtra(AlarmClock.EXTRA_SKIP_UI, false)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        if (intent.resolveActivity(context.packageManager) != null) {
            context.startActivity(intent)
        }
        return Outcome.Ok("Captured as a one-hour timer reminder: ${message.take(120)}")
    }
}
