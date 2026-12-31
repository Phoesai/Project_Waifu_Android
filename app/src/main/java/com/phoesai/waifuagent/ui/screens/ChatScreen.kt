package com.phoesai.waifuagent.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.FactCheck
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.Send
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.SupportAgent
import androidx.compose.material.icons.rounded.ThumbDown
import androidx.compose.material.icons.rounded.ThumbUp
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.phoesai.waifuagent.data.ai.ChatMessage
import com.phoesai.waifuagent.data.ai.ImageEncoder
import com.phoesai.waifuagent.data.ai.MessageRole
import com.phoesai.waifuagent.data.security.SecretId
import com.phoesai.waifuagent.data.security.SecretStatus
import com.phoesai.waifuagent.data.settings.AppSettings
import com.phoesai.waifuagent.data.settings.VoiceLanguage
import com.phoesai.waifuagent.data.voice.SttState
import com.phoesai.waifuagent.data.voice.TtsAvailability
import com.phoesai.waifuagent.data.voice.TtsState
import com.phoesai.waifuagent.data.voice.cleanTextForTts
import com.phoesai.waifuagent.data.voice.speechLanguageFor
import com.phoesai.waifuagent.ui.appDetailsIntent
import com.phoesai.waifuagent.ui.canAskAgain
import com.phoesai.waifuagent.ui.components.AICoreHUD
import com.phoesai.waifuagent.ui.components.AvatarRingState
import com.phoesai.waifuagent.ui.components.BurmeseCaptionBar
import com.phoesai.waifuagent.ui.components.DelegationCard
import com.phoesai.waifuagent.ui.components.MarkdownText
import com.phoesai.waifuagent.ui.components.PersonaAvatarBadge
import com.phoesai.waifuagent.ui.openScreen
import com.phoesai.waifuagent.ui.theme.ChipTone
import com.phoesai.waifuagent.ui.theme.ChoiceChip
import com.phoesai.waifuagent.ui.theme.GlassPanel
import com.phoesai.waifuagent.ui.theme.GlassTint
import com.phoesai.waifuagent.ui.theme.LocalWaifuColors
import com.phoesai.waifuagent.ui.theme.MinTouchTarget
import com.phoesai.waifuagent.ui.theme.StatusChip
import com.phoesai.waifuagent.ui.theme.WaifuPalette
import com.phoesai.waifuagent.ui.theme.WaifuPersona
import com.phoesai.waifuagent.ui.theme.WaifuType
import com.phoesai.waifuagent.ui.theme.withBurmeseLineHeight

// Items preceding messages in LazyColumn: persona, hud, quick-actions.
private const val CHAT_HEADER_ITEM_COUNT = 3

