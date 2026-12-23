package com.phoesai.waifuagent.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface MemoryDao {
    @Query(
        """
        SELECT * FROM memory_records
        WHERE deleted_at IS NULL
          AND (:level IS NULL OR level = :level)
          AND (:query = '' OR title LIKE '%' || :query || '%' OR content LIKE '%' || :query || '%' OR tags LIKE '%' || :query || '%')
        ORDER BY level ASC, importance DESC, updated_at DESC
        """,
    )
    fun observeMemories(level: Int?, query: String): Flow<List<MemoryRecordEntity>>

    @Query("SELECT * FROM memory_records WHERE deleted_at IS NULL ORDER BY level ASC, importance DESC, updated_at DESC")
    suspend fun getAllActive(): List<MemoryRecordEntity>

    @Query("SELECT * FROM memory_records WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): MemoryRecordEntity?

    @Query("SELECT COUNT(*) FROM memory_records WHERE level = 0 AND deleted_at IS NULL")
    suspend fun countLevelZero(): Int

    @Query("SELECT COUNT(*) FROM memory_records WHERE level != 0 AND deleted_at IS NULL")
    suspend fun countActiveNonZero(): Int

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(record: MemoryRecordEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIgnore(records: List<MemoryRecordEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertFromRemote(record: MemoryRecordEntity)

    @Update
    suspend fun update(record: MemoryRecordEntity)

    @Query(
        """
        UPDATE memory_records
        SET deleted_at = :deletedAt, updated_at = :deletedAt, sync_state = :syncState
        WHERE id = :id AND level != 0
        """,
    )
    suspend fun softDeleteNonZero(id: String, deletedAt: String, syncState: String = SYNC_PENDING): Int

    /** Everything except the level 0 invariants. */
    @Query(
        """
        UPDATE memory_records
        SET deleted_at = :deletedAt, updated_at = :deletedAt, sync_state = 'PENDING'
        WHERE level != 0 AND deleted_at IS NULL
        """,
    )
    suspend fun softDeleteAllNonZero(deletedAt: String): Int

    @Query(
        """
        UPDATE memory_records
        SET access_count = access_count + 1, last_accessed_at = :accessedAt
        WHERE id IN (:ids)
        """,
    )
    suspend fun recordAccess(ids: List<String>, accessedAt: String)

    @Query("SELECT * FROM memory_records WHERE sync_state = 'PENDING'")
    suspend fun getPendingSync(): List<MemoryRecordEntity>

    @Query("UPDATE memory_records SET sync_state = 'SYNCED' WHERE id = :id AND updated_at = :expectedUpdatedAt")
    suspend fun markSynced(id: String, expectedUpdatedAt: String)

    @Query("SELECT COUNT(*) FROM memory_records WHERE sync_state = 'PENDING'")
    fun observePendingCount(): Flow<Int>
}

@Dao
interface ConversationDao {
    @Query("SELECT * FROM conversations WHERE id = :id AND deleted_at IS NULL LIMIT 1")
    suspend fun getById(id: String): ConversationEntity?

    @Query("SELECT * FROM conversations WHERE id = :id LIMIT 1")
    suspend fun getAnyById(id: String): ConversationEntity?

    @Query("SELECT * FROM conversations WHERE deleted_at IS NULL ORDER BY updated_at DESC LIMIT 1")
    suspend fun getLatestActive(): ConversationEntity?

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(conversation: ConversationEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertFromRemote(conversation: ConversationEntity)

    @Query("UPDATE conversations SET updated_at = :updatedAt, sync_state = 'PENDING' WHERE id = :id")
    suspend fun touch(id: String, updatedAt: String)

    @Query("SELECT * FROM conversations WHERE sync_state = 'PENDING'")
    suspend fun getPendingSync(): List<ConversationEntity>

    @Query("UPDATE conversations SET sync_state = 'SYNCED' WHERE id = :id AND updated_at = :expectedUpdatedAt")
    suspend fun markSynced(id: String, expectedUpdatedAt: String)

    @Query("SELECT COUNT(*) FROM conversations WHERE sync_state = 'PENDING'")
    fun observePendingCount(): Flow<Int>
}

@Dao
interface MessageDao {
    @Query(
        """
        SELECT * FROM messages
        WHERE conversation_id = :conversationId AND deleted_at IS NULL
        ORDER BY created_at ASC
        """,
    )
    fun observeMessages(conversationId: String): Flow<List<MessageEntity>>

    @Query("SELECT * FROM messages WHERE conversation_id = :conversationId AND deleted_at IS NULL ORDER BY created_at ASC")
    suspend fun getActiveMessages(conversationId: String): List<MessageEntity>

    @Query("SELECT COUNT(*) FROM messages WHERE conversation_id = :conversationId AND deleted_at IS NULL")
    suspend fun countActive(conversationId: String): Int

    @Query("SELECT * FROM messages WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): MessageEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(message: MessageEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertFromRemote(message: MessageEntity)

    @Query(
        """
        UPDATE messages
        SET deleted_at = :deletedAt, sync_state = 'PENDING'
        WHERE conversation_id = :conversationId AND deleted_at IS NULL
        """,
    )
    suspend fun softDeleteByConversation(conversationId: String, deletedAt: String)

    @Query("SELECT * FROM messages WHERE sync_state = 'PENDING'")
    suspend fun getPendingSync(): List<MessageEntity>

    @Query(
        """
        UPDATE messages
        SET sync_state = 'SYNCED'
        WHERE id = :id
          AND created_at = :expectedCreatedAt
          AND COALESCE(deleted_at, '') = COALESCE(:expectedDeletedAt, '')
        """,
    )
    suspend fun markSynced(id: String, expectedCreatedAt: String, expectedDeletedAt: String?)

    @Query("SELECT COUNT(*) FROM messages WHERE sync_state = 'PENDING'")
    fun observePendingCount(): Flow<Int>
}

@Dao
interface TaskDao {
    @Query(
        """
        SELECT * FROM tasks
        WHERE deleted_at IS NULL
          AND (:status IS NULL OR status = :status)
        ORDER BY
          CASE priority WHEN 'HIGH' THEN 0 WHEN 'MEDIUM' THEN 1 ELSE 2 END,
          updated_at DESC
        """,
    )
    fun observeTasks(status: String?): Flow<List<TaskEntity>>

    @Query(
        """
        SELECT * FROM tasks
        WHERE deleted_at IS NULL AND status IN ('INBOX', 'PLANNED', 'IN_PROGRESS', 'BLOCKED')
        ORDER BY
          CASE priority WHEN 'HIGH' THEN 0 WHEN 'MEDIUM' THEN 1 ELSE 2 END,
          updated_at DESC
        LIMIT :limit
        """,
    )
    suspend fun getActiveTopTasks(limit: Int): List<TaskEntity>

    @Query("SELECT * FROM tasks WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): TaskEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(task: TaskEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertFromRemote(task: TaskEntity)

    @Update
    suspend fun update(task: TaskEntity)

    @Query("UPDATE tasks SET status = :status, updated_at = :updatedAt, sync_state = 'PENDING' WHERE id = :id")
    suspend fun updateStatus(id: String, status: String, updatedAt: String)

    @Query("UPDATE tasks SET deleted_at = :deletedAt, updated_at = :deletedAt, sync_state = 'PENDING' WHERE id = :id")
    suspend fun softDelete(id: String, deletedAt: String)

    @Query("SELECT * FROM tasks WHERE sync_state = 'PENDING'")
    suspend fun getPendingSync(): List<TaskEntity>

    @Query("UPDATE tasks SET sync_state = 'SYNCED' WHERE id = :id AND updated_at = :expectedUpdatedAt")
    suspend fun markSynced(id: String, expectedUpdatedAt: String)

    @Query("SELECT COUNT(*) FROM tasks WHERE sync_state = 'PENDING'")
    fun observePendingCount(): Flow<Int>
}

@Dao
interface SubtaskDao {
    @Query("SELECT * FROM subtasks WHERE deleted_at IS NULL ORDER BY sort_order ASC, created_at ASC")
    fun observeAllActive(): Flow<List<SubtaskEntity>>

    @Query("SELECT * FROM subtasks WHERE task_id = :taskId AND deleted_at IS NULL ORDER BY sort_order ASC, created_at ASC")
    fun observeForTask(taskId: String): Flow<List<SubtaskEntity>>

    @Query("SELECT * FROM subtasks WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): SubtaskEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(subtask: SubtaskEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertFromRemote(subtask: SubtaskEntity)

    @Query("UPDATE subtasks SET completed = :completed, updated_at = :updatedAt, sync_state = 'PENDING' WHERE id = :id")
    suspend fun setCompleted(id: String, completed: Boolean, updatedAt: String)

    @Query("UPDATE subtasks SET deleted_at = :deletedAt, updated_at = :deletedAt, sync_state = 'PENDING' WHERE id = :id")
    suspend fun softDelete(id: String, deletedAt: String)

    @Query(
        """
        UPDATE subtasks
        SET deleted_at = :deletedAt, updated_at = :deletedAt, sync_state = 'PENDING'
        WHERE task_id = :taskId AND deleted_at IS NULL
        """,
    )
    suspend fun softDeleteForTask(taskId: String, deletedAt: String)

    @Query("SELECT * FROM subtasks WHERE sync_state = 'PENDING'")
    suspend fun getPendingSync(): List<SubtaskEntity>

    @Query("UPDATE subtasks SET sync_state = 'SYNCED' WHERE id = :id AND updated_at = :expectedUpdatedAt")
    suspend fun markSynced(id: String, expectedUpdatedAt: String)

    @Query("SELECT COUNT(*) FROM subtasks WHERE sync_state = 'PENDING'")
    fun observePendingCount(): Flow<Int>
}

@Dao
interface ReminderDao {
    @Query("SELECT * FROM reminders WHERE deleted_at IS NULL ORDER BY reminder_time ASC")
    fun observeReminders(): Flow<List<ReminderEntity>>

    @Query("SELECT * FROM reminders WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): ReminderEntity?

    @Query("SELECT * FROM reminders WHERE deleted_at IS NULL AND completed = 0 AND reminder_time > :nowIso ORDER BY reminder_time ASC")
    suspend fun getActiveFutureReminders(nowIso: String): List<ReminderEntity>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(reminder: ReminderEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertFromRemote(reminder: ReminderEntity)

    @Query("UPDATE reminders SET completed = :completed, updated_at = :updatedAt, sync_state = 'PENDING' WHERE id = :id")
    suspend fun setCompleted(id: String, completed: Boolean, updatedAt: String)

    @Query("UPDATE reminders SET deleted_at = :deletedAt, updated_at = :deletedAt, sync_state = 'PENDING' WHERE id = :id")
    suspend fun softDelete(id: String, deletedAt: String)

    @Query("SELECT * FROM reminders WHERE sync_state = 'PENDING'")
    suspend fun getPendingSync(): List<ReminderEntity>

    @Query("UPDATE reminders SET sync_state = 'SYNCED' WHERE id = :id AND updated_at = :expectedUpdatedAt")
    suspend fun markSynced(id: String, expectedUpdatedAt: String)

    @Query("SELECT COUNT(*) FROM reminders WHERE sync_state = 'PENDING'")
    fun observePendingCount(): Flow<Int>
}

@Dao
interface KnowledgeDao {
    @Query(
        """
        SELECT * FROM knowledge_objects
        WHERE deleted_at IS NULL
          AND (:query = '' OR title LIKE '%' || :query || '%' OR content LIKE '%' || :query || '%' OR category LIKE '%' || :query || '%' OR tags LIKE '%' || :query || '%')
        ORDER BY updated_at DESC
        """,
    )
    fun observeAll(query: String): Flow<List<KnowledgeObjectEntity>>

    @Query("SELECT * FROM knowledge_objects WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): KnowledgeObjectEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(item: KnowledgeObjectEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertFromRemote(item: KnowledgeObjectEntity)

    @Update
    suspend fun update(item: KnowledgeObjectEntity)

    @Query("UPDATE knowledge_objects SET deleted_at = :deletedAt, updated_at = :deletedAt, sync_state = 'PENDING' WHERE id = :id")
    suspend fun softDelete(id: String, deletedAt: String)

    @Query("SELECT * FROM knowledge_objects WHERE sync_state = 'PENDING'")
    suspend fun getPendingSync(): List<KnowledgeObjectEntity>

    @Query("UPDATE knowledge_objects SET sync_state = 'SYNCED' WHERE id = :id AND updated_at = :expectedUpdatedAt")
    suspend fun markSynced(id: String, expectedUpdatedAt: String)

    @Query("SELECT COUNT(*) FROM knowledge_objects WHERE sync_state = 'PENDING'")
    fun observePendingCount(): Flow<Int>
}

@Dao
interface DecisionLogDao {
    @Query(
        """
        SELECT * FROM decision_logs
        WHERE (:query = '' OR title LIKE '%' || :query || '%' OR decision LIKE '%' || :query || '%' OR rationale LIKE '%' || :query || '%')
        ORDER BY created_at DESC
        """,
    )
    fun observeAll(query: String): Flow<List<DecisionLogEntity>>

    @Query("SELECT * FROM decision_logs WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): DecisionLogEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(item: DecisionLogEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertFromRemote(item: DecisionLogEntity)

    @Query("SELECT * FROM decision_logs WHERE sync_state = 'PENDING'")
    suspend fun getPendingSync(): List<DecisionLogEntity>

    @Query("UPDATE decision_logs SET sync_state = 'SYNCED' WHERE id = :id AND created_at = :expectedCreatedAt")
    suspend fun markSynced(id: String, expectedCreatedAt: String)

    @Query("SELECT COUNT(*) FROM decision_logs WHERE sync_state = 'PENDING'")
    fun observePendingCount(): Flow<Int>
}

@Dao
interface ActionProposalDao {
    @Query("SELECT * FROM action_proposals ORDER BY created_at DESC")
    fun observeAll(): Flow<List<ActionProposalEntity>>

    @Query("SELECT * FROM action_proposals WHERE status = :status ORDER BY created_at DESC")
    fun observeByStatus(status: String): Flow<List<ActionProposalEntity>>

    /**
     * Moves a proposal on only if it is still in [expectedStatus], so a double tap, an expiry or a cloud
     * sync can never make the same proposal run twice. Returns the number of rows changed.
     */
    @Query(
        """
        UPDATE action_proposals
        SET status = :status, result_message = :resultMessage, approved_at = :approvedAt,
            executed_at = :executedAt, verified_at = :verifiedAt, sync_state = :syncState
        WHERE id = :id AND status = :expectedStatus
        """,
    )
    suspend fun updateStatus(
        id: String,
        expectedStatus: String,
        status: String,
        resultMessage: String?,
        approvedAt: String?,
        executedAt: String?,
        verifiedAt: String?,
        syncState: String = SYNC_PENDING,
    ): Int

    @Query(
        """
        UPDATE action_proposals
        SET status = 'REJECTED', result_message = 'Expired (15 min TTL)', sync_state = 'PENDING'
        WHERE status = 'PENDING' AND expires_at <= :nowIso
        """,
    )
    suspend fun expireStaleProposals(nowIso: String): Int

    /** The app was closed while these ran, so their real result is unknown. */
    @Query(
        """
        UPDATE action_proposals
        SET status = 'FAILED', result_message = 'Interrupted: the result was never confirmed.', sync_state = 'PENDING'
        WHERE status IN ('APPROVED', 'EXECUTING', 'VERIFYING') AND expires_at <= :nowIso
        """,
    )
    suspend fun failInterruptedProposals(nowIso: String): Int

    @Query("SELECT * FROM action_proposals WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): ActionProposalEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(proposal: ActionProposalEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertFromRemote(proposal: ActionProposalEntity)

    @Query("SELECT * FROM action_proposals WHERE sync_state = 'PENDING'")
    suspend fun getPendingSync(): List<ActionProposalEntity>

    @Query(
        """
        UPDATE action_proposals
        SET sync_state = 'SYNCED'
        WHERE id = :id
          AND status = :expectedStatus
          AND COALESCE(approved_at, '') = COALESCE(:expectedApprovedAt, '')
          AND COALESCE(executed_at, '') = COALESCE(:expectedExecutedAt, '')
          AND COALESCE(verified_at, '') = COALESCE(:expectedVerifiedAt, '')
        """,
    )
    suspend fun markSynced(
        id: String,
        expectedStatus: String,
        expectedApprovedAt: String?,
        expectedExecutedAt: String?,
        expectedVerifiedAt: String?,
    )

    @Query("SELECT COUNT(*) FROM action_proposals WHERE sync_state = 'PENDING'")
    fun observePendingCount(): Flow<Int>
}

@Dao
interface MasterProfileDao {
    @Query("SELECT * FROM master_profile WHERE id = 'master-profile' LIMIT 1")
    suspend fun getProfile(): MasterProfileEntity?

    @Query("SELECT * FROM master_profile WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): MasterProfileEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(profile: MasterProfileEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertFromRemote(profile: MasterProfileEntity)

    @Query("SELECT * FROM master_profile WHERE sync_state = 'PENDING'")
    suspend fun getPendingSync(): List<MasterProfileEntity>

    @Query("UPDATE master_profile SET sync_state = 'SYNCED' WHERE id = :id AND updated_at = :expectedUpdatedAt")
    suspend fun markSynced(id: String, expectedUpdatedAt: String)

    @Query("SELECT COUNT(*) FROM master_profile WHERE sync_state = 'PENDING'")
    fun observePendingCount(): Flow<Int>
}

@Dao
interface SyncStatsDao {
    @Query(
        """
        SELECT
          (SELECT COUNT(*) FROM memory_records WHERE sync_state = 'PENDING') +
          (SELECT COUNT(*) FROM conversations WHERE sync_state = 'PENDING') +
          (SELECT COUNT(*) FROM messages WHERE sync_state = 'PENDING') +
          (SELECT COUNT(*) FROM tasks WHERE sync_state = 'PENDING') +
          (SELECT COUNT(*) FROM subtasks WHERE sync_state = 'PENDING') +
          (SELECT COUNT(*) FROM reminders WHERE sync_state = 'PENDING') +
          (SELECT COUNT(*) FROM knowledge_objects WHERE sync_state = 'PENDING') +
          (SELECT COUNT(*) FROM decision_logs WHERE sync_state = 'PENDING') +
          (SELECT COUNT(*) FROM action_proposals WHERE sync_state = 'PENDING') +
          (SELECT COUNT(*) FROM master_profile WHERE sync_state = 'PENDING')
        """,
    )
    fun observeTotalPendingSyncCount(): Flow<Int>
}
