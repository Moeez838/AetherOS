package com.aetheros.shell.runtime.wake

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.MediaRecorder
import android.media.ToneGenerator
import androidx.core.content.ContextCompat
import dagger.hilt.android.qualifiers.ApplicationContext
import java.nio.ByteBuffer
import java.nio.ByteOrder
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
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
    private var onCommand: ((String, ShortArray) -> Unit)? = null
    @Volatile private var running = false
    @Volatile private var paused = false
    @Volatile private var recognitionThread: Thread? = null
    @Volatile private var awakeUntilMs = 0L
    @Volatile private var chimePlayedForCurrentUtterance = false

    private val _liveSpeech = MutableStateFlow("Initializing voice engine...")
    val liveSpeech: StateFlow<String> = _liveSpeech

    companion object {
        private val WAKE_PREFIXES = listOf(
            "hey aether", "hey either", "hey ether", "hey heather",
            "hey ather", "hey after", "hey other", "hey editor",
            "aether", "either", "ether"
        )
        private const val ROLLING_SAMPLES = 16_000 * 3
    }

    init {
        runCatching { LibVosk.setLogLevel(LogLevel.INFO) }
    }

    fun start(onCommand: (String, ShortArray) -> Unit) {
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
            val ready = voskModelManager.ensureModelDownloaded()
            if (ready) {
                startThread()
            } else {
                _liveSpeech.value = voskModelManager.status.value
            }
        }
    }

    private fun stopThread() {
        val t = recognitionThread
        recognitionThread = null
        runCatching { t?.interrupt() }
    }

    private fun playSiriChime() {
        runCatching {
            val tone = ToneGenerator(AudioManager.STREAM_MUSIC, 85)
            tone.startTone(ToneGenerator.TONE_PROP_BEEP2, 180)
            scope.launch {
                kotlinx.coroutines.delay(250)
                runCatching { tone.release() }
            }
        }
    }

    private fun matchesWake(text: String): Boolean {
        val lower = text.lowercase().trim()
        return WAKE_PREFIXES.any { prefix ->
            lower == prefix || lower.startsWith("$prefix ") || lower.contains(" $prefix")
        }
    }

    private fun stripWake(text: String): String {
        var result = text.trim()
        val lower = result.lowercase()
        for (prefix in WAKE_PREFIXES) {
            val idx = lower.indexOf(prefix)
            if (idx >= 0) {
                result = result.substring(idx + prefix.length).trim(' ', ',', '.', '!', '?')
                break
            }
        }
        return result
    }

    private fun runVoskLoop() {
        if (!hasRecordPermission()) {
            running = false
            _liveSpeech.value = "Microphone permission needed"
            return
        }

        val modelDir = voskModelManager.getModelDir()
        if (!voskModelManager.isModelReady()) {
            _liveSpeech.value = "Voice model not ready"
            return
        }

        val model = runCatching { Model(modelDir.absolutePath) }.getOrNull()
        if (model == null) {
            _liveSpeech.value = "Failed to load offline voice model"
            return
        }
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
            _liveSpeech.value = "Microphone hardware busy"
            return
        }

        val buffer = ByteArray(4096)
        val rollingPcm = ShortArray(ROLLING_SAMPLES)
        var rollingPos = 0

        try {
            recorder.startRecording()
            _liveSpeech.value = "Listening for 'Hey Aether'..."
            while (running && !Thread.currentThread().isInterrupted) {
                if (paused) {
                    Thread.sleep(200)
                    continue
                }
                val read = recorder.read(buffer, 0, buffer.size)
                if (read > 0) {
                    val samples = read / 2
                    val sb = ByteBuffer.wrap(buffer, 0, read).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
                    for (i in 0 until samples) {
                        rollingPcm[rollingPos] = sb.get(i)
                        rollingPos = (rollingPos + 1) % ROLLING_SAMPLES
                    }

                    if (recognizer.acceptWaveForm(buffer, read)) {
                        val resultJson = recognizer.result
                        val text = extractText(resultJson)
                        chimePlayedForCurrentUtterance = false
                        if (text.isNotBlank()) {
                            _liveSpeech.value = "Heard: $text"
                            val snapshot = snapshotPcm(rollingPcm, rollingPos)
                            handleFinalText(text, snapshot)
                        }
                    } else {
                        val partialJson = recognizer.partialResult
                        val text = extractText(partialJson)
                        if (text.isNotBlank()) {
                            _liveSpeech.value = "Hearing: $text"
                            if (!chimePlayedForCurrentUtterance && matchesWake(text)) {
                                chimePlayedForCurrentUtterance = true
                                awakeUntilMs = System.currentTimeMillis() + 6_500L
                                playSiriChime()
                            }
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

    private fun snapshotPcm(ring: ShortArray, pos: Int): ShortArray {
        val out = ShortArray(ring.size)
        val tail = ring.size - pos
        System.arraycopy(ring, pos, out, 0, tail)
        System.arraycopy(ring, 0, out, tail, pos)
        return out
    }

    private fun extractText(jsonStr: String): String {
        return runCatching {
            val obj = JSONObject(jsonStr)
            obj.optString("text").ifBlank { obj.optString("partial") }
        }.getOrDefault("")
    }

    private fun handleFinalText(rawText: String, pcm: ShortArray) {
        val now = System.currentTimeMillis()
        val wakeHit = matchesWake(rawText)
        if (wakeHit) {
            if (!chimePlayedForCurrentUtterance) {
                playSiriChime()
            }
            val command = stripWake(rawText)
            if (command.isNotBlank()) {
                awakeUntilMs = 0L
                onCommand?.invoke(command, pcm)
            } else {
                awakeUntilMs = now + 6_500L
                _liveSpeech.value = "Awake — speak your command..."
            }
        } else if (now <= awakeUntilMs) {
            awakeUntilMs = 0L
            onCommand?.invoke(rawText.trim(), pcm)
        }
    }

    private fun hasRecordPermission(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED
}