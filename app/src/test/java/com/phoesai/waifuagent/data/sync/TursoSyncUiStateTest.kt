package com.phoesai.waifuagent.data.sync

import com.phoesai.waifuagent.core.SyncPushResult
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class TursoSyncUiStateTest {

    @Test
    fun offlineStaysOfflineEvenWhenPendingRowsExist() {
        val current = SyncUiState(phase = SyncPhase.OFFLINE)

        val merged = mergeSyncUiState(current = current, pendingCount = 5)

        assertEquals(SyncPhase.OFFLINE, merged.phase)
        assertEquals(5, merged.pendingChanges)
    }

    @Test
    fun okTransitionsToPendingWhenLocalChangesExist() {
        val current = SyncUiState(
            phase = SyncPhase.OK,
            lastSyncAt = "2026-12-30T04:00:00Z",
        )

        val merged = mergeSyncUiState(current = current, pendingCount = 3)

        assertEquals(SyncPhase.PENDING, merged.phase)
        assertEquals(3, merged.pendingChanges)
        assertEquals("2026-12-30T04:00:00Z", merged.lastSyncAt)
    }

    @Test
    fun idleTransitionsToPendingWhenLocalChangesExist() {
        val current = SyncUiState(phase = SyncPhase.IDLE)

        val merged = mergeSyncUiState(current = current, pendingCount = 1)

        assertEquals(SyncPhase.PENDING, merged.phase)
        assertEquals(1, merged.pendingChanges)
    }

    @Test
    fun activeSyncAndErrorStatesAreNotOverriddenByPendingCount() {
        val syncing = mergeSyncUiState(SyncUiState(phase = SyncPhase.SYNCING), pendingCount = 4)
        val testing = mergeSyncUiState(SyncUiState(phase = SyncPhase.TESTING), pendingCount = 2)
        val error = mergeSyncUiState(
            SyncUiState(phase = SyncPhase.ERROR, lastError = "HTTP 401"),
            pendingCount = 7,
        )

        assertEquals(SyncPhase.SYNCING, syncing.phase)
        assertEquals(4, syncing.pendingChanges)

        assertEquals(SyncPhase.TESTING, testing.phase)
        assertEquals(2, testing.pendingChanges)

        assertEquals(SyncPhase.ERROR, error.phase)
        assertEquals("HTTP 401", error.lastError)
        assertEquals(7, error.pendingChanges)
    }

    @Test
    fun okStaysOkWhenPendingCountIsZero() {
        val current = SyncUiState(phase = SyncPhase.OK)

        val merged = mergeSyncUiState(current = current, pendingCount = 0)

        assertEquals(SyncPhase.OK, merged.phase)
        assertEquals(0, merged.pendingChanges)
    }

    @Test
    fun flowCombinationUpdatesPhaseReactively() = runTest {
        val baseState = MutableStateFlow(SyncUiState(phase = SyncPhase.OK))
        val pendingFlow = MutableStateFlow(0)
        val combined = combine(baseState, pendingFlow, ::mergeSyncUiState)

        // Initial: OK with 0 pending
        val initial = combined.first()
        assertEquals(SyncPhase.OK, initial.phase)
        assertEquals(0, initial.pendingChanges)

        // New local write arrives -> PENDING
        pendingFlow.value = 2
        val afterWrite = combined.first()
        assertEquals(SyncPhase.PENDING, afterWrite.phase)
        assertEquals(2, afterWrite.pendingChanges)

        // Credentials removed -> OFFLINE (pending count still visible honestly)
        baseState.value = SyncUiState(phase = SyncPhase.OFFLINE)
        val afterOffline = combined.first()
        assertEquals(SyncPhase.OFFLINE, afterOffline.phase)
        assertEquals(2, afterOffline.pendingChanges)
    }

    @Test
    fun mapsTursoSyncSuccessToSyncedWithSummary() {
        val result = mapTursoSyncToPushResult(TursoResult.Success("Pushed 3 · Pulled 1 · Updated 0"))

        assertEquals(SyncPushResult.Synced("Pushed 3 · Pulled 1 · Updated 0"), result)
    }

    @Test
    fun mapsMissingCredentialsToSkippedOffline() {
        val result = mapTursoSyncToPushResult(
            result = TursoResult.Failure("Save both Turso libSQL URL and Turso Auth Token in Control tab first."),
            missingCredentials = true,
        )

        assertSame(SyncPushResult.SkippedOffline, result)
    }

    @Test
    fun mapsRealFailureToFailedPreservingMessageOrCause() {
        val messageFailure = mapTursoSyncToPushResult(TursoResult.Failure("HTTP 401 (auth rejected)"))
        assertTrue(messageFailure is SyncPushResult.Failed)
        assertEquals("HTTP 401 (auth rejected)", (messageFailure as SyncPushResult.Failed).error.message)

        val rootCause = IllegalArgumentException("bad payload")
        val causeFailure = mapTursoSyncToPushResult(
            result = TursoResult.Failure("Sync failed (IllegalArgumentException)."),
            cause = rootCause,
        )
        assertTrue(causeFailure is SyncPushResult.Failed)
        assertSame(rootCause, (causeFailure as SyncPushResult.Failed).error)
    }
}
