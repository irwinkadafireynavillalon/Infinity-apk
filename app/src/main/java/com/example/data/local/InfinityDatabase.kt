package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        ChatSessionEntity::class,
        ChatMessageEntity::class,
        AssistantMemoryEntity::class,
        AssistantRuleEntity::class,
        AssistantSkillEntity::class,
        BrowserBookmarkEntity::class,
        BrowserHistoryEntity::class,
        BrowserDownloadEntity::class,
        BrowserSitePermissionEntity::class,
        StudioProjectEntity::class,
        StudioFileEntity::class,
        StudioSnapshotEntity::class,
        SavedSchematicTemplateEntity::class,
        StudioEventHistoryEntity::class,
        AppAutomationRuleEntity::class,
        ServerConnectorEntity::class,
        WorkshopToolEntity::class,
        WorkshopVaultItemEntity::class,
        WorkshopServiceLogEntity::class,
        SystemAuditLogEntity::class
    ],
    version = 6,
    exportSchema = false
)
abstract class InfinityDatabase : RoomDatabase() {
    abstract fun infinityDao(): InfinityDao

    companion object {
        @Volatile
        private var INSTANCE: InfinityDatabase? = null

        fun getInstance(context: Context): InfinityDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    InfinityDatabase::class.java,
                    "infinity_aos.db"
                )
                    .fallbackToDestructiveMigration(dropAllTables = true)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
