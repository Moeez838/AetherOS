package com.aetheros.shell.model

data class ChatMessage(
    val id: String,
    val threadId: String,
    val role: Role,
    val content: String,
    val createdAtEpochMs: Long
) {
    enum class Role { USER, ASSISTANT, SYSTEM, TOOL }
}

data class MemoryItem(
    val id: String,
    val category: String,
    val key: String,
    val value: String,
    val createdAtEpochMs: Long,
    val updatedAtEpochMs: Long
)

data class Voiceprint(
    val ownerId: String,
    val embeddingCsv: String,
    val enrolledAtEpochMs: Long,
    val utteranceCount: Int
)

data class CommandRecord(
    val id: String,
    val transcript: String,
    val outcome: String,
    val createdAtEpochMs: Long
)

data class ResearchReport(
    val id: String,
    val query: String,
    val executiveSummary: String,
    val findings: List<String>,
    val sources: List<SourceRef>,
    val followUps: List<String>,
    val createdAtEpochMs: Long
)

data class SourceRef(
    val title: String,
    val url: String,
    val snippet: String
)

data class AutomationRule(
    val id: String,
    val name: String,
    val trigger: String,
    val action: String,
    val enabled: Boolean
)

data class GeneratedAsset(
    val id: String,
    val kind: Kind,
    val prompt: String,
    val localPath: String,
    val createdAtEpochMs: Long
) {
    enum class Kind { IMAGE, VIDEO }
}

data class OwnerProfile(
    val ownerId: String,
    val displayName: String,
    val enrolled: Boolean,
    val speakerGateEnabled: Boolean,
    val shellLocked: Boolean
)

data class AiProviderConfig(
    val llmBaseUrl: String,
    val llmModel: String,
    val ttsProvider: TtsProvider,
    val ttsVoiceId: String,
    val imageProvider: String
) {
    enum class TtsProvider { ANDROID, OPENAI, ELEVENLABS }
}

data class PlannedTask(
    val intent: IntentKind,
    val raw: String,
    val slots: Map<String, String>
)

enum class IntentKind {
    OPEN_APP,
    SET_ALARM,
    SUMMARIZE_NOTIFICATIONS,
    SUMMARIZE_CLIPBOARD,
    RESEARCH,
    GENERATE_IMAGE,
    GENERATE_VIDEO,
    CREATE_REMINDER,
    ORGANIZE_DOWNLOADS,
    FIND_PHOTOS,
    SUMMARIZE_PDF,
    CLEAN_STORAGE,
    UI_ACTION,
    WEB_SEARCH,
    CALL_CONTACT,
    SET_VOLUME,
    SET_RINGER_MODE,
    PLAY_YOUTUBE,
    SKIP_AD,
    SEND_MESSAGE,
    SAVE_HOME_LOCATION,
    SET_LOCATION_REMINDER,
    EDIT_PHOTO,
    UNKNOWN,
    BLOCKED
}
