package com.phoesai.waifuagent.data.memory

import android.util.Log
import androidx.room.withTransaction
import com.phoesai.waifuagent.data.ai.AiProvider
import com.phoesai.waifuagent.data.ai.ChatMessage
import com.phoesai.waifuagent.data.ai.MessageRole
import com.phoesai.waifuagent.data.db.ActionProposalEntity
import com.phoesai.waifuagent.data.db.ConversationEntity
import com.phoesai.waifuagent.data.db.DEFAULT_USER_ID
import com.phoesai.waifuagent.data.db.DecisionLogEntity
import com.phoesai.waifuagent.data.db.KnowledgeObjectEntity
import com.phoesai.waifuagent.data.db.MasterProfileEntity
import com.phoesai.waifuagent.data.db.MemoryRecordEntity
import com.phoesai.waifuagent.data.db.MessageEntity
import com.phoesai.waifuagent.data.db.ReminderEntity
import com.phoesai.waifuagent.data.db.SYNC_PENDING
import com.phoesai.waifuagent.data.db.SubtaskEntity
import com.phoesai.waifuagent.data.db.TaskEntity
import com.phoesai.waifuagent.data.db.WaifuDatabase
import com.phoesai.waifuagent.data.db.newUuid
import com.phoesai.waifuagent.data.db.nowIsoUtc
import com.phoesai.waifuagent.data.proposals.ProposalStatus
import com.phoesai.waifuagent.data.reminders.ReminderTimes
import com.phoesai.waifuagent.data.safety.RiskLevel
import com.phoesai.waifuagent.data.settings.AppSettings
import java.time.Instant
import java.time.temporal.ChronoUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

sealed interface DbResult<out T> {
    data class Success<T>(val value: T) : DbResult<T>
    data class Failure(val message: String) : DbResult<Nothing>
}

data class ContextSlice(
    val text: String,
    val injectedCount: Int,
)

/**
 * Executes [localWipe] while holding [lock], then invokes [afterWipe] strictly outside [lock]
 * so external sync or UI notifications can never deadlock with local wipe operations.
 */
internal suspend fun <T> runLockSafeWipe(
    lock: Mutex,
    localWipe: suspend () -> DbResult<T>,
    afterWipe: suspend (DbResult<T>) -> Unit = {},
): DbResult<T> {
    val result = lock.withLock { localWipe() }
    afterWipe(result)
    return result
}

/**
 * Offline-first facade over Room DAOs.
 * All writes run on [Dispatchers.IO]. Level 0 invariants are strictly read-only outside initial seed.
 */
