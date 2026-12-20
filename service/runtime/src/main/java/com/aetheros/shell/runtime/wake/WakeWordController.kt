package com.aetheros.shell.runtime.wake

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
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
    private var running = false
    private var onCommand: ((String) -> Unit)? = null

    fun start(onCommand: (String) -> Unit) {
        this.onCommand = onCommand
        running = true
        main.post { bind() }
    }

    fun stop() {
        running = false
        main.post {
            recognizer?.destroy()
            recognizer = null
        }
    }

    private fun bind() {
        if (!running) return
        if (!SpeechRecognizer.isRecognitionAvailable(context)) return
        recognizer?.destroy()
        recognizer = SpeechRecognizer.createSpeechRecognizer(context).also { engine ->
            engine.setRecognitionListener(listener)
            engine.startListening(intent())
        }
    }

    private fun restart(delayMs: Long = 400) {
        if (!running) return
        main.postDelayed({ bind() }, delayMs)
    }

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
            restart()
        }

        override fun onResults(results: Bundle) {
            handle(results)
            restart()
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
}
