package com.phoesai.waifuagent.ui.screens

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
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.FactCheck
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.Send
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.VolumeOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.phoesai.waifuagent.data.ai.ChatMessage
import com.phoesai.waifuagent.data.ai.ImageEncoder
import com.phoesai.waifuagent.data.ai.MessageRole
import com.phoesai.waifuagent.data.security.SecretId
import com.phoesai.waifuagent.data.security.SecretStatus
import com.phoesai.waifuagent.data.settings.AppSettings
import com.phoesai.waifuagent.ui.components.AICoreHUD
import com.phoesai.waifuagent.ui.components.AICoreState
import com.phoesai.waifuagent.ui.components.DelegationCard
import com.phoesai.waifuagent.ui.components.MarkdownText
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

// Items preceding messages in LazyColumn: persona, hud, hud-preview, quick-actions.
private const val CHAT_HEADER_ITEM_COUNT = 4

@Composable
fun ChatScreen(
    persona: WaifuPersona,
    settings: AppSettings,
    secretStatuses: Map<SecretId, SecretStatus>,
    controller: ChatController,
    onPersonaSelected: (WaifuPersona) -> Unit,
    onOpenControl: () -> Unit,
    onOpenBrain: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val listState = rememberLazyListState()
    val context = LocalContext.current
    var confirmClear by remember { mutableStateOf(false) }
    var saveMemoryTarget by remember { mutableStateOf<ChatMessage?>(null) }
    var selectedSaveLevel by remember { mutableStateOf(3) }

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

    val savedKeyCount = SecretId.AI_KEYS.count { secretStatuses[it] is SecretStatus.Saved }

    Column(modifier.fillMaxSize().imePadding()) {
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
                    savedKeyCount = savedKeyCount,
                    hasMessages = controller.messages.isNotEmpty(),
                    onClearClick = { confirmClear = true },
                )
            }
            item(key = "hud") {
                AICoreHUD(controller.hudState, persona, orbSize = 132.dp)
            }
            item(key = "hud-preview") {
                HudPreviewStrip(
                    selected = controller.hudState,
                    persona = persona,
                    onSelect = controller::setPreviewHudState,
                )
            }
            item(key = "quick-actions") {
                QuickActionRow(
                    enabled = !controller.isSending,
                    onAction = { action -> controller.submit(persona, settings, overrideText = action.prompt) },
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

        ChatInputBar(
            persona = persona,
            text = controller.inputText,
            isSending = controller.isSending,
            hasAttachment = controller.attachedImageUri != null,
            injectedMemoryCount = controller.injectedMemoryCount,
            onTextChange = { controller.inputText = it },
            onPickImage = {
                imagePicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            },
            onOpenBrain = onOpenBrain,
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

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text("Clear chat?") },
            text = { Text("Soft-deletes all messages from local Room storage and removes copied image attachments.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmClear = false
                        controller.clearChat()
                    },
                ) { Text("Clear", color = WaifuPalette.DangerText) }
            },
            dismissButton = {
                TextButton(onClick = { confirmClear = false }) { Text("Cancel") }
            },
        )
    }
}

