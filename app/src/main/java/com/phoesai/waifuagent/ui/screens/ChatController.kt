package com.phoesai.waifuagent.ui.screens

import android.content.Context
import android.net.Uri
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.phoesai.waifuagent.data.ai.AiResult
import com.phoesai.waifuagent.data.ai.AiRouter
import com.phoesai.waifuagent.data.ai.ChatMessage
import com.phoesai.waifuagent.data.ai.ImageEncodeResult
import com.phoesai.waifuagent.data.ai.ImageEncoder
import com.phoesai.waifuagent.data.ai.MessageRole
import com.phoesai.waifuagent.data.security.SecretStore
import com.phoesai.waifuagent.data.settings.AppSettings
import com.phoesai.waifuagent.domain.DelegationSuggestion
import com.phoesai.waifuagent.domain.PersonaDelegation
import com.phoesai.waifuagent.ui.components.AICoreState
import com.phoesai.waifuagent.ui.theme.WaifuPersona
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

data class PendingDelegation(
    val prompt: String,
    val imageUri: Uri?,
    val suggestion: DelegationSuggestion,
    val clearDraftOnSend: Boolean,
)

enum class QuickAction(val label: String, val prompt: String) {
    TRIAD(
        label = "Triad Cross-Synthesis",
        prompt = "Give a single concise Triad Cross-Synthesis answer with three clearly labeled sections: " +
            "**Alice (Daily/Care)**, **Zero Two (Technical/Code)**, and **Mikasa (Strategy/Plan)**, " +
            "summarizing what I should prioritize today.",
    ),
    DECISION_TRACE(
        label = "Decision Trace",
        prompt = "Help me write a concise Decision Trace: Goal, Options Considered, Recommendation, " +
            "Key Trade-offs, and Next Step. Ask me what decision we are tracing.",
    ),
    CODE_REVIEW(
        label = "Zero Two Code Review",
        prompt = "Perform a sharp code review checklist (correctness, security, performance, Kotlin/Compose hygiene). " +
            "Tell me to paste the code or error trace I want reviewed.",
    ),
    DAILY_BRIEF(
        label = "Mikasa Daily Brief",
        prompt = "Provide a calm, structured Daily Brief template (Top 3 Priorities, Blockers, Time-blocked Next Steps) " +
            "and ask for today's focus items.",
    ),
}

/**
 * In-memory conversation state holder for P1-3 (kept above tab composition inside [WaifuApp]
 * so switching tabs preserves messages; Room persistence arrives in P1-4a).
 */
