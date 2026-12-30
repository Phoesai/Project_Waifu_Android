package com.phoesai.waifuagent.core.ai

/**
 * Deterministic action returned by [decideFailover] after a model call failure.
 */
enum class FailoverAction {
    /** Retry the same provider/model after a backoff delay. */
    RETRY_SAME,

    /** Switch to the next available provider/model in the routing chain. */
    FAILOVER_NEXT,

    /** Abort the attempt chain and surface the failure. */
    STOP,
}

/**
 * Pure deterministic failover decision matrix for a failed model call.
 *
 * @param error classified failure for the current attempt
 * @param attempt zero-based retry attempt index (0 on the initial failure)
 * @param maxRetries maximum number of same-provider retries allowed for transient errors
 * @param hasNextProvider whether another fallback provider exists in the routing chain
 */
fun decideFailover(
    error: ModelError,
    attempt: Int,
    maxRetries: Int,
    hasNextProvider: Boolean,
): FailoverAction = when (error) {
    // Request-level failures should stop immediately rather than looping or bypassing safety.
    ModelError.ContentRefused,
    ModelError.ContextTooLong -> FailoverAction.STOP

    // Provider/model-scoped permanent failures: never retry same, failover if possible.
    ModelError.Auth,
    ModelError.QuotaExceeded,
    ModelError.ModelNotFound,
    ModelError.ToolsUnsupported,
    is ModelError.BadResponse,
    is ModelError.Unknown -> if (hasNextProvider) FailoverAction.FAILOVER_NEXT else FailoverAction.STOP

    // Transient failures: retry same up to maxRetries, then failover or stop.
    is ModelError.RateLimited,
    is ModelError.ModelNotAvailable,
    is ModelError.Server,
    is ModelError.Network -> when {
        attempt < maxRetries -> FailoverAction.RETRY_SAME
        hasNextProvider -> FailoverAction.FAILOVER_NEXT
        else -> FailoverAction.STOP
    }
}

/**
 * Returns the next provider index in a chain of size [totalProviders], or `null` if none remain
 * or inputs are out of range.
 */
fun nextProviderIndex(currentIndex: Int, totalProviders: Int): Int? {
    if (totalProviders <= 0 || currentIndex < 0) return null
    val next = currentIndex + 1
    return if (next < totalProviders) next else null
}
