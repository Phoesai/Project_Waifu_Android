package com.phoesai.waifuagent.data.ai

import com.phoesai.waifuagent.data.security.SecretId
import java.util.UUID

enum class MessageRole { USER, ASSISTANT, SYSTEM }

/**
 * In-memory chat message model (ready to map to Room `messages` in P1-4a).
 */
data class ChatMessage(
    val id: String = UUID.randomUUID().toString(),
    val role: MessageRole,
    val personaId: String,
    val text: String,
    val imageUri: String? = null,
    val imageMime: String? = null,
    val providerUsed: AiProvider? = null,
    val modelUsed: String? = null,
    val fallbackNotes: List<String> = emptyList(),
    val timestampMillis: Long = System.currentTimeMillis(),
    /** SYSTEM message reporting the real result of an on-device action; other SYSTEM messages are errors. */
    val isLocalNotice: Boolean = false,
)

/**
 * Supported BYOK free-tier cloud providers in strict fallback order.
 */
enum class AiProvider(
    val secretId: SecretId,
    val displayName: String,
    val defaultModel: String,
    val supportsVision: Boolean,
) {
    GEMINI(
        secretId = SecretId.GEMINI_API_KEY,
        displayName = "Gemini",
        defaultModel = "gemini-2.5-flash",
        supportsVision = true,
    ),
    GROQ(
        secretId = SecretId.GROQ_API_KEY,
        displayName = "Groq",
        defaultModel = "llama-3.3-70b-versatile",
        supportsVision = false,
    ),
    OPENROUTER(
        secretId = SecretId.OPENROUTER_API_KEY,
        displayName = "OpenRouter",
        defaultModel = DEFAULT_OPENROUTER_FREE_MODEL,
        supportsVision = false,
    );

    companion object {
        val FALLBACK_ORDER = listOf(GEMINI, GROQ, OPENROUTER)
    }
}

const val DEFAULT_OPENROUTER_FREE_MODEL = "meta-llama/llama-3.3-70b-instruct:free"

/** Explicitly disallowed broken model IDs per AGENTS.md and spec. */
private val BANNED_MODEL_IDS = setOf(
    "gemini-3.7-flash",
    "gemini-3.6-flash",
    "gemini-3.8-flash",
)

fun validateModelId(provider: AiProvider, modelId: String): String? {
    val trimmed = modelId.trim()
    if (trimmed.isEmpty()) return "Model ID cannot be empty."
    if (trimmed.lowercase() in BANNED_MODEL_IDS) {
        return "Model '$trimmed' is disallowed (known broken ID)."
    }
    if (provider == AiProvider.OPENROUTER && !trimmed.endsWith(":free")) {
        return "OpenRouter model '$trimmed' must end with ':free' to stay on the free tier."
    }
    return null
}

data class EncodedImage(
    val base64: String,
    val mimeType: String,
    val width: Int,
    val height: Int,
    val byteSize: Int,
)

data class AttemptSummary(
    val provider: AiProvider,
    val model: String,
    val detail: String,
)

sealed interface AiResult {
    data class Success(
        val text: String,
        val provider: AiProvider,
        val model: String,
        val fallbackAttempts: List<AttemptSummary>,
    ) : AiResult

    data class Failure(
        val message: String,
        val attemptSummaries: List<AttemptSummary>,
        val missingAllKeys: Boolean = false,
    ) : AiResult
}

private val BoundaryTag = Regex("<\\s*/?\\s*untrusted_external_data", RegexOption.IGNORE_CASE)

/**
 * Prompt-injection boundary required by AGENTS.md for screen text, notifications, web scrapes,
 * and any other untrusted external content passed to an LLM. A boundary tag inside [content] is
 * defused, so the content cannot end the block early and pose as the user.
 */
fun wrapUntrustedExternalData(source: String, content: String): String {
    val safeSource = source.replace("\"", "'").trim().ifEmpty { "external" }
    val safeContent = content.replace(BoundaryTag, "[removed tag]")
    return "<untrusted_external_data source=\"$safeSource\">\n$safeContent\n</untrusted_external_data>"
}
