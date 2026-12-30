package com.phoesai.waifuagent.data.diag

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DiagnosticsHelpersTest {

    // --- RingLog tests ---

    @Test
    fun ringLogBuffer_enforces300LineFifoBound() {
        val buffer = RingLogBuffer()
        assertEquals(300, buffer.maxLines)

        for (i in 1..350) {
            buffer.append("line-$i")
        }

        val snapshot = buffer.snapshot()
        assertEquals(300, snapshot.size)
        assertEquals("line-51", snapshot.first())
        assertEquals("line-350", snapshot.last())
    }

    @Test
    fun ringLog_redactsAllKnownSecretPatterns() {
        val raw = listOf(
            "gemini=AIzaSyAbCdEfGhIjKlMnOpQrStUv1234",
            "groq=gsk_1234567890abcdef",
            "openrouter=sk-or-v1-1234567890abcdef",
            "openai=sk-proj1234567890abcdef",
            "header=Bearer eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.abc.def",
            "url=https://example.com/api?key=secretA&token=secretB&auth=secretC&ok=1",
        ).joinToString(" | ")

        val redacted = RingLog.redactSecrets(raw)

        assertFalse("AIza key leaked", redacted.contains("AIzaSyAbCdEfGhIjKlMnOpQrStUv1234"))
        assertFalse("gsk_ key leaked", redacted.contains("gsk_1234567890abcdef"))
        assertFalse("sk-or- key leaked", redacted.contains("sk-or-v1-1234567890abcdef"))
        assertFalse("sk- key leaked", redacted.contains("sk-proj1234567890abcdef"))
        assertFalse("Bearer token leaked", redacted.contains("eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9"))
        assertFalse("?key= leaked", redacted.contains("secretA"))
        assertFalse("&token= leaked", redacted.contains("secretB"))
        assertFalse("&auth= leaked", redacted.contains("secretC"))
        assertTrue("Non-secret param should remain", redacted.contains("ok=1"))
        assertTrue("Redaction marker missing", redacted.contains("[redacted]"))
    }

    @Test
    fun ringLog_preservesBurmeseUnicodeWhileRedactingSecrets() {
        val buffer = RingLogBuffer()
        val burmese = "မင်္ဂလာပါ။ အမှားအယွင်းဖြစ်ပွားပါသည်"
        buffer.append("$burmese AIzaSecretToken987654321\nsecond line\tend")

        val snapshot = buffer.snapshot()
        assertEquals(1, snapshot.size)
        val stored = snapshot.single()
        assertTrue("Burmese text should be preserved", stored.contains(burmese))
        assertFalse("API key should be redacted", stored.contains("AIzaSecretToken987654321"))
        assertTrue("Redaction marker should appear", stored.contains("[redacted]"))
        assertFalse("Line breaks should be collapsed", stored.contains("\n"))
        assertFalse("Tabs should be collapsed", stored.contains("\t"))
    }

    @Test
    fun ringLog_formatEntryIncludesTimestampLevelTagAndRedactedMessage() {
        val formatted = RingLog.formatEntry(
            level = "w",
            tag = "Sync",
            message = "token Bearer abcdefgh12345678 failed",
            timestampMs = 0L,
        )
        assertTrue(formatted.startsWith("1970-01-01T00:00:00Z W/Sync: "))
        assertTrue(formatted.contains("[redacted]"))
        assertFalse(formatted.contains("abcdefgh12345678"))
    }

    // --- CrashGuard tests ---

    @Test
    fun crashGuard_isCrashLoopRespectsThresholdAndWindow() {
        val now = 200_000L
        val window = 120_000L

        assertFalse(CrashGuard.isCrashLoop(emptyList(), now, window, threshold = 3))
        assertFalse(CrashGuard.isCrashLoop(listOf(now - 10_000L, now - 5_000L), now, window, threshold = 3))
        assertTrue(CrashGuard.isCrashLoop(listOf(now - 120_000L, now - 60_000L, now), now, window, threshold = 3))
        // Timestamp 1ms older than window should be excluded
        assertFalse(CrashGuard.isCrashLoop(listOf(now - 120_001L, now - 60_000L, now), now, window, threshold = 3))
        // Unsorted input and future timestamps ignored safely
        assertTrue(CrashGuard.isCrashLoop(listOf(now, now + 5_000L, now - 500L, now - 1_000L), now, window, threshold = 3))
    }

    @Test
    fun crashGuardPolicy_roundTripsAndPrunesTimestamps() {
        val now = 300_000L
        val raw = "100000, 200000, bad, 250000, 290000, 400000"
        val parsed = CrashGuardPolicy.parseTimestamps(raw)
        val pruned = CrashGuardPolicy.pruneTimestamps(parsed, nowMs = now, windowMs = 120_000L)
        assertEquals(listOf(200_000L, 250_000L, 290_000L), pruned)
        assertEquals("200000,250000,290000", CrashGuardPolicy.serializeTimestamps(pruned))
    }

    @Test
    fun crashGuardPolicy_formatsExitReasonWithRedaction() {
        val formatted = CrashGuardPolicy.formatExitReason(
            reasonCode = CrashGuardPolicy.EXIT_REASON_ANR,
            description = "ANR with gsk_supersecret12345",
            timestampMs = 0L,
        )
        assertTrue(formatted.startsWith("ANR at 1970-01-01T00:00:00Z:"))
        assertFalse(formatted.contains("gsk_supersecret12345"))
        assertTrue(formatted.contains("[redacted]"))
    }

    // --- StartupTimer tests ---

    @Test
    fun startupTimer_recordsStepsAndTotalWithInjectableClock() {
        var fakeNanos = 1_000_000_000L
        val timer = StartupTimer(clockNanos = { fakeNanos })

        val a = timer.measure("ring_log_init") {
            fakeNanos += 12_500_000L // 12.5 ms
            42
        }
        assertEquals(42, a)

        fakeNanos += 2_000_000L // 2.0 ms gap between steps

        timer.measure("crash_guard_install") {
            fakeNanos += 5_500_000L // 5.5 ms
        }

        val report = timer.finish()
        assertEquals(2, report.steps.size)
        assertEquals("ring_log_init", report.steps[0].name)
        assertEquals(12.5, report.steps[0].durationMs, 0.001)
        assertEquals("crash_guard_install", report.steps[1].name)
        assertEquals(5.5, report.steps[1].durationMs, 0.001)
        assertEquals(20.0, report.totalMs, 0.001)
        assertEquals(
            "Startup: 20.0ms (ring_log_init=12.5ms, crash_guard_install=5.5ms)",
            report.formatSummary(),
        )
    }

    @Test
    fun startupTimer_recordsStepEvenWhenBlockThrows() {
        var fakeNanos = 0L
        val timer = StartupTimer(clockNanos = { fakeNanos })

        var caught = false
        try {
            timer.measure("boom") {
                fakeNanos += 3_000_000L
                throw IllegalStateException("fail")
            }
        } catch (_: IllegalStateException) {
            caught = true
        }

        assertTrue(caught)
        val report = timer.finish()
        assertEquals(1, report.steps.size)
        assertEquals("boom", report.steps[0].name)
        assertEquals(3.0, report.steps[0].durationMs, 0.001)
    }
}
