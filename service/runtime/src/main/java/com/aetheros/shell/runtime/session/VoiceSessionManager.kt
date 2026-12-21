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

    fun start() {
        pcmRecorder.startBuffering()
        wakeWordController.start { command ->
            if (!processingWake.compareAndSet(false, true)) return@start
            // Snapshot the rolling ring buffer synchronously while the spoken
            // wake phrase/command is still the most recent audio.
            val capturedAudio = pcmRecorder.snapshotRecent(VERIFY_WINDOW_MS)
            scope.launch {
                try {
                    onWake(command, capturedAudio)
                } finally {
                    pcmRecorder.clearBuffer()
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

    private suspend fun onWake(command: String, capturedAudio: ShortArray?) {
        if (!ownerAuthManager.profile().enrolled) {
            speechPlayback.speak("Owner setup is required before voice commands are accepted.")
            return
        }
        val authorized = runCatching {
            speakerVerifier.matchesAuthorizedOwner(capturedAudio)
        }.getOrDefault(false)
        if (!authorized) {
            auditLogger.record("speaker_reject", "Voiceprint mismatch")
            speechPlayback.speak("Voice not recognized. Command ignored.")
            return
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
