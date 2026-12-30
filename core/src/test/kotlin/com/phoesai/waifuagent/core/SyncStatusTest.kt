package com.phoesai.waifuagent.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SyncStatusTest {

    @Test
    fun defaultStatusIsOffline() {
        assertEquals(SyncStatus.OFFLINE, SyncStatus.DEFAULT)
    }

    @Test
    fun entriesContainExpectedFourStates() {
        assertEquals(
            listOf(
                SyncStatus.OFFLINE,
                SyncStatus.PENDING,
                SyncStatus.SYNCED,
                SyncStatus.ERROR
            ),
            SyncStatus.entries
        )
    }

    @Test
    fun fromRawParsesValidValuesCaseInsensitivelyAndTrimsWhitespace() {
        assertEquals(SyncStatus.OFFLINE, SyncStatus.fromRaw("offline"))
        assertEquals(SyncStatus.PENDING, SyncStatus.fromRaw("  Pending  "))
        assertEquals(SyncStatus.SYNCED, SyncStatus.fromRaw("SYNCED"))
        assertEquals(SyncStatus.ERROR, SyncStatus.fromRaw("error\n"))
    }

    @Test
    fun fromRawDefaultsToOfflineForNullBlankOrUnknownValues() {
        assertEquals(SyncStatus.OFFLINE, SyncStatus.fromRaw(null))
        assertEquals(SyncStatus.OFFLINE, SyncStatus.fromRaw(""))
        assertEquals(SyncStatus.OFFLINE, SyncStatus.fromRaw("   "))
        assertEquals(SyncStatus.OFFLINE, SyncStatus.fromRaw("UNKNOWN"))
    }

    @Test
    fun needsSyncIsTrueOnlyForOfflineAndPending() {
        assertTrue(SyncStatus.OFFLINE.needsSync())
        assertTrue(SyncStatus.PENDING.needsSync())
        assertFalse(SyncStatus.SYNCED.needsSync())
        assertFalse(SyncStatus.ERROR.needsSync())
    }

    @Test
    fun isErrorIsTrueOnlyForError() {
        assertFalse(SyncStatus.OFFLINE.isError())
        assertFalse(SyncStatus.PENDING.isError())
        assertFalse(SyncStatus.SYNCED.isError())
        assertTrue(SyncStatus.ERROR.isError())
    }
}
