package com.phoesai.waifuagent.data.ai

import android.util.Log
import com.phoesai.waifuagent.data.security.SecretResult
import com.phoesai.waifuagent.data.security.SecretStore
import com.phoesai.waifuagent.data.settings.AppSettings
import com.phoesai.waifuagent.data.settings.VoiceLanguage
import com.phoesai.waifuagent.data.voice.containsCjkScript
import com.phoesai.waifuagent.ui.theme.WaifuPersona
import java.io.IOException
import java.net.SocketTimeoutException
import java.util.Base64
import kotlin.random.Random
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import org.json.JSONArray
import org.json.JSONObject

/**
 * Multi-provider free-tier BYOK router:
 * Gemini (gemini-2.5-flash) -> Groq (llama-3.3-70b-versatile) -> OpenRouter (:free).
 *
 * Security & honesty invariants:
 * - API keys are sent via HTTP headers only (`x-goog-api-key` for Gemini, `Authorization: Bearer`
 *   for Groq/OpenRouter). Never in URL query strings, never logged.
 * - No fake or simulated replies. Real errors (Keystore, HTTP, timeout, missing keys) bubble up.
 * - When an image is attached, text-only fallback providers are never silently fed a stripped prompt.
 */
class AiRouter(
    private val secretStore: SecretStore,
    private val httpClient: AiHttpClient = AiHttpClient(),
) {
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

        val systemPrompt = buildSystemPrompt(persona, settings, memoryContext, pendingTasksContext)
        val trimmedHistory = trimContext(history, MAX_HISTORY_MESSAGES)

        for (provider in AiProvider.FALLBACK_ORDER) {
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

            onTryingProvider(provider, providerAttemptIndex > 0)
            providerAttemptIndex++

            val outcome = callWithBoundedRetries(
                provider = provider,
                apiKey = apiKey,
                model = model,
                systemPrompt = systemPrompt,
                temperature = persona.temperature,
                history = trimmedHistory,
                userText = userText,
                attachedImage = attachedImage,
            )

            when (outcome) {
                is ProviderOutcome.Success -> {
                    return AiResult.Success(
                        text = outcome.text,
                        provider = provider,
                        model = model,
                        fallbackAttempts = attempts.toList(),
                    )
                }
                is ProviderOutcome.Failure -> {
                    attempts += AttemptSummary(provider, model, outcome.reason)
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

        val payload = buildGeminiAudioPayload(
            base64Audio = Base64.getEncoder().encodeToString(audioBytes),
            mimeType = mimeType,
            language = language,
        )

        var lastReason = "Unknown transcription error."
        for (attempt in 0..MAX_RETRIES) {
            try {
                val response = httpClient.postJson(
                    url = "https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent",
                    headers = mapOf("x-goog-api-key" to apiKey),
                    jsonBody = payload,
                )

                if (response.statusCode in 200..299) {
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

                val detail = sanitizeErrorMessage(provider, response.statusCode, response.body)
                val reason = when (response.statusCode) {
                    401, 403 -> "Gemini rejected the API key ($detail). Check your key in CONTROL."
                    429 -> "Gemini quota or rate limit reached ($detail). Try again shortly."
                    else -> "Gemini transcription failed ($detail)."
                }
                val shouldRetry = response.statusCode == 429 || response.statusCode in 500..599
                if (!shouldRetry || attempt == MAX_RETRIES) {
                    return AudioTranscriptionResult.Failure(reason)
                }
                lastReason = reason
                val backoffMs = response.retryAfterSeconds?.times(1000L) ?: computeBackoffMs(attempt)
                delay(backoffMs)
            } catch (e: CancellationException) {
                throw e
            } catch (e: SocketTimeoutException) {
                lastReason = "Gemini transcription timed out. Check your connection."
                Log.w(TAG, "Gemini audio transcription timeout on attempt ${attempt + 1}")
                if (attempt == MAX_RETRIES) return AudioTranscriptionResult.Failure(lastReason)
                delay(computeBackoffMs(attempt))
            } catch (e: IOException) {
                lastReason = "Network error during transcription (${e.javaClass.simpleName})."
                Log.w(TAG, "Gemini audio transcription IO error on attempt ${attempt + 1}")
                if (attempt == MAX_RETRIES) return AudioTranscriptionResult.Failure(lastReason)
                delay(computeBackoffMs(attempt))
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
        systemPrompt: String,
        temperature: Float,
        history: List<ChatMessage>,
        userText: String,
        attachedImage: EncodedImage?,
    ): ProviderOutcome {
        var lastReason = "Unknown error"
        for (attempt in 0..MAX_RETRIES) {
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
                    return parsed ?: ProviderOutcome.Failure("Empty or unexpected response payload (HTTP ${response.statusCode}).")
                }

                val reason = sanitizeErrorMessage(provider, response.statusCode, response.body)
                val shouldRetry = response.statusCode == 429 || response.statusCode in 500..599
                if (!shouldRetry || attempt == MAX_RETRIES) {
                    return ProviderOutcome.Failure(reason)
                }
                lastReason = reason
                val backoffMs = response.retryAfterSeconds?.times(1000L) ?: computeBackoffMs(attempt)
                delay(backoffMs)
            } catch (e: CancellationException) {
                throw e
            } catch (e: SocketTimeoutException) {
                lastReason = "Request timed out."
                Log.w(TAG, "${provider.displayName} timeout on attempt ${attempt + 1}")
                if (attempt == MAX_RETRIES) return ProviderOutcome.Failure(lastReason)
                delay(computeBackoffMs(attempt))
            } catch (e: IOException) {
                lastReason = "Network error (${e.javaClass.simpleName})."
                Log.w(TAG, "${provider.displayName} IO error on attempt ${attempt + 1}")
                if (attempt == MAX_RETRIES) return ProviderOutcome.Failure(lastReason)
                delay(computeBackoffMs(attempt))
            } catch (e: Exception) {
                Log.e(TAG, "${provider.displayName} unexpected error (${e.javaClass.simpleName})")
                return ProviderOutcome.Failure("Unexpected error (${e.javaClass.simpleName}).")
            }
        }
        return ProviderOutcome.Failure(lastReason)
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

    private fun sanitizeErrorMessage(provider: AiProvider, statusCode: Int, body: String): String {
        val apiMsg = try {
            val root = JSONObject(body)
            val errObj = root.optJSONObject("error")
            errObj?.optString("message", "").orEmpty()
                .ifBlank { root.optString("message", "") }
        } catch (e: Exception) {
            Log.d(TAG, "${provider.displayName} non-JSON error body (${e.javaClass.simpleName})")
            ""
        }
        val clean = apiMsg
            .replace(Regex("\\s+"), " ")
            .trim()
            .take(140)
        return if (clean.isNotEmpty()) "HTTP $statusCode: $clean" else "HTTP $statusCode"
    }

    private fun computeBackoffMs(attempt: Int): Long {
        val base = 600L * (1L shl attempt)
        val jitter = Random.nextLong(100L, 350L)
        return (base + jitter).coerceAtMost(5_000L)
    }

    private sealed interface ProviderOutcome {
        data class Success(val text: String) : ProviderOutcome
        data class Failure(val reason: String) : ProviderOutcome
    }

    private companion object {
        const val TAG = "AiRouter"
        const val MAX_RETRIES = 2
        const val MAX_HISTORY_MESSAGES = 10
    }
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
