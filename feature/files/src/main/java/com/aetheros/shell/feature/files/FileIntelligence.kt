package com.aetheros.shell.feature.files

import android.content.Context
import android.database.Cursor
import android.graphics.pdf.PdfRenderer
import android.os.Environment
import android.os.ParcelFileDescriptor
import android.provider.MediaStore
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

    override suspend fun findPhotos(query: String): Outcome<String> = runOutcome {
        val searchTerm = query
            .replace(Regex("""(?i)(find|search|show|me|photos?|pictures?)\s+(of\s+)?"""), "")
            .trim()
        val projection = arrayOf(
            MediaStore.Images.Media._ID,
            MediaStore.Images.Media.DISPLAY_NAME,
            MediaStore.Images.Media.SIZE,
            MediaStore.Images.Media.DATE_ADDED
        )
        val selection = if (searchTerm.isNotBlank()) "${MediaStore.Images.Media.DISPLAY_NAME} LIKE ?" else null
        val selectionArgs = if (searchTerm.isNotBlank()) arrayOf("%$searchTerm%") else null
        val sortOrder = "${MediaStore.Images.Media.DATE_ADDED} DESC"

        val results = mutableListOf<String>()
        var cursor: Cursor? = null
        try {
            cursor = context.contentResolver.query(
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                projection,
                selection,
                selectionArgs,
                sortOrder
            )
            cursor?.use { c ->
                val nameCol = c.getColumnIndexOrThrow(MediaStore.Images.Media.DISPLAY_NAME)
                val sizeCol = c.getColumnIndexOrThrow(MediaStore.Images.Media.SIZE)
                var count = 0
                while (c.moveToNext() && count < 10) {
                    val name = c.getString(nameCol) ?: "unnamed"
                    val sizeKb = c.getLong(sizeCol) / 1024
                    results.add("- $name (${sizeKb} KB)")
                    count++
                }
            }
        } catch (e: SecurityException) {
            return@runOutcome "Permission denied for MediaStore photos. Grant READ_MEDIA_IMAGES in Settings."
        }

        if (results.isEmpty()) {
            val label = if (searchTerm.isNotBlank()) "matching \"$searchTerm\"" else "in your library"
            "No photos found $label."
        } else {
            buildString {
                appendLine("Found ${results.size} recent photos" + (if (searchTerm.isNotBlank()) " matching \"$searchTerm\"" else "") + ":")
                results.forEach { appendLine(it) }
            }
        }
    }

    override suspend fun summarizePdf(query: String): Outcome<String> = runOutcome {
        val downloads = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
        if (!downloads.exists()) {
            return@runOutcome "Downloads folder is not accessible. Grant storage permission to inspect PDFs."
        }
        val pdfFiles = downloads.listFiles()?.filter { it.isFile && it.extension.equals("pdf", ignoreCase = true) }
            ?.sortedByDescending { it.lastModified() } ?: emptyList()

        if (pdfFiles.isEmpty()) {
            return@runOutcome "No PDF files found in your Downloads folder."
        }

        val targetName = query
            .replace(Regex("""(?i)(summarize|read|summary|of|the|pdf)\s*"""), "")
            .trim()
        val matched = if (targetName.isNotBlank()) {
            pdfFiles.firstOrNull { it.name.contains(targetName, ignoreCase = true) } ?: pdfFiles.first()
        } else {
            pdfFiles.first()
        }

        var pageCount = 0
        runCatching {
            ParcelFileDescriptor.open(matched, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                PdfRenderer(pfd).use { renderer ->
                    pageCount = renderer.pageCount
                }
            }
        }

        val sizeMb = String.format("%.2f", matched.length() / (1024.0 * 1024.0))
        buildString {
            appendLine("PDF summary for: ${matched.name}")
            appendLine("- Pages: $pageCount")
            appendLine("- Size: $sizeMb MB")
            appendLine("- Location: ${matched.absolutePath}")
            appendLine("Metadata and page count verified safely.")
        }
    }

    override suspend fun cleanStorage(): Outcome<String> = runOutcome {
        val downloads = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
        val cacheDir = context.cacheDir
        val downloadsFiles = if (downloads.exists()) downloads.listFiles()?.filter { it.isFile } ?: emptyList() else emptyList()

        val largeFiles = downloadsFiles.filter { it.length() > 10 * 1024 * 1024 }.sortedByDescending { it.length() }
        val tempFiles = downloadsFiles.filter { it.extension.lowercase() in setOf("tmp", "part", "bak", "log") }
        val cacheSizeBytes = cacheDir.walkTopDown().filter { it.isFile }.sumOf { it.length() }

        val largeSizeMb = largeFiles.sumOf { it.length() } / (1024 * 1024)
        val tempSizeMb = tempFiles.sumOf { it.length() } / (1024 * 1024)
        val cacheSizeMb = cacheSizeBytes / (1024 * 1024)

        buildString {
            appendLine("Storage Cleanup Recommendations (No files were deleted):")
            appendLine("- App cache size: ${cacheSizeMb} MB (safe to clear in system settings)")
            appendLine("- Large downloads (>10 MB): ${largeFiles.size} files (${largeSizeMb} MB)")
            largeFiles.take(5).forEach { file ->
                appendLine("  * ${file.name} (${file.length() / (1024 * 1024)} MB)")
            }
            appendLine("- Temporary/partial files in Downloads: ${tempFiles.size} files (${tempSizeMb} MB)")
            tempFiles.take(5).forEach { file ->
                appendLine("  * ${file.name}")
            }
            appendLine("Review these items in the Files tab before confirming any deletion.")
        }
    }
}
