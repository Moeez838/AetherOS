package com.aetheros.shell.ai.orchestrator

import com.aetheros.shell.common.assist.AccessibilityBridge
import com.aetheros.shell.ai.planning.IntentParser
import com.aetheros.shell.ai.ports.AccessibilityPort
import com.aetheros.shell.ai.ports.FilePort
import com.aetheros.shell.ai.ports.MediaPort
import com.aetheros.shell.ai.ports.ResearchPort
import android.media.AudioManager
import com.aetheros.shell.ai.tools.OpenAppTool
import com.aetheros.shell.ai.tools.SetAlarmTool
import com.aetheros.shell.ai.tools.CallContactTool
import com.aetheros.shell.ai.tools.NotificationSummaryTool
import com.aetheros.shell.ai.tools.ClipboardSummaryTool
import com.aetheros.shell.ai.tools.WebSearchTool
import com.aetheros.shell.ai.tools.SetVolumeTool
import com.aetheros.shell.ai.tools.SetRingerModeTool
import com.aetheros.shell.ai.tools.PlayYouTubeTool
import com.aetheros.shell.ai.tools.SkipAdTool
import com.aetheros.shell.ai.tools.SendMessageTool
import com.aetheros.shell.common.Outcome
import com.aetheros.shell.common.safety.SafetyPolicy
import com.aetheros.shell.common.safety.SafetyVerdict
import com.aetheros.shell.data.repo.CommandLogRepository
import com.aetheros.shell.data.repo.ConversationRepository
import com.aetheros.shell.model.ChatMessage
import com.aetheros.shell.model.IntentKind
import com.aetheros.shell.network.llm.OptionalLlmClient
import com.aetheros.shell.security.audit.AuditLogger
import com.aetheros.shell.security.auth.OwnerAuthManager
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AiOrchestrator @Inject constructor(
    private val parser: IntentParser,
    private val ownerAuthManager: OwnerAuthManager,
    private val auditLogger: AuditLogger,
    private val conversationRepository: ConversationRepository,
    private val commandLogRepository: CommandLogRepository,
    private val openAppTool: OpenAppTool,
    private val setAlarmTool: SetAlarmTool,
    private val callContactTool: CallContactTool,
    private val setVolumeTool: SetVolumeTool,
    private val setRingerModeTool: SetRingerModeTool,
    private val playYouTubeTool: PlayYouTubeTool,
    private val skipAdTool: SkipAdTool,
    private val sendMessageTool: SendMessageTool,
    private val notificationSummaryTool: NotificationSummaryTool,
    private val clipboardSummaryTool: ClipboardSummaryTool,
    private val webSearchTool: WebSearchTool,
    private val researchPort: ResearchPort,
    private val mediaPort: MediaPort,
    private val filePort: FilePort,
    private val optionalLlmClient: OptionalLlmClient
) {
    suspend fun handle(threadId: String, utterance: String): String {
        if (!ownerAuthManager.isSessionUnlocked()) {
            return "Shell is locked. Authenticate as the owner to continue."
        }
        val safety = SafetyPolicy.inspect(utterance)
        if (safety is SafetyVerdict.Blocked) {
            auditLogger.record("safety_block", safety.reason)
            ownerAuthManager.lockShell(safety.reason)
            return safety.reason + " The shell is locked until the owner PIN is entered."
        }
        conversationRepository.append(threadId, ChatMessage.Role.USER, utterance)
        val plan = parser.parse(utterance)
        val result = when (plan.intent) {
            IntentKind.OPEN_APP -> openAppTool.execute(plan)
            IntentKind.SET_ALARM -> setAlarmTool.execute(plan)
            IntentKind.CALL_CONTACT -> callContactTool.execute(plan)
            IntentKind.SET_VOLUME -> setVolumeTool.execute(plan)
            IntentKind.SET_RINGER_MODE -> setRingerModeTool.execute(plan)
            IntentKind.PLAY_YOUTUBE -> playYouTubeTool.execute(plan)
            IntentKind.SKIP_AD -> skipAdTool.execute(plan)
            IntentKind.SEND_MESSAGE -> sendMessageTool.execute(plan)
            IntentKind.SAVE_HOME_LOCATION -> filePort.saveHomeLocation(plan.slots["address"] ?: "")
            IntentKind.SET_LOCATION_REMINDER -> filePort.setLocationReminder(plan.slots["task"] ?: utterance)
            IntentKind.EDIT_PHOTO -> filePort.editPhoto(plan.slots["query"] ?: utterance)
            IntentKind.SUMMARIZE_NOTIFICATIONS -> notificationSummaryTool.execute(plan)
            IntentKind.SUMMARIZE_CLIPBOARD -> clipboardSummaryTool.execute(plan)
            IntentKind.WEB_SEARCH -> webSearchTool.execute(plan)
            IntentKind.CREATE_REMINDER -> setAlarmTool.execute(plan)
            IntentKind.RESEARCH -> researchPort.run(plan.slots["query"] ?: utterance)
            IntentKind.GENERATE_IMAGE -> mediaPort.generateImage(plan.slots["prompt"] ?: utterance)
            IntentKind.GENERATE_VIDEO -> mediaPort.generateVideo(plan.slots["prompt"] ?: utterance)
            IntentKind.ORGANIZE_DOWNLOADS -> filePort.organizeDownloads()
            IntentKind.FIND_PHOTOS -> filePort.findPhotos(plan.slots["query"] ?: utterance)
            IntentKind.SUMMARIZE_PDF -> filePort.summarizePdf(plan.slots["query"] ?: utterance)
            IntentKind.CLEAN_STORAGE -> filePort.cleanStorage()
            IntentKind.UI_ACTION -> {
                val action = plan.slots["action"] ?: "click"
                val target = plan.slots["target"] ?: utterance
                val text = plan.slots["text"] ?: target
                if (!AccessibilityBridge.isServiceEnabled) {
                    Outcome.Err("AetherOS Accessibility Service is not enabled. Turn it on in Android Settings > Accessibility to run UI actions.")
                } else {
                    when (action) {
                        "scroll" -> AccessibilityBridge.scrollForward()
                        "type" -> AccessibilityBridge.inputText(text)
                        else -> AccessibilityBridge.clickNodeByText(target)
                    }
                }
            }
            IntentKind.BLOCKED -> Outcome.Err(plan.slots["reason"] ?: "Blocked")
            IntentKind.UNKNOWN -> fallback(utterance)
        }
        val text = when (result) {
            is Outcome.Ok -> result.value
            is Outcome.Err -> result.message
        }
        conversationRepository.append(threadId, ChatMessage.Role.ASSISTANT, text)
        commandLogRepository.record(utterance, text)
        return text
    }

    private suspend fun fallback(utterance: String): Outcome<String> {
        if (optionalLlmClient.isConfigured()) {
            return optionalLlmClient.complete(SYSTEM_PROMPT, utterance)
        }
        return Outcome.Ok(
            "I understood \"$utterance\" but have no local tool for it yet. " +
                "Try: open <app>, set an alarm, research <topic>, summarize notifications, or add an LLM key in Settings."
        )
    }

    companion object {
        const val DEFAULT_THREAD = "default"
        private const val SYSTEM_PROMPT =
            "You are AetherOS, an on-device Android companion. Do not produce adult content. " +
                "Medical and financial answers are informational only. Prefer short, actionable replies."
    }
}
