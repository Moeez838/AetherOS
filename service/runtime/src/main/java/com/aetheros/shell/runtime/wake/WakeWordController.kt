package com.aetheros.shell.runtime.wake

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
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

@Singleton
class WakeWordController @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val main = Handler(Looper.getMainLooper())
    private var recognizer: SpeechRecognizer? = null
    @Volatile private var running = false
    @Volatile private var paused = false
    private var onCommand: ((String) -> Unit)? = null
    private val bindRunnable = Runnable { bind() }

    fun start(onCommand: (String) -> Unit) {
        this.onCommand = onCommand
        running = true
        paused = false
        main.removeCallbacks(bindRunnable)
        main.post(bindRunnable)
    }

    fun pause() {
        paused = true
        main.removeCallbacks(bindRunnable)
        main.post {
            recognizer?.destroy()
            recognizer = null
        }
    }

    fun resume() {
        if (!running) return
        paused = false
        main.removeCallbacks(bindRunnable)
        main.post(bindRunnable)
    }

    fun stop() {
        running = false
        paused = false
        main.removeCallbacks(bindRunnable)
        main.post {
            recognizer?.destroy()
            recognizer = null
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

    private fun restart(delayMs: Long = RESTART_DELAY_MS) {
        if (!running || paused) return
        main.removeCallbacks(bindRunnable)
        main.postDelayed(bindRunnable, delayMs)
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
            if (error == SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS ||
                !hasRecordPermission() ||
                !SpeechRecognizer.isRecognitionAvailable(context)
            ) {
                running = false
                main.removeCallbacks(bindRunnable)
                recognizer?.destroy()
                recognizer = null
                return
            }
            restart(ERROR_BACKOFF_MS)
        }

        override fun onResults(results: Bundle) {
            handle(results)
            restart(RESTART_DELAY_MS)
        }

        override fun onPartialResults(partialResults: Bundle) {
            handle(partialResults)
        }

        override fun onEvent(eventType: Int, params: Bundle?) = Unit
    }

    private fun handle(bundle: Bundle) {
        val texts = bundle.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION).orEmpty()
        val hit = texts.firstOrNull { WakePhrases.containsWakePhrase(it) } ?: return
        val command = WakePhrases.stripWakePhrase(hit)
        if (command.isNotBlank()) {
            onCommand?.invoke(command)
        } else {
            onCommand?.invoke("")
        }
    }

    companion object {
        const val RESTART_DELAY_MS = 400L
        const val ERROR_BACKOFF_MS = 2_500L
    }
}
