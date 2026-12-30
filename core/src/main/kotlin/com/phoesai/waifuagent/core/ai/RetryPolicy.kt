package com.phoesai.waifuagent.core.ai

import kotlin.random.Random

/**
 * Pure retry backoff policy with half-fixed/half-jitter exponential delay and a per-task wait
 * budget (zero Android dependencies).
 *
 * @param maxRetries maximum number of retry attempts allowed
 * @param baseDelayMs base backoff delay for attempt 0 (must be > 0)
 * @param maxDelayMs upper cap for any single retry delay (must be >= [baseDelayMs])
 * @param taskWaitBudgetMs total cumulative wait budget across retries for a task (must be >= 0)
 * @param jitterProvider injectable random source returning a value in `0.0..1.0` for deterministic tests
 */
data class RetryPolicy(
    val maxRetries: Int = 3,
    val baseDelayMs: Long = 500L,
    val maxDelayMs: Long = 10_000L,
    val taskWaitBudgetMs: Long = 30_000L,
    val jitterProvider: () -> Double = { Random.nextDouble() },
) {
    init {
        require(maxRetries >= 0) { "maxRetries must be >= 0" }
        require(baseDelayMs > 0L) { "baseDelayMs must be > 0" }
        require(maxDelayMs >= baseDelayMs) { "maxDelayMs must be >= baseDelayMs" }
        require(taskWaitBudgetMs >= 0L) { "taskWaitBudgetMs must be >= 0" }
    }

    /**
     * Computes the delay in milliseconds before retrying after [error] on zero-based [attempt],
     * or returns `null` if the error is non-transient, retries are exhausted, or the delay would
     * exceed [taskWaitBudgetMs] given [elapsedWaitMs].
     *
     * For [ModelError.RateLimited] with a non-null `retryAfterMs`, that duration is honored
     * (capped at [maxDelayMs]). Otherwise, exponential backoff `baseDelayMs * 2^attempt`
     * (capped at [maxDelayMs]) is split into half-fixed + half-jitter.
     */
    fun delayFor(attempt: Int, error: ModelError, elapsedWaitMs: Long): Long? {
        if (!error.isTransient()) return null
        if (attempt < 0 || attempt >= maxRetries) return null

        val remainingBudgetMs = taskWaitBudgetMs - elapsedWaitMs.coerceAtLeast(0L)
        if (remainingBudgetMs <= 0L) return null

        val candidate = if (error is ModelError.RateLimited && error.retryAfterMs != null) {
            error.retryAfterMs.coerceIn(0L, maxDelayMs)
        } else {
            val exponentialCap = computeExponentialCap(attempt)
            val half = exponentialCap / 2L
            val jitter = jitterProvider().coerceIn(0.0, 1.0)
            (half + (half * jitter).toLong()).coerceIn(0L, maxDelayMs)
        }

        return if (candidate > remainingBudgetMs) null else candidate
    }

    private fun computeExponentialCap(attempt: Int): Long {
        var value = baseDelayMs
        repeat(attempt) {
            if (value >= maxDelayMs) return maxDelayMs
            value = if (value > Long.MAX_VALUE / 2L) maxDelayMs else (value * 2L).coerceAtMost(maxDelayMs)
        }
        return value.coerceAtMost(maxDelayMs)
    }
}
