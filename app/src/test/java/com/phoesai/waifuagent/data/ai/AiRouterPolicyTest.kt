package com.phoesai.waifuagent.data.ai

import com.phoesai.waifuagent.core.ai.FailoverAction
import com.phoesai.waifuagent.core.ai.ModelError
import com.phoesai.waifuagent.core.ai.RetryPolicy
import com.phoesai.waifuagent.core.net.RateLimitGovernor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AiRouterPolicyTest {

    private fun deterministicPolicy(
        maxRetries: Int = 2,
        baseDelayMs: Long = 600L,
        maxDelayMs: Long = 5_000L,
        taskWaitBudgetMs: Long = 30_000L,
    ) = RetryPolicy(
        maxRetries = maxRetries,
        baseDelayMs = baseDelayMs,
        maxDelayMs = maxDelayMs,
        taskWaitBudgetMs = taskWaitBudgetMs,
        jitterProvider = { 1.0 },
    )

    @Test
    fun cooldownSkipReasonStartsWithSkippedAndRoundsUpSeconds() {
        assertEquals("Skipped: rate-limit cooldown (1s remaining).", formatCooldownSkipReason(1L))
        assertEquals("Skipped: rate-limit cooldown (1s remaining).", formatCooldownSkipReason(1_000L))
        assertEquals("Skipped: rate-limit cooldown (3s remaining).", formatCooldownSkipReason(2_100L))
        assertEquals("Skipped: rate-limit cooldown (0s remaining).", formatCooldownSkipReason(-50L))
    }

    @Test
    fun rateLimit429WithRetryAfterRecordsCooldownAndHonorsDelay() {
        var now = 1_000L
        val governor = RateLimitGovernor(nowMs = { now })
        val key = providerRateLimitKey(AiProvider.GEMINI, "gemini-2.5-flash")

        val decision = evaluateHttpFailure(
            rateKey = key,
            statusCode = 429,
            retryAfterHeader = "4",
            detail = "HTTP 429: Too many requests",
            attempt = 0,
            hasNextProvider = true,
            elapsedWaitMs = 0L,
            governor = governor,
            retryPolicy = deterministicPolicy(),
        )

        assertTrue(decision.error is ModelError.RateLimited)
        assertEquals(FailoverAction.RETRY_SAME, decision.action)
        assertEquals(4_000L, decision.retryDelayMs)
        assertEquals(4_000L, decision.appliedCooldownMs)
        assertTrue(governor.isCoolingDown(key))
        assertEquals(4_000L, governor.remainingCooldownMs(key))

        now += 4_000L
        assertFalse(governor.isCoolingDown(key))
    }

    @Test
    fun rateLimit429WithoutRetryAfterAppliesExponentialCooldownAndSuccessClears() {
        val now = 10_000L
        val governor = RateLimitGovernor(nowMs = { now })
        val key = providerRateLimitKey(AiProvider.GROQ, "llama-3.3-70b-versatile")

        val first = evaluateHttpFailure(
            rateKey = key,
            statusCode = 429,
            retryAfterHeader = null,
            detail = "HTTP 429",
            attempt = 0,
            hasNextProvider = true,
            elapsedWaitMs = 0L,
            governor = governor,
            retryPolicy = deterministicPolicy(),
        )
        assertEquals(1_000L, first.appliedCooldownMs)
        assertEquals(FailoverAction.RETRY_SAME, first.action)

        val second = evaluateHttpFailure(
            rateKey = key,
            statusCode = 429,
            retryAfterHeader = null,
            detail = "HTTP 429",
            attempt = 1,
            hasNextProvider = true,
            elapsedWaitMs = 600L,
            governor = governor,
            retryPolicy = deterministicPolicy(),
        )
        assertEquals(2_000L, second.appliedCooldownMs)
        assertTrue(governor.isCoolingDown(key))

        governor.recordSuccess(key)
        assertFalse(governor.isCoolingDown(key))
        assertEquals(0L, governor.remainingCooldownMs(key))
    }

    @Test
    fun exhaustedRetriesAndWaitBudgetFailoverToNextProvider() {
        val governor = RateLimitGovernor(nowMs = { 0L })
        val key = providerRateLimitKey(AiProvider.GEMINI, "gemini-2.5-flash")

        val exhausted = evaluateHttpFailure(
            rateKey = key,
            statusCode = 429,
            retryAfterHeader = "2",
            detail = "HTTP 429",
            attempt = 2,
            hasNextProvider = true,
            elapsedWaitMs = 0L,
            governor = governor,
            retryPolicy = deterministicPolicy(maxRetries = 2),
        )
        assertEquals(FailoverAction.FAILOVER_NEXT, exhausted.action)
        assertNull(exhausted.retryDelayMs)

        val budgetExceeded = evaluateHttpFailure(
            rateKey = key,
            statusCode = 503,
            retryAfterHeader = null,
            detail = "HTTP 503",
            attempt = 0,
            hasNextProvider = true,
            elapsedWaitMs = 29_900L,
            governor = governor,
            retryPolicy = deterministicPolicy(maxRetries = 2, taskWaitBudgetMs = 30_000L),
        )
        assertTrue(budgetExceeded.error is ModelError.ModelNotAvailable)
        assertEquals(FailoverAction.FAILOVER_NEXT, budgetExceeded.action)
        assertNull(budgetExceeded.retryDelayMs)
    }

    @Test
    fun authFailsOverImmediatelyAndContextTooLongStopsChain() {
        val governor = RateLimitGovernor(nowMs = { 0L })
        val key = providerRateLimitKey(AiProvider.GEMINI, "gemini-2.5-flash")

        val auth = evaluateHttpFailure(
            rateKey = key,
            statusCode = 401,
            retryAfterHeader = null,
            detail = "HTTP 401: Unauthorized",
            attempt = 0,
            hasNextProvider = true,
            elapsedWaitMs = 0L,
            governor = governor,
            retryPolicy = deterministicPolicy(),
        )
        assertEquals(ModelError.Auth, auth.error)
        assertEquals(FailoverAction.FAILOVER_NEXT, auth.action)
        assertNull(auth.appliedCooldownMs)
        assertFalse(governor.isCoolingDown(key))

        val contextTooLong = evaluateHttpFailure(
            rateKey = key,
            statusCode = 400,
            retryAfterHeader = null,
            detail = "HTTP 400: maximum context length exceeded",
            attempt = 0,
            hasNextProvider = true,
            elapsedWaitMs = 0L,
            governor = governor,
            retryPolicy = deterministicPolicy(),
        )
        assertEquals(ModelError.ContextTooLong, contextTooLong.error)
        assertEquals(FailoverAction.STOP, contextTooLong.action)
    }

    @Test
    fun redactApiKeyAndSecretsStripsLiteralKeysAndProviderTokenPatterns() {
        val apiKey = "my-super-secret-provider-key"
        val raw = "Invalid key $apiKey AIzaSyTestKey123456789 gsk_abc1234567 sk-or-v1-xyz98765432 Bearer tok_secret123 ?key=rawkey999"
        val clean = redactApiKeyAndSecrets(raw, apiKey)

        assertFalse(clean.contains(apiKey))
        assertFalse(clean.contains("AIzaSyTestKey123456789"))
        assertFalse(clean.contains("gsk_abc1234567"))
        assertFalse(clean.contains("sk-or-v1-xyz98765432"))
        assertFalse(clean.contains("tok_secret123"))
        assertFalse(clean.contains("rawkey999"))
        assertTrue(clean.contains("[redacted]"))
    }
}
