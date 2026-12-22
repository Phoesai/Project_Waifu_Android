package com.phoesai.waifuagent.data.db

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import java.time.Instant
import java.util.UUID

const val DEFAULT_USER_ID = "master"
const val SYNC_PENDING = "PENDING"
const val SYNC_SYNCED = "SYNCED"
const val SYNC_CONFLICT = "CONFLICT"

fun newUuid(): String = UUID.randomUUID().toString()
fun nowIsoUtc(): String = Instant.now().toString()

/**
 * 1. `memory_records` — 8-level numeric memory (0..7).
 * Level 0 (System & Safety Invariants) is read-only to user/AI/extractor APIs.
 */
@Entity(
    tableName = "memory_records",
    indices = [
        Index(value = ["level", "deleted_at"]),
        Index(value = ["sync_state"]),
    ],
)
data class MemoryRecordEntity(
    @PrimaryKey
    @ColumnInfo(name = "id") val id: String = newUuid(),
    @ColumnInfo(name = "user_id") val userId: String = DEFAULT_USER_ID,
    @ColumnInfo(name = "level") val level: Int,
    @ColumnInfo(name = "title") val title: String,
    @ColumnInfo(name = "content") val content: String,
    @ColumnInfo(name = "tags") val tags: String = "[]",
    @ColumnInfo(name = "importance") val importance: Int = 5,
    @ColumnInfo(name = "decay_rate") val decayRate: Double = 0.05,
    @ColumnInfo(name = "access_count") val accessCount: Int = 0,
    @ColumnInfo(name = "last_accessed_at") val lastAccessedAt: String? = null,
    @ColumnInfo(name = "source_persona") val sourcePersona: String = "alice",
    @ColumnInfo(name = "embedding") val embedding: String? = null,
    @ColumnInfo(name = "metadata") val metadata: String = "{}",
    @ColumnInfo(name = "created_at") val createdAt: String = nowIsoUtc(),
    @ColumnInfo(name = "updated_at") val updatedAt: String = nowIsoUtc(),
    @ColumnInfo(name = "deleted_at") val deletedAt: String? = null,
    @ColumnInfo(name = "sync_state") val syncState: String = SYNC_PENDING,
)

/**
 * 2. `conversations` — shared or persona-scoped conversation threads.
 */
@Entity(
    tableName = "conversations",
    indices = [Index(value = ["sync_state"])],
)
data class ConversationEntity(
    @PrimaryKey
    @ColumnInfo(name = "id") val id: String = newUuid(),
    @ColumnInfo(name = "user_id") val userId: String = DEFAULT_USER_ID,
    @ColumnInfo(name = "agent_id") val agentId: String = "alice",
    @ColumnInfo(name = "title") val title: String = "Default Thread",
    @ColumnInfo(name = "metadata") val metadata: String = "{}",
    @ColumnInfo(name = "created_at") val createdAt: String = nowIsoUtc(),
    @ColumnInfo(name = "updated_at") val updatedAt: String = nowIsoUtc(),
    @ColumnInfo(name = "deleted_at") val deletedAt: String? = null,
    @ColumnInfo(name = "sync_state") val syncState: String = SYNC_PENDING,
)

/**
 * 3. `messages` — individual turns inside a conversation.
 * User turns use `agent_id = "master"` so threads share across personas.
 */