@Composable
private fun PersonaSummary(
    persona: WaifuPersona,
    savedKeyCount: Int,
    hasMessages: Boolean,
    onClearClick: () -> Unit,
) {
    val colors = LocalWaifuColors.current
    Column(verticalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .background(colors.chipBg, CircleShape)
                    .border(1.dp, colors.chipBorder, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(persona.icon, contentDescription = null, tint = colors.chipText, modifier = Modifier.size(20.dp))
            }
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(persona.displayName, style = WaifuType.CardTitle, modifier = Modifier.weight(1f))
                    StatusChip(persona.callsign, tone = ChipTone.PERSONA)
                }
                Text(
                    text = "Local Room DB · Turso sync in P1-4b · Keys $savedKeyCount/3",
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
private fun HudPreviewStrip(selected: AICoreState, persona: WaifuPersona, onSelect: (AICoreState) -> Unit) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    GlassPanel(contentPadding = PaddingValues(vertical = 2.dp), verticalArrangement = Arrangement.Top) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClickLabel = if (expanded) "Collapse" else "Expand") { expanded = !expanded }
                .heightIn(min = MinTouchTarget)
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("HUD Preview (P1-2)", style = WaifuType.HudLabel, modifier = Modifier.weight(1f))
            Icon(
                imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                contentDescription = null,
                tint = WaifuPalette.TextSecondary,
            )
        }
        if (expanded) {
            Row(
                modifier = Modifier
                    .horizontalScroll(rememberScrollState())
                    .padding(start = 12.dp, end = 12.dp, bottom = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                AICoreState.entries.forEach { state ->
                    ChoiceChip(
                        label = state.label,
                        selected = state == selected,
                        onClick = { onSelect(state) },
                        dot = state.color(persona),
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
    GlassPanel {
        Text("မင်္ဂလာပါ သခင် — စနစ် အဆင်သင့်ဖြစ်ပါပြီ။", style = WaifuType.Burmese)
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

@Composable
private fun ChatBubble(
    message: ChatMessage,
    activePersona: WaifuPersona,
    showOpenControl: Boolean,
    onOpenControl: () -> Unit,
    onSaveToMemory: () -> Unit,
) {
    val clipboard = LocalClipboardManager.current
    val context = LocalContext.current
    val msgPersona = WaifuPersona.fromId(message.personaId)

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
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "TTS arrives in P1-5",
                            style = WaifuType.Caption,
                            color = WaifuPalette.TextSecondary.copy(alpha = 0.7f),
                            modifier = Modifier.weight(1f),
                        )
                        IconButton(
                            onClick = onSaveToMemory,
                            modifier = Modifier.size(MinTouchTarget),
                        ) {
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
                        IconButton(
                            onClick = {},
                            enabled = false,
                            modifier = Modifier.size(MinTouchTarget),
                        ) {
                            Icon(
                                Icons.Rounded.VolumeOff,
                                contentDescription = "Replay TTS arrives in P1-5",
                                tint = WaifuPalette.TextSecondary.copy(alpha = 0.45f),
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }
            }
        }
        MessageRole.SYSTEM -> {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Start) {
                GlassPanel(
                    modifier = Modifier.fillMaxWidth(),
                    tint = GlassTint.CRIMSON,
                    contentPadding = PaddingValues(12.dp),
                ) {
                    Text(
                        text = "${activePersona.displayName} · Error",
                        style = WaifuType.CardTitle,
                        color = WaifuPalette.DangerText,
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
    val bitmap by produceState<android.graphics.Bitmap?>(initialValue = null, key1 = uri) {
        value = ImageEncoder.decodeThumbnail(context.contentResolver, uri)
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
    onTextChange: (String) -> Unit,
    onPickImage: () -> Unit,
    onOpenBrain: () -> Unit,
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
                textStyle = WaifuType.Body,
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
            modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            DisabledRibbonItem(Icons.Rounded.Mic, "Mic · P1-5")
            Row(
                modifier = Modifier
                    .clickable(onClick = onOpenBrain)
                    .padding(vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Icon(
                    Icons.Rounded.Psychology,
                    contentDescription = null,
                    tint = colors.primary,
                    modifier = Modifier.size(14.dp),
                )
                Text(
                    text = "Memory ($injectedMemoryCount)",
                    style = WaifuType.Caption,
                    color = colors.primary,
                    maxLines = 1,
                )
            }
            DisabledRibbonItem(Icons.Rounded.FactCheck, "Proposals · P1-7")
            Spacer(Modifier.weight(1f))
        }
    }
}

@Composable
private fun DisabledRibbonItem(icon: ImageVector, label: String) {
    Row(
        modifier = Modifier.semantics { contentDescription = "$label (not available yet)" },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Icon(
            icon,
            contentDescription = null,
            tint = WaifuPalette.TextSecondary.copy(alpha = 0.45f),
            modifier = Modifier.size(14.dp),
        )
        Text(
            text = label,
            style = WaifuType.Caption,
            color = WaifuPalette.TextSecondary.copy(alpha = 0.55f),
            maxLines = 1,
        )
    }
}
