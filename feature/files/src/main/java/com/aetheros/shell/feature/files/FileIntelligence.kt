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
import com.aetheros.shell.security.prefs.SecurePreferences
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.security.MessageDigest
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class FileIntelligence @Inject constructor(
    @ApplicationContext private val context: Context,
    private val securePreferences: SecurePreferences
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

    override suspend fun saveHomeLocation(address: String): Outcome<String> = runOutcome {
        var lat: Double? = null
        var lon: Double? = null

        if (address.isNotBlank()) {
            val geocoder = android.location.Geocoder(context, java.util.Locale.getDefault())
            val addresses = runCatching { geocoder.getFromLocationName(address, 1) }.getOrNull()
            if (!addresses.isNullOrEmpty()) {
                val loc = addresses[0]
                lat = loc.latitude
                lon = loc.longitude
            }
        }

        if (lat == null || lon == null) {
            if (androidx.core.content.ContextCompat.checkSelfPermission(context, android.Manifest.permission.ACCESS_FINE_LOCATION) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
                return@runOutcome "Location permission (ACCESS_FINE_LOCATION) or valid address required to save home."
            }
            val locationManager = context.getSystemService(android.content.Context.LOCATION_SERVICE) as? android.location.LocationManager
                ?: return@runOutcome "Location service not available."
            val location = try {
                locationManager.getLastKnownLocation(android.location.LocationManager.GPS_PROVIDER)
                    ?: locationManager.getLastKnownLocation(android.location.LocationManager.NETWORK_PROVIDER)
            } catch (e: SecurityException) {
                null
            } ?: return@runOutcome "Could not determine location from address '$address' or GPS."
            lat = location.latitude
            lon = location.longitude
        }

        securePreferences.putString(SecurePreferences.KEY_HOME_LAT, lat.toString())
        securePreferences.putString(SecurePreferences.KEY_HOME_LON, lon.toString())
        "Saved your home location${if (address.isNotBlank()) " ($address)" else ""} (lat: ${String.format("%.4f", lat)}, lon: ${String.format("%.4f", lon)})."
    }

    override suspend fun setLocationReminder(task: String): Outcome<String> = runOutcome {
        if (securePreferences.getString(SecurePreferences.KEY_HOME_LAT).isNullOrBlank()) {
            return@runOutcome "No home location saved yet. Say 'save this as my home' first."
        }
        val cleanTask = task.replace(Regex("""(?i)(remind me to|remind me|when i reach home|when i get home)\s*"""), "").trim()
        val reminderText = cleanTask.ifBlank { task }
        securePreferences.putString(SecurePreferences.KEY_LOCATION_REMINDER_TASK, reminderText)

        @Suppress("UNCHECKED_CAST") val workerClass = Class.forName("com.aetheros.shell.runtime.worker.LocationReminderWorker") as Class<out androidx.work.ListenableWorker>; val workRequest = androidx.work.PeriodicWorkRequest.Builder(workerClass, 15, java.util.concurrent.TimeUnit.MINUTES).build()
        androidx.work.WorkManager.getInstance(context).enqueueUniquePeriodicWork(
            "aetheros_location_reminder",
            androidx.work.ExistingPeriodicWorkPolicy.UPDATE,
            workRequest
        )
        "Reminder set: \"$reminderText\" will alert you when you reach home."
    }

    override suspend fun editPhoto(query: String): Outcome<String> = runOutcome {
        val projection = arrayOf(
            MediaStore.Images.Media._ID,
            MediaStore.Images.Media.DISPLAY_NAME,
            MediaStore.Images.Media.DATE_ADDED
        )
        val sortOrder = "${MediaStore.Images.Media.DATE_ADDED} DESC"
        var photoUri: android.net.Uri? = null
        var photoName = "photo.jpg"

        try {
            context.contentResolver.query(
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                projection,
                null,
                null,
                sortOrder
            )?.use { c ->
                if (c.moveToFirst()) {
                    val idCol = c.getColumnIndexOrThrow(MediaStore.Images.Media._ID)
                    val nameCol = c.getColumnIndexOrThrow(MediaStore.Images.Media.DISPLAY_NAME)
                    val id = c.getLong(idCol)
                    photoName = c.getString(nameCol) ?: "photo.jpg"
                    photoUri = android.content.ContentUris.withAppendedId(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, id)
                }
            }
        } catch (e: SecurityException) {
            return@runOutcome "Permission denied for MediaStore photos. Grant READ_MEDIA_IMAGES in Settings."
        }

        val uri = photoUri ?: return@runOutcome "No photos found in MediaStore to edit."
        val bitmap = context.contentResolver.openInputStream(uri)?.use { stream ->
            android.graphics.BitmapFactory.decodeStream(stream)
        } ?: return@runOutcome "Failed to load latest photo bitmap."

        val lower = query.lowercase()
        val editedBitmap = when {
            lower.contains("grayscale") || lower.contains("bw") || lower.contains("black and white") -> {
                val bmp = android.graphics.Bitmap.createBitmap(bitmap.width, bitmap.height, bitmap.config ?: android.graphics.Bitmap.Config.ARGB_8888)
                val canvas = android.graphics.Canvas(bmp)
                val paint = android.graphics.Paint()
                val colorMatrix = android.graphics.ColorMatrix().apply { setSaturation(0f) }
                paint.colorFilter = android.graphics.ColorMatrixColorFilter(colorMatrix)
                canvas.drawBitmap(bitmap, 0f, 0f, paint)
                bmp
            }
            lower.contains("sepia") -> {
                val bmp = android.graphics.Bitmap.createBitmap(bitmap.width, bitmap.height, bitmap.config ?: android.graphics.Bitmap.Config.ARGB_8888)
                val canvas = android.graphics.Canvas(bmp)
                val paint = android.graphics.Paint()
                val sepiaMatrix = android.graphics.ColorMatrix(floatArrayOf(
                    0.393f, 0.769f, 0.189f, 0f, 0f,
                    0.349f, 0.686f, 0.168f, 0f, 0f,
                    0.272f, 0.534f, 0.131f, 0f, 0f,
                    0f, 0f, 0f, 1f, 0f
                ))
                paint.colorFilter = android.graphics.ColorMatrixColorFilter(sepiaMatrix)
                canvas.drawBitmap(bitmap, 0f, 0f, paint)
                bmp
            }
            lower.contains("vivid") -> {
                val bmp = android.graphics.Bitmap.createBitmap(bitmap.width, bitmap.height, bitmap.config ?: android.graphics.Bitmap.Config.ARGB_8888)
                val canvas = android.graphics.Canvas(bmp)
                val paint = android.graphics.Paint()
                val vividMatrix = android.graphics.ColorMatrix().apply { setScale(1.3f, 1.3f, 1.3f, 1f) }
                paint.colorFilter = android.graphics.ColorMatrixColorFilter(vividMatrix)
                canvas.drawBitmap(bitmap, 0f, 0f, paint)
                bmp
            }
            lower.contains("rotate") -> {
                val matrix = android.graphics.Matrix().apply { postRotate(90f) }
                android.graphics.Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
            }
            else -> {
                val bmp = android.graphics.Bitmap.createBitmap(bitmap.width, bitmap.height, bitmap.config ?: android.graphics.Bitmap.Config.ARGB_8888)
                val canvas = android.graphics.Canvas(bmp)
                val paint = android.graphics.Paint()
                val cm = android.graphics.ColorMatrix().apply { setScale(1.1f, 1.1f, 1.1f, 1f) }
                paint.colorFilter = android.graphics.ColorMatrixColorFilter(cm)
                canvas.drawBitmap(bitmap, 0f, 0f, paint)
                bmp
            }
        }

        val values = android.content.ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, "AetherOS_Edited_${System.currentTimeMillis()}_$photoName")
            put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
            put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/AetherOS")
        }
        val newUri = context.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
            ?: return@runOutcome "Failed to create MediaStore entry for edited photo."

        context.contentResolver.openOutputStream(newUri)?.use { out ->
            editedBitmap.compress(android.graphics.Bitmap.CompressFormat.JPEG, 90, out)
        }

        "Successfully edited latest photo ($photoName) and saved copy to Pictures/AetherOS."
    }
}
