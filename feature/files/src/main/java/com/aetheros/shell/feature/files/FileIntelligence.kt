package com.aetheros.shell.feature.files

import android.content.Context
import android.os.Environment
import com.aetheros.shell.ai.ports.FilePort
import com.aetheros.shell.common.Outcome
import com.aetheros.shell.common.runOutcome
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.security.MessageDigest
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class FileIntelligence @Inject constructor(
    @ApplicationContext private val context: Context
) : FilePort {
    override suspend fun organizeDownloads(): Outcome<String> = runOutcome {
        val downloads = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
        if (!downloads.exists()) {
            return@runOutcome "Downloads folder is not visible. Grant storage/media permission and retry."
        }
        val files = downloads.listFiles()?.filter { it.isFile } ?: emptyList()
        val byExt = files.groupBy { it.extension.lowercase().ifBlank { "unknown" } }
        val hashes = mutableMapOf<String, MutableList<File>>()
        files.filter { it.length() in 1..5_000_000 }.forEach { file ->
            val digest = MessageDigest.getInstance("SHA-256")
            file.inputStream().use { stream ->
                val buf = ByteArray(8192)
                while (true) {
                    val n = stream.read(buf)
                    if (n <= 0) break
                    digest.update(buf, 0, n)
                }
            }
            val hex = digest.digest().joinToString("") { "%02x".format(it) }
            hashes.getOrPut(hex) { mutableListOf() }.add(file)
        }
        val dupes = hashes.values.filter { it.size > 1 }
        buildString {
            appendLine("Downloads intelligence (${files.size} files)")
            byExt.forEach { (ext, group) -> appendLine("- .$ext: ${group.size}") }
            appendLine("Duplicate groups (by SHA-256, files under 5 MB): ${dupes.size}")
            dupes.take(8).forEach { group ->
                appendLine("  " + group.joinToString { it.name })
            }
            appendLine("Nothing was deleted. Confirm in Files if you want AetherOS to move items.")
        }
    }
}
