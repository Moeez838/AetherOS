package com.aetheros.shell.data.repo

import com.aetheros.shell.data.db.AetherDatabase
import com.aetheros.shell.data.db.AssetEntity
import com.aetheros.shell.data.db.AutomationEntity
import com.aetheros.shell.data.db.CommandEntity
import com.aetheros.shell.data.db.MemoryEntity
import com.aetheros.shell.data.db.MessageEntity
import com.aetheros.shell.data.db.NotificationEntity
import com.aetheros.shell.data.db.ResearchEntity
import com.aetheros.shell.data.db.VoiceprintEntity
import com.aetheros.shell.model.ChatMessage
import com.aetheros.shell.model.CommandRecord
import com.aetheros.shell.model.MemoryItem
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ConversationRepository @Inject constructor(db: AetherDatabase) {
    private val dao = db.messages()

    fun observe(threadId: String): Flow<List<ChatMessage>> = dao.observeThread(threadId).map { rows ->
        rows.map {
            ChatMessage(
                id = it.id,
                threadId = it.threadId,
                role = ChatMessage.Role.valueOf(it.role),
                content = it.content,
                createdAtEpochMs = it.createdAtEpochMs
            )
        }
    }

    suspend fun append(threadId: String, role: ChatMessage.Role, content: String) {
        dao.upsert(
            MessageEntity(
                id = UUID.randomUUID().toString(),
                threadId = threadId,
                role = role.name,
                content = content,
                createdAtEpochMs = System.currentTimeMillis()
            )
        )
    }

    suspend fun exportAll(): String = dao.recent(10_000).joinToString("\n") {
        "${it.createdAtEpochMs}\t${it.role}\t${it.content}"
    }

    suspend fun pruneOldUnpinned(maxAgeMs: Long = RETENTION_PERIOD_MS): Int {
        val cutoff = System.currentTimeMillis() - maxAgeMs
        return dao.deleteUnpinnedOlderThan(cutoff)
    }

    suspend fun deleteAll() = dao.clear()

    companion object {
        const val RETENTION_PERIOD_MS = 24 * 60 * 60 * 1000L
    }
}

@Singleton
class MemoryRepository @Inject constructor(db: AetherDatabase) {
    private val dao = db.memories()

    fun observe(): Flow<List<MemoryItem>> = dao.observeAll().map { rows ->
        rows.map {
            MemoryItem(it.id, it.category, it.key, it.value, it.createdAtEpochMs, it.updatedAtEpochMs)
        }
    }

    suspend fun upsert(category: String, key: String, value: String, id: String = UUID.randomUUID().toString()) {
        val now = System.currentTimeMillis()
        dao.upsert(MemoryEntity(id, category, key, value, now, now))
    }

    suspend fun delete(id: String) = dao.delete(id)

    suspend fun deleteAll() = dao.clear()
}

@Singleton
class CommandLogRepository @Inject constructor(db: AetherDatabase) {
    private val dao = db.commands()

    fun observe(): Flow<List<CommandRecord>> = dao.observeRecent(200).map { rows ->
        rows.map { CommandRecord(it.id, it.transcript, it.outcome, it.createdAtEpochMs) }
    }

    suspend fun record(transcript: String, outcome: String) {
        dao.upsert(
            CommandEntity(UUID.randomUUID().toString(), transcript, outcome, System.currentTimeMillis())
        )
    }

    suspend fun deleteAll() = dao.clear()
}

@Singleton
class VoiceprintRepository @Inject constructor(db: AetherDatabase) {
    private val dao = db.voiceprints()

    suspend fun save(ownerId: String, embeddingCsv: String, utteranceCount: Int) {
        dao.upsert(VoiceprintEntity(ownerId, embeddingCsv, System.currentTimeMillis(), utteranceCount))
    }

    suspend fun get(ownerId: String): VoiceprintEntity? = dao.get(ownerId)

    suspend fun deleteAll() = dao.clear()
}

@Singleton
class ResearchRepository @Inject constructor(db: AetherDatabase) {
    private val dao = db.research()
    fun observe() = dao.observeAll()
    suspend fun save(id: String, query: String, json: String) {
        dao.upsert(ResearchEntity(id, query, json, System.currentTimeMillis()))
    }
    suspend fun deleteAll() = dao.clear()
}

@Singleton
class AutomationRepository @Inject constructor(db: AetherDatabase) {
    private val dao = db.automations()
    fun observe() = dao.observeAll()
    suspend fun upsert(entity: AutomationEntity) = dao.upsert(entity)
    suspend fun enabled() = dao.enabled()
}

@Singleton
class AssetRepository @Inject constructor(db: AetherDatabase) {
    private val dao = db.assets()
    fun observe() = dao.observeAll()
    suspend fun save(entity: AssetEntity) = dao.upsert(entity)
}

@Singleton
class NotificationRepository @Inject constructor(db: AetherDatabase) {
    private val dao = db.notifications()
    suspend fun save(entity: NotificationEntity) = dao.upsert(entity)
    suspend fun recent(limit: Int = 50) = dao.recent(limit)
    suspend fun deleteAll() = dao.clear()
}
