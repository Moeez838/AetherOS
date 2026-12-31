package com.aetheros.shell.feature.shell.vm

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.aetheros.shell.ai.orchestrator.AiOrchestrator
import com.aetheros.shell.data.repo.ConversationRepository
import com.aetheros.shell.data.repo.MemoryRepository
import com.aetheros.shell.data.repo.NotificationRepository
import com.aetheros.shell.data.repo.VoiceprintRepository
import com.aetheros.shell.feature.automation.AutomationEngine
import com.aetheros.shell.model.MemoryItem
import com.aetheros.shell.runtime.AetherPersistentService
import com.aetheros.shell.runtime.session.VoiceSessionManager
import com.aetheros.shell.runtime.speaker.SpeakerVerifier
import com.aetheros.shell.runtime.wake.VoskModelManager
import com.aetheros.shell.runtime.wake.WakeWordController
import com.aetheros.shell.security.auth.OwnerAuthManager
import com.aetheros.shell.security.knox.KnoxSecurityGateway
import com.aetheros.shell.security.prefs.SecurePreferences
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

enum class ShellTab(val label: String) {
    HOME("Home"),
    COMMAND("Command"),
    MEMORY("Memory"),
    PRIVACY("Privacy"),
    SETTINGS("Settings")
}

data class InstalledApp(val label: String, val packageName: String)

data class ShellUiState(
    val ownerEnrolled: Boolean = false,
    val ownerName: String = "",
    val locked: Boolean = false,
    val tab: ShellTab = ShellTab.HOME,
    val apps: List<InstalledApp> = emptyList(),
    val transcript: List<String> = emptyList(),
    val memories: List<MemoryItem> = emptyList(),
    val knoxNotes: String = "",
    val exportPreview: String = "",
    val llmKeyMasked: String = "",
    val ttsProvider: String = "ANDROID",
    val statusMessage: String = ""
)

