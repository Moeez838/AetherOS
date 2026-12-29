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

@Singleton
class WakeWordController @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val main = Handler(Looper.getMainLooper())
    private var recognizer: SpeechRecognizer? = null
    @Volatile private var running = false
    @Volatile private var paused = false
    @Volatile private var vadtThread: Thread? = null
    private var onCommand: ((String) -> Unit)? = null
    private val bindRunnable = Runnable { bind() }

    /**
     * Starts a single non-looping SpeechRecognizer session (Tap-to-Speak).
     * Does not auto-restart on completion or error to avoid Android system beep loops.
     */
    fun start(onCommand: (String) -> Unit) {
        this.onCommand = onCommand
        running = true
        paused = false
        main.removeCallbacks(bindRunnable)
        startVadt()
    }

    fun pause() {
        paused = true
        stopVadt()
        main.removeCallbacks(bindRunnable)
        main.post {
            recognizer?.destroy()
            recognizer = null
        }
    }

    fun resume() {
        paused = false
    }

    fun stop() {
        running = false
        paused = false
        stopVadt()
        main.removeCallbacks(bindRunnable)
        main.post {
            recognizer?.destroy()
            recognizer = null
        }
    }

    private fun startVadt() {
        if (vadtThread != null) return
        val thread = Thread({ runVadtLoop() }, "aether-zero-beep-vadt").apply {
            isDaemon = true
        }
        vadtThread = thread
        thread.start()
    }

    private fun stopVadt() {
        val t = vadtThread
        vadtThread = null
        runCatching { t?.interrupt() }
    }

    private fun runVadtLoop() {
        val sampleRate = 16_000
        val minBuf = AudioRecord.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        )
        if (minBuf <= 0) return
        val recorder = runCatching {
            AudioRecord(
                MediaRecorder.AudioSource.VOICE_RECOGNITION,
                sampleRate,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                kotlin.math.max(minBuf, sampleRate * 2)
            )
        }.getOrNull() ?: return

        if (recorder.state != AudioRecord.STATE_INITIALIZED) {
            runCatching { recorder.release() }
            return
        }

        val chunk = ShortArray(512)
        try {
            recorder.startRecording()
            while (running && !Thread.currentThread().isInterrupted) {
                if (paused) {
                    Thread.sleep(200)
                    continue
                }
                val read = recorder.read(chunk, 0, chunk.size)
                if (read > 0) {
                    var sumSq = 0.0
                    for (i in 0 until read) {
                        val v = chunk[i].toDouble()
                        sumSq += v * v
                    }
                    val rms = sqrt(sumSq / read)
                    if (rms >= VADT_RMS_THRESHOLD) {
                        main.removeCallbacks(bindRunnable)
                        main.post(bindRunnable)
                        Thread.sleep(3000)
                    }
                }
            }
        } catch (_: Throwable) {
        } finally {
            runCatching { recorder.stop() }
            runCatching { recorder.release() }
        }
    }

    private fun bind() {
        if (!running || paused) return
        if (!hasRecordPermission() || !SpeechRecognizer.isRecognitionAvailable(context)) {
            running = false
            return
        }
        recognizer?.destroy()
        recognizer = SpeechRecognizer.createSpeechRecognizer(context).also { engine ->
            engine.setRecognitionListener(listener)
            engine.startListening(intent())
        }
    }

    private fun hasRecordPermission(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED

    private fun intent(): Intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
        putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
        putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
        putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
        putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, context.packageName)
    }

    private val listener = object : RecognitionListener {
        override fun onReadyForSpeech(params: Bundle?) = Unit
        override fun onBeginningOfSpeech() = Unit
        override fun onRmsChanged(rmsdB: Float) = Unit
        override fun onBufferReceived(buffer: ByteArray?) = Unit
        override fun onEndOfSpeech() = Unit
        override fun onError(error: Int) {
            recognizer?.destroy()
            recognizer = null
        }

        override fun onResults(results: Bundle) {
            handle(results, isFinal = true)
            recognizer?.destroy()
            recognizer = null
        }

        override fun onPartialResults(partialResults: Bundle) {
            handle(partialResults, isFinal = false)
        }

        override fun onEvent(eventType: Int, params: Bundle?) = Unit
    }

    private fun handle(bundle: Bundle, isFinal: Boolean) {
        val texts = bundle.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION).orEmpty()
        val wakeHit = texts.firstOrNull { WakePhrases.containsWakePhrase(it) }
        val command = when {
            wakeHit != null -> WakePhrases.stripWakePhrase(wakeHit)
            isFinal -> texts.firstOrNull { it.isNotBlank() }?.trim().orEmpty()
            else -> return
        }
        if (command.isNotBlank()) {
            onCommand?.invoke(command)
        }
    }

    companion object {
        const val VADT_RMS_THRESHOLD = 300.0
    }
}
