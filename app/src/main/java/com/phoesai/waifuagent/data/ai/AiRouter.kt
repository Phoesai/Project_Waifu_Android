package com.phoesai.waifuagent.data.ai

import android.util.Log
import com.phoesai.waifuagent.core.ai.ContextBudgetAssembler
import com.phoesai.waifuagent.core.ai.ContextBudgetConfig
import com.phoesai.waifuagent.core.ai.ContextMessage
import com.phoesai.waifuagent.core.ai.FailoverAction
import com.phoesai.waifuagent.core.ai.ModelError
import com.phoesai.waifuagent.core.ai.RetryPolicy
import com.phoesai.waifuagent.core.ai.classifyHttpError
import com.phoesai.waifuagent.core.ai.decideFailover
import com.phoesai.waifuagent.core.ai.nextProviderIndex
import com.phoesai.waifuagent.core.net.RateLimitGovernor
import com.phoesai.waifuagent.data.security.SecretResult
import com.phoesai.waifuagent.data.security.SecretStore
import com.phoesai.waifuagent.data.settings.AppSettings
import com.phoesai.waifuagent.data.settings.VoiceLanguage
import com.phoesai.waifuagent.data.voice.containsCjkScript
import com.phoesai.waifuagent.ui.theme.WaifuPersona
import java.io.IOException
import java.net.SocketTimeoutException
import java.util.Base64
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject

/**
 * Multi-provider free-tier BYOK router:
 * Gemini (gemini-2.5-flash) -> Groq (llama-3.3-70b-versatile) -> OpenRouter (:free).
 *
 * Uses buffered JSON requests/responses (no SSE streaming).
 *
 * Security & honesty invariants:
 * - API keys are sent via HTTP headers only (`x-goog-api-key` for Gemini, `Authorization: Bearer`
 *   for Groq/OpenRouter). Never in URL query strings, never logged.
 * - No fake or simulated replies. Real errors (Keystore, HTTP, timeout, missing keys) bubble up.
 * - When an image is attached, text-only fallback providers are never silently fed a stripped prompt.
 * - Providers currently cooling down in [rateLimitGovernor] are honestly skipped without hammering.
 */