@HiltViewModel
class LauncherViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val ownerAuthManager: OwnerAuthManager,
    private val orchestrator: AiOrchestrator,
    private val memoryRepository: MemoryRepository,
    private val conversationRepository: ConversationRepository,
    private val voiceprintRepository: VoiceprintRepository,
    private val notificationRepository: NotificationRepository,
    private val speakerVerifier: SpeakerVerifier,
    private val wakeWordController: WakeWordController,
    private val voiceSessionManager: VoiceSessionManager,
    private val voskModelManager: VoskModelManager,
    private val knoxSecurityGateway: KnoxSecurityGateway,
    private val securePreferences: SecurePreferences,
    private val automationEngine: AutomationEngine
) : ViewModel() {

    private val _state = MutableStateFlow(ShellUiState())
    val state: StateFlow<ShellUiState> = _state

    init {
        refreshOwner()
        loadApps()
        automationEngine.start()
        viewModelScope.launch { automationEngine.seedDefaults() }
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
            AetherPersistentService.start(context)
        }
        viewModelScope.launch {
            memoryRepository.observe().collect { items ->
                _state.update { it.copy(memories = items) }
            }
        }
        viewModelScope.launch {
            voskModelManager.status.collect { status ->
                if (status.isNotBlank()) {
                    _state.update { it.copy(statusMessage = status) }
                }
            }
        }
        viewModelScope.launch {
            wakeWordController.liveSpeech.collect { speech ->
                if (speech.isNotBlank()) {
                    _state.update { it.copy(statusMessage = "Heard: $speech") }
                }
            }
        }
    }

    fun selectTab(tab: ShellTab) = _state.update { it.copy(tab = tab) }

    fun enrollOwner(name: String, pin: String) {
        runCatching { ownerAuthManager.enroll(name, pin) }
            .onSuccess { refreshOwner() }
            .onFailure { err -> _state.update { it.copy(statusMessage = err.message.orEmpty()) } }
    }

    fun unlock(pin: String) {
        val ok = ownerAuthManager.unlockWithPin(pin)
        _state.update { it.copy(locked = !ok, statusMessage = if (ok) "" else "PIN rejected") }
    }

    fun lockNow() {
        ownerAuthManager.lockShell("Owner initiated lock")
        refreshOwner()
    }

    fun submitCommand(text: String) {
        if (text.isBlank()) return
        viewModelScope.launch {
            val reply = orchestrator.handle(AiOrchestrator.DEFAULT_THREAD, text)
            _state.update { it.copy(transcript = listOf("You: $text", "AetherOS: $reply") + it.transcript) }
            refreshOwner()
        }
    }

    fun launchApp(packageName: String) {
        val launch = context.packageManager.getLaunchIntentForPackage(packageName) ?: return
        launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(launch)
    }

    fun startCompanion() {
        AetherPersistentService.start(context)
        _state.update { it.copy(statusMessage = "Companion foreground service started.") }
    }

    fun addMemory(category: String, key: String, value: String) {
        viewModelScope.launch { memoryRepository.upsert(category, key, value) }
    }

    fun deleteMemory(id: String) {
        viewModelScope.launch { memoryRepository.delete(id) }
    }

    fun exportData() {
        viewModelScope.launch {
            val dump = conversationRepository.exportAll()
            _state.update { it.copy(exportPreview = dump.ifBlank { "(no conversations yet)" }) }
        }
    }

    fun wipeLocalData() {
        viewModelScope.launch {
            conversationRepository.deleteAll()
            memoryRepository.deleteAll()
            voiceprintRepository.deleteAll()
            notificationRepository.deleteAll()
            _state.update { it.copy(exportPreview = "", statusMessage = "Local AetherOS data deleted.") }
        }
    }

    fun saveKeys(llm: String, tts: String, voice: String, videoUrl: String) {
        if (llm.isNotBlank()) securePreferences.putString(SecurePreferences.KEY_LLM_API, llm.trim())
        if (tts.isNotBlank()) securePreferences.putString(SecurePreferences.KEY_TTS_API, tts.trim())
        if (voice.isNotBlank()) securePreferences.putString(SecurePreferences.KEY_TTS_VOICE, voice.trim())
        if (videoUrl.isNotBlank()) securePreferences.putString(SecurePreferences.KEY_VIDEO_URL, videoUrl.trim())
        _state.update { it.copy(statusMessage = "Keys stored in encrypted preferences.") }
    }

    fun setTtsProvider(name: String) {
        securePreferences.putString(SecurePreferences.KEY_TTS_PROVIDER, name)
        _state.update { it.copy(ttsProvider = name) }
    }

    fun startTapToSpeak() {
        _state.update { it.copy(statusMessage = "Listening...") }
        voiceSessionManager.listenOnce()
    }

    fun enrollVoice() {
        viewModelScope.launch {
            _state.update { it.copy(statusMessage = "Preparing microphone for voiceprint enrollment...") }
            wakeWordController.stop()
            delay(300L)
            runCatching { speakerVerifier.enroll() }
                .onSuccess {
                    ownerAuthManager.setSpeakerGate(true)
                    refreshOwner()
                    _state.update { it.copy(statusMessage = "Voiceprint enrolled and speaker gate enabled on-device.") }
                }
                .onFailure { err ->
                    val detail = err.message?.takeIf { it.isNotBlank() }
                        ?: "AudioRecord failed to initialize. Ensure microphone permission is granted and no other app is using the mic."
                    _state.update { it.copy(statusMessage = "Enrollment failed: $detail") }
                }
        }
    }

    private fun refreshOwner() {
        val profile = ownerAuthManager.profile()
        _state.update {
            it.copy(
                ownerEnrolled = profile.enrolled,
                ownerName = profile.displayName,
                locked = profile.shellLocked || (profile.enrolled && !ownerAuthManager.isSessionUnlocked()),
                knoxNotes = knoxSecurityGateway.status().notes,
                ttsProvider = securePreferences.getString(SecurePreferences.KEY_TTS_PROVIDER) ?: "ANDROID"
            )
        }
    }

    private fun loadApps() {
        val pm = context.packageManager
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val apps = pm.queryIntentActivities(intent, PackageManager.MATCH_ALL).map {
            InstalledApp(it.loadLabel(pm).toString(), it.activityInfo.packageName)
        }.sortedBy { it.label.lowercase() }
        _state.update { it.copy(apps = apps) }
    }
}
