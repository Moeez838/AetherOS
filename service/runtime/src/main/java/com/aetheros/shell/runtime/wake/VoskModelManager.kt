package com.aetheros.shell.runtime.wake

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import java.io.BufferedInputStream
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.zip.ZipInputStream
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class VoskModelManager @Inject constructor(
    @ApplicationContext private val context: Context
) {
    companion object {
        private const val MODEL_URL = "https://alphacephei.com" + "vosk/models/vosk-model-small-en-us-0.15.zip"
        private const val MODEL_DIR_NAME = "vosk-model"
    }

    private val _status = MutableStateFlow("Not downloaded")
    val status: StateFlow<String> = _status

    private val _isReady = MutableStateFlow(isModelReady())
    val isReady: StateFlow<Boolean> = _isReady

    fun modelDir(): File = File(context.filesDir, MODEL_DIR_NAME)
    fun getModelDir(): File = modelDir()

    fun isModelReady(): Boolean {
        val dir = modelDir()
        if (!dir.exists() || !dir.isDirectory) return false
        val confFile = File(dir, "conf/mfcc.conf")
        val mdlFile = File(dir, "am/final.mdl")
        if (!confFile.exists() || !mdlFile.exists()) {
            dir.deleteRecursively()
            return false
        }
        return dir.listFiles()?.isNotEmpty() == true
    }

    suspend fun ensureModelDownloaded(): Boolean = withContext(Dispatchers.IO) {
        if (isModelReady()) {
            _isReady.value = true
            _status.value = "Offline voice model ready"
            return@withContext true
        }
        try {
            _status.value = "Downloading offline voice model (~40 MB)..."
            val tempZip = File(context.cacheDir, "vosk-model.zip")
            val conn = (URL(MODEL_URL).openConnection() as HttpURLConnection).apply {
                connectTimeout = 20_000
                readTimeout = 60_000
                instanceFollowRedirects = true
            }
            if (conn.responseCode !in 200..299) {
                _status.value = "Download failed (HTTP ${conn.responseCode})"
                return@withContext false
            }
            BufferedInputStream(conn.inputStream).use { input ->
                FileOutputStream(tempZip).use { output ->
                    input.copyTo(output)
                }
            }
            _status.value = "Extracting offline voice model..."
            val extractRoot = File(context.cacheDir, "vosk-extract").apply {
                deleteRecursively()
                mkdirs()
            }
            ZipInputStream(BufferedInputStream(tempZip.inputStream())).use { zis ->
                var entry = zis.nextEntry
                while (entry != null) {
                    val outFile = File(extractRoot, entry.name)
                    if (entry.isDirectory) {
                        outFile.mkdirs()
                    } else {
                        outFile.parentFile?.mkdirs()
                        FileOutputStream(outFile).use { fos -> zis.copyTo(fos) }
                    }
                    zis.closeEntry()
                    entry = zis.nextEntry
                }
            }
            val unpacked = extractRoot.listFiles()?.firstOrNull { it.isDirectory } ?: extractRoot
            val target = modelDir().apply { deleteRecursively() }
            unpacked.copyRecursively(target, overwrite = true)
            tempZip.delete()
            extractRoot.deleteRecursively()
            _isReady.value = isModelReady()
            _status.value = if (_isReady.value) "Offline voice model ready" else "Extraction incomplete"
            _isReady.value
        } catch (t: Throwable) {
            _status.value = "Voice model error: ${t.message}"
            false
        }
    }
}