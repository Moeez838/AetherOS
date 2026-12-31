package com.aetheros.shell.runtime.wake

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipInputStream
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import okhttp3.OkHttpClient
import okhttp3.Request

@Singleton
class VoskModelManager @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val client = OkHttpClient()
    private val _progress = MutableStateFlow(0f)
    val progress: StateFlow<Float> = _progress.asStateFlow()

    private val _status = MutableStateFlow("Initializing Vosk...")
    val status: StateFlow<String> = _status.asStateFlow()

    fun getModelDir(): File {
        return File(context.filesDir, "vosk-model")
    }

    fun isModelReady(): Boolean {
        val dir = getModelDir()
        if (!dir.exists() || !dir.isDirectory) return false
        return File(dir, "am").exists() || File(dir, "conf").exists() || dir.listFiles()?.isNotEmpty() == true
    }

    suspend fun ensureModelDownloaded(): Boolean {
        if (isModelReady()) {
            _progress.value = 1f
            _status.value = "Vosk model ready."
            return true
        }
        return downloadAndUnzip()
    }

    private suspend fun downloadAndUnzip(): Boolean {
        val modelDir = getModelDir()
        if (modelDir.exists()) modelDir.deleteRecursively()
        modelDir.mkdirs()

        val zipFile = File(context.cacheDir, "vosk-model.zip")
        try {
            _status.value = "Downloading offline voice model..."
            val request = Request.Builder()
                .url(MODEL_URL)
                .build()
            
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    _status.value = "Failed to download model: ${response.code}"
                    return false
                }
                val body = response.body ?: return false
                val totalBytes = body.contentLength()
                var downloadedBytes = 0L

                body.byteStream().use { input ->
                    FileOutputStream(zipFile).use { output ->
                        val buffer = ByteArray(8192)
                        var read: Int
                        while (true) {
                            read = input.read(buffer)
                            if (read == -1) break
                            output.write(buffer, 0, read)
                            downloadedBytes += read
                            if (totalBytes > 0) {
                                _progress.value = (downloadedBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 0.95f)
                            }
                        }
                    }
                }
            }

            _status.value = "Unzipping offline voice model..."
            unzip(zipFile, modelDir)
            zipFile.delete()
            _progress.value = 1f
            _status.value = "Vosk model ready."
            return true
        } catch (e: Exception) {
            _status.value = "Error preparing model: ${e.message}"
            return false
        }
    }

    private fun unzip(zipFile: File, targetDir: File) {
        ZipInputStream(zipFile.inputStream().buffered()).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                val file = File(targetDir, entry.name)
                if (entry.isDirectory) {
                    file.mkdirs()
                } else {
                    file.parentFile?.mkdirs()
                    FileOutputStream(file).use { fos ->
                        zis.copyTo(fos)
                    }
                }
                zis.closeEntry()
                entry = zis.nextEntry
            }
        }
        val subs = targetDir.listFiles()
        if (subs != null && subs.size == 1 && subs[0].isDirectory) {
            val subDir = subs[0]
            subDir.listFiles()?.forEach { child ->
                child.renameTo(File(targetDir, child.name))
            }
            subDir.delete()
        }
    }

    companion object {
        const val MODEL_URL = "https://alphacephei.com/vosk/models/vosk-model-small-en-us-0.15.zip"
    }
}
