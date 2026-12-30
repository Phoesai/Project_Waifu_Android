package com.phoesai.waifuagent.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class SyncPushResultTest {

    @Test
    fun syncedDefaultsToEmptySummaryAndPreservesCustomSummary() {
        val defaultSynced = SyncPushResult.Synced()
        val withSummary = SyncPushResult.Synced("Pushed 2 · Pulled 1 · Updated 0")

        assertEquals("", defaultSynced.summary)
        assertEquals("Pushed 2 · Pulled 1 · Updated 0", withSummary.summary)
        assertEquals(SyncPushResult.Synced("ok"), SyncPushResult.Synced("ok"))
    }

    @Test
    fun skippedOfflineIsSingletonDataObject() {
        val first: SyncPushResult = SyncPushResult.SkippedOffline
        val second: SyncPushResult = SyncPushResult.SkippedOffline

        assertSame(first, second)
        assertEquals("SkippedOffline", first.toString())
    }

    @Test
    fun failedRetainsExactThrowable() {
        val cause = IllegalStateException("HTTP 401 (auth rejected)")
        val failed = SyncPushResult.Failed(cause)

        assertSame(cause, failed.error)
        assertEquals("HTTP 401 (auth rejected)", failed.error.message)
    }

    @Test
    fun exhaustiveWhenCoversAllThreeBranches() {
        val outcomes = listOf(
            SyncPushResult.Synced("done"),
            SyncPushResult.SkippedOffline,
            SyncPushResult.Failed(RuntimeException("boom")),
        )

        val labels = outcomes.map { result ->
            when (result) {
                is SyncPushResult.Synced -> "synced:${result.summary}"
                SyncPushResult.SkippedOffline -> "skipped"
                is SyncPushResult.Failed -> "failed:${result.error.message}"
            }
        }

        assertEquals(listOf("synced:done", "skipped", "failed:boom"), labels)
        assertTrue(outcomes.all { true })
    }
}
