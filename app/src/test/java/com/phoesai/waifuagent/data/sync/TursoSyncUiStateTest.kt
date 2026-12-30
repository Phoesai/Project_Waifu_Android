package com.phoesai.waifuagent.data.sync

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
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
}
