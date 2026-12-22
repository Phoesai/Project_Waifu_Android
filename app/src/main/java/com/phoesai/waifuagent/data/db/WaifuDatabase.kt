package com.phoesai.waifuagent.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        MemoryRecordEntity::class,
        ConversationEntity::class,
        MessageEntity::class,
        TaskEntity::class,
        SubtaskEntity::class,
        ReminderEntity::class,
        KnowledgeObjectEntity::class,
        DecisionLogEntity::class,
        ActionProposalEntity::class,
        MasterProfileEntity::class,
    ],
    version = 1,
    exportSchema = true,
)
abstract class WaifuDatabase : RoomDatabase() {
    abstract fun memoryDao(): MemoryDao
    abstract fun conversationDao(): ConversationDao
    abstract fun messageDao(): MessageDao
    abstract fun taskDao(): TaskDao
    abstract fun subtaskDao(): SubtaskDao
    abstract fun reminderDao(): ReminderDao
    abstract fun knowledgeDao(): KnowledgeDao
    abstract fun decisionLogDao(): DecisionLogDao
    abstract fun actionProposalDao(): ActionProposalDao
    abstract fun masterProfileDao(): MasterProfileDao
    abstract fun syncStatsDao(): SyncStatsDao

    companion object {
        private const val DB_NAME = "waifu_local.db"

        @Volatile
        private var INSTANCE: WaifuDatabase? = null

        fun getInstance(context: Context): WaifuDatabase =
            INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    WaifuDatabase::class.java,
                    DB_NAME,
                ).build().also { INSTANCE = it }
            }
    }
}
