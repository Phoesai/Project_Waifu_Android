package com.phoesai.waifuagent.ui

import com.phoesai.waifuagent.data.ai.AiProvider
import com.phoesai.waifuagent.data.ai.AttemptSummary
import com.phoesai.waifuagent.data.ai.DEFAULT_OPENROUTER_FREE_MODEL
import com.phoesai.waifuagent.ui.components.FallbackAttemptStatus
import com.phoesai.waifuagent.ui.components.formatFallbackLatency
import com.phoesai.waifuagent.ui.components.formatFallbackStatusLabel
import com.phoesai.waifuagent.ui.components.resolveFallbackChain
import com.phoesai.waifuagent.ui.components.sanitizeFallbackReason
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FallbackChainCardTest {

    @Test
    fun emptyAttemptsMarksAllProvidersNotAttemptedWithoutFabricatedLatency() {
        val summary = resolveFallbackChain(attempts = emptyList())

        assertFalse(summary.hasAnyAttempt)
        assertFalse(summary.usedFallback)
        assertFalse(summary.allFailed)
        assertNull(summary.activeProvider)
        assertEquals(AiProvider.FALLBACK_ORDER, summary.rows.map { it.provider })
        summary.rows.forEach { row ->
            assertEquals(FallbackAttemptStatus.NOT_ATTEMPTED, row.status)
            assertNull(row.latencyMs)
            assertNull(row.reason)
            assertEquals("NOT ATTEMPTED", formatFallbackStatusLabel(row.status))
        }
    }

    @Test
    fun singleProviderSuccessMarksOnlyPrimarySucceeded() {
        val summary = resolveFallbackChain(
            attempts = emptyList(),
            succeededProvider = AiProvider.GEMINI,
            succeededModel = "gemini-2.5-flash",
        )

        assertTrue(summary.hasAnyAttempt)
        assertFalse(summary.usedFallback)
        assertFalse(summary.allFailed)
        assertEquals(AiProvider.GEMINI, summary.activeProvider)

        val gemini = summary.rows[0]
        val groq = summary.rows[1]
        val openRouter = summary.rows[2]

        assertEquals(FallbackAttemptStatus.SUCCEEDED, gemini.status)
        assertEquals("gemini-2.5-flash", gemini.model)
        assertNull(gemini.reason)
        assertNull(gemini.latencyMs)

        assertEquals(FallbackAttemptStatus.NOT_ATTEMPTED, groq.status)
        assertEquals(FallbackAttemptStatus.NOT_ATTEMPTED, openRouter.status)
    }

    @Test
    fun multiStepFallbackMapsGeminiFailedGroqFailedOpenRouterFreeSucceeded() {
        val attempts = listOf(
            AttemptSummary(
                provider = AiProvider.GEMINI,
                model = "gemini-2.5-flash",
                detail = "HTTP 429: Quota exceeded",
            ),
            AttemptSummary(
                provider = AiProvider.GROQ,
                model = "llama-3.3-70b-versatile",
                detail = "Request timed out.",
            ),
        )

        val summary = resolveFallbackChain(
            attempts = attempts,
            succeededProvider = AiProvider.OPENROUTER,
            succeededModel = DEFAULT_OPENROUTER_FREE_MODEL,
        )

        assertTrue(summary.hasAnyAttempt)
        assertTrue(summary.usedFallback)
        assertFalse(summary.allFailed)
        assertEquals(AiProvider.OPENROUTER, summary.activeProvider)

        assertEquals(FallbackAttemptStatus.FAILED, summary.rows[0].status)
        assertEquals("HTTP 429: Quota exceeded", summary.rows[0].reason)
        assertEquals(FallbackAttemptStatus.FAILED, summary.rows[1].status)
        assertEquals("Request timed out.", summary.rows[1].reason)
        assertEquals(FallbackAttemptStatus.SUCCEEDED, summary.rows[2].status)
        assertEquals(DEFAULT_OPENROUTER_FREE_MODEL, summary.rows[2].model)
        assertNull(summary.rows[2].reason)
    }

    @Test
    fun allFailedChainSetsAllFailedTrueAndNoActiveProvider() {
        val attempts = listOf(
            AttemptSummary(AiProvider.GEMINI, "gemini-2.5-flash", "HTTP 500"),
            AttemptSummary(AiProvider.GROQ, "llama-3.3-70b-versatile", "HTTP 503"),
            AttemptSummary(AiProvider.OPENROUTER, DEFAULT_OPENROUTER_FREE_MODEL, "Network error (IOException)."),
        )

        val summary = resolveFallbackChain(
            attempts = attempts,
            succeededProvider = null,
        )

        assertTrue(summary.hasAnyAttempt)
        assertFalse(summary.usedFallback)
        assertTrue(summary.allFailed)
        assertNull(summary.activeProvider)
        summary.rows.forEach { row ->
            assertEquals(FallbackAttemptStatus.FAILED, row.status)
            assertNull(row.latencyMs)
        }
    }

    @Test
    fun skippedTextOnlyFallbackProviderIsClassifiedAsSkipped() {
        val attempts = listOf(
            AttemptSummary(AiProvider.GEMINI, "gemini-2.5-flash", "HTTP 500"),
            AttemptSummary(
                AiProvider.GROQ,
                "llama-3.3-70b-versatile",
                "Skipped: image input cannot be sent to text-only fallback provider.",
            ),
        )

        val summary = resolveFallbackChain(attempts = attempts, succeededProvider = null)

        assertEquals(FallbackAttemptStatus.FAILED, summary.rows[0].status)
        assertEquals(FallbackAttemptStatus.SKIPPED, summary.rows[1].status)
        assertEquals(FallbackAttemptStatus.NOT_ATTEMPTED, summary.rows[2].status)
        assertTrue(summary.allFailed)
    }

    @Test
    fun missingOrNegativeLatencyStaysAbsentAndRealLatencyFormatsCleanly() {
        val attempts = listOf(
            AttemptSummary(AiProvider.GEMINI, "gemini-2.5-flash", "HTTP 429"),
        )
        val summary = resolveFallbackChain(
            attempts = attempts,
            succeededProvider = AiProvider.GROQ,
            succeededModel = "llama-3.3-70b-versatile",
            latencyMsByProvider = mapOf(
                AiProvider.GEMINI to -50L,
                AiProvider.GROQ to 420L,
            ),
        )

        assertNull(summary.rows[0].latencyMs)
        assertNull(formatFallbackLatency(summary.rows[0].latencyMs))
        assertEquals(420L, summary.rows[1].latencyMs)
        assertEquals("420 ms", formatFallbackLatency(summary.rows[1].latencyMs))
        assertEquals("1.5 s", formatFallbackLatency(1_500L))
        assertNull(summary.rows[2].latencyMs)
        assertNull(formatFallbackLatency(null))
    }

    @Test
    fun errorSanitizationRedactsApiKeysAndTokensAndTruncates() {
        val raw = "HTTP 401: invalid AIzaSyDUMMYKEY123456789 gsk_secret12345678 sk-or-v1-secret12345678 Bearer tok_abcdef123456 ?key=abc123def456"
        val clean = sanitizeFallbackReason(raw).orEmpty()

        assertFalse(clean.contains("AIzaSyDUMMYKEY123456789"))
        assertFalse(clean.contains("gsk_secret12345678"))
        assertFalse(clean.contains("sk-or-v1-secret12345678"))
        assertFalse(clean.contains("tok_abcdef123456"))
        assertFalse(clean.contains("abc123def456"))
        assertTrue(clean.contains("[redacted]"))

        val attempts = listOf(
            AttemptSummary(AiProvider.GEMINI, "gemini-2.5-flash", raw),
        )
        val rowReason = resolveFallbackChain(attempts = attempts).rows[0].reason.orEmpty()
        assertFalse(rowReason.contains("AIzaSyDUMMYKEY123456789"))
        assertTrue(rowReason.contains("[redacted]"))

        val longReason = "e".repeat(250)
        assertEquals(140, sanitizeFallbackReason(longReason, maxLength = 140)?.length)
        assertNull(sanitizeFallbackReason("   "))
    }
}