@Stable
class ChatController(
    private val appContext: Context,
    secretStore: SecretStore,
    private val scope: CoroutineScope,
) {
    private val router = AiRouter(secretStore)
    private var activeJob: Job? = null
    private var statusResetJob: Job? = null
    private var activeRequestId: Long = 0L

    val messages = mutableStateListOf<ChatMessage>()
    var inputText by mutableStateOf("")
    var attachedImageUri by mutableStateOf<Uri?>(null)
    var hudState by mutableStateOf(AICoreState.IDLE)
        private set
    var isSending by mutableStateOf(false)
        private set
    var pendingDelegation by mutableStateOf<PendingDelegation?>(null)
        private set
    var lockedNote by mutableStateOf<String?>(null)
        private set
    var lastErrorMissingKeys by mutableStateOf(false)
        private set

    fun setPreviewHudState(state: AICoreState) {
        if (!isSending && pendingDelegation == null) {
            statusResetJob?.cancel()
            statusResetJob = null
            hudState = state
        }
    }

    fun attachImage(uri: Uri?) {
        attachedImageUri = uri
    }

    fun submit(
        persona: WaifuPersona,
        settings: AppSettings,
        overrideText: String? = null,
        bypassDelegation: Boolean = false,
    ) {
        if (isSending) return
        val isFromDraft = overrideText == null
        val text = (overrideText ?: inputText).trim()
        val imageUri = if (isFromDraft) attachedImageUri else null
        if (text.isEmpty() && imageUri == null) return

        lockedNote = null
        if (!bypassDelegation) {
            val suggestion = PersonaDelegation.suggest(text, hasImage = imageUri != null, activePersona = persona)
            if (suggestion != null) {
                if (settings.personaLocked) {
                    lockedNote = "Persona Lock on · staying with ${persona.displayName} (suggested ${suggestion.target.displayName})."
                } else {
                    pendingDelegation = PendingDelegation(
                        prompt = text,
                        imageUri = imageUri,
                        suggestion = suggestion,
                        clearDraftOnSend = isFromDraft,
                    )
                    hudState = AICoreState.WAITING_APPROVAL
                    return
                }
            }
        }

        if (isFromDraft) {
            inputText = ""
            attachedImageUri = null
        }
        pendingDelegation = null
        executeSend(persona, settings, text, imageUri)
    }

    fun acceptDelegation(
        settings: AppSettings,
        onPersonaSelected: (WaifuPersona) -> Unit,
    ) {
        if (isSending) return
        val pending = pendingDelegation ?: return
        pendingDelegation = null
        clearDraftIfMatches(pending)
        onPersonaSelected(pending.suggestion.target)
        executeSend(pending.suggestion.target, settings, pending.prompt, pending.imageUri)
    }

    fun keepCurrentAndSend(persona: WaifuPersona, settings: AppSettings) {
        if (isSending) return
        val pending = pendingDelegation ?: return
        pendingDelegation = null
        clearDraftIfMatches(pending)
        executeSend(persona, settings, pending.prompt, pending.imageUri)
    }

    fun cancelDelegation() {
        pendingDelegation = null
        if (!isSending) hudState = AICoreState.IDLE
    }

    fun stopActiveRequest() {
        // Advance requestId before cancelling so a slow-to-unwind coroutine cannot overwrite
        // state belonging to a subsequent request.
        activeRequestId++
        val jobToCancel = activeJob
        activeJob = null
        statusResetJob?.cancel()
        statusResetJob = null
        isSending = false
        hudState = AICoreState.IDLE
        jobToCancel?.cancel()
    }

    fun clearChat() {
        stopActiveRequest()
        pendingDelegation = null
        lockedNote = null
        lastErrorMissingKeys = false
        messages.clear()
    }

    private fun clearDraftIfMatches(pending: PendingDelegation) {
        if (!pending.clearDraftOnSend) return
        if (inputText.trim() == pending.prompt) inputText = ""
        if (attachedImageUri == pending.imageUri) attachedImageUri = null
    }

    private fun executeSend(
        persona: WaifuPersona,
        settings: AppSettings,
        text: String,
        imageUri: Uri?,
    ) {
        val requestId = ++activeRequestId
        statusResetJob?.cancel()
        statusResetJob = null
        lastErrorMissingKeys = false
        val historySnapshot = messages.toList()
        val displayPrompt = text.ifEmpty { "Please inspect this attached image." }
        messages += ChatMessage(
            role = MessageRole.USER,
            personaId = persona.id,
            text = displayPrompt,
            imageUri = imageUri?.toString(),
            imageMime = if (imageUri != null) "image/jpeg" else null,
        )

        isSending = true
        hudState = AICoreState.THINKING

        activeJob = scope.launch {
            try {
                val encodedImage = if (imageUri != null) {
                    when (val encoded = ImageEncoder.encodeForGemini(appContext.contentResolver, imageUri)) {
                        is ImageEncodeResult.Success -> encoded.image
                        is ImageEncodeResult.Failure -> {
                            if (activeRequestId == requestId) {
                                messages += ChatMessage(
                                    role = MessageRole.SYSTEM,
                                    personaId = persona.id,
                                    text = "Image error: ${encoded.message}",
                                )
                                hudState = AICoreState.ERROR
                            }
                            return@launch
                        }
                    }
                } else {
                    null
                }

                if (activeRequestId != requestId) return@launch

                val result = router.send(
                    persona = persona,
                    settings = settings,
                    history = historySnapshot,
                    userText = displayPrompt,
                    attachedImage = encodedImage,
                    onTryingProvider = { _, isFallback ->
                        if (activeRequestId == requestId) {
                            hudState = if (isFallback) AICoreState.EXECUTING else AICoreState.THINKING
                        }
                    },
                )

                if (activeRequestId != requestId) return@launch

                when (result) {
                    is AiResult.Success -> {
                        val notes = result.fallbackAttempts.map { "${it.provider.displayName}: ${it.detail}" }
                        messages += ChatMessage(
                            role = MessageRole.ASSISTANT,
                            personaId = persona.id,
                            text = result.text,
                            providerUsed = result.provider,
                            modelUsed = result.model,
                            fallbackNotes = notes,
                        )
                        hudState = AICoreState.SUCCESS
                        scheduleIdleReset(requestId)
                    }
                    is AiResult.Failure -> {
                        lastErrorMissingKeys = result.missingAllKeys
                        val details = result.attemptSummaries.joinToString("\n") {
                            "- **${it.provider.displayName}** (`${it.model}`): ${it.detail}"
                        }
                        val fullText = buildString {
                            append(result.message)
                            if (details.isNotEmpty()) {
                                append("\n\n")
                                append(details)
                            }
                        }
                        messages += ChatMessage(
                            role = MessageRole.SYSTEM,
                            personaId = persona.id,
                            text = fullText,
                        )
                        hudState = AICoreState.ERROR
                    }
                }
            } catch (e: CancellationException) {
                if (activeRequestId == requestId) {
                    hudState = AICoreState.IDLE
                }
                throw e
            } finally {
                if (activeRequestId == requestId) {
                    isSending = false
                    activeJob = null
                }
            }
        }
    }

    private fun scheduleIdleReset(requestId: Long) {
        statusResetJob?.cancel()
        statusResetJob = scope.launch {
            delay(1_800L)
            if (activeRequestId == requestId && !isSending && pendingDelegation == null && hudState == AICoreState.SUCCESS) {
                hudState = AICoreState.IDLE
            }
        }
    }
}
