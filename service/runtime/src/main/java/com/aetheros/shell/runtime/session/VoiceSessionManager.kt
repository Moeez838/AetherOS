package com.aetheros.shell.runtime.session

import com.aetheros.shell.ai.orchestrator.AiOrchestrator
import com.aetheros.shell.runtime.audio.PcmRecorder
import com.aetheros.shell.runtime.speaker.SpeakerVerifier
import com.aetheros.shell.runtime.tts.SpeechPlayback
import com.aetheros.shell.runtime.wake.WakeWordController
import com.aetheros.shell.security.audit.AuditLogger
import com.aetheros.shell.security.auth.OwnerAuthManager
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class VoiceSessionManager @Inject constructor(
    private val wakeWordController: WakeWordController,
    private val pcmRecorder: PcmRecorder,
    private val speakerVerifier: SpeakerVerifier,
    private val orchestrator: AiOrchestrator,
    private val speechPlayback: SpeechPlayback,
    private val ownerAuthManager: OwnerAuthManager,
    private val auditLogger: AuditLogger
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val processingWake = AtomicBoolean(false)

    /**
     * Triggers a single non-looping Tap-to-Speak listening session.
     * Avoids continuous background SpeechRecognizer restart loops.
     */
    fun listenOnce() {
        start()
    }

    fun start() {
        wakeWordController.start { command ->
            if (!processingWake.compareAndSet(false, true)) return@start
            // Release SpeechRecognizer before opening AudioRecord so the two
            // never contend for the microphone hardware simultaneously.
            wakeWordController.stop()
            scope.launch {
                try {
                    onWake(command)
                } finally {
                    processingWake.set(false)
                }
            }
        }
    }

    fun stop() {
        wakeWordController.stop()
        pcmRecorder.stopBuffering()
        speechPlayback.release()
    }

    private suspend fun onWake(command: String) {
        val profile = ownerAuthManager.profile()
        if (!profile.enrolled) {
            speechPlayback.speak("Owner setup is required before voice commands are accepted.")
            return
        }
        if (profile.speakerGateEnabled) {
            val capturedAudio = runCatching {
                pcmRecorder.capture(VERIFY_WINDOW_MS)
            }.getOrNull()
            val authorized = runCatching {
                speakerVerifier.matchesAuthorizedOwner(capturedAudio)
            }.getOrDefault(false)
            if (!authorized) {
                auditLogger.record("speaker_reject", "Voiceprint mismatch")
                speechPlayback.speak("Voice not recognized. Speaker verification rejected command.")
                return
            }
        }
        if (command.isBlank()) {
            speechPlayback.speak("Yes?")
            return
        }
        val reply = orchestrator.handle(AiOrchestrator.DEFAULT_THREAD, command)
        speechPlayback.speak(reply)
    }

    companion object {
        private const val VERIFY_WINDOW_MS = 2_000
    }
}