class WaifuRepository(
    private val db: WaifuDatabase,
    val imageStore: ImageStore,
) {
    private val wipeMutex = Mutex()
    private val memoryDao = db.memoryDao()
    private val conversationDao = db.conversationDao()
    private val messageDao = db.messageDao()
    private val taskDao = db.taskDao()
    private val subtaskDao = db.subtaskDao()
    private val reminderDao = db.reminderDao()
    private val knowledgeDao = db.knowledgeDao()
    private val decisionLogDao = db.decisionLogDao()
    private val actionProposalDao = db.actionProposalDao()
    private val masterProfileDao = db.masterProfileDao()
    private val syncStatsDao = db.syncStatsDao()

    fun observePendingSyncCount(): Flow<Int> = syncStatsDao.observeTotalPendingSyncCount()

    // --- Initialization / Seed ---

    suspend fun ensureSeeded(initialSettings: AppSettings): DbResult<Unit> = withContext(Dispatchers.IO) {
        try {
            if (memoryDao.countLevelZero() == 0) {
                val now = nowIsoUtc()
                val l0Defaults = listOf(
                    MemoryRecordEntity(
                        id = "l0-myanmar-unicode",
                        level = 0,
                        title = "Standard Myanmar Unicode Only",
                        content = "Always use standard Myanmar Unicode for Burmese text. Never output Zawgyi.",
                        tags = """["invariant","unicode","safety"]""",
                        importance = 10,
                        decayRate = 0.0,
                        sourcePersona = "alice",
                        createdAt = now,
                        updatedAt = now,
                    ),
                    MemoryRecordEntity(
                        id = "l0-no-banking-automation",
                        level = 0,
                        title = "No Banking or Payment Automation",
                        content = "Never automate clicks or reads inside banking, payment, or FLAG_SECURE apps.",
                        tags = """["invariant","security","safety"]""",
                        importance = 10,
                        decayRate = 0.0,
                        sourcePersona = "alice",
                        createdAt = now,
                        updatedAt = now,
                    ),
                    MemoryRecordEntity(
                        id = "l0-approval-gate-p4",
                        level = 0,
                        title = "Approval Gate for P4+ Actions",
                        content = "Actions at P4+ require explicit Master confirmation. Cancel always aborts.",
                        tags = """["invariant","approval","safety"]""",
                        importance = 10,
                        decayRate = 0.0,
                        sourcePersona = "alice",
                        createdAt = now,
                        updatedAt = now,
                    ),
                    MemoryRecordEntity(
                        id = "l0-never-fabricate-success",
                        level = 0,
                        title = "Never Fabricate Success",
                        content = "Report real errors, missing keys, and failed states honestly. Never simulate success.",
                        tags = """["invariant","honesty","safety"]""",
                        importance = 10,
                        decayRate = 0.0,
                        sourcePersona = "alice",
                        createdAt = now,
                        updatedAt = now,
                    ),
                )
                memoryDao.insertIgnore(l0Defaults)
            }

            if (masterProfileDao.getProfile() == null) {
                masterProfileDao.upsert(
                    MasterProfileEntity(
                        activeCharacter = initialSettings.activePersonaId,
                        voiceLanguage = initialSettings.voiceLanguage.tag,
                        preferredLanguage = initialSettings.voiceLanguage.tag,
                        autoSpeak = initialSettings.autoSpeak,
                        timezone = initialSettings.timezone,
                        updatedAt = nowIsoUtc(),
                    ),
                )
            }
            DbResult.Success(Unit)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to seed database (${e.javaClass.simpleName})")
            DbResult.Failure("Database initialization error: ${e.message ?: e.javaClass.simpleName}")
        }
    }

    suspend fun syncMasterProfile(settings: AppSettings): DbResult<Unit> = withContext(Dispatchers.IO) {
        try {
            val existing = masterProfileDao.getProfile() ?: MasterProfileEntity()
            masterProfileDao.upsert(
                existing.copy(
                    activeCharacter = settings.activePersonaId,
                    voiceLanguage = settings.voiceLanguage.tag,
                    preferredLanguage = settings.voiceLanguage.tag,
                    autoSpeak = settings.autoSpeak,
                    timezone = settings.timezone,
                    updatedAt = nowIsoUtc(),
                    syncState = SYNC_PENDING,
                ),
            )
            DbResult.Success(Unit)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to sync master_profile (${e.javaClass.simpleName})")
            DbResult.Failure("Profile sync error: ${e.message ?: e.javaClass.simpleName}")
        }
    }

    // --- Conversations & Messages ---

    suspend fun getOrCreateDefaultConversation(): DbResult<ConversationEntity> = withContext(Dispatchers.IO) {
        try {
            val existing = conversationDao.getById(DEFAULT_CONVERSATION_ID)
                ?: conversationDao.getLatestActive()
            if (existing != null) {
                DbResult.Success(existing)
            } else {
                val now = nowIsoUtc()
                val created = ConversationEntity(
                    id = DEFAULT_CONVERSATION_ID,
                    userId = DEFAULT_USER_ID,
                    agentId = "alice",
                    title = "Master Shared Thread",
                    createdAt = now,
                    updatedAt = now,
                )
                conversationDao.insert(created)
                DbResult.Success(created)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to load/create default conversation (${e.javaClass.simpleName})")
            DbResult.Failure("Conversation load error: ${e.message ?: e.javaClass.simpleName}")
        }
    }

    fun observeMessages(conversationId: String): Flow<List<ChatMessage>> =
        messageDao.observeMessages(conversationId).map { rows -> rows.map { it.toChatMessage() } }

    suspend fun loadMessages(conversationId: String): DbResult<List<ChatMessage>> = withContext(Dispatchers.IO) {
        try {
            DbResult.Success(messageDao.getActiveMessages(conversationId).map { it.toChatMessage() })
        } catch (e: Exception) {
            Log.e(TAG, "Failed to load messages (${e.javaClass.simpleName})")
            DbResult.Failure("Failed to load messages: ${e.message ?: e.javaClass.simpleName}")
        }
    }

    suspend fun saveMessage(
        conversationId: String,
        message: ChatMessage,
        localImagePath: String? = null,
    ): DbResult<Unit> = withContext(Dispatchers.IO) {
        try {
            val senderType = when (message.role) {
                MessageRole.USER -> "user"
                MessageRole.ASSISTANT -> "assistant"
                MessageRole.SYSTEM -> "system"
            }
            val agentId = if (message.role == MessageRole.USER) DEFAULT_USER_ID else message.personaId
            val meta = JSONObject().apply {
                put("personaId", message.personaId)
                message.providerUsed?.let { put("providerUsed", it.name) }
                message.modelUsed?.let { put("modelUsed", it) }
                if (message.fallbackNotes.isNotEmpty()) {
                    put("fallbackNotes", JSONArray(message.fallbackNotes))
                }
                if (!localImagePath.isNullOrBlank()) {
                    put("localImagePath", localImagePath)
                }
                if (message.isLocalNotice) put("localNotice", true)
            }
            val now = nowIsoUtc()
            messageDao.insert(
                MessageEntity(
                    id = message.id,
                    conversationId = conversationId,
                    userId = DEFAULT_USER_ID,
                    senderType = senderType,
                    agentId = agentId,
                    content = message.text,
                    metadata = meta.toString(),
                    createdAt = now,
                    syncState = SYNC_PENDING,
                ),
            )
            conversationDao.touch(conversationId, now)
            DbResult.Success(Unit)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to save message (${e.javaClass.simpleName})")
            DbResult.Failure("Failed to save message: ${e.message ?: e.javaClass.simpleName}")
        }
    }

    suspend fun softDeleteConversationMessages(
        conversationId: String,
        onAfterWipe: suspend (DbResult<Unit>) -> Unit = {},
    ): DbResult<Unit> = withContext(Dispatchers.IO) {
        runLockSafeWipe(
            lock = wipeMutex,
            localWipe = {
                try {
                    val imagePaths = db.withTransaction {
                        val active = messageDao.getActiveMessages(conversationId)
                        val paths = active.mapNotNull { extractLocalImagePath(it.metadata) }
                        messageDao.softDeleteByConversation(conversationId, nowIsoUtc())
                        paths
                    }
                    if (imagePaths.isNotEmpty()) {
                        imageStore.deleteFiles(imagePaths)
                    }
                    DbResult.Success(Unit)
                } catch (e: Exception) {
                    Log.e(TAG, "Failed to clear conversation (${e.javaClass.simpleName})")
                    DbResult.Failure("Failed to clear chat: ${e.message ?: e.javaClass.simpleName}")
                }
            },
            afterWipe = onAfterWipe,
        )
    }

    suspend fun countActiveMessages(conversationId: String): DbResult<Int> = withContext(Dispatchers.IO) {
        try {
            DbResult.Success(messageDao.countActive(conversationId))
        } catch (e: Exception) {
            Log.e(TAG, "Failed to count messages (${e.javaClass.simpleName})")
            DbResult.Failure("Failed to count messages: ${e.message ?: e.javaClass.simpleName}")
        }
    }

    // --- Memories (with hard L0 immutability guard) ---

    fun observeMemories(levelFilter: Int?, query: String): Flow<List<MemoryRecordEntity>> =
        memoryDao.observeMemories(levelFilter, query.trim())

    suspend fun saveMemory(
        level: Int,
        title: String,
        content: String,
        tags: List<String>,
        importance: Int,
        sourcePersona: String,
    ): DbResult<MemoryRecordEntity> = withContext(Dispatchers.IO) {
        if (level == 0) {
            return@withContext DbResult.Failure("Level 0 system invariants are read-only and cannot be created or modified.")
        }
        if (level !in 1..7) {
            return@withContext DbResult.Failure("Memory level must be between 1 and 7.")
        }
        try {
            val now = nowIsoUtc()
            val entity = MemoryRecordEntity(
                id = newUuid(),
                level = level,
                title = title.trim().ifEmpty { content.trim().take(48) },
                content = content.trim(),
                tags = JSONArray(tags.map { it.trim() }.filter { it.isNotEmpty() }).toString(),
                importance = importance.coerceIn(1, 10),
                sourcePersona = sourcePersona,
                createdAt = now,
                updatedAt = now,
                syncState = SYNC_PENDING,
            )
            memoryDao.insert(entity)
            DbResult.Success(entity)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to save memory (${e.javaClass.simpleName})")
            DbResult.Failure("Failed to save memory: ${e.message ?: e.javaClass.simpleName}")
        }
    }

    suspend fun saveAutoExtractedMemory(
        candidate: ExtractedMemoryCandidate,
        sourcePersona: String,
    ): DbResult<MemoryRecordEntity?> = withContext(Dispatchers.IO) {
        if (candidate.level == 0) {
            return@withContext DbResult.Failure("Level 0 invariants cannot be modified by auto-extractor.")
        }
        try {
            val normalized = candidate.content.trim().lowercase()
            val duplicate = memoryDao.getAllActive().any {
                it.level == candidate.level && it.content.trim().lowercase() == normalized
            }
            if (duplicate) return@withContext DbResult.Success(null)
            when (val res = saveMemory(
                level = candidate.level,
                title = candidate.title,
                content = candidate.content,
                tags = candidate.tags,
                importance = candidate.importance,
                sourcePersona = sourcePersona,
            )) {
                is DbResult.Success -> DbResult.Success(res.value)
                is DbResult.Failure -> res
            }
        } catch (e: Exception) {
            Log.e(TAG, "Auto-extract save failed (${e.javaClass.simpleName})")
            DbResult.Failure("Auto-memory error: ${e.message ?: e.javaClass.simpleName}")
        }
    }

    suspend fun updateMemory(record: MemoryRecordEntity): DbResult<Unit> = withContext(Dispatchers.IO) {
        if (record.level == 0) {
            return@withContext DbResult.Failure("Level 0 system invariants are read-only and cannot be edited.")
        }
        try {
            val existing = memoryDao.getById(record.id)
            if (existing?.level == 0) {
                return@withContext DbResult.Failure("Level 0 system invariants are read-only and cannot be overwritten.")
            }
            memoryDao.update(record.copy(updatedAt = nowIsoUtc(), syncState = SYNC_PENDING))
            DbResult.Success(Unit)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to update memory (${e.javaClass.simpleName})")
            DbResult.Failure("Failed to update memory: ${e.message ?: e.javaClass.simpleName}")
        }
    }

    suspend fun softDeleteMemory(id: String): DbResult<Unit> = withContext(Dispatchers.IO) {
        try {
            val existing = memoryDao.getById(id)
                ?: return@withContext DbResult.Failure("Memory record not found.")
            if (existing.level == 0) {
                return@withContext DbResult.Failure("Level 0 system invariants are read-only and cannot be deleted.")
            }
            val affected = memoryDao.softDeleteNonZero(id, nowIsoUtc())
            if (affected == 0) {
                DbResult.Failure("Level 0 system invariants are read-only.")
            } else {
                DbResult.Success(Unit)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to delete memory (${e.javaClass.simpleName})")
            DbResult.Failure("Failed to delete memory: ${e.message ?: e.javaClass.simpleName}")
        }
    }

    /** Soft-deletes L1-L7 and returns how many. L0 is untouched. Only call through ProposalExecutor (P6). */
    suspend fun softDeleteNonL0Memories(
        onAfterWipe: suspend (DbResult<Int>) -> Unit = {},
    ): DbResult<Int> = withContext(Dispatchers.IO) {
        runLockSafeWipe(
            lock = wipeMutex,
            localWipe = {
                try {
                    val deletedCount = db.withTransaction {
                        memoryDao.softDeleteAllNonZero(nowIsoUtc())
                    }
                    DbResult.Success(deletedCount)
                } catch (e: Exception) {
                    Log.e(TAG, "Failed to wipe memories (${e.javaClass.simpleName})")
                    DbResult.Failure("Failed to wipe memories: ${e.message ?: e.javaClass.simpleName}")
                }
            },
            afterWipe = onAfterWipe,
        )
    }

    suspend fun countActiveNonL0Memories(): DbResult<Int> = withContext(Dispatchers.IO) {
        try {
            DbResult.Success(memoryDao.countActiveNonZero())
        } catch (e: Exception) {
            Log.e(TAG, "Failed to count memories (${e.javaClass.simpleName})")
            DbResult.Failure("Failed to count memories: ${e.message ?: e.javaClass.simpleName}")
        }
    }

    suspend fun recordMemoryAccess(ids: List<String>) = withContext(Dispatchers.IO) {
        if (ids.isEmpty()) return@withContext
        try {
            memoryDao.recordAccess(ids, nowIsoUtc())
        } catch (e: Exception) {
            Log.w(TAG, "Failed to update memory access stats (${e.javaClass.simpleName})")
        }
    }

    /**
     * Compact prioritized slice: L0, L4, L3, L1, L2, then others.
     * L0 invariants are never dropped when trimming to [maxChars].
     * Set [recordAccess] to false when only reading the count for UI display.
     */
    suspend fun buildContextSlice(
        maxChars: Int = 1_800,
        recordAccess: Boolean = true,
    ): ContextSlice = withContext(Dispatchers.IO) {
        try {
            val all = memoryDao.getAllActive()
            val priorityOrder = listOf(0, 4, 3, 1, 2, 5, 6, 7)
            val l0 = all.filter { it.level == 0 }
            val rest = priorityOrder.drop(1).flatMap { lvl -> all.filter { it.level == lvl } }

            val builder = StringBuilder()
            val usedIds = mutableListOf<String>()

            // Always include L0 first
            for (item in l0) {
                val line = "- [L0] ${item.title}: ${item.content}\n"
                builder.append(line)
                usedIds += item.id
            }

            // Fill remaining budget with prioritized memories
            for (item in rest) {
                val line = "- [L${item.level}] ${item.title}: ${item.content}\n"
                if (builder.length + line.length > maxChars) continue
                builder.append(line)
                usedIds += item.id
            }

            if (recordAccess) {
                recordMemoryAccess(usedIds.filterNot { id -> l0.any { it.id == id } })
            }
            ContextSlice(text = builder.toString().trim(), injectedCount = usedIds.size)
        } catch (e: Exception) {
            Log.w(TAG, "Failed to build memory context slice (${e.javaClass.simpleName})")
            ContextSlice(text = "", injectedCount = 0)
        }
    }

    suspend fun buildPendingTasksContext(limit: Int = 5): String = withContext(Dispatchers.IO) {
        try {
            val tasks = taskDao.getActiveTopTasks(limit)
            if (tasks.isEmpty()) return@withContext ""
            buildString {
                for (t in tasks) {
                    append("- [${t.status}/${t.priority}] ${t.title}")
                    if (!t.dueDate.isNullOrBlank()) append(" (due: ${t.dueDate})")
                    append("\n")
                }
            }.trim()
        } catch (e: Exception) {
            Log.w(TAG, "Failed to build pending tasks context (${e.javaClass.simpleName})")
            ""
        }
    }

    // --- Knowledge Objects ---

    fun observeKnowledge(query: String): Flow<List<KnowledgeObjectEntity>> =
        knowledgeDao.observeAll(query.trim())

    suspend fun saveKnowledge(
        title: String,
        category: String,
        content: String,
        tags: List<String>,
        authorPersona: String,
    ): DbResult<Unit> = withContext(Dispatchers.IO) {
        try {
            val now = nowIsoUtc()
            knowledgeDao.insert(
                KnowledgeObjectEntity(
                    title = title.trim(),
                    category = category.trim().ifEmpty { "general" },
                    content = content.trim(),
                    tags = JSONArray(tags.map { it.trim() }.filter { it.isNotEmpty() }).toString(),
                    authorPersona = authorPersona,
                    createdAt = now,
                    updatedAt = now,
                ),
            )
            DbResult.Success(Unit)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to save knowledge object (${e.javaClass.simpleName})")
            DbResult.Failure("Failed to save knowledge: ${e.message ?: e.javaClass.simpleName}")
        }
    }

    suspend fun updateKnowledge(item: KnowledgeObjectEntity): DbResult<Unit> = withContext(Dispatchers.IO) {
        try {
            knowledgeDao.update(item.copy(updatedAt = nowIsoUtc(), syncState = SYNC_PENDING))
            DbResult.Success(Unit)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to update knowledge (${e.javaClass.simpleName})")
            DbResult.Failure("Failed to update knowledge: ${e.message ?: e.javaClass.simpleName}")
        }
    }

    suspend fun softDeleteKnowledge(id: String): DbResult<Unit> = withContext(Dispatchers.IO) {
        try {
            knowledgeDao.softDelete(id, nowIsoUtc())
            DbResult.Success(Unit)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to delete knowledge (${e.javaClass.simpleName})")
            DbResult.Failure("Failed to delete knowledge: ${e.message ?: e.javaClass.simpleName}")
        }
    }

    // --- Decision Logs ---

    fun observeDecisions(query: String): Flow<List<DecisionLogEntity>> =
        decisionLogDao.observeAll(query.trim())

    suspend fun saveDecision(
        title: String,
        decision: String,
        rationale: String,
        alternatives: List<String>,
        impactLevel: String,
    ): DbResult<Unit> = withContext(Dispatchers.IO) {
        try {
            decisionLogDao.insert(
                DecisionLogEntity(
                    title = title.trim(),
                    decision = decision.trim(),
                    rationale = rationale.trim(),
                    alternativesConsidered = JSONArray(alternatives.map { it.trim() }.filter { it.isNotEmpty() }).toString(),
                    impactLevel = impactLevel,
                    createdAt = nowIsoUtc(),
                ),
            )
            DbResult.Success(Unit)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to save decision (${e.javaClass.simpleName})")
            DbResult.Failure("Failed to save decision: ${e.message ?: e.javaClass.simpleName}")
        }
    }

    // --- Tasks & Subtasks ---

    fun observeTasks(statusFilter: String?): Flow<List<TaskEntity>> = taskDao.observeTasks(statusFilter)

    fun observeAllSubtasks(): Flow<List<SubtaskEntity>> = subtaskDao.observeAllActive()

    suspend fun createTask(
        title: String,
        priority: String,
        assignedPersona: String?,
        dueDate: String?,
    ): DbResult<Unit> = withContext(Dispatchers.IO) {
        try {
            val now = nowIsoUtc()
            taskDao.insert(
                TaskEntity(
                    title = title.trim(),
                    priority = priority,
                    assignedPersona = assignedPersona?.ifBlank { null },
                    dueDate = dueDate?.trim()?.ifBlank { null },
                    status = "INBOX",
                    createdAt = now,
                    updatedAt = now,
                ),
            )
            DbResult.Success(Unit)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to create task (${e.javaClass.simpleName})")
            DbResult.Failure("Failed to create task: ${e.message ?: e.javaClass.simpleName}")
        }
    }

    suspend fun updateTaskStatus(taskId: String, status: String): DbResult<Unit> = withContext(Dispatchers.IO) {
        try {
            taskDao.updateStatus(taskId, status, nowIsoUtc())
            DbResult.Success(Unit)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to update task status (${e.javaClass.simpleName})")
            DbResult.Failure("Failed to update status: ${e.message ?: e.javaClass.simpleName}")
        }
    }

    suspend fun softDeleteTask(taskId: String): DbResult<Unit> = withContext(Dispatchers.IO) {
        try {
            val now = nowIsoUtc()
            db.withTransaction {
                taskDao.softDelete(taskId, now)
                subtaskDao.softDeleteForTask(taskId, now)
            }
            DbResult.Success(Unit)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to delete task (${e.javaClass.simpleName})")
            DbResult.Failure("Failed to delete task: ${e.message ?: e.javaClass.simpleName}")
        }
    }

    suspend fun addSubtask(taskId: String, title: String, sortOrder: Int): DbResult<Unit> = withContext(Dispatchers.IO) {
        try {
            val now = nowIsoUtc()
            subtaskDao.insert(
                SubtaskEntity(
                    taskId = taskId,
                    title = title.trim(),
                    sortOrder = sortOrder,
                    createdAt = now,
                    updatedAt = now,
                ),
            )
            DbResult.Success(Unit)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to add subtask (${e.javaClass.simpleName})")
            DbResult.Failure("Failed to add subtask: ${e.message ?: e.javaClass.simpleName}")
        }
    }

    suspend fun toggleSubtask(subtaskId: String, completed: Boolean): DbResult<Unit> = withContext(Dispatchers.IO) {
        try {
            subtaskDao.setCompleted(subtaskId, completed, nowIsoUtc())
            DbResult.Success(Unit)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to toggle subtask (${e.javaClass.simpleName})")
            DbResult.Failure("Failed to update subtask: ${e.message ?: e.javaClass.simpleName}")
        }
    }

    suspend fun softDeleteSubtask(subtaskId: String): DbResult<Unit> = withContext(Dispatchers.IO) {
        try {
            subtaskDao.softDelete(subtaskId, nowIsoUtc())
            DbResult.Success(Unit)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to delete subtask (${e.javaClass.simpleName})")
            DbResult.Failure("Failed to delete subtask: ${e.message ?: e.javaClass.simpleName}")
        }
    }

    // --- Reminders (rows only; AlarmManager scheduling lives in ReminderScheduler) ---

    fun observeReminders(): Flow<List<ReminderEntity>> = reminderDao.observeReminders()

    suspend fun createReminder(
        title: String,
        description: String?,
        reminderTimeUtcIso: String,
        agentId: String,
    ): DbResult<ReminderEntity> = withContext(Dispatchers.IO) {
        if (title.isBlank()) return@withContext DbResult.Failure("A reminder needs a title.")
        val time = ReminderTimes.parseIso(reminderTimeUtcIso)
            ?: return@withContext DbResult.Failure("The reminder time is not valid.")
        try {
            val now = nowIsoUtc()
            val entity = ReminderEntity(
                title = title.trim(),
                description = description?.trim()?.ifBlank { null },
                reminderTime = ReminderTimes.toUtcIso(time),
                agentId = agentId,
                createdAt = now,
                updatedAt = now,
                syncState = SYNC_PENDING,
            )
            reminderDao.insert(entity)
            DbResult.Success(entity)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to create reminder (${e.javaClass.simpleName})")
            DbResult.Failure("Failed to create reminder: ${e.message ?: e.javaClass.simpleName}")
        }
    }

    /** Returns the updated row so the caller can cancel or reschedule its alarm. */
    suspend fun setReminderCompleted(id: String, completed: Boolean): DbResult<ReminderEntity> =
        withContext(Dispatchers.IO) {
            try {
                reminderDao.setCompleted(id, completed, nowIsoUtc())
                val updated = reminderDao.getById(id)
                if (updated == null) DbResult.Failure("Reminder not found.") else DbResult.Success(updated)
            } catch (e: Exception) {
                Log.e(TAG, "Failed to update reminder (${e.javaClass.simpleName})")
                DbResult.Failure("Failed to update reminder: ${e.message ?: e.javaClass.simpleName}")
            }
        }

    suspend fun softDeleteReminder(id: String): DbResult<Unit> = withContext(Dispatchers.IO) {
        try {
            reminderDao.softDelete(id, nowIsoUtc())
            DbResult.Success(Unit)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to delete reminder (${e.javaClass.simpleName})")
            DbResult.Failure("Failed to delete reminder: ${e.message ?: e.javaClass.simpleName}")
        }
    }

    suspend fun getActiveFutureReminders(nowIso: String): DbResult<List<ReminderEntity>> =
        withContext(Dispatchers.IO) {
            try {
                DbResult.Success(reminderDao.getActiveFutureReminders(nowIso))
            } catch (e: Exception) {
                Log.e(TAG, "Failed to load reminders (${e.javaClass.simpleName})")
                DbResult.Failure("Failed to load reminders: ${e.message ?: e.javaClass.simpleName}")
            }
        }

    // --- Action proposals (rows only; the approval gate and execution live in ProposalExecutor) ---

    fun observeActionProposals(): Flow<List<ActionProposalEntity>> = actionProposalDao.observeAll()

    fun observePendingProposals(): Flow<List<ActionProposalEntity>> =
        actionProposalDao.observeByStatus(ProposalStatus.PENDING.name)

    suspend fun createActionProposal(
        personaId: String,
        toolId: String,
        title: String,
        description: String,
        riskLevel: RiskLevel,
        payload: String,
    ): DbResult<ActionProposalEntity> = withContext(Dispatchers.IO) {
        try {
            val entity = ActionProposalEntity(
                personaId = personaId,
                toolId = toolId,
                title = title,
                description = description,
                riskLevel = riskLevel.name,
                status = ProposalStatus.PENDING.name,
                payload = payload,
                expiresAt = wholeSecondsIso(Instant.now().plusSeconds(PROPOSAL_TTL_SECONDS)),
                syncState = SYNC_PENDING,
            )
            actionProposalDao.insert(entity)
            DbResult.Success(entity)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to create action proposal (${e.javaClass.simpleName})")
            DbResult.Failure("Failed to record the request: ${e.message ?: e.javaClass.simpleName}")
        }
    }

    suspend fun getActionProposal(id: String): DbResult<ActionProposalEntity> = withContext(Dispatchers.IO) {
        try {
            actionProposalDao.getById(id)?.let { DbResult.Success(it) } ?: DbResult.Failure("Request not found.")
        } catch (e: Exception) {
            Log.e(TAG, "Failed to load action proposal (${e.javaClass.simpleName})")
            DbResult.Failure("Failed to load the request: ${e.message ?: e.javaClass.simpleName}")
        }
    }

    /** Saves [next] only if the row is still in [current]'s status. Fails if anything else moved it on. */
    suspend fun updateActionProposalState(
        current: ActionProposalEntity,
        next: ActionProposalEntity,
    ): DbResult<ActionProposalEntity> = withContext(Dispatchers.IO) {
        try {
            val changed = actionProposalDao.updateStatus(
                id = current.id,
                expectedStatus = current.status,
                status = next.status,
                resultMessage = next.resultMessage,
                approvedAt = next.approvedAt,
                executedAt = next.executedAt,
                verifiedAt = next.verifiedAt,
            )
            if (changed == 1) DbResult.Success(next) else DbResult.Failure("This request was already handled.")
        } catch (e: Exception) {
            Log.e(TAG, "Failed to update action proposal (${e.javaClass.simpleName})")
            DbResult.Failure("Failed to update the request: ${e.message ?: e.javaClass.simpleName}")
        }
    }

    suspend fun expireStaleProposals(): DbResult<Unit> = withContext(Dispatchers.IO) {
        try {
            val now = wholeSecondsIso(Instant.now())
            actionProposalDao.expireStaleProposals(now)
            actionProposalDao.failInterruptedProposals(now)
            DbResult.Success(Unit)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to expire action proposals (${e.javaClass.simpleName})")
            DbResult.Failure("Failed to refresh requests: ${e.message ?: e.javaClass.simpleName}")
        }
    }

    /** Whole seconds, because expires_at is compared as text and that needs a fixed length. */
    private fun wholeSecondsIso(instant: Instant): String = instant.truncatedTo(ChronoUnit.SECONDS).toString()

    // --- Helpers ---

    private fun MessageEntity.toChatMessage(): ChatMessage {
        val role = when (senderType) {
            "user" -> MessageRole.USER
            "assistant" -> MessageRole.ASSISTANT
            else -> MessageRole.SYSTEM
        }
        var persona = if (agentId == DEFAULT_USER_ID) "alice" else agentId
        var provider: AiProvider? = null
        var model: String? = null
        var localImagePath: String? = null
        var isLocalNotice = false
        val fallbackNotes = mutableListOf<String>()

        try {
            val json = JSONObject(metadata)
            persona = json.optString("personaId", persona).ifBlank { persona }
            val provName = json.optString("providerUsed", "")
            if (provName.isNotEmpty()) {
                provider = AiProvider.entries.firstOrNull { it.name == provName }
            }
            model = json.optString("modelUsed", "").ifBlank { null }
            localImagePath = json.optString("localImagePath", "").ifBlank { null }
            isLocalNotice = json.optBoolean("localNotice", false)
            val notesArr = json.optJSONArray("fallbackNotes")
            if (notesArr != null) {
                for (i in 0 until notesArr.length()) {
                    fallbackNotes += notesArr.optString(i)
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Malformed message metadata (${e.javaClass.simpleName})")
        }

        return ChatMessage(
            id = id,
            role = role,
            personaId = persona,
            text = content,
            imageUri = localImagePath,
            imageMime = if (localImagePath != null) "image/jpeg" else null,
            providerUsed = provider,
            modelUsed = model,
            fallbackNotes = fallbackNotes,
            isLocalNotice = isLocalNotice,
        )
    }

    private fun extractLocalImagePath(metadata: String): String? {
        return try {
            JSONObject(metadata).optString("localImagePath", "").ifBlank { null }
        } catch (e: Exception) {
            Log.w(TAG, "Malformed message metadata while reading localImagePath (${e.javaClass.simpleName})")
            null
        }
    }

    companion object {
        private const val TAG = "WaifuRepository"
        const val DEFAULT_CONVERSATION_ID = "default-shared-thread"
        private const val PROPOSAL_TTL_SECONDS = 900L // 15 min, spec section 4
    }
}
