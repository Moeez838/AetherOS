package com.aetheros.shell.data.db

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "messages")
data class MessageEntity(
    @PrimaryKey val id: String,
    val threadId: String,
    val role: String,
    val content: String,
    val createdAtEpochMs: Long
)

@Entity(tableName = "memories")
data class MemoryEntity(
    @PrimaryKey val id: String,
    val category: String,
    val key: String,
    val value: String,
    val createdAtEpochMs: Long,
    val updatedAtEpochMs: Long
)

@Entity(tableName = "commands")
data class CommandEntity(
    @PrimaryKey val id: String,
    val transcript: String,
    val outcome: String,
    val createdAtEpochMs: Long
)

@Entity(tableName = "voiceprints")
data class VoiceprintEntity(
    @PrimaryKey val ownerId: String,
    val embeddingCsv: String,
    val enrolledAtEpochMs: Long,
    val utteranceCount: Int
)

@Entity(tableName = "research")
data class ResearchEntity(
    @PrimaryKey val id: String,
    val query: String,
    val reportJson: String,
    val createdAtEpochMs: Long
)

@Entity(tableName = "automations")
data class AutomationEntity(
    @PrimaryKey val id: String,
    val name: String,
    val trigger: String,
    val action: String,
    val enabled: Boolean
)

@Entity(tableName = "assets")
data class AssetEntity(
    @PrimaryKey val id: String,
    val kind: String,
    val prompt: String,
    val localPath: String,
    val createdAtEpochMs: Long
)

@Entity(tableName = "notifications_cache")
data class NotificationEntity(
    @PrimaryKey val id: String,
    val packageName: String,
    val title: String,
    val text: String,
    val postedAtEpochMs: Long
)
