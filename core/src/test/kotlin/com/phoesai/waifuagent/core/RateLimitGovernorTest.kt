package com.phoesai.waifuagent.core

import com.phoesai.waifuagent.core.net.RateLimitGovernor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RateLimitGovernorTest {

    @Test
    fun exponentialBackoffProgressesAndCapsAt60Seconds() {
        var now = 1_000L
        val governor = RateLimitGovernor(nowMs = { now })

        val expected = listOf(1_000L, 2_000L, 4_000L, 8_000L, 16_000L, 32_000L, 60_000L, 60_000L)
        for (delay in expected) {
            val applied = governor.record429("openai")
            assertEquals(delay, applied)
            assertEquals(delay, governor.remainingCooldownMs("openai"))
            assertTrue(governor.isCoolingDown("openai"))
        }
    }

    @Test
    fun retryAfterIsHonoredAndCappedAt30Seconds() {
        var now = 0L
        val governor = RateLimitGovernor(nowMs = { now })

        assertEquals(5_000L, governor.record429("anthropic", retryAfterMs = 5_000L))
        assertEquals(5_000L, governor.remainingCooldownMs("anthropic"))

        assertEquals(
            RateLimitGovernor.MAX_RETRY_AFTER_CAP_MS,
            governor.record429("anthropic", retryAfterMs = 120_000L),
        )
        assertEquals(30_000L, governor.remainingCooldownMs("anthropic"))
    }

    @Test
    fun keysAreIsolatedAndSuccessResetsBackoff() {
        var now = 10_000L
        val governor = RateLimitGovernor(nowMs = { now })

        governor.record429("provider-a")
        governor.record429("provider-a")
        assertEquals(2_000L, governor.remainingCooldownMs("provider-a"))
        assertEquals(0L, governor.remainingCooldownMs("provider-b"))
        assertFalse(governor.isCoolingDown("provider-b"))

        governor.recordSuccess("provider-a")
        assertEquals(0L, governor.remainingCooldownMs("provider-a"))
        assertFalse(governor.isCoolingDown("provider-a"))

        // Backoff starts back at 1s after success
        assertEquals(1_000L, governor.record429("provider-a"))
    }

    @Test
    fun cooldownExpiresWhenClockAdvances() {
        var now = 5_000L
        val governor = RateLimitGovernor(nowMs = { now })

        governor.record429("gemini", retryAfterMs = 3_000L)
        assertTrue(governor.isCoolingDown("gemini"))
        assertEquals(3_000L, governor.remainingCooldownMs("gemini"))

        now = 6_500L
        assertEquals(1_500L, governor.remainingCooldownMs("gemini"))
        assertTrue(governor.isCoolingDown("gemini"))

        now = 8_000L
        assertEquals(0L, governor.remainingCooldownMs("gemini"))
        assertFalse(governor.isCoolingDown("gemini"))

        now = 12_000L
        assertEquals(0L, governor.remainingCooldownMs("gemini"))
        assertFalse(governor.isCoolingDown("gemini"))
    }
}
