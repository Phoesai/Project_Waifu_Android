package com.phoesai.waifuagent.ui.screens

import android.content.Context
import android.net.Uri
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.phoesai.waifuagent.data.ai.AiResult
import com.phoesai.waifuagent.data.ai.AiRouter
import com.phoesai.waifuagent.data.ai.ChatMessage
import com.phoesai.waifuagent.data.ai.ImageEncodeResult
import com.phoesai.waifuagent.data.ai.ImageEncoder
import com.phoesai.waifuagent.data.ai.MessageRole
import com.phoesai.waifuagent.data.db.MemoryRecordEntity
import com.phoesai.waifuagent.data.memory.DbResult
import com.phoesai.waifuagent.data.memory.MemoryExtractor
import com.phoesai.waifuagent.data.memory.WaifuRepository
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
 * Conversation state holder wired to local Room SQLite via [WaifuRepository].
 */
@Stable
class ChatController(
    private val appContext: Context,
    secretStore: SecretStore,
    private val repository: WaifuRepository,
    private val scope: CoroutineScope,
    initialSettings: AppSettings,
) {
    private val router = AiRouter(secretStore)
    private var activeJob: Job? = null
    private var statusResetJob: Job? = null
    private var conversationId: String = WaifuRepository.DEFAULT_CONVERSATION_ID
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
    var injectedMemoryCount by mutableIntStateOf(0)
        private set
    var lastAutoSavedMemory by mutableStateOf<MemoryRecordEntity?>(null)
        private set
    var dbErrorBanner by mutableStateOf<String?>(null)
        private set

    init {
        scope.launch {
            when (val seed = repository.ensureSeeded(initialSettings)) {
                is DbResult.Failure -> dbErrorBanner = seed.message
                is DbResult.Success -> Unit
            }
            when (val conv = repository.getOrCreateDefaultConversation()) {
                is DbResult.Failure -> dbErrorBanner = conv.message
                is DbResult.Success -> {
                    conversationId = conv.value.id
                    when (val loaded = repository.loadMessages(conversationId)) {
                        is DbResult.Failure -> dbErrorBanner = loaded.message
                        is DbResult.Success -> {
                            if (messages.isEmpty()) {
                                messages.addAll(loaded.value)
                            }
                        }
                    }
                }
            }
            val slice = repository.buildContextSlice(1_800)
            injectedMemoryCount = slice.injectedCount
        }
    }

    fun dismissDbError() {
        dbErrorBanner = null
    }

    fun dismissAutoSavedBanner() {
        lastAutoSavedMemory = null
    }

    fun undoAutoSavedMemory() {
        val item = lastAutoSavedMemory ?: return
        lastAutoSavedMemory = null
        scope.launch {
            when (val res = repository.softDeleteMemory(item.id)) {
                is DbResult.Failure -> dbErrorBanner = res.message
                is DbResult.Success -> Unit
            }
        }
    }

    fun saveMessageToMemory(
        level: Int,
        title: String,
        content: String,
        personaId: String,
        onDone: (String) -> Unit,
    ) {
        scope.launch {
            when (
                val res = repository.saveMemory(
                    level = level,
                    title = title,
                    content = content,
                    tags = listOf("chat"),
                    importance = 6,
                    sourcePersona = personaId,
                )
            ) {
                is DbResult.Failure -> {
                    dbErrorBanner = res.message
                    onDone(res.message)
                }
                is DbResult.Success -> onDone("Saved to L$level")
            }
        }
    }

    fun setPreviewHudState(state: AICoreState) {
        if (!isSending && pendingDelegation == null) {
            statusResetJob?.cancel()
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
        val text = (overrideText ?: inputText).trim()
        val imageUri = if (overrideText == null) attachedImageUri else null
        if (text.isEmpty() && imageUri == null) return

        lockedNote = null
        if (!bypassDelegation) {
            val suggestion = PersonaDelegation.suggest(text, hasImage = imageUri != null, activePersona = persona)
            if (suggestion != null) {
                if (settings.personaLocked) {
                    lockedNote = "Persona Lock on · staying with ${persona.displayName} (suggested ${suggestion.target.displayName})."
                } else {
                    pendingDelegation = PendingDelegation(text, imageUri, suggestion)
                    hudState = AICoreState.WAITING_APPROVAL
                    return
                }
            }
        }

        if (overrideText == null) {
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
        val pending = pendingDelegation ?: return
        pendingDelegation = null
        inputText = ""
        attachedImageUri = null
        onPersonaSelected(pending.suggestion.target)
        executeSend(pending.suggestion.target, settings, pending.prompt, pending.imageUri)
    }

    fun keepCurrentAndSend(persona: WaifuPersona, settings: AppSettings) {
        val pending = pendingDelegation ?: return
        pendingDelegation = null
        inputText = ""
        attachedImageUri = null
        executeSend(persona, settings, pending.prompt, pending.imageUri)
    }

    fun cancelDelegation() {
        pendingDelegation = null
        if (!isSending) hudState = AICoreState.IDLE
    }

    fun stopActiveRequest() {
        activeRequestId++
        activeJob?.cancel()
        activeJob = null
        statusResetJob?.cancel()
        isSending = false
        hudState = AICoreState.IDLE
    }

    fun clearChat() {
        stopActiveRequest()
        pendingDelegation = null
        lockedNote = null
        lastErrorMissingKeys = false
        lastAutoSavedMemory = null
        messages.clear()
        scope.launch {
            when (val res = repository.softDeleteConversationMessages(conversationId)) {
                is DbResult.Failure -> dbErrorBanner = res.message
                is DbResult.Success -> Unit
            }
        }
    }

    private fun executeSend(
        persona: WaifuPersona,
        settings: AppSettings,
        text: String,
        imageUri: Uri?,
    ) {
        statusResetJob?.cancel()
        lastErrorMissingKeys = false
        val requestId = ++activeRequestId
        val historySnapshot = messages.toList()
        val displayPrompt = text.ifEmpty { "Please inspect this attached image." }

        isSending = true
        hudState = AICoreState.THINKING

        activeJob = scope.launch {
            try {
                // Persist downsampled attachment locally if present
                val localImagePath: String? = if (imageUri != null) {
                    val saved = repository.imageStore.persistFromUri(appContext.contentResolver, imageUri)
                    saved.getOrElse { err ->
                        dbErrorBanner = "Attachment copy failed: ${err.message}"
                        null
                    }
                } else {
                    null
                }

                val userMessage = ChatMessage(
                    role = MessageRole.USER,
                    personaId = persona.id,
                    text = displayPrompt,
                    imageUri = localImagePath ?: imageUri?.toString(),
                    imageMime = if (imageUri != null) "image/jpeg" else null,
                )
                messages += userMessage
                when (val saveRes = repository.saveMessage(conversationId, userMessage, localImagePath)) {
                    is DbResult.Failure -> dbErrorBanner = saveRes.message
                    is DbResult.Success -> Unit
                }

                // Zero-API-call local memory cue extraction
                val extracted = MemoryExtractor.extract(displayPrompt)
                if (extracted != null) {
                    when (val exRes = repository.saveAutoExtractedMemory(extracted, persona.id)) {
                        is DbResult.Failure -> dbErrorBanner = exRes.message
                        is DbResult.Success -> if (exRes.value != null) {
                            lastAutoSavedMemory = exRes.value
                        }
                    }
                }

                val encodedImage = if (imageUri != null) {
                    when (val encoded = ImageEncoder.encodeForGemini(appContext.contentResolver, imageUri)) {
                        is ImageEncodeResult.Success -> encoded.image
                        is ImageEncodeResult.Failure -> {
                            val errMsg = ChatMessage(
                                role = MessageRole.SYSTEM,
                                personaId = persona.id,
                                text = "Image error: ${encoded.message}",
                            )
                            messages += errMsg
                            repository.saveMessage(conversationId, errMsg)
                            hudState = AICoreState.ERROR
                            return@launch
                        }
                    }
                } else {
                    null
                }

                val memSlice = repository.buildContextSlice(1_800)
                injectedMemoryCount = memSlice.injectedCount
                val tasksSlice = repository.buildPendingTasksContext(5)

                val result = router.send(
                    persona = persona,
                    settings = settings,
                    history = historySnapshot,
                    userText = displayPrompt,
                    attachedImage = encodedImage,
                    memoryContext = memSlice.text,
                    pendingTasksContext = tasksSlice,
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
                        val assistantMsg = ChatMessage(
                            role = MessageRole.ASSISTANT,
                            personaId = persona.id,
                            text = result.text,
                            providerUsed = result.provider,
                            modelUsed = result.model,
                            fallbackNotes = notes,
                        )
                        messages += assistantMsg
                        when (val saveRes = repository.saveMessage(conversationId, assistantMsg)) {
                            is DbResult.Failure -> dbErrorBanner = saveRes.message
                            is DbResult.Success -> Unit
                        }
                        hudState = AICoreState.SUCCESS
                        scheduleIdleReset()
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
                        val errMsg = ChatMessage(
                            role = MessageRole.SYSTEM,
                            personaId = persona.id,
                            text = fullText,
                        )
                        messages += errMsg
                        repository.saveMessage(conversationId, errMsg)
                        hudState = AICoreState.ERROR
                    }
                }
            } catch (e: CancellationException) {
                hudState = AICoreState.IDLE
                throw e
            } finally {
                if (activeRequestId == requestId) {
                    isSending = false
                    activeJob = null
                }
            }
        }
    }

    private fun scheduleIdleReset() {
        statusResetJob?.cancel()
        statusResetJob = scope.launch {
            delay(1_800L)
            if (!isSending && pendingDelegation == null && hudState == AICoreState.SUCCESS) {
                hudState = AICoreState.IDLE
            }
        }
    }
}
