package com.aetheros.shell.runtime.session

import com.aetheros.shell.ai.orchestrator.AiOrchestrator
import com.aetheros.shell.runtime.speaker.SpeakerVerifier
import com.aetheros.shell.runtime.tts.SpeechPlayback
import com.aetheros.shell.runtime.wake.WakeWordController
import com.aetheros.shell.security.audit.AuditLogger
import com.aetheros.shell.security.auth.OwnerAuthManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class VoiceSessionManager @Inject constructor(
    private val wakeWordController: WakeWordController,
    private val speakerVerifier: SpeakerVerifier,
    private val orchestrator: AiOrchestrator,
    private val speechPlayback: SpeechPlayback,
    private val ownerAuthManager: OwnerAuthManager,
    private val auditLogger: AuditLogger
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    fun start() {
        wakeWordController.start { command ->
            scope.launch { onWake(command) }
        }
    }

    fun stop() {
        wakeWordController.stop()
        speechPlayback.release()
    }

    private suspend fun onWake(command: String) {
        if (!ownerAuthManager.profile().enrolled) {
            speechPlayback.speak("Owner setup is required before voice commands are accepted.")
            return
        }
        val authorized = runCatching { speakerVerifier.matchesAuthorizedOwner() }.getOrDefault(false)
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
}