class AiRouter(
    private val secretStore: SecretStore,
    private val httpClient: AiHttpClient = AiHttpClient(),
    private val rateLimitGovernor: RateLimitGovernor = RateLimitGovernor(),
    private val retryPolicy: RetryPolicy = RetryPolicy(
        maxRetries = MAX_RETRIES,
        baseDelayMs = 600L,
        maxDelayMs = 5_000L,
        taskWaitBudgetMs = 30_000L,
    ),
) {
    private val _rateLimitCooldowns = MutableStateFlow<Map<String, Long>>(emptyMap())
    /** Observable snapshot of active rate-limit cooldowns (key -> remaining ms) for F10 UI. */
    val rateLimitCooldowns: StateFlow<Map<String, Long>> = _rateLimitCooldowns.asStateFlow()

    /** Refreshes [rateLimitCooldowns] from [rateLimitGovernor] (e.g. from a UI ticker). */
    fun refreshRateLimitCooldowns() {
        _rateLimitCooldowns.value = rateLimitGovernor.snapshot()
    }

    suspend fun send(
        persona: WaifuPersona,
        settings: AppSettings,
        history: List<ChatMessage>,
        userText: String,
        attachedImage: EncodedImage? = null,
        openRouterModelOverride: String? = null,
        memoryContext: String = "",
        pendingTasksContext: String = "",
        onTryingProvider: (provider: AiProvider, isFallback: Boolean) -> Unit = { _, _ -> },
    ): AiResult {
        val attempts = mutableListOf<AttemptSummary>()
        var configuredCount = 0
        var providerAttemptIndex = 0

        val rawSystemPrompt = buildSystemPrompt(persona, settings, memoryContext, pendingTasksContext)
        val filteredHistory = trimContext(history, MAX_HISTORY_MESSAGES)
        val assembled = ContextBudgetAssembler.assemble(
            baseSystemPrompt = rawSystemPrompt,
            history = filteredHistory.map { msg ->
                ContextMessage(
                    role = if (msg.role == MessageRole.ASSISTANT) "assistant" else "user",
                    content = msg.text,
                )
            },
            config = ContextBudgetConfig(
                systemBudgetChars = ContextBudgetAssembler.DEFAULT_SYSTEM_BUDGET_CHARS,
                promptBudgetChars = ContextBudgetAssembler.DEFAULT_PROMPT_BUDGET_CHARS,
                maxHistoryMessages = MAX_HISTORY_MESSAGES,
            ),
        )
        val systemPrompt = assembled.systemPrompt
        val trimmedHistory = assembled.history.map { msg ->
            ChatMessage(
                role = if (msg.role == "assistant") MessageRole.ASSISTANT else MessageRole.USER,
                personaId = persona.id,
                text = msg.content,
            )
        }

        for ((providerIndex, provider) in AiProvider.FALLBACK_ORDER.withIndex()) {
            val model = resolveModel(provider, openRouterModelOverride)
            val modelError = validateModelId(provider, model)
            if (modelError != null) {
                attempts += AttemptSummary(provider, model, modelError)
                continue
            }

            val keyResult = secretStore.read(provider.secretId)
            val apiKey = when (keyResult) {
                is SecretResult.Failure -> {
                    attempts += AttemptSummary(provider, model, "Keystore error: ${keyResult.message}")
                    continue
                }
                is SecretResult.Success -> {
                    val value = keyResult.value?.trim()
                    if (value.isNullOrEmpty()) {
                        continue
                    }
                    configuredCount++
                    value
                }
            }

            if (attachedImage != null && !provider.supportsVision) {
                attempts += AttemptSummary(
                    provider,
                    model,
                    "Skipped: image input cannot be sent to text-only fallback provider.",
                )
                continue
            }

            val rateKey = providerRateLimitKey(provider, model)
            if (rateLimitGovernor.isCoolingDown(rateKey)) {
                val remainingMs = rateLimitGovernor.remainingCooldownMs(rateKey)
                attempts += AttemptSummary(
                    provider,
                    model,
                    formatCooldownSkipReason(remainingMs),
                )
                continue
            }

            val hasNextProvider = nextProviderIndex(providerIndex, AiProvider.FALLBACK_ORDER.size) != null
            onTryingProvider(provider, providerAttemptIndex > 0)
            providerAttemptIndex++

            val outcome = callWithBoundedRetries(
                provider = provider,
                apiKey = apiKey,
                model = model,
                rateKey = rateKey,
                hasNextProvider = hasNextProvider,
                systemPrompt = systemPrompt,
                temperature = persona.temperature,
                history = trimmedHistory,
                userText = userText,
                attachedImage = attachedImage,
            )

            when (outcome) {
                is ProviderOutcome.Success -> {
                    rateLimitGovernor.recordSuccess(rateKey)
                    refreshRateLimitCooldowns()
                    return AiResult.Success(
                        text = outcome.text,
                        provider = provider,
                        model = model,
                        fallbackAttempts = attempts.toList(),
                    )
                }
                is ProviderOutcome.Failure -> {
                    attempts += AttemptSummary(provider, model, outcome.reason)
                    refreshRateLimitCooldowns()
                    if (outcome.stopChain) break
                }
            }
        }

        if (configuredCount == 0 && attempts.isEmpty()) {
            return AiResult.Failure(
                message = "No AI API keys are saved yet. Open the CONTROL tab to add a Gemini, Groq, or OpenRouter key.",
                attemptSummaries = emptyList(),
                missingAllKeys = true,
            )
        }

        val finalMessage = if (attachedImage != null) {
            "Image request could not be completed. Attach works with Gemini (gemini-2.5-flash); check your Gemini key and connection."
        } else {
            "All configured AI providers failed. Check your keys or network connection and try again."
        }
        return AiResult.Failure(
            message = finalMessage,
            attemptSummaries = attempts,
            missingAllKeys = false,
        )
    }

    /**
     * Transcribes foreground push-to-talk audio via Gemini 2.5 Flash (`inlineData`).
     * Never logs raw audio bytes, base64 payloads, or API keys.
     * Never fabricates a transcript on missing key, quota, network, or empty-response errors.
     */
    suspend fun transcribeAudio(
        audioBytes: ByteArray,
        mimeType: String,
        language: VoiceLanguage,
    ): AudioTranscriptionResult {
        if (audioBytes.isEmpty()) {
            return AudioTranscriptionResult.Failure("No audio data was captured. Please try again.")
        }
        val provider = AiProvider.GEMINI
        val model = provider.defaultModel
        val modelError = validateModelId(provider, model)
        if (modelError != null) {
            return AudioTranscriptionResult.Failure(modelError)
        }

        val apiKey = when (val keyResult = secretStore.read(provider.secretId)) {
            is SecretResult.Failure -> {
                return AudioTranscriptionResult.Failure("Keystore error: ${keyResult.message}")
            }
            is SecretResult.Success -> {
                val value = keyResult.value?.trim()
                if (value.isNullOrEmpty()) {
                    return AudioTranscriptionResult.MissingKey(
                        "Gemini API key is not set. Add it in CONTROL to use Gemini voice transcription.",
                    )
                }
                value
            }
        }

        val rateKey = providerRateLimitKey(provider, model)
        if (rateLimitGovernor.isCoolingDown(rateKey)) {
            val remainingMs = rateLimitGovernor.remainingCooldownMs(rateKey)
            return AudioTranscriptionResult.Failure(
                "Gemini rate-limit cooldown (${formatCooldownSeconds(remainingMs)}s remaining). Try again shortly.",
            )
        }

        val payload = buildGeminiAudioPayload(
            base64Audio = Base64.getEncoder().encodeToString(audioBytes),
            mimeType = mimeType,
            language = language,
        )

        var lastReason = "Unknown transcription error."
        var elapsedWaitMs = 0L
        for (attempt in 0..retryPolicy.maxRetries) {
            try {
                val response = httpClient.postJson(
                    url = "https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent",
                    headers = mapOf("x-goog-api-key" to apiKey),
                    jsonBody = payload,
                )

                if (response.statusCode in 200..299) {
                    rateLimitGovernor.recordSuccess(rateKey)
                    val parsed = parseGeminiReply(response.body)
                    val transcript = parsed?.text?.trim().orEmpty()
                    if (transcript.isEmpty()) {
                        return AudioTranscriptionResult.Failure("No intelligible speech was heard. Please try again.")
                    }
                    val cjkDetected = language == VoiceLanguage.BURMESE && containsCjkScript(transcript)
                    return AudioTranscriptionResult.Success(
                        transcript = transcript,
                        model = model,
                        cjkDetected = cjkDetected,
                    )
                }

                val detail = sanitizeErrorMessage(provider, response.statusCode, response.body, apiKey)
                val decision = evaluateHttpFailure(
                    rateKey = rateKey,
                    statusCode = response.statusCode,
                    retryAfterHeader = response.retryAfterHeader ?: response.retryAfterSeconds?.toString(),
                    detail = detail,
                    attempt = attempt,
                    hasNextProvider = false,
                    elapsedWaitMs = elapsedWaitMs,
                    governor = rateLimitGovernor,
                    retryPolicy = retryPolicy,
                )
                val reason = when (decision.error) {
                    ModelError.Auth -> "Gemini rejected the API key ($detail). Check your key in CONTROL."
                    ModelError.QuotaExceeded,
                    is ModelError.RateLimited -> "Gemini quota or rate limit reached ($detail). Try again shortly."
                    else -> "Gemini transcription failed ($detail)."
                }
                if (decision.action != FailoverAction.RETRY_SAME || decision.retryDelayMs == null) {
                    return AudioTranscriptionResult.Failure(reason)
                }
                lastReason = reason
                elapsedWaitMs += decision.retryDelayMs
                delay(decision.retryDelayMs)
            } catch (e: CancellationException) {
                throw e
            } catch (e: SocketTimeoutException) {
                lastReason = "Gemini transcription timed out. Check your connection."
                Log.w(TAG, "Gemini audio transcription timeout on attempt ${attempt + 1}")
                val delayMs = retryPolicy.delayFor(attempt, ModelError.Network(lastReason), elapsedWaitMs)
                    ?: return AudioTranscriptionResult.Failure(lastReason)
                elapsedWaitMs += delayMs
                delay(delayMs)
            } catch (e: IOException) {
                lastReason = "Network error during transcription (${e.javaClass.simpleName})."
                Log.w(TAG, "Gemini audio transcription IO error on attempt ${attempt + 1}")
                val delayMs = retryPolicy.delayFor(attempt, ModelError.Network(lastReason), elapsedWaitMs)
                    ?: return AudioTranscriptionResult.Failure(lastReason)
                elapsedWaitMs += delayMs
                delay(delayMs)
            } catch (e: Exception) {
                Log.e(TAG, "Gemini audio transcription unexpected error (${e.javaClass.simpleName})")
                return AudioTranscriptionResult.Failure("Unexpected transcription error (${e.javaClass.simpleName}).")
            }
        }
        return AudioTranscriptionResult.Failure(lastReason)
    }

    private suspend fun callWithBoundedRetries(
        provider: AiProvider,
        apiKey: String,
        model: String,
        rateKey: String,
        hasNextProvider: Boolean,
        systemPrompt: String,
        temperature: Float,
        history: List<ChatMessage>,
        userText: String,
        attachedImage: EncodedImage?,
    ): ProviderOutcome {
        var lastReason = "Unknown error"
        var elapsedWaitMs = 0L
        for (attempt in 0..retryPolicy.maxRetries) {
            try {
                val response = when (provider) {
                    AiProvider.GEMINI -> httpClient.postJson(
                        url = "https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent",
                        headers = mapOf("x-goog-api-key" to apiKey),
                        jsonBody = buildGeminiPayload(systemPrompt, temperature, history, userText, attachedImage),
                    )
                    AiProvider.GROQ -> httpClient.postJson(
                        url = "https://api.groq.com/openai/v1/chat/completions",
                        headers = mapOf("Authorization" to "Bearer $apiKey"),
                        jsonBody = buildOpenAiCompatiblePayload(model, systemPrompt, temperature, history, userText),
                    )
                    AiProvider.OPENROUTER -> httpClient.postJson(
                        url = "https://openrouter.ai/api/v1/chat/completions",
                        headers = mapOf(
                            "Authorization" to "Bearer $apiKey",
                            "X-Title" to "Project Waifu Android",
                        ),
                        jsonBody = buildOpenAiCompatiblePayload(model, systemPrompt, temperature, history, userText),
                    )
                }

                if (response.statusCode in 200..299) {
                    val parsed = when (provider) {
                        AiProvider.GEMINI -> parseGeminiReply(response.body)
                        AiProvider.GROQ, AiProvider.OPENROUTER -> parseOpenAiReply(response.body)
                    }
                    return parsed ?: ProviderOutcome.Failure(
                        reason = "Empty or unexpected response payload (HTTP ${response.statusCode}).",
                        stopChain = false,
                    )
                }

                val reason = sanitizeErrorMessage(provider, response.statusCode, response.body, apiKey)
                val decision = evaluateHttpFailure(
                    rateKey = rateKey,
                    statusCode = response.statusCode,
                    retryAfterHeader = response.retryAfterHeader ?: response.retryAfterSeconds?.toString(),
                    detail = reason,
                    attempt = attempt,
                    hasNextProvider = hasNextProvider,
                    elapsedWaitMs = elapsedWaitMs,
                    governor = rateLimitGovernor,
                    retryPolicy = retryPolicy,
                )
                lastReason = reason
                when (decision.action) {
                    FailoverAction.RETRY_SAME -> {
                        val delayMs = decision.retryDelayMs
                            ?: return ProviderOutcome.Failure(reason, stopChain = !hasNextProvider)
                        elapsedWaitMs += delayMs
                        delay(delayMs)
                    }
                    FailoverAction.FAILOVER_NEXT -> return ProviderOutcome.Failure(reason, stopChain = false)
                    FailoverAction.STOP -> return ProviderOutcome.Failure(reason, stopChain = true)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: SocketTimeoutException) {
                lastReason = "Request timed out."
                Log.w(TAG, "${provider.displayName} timeout on attempt ${attempt + 1}")
                val error = ModelError.Network(lastReason)
                val action = decideFailover(error, attempt, retryPolicy.maxRetries, hasNextProvider)
                if (action != FailoverAction.RETRY_SAME) {
                    return ProviderOutcome.Failure(lastReason, stopChain = action == FailoverAction.STOP)
                }
                val delayMs = retryPolicy.delayFor(attempt, error, elapsedWaitMs)
                    ?: return ProviderOutcome.Failure(lastReason, stopChain = !hasNextProvider)
                elapsedWaitMs += delayMs
                delay(delayMs)
            } catch (e: IOException) {
                lastReason = "Network error (${e.javaClass.simpleName})."
                Log.w(TAG, "${provider.displayName} IO error on attempt ${attempt + 1}")
                val error = ModelError.Network(lastReason)
                val action = decideFailover(error, attempt, retryPolicy.maxRetries, hasNextProvider)
                if (action != FailoverAction.RETRY_SAME) {
                    return ProviderOutcome.Failure(lastReason, stopChain = action == FailoverAction.STOP)
                }
                val delayMs = retryPolicy.delayFor(attempt, error, elapsedWaitMs)
                    ?: return ProviderOutcome.Failure(lastReason, stopChain = !hasNextProvider)
                elapsedWaitMs += delayMs
                delay(delayMs)
            } catch (e: Exception) {
                Log.e(TAG, "${provider.displayName} unexpected error (${e.javaClass.simpleName})")
                return ProviderOutcome.Failure(
                    reason = "Unexpected error (${e.javaClass.simpleName}).",
                    stopChain = false,
                )
            }
        }
        return ProviderOutcome.Failure(lastReason, stopChain = !hasNextProvider)
    }

    private fun resolveModel(provider: AiProvider, openRouterOverride: String?): String =
        if (provider == AiProvider.OPENROUTER && !openRouterOverride.isNullOrBlank()) {
            openRouterOverride.trim()
        } else {
            provider.defaultModel
        }

    private fun buildSystemPrompt(
        persona: WaifuPersona,
        settings: AppSettings,
        memoryContext: String,
        pendingTasksContext: String,
    ): String {
        val languageHint = when (settings.voiceLanguage) {
            VoiceLanguage.BURMESE ->
                "Reply language preference: my-MM. When writing Burmese, ALWAYS use standard Myanmar Unicode (never Zawgyi)."
            VoiceLanguage.ENGLISH ->
                "Reply language preference: en-US. If the user writes Burmese, answer using standard Myanmar Unicode (never Zawgyi)."
        }
        return buildString {
            append(persona.systemPrompt)
            append("\n\n")
            append(languageHint)
            append("\nTime zone: ${settings.timezone}.")
            append("\nFormat replies cleanly using lightweight Markdown when helpful.")
            if (memoryContext.isNotBlank()) {
                append("\n\n<local_memory_context>\n")
                append(memoryContext.trim())
                append("\n</local_memory_context>")
            }
            if (pendingTasksContext.isNotBlank()) {
                append("\n\n<local_pending_tasks>\n")
                append(pendingTasksContext.trim())
                append("\n</local_pending_tasks>")
            }
        }
    }

    private fun trimContext(history: List<ChatMessage>, maxMessages: Int): List<ChatMessage> =
        history
            .filter { it.role == MessageRole.USER || it.role == MessageRole.ASSISTANT }
            .takeLast(maxMessages)

    private fun buildGeminiPayload(
        systemPrompt: String,
        temperature: Float,
        history: List<ChatMessage>,
        userText: String,
        attachedImage: EncodedImage?,
    ): String {
        val contents = JSONArray()
        for (msg in history) {
            val role = if (msg.role == MessageRole.ASSISTANT) "model" else "user"
            contents.put(
                JSONObject()
                    .put("role", role)
                    .put("parts", JSONArray().put(JSONObject().put("text", msg.text))),
            )
        }
        val currentParts = JSONArray()
        if (userText.isNotBlank()) {
            currentParts.put(JSONObject().put("text", userText))
        }
        if (attachedImage != null) {
            currentParts.put(
                JSONObject().put(
                    "inlineData",
                    JSONObject()
                        .put("mimeType", attachedImage.mimeType)
                        .put("data", attachedImage.base64),
                ),
            )
        }
        contents.put(JSONObject().put("role", "user").put("parts", currentParts))

        return JSONObject()
            .put("system_instruction", JSONObject().put("parts", JSONArray().put(JSONObject().put("text", systemPrompt))))
            .put("contents", contents)
            .put("generationConfig", JSONObject().put("temperature", temperature.toDouble()))
            .toString()
    }

    private fun buildGeminiAudioPayload(
        base64Audio: String,
        mimeType: String,
        language: VoiceLanguage,
    ): String {
        val instruction = when (language) {
            VoiceLanguage.BURMESE ->
                "Transcribe the spoken audio verbatim using standard Myanmar Unicode (never Zawgyi, never Chinese characters). " +
                    "If the speaker mixes in English words, keep those words in English. " +
                    "Return ONLY the transcript text with no quotes, notes, or timestamps. " +
                    "If there is no intelligible speech, return an empty string."
            VoiceLanguage.ENGLISH ->
                "Transcribe the spoken audio verbatim in English (en-US). " +
                    "Return ONLY the transcript text with no quotes, notes, or timestamps. " +
                    "If there is no intelligible speech, return an empty string."
        }
        val parts = JSONArray()
            .put(JSONObject().put("text", instruction))
            .put(
                JSONObject().put(
                    "inlineData",
                    JSONObject()
                        .put("mimeType", mimeType)
                        .put("data", base64Audio),
                ),
            )
        val contents = JSONArray().put(
            JSONObject()
                .put("role", "user")
                .put("parts", parts),
        )
        return JSONObject()
            .put("contents", contents)
            .put("generationConfig", JSONObject().put("temperature", 0.0))
            .toString()
    }

    private fun buildOpenAiCompatiblePayload(
        model: String,
        systemPrompt: String,
        temperature: Float,
        history: List<ChatMessage>,
        userText: String,
    ): String {
        val messages = JSONArray()
        messages.put(JSONObject().put("role", "system").put("content", systemPrompt))
        for (msg in history) {
            val role = if (msg.role == MessageRole.ASSISTANT) "assistant" else "user"
            messages.put(JSONObject().put("role", role).put("content", msg.text))
        }
        messages.put(JSONObject().put("role", "user").put("content", userText))

        return JSONObject()
            .put("model", model)
            .put("messages", messages)
            .put("temperature", temperature.toDouble())
            .toString()
    }

    private fun parseGeminiReply(body: String): ProviderOutcome.Success? {
        return try {
            val root = JSONObject(body)
            val candidates = root.optJSONArray("candidates") ?: return null
            if (candidates.length() == 0) return null
            val parts = candidates.getJSONObject(0).optJSONObject("content")?.optJSONArray("parts") ?: return null
            val text = buildString {
                for (i in 0 until parts.length()) {
                    val part = parts.optJSONObject(i) ?: continue
                    val chunk = part.optString("text", "")
                    if (chunk.isNotEmpty()) append(chunk)
                }
            }.trim()
            if (text.isEmpty()) null else ProviderOutcome.Success(text)
        } catch (e: Exception) {
            Log.w(TAG, "Failed to parse Gemini JSON (${e.javaClass.simpleName})")
            null
        }
    }

    private fun parseOpenAiReply(body: String): ProviderOutcome.Success? {
        return try {
            val root = JSONObject(body)
            val choices = root.optJSONArray("choices") ?: return null
            if (choices.length() == 0) return null
            val content = choices.getJSONObject(0).optJSONObject("message")?.optString("content", "").orEmpty().trim()
            if (content.isEmpty()) null else ProviderOutcome.Success(content)
        } catch (e: Exception) {
            Log.w(TAG, "Failed to parse OpenAI-compatible JSON (${e.javaClass.simpleName})")
            null
        }
    }

    private fun sanitizeErrorMessage(
        provider: AiProvider,
        statusCode: Int,
        body: String,
        apiKey: String,
    ): String {
        val apiMsg = try {
            val root = JSONObject(body)
            val errObj = root.optJSONObject("error")
            errObj?.optString("message", "").orEmpty()
                .ifBlank { root.optString("message", "") }
        } catch (e: Exception) {
            Log.d(TAG, "${provider.displayName} non-JSON error body (${e.javaClass.simpleName})")
            ""
        }
        val clean = redactApiKeyAndSecrets(apiMsg, apiKey)
            .replace(Regex("\\s+"), " ")
            .trim()
            .take(140)
        return if (clean.isNotEmpty()) "HTTP $statusCode: $clean" else "HTTP $statusCode"
    }

    private sealed interface ProviderOutcome {
        data class Success(val text: String) : ProviderOutcome
        data class Failure(val reason: String, val stopChain: Boolean) : ProviderOutcome
    }

    private companion object {
        const val TAG = "AiRouter"
        const val MAX_RETRIES = 2
        const val MAX_HISTORY_MESSAGES = 10
    }
}

internal data class HttpFailureDecision(
    val error: ModelError,
    val action: FailoverAction,
    val retryDelayMs: Long? = null,
    val appliedCooldownMs: Long? = null,
)

internal fun providerRateLimitKey(provider: AiProvider, model: String): String =
    "${provider.name}:$model"

internal fun formatCooldownSeconds(remainingCooldownMs: Long): Long =
    (remainingCooldownMs.coerceAtLeast(0L) + 999L) / 1000L

internal fun formatCooldownSkipReason(remainingCooldownMs: Long): String =
    "Skipped: rate-limit cooldown (${formatCooldownSeconds(remainingCooldownMs)}s remaining)."

internal fun evaluateHttpFailure(
    rateKey: String,
    statusCode: Int,
    retryAfterHeader: String?,
    detail: String,
    attempt: Int,
    hasNextProvider: Boolean,
    elapsedWaitMs: Long,
    governor: RateLimitGovernor,
    retryPolicy: RetryPolicy,
): HttpFailureDecision {
    val classified = classifyHttpError(
        statusCode = statusCode,
        retryAfterHeader = retryAfterHeader,
        detail = detail,
    )
    val appliedCooldownMs = if (statusCode == 429 || classified is ModelError.RateLimited) {
        val retryAfterMs = (classified as? ModelError.RateLimited)?.retryAfterMs
        governor.record429(rateKey, retryAfterMs)
    } else {
        null
    }

    val decided = decideFailover(
        error = classified,
        attempt = attempt,
        maxRetries = retryPolicy.maxRetries,
        hasNextProvider = hasNextProvider,
    )
    if (decided != FailoverAction.RETRY_SAME) {
        return HttpFailureDecision(
            error = classified,
            action = decided,
            retryDelayMs = null,
            appliedCooldownMs = appliedCooldownMs,
        )
    }

    val retryDelayMs = retryPolicy.delayFor(attempt, classified, elapsedWaitMs)
    return if (retryDelayMs != null) {
        HttpFailureDecision(
            error = classified,
            action = FailoverAction.RETRY_SAME,
            retryDelayMs = retryDelayMs,
            appliedCooldownMs = appliedCooldownMs,
        )
    } else {
        HttpFailureDecision(
            error = classified,
            action = if (hasNextProvider) FailoverAction.FAILOVER_NEXT else FailoverAction.STOP,
            retryDelayMs = null,
            appliedCooldownMs = appliedCooldownMs,
        )
    }
}

private val SecretTokenPattern = Regex(
    """(AIza[0-9A-Za-z_\-]{10,}|gsk_[0-9A-Za-z_\-]{8,}|sk-or-v1-[0-9A-Za-z_\-]{8,}|Bearer\s+\S+|[?&]key=[^&\s]+)""",
    RegexOption.IGNORE_CASE,
)

internal fun redactApiKeyAndSecrets(raw: String, apiKey: String = ""): String {
    var result = raw
    val trimmedKey = apiKey.trim()
    if (trimmedKey.isNotEmpty()) {
        result = result.replace(trimmedKey, "[redacted]")
    }
    return result.replace(SecretTokenPattern, "[redacted]")
}

sealed interface AudioTranscriptionResult {
    data class Success(
        val transcript: String,
        val model: String,
        val cjkDetected: Boolean,
    ) : AudioTranscriptionResult

    data class MissingKey(val message: String) : AudioTranscriptionResult
    data class Failure(val message: String) : AudioTranscriptionResult
}
