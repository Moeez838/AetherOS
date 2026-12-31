package com.aetheros.shell.runtime.wake

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.core.content.ContextCompat
import com.aetheros.shell.common.voice.WakePhrases
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.sqrt

package com.aetheros.shell.runtime.wake

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import androidx.core.content.ContextCompat
import com.aetheros.shell.common.voice.WakePhrases
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import org.json.JSONObject
import org.vosk.LibVosk
import org.vosk.LogLevel
import org.vosk.Model
import org.vosk.Recognizer

@Singleton
class WakeWordController @Inject constructor(
    @ApplicationContext private val context: Context,
    private val voskModelManager: VoskModelManager
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    @Volatile private var running = false
    @Volatile private var paused = false
    @Volatile private var recognitionThread: Thread? = null
    private var onCommand: ((String) -> Unit)? = null

    init {
        runCatching { LibVosk.setLogLevel(LogLevel.INFO) }
    }

    fun start(onCommand: (String) -> Unit) {
        this.onCommand = onCommand
        running = true
        paused = false
        startRecognitionLoop()
    }

    fun pause() {
        paused = true
        stopThread()
    }

    fun resume() {
        paused = false
        if (running && recognitionThread == null) {
            startRecognitionLoop()
        }
    }

    fun stop() {
        running = false
        paused = false
        stopThread()
    }

    private fun startThread() {
        if (recognitionThread != null) return
        val thread = Thread({ runVoskLoop() }, "aether-vosk-offline-voice").apply {
            isDaemon = true
        }
        recognitionThread = thread
        thread.start()
    }

    private fun startRecognitionLoop() {
        scope.launch {
            voskModelManager.ensureModelDownloaded()
            startThread()
        }
    }

    private fun stopThread() {
        val t = recognitionThread
        recognitionThread = null
        runCatching { t?.interrupt() }
    }

    private fun runVoskLoop() {
        if (!hasRecordPermission()) {
            running = false
            return
        }

        val modelDir = voskModelManager.getModelDir()
        if (!voskModelManager.isModelReady()) return

        val model = runCatching { Model(modelDir.absolutePath) }.getOrNull() ?: return
        val sampleRate = 16_000f
        val recognizer = runCatching { Recognizer(model, sampleRate) }.getOrNull()
        if (recognizer == null) {
            model.close()
            return
        }

        val minBuf = AudioRecord.getMinBufferSize(
            16_000,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        )
        if (minBuf <= 0) {
            recognizer.close()
            model.close()
            return
        }

        val recorder = runCatching {
            AudioRecord(
                MediaRecorder.AudioSource.VOICE_RECOGNITION,
                16_000,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                kotlin.math.max(minBuf, 16_000 * 2)
            )
        }.getOrNull()

        if (recorder == null || recorder.state != AudioRecord.STATE_INITIALIZED) {
            runCatching { recorder?.release() }
            recognizer.close()
            model.close()
            return
        }

        val buffer = ByteArray(4096)
        try {
            recorder.startRecording()
            while (running && !Thread.currentThread().isInterrupted) {
                if (paused) {
                    Thread.sleep(200)
                    continue
                }
                val read = recorder.read(buffer, 0, buffer.size)
                if (read > 0) {
                    if (recognizer.acceptWaveForm(buffer, read)) {
                        val resultJson = recognizer.result()
                        val text = extractText(resultJson)
                        if (text.isNotBlank()) {
                            handleText(text)
                        }
                    } else {
                        val partialJson = recognizer.partialResult()
                        val text = extractText(partialJson)
                        if (text.isNotBlank() && WakePhrases.containsWakePhrase(text)) {
                            handleText(text)
                            recognizer.reset()
                        }
                    }
                }
            }
        } catch (_: Throwable) {
        } finally {
            runCatching { recorder.stop() }
            runCatching { recorder.release() }
            runCatching { recognizer.close() }
            runCatching { model.close() }
        }
    }

    private fun extractText(jsonStr: String): String {
        return runCatching {
            val obj = JSONObject(jsonStr)
            obj.optString("text").ifBlank { obj.optString("partial") }
        }.getOrDefault("")
    }

    private fun handleText(rawText: String) {
        val wakeHit = WakePhrases.containsWakePhrase(rawText) || WakePhrases.containsWakePhrase(rawText.lowercase())
        val command = when {
            wakeHit -> WakePhrases.stripWakePhrase(rawText)
            else -> rawText.trim()
        }
        if (command.isNotBlank()) {
            onCommand?.invoke(command)
        }
    }

    private fun hasRecordPermission(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED
}