@Entity(
    tableName = "messages",
    foreignKeys = [
        ForeignKey(
            entity = ConversationEntity::class,
            parentColumns = ["id"],
            childColumns = ["conversation_id"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [
        Index(value = ["conversation_id"]),
        Index(value = ["sync_state"]),
    ],
)
data class MessageEntity(
    @PrimaryKey
    @ColumnInfo(name = "id") val id: String = newUuid(),
    @ColumnInfo(name = "conversation_id") val conversationId: String,
    @ColumnInfo(name = "user_id") val userId: String = DEFAULT_USER_ID,
    @ColumnInfo(name = "sender_type") val senderType: String,
    @ColumnInfo(name = "agent_id") val agentId: String,
    @ColumnInfo(name = "content") val content: String,
    @ColumnInfo(name = "burmese_translation") val burmeseTranslation: String? = null,
    @ColumnInfo(name = "audio_url") val audioUrl: String? = null,
    @ColumnInfo(name = "metadata") val metadata: String = "{}",
    @ColumnInfo(name = "created_at") val createdAt: String = nowIsoUtc(),
    @ColumnInfo(name = "deleted_at") val deletedAt: String? = null,
    @ColumnInfo(name = "sync_state") val syncState: String = SYNC_PENDING,
)

/**
 * 4. `tasks` — Assistant task list with status & priority.
 */
@Entity(
    tableName = "tasks",
    indices = [
        Index(value = ["status", "deleted_at"]),
        Index(value = ["sync_state"]),
    ],
)
data class TaskEntity(
    @PrimaryKey
    @ColumnInfo(name = "id") val id: String = newUuid(),
    @ColumnInfo(name = "user_id") val userId: String = DEFAULT_USER_ID,
    @ColumnInfo(name = "project_id") val projectId: String? = null,
    @ColumnInfo(name = "title") val title: String,
    @ColumnInfo(name = "description") val description: String? = null,
    @ColumnInfo(name = "status") val status: String = "INBOX",
    @ColumnInfo(name = "priority") val priority: String = "MEDIUM",
    @ColumnInfo(name = "due_date") val dueDate: String? = null,
    @ColumnInfo(name = "assigned_persona") val assignedPersona: String? = null,
    @ColumnInfo(name = "metadata") val metadata: String = "{}",
    @ColumnInfo(name = "created_at") val createdAt: String = nowIsoUtc(),
    @ColumnInfo(name = "updated_at") val updatedAt: String = nowIsoUtc(),
    @ColumnInfo(name = "deleted_at") val deletedAt: String? = null,
    @ColumnInfo(name = "sync_state") val syncState: String = SYNC_PENDING,
)

/**
 * 5. `subtasks` — child checklist items belonging to a task.
 */
@Entity(
    tableName = "subtasks",
    foreignKeys = [
        ForeignKey(
            entity = TaskEntity::class,
            parentColumns = ["id"],
            childColumns = ["task_id"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [
        Index(value = ["task_id"]),
        Index(value = ["sync_state"]),
    ],
)
data class SubtaskEntity(
    @PrimaryKey
    @ColumnInfo(name = "id") val id: String = newUuid(),
    @ColumnInfo(name = "task_id") val taskId: String,
    @ColumnInfo(name = "title") val title: String,
    @ColumnInfo(name = "completed") val completed: Boolean = false,
    @ColumnInfo(name = "sort_order") val sortOrder: Int = 0,
    @ColumnInfo(name = "created_at") val createdAt: String = nowIsoUtc(),
    @ColumnInfo(name = "updated_at") val updatedAt: String = nowIsoUtc(),
    @ColumnInfo(name = "deleted_at") val deletedAt: String? = null,
    @ColumnInfo(name = "sync_state") val syncState: String = SYNC_PENDING,
)

/**
 * 6. `reminders` — storage/DAO ready; actual AlarmManager scheduling arrives in P1-5.
 */
@Entity(
    tableName = "reminders",
    indices = [Index(value = ["sync_state"])],
)
data class ReminderEntity(
    @PrimaryKey
    @ColumnInfo(name = "id") val id: String = newUuid(),
    @ColumnInfo(name = "user_id") val userId: String = DEFAULT_USER_ID,
    @ColumnInfo(name = "title") val title: String,
    @ColumnInfo(name = "description") val description: String? = null,
    @ColumnInfo(name = "reminder_time") val reminderTime: String,
    @ColumnInfo(name = "completed") val completed: Boolean = false,
    @ColumnInfo(name = "agent_id") val agentId: String = "alice",
    @ColumnInfo(name = "metadata") val metadata: String = "{}",
    @ColumnInfo(name = "created_at") val createdAt: String = nowIsoUtc(),
    @ColumnInfo(name = "updated_at") val updatedAt: String = nowIsoUtc(),
    @ColumnInfo(name = "deleted_at") val deletedAt: String? = null,
    @ColumnInfo(name = "sync_state") val syncState: String = SYNC_PENDING,
)

/**
 * 7. `knowledge_objects` — structured reference notes & docs.
 */
@Entity(
    tableName = "knowledge_objects",
    indices = [Index(value = ["sync_state"])],
)
data class KnowledgeObjectEntity(
    @PrimaryKey
    @ColumnInfo(name = "id") val id: String = newUuid(),
    @ColumnInfo(name = "user_id") val userId: String = DEFAULT_USER_ID,
    @ColumnInfo(name = "title") val title: String,
    @ColumnInfo(name = "category") val category: String = "general",
    @ColumnInfo(name = "content") val content: String,
    @ColumnInfo(name = "tags") val tags: String = "[]",
    @ColumnInfo(name = "author_persona") val authorPersona: String = "alice",
    @ColumnInfo(name = "metadata") val metadata: String = "{}",
    @ColumnInfo(name = "created_at") val createdAt: String = nowIsoUtc(),
    @ColumnInfo(name = "updated_at") val updatedAt: String = nowIsoUtc(),
    @ColumnInfo(name = "deleted_at") val deletedAt: String? = null,
    @ColumnInfo(name = "sync_state") val syncState: String = SYNC_PENDING,
)

/**
 * 8. `decision_logs` — recorded architectural/life decisions & rationale.
 */
@Entity(
    tableName = "decision_logs",
    indices = [Index(value = ["sync_state"])],
)
data class DecisionLogEntity(
    @PrimaryKey
    @ColumnInfo(name = "id") val id: String = newUuid(),
    @ColumnInfo(name = "user_id") val userId: String = DEFAULT_USER_ID,
    @ColumnInfo(name = "title") val title: String,
    @ColumnInfo(name = "decision") val decision: String,
    @ColumnInfo(name = "rationale") val rationale: String,
    @ColumnInfo(name = "alternatives_considered") val alternativesConsidered: String = "[]",
    @ColumnInfo(name = "approved_by") val approvedBy: String = DEFAULT_USER_ID,
    @ColumnInfo(name = "impact_level") val impactLevel: String = "MEDIUM",
    @ColumnInfo(name = "metadata") val metadata: String = "{}",
    @ColumnInfo(name = "created_at") val createdAt: String = nowIsoUtc(),
    @ColumnInfo(name = "sync_state") val syncState: String = SYNC_PENDING,
)

/**
 * 9. `action_proposals` — schema/DAO ready; overlay execution arrives in P1-7.
 */
@Entity(
    tableName = "action_proposals",
    indices = [
        Index(value = ["status"]),
        Index(value = ["sync_state"]),
    ],
)
data class ActionProposalEntity(
    @PrimaryKey
    @ColumnInfo(name = "id") val id: String = newUuid(),
    @ColumnInfo(name = "user_id") val userId: String = DEFAULT_USER_ID,
    @ColumnInfo(name = "persona_id") val personaId: String,
    @ColumnInfo(name = "tool_id") val toolId: String,
    @ColumnInfo(name = "title") val title: String,
    @ColumnInfo(name = "description") val description: String,
    @ColumnInfo(name = "risk_level") val riskLevel: String,
    @ColumnInfo(name = "status") val status: String = "PENDING",
    @ColumnInfo(name = "payload") val payload: String = "{}",
    @ColumnInfo(name = "result_message") val resultMessage: String? = null,
    @ColumnInfo(name = "expires_at") val expiresAt: String,
    @ColumnInfo(name = "approved_at") val approvedAt: String? = null,
    @ColumnInfo(name = "executed_at") val executedAt: String? = null,
    @ColumnInfo(name = "verified_at") val verifiedAt: String? = null,
    @ColumnInfo(name = "created_at") val createdAt: String = nowIsoUtc(),
    @ColumnInfo(name = "sync_state") val syncState: String = SYNC_PENDING,
)

/**
 * 10. `master_profile` — user profile & persona settings synced with AppSettingsRepository.
 */
@Entity(
    tableName = "master_profile",
    indices = [Index(value = ["sync_state"])],
)
data class MasterProfileEntity(
    @PrimaryKey
    @ColumnInfo(name = "id") val id: String = "master-profile",
    @ColumnInfo(name = "user_id") val userId: String = DEFAULT_USER_ID,
    @ColumnInfo(name = "name") val name: String = "Master",
    @ColumnInfo(name = "callsign") val callsign: String = "MASTER",
    @ColumnInfo(name = "preferred_language") val preferredLanguage: String = "my-MM",
    @ColumnInfo(name = "voice_language") val voiceLanguage: String = "my-MM",
    @ColumnInfo(name = "active_character") val activeCharacter: String = "alice",
    @ColumnInfo(name = "auto_speak") val autoSpeak: Boolean = true,
    @ColumnInfo(name = "timezone") val timezone: String = "Asia/Yangon",
    @ColumnInfo(name = "settings") val settings: String = "{}",
    @ColumnInfo(name = "updated_at") val updatedAt: String = nowIsoUtc(),
    @ColumnInfo(name = "sync_state") val syncState: String = SYNC_PENDING,
)
