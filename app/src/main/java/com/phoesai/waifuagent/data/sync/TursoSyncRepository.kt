package com.phoesai.waifuagent.data.sync

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import com.phoesai.waifuagent.core.SyncPushResult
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
import com.phoesai.waifuagent.data.db.SYNC_SYNCED
import com.phoesai.waifuagent.data.db.SubtaskEntity
import com.phoesai.waifuagent.data.db.TaskEntity
import com.phoesai.waifuagent.data.db.WaifuDatabase
import com.phoesai.waifuagent.data.security.SecretId
import com.phoesai.waifuagent.data.security.SecretResult
import com.phoesai.waifuagent.data.security.SecretStore
import java.time.Instant
import java.time.temporal.ChronoUnit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONObject

enum class SyncPhase { IDLE, OFFLINE, PENDING, TESTING, SYNCING, OK, ERROR }

data class SyncUiState(
    val phase: SyncPhase = SyncPhase.OFFLINE,
    val lastSyncAt: String? = null,
    val lastSummary: String? = null,
    val lastError: String? = null,
    val lastTestResult: String? = null,
    val pendingChanges: Int = 0,
)

/**
 * Combines base [SyncUiState] with the real Room `SYNC_PENDING` row count.
 * Preserves [SyncPhase.TESTING], [SyncPhase.SYNCING], [SyncPhase.ERROR], and [SyncPhase.OFFLINE].
 */
internal fun mergeSyncUiState(
    current: SyncUiState,
    pendingCount: Int,
): SyncUiState {
    val effectivePhase = when {
        current.phase == SyncPhase.TESTING ||
            current.phase == SyncPhase.SYNCING ||
            current.phase == SyncPhase.ERROR -> current.phase
        pendingCount > 0 && current.phase != SyncPhase.OFFLINE -> SyncPhase.PENDING
        else -> current.phase
    }
    return current.copy(
        phase = effectivePhase,
        pendingChanges = pendingCount,
    )
}

/**
 * Resolves the cold-start [SyncPhase] from persisted sync metadata.
 * Defaults to [SyncPhase.OFFLINE] when no prior sync or error exists so unconfigured
 * startups stay honest until credentials/connectivity are verified.
 */
internal fun resolveInitialSyncPhase(
    lastError: String?,
    lastSyncAt: String?,
): SyncPhase = when {
    lastError != null -> SyncPhase.ERROR
    lastSyncAt != null -> SyncPhase.OK
    else -> SyncPhase.OFFLINE
}

/**
 * Merges an async credential-presence check into [SyncUiState].
 * Never overrides active [SyncPhase.TESTING], [SyncPhase.SYNCING], or [SyncPhase.ERROR].
 * Missing credentials always transition to [SyncPhase.OFFLINE] with `lastError = null`.
 */
internal fun applyCredentialStatus(
    current: SyncUiState,
    credentialsPresent: Boolean,
): SyncUiState {
    if (current.phase == SyncPhase.TESTING ||
        current.phase == SyncPhase.SYNCING ||
        current.phase == SyncPhase.ERROR
    ) {
        return current
    }
    return if (credentialsPresent) {
        if (current.phase == SyncPhase.OFFLINE) {
            current.copy(phase = if (current.lastSyncAt != null) SyncPhase.OK else SyncPhase.IDLE)
        } else {
            current
        }
    } else {
        current.copy(phase = SyncPhase.OFFLINE, lastError = null)
    }
}

/**
 * Maps a raw [TursoResult] sync outcome to the shared [SyncPushResult] model in `:core`.
 */
internal fun mapTursoSyncToPushResult(
    result: TursoResult<String>,
    missingCredentials: Boolean = false,
    cause: Throwable? = null,
): SyncPushResult = when {
    result is TursoResult.Success -> SyncPushResult.Synced(result.value)
    missingCredentials -> SyncPushResult.SkippedOffline
    else -> {
        val failure = result as TursoResult.Failure
        SyncPushResult.Failed(cause ?: IllegalStateException(failure.message))
    }
}

private class SyncCounters {
    var pushed = 0
    var pulled = 0
    var updated = 0
    var conflictsResolved = 0
    var skipped = 0

    fun format(): String = buildString {
        append("Pushed $pushed · Pulled $pulled · Updated $updated")
        if (conflictsResolved > 0) append(" · LWW $conflictsResolved")
        if (skipped > 0) append(" · Skipped $skipped")
    }
}

private data class TursoCredentials(val url: String, val token: String)

private sealed interface CredentialsResult {
    data class Present(val credentials: TursoCredentials) : CredentialsResult
    data class Missing(val message: String) : CredentialsResult
    data class Error(val message: String) : CredentialsResult
}

/**
 * Manual, offline-first Turso (`libSQL`) sync engine over HTTPS `/v2/pipeline`.
 *
 * Sync invariants:
 * - Room SQLite stays the primary offline-first source of truth.
 * - Pull runs before Push with Last-Write-Wins (comparing `java.time.Instant`).
 * - Level 0 memory invariants are never overwritten or deleted by remote data.
 * - `messages.metadata.localImagePath` stays strictly local to this device.
 * - `sync_state = 'SYNCED'` is set only when the row's timestamp/state matches what was pushed.
 * - Zero fake `"SYNCED"` status on missing credentials, Keystore errors, or HTTP/SQL errors.
 */
