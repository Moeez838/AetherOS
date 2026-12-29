package com.aetheros.shell.runtime.wake

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioManager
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
    private val audioManager by lazy {
        context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    }
    private var recognizer: SpeechRecognizer? = null
    @Volatile private var running = false
    @Volatile private var paused = false
    @Volatile private var chimeMuted = false
    private var onCommand: ((String) -> Unit)? = null
    private val bindRunnable = Runnable { bind() }
    private val unmuteRunnable = Runnable { unmuteNotificationChime() }

    /**
     * Starts a single non-looping SpeechRecognizer session (Tap-to-Speak).
     * Does not auto-restart on completion or error to avoid Android system beep loops.
     */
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
            unmuteNotificationChime()
            recognizer?.destroy()
            recognizer = null
        }
    }

    fun resume() {
        // Single-session mode: do not auto-restart in the background.
        paused = false
    }

    fun stop() {
        running = false
        paused = false
        main.removeCallbacks(bindRunnable)
        main.removeCallbacks(unmuteRunnable)
        main.post {
            unmuteNotificationChime()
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
        muteNotificationChime()
        recognizer = SpeechRecognizer.createSpeechRecognizer(context).also { engine ->
            engine.setRecognitionListener(listener)
            engine.startListening(intent())
        }
        main.removeCallbacks(unmuteRunnable)
        main.postDelayed(unmuteRunnable, CHIME_MUTE_DURATION_MS)
    }

    private fun muteNotificationChime() {
        if (chimeMuted) return
        runCatching {
            audioManager?.adjustStreamVolume(
                AudioManager.STREAM_NOTIFICATION,
                AudioManager.ADJUST_MUTE,
                0
            )
            chimeMuted = true
        }
    }

    private fun unmuteNotificationChime() {
        if (!chimeMuted) return
        runCatching {
            audioManager?.adjustStreamVolume(
                AudioManager.STREAM_NOTIFICATION,
                AudioManager.ADJUST_UNMUTE,
                0
            )
        }
        chimeMuted = false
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
            running = false
            main.removeCallbacks(bindRunnable)
            main.removeCallbacks(unmuteRunnable)
            unmuteNotificationChime()
            recognizer?.destroy()
            recognizer = null
        }

        override fun onResults(results: Bundle) {
            running = false
            main.removeCallbacks(unmuteRunnable)
            unmuteNotificationChime()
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
        onCommand?.invoke(command)
    }

    companion object {
        const val CHIME_MUTE_DURATION_MS = 600L
    }
}
