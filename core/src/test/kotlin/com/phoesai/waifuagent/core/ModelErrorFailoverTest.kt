package com.phoesai.waifuagent.core

import com.phoesai.waifuagent.core.ai.FailoverAction
import com.phoesai.waifuagent.core.ai.MAX_RETRY_AFTER_MS
import com.phoesai.waifuagent.core.ai.ModelError
import com.phoesai.waifuagent.core.ai.RetryPolicy
import com.phoesai.waifuagent.core.ai.classifyHttpError
import com.phoesai.waifuagent.core.ai.decideFailover
import com.phoesai.waifuagent.core.ai.isTransient
import com.phoesai.waifuagent.core.ai.nextProviderIndex
import com.phoesai.waifuagent.core.ai.parseRetryAfterMs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ModelErrorFailoverTest {

    @Test
    fun classifyHttpErrorMapsStandardStatusCodes() {
        assertEquals(ModelError.Auth, classifyHttpError(401))
        assertEquals(ModelError.Auth, classifyHttpError(403))
        assertEquals(ModelError.QuotaExceeded, classifyHttpError(402))
        assertEquals(ModelError.ModelNotFound, classifyHttpError(404))
        assertEquals(ModelError.ContextTooLong, classifyHttpError(413))
        assertEquals(ModelError.RateLimited(3_000L), classifyHttpError(429, retryAfterHeader = "3"))
        assertEquals(ModelError.RateLimited(null), classifyHttpError(429))
        assertEquals(ModelError.QuotaExceeded, classifyHttpError(429, detail = "insufficient_quota"))
        assertEquals(ModelError.ModelNotAvailable(503), classifyHttpError(503))
        assertEquals(ModelError.Server(500), classifyHttpError(500))
        assertEquals(ModelError.Server(502), classifyHttpError(502))
        assertEquals(ModelError.Network("timeout"), classifyHttpError(408, detail = "timeout"))
        assertEquals(ModelError.BadResponse("bad json"), classifyHttpError(400, detail = "bad json"))
        assertEquals(ModelError.Unknown("HTTP 418"), classifyHttpError(418))
    }

    @Test
    fun classifyHttpErrorDetectsDetailHintsOn400() {
        assertEquals(
            ModelError.ContextTooLong,
            classifyHttpError(400, detail = "This model's maximum context length is 8192 tokens."),
        )
        assertEquals(
            ModelError.ToolsUnsupported,
            classifyHttpError(400, detail = "Tools are not supported by this model"),
        )
        assertEquals(
            ModelError.ModelNotFound,
            classifyHttpError(400, detail = "Error: model_not_found"),
        )
        assertEquals(
            ModelError.ContentRefused,
            classifyHttpError(422, detail = "Blocked by content_filter"),
        )
    }

    @Test
    fun parseRetryAfterMsHandlesValidInvalidAndClampedValues() {
        assertNull(parseRetryAfterMs(null))
        assertNull(parseRetryAfterMs(""))
        assertNull(parseRetryAfterMs("   "))
        assertNull(parseRetryAfterMs("Wed, 21 Oct 2015 07:28:00 GMT"))
        assertNull(parseRetryAfterMs("-5"))
        assertNull(parseRetryAfterMs("NaN"))
        assertNull(parseRetryAfterMs("Infinity"))

        assertEquals(0L, parseRetryAfterMs("0"))
        assertEquals(2_000L, parseRetryAfterMs("2"))
        assertEquals(1_500L, parseRetryAfterMs(" 1.5 "))
        assertEquals(MAX_RETRY_AFTER_MS, parseRetryAfterMs("999"))
    }

    @Test
    fun isTransientFlagsMatchErrorSemantics() {
        assertTrue(ModelError.RateLimited().isTransient())
        assertTrue(ModelError.ModelNotAvailable(503).isTransient())
        assertTrue(ModelError.Server(500).isTransient())
        assertTrue(ModelError.Network("reset").isTransient())

        assertFalse(ModelError.Auth.isTransient())
        assertFalse(ModelError.QuotaExceeded.isTransient())
        assertFalse(ModelError.ContextTooLong.isTransient())
        assertFalse(ModelError.ModelNotFound.isTransient())
        assertFalse(ModelError.ToolsUnsupported.isTransient())
        assertFalse(ModelError.BadResponse("oops").isTransient())
        assertFalse(ModelError.ContentRefused.isTransient())
        assertFalse(ModelError.Unknown("?").isTransient())
    }

    @Test
    fun decideFailoverCoversTransientPermanentAndRequestErrors() {
        // Request-level errors always stop
        assertEquals(FailoverAction.STOP, decideFailover(ModelError.ContentRefused, 0, 3, hasNextProvider = true))
        assertEquals(FailoverAction.STOP, decideFailover(ModelError.ContextTooLong, 0, 3, hasNextProvider = true))

        // Provider-scoped permanent errors failover immediately if possible
        assertEquals(FailoverAction.FAILOVER_NEXT, decideFailover(ModelError.Auth, 0, 3, hasNextProvider = true))
        assertEquals(FailoverAction.STOP, decideFailover(ModelError.Auth, 0, 3, hasNextProvider = false))
        assertEquals(FailoverAction.FAILOVER_NEXT, decideFailover(ModelError.QuotaExceeded, 0, 3, hasNextProvider = true))
        assertEquals(FailoverAction.FAILOVER_NEXT, decideFailover(ModelError.ModelNotFound, 0, 3, hasNextProvider = true))
        assertEquals(FailoverAction.FAILOVER_NEXT, decideFailover(ModelError.ToolsUnsupported, 0, 3, hasNextProvider = true))

        // Transient errors retry until maxRetries, then failover or stop
        assertEquals(FailoverAction.RETRY_SAME, decideFailover(ModelError.RateLimited(), 0, 2, hasNextProvider = true))
        assertEquals(FailoverAction.RETRY_SAME, decideFailover(ModelError.Server(502), 1, 2, hasNextProvider = false))
        assertEquals(FailoverAction.FAILOVER_NEXT, decideFailover(ModelError.Network("eof"), 2, 2, hasNextProvider = true))
        assertEquals(FailoverAction.STOP, decideFailover(ModelError.Network("eof"), 2, 2, hasNextProvider = false))
    }

    @Test
    fun nextProviderIndexHandlesBounds() {
        assertEquals(1, nextProviderIndex(0, 3))
        assertEquals(2, nextProviderIndex(1, 3))
        assertNull(nextProviderIndex(2, 3))
        assertNull(nextProviderIndex(0, 1))
        assertNull(nextProviderIndex(0, 0))
        assertNull(nextProviderIndex(-1, 3))
    }

    @Test
    fun retryPolicyUsesHalfFixedHalfJitterBackoffAndRespectsCaps() {
        val zeroJitter = RetryPolicy(
            maxRetries = 4,
            baseDelayMs = 1_000L,
            maxDelayMs = 5_000L,
            taskWaitBudgetMs = 30_000L,
            jitterProvider = { 0.0 },
        )
        assertEquals(500L, zeroJitter.delayFor(0, ModelError.Server(500), 0L))
        assertEquals(1_000L, zeroJitter.delayFor(1, ModelError.Server(500), 0L))
        assertEquals(2_000L, zeroJitter.delayFor(2, ModelError.Server(500), 0L))
        assertEquals(2_500L, zeroJitter.delayFor(3, ModelError.Server(500), 0L))

        val fullJitter = zeroJitter.copy(jitterProvider = { 1.0 })
        assertEquals(1_000L, fullJitter.delayFor(0, ModelError.Server(500), 0L))
        assertEquals(2_000L, fullJitter.delayFor(1, ModelError.Server(500), 0L))
        assertEquals(4_000L, fullJitter.delayFor(2, ModelError.Server(500), 0L))
        assertEquals(5_000L, fullJitter.delayFor(3, ModelError.Server(500), 0L))
    }

    @Test
    fun retryPolicyHonorsRetryAfterAndStopsOnBudgetOrRetryExhaustion() {
        val policy = RetryPolicy(
            maxRetries = 2,
            baseDelayMs = 500L,
            maxDelayMs = 4_000L,
            taskWaitBudgetMs = 5_000L,
            jitterProvider = { 0.5 },
        )

        // Honors Retry-After capped to maxDelayMs
        assertEquals(2_500L, policy.delayFor(0, ModelError.RateLimited(2_500L), 0L))
        assertEquals(4_000L, policy.delayFor(0, ModelError.RateLimited(12_000L), 0L))

        // Exhausted task wait budget returns null
        assertNull(policy.delayFor(0, ModelError.RateLimited(2_500L), 3_000L))
        assertNull(policy.delayFor(0, ModelError.Server(503), 5_000L))

        // Exhausted retries or non-transient error returns null
        assertNull(policy.delayFor(2, ModelError.Server(500), 0L))
        assertNull(policy.delayFor(-1, ModelError.Server(500), 0L))
        assertNull(policy.delayFor(0, ModelError.Auth, 0L))
    }
}