@Composable
fun ChatScreen(
    persona: WaifuPersona,
    settings: AppSettings,
    secretStatuses: Map<SecretId, SecretStatus>,
    controller: ChatController,
    onPersonaSelected: (WaifuPersona) -> Unit,
    onVoiceLanguageChange: (VoiceLanguage) -> Unit,
    onOpenControl: () -> Unit,
    onOpenBrain: () -> Unit,
    pendingProposalCount: Int,
    onOpenProposals: () -> Unit,
    onClearChat: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val listState = rememberLazyListState()
    val context = LocalContext.current
    var saveMemoryTarget by remember { mutableStateOf<ChatMessage?>(null) }
    var selectedSaveLevel by remember { mutableStateOf(3) }
    val sttState by controller.sttState.collectAsStateWithLifecycle()
    val partialHasCjk by controller.stt.cjkDetected.collectAsStateWithLifecycle()
    val ttsState by controller.tts.state.collectAsStateWithLifecycle()
    val ttsAvailability by controller.tts.availability.collectAsStateWithLifecycle()
    val hudState = controller.displayHudState(sttState, ttsState)
    val avatarRingState = AvatarRingState.from(hudState, sttState)
    var micDenied by remember { mutableStateOf(false) }
    var micBlocked by remember { mutableStateOf(false) } // Android will not show its dialog again
    var voiceRequestNote by remember { mutableStateOf<String?>(null) }

    val hasGeminiKey = secretStatuses[SecretId.GEMINI_API_KEY] is SecretStatus.Saved

    val micPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        micDenied = !granted
        micBlocked = !granted && !context.canAskAgain(Manifest.permission.RECORD_AUDIO)
        if (granted) controller.startListening(settings.voiceLanguage)
    }

    fun toggleMic() {
        val hasPermission = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED
        when {
            sttState is SttState.Listening || sttState is SttState.Transcribing -> controller.stopListening()
            // Without a Gemini key or speech service this reports an error, so don't ask for the microphone first.
            hasPermission || (!hasGeminiKey && !controller.stt.isAvailable()) -> {
                micDenied = false
                controller.startListening(settings.voiceLanguage)
            }
            else -> micPermission.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    /** Voice asked for from outside the chat: same rules and permission prompt as a tap on the mic. */
    fun startRequestedVoice() {
        voiceRequestNote = null
        when {
            !controller.isAppVisible ||
                controller.sttState.value is SttState.Listening ||
                controller.sttState.value is SttState.Transcribing -> Unit
            controller.isSending ->
                voiceRequestNote = "Voice input was not started because a request is still running."
            controller.pendingDelegation != null ->
                voiceRequestNote = "Voice input was not started. Answer the persona card first."
            else -> toggleMic()
        }
    }

    LaunchedEffect(controller.isVoiceRequested) {
        if (controller.takeVoiceRequest()) startRequestedVoice()
    }

    fun installVoice() {
        val problem = controller.tts.openVoiceInstaller(context) ?: return
        Toast.makeText(context, problem, Toast.LENGTH_LONG).show()
    }

    val imagePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        if (uri != null) controller.attachImage(uri)
    }

    LaunchedEffect(controller.messages.size) {
        if (controller.messages.isNotEmpty()) {
            listState.animateScrollToItem(controller.messages.lastIndex + CHAT_HEADER_ITEM_COUNT)
        }
    }

    // The microphone is only on while this screen can show that it is.
    DisposableEffect(controller) { onDispose { controller.cancelListening() } }

    val savedKeyCount = SecretId.AI_KEYS.count { secretStatuses[it] is SecretStatus.Saved }

    Column(modifier.fillMaxSize().imePadding()) {
        controller.lastCreatedReminder?.let { reminder ->
            F7ReminderStrip(
                title = reminder.title,
                onDismiss = controller::dismissCreatedReminder,
                onUndo = controller::undoCreatedReminder,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
            )
        }

        LazyColumn(
            state = listState,
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            item(key = "persona") {
                PersonaSummary(
                    persona = persona,
                    ringState = avatarRingState,
                    hasMessages = controller.messages.isNotEmpty(),
                    onClearClick = onClearChat,
                )
            }
            item(key = "links-drawer") {
                IntelligentLinksCard(
                    enabled = !controller.isSending,
                    onVaultClick = onOpenBrain,
                    onAnalyze = { query ->
                        if (query.isNotBlank()) {
                            controller.submit(persona, settings, overrideText = query)
                        }
                    },
                )
            }
            item(key = "stream-header") {
                StreamHeaderBar(
                    hasMessages = controller.messages.isNotEmpty(),
                    onClearClick = onClearChat,
                )
            }
            if (controller.messages.isEmpty()) {
                item(key = "welcome") { WelcomeCard(persona, savedKeyCount, onOpenControl) }
            }
            items(items = controller.messages, key = { it.id }) { message ->
                ChatBubble(
                    message = message,
                    activePersona = persona,
                    showOpenControl = controller.lastErrorMissingKeys && message.role == MessageRole.SYSTEM,
                    onOpenControl = onOpenControl,
                    isSpeaking = (ttsState as? TtsState.Speaking)?.messageId == message.id,
                    voiceLanguage = settings.voiceLanguage,
                    ttsAvailability = ttsAvailability,
                    onToggleSpeech = { controller.toggleSpeech(message, persona, settings.voiceLanguage) },
                    onInstallVoice = ::installVoice,
                    onSaveToMemory = {
                        selectedSaveLevel = 3
                        saveMemoryTarget = message
                    },
                )
            }
        }

        controller.dbErrorBanner?.let { err ->
            GlassPanel(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                tint = GlassTint.CRIMSON,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(err, style = WaifuType.Caption, color = WaifuPalette.DangerText, modifier = Modifier.weight(1f))
                    TextButton(onClick = controller::dismissDbError) { Text("Dismiss") }
                }
            }
        }

        controller.lastAutoSavedMemory?.let { saved ->
            GlassPanel(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                tint = GlassTint.CYAN,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "Saved to L${saved.level} Memory: ${saved.title}",
                        style = WaifuType.Caption.withBurmeseLineHeight(saved.title),
                        color = WaifuPalette.TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = controller::undoAutoSavedMemory) { Text("Undo", color = WaifuPalette.Warning) }
                    IconButton(onClick = controller::dismissAutoSavedBanner, modifier = Modifier.size(MinTouchTarget)) {
                        Icon(Icons.Rounded.Close, contentDescription = "Dismiss", tint = WaifuPalette.TextSecondary, modifier = Modifier.size(18.dp))
                    }
                }
            }
        }

        controller.lastCreatedReminder?.let { reminder ->
            NoticeBanner(
                text = "Reminder saved: ${reminder.title}",
                actionLabel = "Undo",
                onAction = controller::undoCreatedReminder,
                onDismiss = controller::dismissCreatedReminder,
            )
        }

        voiceRequestNote?.let { note -> NoticeBanner(note, onDismiss = { voiceRequestNote = null }) }

        if (micDenied) {
            NoticeBanner(
                text = if (micBlocked) {
                    "Microphone access is blocked. Allow it in App settings to use voice input."
                } else {
                    "Microphone access was denied, so voice input is off."
                },
                isError = true,
                actionLabel = if (micBlocked) "App settings" else null,
                onAction = {
                    context.openScreen(context.appDetailsIntent())
                        ?.let { Toast.makeText(context, it, Toast.LENGTH_LONG).show() }
                },
                onDismiss = { micDenied = false },
            )
        }

        when (val state = sttState) {
            is SttState.Error -> NoticeBanner(state.message, isError = true, onDismiss = controller::dismissSttError)
            is SttState.Unavailable -> NoticeBanner(state.message, isError = true, onDismiss = controller::dismissSttError)
            is SttState.Listening -> BurmeseCaptionBar(
                persona = persona,
                ringState = AvatarRingState.LISTENING,
                statusLabel = "LISTENING · ${settings.voiceLanguage.tag}",
                caption = state.partialText,
                placeholder = "Speak now. Tap the mic again to finish.",
                isWarning = partialHasCjk,
                actionContentDescription = "Cancel voice input",
                onAction = controller::cancelListening,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
            )
            is SttState.Transcribing -> BurmeseCaptionBar(
                persona = persona,
                ringState = AvatarRingState.TRANSCRIBING,
                statusLabel = "TRANSCRIBING · ${state.language.tag}",
                caption = "",
                placeholder = "Transcribing audio with Gemini…",
                actionContentDescription = "Cancel transcription",
                onAction = controller::cancelListening,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
            )
            SttState.Idle -> Unit
        }

        (ttsState as? TtsState.Error)?.let { state ->
            NoticeBanner(state.message, isError = true, onDismiss = controller.tts::dismissError)
        }

        controller.cjkWarning?.let { warning ->
            CjkWarningCard(
                warning = warning,
                isBusy = controller.isSending,
                onConvert = { controller.convertDraftToBurmese(persona, settings) },
                onOpenControl = onOpenControl,
                onDismiss = controller::dismissCjkWarning,
            )
        }

        controller.lockedNote?.let { note ->
            Text(
                text = note,
                style = WaifuType.Caption,
                color = WaifuPalette.Warning,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
            )
        }

        controller.pendingDelegation?.let { pending ->
            DelegationCard(
                currentPersona = persona,
                suggestion = pending.suggestion,
                onSwitchAndSend = { controller.acceptDelegation(settings, onPersonaSelected) },
                onKeepCurrentAndSend = { controller.keepCurrentAndSend(persona, settings) },
                onCancel = controller::cancelDelegation,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
            )
        }

        controller.attachedImageUri?.let { uri ->
            AttachedImageStrip(
                uri = uri,
                onRemove = { controller.attachImage(null) },
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
            )
        }

        controller.attachedScreen?.let { screen ->
            NoticeBanner(
                text = "Screen text from ${screen.appLabel} attached (${screen.rawText.length} characters). It is " +
                    "sent to the AI with your next message and not saved.",
                onDismiss = { controller.attachScreen(null) },
            )
        }

        ChatInputBar(
            persona = persona,
            text = controller.inputText,
            isSending = controller.isSending,
            hasAttachment = controller.attachedImageUri != null || controller.attachedScreen != null,
            injectedMemoryCount = controller.injectedMemoryCount,
            voiceLanguage = settings.voiceLanguage,
            isListening = sttState is SttState.Listening || sttState is SttState.Transcribing,
            micEnabled = !controller.isSending && controller.pendingDelegation == null,
            onToggleMic = ::toggleMic,
            onToggleLanguage = {
                controller.cancelListening()
                onVoiceLanguageChange(
                    if (settings.voiceLanguage == VoiceLanguage.BURMESE) VoiceLanguage.ENGLISH else VoiceLanguage.BURMESE,
                )
            },
            onTextChange = controller::updateDraft,
            onPickImage = {
                imagePicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            },
            onOpenBrain = onOpenBrain,
            pendingProposalCount = pendingProposalCount,
            onOpenProposals = onOpenProposals,
            onSend = { controller.submit(persona, settings) },
            onStop = controller::stopActiveRequest,
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 10.dp, top = 4.dp),
        )
    }

    saveMemoryTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { saveMemoryTarget = null },
            title = { Text("Save to Memory (L1–L7)") },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    val previewText = target.text.take(120)
                    Text(
                        text = previewText,
                        style = WaifuType.Caption.withBurmeseLineHeight(previewText),
                        color = WaifuPalette.TextSecondary,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        (1..7).forEach { lvl ->
                            ChoiceChip(
                                label = "L$lvl",
                                selected = selectedSaveLevel == lvl,
                                onClick = { selectedSaveLevel = lvl },
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val msg = target
                        val lvl = selectedSaveLevel
                        saveMemoryTarget = null
                        controller.saveMessageToMemory(
                            level = lvl,
                            title = msg.text.take(48),
                            content = msg.text,
                            personaId = msg.personaId,
                        ) { feedback ->
                            Toast.makeText(context, feedback, Toast.LENGTH_SHORT).show()
                        }
                    },
                ) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { saveMemoryTarget = null }) { Text("Cancel") }
            },
        )
    }
}

