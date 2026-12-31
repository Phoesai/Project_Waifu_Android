package com.phoesai.waifuagent.core.net

import java.util.concurrent.ConcurrentHashMap

/**
 * Thread-safe, pure-JVM per-key rate-limit cooldown tracker with an injectable clock.
 *
 * When a key receives HTTP 429, [record429] either honors a provided `Retry-After` duration
 * (capped at [MAX_RETRY_AFTER_CAP_MS]) or applies exponential backoff
 * (`1s -> 2s -> 4s -> 8s -> 16s -> 32s`, capped at [MAX_BACKOFF_MS]).
 */
class RateLimitGovernor(
    private val nowMs: () -> Long = System::currentTimeMillis,
) {
    private data class KeyState(
        val consecutive429: Int,
        val cooldownUntilMs: Long,
    )

    private val states = ConcurrentHashMap<String, KeyState>()

    /**
     * Records a 429 response for [key] and sets its cooldown window.
     *
     * @param key logical bucket key (e.g., provider id or provider:model)
     * @param retryAfterMs optional parsed `Retry-After` duration in milliseconds
     * @return the applied cooldown duration in milliseconds
     */
    fun record429(key: String, retryAfterMs: Long? = null): Long {
        val now = nowMs()
        var appliedDelayMs = 0L

        states.compute(key) { _, existing ->
            val nextCount = (existing?.consecutive429 ?: 0) + 1
            appliedDelayMs = if (retryAfterMs != null && retryAfterMs >= 0L) {
                retryAfterMs.coerceAtMost(MAX_RETRY_AFTER_CAP_MS)
            } else {
                exponentialBackoffMs(nextCount)
            }
            KeyState(
                consecutive429 = nextCount,
                cooldownUntilMs = now + appliedDelayMs,
            )
        }

        return appliedDelayMs
    }

    /**
     * Clears cooldown and consecutive 429 count for [key] after a successful call.
     */
    fun recordSuccess(key: String) {
        states.remove(key)
    }

    /**
     * Returns the remaining cooldown duration in milliseconds for [key], or `0` if ready.
     */
    fun remainingCooldownMs(key: String): Long {
        val state = states[key] ?: return 0L
        return (state.cooldownUntilMs - nowMs()).coerceAtLeast(0L)
    }

    /**
     * Returns `true` if [key] is currently in a rate-limit cooldown window.
     */
    fun isCoolingDown(key: String): Boolean = remainingCooldownMs(key) > 0L

    /**
     * Returns a snapshot of all active cooling-down keys mapped to their remaining cooldown ms.
     */
    fun snapshot(): Map<String, Long> {
        val now = nowMs()
        val active = mutableMapOf<String, Long>()
        for ((key, state) in states) {
            val remaining = (state.cooldownUntilMs - now).coerceAtLeast(0L)
            if (remaining > 0L) {
                active[key] = remaining
            }
        }
        return active
    }

    private fun exponentialBackoffMs(consecutive429: Int): Long {
        val exponent = (consecutive429 - 1).coerceAtLeast(0)
        var delay = INITIAL_BACKOFF_MS
        repeat(exponent) {
            if (delay >= MAX_BACKOFF_MS) return MAX_BACKOFF_MS
            delay = if (delay > Long.MAX_VALUE / 2L) MAX_BACKOFF_MS else (delay * 2L).coerceAtMost(MAX_BACKOFF_MS)
        }
        return delay.coerceAtMost(MAX_BACKOFF_MS)
    }

    companion object {
        const val INITIAL_BACKOFF_MS: Long = 1_000L
        const val MAX_BACKOFF_MS: Long = 60_000L
        const val MAX_RETRY_AFTER_CAP_MS: Long = 30_000L
    }
}
