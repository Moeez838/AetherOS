package com.aetheros.shell.security.audit

import com.aetheros.shell.security.prefs.SecurePreferences
import java.util.concurrent.CopyOnWriteArrayList
import javax.inject.Inject
import javax.inject.Singleton

data class AuditEvent(
    val epochMs: Long,
    val type: String,
    val detail: String
)

@Singleton
class AuditLogger @Inject constructor(
    private val securePreferences: SecurePreferences
) {
    private val memory = CopyOnWriteArrayList<AuditEvent>()

    fun record(type: String, detail: String) {
        memory.add(AuditEvent(System.currentTimeMillis(), type, detail))
        val compact = memory.takeLast(200).joinToString("\n") { "${it.epochMs}|${it.type}|${it.detail}" }
        securePreferences.putString(KEY, compact)
    }

    fun recent(): List<AuditEvent> = memory.toList()

    companion object {
        private const val KEY = "audit_log_compact"
    }
}