@Composable
private fun NoticeBanner(
    text: String,
    onDismiss: () -> Unit,
    isError: Boolean = false,
    actionLabel: String? = null,
    onAction: () -> Unit = {},
) {
    GlassPanel(
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
        tint = if (isError) GlassTint.CRIMSON else GlassTint.CYAN,
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = text,
                style = WaifuType.Caption.withBurmeseLineHeight(text),
                color = if (isError) WaifuPalette.DangerText else WaifuPalette.TextPrimary,
                maxLines = 4,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            if (actionLabel != null) {
                TextButton(onClick = onAction) { Text(actionLabel, color = WaifuPalette.Warning) }
            }
            IconButton(onClick = onDismiss, modifier = Modifier.size(MinTouchTarget)) {
                Icon(
                    Icons.Rounded.Close,
                    contentDescription = "Dismiss",
                    tint = WaifuPalette.TextSecondary,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}

@Composable
private fun CjkWarningCard(
    warning: CjkWarning,
    isBusy: Boolean,
    onConvert: () -> Unit,
    onOpenControl: () -> Unit,
    onDismiss: () -> Unit,
) {
    GlassPanel(
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
        tint = GlassTint.GOLD,
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(
            text = "Your Burmese speech was written in Chinese characters. Check it before you send.",
            style = WaifuType.Caption,
            color = WaifuPalette.Warning,
        )
        if (warning.error != null) {
            Text(
                text = "Not converted: ${warning.error}",
                style = WaifuType.Caption,
                color = WaifuPalette.DangerText,
                maxLines = 5,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            if (warning.missingKeys) {
                TextButton(onClick = onOpenControl) { Text("Open Control") }
            } else {
                TextButton(onClick = onConvert, enabled = !isBusy) {
                    Text(if (isBusy) "Converting…" else "Convert to Burmese")
                }
            }
            TextButton(onClick = onDismiss, enabled = !isBusy) { Text("Dismiss", color = WaifuPalette.TextSecondary) }
        }
    }
}

@Composable
private fun PersonaSummary(
    persona: WaifuPersona,
    ringState: AvatarRingState,
    hasMessages: Boolean,
    onClearClick: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PersonaAvatarBadge(
                persona = persona,
                ringState = ringState,
                badgeSize = 44.dp,
            )
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(persona.displayName, style = WaifuType.CardTitle, modifier = Modifier.weight(1f))
                    StatusChip(persona.callsign, tone = ChipTone.PERSONA)
                }
                Text(
                    text = "Local Room DB · ${persona.role}",
                    style = WaifuType.Caption,
                    color = WaifuPalette.TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (hasMessages) {
                IconButton(onClick = onClearClick, modifier = Modifier.size(MinTouchTarget)) {
                    Icon(
                        Icons.Rounded.DeleteOutline,
                        contentDescription = "Clear chat",
                        tint = WaifuPalette.TextSecondary,
                    )
                }
            }
        }
    }
}

@Composable
private fun QuickActionRow(
    enabled: Boolean,
    onAction: (QuickAction) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        QuickAction.entries.forEach { action ->
            ChoiceChip(
                label = action.label,
                selected = false,
                onClick = { if (enabled) onAction(action) },
            )
        }
    }
}

@Composable
private fun WelcomeCard(
    persona: WaifuPersona,
    savedKeyCount: Int,
    onOpenControl: () -> Unit,
) {
    val greeting = when (persona) {
        WaifuPersona.ZERO_TWO -> "မင်္ဂလာပါ Darling — ကုဒ်နဲ့စနစ်ပိုင်း အဆင်သင့်ဖြစ်ပါပြီ။"
        WaifuPersona.MIKASA -> "မင်္ဂလာပါ သခင် — အစီအစဉ်နဲ့ ဗျူဟာ အဆင်သင့်ဖြစ်ပါပြီ။"
        WaifuPersona.ALICE -> "မင်္ဂလာပါ သခင် — စနစ် အဆင်သင့်ဖြစ်ပါပြီ။"
    }
    GlassPanel {
        Text(greeting, style = WaifuType.Burmese)
        Text(
            text = "${persona.callsign} · ${persona.displayName} calls you ${persona.callsUser.joinToString(" / ")}",
            style = WaifuType.Caption,
            lineHeight = WaifuType.Burmese.lineHeight * 0.75f,
            color = WaifuPalette.TextSecondary,
        )
        if (savedKeyCount == 0) {
            Text(
                text = "No AI API keys configured yet. Add Gemini, Groq, or OpenRouter in Control.",
                style = WaifuType.Body,
                color = WaifuPalette.Warning,
            )
            TextButton(onClick = onOpenControl) { Text("Open Control") }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ChatBubble(
    message: ChatMessage,
    activePersona: WaifuPersona,
    showOpenControl: Boolean,
    onOpenControl: () -> Unit,
    isSpeaking: Boolean,
    voiceLanguage: VoiceLanguage,
    ttsAvailability: Map<VoiceLanguage, TtsAvailability>,
    onToggleSpeech: () -> Unit,
    onInstallVoice: () -> Unit,
    onSaveToMemory: () -> Unit,
) {
    val clipboard = LocalClipboardManager.current
    val context = LocalContext.current
    val msgPersona = WaifuPersona.fromId(message.personaId)
    var feedback by remember(message.id) { mutableStateOf<Int?>(null) } // 1 = up, -1 = down

    when (message.role) {
        MessageRole.USER -> {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                GlassPanel(
                    modifier = Modifier.widthIn(max = 310.dp),
                    tint = GlassTint.GOLD,
                    contentPadding = PaddingValues(12.dp),
                ) {
                    message.imageUri?.let { rawPath ->
                        val parsedUri = if (rawPath.startsWith("/")) Uri.fromFile(java.io.File(rawPath)) else Uri.parse(rawPath)
                        UriThumbnail(parsedUri, modifier = Modifier.size(140.dp))
                    }
                    MarkdownText(markdown = message.text)
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        IconButton(onClick = onSaveToMemory, modifier = Modifier.size(MinTouchTarget)) {
                            Icon(
                                Icons.Rounded.BookmarkAdd,
                                contentDescription = "Save to Memory",
                                tint = WaifuPalette.TextSecondary,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }
            }
        }
        MessageRole.ASSISTANT -> {
            val speechLanguage = remember(message.text, voiceLanguage) {
                speechLanguageFor(cleanTextForTts(message.text), voiceLanguage)
            }
            val voiceMissing = ttsAvailability[speechLanguage] is TtsAvailability.MissingVoiceData
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Start) {
                GlassPanel(
                    modifier = Modifier.widthIn(max = 330.dp),
                    tint = msgPersona.glass,
                    contentPadding = PaddingValues(12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(msgPersona.displayName, style = WaifuType.CardTitle, color = msgPersona.chipText)
                        if (message.providerUsed != null && message.modelUsed != null) {
                            StatusChip(
                                text = "${message.providerUsed.displayName} / ${message.modelUsed}",
                                tone = ChipTone.PERSONA,
                                modifier = Modifier.weight(1f, fill = false),
                            )
                        }
                    }
                    if (message.fallbackNotes.isNotEmpty()) {
                        Text(
                            text = "Fallback used: ${message.fallbackNotes.joinToString(" · ")}",
                            style = WaifuType.Caption,
                            color = WaifuPalette.Warning,
                        )
                    }
                    MarkdownText(markdown = message.text)
                    // Wraps when "Install voice" and the icons do not fit on one line.
                    FlowRow(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        if (voiceMissing) {
                            TextButton(onClick = onInstallVoice, modifier = Modifier.heightIn(min = MinTouchTarget)) {
                                Text("Install voice (${speechLanguage.tag})", maxLines = 1)
                            }
                        }
                        Row {
                            IconButton(onClick = onSaveToMemory, modifier = Modifier.size(MinTouchTarget)) {
                                Icon(
                                    Icons.Rounded.BookmarkAdd,
                                    contentDescription = "Save to Memory",
                                    tint = WaifuPalette.TextSecondary,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                            IconButton(
                                onClick = {
                                    clipboard.setText(AnnotatedString(message.text))
                                    Toast.makeText(context, "Copied reply", Toast.LENGTH_SHORT).show()
                                },
                                modifier = Modifier.size(MinTouchTarget),
                            ) {
                                Icon(
                                    Icons.Rounded.ContentCopy,
                                    contentDescription = "Copy reply",
                                    tint = WaifuPalette.TextSecondary,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                            if (!voiceMissing) {
                                IconButton(onClick = onToggleSpeech, modifier = Modifier.size(MinTouchTarget)) {
                                    Icon(
                                        if (isSpeaking) Icons.Rounded.Stop else Icons.Rounded.VolumeUp,
                                        contentDescription = if (isSpeaking) "Stop reading aloud" else "Read reply aloud",
                                        tint = if (isSpeaking) WaifuPalette.DangerText else msgPersona.chipText,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }
                            IconButton(
                                onClick = { feedback = if (feedback == 1) null else 1 },
                                modifier = Modifier.size(MinTouchTarget),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.ThumbUp,
                                    contentDescription = "Helpful reply",
                                    tint = if (feedback == 1) msgPersona.primaryAccent else WaifuPalette.TextSecondary,
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                            IconButton(
                                onClick = { feedback = if (feedback == -1) null else -1 },
                                modifier = Modifier.size(MinTouchTarget),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.ThumbDown,
                                    contentDescription = "Needs improvement",
                                    tint = if (feedback == -1) WaifuPalette.DangerText else WaifuPalette.TextSecondary,
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
        MessageRole.SYSTEM -> {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Start) {
                GlassPanel(
                    modifier = Modifier.fillMaxWidth(),
                    tint = if (message.isLocalNotice) GlassTint.STEEL else GlassTint.CRIMSON,
                    contentPadding = PaddingValues(12.dp),
                ) {
                    Text(
                        text = if (message.isLocalNotice) "On this phone" else "${activePersona.displayName} · Error",
                        style = WaifuType.CardTitle,
                        color = if (message.isLocalNotice) WaifuPalette.TextPrimary else WaifuPalette.DangerText,
                    )
                    MarkdownText(markdown = message.text)
                    if (showOpenControl) {
                        TextButton(onClick = onOpenControl) { Text("Go to CONTROL") }
                    }
                }
            }
        }
    }
}

@Composable
private fun AttachedImageStrip(
    uri: Uri,
    onRemove: () -> Unit,
    modifier: Modifier = Modifier,
) {
    GlassPanel(
        modifier = modifier,
        tint = GlassTint.STEEL,
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            UriThumbnail(uri, modifier = Modifier.size(44.dp))
            Text(
                text = "Image attached (Gemini only · max 1280px JPEG)",
                style = WaifuType.Caption,
                color = WaifuPalette.TextSecondary,
                modifier = Modifier.weight(1f),
            )
            IconButton(onClick = onRemove, modifier = Modifier.size(MinTouchTarget)) {
                Icon(Icons.Rounded.Close, contentDescription = "Remove image", tint = WaifuPalette.DangerText)
            }
        }
    }
}

@Composable
private fun UriThumbnail(uri: Uri, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    var bitmap by remember(uri) { mutableStateOf<android.graphics.Bitmap?>(null) }
    LaunchedEffect(uri) {
        bitmap = ImageEncoder.decodeThumbnail(context.contentResolver, uri)
    }
    val shape = RoundedCornerShape(10.dp)
    Box(
        modifier = modifier
            .clip(shape)
            .background(Color.White.copy(alpha = 0.06f))
            .border(1.dp, Color.White.copy(alpha = 0.16f), shape),
        contentAlignment = Alignment.Center,
    ) {
        val bmp = bitmap
        if (bmp != null) {
            Image(
                bitmap = bmp.asImageBitmap(),
                contentDescription = "Attached image preview",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Icon(
                Icons.Rounded.AddPhotoAlternate,
                contentDescription = null,
                tint = WaifuPalette.TextSecondary,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

@Composable
private fun ChatInputBar(
    persona: WaifuPersona,
    text: String,
    isSending: Boolean,
    hasAttachment: Boolean,
    injectedMemoryCount: Int,
    voiceLanguage: VoiceLanguage,
    isListening: Boolean,
    micEnabled: Boolean,
    onToggleMic: () -> Unit,
    onToggleLanguage: () -> Unit,
    onTextChange: (String) -> Unit,
    onPickImage: () -> Unit,
    onOpenBrain: () -> Unit,
    pendingProposalCount: Int,
    onOpenProposals: () -> Unit,
    onSend: () -> Unit,
    onStop: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalWaifuColors.current
    GlassPanel(
        modifier = modifier,
        contentPadding = PaddingValues(start = 8.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            IconButton(
                onClick = onPickImage,
                enabled = !isSending,
                modifier = Modifier.size(MinTouchTarget),
            ) {
                Icon(
                    Icons.Rounded.AddPhotoAlternate,
                    contentDescription = "Attach image",
                    tint = if (isSending) WaifuPalette.TextSecondary.copy(alpha = 0.4f) else colors.primary,
                )
            }
            OutlinedTextField(
                value = text,
                onValueChange = onTextChange,
                modifier = Modifier.weight(1f),
                enabled = !isSending,
                maxLines = 4,
                textStyle = WaifuType.Body.withBurmeseLineHeight(text),
                placeholder = {
                    Text(
                        text = "Message ${persona.displayName}…",
                        style = WaifuType.Body,
                        color = WaifuPalette.TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = colors.chipBorder,
                    unfocusedBorderColor = Color.White.copy(alpha = 0.14f),
                    focusedTextColor = WaifuPalette.TextPrimary,
                    unfocusedTextColor = WaifuPalette.TextPrimary,
                ),
            )
            if (isSending) {
                IconButton(
                    onClick = onStop,
                    modifier = Modifier.size(MinTouchTarget),
                ) {
                    Icon(
                        Icons.Rounded.Stop,
                        contentDescription = "Stop request",
                        tint = WaifuPalette.DangerText,
                    )
                }
            } else {
                val canSend = text.isNotBlank() || hasAttachment
                IconButton(
                    onClick = onSend,
                    enabled = canSend,
                    modifier = Modifier.size(MinTouchTarget),
                ) {
                    Icon(
                        Icons.Rounded.Send,
                        contentDescription = "Send message",
                        tint = if (canSend) colors.primary else WaifuPalette.TextSecondary.copy(alpha = 0.4f),
                    )
                }
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            IconButton(
                onClick = onToggleMic,
                enabled = micEnabled,
                modifier = Modifier
                    .size(MinTouchTarget)
                    .background(if (isListening) colors.chipBg else Color.Transparent, CircleShape),
            ) {
                Icon(
                    if (isListening) Icons.Rounded.Stop else Icons.Rounded.Mic,
                    contentDescription = if (isListening) "Finish voice input" else "Start voice input",
                    tint = when {
                        !micEnabled -> WaifuPalette.TextSecondary.copy(alpha = 0.4f)
                        isListening -> colors.chipText
                        else -> colors.primary
                    },
                )
            }
            ChoiceChip(
                label = voiceLanguage.tag,
                selected = false,
                onClick = onToggleLanguage,
                modifier = Modifier.semantics { contentDescription = "Voice language ${voiceLanguage.tag}, tap to switch" },
            )
            RibbonLink(Icons.Rounded.Psychology, "Memory ($injectedMemoryCount)", colors.primary, onOpenBrain)
            RibbonLink(
                icon = Icons.Rounded.FactCheck,
                label = "Proposals ($pendingProposalCount)",
                color = if (pendingProposalCount > 0) WaifuPalette.Warning else colors.primary,
                onClick = onOpenProposals,
            )
        }
        // F7: 6-button utility deck (Mic, Web, Attach, Memory, Action, Agent)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            UtilityDeckButton(
                icon = if (isListening) Icons.Rounded.Stop else Icons.Rounded.Mic,
                label = if (isListening) "Mic ON" else "Mic",
                active = isListening,
                enabled = micEnabled,
                onClick = onToggleMic,
                modifier = Modifier.weight(1f),
            )
            UtilityDeckButton(
                icon = Icons.Rounded.Language,
                label = "Web",
                active = false,
                enabled = !isSending,
                onClick = onToggleLanguage,
                modifier = Modifier.weight(1f),
            )
            UtilityDeckButton(
                icon = Icons.Rounded.AddPhotoAlternate,
                label = "Attach",
                active = hasAttachment,
                enabled = !isSending,
                onClick = onPickImage,
                modifier = Modifier.weight(1f),
            )
            UtilityDeckButton(
                icon = Icons.Rounded.Psychology,
                label = "Memory",
                active = injectedMemoryCount > 0,
                enabled = true,
                onClick = onOpenBrain,
                modifier = Modifier.weight(1f),
            )
            UtilityDeckButton(
                icon = Icons.Rounded.FactCheck,
                label = "Action",
                active = pendingProposalCount > 0,
                accentOverride = if (pendingProposalCount > 0) WaifuPalette.Warning else null,
                enabled = true,
                onClick = onOpenProposals,
                modifier = Modifier.weight(1f),
            )
            UtilityDeckButton(
                icon = Icons.Rounded.SupportAgent,
                label = "Agent",
                active = false,
                enabled = true,
                onClick = onOpenProposals,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun UtilityDeckButton(
    icon: ImageVector,
    label: String,
    active: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    accentOverride: Color? = null,
) {
    val colors = LocalWaifuColors.current
    val tint = when {
        !enabled -> colors.inkMuted.copy(alpha = 0.4f)
        accentOverride != null -> accentOverride
        active -> colors.primary
        else -> colors.inkMuted
    }
    val borderColor = when {
        accentOverride != null -> accentOverride.copy(alpha = 0.7f)
        active -> colors.primary.copy(alpha = 0.7f)
        else -> colors.panelBorder
    }
    val shape = RoundedCornerShape(8.dp)
    Column(
        modifier = modifier
            .clip(shape)
            .background(if (active) tint.copy(alpha = 0.14f) else colors.surface, shape)
            .border(1.dp, borderColor, shape)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(vertical = 6.dp, horizontal = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = tint,
            modifier = Modifier.size(16.dp),
        )
        Text(
            text = label.uppercase(),
            fontFamily = FontFamily.Monospace,
            fontSize = 8.sp,
            fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
            color = tint,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun RibbonLink(icon: ImageVector, label: String, color: Color, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .clickable(onClick = onClick)
            .heightIn(min = MinTouchTarget),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(14.dp))
        Text(text = label, style = WaifuType.Caption, color = color, maxLines = 1)
    }
}

@Composable
private fun F7ReminderStrip(
    title: String,
    onUndo: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalWaifuColors.current
    val shape = RoundedCornerShape(10.dp)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(colors.panelBg, shape)
            .border(1.dp, colors.emphasis.copy(alpha = 0.6f), shape)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(
            imageVector = Icons.Rounded.NotificationsActive,
            contentDescription = null,
            tint = colors.emphasis,
            modifier = Modifier.size(16.dp),
        )
        Text(
            text = "REMINDER",
            fontFamily = FontFamily.Monospace,
            fontSize = 9.sp,
            fontWeight = FontWeight.Bold,
            color = colors.emphasis,
            modifier = Modifier
                .border(1.dp, colors.emphasis.copy(alpha = 0.55f), RoundedCornerShape(999.dp))
                .padding(horizontal = 6.dp, vertical = 1.dp),
        )
        Text(
            text = title,
            style = WaifuType.Caption.withBurmeseLineHeight(title),
            color = colors.inkPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        TextButton(onClick = onUndo, contentPadding = PaddingValues(horizontal = 6.dp)) {
            Text("Undo", fontSize = 11.sp, color = colors.emphasis)
        }
        IconButton(onClick = onDismiss, modifier = Modifier.size(28.dp)) {
            Icon(Icons.Rounded.Close, contentDescription = "Dismiss reminder", tint = colors.inkMuted, modifier = Modifier.size(16.dp))
        }
    }
}

@Composable
private fun IntelligentLinksCard(
    enabled: Boolean,
    onVaultClick: () -> Unit,
    onAnalyze: (String) -> Unit,
) {
    val colors = LocalWaifuColors.current
    var expanded by remember { mutableStateOf(false) }
    var activeTab by remember { mutableStateOf(0) }
    var query by remember { mutableStateOf("") }
    val tabs = listOf("LINK AI", "PDF / DOC", "SEARCH", "ACTIONS")
    val presets = listOf("Summarize link", "Translate to Burmese", "Extract key points")
    val cardShape = RoundedCornerShape(12.dp)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(colors.panelBg, cardShape)
            .border(1.dp, colors.panelBorder, cardShape)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { expanded = !expanded },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .background(colors.emphasis.copy(alpha = 0.14f), RoundedCornerShape(8.dp))
                    .border(1.dp, colors.emphasis.copy(alpha = 0.5f), RoundedCornerShape(8.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = colors.emphasis, modifier = Modifier.size(16.dp))
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "INTELLIGENT LINKS & SUMMARIES",
                    fontFamily = FontFamily.Monospace,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    color = colors.emphasis,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "Analyze URLs, docs, or quick web queries",
                    style = WaifuType.Caption,
                    fontSize = 10.sp,
                    color = colors.inkMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Text(
                text = "VAULT",
                fontFamily = FontFamily.Monospace,
                fontSize = 9.sp,
                fontWeight = FontWeight.Bold,
                color = colors.primary,
                modifier = Modifier
                    .border(1.dp, colors.primary.copy(alpha = 0.55f), RoundedCornerShape(999.dp))
                    .clickable(onClick = onVaultClick)
                    .padding(horizontal = 8.dp, vertical = 2.dp),
            )
            Icon(
                imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                contentDescription = if (expanded) "Collapse" else "Expand",
                tint = colors.inkMuted,
                modifier = Modifier.size(18.dp),
            )
        }

        if (expanded) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                tabs.forEachIndexed { idx, label ->
                    val selected = idx == activeTab
                    Text(
                        text = label,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 9.sp,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        color = if (selected) Color(0xFF050B14) else colors.inkMuted,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (selected) colors.primary else colors.surface, RoundedCornerShape(8.dp))
                            .clickable { activeTab = idx }
                            .padding(horizontal = 10.dp, vertical = 5.dp),
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    modifier = Modifier.weight(1f),
                    enabled = enabled,
                    singleLine = true,
                    textStyle = WaifuType.Caption.withBurmeseLineHeight(query),
                    placeholder = {
                        Text(
                            text = if (activeTab == 0) "Paste URL to analyze…" else "Enter query…",
                            style = WaifuType.Caption,
                            color = colors.inkMuted,
                        )
                    },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = colors.primary,
                        unfocusedBorderColor = colors.panelBorder,
                        focusedTextColor = colors.inkPrimary,
                        unfocusedTextColor = colors.inkPrimary,
                    ),
                )
                TextButton(
                    enabled = enabled && query.isNotBlank(),
                    onClick = {
                        onAnalyze(query.trim())
                        query = ""
                    },
                ) {
                    Text(
                        text = "ANALYZE",
                        fontFamily = FontFamily.Monospace,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (enabled && query.isNotBlank()) colors.primary else colors.inkMuted,
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = "TEST PRESETS:",
                    fontFamily = FontFamily.Monospace,
                    fontSize = 8.sp,
                    color = colors.inkMuted,
                )
                presets.forEach { preset ->
                    Text(
                        text = preset,
                        style = WaifuType.Caption,
                        fontSize = 10.sp,
                        color = colors.primary,
                        modifier = Modifier
                            .border(1.dp, colors.panelBorder, RoundedCornerShape(999.dp))
                            .clickable(enabled = enabled) { onAnalyze(preset) }
                            .padding(horizontal = 8.dp, vertical = 3.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun StreamHeaderBar(
    hasMessages: Boolean,
    onClearClick: () -> Unit,
) {
    val colors = LocalWaifuColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = ">_ SECURE NEURAL DIALOGUE STREAM",
            fontFamily = FontFamily.Monospace,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            color = colors.primary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                text = "SELECT",
                fontFamily = FontFamily.Monospace,
                fontSize = 9.sp,
                color = colors.inkMuted,
                modifier = Modifier
                    .border(1.dp, colors.panelBorder, RoundedCornerShape(6.dp))
                    .padding(horizontal = 8.dp, vertical = 3.dp),
            )
            if (hasMessages) {
                IconButton(onClick = onClearClick, modifier = Modifier.size(28.dp)) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = "Clear stream",
                        tint = colors.inkMuted,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
        }
    }
}
