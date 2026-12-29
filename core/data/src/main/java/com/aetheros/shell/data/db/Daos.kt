package com.aetheros.shell.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface MessageDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: MessageEntity)

    @Query("SELECT * FROM messages WHERE threadId = :threadId ORDER BY createdAtEpochMs ASC")
    fun observeThread(threadId: String): Flow<List<MessageEntity>>

    @Query("SELECT * FROM messages ORDER BY createdAtEpochMs DESC LIMIT :limit")
    suspend fun recent(limit: Int): List<MessageEntity>

    @Query("DELETE FROM messages WHERE threadId != 'pinned' AND createdAtEpochMs < :cutoffEpochMs")
    suspend fun deleteUnpinnedOlderThan(cutoffEpochMs: Long): Int

    @Query("DELETE FROM messages")
    suspend fun clear()
}

@Dao
interface MemoryDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: MemoryEntity)

    @Query("SELECT * FROM memories ORDER BY updatedAtEpochMs DESC")
    fun observeAll(): Flow<List<MemoryEntity>>

    @Query("DELETE FROM memories WHERE id = :id")
    suspend fun delete(id: String)

    @Query("DELETE FROM memories")
    suspend fun clear()
}

@Dao
interface CommandDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: CommandEntity)

    @Query("SELECT * FROM commands ORDER BY createdAtEpochMs DESC LIMIT :limit")
    fun observeRecent(limit: Int): Flow<List<CommandEntity>>

    @Query("DELETE FROM commands")
    suspend fun clear()
}

@Dao
interface VoiceprintDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: VoiceprintEntity)

    @Query("SELECT * FROM voiceprints WHERE ownerId = :ownerId LIMIT 1")
    suspend fun get(ownerId: String): VoiceprintEntity?

    @Query("DELETE FROM voiceprints")
    suspend fun clear()
}

@Dao
interface ResearchDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: ResearchEntity)

    @Query("SELECT * FROM research ORDER BY createdAtEpochMs DESC")
    fun observeAll(): Flow<List<ResearchEntity>>

    @Query("DELETE FROM research")
    suspend fun clear()
}

@Dao
interface AutomationDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: AutomationEntity)

    @Query("SELECT * FROM automations")
    fun observeAll(): Flow<List<AutomationEntity>>

    @Query("SELECT * FROM automations WHERE enabled = 1")
    suspend fun enabled(): List<AutomationEntity>
}

@Dao
interface AssetDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: AssetEntity)

    @Query("SELECT * FROM assets ORDER BY createdAtEpochMs DESC")
    fun observeAll(): Flow<List<AssetEntity>>
}

@Dao
interface NotificationDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: NotificationEntity)

    @Query("SELECT * FROM notifications_cache ORDER BY postedAtEpochMs DESC LIMIT :limit")
    suspend fun recent(limit: Int): List<NotificationEntity>

    @Query("DELETE FROM notifications_cache")
    suspend fun clear()
}
