package com.phoesai.waifuagent.core.ai

/** Maximum Retry-After delay honored by [parseRetryAfterMs] (60 seconds). */
const val MAX_RETRY_AFTER_MS: Long = 60_000L

/**
 * Typed classification of AI model/provider failures (pure Kotlin, zero Android dependencies).
 */
sealed class ModelError {
    /** Missing, invalid, or unauthorized credentials (HTTP 401/403). */
    data object Auth : ModelError()

    /** Account or project quota/billing exhausted (HTTP 402 or quota-exhausted 429). */
    data object QuotaExceeded : ModelError()

    /** Provider rate limit hit (HTTP 429), optionally carrying a parsed Retry-After delay. */
    data class RateLimited(val retryAfterMs: Long? = null) : ModelError()

    /** Request payload exceeded the model context window (HTTP 413 or token-limit 400). */
    data object ContextTooLong : ModelError()

    /** Requested model identifier does not exist or is unavailable to the account (HTTP 404). */
    data object ModelNotFound : ModelError()

    /** Model is temporarily unavailable or overloaded (HTTP 503). */
    data class ModelNotAvailable(val statusCode: Int? = null) : ModelError()

    /** Target model does not support tool/function calling. */
    data object ToolsUnsupported : ModelError()

    /** Malformed or rejected request/response payload (e.g., HTTP 400/422). */
    data class BadResponse(val detail: String = "") : ModelError()

    /** Provider 5xx server failure. */
    data class Server(val statusCode: Int) : ModelError()

    /** Transport, timeout, or connectivity failure (e.g., HTTP 408 or socket error). */
    data class Network(val detail: String = "") : ModelError()

    /** Request or output was blocked by content safety/policy filters. */
    data object ContentRefused : ModelError()

    /** Unclassified failure. */
    data class Unknown(val detail: String = "") : ModelError()
}

/**
 * Returns `true` if the error is typically transient and eligible for retry before failover.
 */
fun ModelError.isTransient(): Boolean = when (this) {
    is ModelError.RateLimited,
    is ModelError.ModelNotAvailable,
    is ModelError.Server,
    is ModelError.Network -> true
    ModelError.Auth,
    ModelError.QuotaExceeded,
    ModelError.ContextTooLong,
    ModelError.ModelNotFound,
    ModelError.ToolsUnsupported,
    is ModelError.BadResponse,
    ModelError.ContentRefused,
    is ModelError.Unknown -> false
}

/**
 * Parses a numeric `Retry-After` HTTP header value (in seconds, integer or fractional) into
 * milliseconds, clamped safely to `0..MAX_RETRY_AFTER_MS`. Returns `null` if missing, blank,
 * negative, non-finite, or non-numeric.
 */
fun parseRetryAfterMs(headerValue: String?): Long? {
    val raw = headerValue?.trim() ?: return null
    if (raw.isEmpty()) return null
    val seconds = raw.toDoubleOrNull() ?: return null
    if (!seconds.isFinite() || seconds < 0.0) return null
    val maxSeconds = MAX_RETRY_AFTER_MS / 1000.0
    val clampedSeconds = seconds.coerceAtMost(maxSeconds)
    return (clampedSeconds * 1000.0).toLong().coerceIn(0L, MAX_RETRY_AFTER_MS)
}

/**
 * Classifies an HTTP status code (and optional `Retry-After` header / error detail text) into a
 * [ModelError].
 */
fun classifyHttpError(
    statusCode: Int,
    retryAfterHeader: String? = null,
    detail: String = "",
): ModelError {
    val normalizedDetail = detail.trim()
    val lower = normalizedDetail.lowercase()

    return when (statusCode) {
        401, 403 -> ModelError.Auth
        402 -> ModelError.QuotaExceeded
        404 -> ModelError.ModelNotFound
        408 -> ModelError.Network(normalizedDetail.ifEmpty { "HTTP $statusCode" })
        413 -> ModelError.ContextTooLong
        429 -> {
            if (lower.contains("insufficient_quota") || lower.contains("quota_exceeded")) {
                ModelError.QuotaExceeded
            } else {
                ModelError.RateLimited(parseRetryAfterMs(retryAfterHeader))
            }
        }
        400, 422 -> when {
            lower.contains("context_length") ||
                lower.contains("context length") ||
                lower.contains("maximum context") ||
                lower.contains("too many tokens") ||
                lower.contains("token limit") -> ModelError.ContextTooLong
            lower.contains("does not support tools") ||
                lower.contains("tools are not supported") ||
                lower.contains("tool use is not supported") ||
                lower.contains("function calling is not supported") -> ModelError.ToolsUnsupported
            lower.contains("model_not_found") ||
                lower.contains("model not found") ||
                lower.contains("no such model") -> ModelError.ModelNotFound
            lower.contains("content_filter") ||
                lower.contains("policy violation") ||
                lower.contains("safety") ||
                lower.contains("refused") -> ModelError.ContentRefused
            else -> ModelError.BadResponse(normalizedDetail.ifEmpty { "HTTP $statusCode" })
        }
        503 -> ModelError.ModelNotAvailable(statusCode)
        in 500..599 -> ModelError.Server(statusCode)
        else -> ModelError.Unknown(normalizedDetail.ifEmpty { "HTTP $statusCode" })
    }
}