class TursoSyncRepository(
    context: Context,
    private val db: WaifuDatabase,
    private val secretStore: SecretStore,
    private val client: TursoClient = TursoClient(),
) {
    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val mutex = Mutex()

    private val _state = MutableStateFlow(loadPersistedState())
    val state: StateFlow<SyncUiState> = _state.asStateFlow()

    /**
     * Observes [SyncUiState] combined with the live Room `SYNC_PENDING` row count.
     */
    fun observeUiState(
        pendingSyncCount: Flow<Int>,
        scope: CoroutineScope,
    ): StateFlow<SyncUiState> = combine(_state, pendingSyncCount, ::mergeSyncUiState)
        .stateIn(
            scope = scope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = _state.value,
        )

    /**
     * Checks whether Turso credentials are configured off the Main Thread without
     * overwriting active [SyncPhase.TESTING], [SyncPhase.SYNCING], or [SyncPhase.ERROR] states.
     */
    suspend fun refreshCredentialStatus() = withContext(Dispatchers.IO) {
        val initial = _state.value
        if (initial.phase == SyncPhase.TESTING ||
            initial.phase == SyncPhase.SYNCING ||
            initial.phase == SyncPhase.ERROR
        ) {
            return@withContext
        }
        when (readCredentials()) {
            is CredentialsResult.Missing -> {
                val updated = applyCredentialStatus(_state.value, credentialsPresent = false)
                if (updated != _state.value) {
                    prefs.edit().remove(KEY_LAST_ERROR).apply()
                    _state.value = updated
                }
            }
            is CredentialsResult.Present -> {
                _state.value = applyCredentialStatus(_state.value, credentialsPresent = true)
            }
            is CredentialsResult.Error -> Unit
        }
    }

    suspend fun testConnection(): TursoResult<Unit> = withContext(Dispatchers.IO) {
        if (!mutex.tryLock()) {
            return@withContext TursoResult.Failure("Sync or connection test already running.")
        }
        try {
            _state.value = _state.value.copy(phase = SyncPhase.TESTING, lastError = null, lastTestResult = null)
            val creds = when (val c = readCredentials()) {
                is CredentialsResult.Missing -> {
                    markOfflineUnconfigured()
                    return@withContext TursoResult.Failure(c.message)
                }
                is CredentialsResult.Error -> {
                    failTest(c.message)
                    return@withContext TursoResult.Failure(c.message)
                }
                is CredentialsResult.Present -> c.credentials
            }
            when (val res = client.ping(creds.url, creds.token)) {
                is TursoResult.Failure -> {
                    failTest(res.message)
                    res
                }
                is TursoResult.Success -> {
                    val okMsg = "Connected (SELECT 1 ok at ${nowTruncatedIso()})"
                    prefs.edit()
                        .putString(KEY_LAST_TEST, okMsg)
                        .remove(KEY_LAST_ERROR)
                        .apply()
                    _state.value = _state.value.copy(
                        phase = SyncPhase.OK,
                        lastTestResult = okMsg,
                        lastError = null,
                    )
                    TursoResult.Success(Unit)
                }
            }
        } catch (e: CancellationException) {
            _state.value = _state.value.copy(phase = SyncPhase.IDLE)
            throw e
        } finally {
            mutex.unlock()
        }
    }

    suspend fun syncNow(fullPull: Boolean = false): TursoResult<String> =
        syncInternal(fullPull).second

    /**
     * Runs a sync pass and returns the shared pure-Kotlin [SyncPushResult] outcome.
     * - Successful sync -> [SyncPushResult.Synced]
     * - Missing/unconfigured credentials -> [SyncPushResult.SkippedOffline] (phase = [SyncPhase.OFFLINE])
     * - Real Keystore/HTTP/SQL/unexpected errors -> [SyncPushResult.Failed]
     */
    suspend fun syncPush(fullPull: Boolean = false): SyncPushResult =
        syncInternal(fullPull).first

    private suspend fun syncInternal(fullPull: Boolean): Pair<SyncPushResult, TursoResult<String>> =
        withContext(Dispatchers.IO) {
            if (!mutex.tryLock()) {
                val failure = TursoResult.Failure("Sync already running.")
                return@withContext mapTursoSyncToPushResult(failure) to failure
            }
            try {
                _state.value = _state.value.copy(phase = SyncPhase.SYNCING, lastError = null)
                val creds = when (val c = readCredentials()) {
                    is CredentialsResult.Missing -> {
                        markOfflineUnconfigured()
                        val failure = TursoResult.Failure(c.message)
                        return@withContext mapTursoSyncToPushResult(failure, missingCredentials = true) to failure
                    }
                    is CredentialsResult.Error -> {
                        failSync(c.message)
                        val failure = TursoResult.Failure(c.message)
                        return@withContext mapTursoSyncToPushResult(failure) to failure
                    }
                    is CredentialsResult.Present -> c.credentials
                }

                // 1. Ensure all 10 tables exist on Turso (snake_case, parent-first order).
                when (val ddl = client.executePipeline(creds.url, creds.token, SCHEMA_STATEMENTS)) {
                    is TursoResult.Failure -> {
                        failSync("Schema init failed: ${ddl.message}")
                        return@withContext mapTursoSyncToPushResult(ddl) to ddl
                    }
                    is TursoResult.Success -> Unit
                }

                val syncStartIso = nowTruncatedIso()
                val cursor = if (fullPull) null else computePullCursor(_state.value.lastSyncAt)
                val counters = SyncCounters()

                // 2. Pull remote changes first (parent-first order for FK integrity).
                val pullErr = pullAllTables(creds, cursor, counters)
                if (pullErr != null) {
                    failSync(pullErr)
                    val failure = TursoResult.Failure(pullErr)
                    return@withContext mapTursoSyncToPushResult(failure) to failure
                }

                // 3. Push remaining local PENDING rows (parent-first order).
                val pushErr = pushAllTables(creds, counters)
                if (pushErr != null) {
                    failSync(pushErr)
                    val failure = TursoResult.Failure(pushErr)
                    return@withContext mapTursoSyncToPushResult(failure) to failure
                }

                val summary = counters.format()
                prefs.edit()
                    .putString(KEY_LAST_SYNC_AT, syncStartIso)
                    .putString(KEY_LAST_SUMMARY, summary)
                    .remove(KEY_LAST_ERROR)
                    .apply()

                _state.value = _state.value.copy(
                    phase = SyncPhase.OK,
                    lastSyncAt = syncStartIso,
                    lastSummary = summary,
                    lastError = null,
                )
                val success = TursoResult.Success(summary)
                mapTursoSyncToPushResult(success) to success
            } catch (e: CancellationException) {
                _state.value = _state.value.copy(phase = SyncPhase.IDLE)
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Unexpected sync error (${e.javaClass.simpleName})")
                val msg = "Sync failed (${e.javaClass.simpleName})."
                failSync(msg)
                val failure = TursoResult.Failure(msg)
                mapTursoSyncToPushResult(failure, cause = e) to failure
            } finally {
                mutex.unlock()
            }
        }

    // --- Pull ---

    private suspend fun pullAllTables(
        creds: TursoCredentials,
        cursor: String?,
        counters: SyncCounters,
    ): String? {
        pullMemories(creds, cursor, counters)?.let { return it }
        pullConversations(creds, cursor, counters)?.let { return it }
        pullMessages(creds, cursor, counters)?.let { return it }
        pullTasks(creds, cursor, counters)?.let { return it }
        pullSubtasks(creds, cursor, counters)?.let { return it }
        pullReminders(creds, cursor, counters)?.let { return it }
        pullKnowledge(creds, cursor, counters)?.let { return it }
        pullDecisions(creds, cursor, counters)?.let { return it }
        pullActionProposals(creds, cursor, counters)?.let { return it }
        pullMasterProfile(creds, cursor, counters)?.let { return it }
        return null
    }

    private suspend fun pullPaginated(
        creds: TursoCredentials,
        table: String,
        columnsSql: String,
        whereSql: String?,
        whereArgs: List<TursoArg>,
        orderBySql: String,
        onRow: suspend (Map<String, TursoCell>) -> Unit,
    ): String? {
        for (page in 0 until MAX_PAGES_PER_TABLE) {
            val offset = page * PAGE_SIZE
            val sql = buildString {
                append("SELECT $columnsSql FROM $table")
                if (!whereSql.isNullOrBlank()) append(" WHERE $whereSql")
                append(" ORDER BY $orderBySql LIMIT $PAGE_SIZE OFFSET $offset")
            }
            val res = client.executePipeline(
                creds.url,
                creds.token,
                listOf(TursoStatement(sql, whereArgs)),
            )
            val rows = when (res) {
                is TursoResult.Failure -> return "Pull $table failed: ${res.message}"
                is TursoResult.Success -> res.value.firstOrNull()?.rows.orEmpty()
            }
            for (row in rows) onRow(row)
            if (rows.size < PAGE_SIZE) break
        }
        return null
    }

    private suspend fun pullMemories(
        creds: TursoCredentials,
        cursor: String?,
        counters: SyncCounters,
    ): String? = pullPaginated(
        creds = creds,
        table = "memory_records",
        columnsSql = MEMORY_COLS,
        whereSql = if (cursor != null) "updated_at >= ?" else null,
        whereArgs = if (cursor != null) listOf(TursoArg.Text(cursor)) else emptyList(),
        orderBySql = "updated_at ASC, id ASC",
    ) { row ->
        val remote = MemoryRecordEntity(
            id = row["id"]?.asString().orEmpty(),
            userId = row["user_id"]?.asString(DEFAULT_USER_ID) ?: DEFAULT_USER_ID,
            level = row["level"]?.asInt(3) ?: 3,
            title = row["title"]?.asString().orEmpty(),
            content = row["content"]?.asString().orEmpty(),
            tags = row["tags"]?.asString("[]") ?: "[]",
            importance = row["importance"]?.asInt(5) ?: 5,
            decayRate = row["decay_rate"]?.asDouble(0.05) ?: 0.05,
            accessCount = row["access_count"]?.asInt(0) ?: 0,
            lastAccessedAt = row["last_accessed_at"]?.asNullableString(),
            sourcePersona = row["source_persona"]?.asString("alice") ?: "alice",
            embedding = row["embedding"]?.asNullableString(),
            metadata = row["metadata"]?.asString("{}") ?: "{}",
            createdAt = row["created_at"]?.asString(nowTruncatedIso()) ?: nowTruncatedIso(),
            updatedAt = row["updated_at"]?.asString(nowTruncatedIso()) ?: nowTruncatedIso(),
            deletedAt = row["deleted_at"]?.asNullableString(),
            syncState = SYNC_SYNCED,
        )
        // Strict safety invariant: remote sync can never create, modify, or delete L0 invariants.
        if (remote.id.isBlank() || remote.level == 0) {
            counters.skipped++
            return@pullPaginated
        }
        val local = db.memoryDao().getById(remote.id)
        if (local?.level == 0) {
            counters.skipped++
            return@pullPaginated
        }
        if (local == null) {
            db.memoryDao().upsertFromRemote(remote)
            counters.pulled++
        } else if (shouldAcceptRemote(local.syncState, local.updatedAt, remote.updatedAt, counters)) {
            db.memoryDao().upsertFromRemote(remote)
            counters.updated++
        }
    }

    private suspend fun pullConversations(
        creds: TursoCredentials,
        cursor: String?,
        counters: SyncCounters,
    ): String? = pullPaginated(
        creds = creds,
        table = "conversations",
        columnsSql = CONV_COLS,
        whereSql = if (cursor != null) "updated_at >= ?" else null,
        whereArgs = if (cursor != null) listOf(TursoArg.Text(cursor)) else emptyList(),
        orderBySql = "updated_at ASC, id ASC",
    ) { row ->
        val remote = ConversationEntity(
            id = row["id"]?.asString().orEmpty(),
            userId = row["user_id"]?.asString(DEFAULT_USER_ID) ?: DEFAULT_USER_ID,
            agentId = row["agent_id"]?.asString("alice") ?: "alice",
            title = row["title"]?.asString("Default Thread") ?: "Default Thread",
            metadata = row["metadata"]?.asString("{}") ?: "{}",
            createdAt = row["created_at"]?.asString(nowTruncatedIso()) ?: nowTruncatedIso(),
            updatedAt = row["updated_at"]?.asString(nowTruncatedIso()) ?: nowTruncatedIso(),
            deletedAt = row["deleted_at"]?.asNullableString(),
            syncState = SYNC_SYNCED,
        )
        if (remote.id.isBlank()) return@pullPaginated
        val local = db.conversationDao().getAnyById(remote.id)
        if (local == null) {
            db.conversationDao().upsertFromRemote(remote)
            counters.pulled++
        } else if (shouldAcceptRemote(local.syncState, local.updatedAt, remote.updatedAt, counters)) {
            db.conversationDao().upsertFromRemote(remote)
            counters.updated++
        }
    }

    private suspend fun pullMessages(
        creds: TursoCredentials,
        cursor: String?,
        counters: SyncCounters,
    ): String? = pullPaginated(
        creds = creds,
        table = "messages",
        columnsSql = MSG_COLS,
        whereSql = if (cursor != null) "created_at >= ? OR (deleted_at IS NOT NULL AND deleted_at >= ?)" else null,
        whereArgs = if (cursor != null) listOf(TursoArg.Text(cursor), TursoArg.Text(cursor)) else emptyList(),
        orderBySql = "created_at ASC, id ASC",
    ) { row ->
        val id = row["id"]?.asString().orEmpty()
        val convId = row["conversation_id"]?.asString().orEmpty()
        if (id.isBlank() || convId.isBlank()) return@pullPaginated
        if (db.conversationDao().getAnyById(convId) == null) {
            counters.skipped++
            return@pullPaginated
        }
        val remoteMeta = row["metadata"]?.asString("{}") ?: "{}"
        val remoteDeletedAt = row["deleted_at"]?.asNullableString()
        val local = db.messageDao().getById(id)
        val mergedMeta = mergeLocalImagePath(remoteMeta, local?.metadata)
        val remote = MessageEntity(
            id = id,
            conversationId = convId,
            userId = row["user_id"]?.asString(DEFAULT_USER_ID) ?: DEFAULT_USER_ID,
            senderType = row["sender_type"]?.asString("assistant") ?: "assistant",
            agentId = row["agent_id"]?.asString("alice") ?: "alice",
            content = row["content"]?.asString().orEmpty(),
            burmeseTranslation = row["burmese_translation"]?.asNullableString(),
            audioUrl = row["audio_url"]?.asNullableString(),
            metadata = mergedMeta,
            createdAt = row["created_at"]?.asString(nowTruncatedIso()) ?: nowTruncatedIso(),
            deletedAt = remoteDeletedAt ?: local?.deletedAt,
            syncState = SYNC_SYNCED,
        )
        if (local == null) {
            db.messageDao().upsertFromRemote(remote)
            counters.pulled++
        } else if (local.deletedAt == null && remoteDeletedAt != null) {
            db.messageDao().upsertFromRemote(remote)
            counters.updated++
        } else if (local.syncState != SYNC_PENDING && local.deletedAt == remote.deletedAt && local.content != remote.content) {
            db.messageDao().upsertFromRemote(remote)
            counters.updated++
        }
    }

    private suspend fun pullTasks(
        creds: TursoCredentials,
        cursor: String?,
        counters: SyncCounters,
    ): String? = pullPaginated(
        creds = creds,
        table = "tasks",
        columnsSql = TASK_COLS,
        whereSql = if (cursor != null) "updated_at >= ?" else null,
        whereArgs = if (cursor != null) listOf(TursoArg.Text(cursor)) else emptyList(),
        orderBySql = "updated_at ASC, id ASC",
    ) { row ->
        val remote = TaskEntity(
            id = row["id"]?.asString().orEmpty(),
            userId = row["user_id"]?.asString(DEFAULT_USER_ID) ?: DEFAULT_USER_ID,
            projectId = row["project_id"]?.asNullableString(),
            title = row["title"]?.asString().orEmpty(),
            description = row["description"]?.asNullableString(),
            status = row["status"]?.asString("INBOX") ?: "INBOX",
            priority = row["priority"]?.asString("MEDIUM") ?: "MEDIUM",
            dueDate = row["due_date"]?.asNullableString(),
            assignedPersona = row["assigned_persona"]?.asNullableString(),
            metadata = row["metadata"]?.asString("{}") ?: "{}",
            createdAt = row["created_at"]?.asString(nowTruncatedIso()) ?: nowTruncatedIso(),
            updatedAt = row["updated_at"]?.asString(nowTruncatedIso()) ?: nowTruncatedIso(),
            deletedAt = row["deleted_at"]?.asNullableString(),
            syncState = SYNC_SYNCED,
        )
        if (remote.id.isBlank()) return@pullPaginated
        val local = db.taskDao().getById(remote.id)
        if (local == null) {
            db.taskDao().upsertFromRemote(remote)
            counters.pulled++
        } else if (shouldAcceptRemote(local.syncState, local.updatedAt, remote.updatedAt, counters)) {
            db.taskDao().upsertFromRemote(remote)
            counters.updated++
        }
    }

    private suspend fun pullSubtasks(
        creds: TursoCredentials,
        cursor: String?,
        counters: SyncCounters,
    ): String? = pullPaginated(
        creds = creds,
        table = "subtasks",
        columnsSql = SUBTASK_COLS,
        whereSql = if (cursor != null) "updated_at >= ?" else null,
        whereArgs = if (cursor != null) listOf(TursoArg.Text(cursor)) else emptyList(),
        orderBySql = "updated_at ASC, id ASC",
    ) { row ->
        val id = row["id"]?.asString().orEmpty()
        val taskId = row["task_id"]?.asString().orEmpty()
        if (id.isBlank() || taskId.isBlank()) return@pullPaginated
        if (db.taskDao().getById(taskId) == null) {
            counters.skipped++
            return@pullPaginated
        }
        val remote = SubtaskEntity(
            id = id,
            taskId = taskId,
            title = row["title"]?.asString().orEmpty(),
            completed = row["completed"]?.asBoolean(false) ?: false,
            sortOrder = row["sort_order"]?.asInt(0) ?: 0,
            createdAt = row["created_at"]?.asString(nowTruncatedIso()) ?: nowTruncatedIso(),
            updatedAt = row["updated_at"]?.asString(nowTruncatedIso()) ?: nowTruncatedIso(),
            deletedAt = row["deleted_at"]?.asNullableString(),
            syncState = SYNC_SYNCED,
        )
        val local = db.subtaskDao().getById(id)
        if (local == null) {
            db.subtaskDao().upsertFromRemote(remote)
            counters.pulled++
        } else if (shouldAcceptRemote(local.syncState, local.updatedAt, remote.updatedAt, counters)) {
            db.subtaskDao().upsertFromRemote(remote)
            counters.updated++
        }
    }

    private suspend fun pullReminders(
        creds: TursoCredentials,
        cursor: String?,
        counters: SyncCounters,
    ): String? = pullPaginated(
        creds = creds,
        table = "reminders",
        columnsSql = REMINDER_COLS,
        whereSql = if (cursor != null) "updated_at >= ?" else null,
        whereArgs = if (cursor != null) listOf(TursoArg.Text(cursor)) else emptyList(),
        orderBySql = "updated_at ASC, id ASC",
    ) { row ->
        val remote = ReminderEntity(
            id = row["id"]?.asString().orEmpty(),
            userId = row["user_id"]?.asString(DEFAULT_USER_ID) ?: DEFAULT_USER_ID,
            title = row["title"]?.asString().orEmpty(),
            description = row["description"]?.asNullableString(),
            reminderTime = row["reminder_time"]?.asString(nowTruncatedIso()) ?: nowTruncatedIso(),
            completed = row["completed"]?.asBoolean(false) ?: false,
            agentId = row["agent_id"]?.asString("alice") ?: "alice",
            metadata = row["metadata"]?.asString("{}") ?: "{}",
            createdAt = row["created_at"]?.asString(nowTruncatedIso()) ?: nowTruncatedIso(),
            updatedAt = row["updated_at"]?.asString(nowTruncatedIso()) ?: nowTruncatedIso(),
            deletedAt = row["deleted_at"]?.asNullableString(),
            syncState = SYNC_SYNCED,
        )
        if (remote.id.isBlank()) return@pullPaginated
        val local = db.reminderDao().getById(remote.id)
        if (local == null) {
            db.reminderDao().upsertFromRemote(remote)
            counters.pulled++
        } else if (shouldAcceptRemote(local.syncState, local.updatedAt, remote.updatedAt, counters)) {
            db.reminderDao().upsertFromRemote(remote)
            counters.updated++
        }
    }

    private suspend fun pullKnowledge(
        creds: TursoCredentials,
        cursor: String?,
        counters: SyncCounters,
    ): String? = pullPaginated(
        creds = creds,
        table = "knowledge_objects",
        columnsSql = KNOWLEDGE_COLS,
        whereSql = if (cursor != null) "updated_at >= ?" else null,
        whereArgs = if (cursor != null) listOf(TursoArg.Text(cursor)) else emptyList(),
        orderBySql = "updated_at ASC, id ASC",
    ) { row ->
        val remote = KnowledgeObjectEntity(
            id = row["id"]?.asString().orEmpty(),
            userId = row["user_id"]?.asString(DEFAULT_USER_ID) ?: DEFAULT_USER_ID,
            title = row["title"]?.asString().orEmpty(),
            category = row["category"]?.asString("general") ?: "general",
            content = row["content"]?.asString().orEmpty(),
            tags = row["tags"]?.asString("[]") ?: "[]",
            authorPersona = row["author_persona"]?.asString("alice") ?: "alice",
            metadata = row["metadata"]?.asString("{}") ?: "{}",
            createdAt = row["created_at"]?.asString(nowTruncatedIso()) ?: nowTruncatedIso(),
            updatedAt = row["updated_at"]?.asString(nowTruncatedIso()) ?: nowTruncatedIso(),
            deletedAt = row["deleted_at"]?.asNullableString(),
            syncState = SYNC_SYNCED,
        )
        if (remote.id.isBlank()) return@pullPaginated
        val local = db.knowledgeDao().getById(remote.id)
        if (local == null) {
            db.knowledgeDao().upsertFromRemote(remote)
            counters.pulled++
        } else if (shouldAcceptRemote(local.syncState, local.updatedAt, remote.updatedAt, counters)) {
            db.knowledgeDao().upsertFromRemote(remote)
            counters.updated++
        }
    }

    private suspend fun pullDecisions(
        creds: TursoCredentials,
        cursor: String?,
        counters: SyncCounters,
    ): String? = pullPaginated(
        creds = creds,
        table = "decision_logs",
        columnsSql = DECISION_COLS,
        whereSql = if (cursor != null) "created_at >= ?" else null,
        whereArgs = if (cursor != null) listOf(TursoArg.Text(cursor)) else emptyList(),
        orderBySql = "created_at ASC, id ASC",
    ) { row ->
        val remote = DecisionLogEntity(
            id = row["id"]?.asString().orEmpty(),
            userId = row["user_id"]?.asString(DEFAULT_USER_ID) ?: DEFAULT_USER_ID,
            title = row["title"]?.asString().orEmpty(),
            decision = row["decision"]?.asString().orEmpty(),
            rationale = row["rationale"]?.asString().orEmpty(),
            alternativesConsidered = row["alternatives_considered"]?.asString("[]") ?: "[]",
            approvedBy = row["approved_by"]?.asString(DEFAULT_USER_ID) ?: DEFAULT_USER_ID,
            impactLevel = row["impact_level"]?.asString("MEDIUM") ?: "MEDIUM",
            metadata = row["metadata"]?.asString("{}") ?: "{}",
            createdAt = row["created_at"]?.asString(nowTruncatedIso()) ?: nowTruncatedIso(),
            syncState = SYNC_SYNCED,
        )
        if (remote.id.isBlank()) return@pullPaginated
        if (db.decisionLogDao().getById(remote.id) == null) {
            db.decisionLogDao().upsertFromRemote(remote)
            counters.pulled++
        }
    }

    private suspend fun pullActionProposals(
        creds: TursoCredentials,
        cursor: String?,
        counters: SyncCounters,
    ): String? = pullPaginated(
        creds = creds,
        table = "action_proposals",
        columnsSql = PROPOSAL_COLS,
        whereSql = if (cursor != null) "COALESCE(verified_at, executed_at, approved_at, created_at) >= ?" else null,
        whereArgs = if (cursor != null) listOf(TursoArg.Text(cursor)) else emptyList(),
        orderBySql = "created_at ASC, id ASC",
    ) { row ->
        val remote = ActionProposalEntity(
            id = row["id"]?.asString().orEmpty(),
            userId = row["user_id"]?.asString(DEFAULT_USER_ID) ?: DEFAULT_USER_ID,
            personaId = row["persona_id"]?.asString("alice") ?: "alice",
            toolId = row["tool_id"]?.asString().orEmpty(),
            title = row["title"]?.asString().orEmpty(),
            description = row["description"]?.asString().orEmpty(),
            riskLevel = row["risk_level"]?.asString("P0_READ") ?: "P0_READ",
            status = row["status"]?.asString("PENDING") ?: "PENDING",
            payload = row["payload"]?.asString("{}") ?: "{}",
            resultMessage = row["result_message"]?.asNullableString(),
            expiresAt = row["expires_at"]?.asString(nowTruncatedIso()) ?: nowTruncatedIso(),
            approvedAt = row["approved_at"]?.asNullableString(),
            executedAt = row["executed_at"]?.asNullableString(),
            verifiedAt = row["verified_at"]?.asNullableString(),
            createdAt = row["created_at"]?.asString(nowTruncatedIso()) ?: nowTruncatedIso(),
            syncState = SYNC_SYNCED,
        )
        if (remote.id.isBlank()) return@pullPaginated
        val local = db.actionProposalDao().getById(remote.id)
        if (local == null) {
            db.actionProposalDao().upsertFromRemote(remote)
            counters.pulled++
        } else {
            val localTs = local.verifiedAt ?: local.executedAt ?: local.approvedAt ?: local.createdAt
            val remoteTs = remote.verifiedAt ?: remote.executedAt ?: remote.approvedAt ?: remote.createdAt
            if (shouldAcceptRemote(local.syncState, localTs, remoteTs, counters)) {
                db.actionProposalDao().upsertFromRemote(remote)
                counters.updated++
            }
        }
    }

    private suspend fun pullMasterProfile(
        creds: TursoCredentials,
        cursor: String?,
        counters: SyncCounters,
    ): String? = pullPaginated(
        creds = creds,
        table = "master_profile",
        columnsSql = PROFILE_COLS,
        whereSql = if (cursor != null) "updated_at >= ?" else null,
        whereArgs = if (cursor != null) listOf(TursoArg.Text(cursor)) else emptyList(),
        orderBySql = "updated_at ASC, id ASC",
    ) { row ->
        val remote = MasterProfileEntity(
            id = row["id"]?.asString("master-profile") ?: "master-profile",
            userId = row["user_id"]?.asString(DEFAULT_USER_ID) ?: DEFAULT_USER_ID,
            name = row["name"]?.asString("Master") ?: "Master",
            callsign = row["callsign"]?.asString("MASTER") ?: "MASTER",
            preferredLanguage = row["preferred_language"]?.asString("my-MM") ?: "my-MM",
            voiceLanguage = row["voice_language"]?.asString("my-MM") ?: "my-MM",
            activeCharacter = row["active_character"]?.asString("alice") ?: "alice",
            autoSpeak = row["auto_speak"]?.asBoolean(true) ?: true,
            timezone = row["timezone"]?.asString("Asia/Yangon") ?: "Asia/Yangon",
            settings = row["settings"]?.asString("{}") ?: "{}",
            updatedAt = row["updated_at"]?.asString(nowTruncatedIso()) ?: nowTruncatedIso(),
            syncState = SYNC_SYNCED,
        )
        // Note: AppSettingsRepository keeps device-local UI preferences synchronous for first-frame theme;
        // pulled master_profile rows stay cleanly in Room until Master switches preferences locally.
        val local = db.masterProfileDao().getById(remote.id)
        if (local == null) {
            db.masterProfileDao().upsertFromRemote(remote)
            counters.pulled++
        } else if (shouldAcceptRemote(local.syncState, local.updatedAt, remote.updatedAt, counters)) {
            db.masterProfileDao().upsertFromRemote(remote)
            counters.updated++
        }
    }

    // --- Push ---

    private suspend fun pushAllTables(creds: TursoCredentials, counters: SyncCounters): String? {
        pushBatch(
            creds = creds,
            table = "memory_records",
            items = db.memoryDao().getPendingSync(),
            counters = counters,
            toStatement = { it.toUpsertStatement() },
            onSynced = { db.memoryDao().markSynced(it.id, it.updatedAt) },
        )?.let { return it }

        pushBatch(
            creds = creds,
            table = "conversations",
            items = db.conversationDao().getPendingSync(),
            counters = counters,
            toStatement = { it.toUpsertStatement() },
            onSynced = { db.conversationDao().markSynced(it.id, it.updatedAt) },
        )?.let { return it }

        pushBatch(
            creds = creds,
            table = "messages",
            items = db.messageDao().getPendingSync(),
            counters = counters,
            toStatement = { it.toUpsertStatement() },
            onSynced = { db.messageDao().markSynced(it.id, it.createdAt, it.deletedAt) },
        )?.let { return it }

        pushBatch(
            creds = creds,
            table = "tasks",
            items = db.taskDao().getPendingSync(),
            counters = counters,
            toStatement = { it.toUpsertStatement() },
            onSynced = { db.taskDao().markSynced(it.id, it.updatedAt) },
        )?.let { return it }

        pushBatch(
            creds = creds,
            table = "subtasks",
            items = db.subtaskDao().getPendingSync(),
            counters = counters,
            toStatement = { it.toUpsertStatement() },
            onSynced = { db.subtaskDao().markSynced(it.id, it.updatedAt) },
        )?.let { return it }

        pushBatch(
            creds = creds,
            table = "reminders",
            items = db.reminderDao().getPendingSync(),
            counters = counters,
            toStatement = { it.toUpsertStatement() },
            onSynced = { db.reminderDao().markSynced(it.id, it.updatedAt) },
        )?.let { return it }

        pushBatch(
            creds = creds,
            table = "knowledge_objects",
            items = db.knowledgeDao().getPendingSync(),
            counters = counters,
            toStatement = { it.toUpsertStatement() },
            onSynced = { db.knowledgeDao().markSynced(it.id, it.updatedAt) },
        )?.let { return it }

        pushBatch(
            creds = creds,
            table = "decision_logs",
            items = db.decisionLogDao().getPendingSync(),
            counters = counters,
            toStatement = { it.toInsertStatement() },
            onSynced = { db.decisionLogDao().markSynced(it.id, it.createdAt) },
        )?.let { return it }

        pushBatch(
            creds = creds,
            table = "action_proposals",
            items = db.actionProposalDao().getPendingSync(),
            counters = counters,
            toStatement = { it.toUpsertStatement() },
            onSynced = {
                db.actionProposalDao().markSynced(it.id, it.status, it.approvedAt, it.executedAt, it.verifiedAt)
            },
        )?.let { return it }

        pushBatch(
            creds = creds,
            table = "master_profile",
            items = db.masterProfileDao().getPendingSync(),
            counters = counters,
            toStatement = { it.toUpsertStatement() },
            onSynced = { db.masterProfileDao().markSynced(it.id, it.updatedAt) },
        )?.let { return it }

        return null
    }

    private suspend fun <T> pushBatch(
        creds: TursoCredentials,
        table: String,
        items: List<T>,
        counters: SyncCounters,
        toStatement: (T) -> TursoStatement,
        onSynced: suspend (T) -> Unit,
    ): String? {
        if (items.isEmpty()) return null
        for (chunk in items.chunked(PUSH_BATCH_SIZE)) {
            val res = client.executePipeline(creds.url, creds.token, chunk.map(toStatement))
            if (res is TursoResult.Failure) {
                return "Push $table failed: ${res.message}"
            }
            for (item in chunk) {
                onSynced(item)
                counters.pushed++
            }
        }
        return null
    }

    // --- Statement Builders ---

    private fun MemoryRecordEntity.toUpsertStatement(): TursoStatement {
        val sql = if (level == 0) {
            "INSERT OR IGNORE INTO memory_records ($MEMORY_COLS) VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)"
        } else {
            """
            INSERT INTO memory_records ($MEMORY_COLS) VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)
            ON CONFLICT(id) DO UPDATE SET
              user_id = excluded.user_id,
              level = excluded.level,
              title = excluded.title,
              content = excluded.content,
              tags = excluded.tags,
              importance = excluded.importance,
              decay_rate = excluded.decay_rate,
              access_count = excluded.access_count,
              last_accessed_at = excluded.last_accessed_at,
              source_persona = excluded.source_persona,
              embedding = excluded.embedding,
              metadata = excluded.metadata,
              created_at = excluded.created_at,
              updated_at = excluded.updated_at,
              deleted_at = excluded.deleted_at
            WHERE memory_records.level != 0
            """.trimIndent()
        }
        return TursoStatement(
            sql = sql,
            args = listOf(
                TursoArg.Text(id),
                TursoArg.Text(userId),
                TursoArg.IntVal(level.toLong()),
                TursoArg.Text(title),
                TursoArg.Text(content),
                TursoArg.Text(tags),
                TursoArg.IntVal(importance.toLong()),
                TursoArg.FloatVal(decayRate),
                TursoArg.IntVal(accessCount.toLong()),
                TursoArg.nullableText(lastAccessedAt),
                TursoArg.Text(sourcePersona),
                TursoArg.nullableText(embedding),
                TursoArg.Text(metadata),
                TursoArg.Text(createdAt),
                TursoArg.Text(updatedAt),
                TursoArg.nullableText(deletedAt),
            ),
        )
    }

    private fun ConversationEntity.toUpsertStatement(): TursoStatement = TursoStatement(
        sql = """
            INSERT INTO conversations ($CONV_COLS) VALUES (?,?,?,?,?,?,?,?)
            ON CONFLICT(id) DO UPDATE SET
              user_id = excluded.user_id,
              agent_id = excluded.agent_id,
              title = excluded.title,
              metadata = excluded.metadata,
              created_at = excluded.created_at,
              updated_at = excluded.updated_at,
              deleted_at = excluded.deleted_at
        """.trimIndent(),
        args = listOf(
            TursoArg.Text(id),
            TursoArg.Text(userId),
            TursoArg.Text(agentId),
            TursoArg.Text(title),
            TursoArg.Text(metadata),
            TursoArg.Text(createdAt),
            TursoArg.Text(updatedAt),
            TursoArg.nullableText(deletedAt),
        ),
    )

    private fun MessageEntity.toUpsertStatement(): TursoStatement = TursoStatement(
        sql = """
            INSERT INTO messages ($MSG_COLS) VALUES (?,?,?,?,?,?,?,?,?,?,?)
            ON CONFLICT(id) DO UPDATE SET
              sender_type = excluded.sender_type,
              agent_id = excluded.agent_id,
              content = excluded.content,
              burmese_translation = excluded.burmese_translation,
              audio_url = excluded.audio_url,
              metadata = excluded.metadata,
              deleted_at = COALESCE(excluded.deleted_at, messages.deleted_at)
        """.trimIndent(),
        args = listOf(
            TursoArg.Text(id),
            TursoArg.Text(conversationId),
            TursoArg.Text(userId),
            TursoArg.Text(senderType),
            TursoArg.Text(agentId),
            TursoArg.Text(content),
            TursoArg.nullableText(burmeseTranslation),
            TursoArg.nullableText(audioUrl),
            TursoArg.Text(stripLocalImagePath(metadata)),
            TursoArg.Text(createdAt),
            TursoArg.nullableText(deletedAt),
        ),
    )

    private fun TaskEntity.toUpsertStatement(): TursoStatement = TursoStatement(
        sql = """
            INSERT INTO tasks ($TASK_COLS) VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?)
            ON CONFLICT(id) DO UPDATE SET
              user_id = excluded.user_id,
              project_id = excluded.project_id,
              title = excluded.title,
              description = excluded.description,
              status = excluded.status,
              priority = excluded.priority,
              due_date = excluded.due_date,
              assigned_persona = excluded.assigned_persona,
              metadata = excluded.metadata,
              created_at = excluded.created_at,
              updated_at = excluded.updated_at,
              deleted_at = excluded.deleted_at
        """.trimIndent(),
        args = listOf(
            TursoArg.Text(id),
            TursoArg.Text(userId),
            TursoArg.nullableText(projectId),
            TursoArg.Text(title),
            TursoArg.nullableText(description),
            TursoArg.Text(status),
            TursoArg.Text(priority),
            TursoArg.nullableText(dueDate),
            TursoArg.nullableText(assignedPersona),
            TursoArg.Text(metadata),
            TursoArg.Text(createdAt),
            TursoArg.Text(updatedAt),
            TursoArg.nullableText(deletedAt),
        ),
    )

    private fun SubtaskEntity.toUpsertStatement(): TursoStatement = TursoStatement(
        sql = """
            INSERT INTO subtasks ($SUBTASK_COLS) VALUES (?,?,?,?,?,?,?,?)
            ON CONFLICT(id) DO UPDATE SET
              task_id = excluded.task_id,
              title = excluded.title,
              completed = excluded.completed,
              sort_order = excluded.sort_order,
              created_at = excluded.created_at,
              updated_at = excluded.updated_at,
              deleted_at = excluded.deleted_at
        """.trimIndent(),
        args = listOf(
            TursoArg.Text(id),
            TursoArg.Text(taskId),
            TursoArg.Text(title),
            TursoArg.bool(completed),
            TursoArg.IntVal(sortOrder.toLong()),
            TursoArg.Text(createdAt),
            TursoArg.Text(updatedAt),
            TursoArg.nullableText(deletedAt),
        ),
    )

    private fun ReminderEntity.toUpsertStatement(): TursoStatement = TursoStatement(
        sql = """
            INSERT INTO reminders ($REMINDER_COLS) VALUES (?,?,?,?,?,?,?,?,?,?,?)
            ON CONFLICT(id) DO UPDATE SET
              user_id = excluded.user_id,
              title = excluded.title,
              description = excluded.description,
              reminder_time = excluded.reminder_time,
              completed = excluded.completed,
              agent_id = excluded.agent_id,
              metadata = excluded.metadata,
              created_at = excluded.created_at,
              updated_at = excluded.updated_at,
              deleted_at = excluded.deleted_at
        """.trimIndent(),
        args = listOf(
            TursoArg.Text(id),
            TursoArg.Text(userId),
            TursoArg.Text(title),
            TursoArg.nullableText(description),
            TursoArg.Text(reminderTime),
            TursoArg.bool(completed),
            TursoArg.Text(agentId),
            TursoArg.Text(metadata),
            TursoArg.Text(createdAt),
            TursoArg.Text(updatedAt),
            TursoArg.nullableText(deletedAt),
        ),
    )

    private fun KnowledgeObjectEntity.toUpsertStatement(): TursoStatement = TursoStatement(
        sql = """
            INSERT INTO knowledge_objects ($KNOWLEDGE_COLS) VALUES (?,?,?,?,?,?,?,?,?,?,?)
            ON CONFLICT(id) DO UPDATE SET
              user_id = excluded.user_id,
              title = excluded.title,
              category = excluded.category,
              content = excluded.content,
              tags = excluded.tags,
              author_persona = excluded.author_persona,
              metadata = excluded.metadata,
              created_at = excluded.created_at,
              updated_at = excluded.updated_at,
              deleted_at = excluded.deleted_at
        """.trimIndent(),
        args = listOf(
            TursoArg.Text(id),
            TursoArg.Text(userId),
            TursoArg.Text(title),
            TursoArg.Text(category),
            TursoArg.Text(content),
            TursoArg.Text(tags),
            TursoArg.Text(authorPersona),
            TursoArg.Text(metadata),
            TursoArg.Text(createdAt),
            TursoArg.Text(updatedAt),
            TursoArg.nullableText(deletedAt),
        ),
    )

    private fun DecisionLogEntity.toInsertStatement(): TursoStatement = TursoStatement(
        sql = "INSERT OR IGNORE INTO decision_logs ($DECISION_COLS) VALUES (?,?,?,?,?,?,?,?,?,?)",
        args = listOf(
            TursoArg.Text(id),
            TursoArg.Text(userId),
            TursoArg.Text(title),
            TursoArg.Text(decision),
            TursoArg.Text(rationale),
            TursoArg.Text(alternativesConsidered),
            TursoArg.Text(approvedBy),
            TursoArg.Text(impactLevel),
            TursoArg.Text(metadata),
            TursoArg.Text(createdAt),
        ),
    )

    private fun ActionProposalEntity.toUpsertStatement(): TursoStatement = TursoStatement(
        sql = """
            INSERT INTO action_proposals ($PROPOSAL_COLS) VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)
            ON CONFLICT(id) DO UPDATE SET
              status = excluded.status,
              payload = excluded.payload,
              result_message = excluded.result_message,
              expires_at = excluded.expires_at,
              approved_at = excluded.approved_at,
              executed_at = excluded.executed_at,
              verified_at = excluded.verified_at
        """.trimIndent(),
        args = listOf(
            TursoArg.Text(id),
            TursoArg.Text(userId),
            TursoArg.Text(personaId),
            TursoArg.Text(toolId),
            TursoArg.Text(title),
            TursoArg.Text(description),
            TursoArg.Text(riskLevel),
            TursoArg.Text(status),
            TursoArg.Text(payload),
            TursoArg.nullableText(resultMessage),
            TursoArg.Text(expiresAt),
            TursoArg.nullableText(approvedAt),
            TursoArg.nullableText(executedAt),
            TursoArg.nullableText(verifiedAt),
            TursoArg.Text(createdAt),
        ),
    )

    private fun MasterProfileEntity.toUpsertStatement(): TursoStatement = TursoStatement(
        sql = """
            INSERT INTO master_profile ($PROFILE_COLS) VALUES (?,?,?,?,?,?,?,?,?,?,?)
            ON CONFLICT(id) DO UPDATE SET
              user_id = excluded.user_id,
              name = excluded.name,
              callsign = excluded.callsign,
              preferred_language = excluded.preferred_language,
              voice_language = excluded.voice_language,
              active_character = excluded.active_character,
              auto_speak = excluded.auto_speak,
              timezone = excluded.timezone,
              settings = excluded.settings,
              updated_at = excluded.updated_at
        """.trimIndent(),
        args = listOf(
            TursoArg.Text(id),
            TursoArg.Text(userId),
            TursoArg.Text(name),
            TursoArg.Text(callsign),
            TursoArg.Text(preferredLanguage),
            TursoArg.Text(voiceLanguage),
            TursoArg.Text(activeCharacter),
            TursoArg.bool(autoSpeak),
            TursoArg.Text(timezone),
            TursoArg.Text(settings),
            TursoArg.Text(updatedAt),
        ),
    )

    // --- Helpers ---

    private suspend fun readCredentials(): CredentialsResult {
        val url = when (val u = secretStore.read(SecretId.TURSO_DB_URL)) {
            is SecretResult.Failure -> return CredentialsResult.Error("Keystore error (Turso URL): ${u.message}")
            is SecretResult.Success -> u.value?.trim().orEmpty()
        }
        val token = when (val t = secretStore.read(SecretId.TURSO_AUTH_TOKEN)) {
            is SecretResult.Failure -> return CredentialsResult.Error("Keystore error (Turso Token): ${t.message}")
            is SecretResult.Success -> t.value?.trim().orEmpty()
        }
        if (url.isEmpty() || token.isEmpty()) {
            return CredentialsResult.Missing("Save both Turso libSQL URL and Turso Auth Token in Control tab first.")
        }
        return CredentialsResult.Present(TursoCredentials(url = url, token = token))
    }

    private fun shouldAcceptRemote(
        localSyncState: String,
        localTimestamp: String,
        remoteTimestamp: String,
        counters: SyncCounters,
    ): Boolean {
        val cmp = compareIsoTimestamps(remoteTimestamp, localTimestamp)
        return if (localSyncState == SYNC_PENDING) {
            if (cmp > 0) {
                counters.conflictsResolved++
                true
            } else {
                false
            }
        } else {
            cmp > 0
        }
    }

    private fun stripLocalImagePath(metadata: String): String {
        return try {
            val json = JSONObject(metadata)
            json.remove("localImagePath")
            json.toString()
        } catch (e: Exception) {
            Log.w(TAG, "Malformed message metadata while stripping localImagePath (${e.javaClass.simpleName})")
            metadata
        }
    }

    private fun mergeLocalImagePath(remoteMetadata: String, existingLocalMetadata: String?): String {
        if (existingLocalMetadata.isNullOrBlank()) return remoteMetadata
        return try {
            val localPath = JSONObject(existingLocalMetadata).optString("localImagePath", "").ifBlank { null }
                ?: return remoteMetadata
            val remoteJson = JSONObject(remoteMetadata)
            if (remoteJson.optString("localImagePath", "").isBlank()) {
                remoteJson.put("localImagePath", localPath)
            }
            remoteJson.toString()
        } catch (e: Exception) {
            Log.w(TAG, "Malformed metadata while preserving localImagePath (${e.javaClass.simpleName})")
            remoteMetadata
        }
    }

    private fun computePullCursor(lastSyncAt: String?): String? {
        if (lastSyncAt.isNullOrBlank()) return null
        return try {
            Instant.parse(lastSyncAt).minus(5, ChronoUnit.MINUTES).truncatedTo(ChronoUnit.MILLIS).toString()
        } catch (e: Exception) {
            Log.w(TAG, "Invalid saved sync cursor; running full pull (${e.javaClass.simpleName})")
            null
        }
    }

    private fun compareIsoTimestamps(a: String, b: String): Int =
        try {
            Instant.parse(a).compareTo(Instant.parse(b))
        } catch (e: Exception) {
            Log.d(TAG, "Fallback string timestamp comparison (${e.javaClass.simpleName})")
            a.compareTo(b)
        }

    private fun nowTruncatedIso(): String = Instant.now().truncatedTo(ChronoUnit.MILLIS).toString()

    private fun failTest(message: String) {
        prefs.edit().putString(KEY_LAST_ERROR, message).apply()
        _state.value = _state.value.copy(phase = SyncPhase.ERROR, lastError = message, lastTestResult = null)
    }

    private fun markOfflineUnconfigured() {
        prefs.edit().remove(KEY_LAST_ERROR).apply()
        _state.value = _state.value.copy(phase = SyncPhase.OFFLINE, lastError = null)
    }

    private fun failSync(message: String) {
        prefs.edit().putString(KEY_LAST_ERROR, message).apply()
        _state.value = _state.value.copy(phase = SyncPhase.ERROR, lastError = message)
    }

    private fun loadPersistedState(): SyncUiState {
        val lastSyncAt = prefs.getString(KEY_LAST_SYNC_AT, null)
        val lastSummary = prefs.getString(KEY_LAST_SUMMARY, null)
        val lastError = prefs.getString(KEY_LAST_ERROR, null)
        val lastTest = prefs.getString(KEY_LAST_TEST, null)
        val phase = when {
            lastError != null -> SyncPhase.ERROR
            lastSyncAt != null -> SyncPhase.OK
            else -> SyncPhase.IDLE
        }
        return SyncUiState(
            phase = phase,
            lastSyncAt = lastSyncAt,
            lastSummary = lastSummary,
            lastError = lastError,
            lastTestResult = lastTest,
        )
    }

    private companion object {
        const val TAG = "TursoSyncRepository"
        const val PREFS_NAME = "waifu_sync_meta"
        const val KEY_LAST_SYNC_AT = "last_sync_at"
        const val KEY_LAST_SUMMARY = "last_summary"
        const val KEY_LAST_ERROR = "last_error"
        const val KEY_LAST_TEST = "last_test_ok"

        const val PUSH_BATCH_SIZE = 20
        const val PAGE_SIZE = 200
        const val MAX_PAGES_PER_TABLE = 20

        const val MEMORY_COLS =
            "id, user_id, level, title, content, tags, importance, decay_rate, access_count, last_accessed_at, source_persona, embedding, metadata, created_at, updated_at, deleted_at"
        const val CONV_COLS = "id, user_id, agent_id, title, metadata, created_at, updated_at, deleted_at"
        const val MSG_COLS =
            "id, conversation_id, user_id, sender_type, agent_id, content, burmese_translation, audio_url, metadata, created_at, deleted_at"
        const val TASK_COLS =
            "id, user_id, project_id, title, description, status, priority, due_date, assigned_persona, metadata, created_at, updated_at, deleted_at"
        const val SUBTASK_COLS = "id, task_id, title, completed, sort_order, created_at, updated_at, deleted_at"
        const val REMINDER_COLS =
            "id, user_id, title, description, reminder_time, completed, agent_id, metadata, created_at, updated_at, deleted_at"
        const val KNOWLEDGE_COLS =
            "id, user_id, title, category, content, tags, author_persona, metadata, created_at, updated_at, deleted_at"
        const val DECISION_COLS =
            "id, user_id, title, decision, rationale, alternatives_considered, approved_by, impact_level, metadata, created_at"
        const val PROPOSAL_COLS =
            "id, user_id, persona_id, tool_id, title, description, risk_level, status, payload, result_message, expires_at, approved_at, executed_at, verified_at, created_at"
        const val PROFILE_COLS =
            "id, user_id, name, callsign, preferred_language, voice_language, active_character, auto_speak, timezone, settings, updated_at"

        val SCHEMA_STATEMENTS = listOf(
            TursoStatement(
                """
                CREATE TABLE IF NOT EXISTS memory_records (
                  id TEXT PRIMARY KEY,
                  user_id TEXT NOT NULL,
                  level INTEGER NOT NULL,
                  title TEXT NOT NULL,
                  content TEXT NOT NULL,
                  tags TEXT NOT NULL,
                  importance INTEGER NOT NULL,
                  decay_rate REAL NOT NULL,
                  access_count INTEGER NOT NULL,
                  last_accessed_at TEXT,
                  source_persona TEXT NOT NULL,
                  embedding TEXT,
                  metadata TEXT NOT NULL,
                  created_at TEXT NOT NULL,
                  updated_at TEXT NOT NULL,
                  deleted_at TEXT
                )
                """.trimIndent(),
            ),
            TursoStatement(
                """
                CREATE TABLE IF NOT EXISTS conversations (
                  id TEXT PRIMARY KEY,
                  user_id TEXT NOT NULL,
                  agent_id TEXT NOT NULL,
                  title TEXT NOT NULL,
                  metadata TEXT NOT NULL,
                  created_at TEXT NOT NULL,
                  updated_at TEXT NOT NULL,
                  deleted_at TEXT
                )
                """.trimIndent(),
            ),
            TursoStatement(
                """
                CREATE TABLE IF NOT EXISTS messages (
                  id TEXT PRIMARY KEY,
                  conversation_id TEXT NOT NULL,
                  user_id TEXT NOT NULL,
                  sender_type TEXT NOT NULL,
                  agent_id TEXT NOT NULL,
                  content TEXT NOT NULL,
                  burmese_translation TEXT,
                  audio_url TEXT,
                  metadata TEXT NOT NULL,
                  created_at TEXT NOT NULL,
                  deleted_at TEXT
                )
                """.trimIndent(),
            ),
            TursoStatement(
                """
                CREATE TABLE IF NOT EXISTS tasks (
                  id TEXT PRIMARY KEY,
                  user_id TEXT NOT NULL,
                  project_id TEXT,
                  title TEXT NOT NULL,
                  description TEXT,
                  status TEXT NOT NULL,
                  priority TEXT NOT NULL,
                  due_date TEXT,
                  assigned_persona TEXT,
                  metadata TEXT NOT NULL,
                  created_at TEXT NOT NULL,
                  updated_at TEXT NOT NULL,
                  deleted_at TEXT
                )
                """.trimIndent(),
            ),
            TursoStatement(
                """
                CREATE TABLE IF NOT EXISTS subtasks (
                  id TEXT PRIMARY KEY,
                  task_id TEXT NOT NULL,
                  title TEXT NOT NULL,
                  completed INTEGER NOT NULL,
                  sort_order INTEGER NOT NULL,
                  created_at TEXT NOT NULL,
                  updated_at TEXT NOT NULL,
                  deleted_at TEXT
                )
                """.trimIndent(),
            ),
            TursoStatement(
                """
                CREATE TABLE IF NOT EXISTS reminders (
                  id TEXT PRIMARY KEY,
                  user_id TEXT NOT NULL,
                  title TEXT NOT NULL,
                  description TEXT,
                  reminder_time TEXT NOT NULL,
                  completed INTEGER NOT NULL,
                  agent_id TEXT NOT NULL,
                  metadata TEXT NOT NULL,
                  created_at TEXT NOT NULL,
                  updated_at TEXT NOT NULL,
                  deleted_at TEXT
                )
                """.trimIndent(),
            ),
            TursoStatement(
                """
                CREATE TABLE IF NOT EXISTS knowledge_objects (
                  id TEXT PRIMARY KEY,
                  user_id TEXT NOT NULL,
                  title TEXT NOT NULL,
                  category TEXT NOT NULL,
                  content TEXT NOT NULL,
                  tags TEXT NOT NULL,
                  author_persona TEXT NOT NULL,
                  metadata TEXT NOT NULL,
                  created_at TEXT NOT NULL,
                  updated_at TEXT NOT NULL,
                  deleted_at TEXT
                )
                """.trimIndent(),
            ),
            TursoStatement(
                """
                CREATE TABLE IF NOT EXISTS decision_logs (
                  id TEXT PRIMARY KEY,
                  user_id TEXT NOT NULL,
                  title TEXT NOT NULL,
                  decision TEXT NOT NULL,
                  rationale TEXT NOT NULL,
                  alternatives_considered TEXT NOT NULL,
                  approved_by TEXT NOT NULL,
                  impact_level TEXT NOT NULL,
                  metadata TEXT NOT NULL,
                  created_at TEXT NOT NULL
                )
                """.trimIndent(),
            ),
            TursoStatement(
                """
                CREATE TABLE IF NOT EXISTS action_proposals (
                  id TEXT PRIMARY KEY,
                  user_id TEXT NOT NULL,
                  persona_id TEXT NOT NULL,
                  tool_id TEXT NOT NULL,
                  title TEXT NOT NULL,
                  description TEXT NOT NULL,
                  risk_level TEXT NOT NULL,
                  status TEXT NOT NULL,
                  payload TEXT NOT NULL,
                  result_message TEXT,
                  expires_at TEXT NOT NULL,
                  approved_at TEXT,
                  executed_at TEXT,
                  verified_at TEXT,
                  created_at TEXT NOT NULL
                )
                """.trimIndent(),
            ),
            TursoStatement(
                """
                CREATE TABLE IF NOT EXISTS master_profile (
                  id TEXT PRIMARY KEY,
                  user_id TEXT NOT NULL,
                  name TEXT NOT NULL,
                  callsign TEXT NOT NULL,
                  preferred_language TEXT NOT NULL,
                  voice_language TEXT NOT NULL,
                  active_character TEXT NOT NULL,
                  auto_speak INTEGER NOT NULL,
                  timezone TEXT NOT NULL,
                  settings TEXT NOT NULL,
                  updated_at TEXT NOT NULL
                )
                """.trimIndent(),
            ),
        )
    }
}
