package com.aetheros.shell.data.db

import androidx.room.Database
import androidx.room.RoomDatabase

@Database(
    entities = [
        MessageEntity::class,
        MemoryEntity::class,
        CommandEntity::class,
        VoiceprintEntity::class,
        ResearchEntity::class,
        AutomationEntity::class,
        AssetEntity::class,
        NotificationEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class AetherDatabase : RoomDatabase() {
    abstract fun messages(): MessageDao
    abstract fun memories(): MemoryDao
    abstract fun commands(): CommandDao
    abstract fun voiceprints(): VoiceprintDao
    abstract fun research(): ResearchDao
    abstract fun automations(): AutomationDao
    abstract fun assets(): AssetDao
    abstract fun notifications(): NotificationDao
}
