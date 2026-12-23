package com.phoesai.waifuagent.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.phoesai.waifuagent.data.ai.AiProvider
import com.phoesai.waifuagent.data.ai.DEFAULT_OPENROUTER_FREE_MODEL
import com.phoesai.waifuagent.data.ai.validateModelId
import com.phoesai.waifuagent.data.safety.SafetyPolicyRepository
import com.phoesai.waifuagent.data.security.SecretId
import com.phoesai.waifuagent.data.security.SecretResult
import com.phoesai.waifuagent.data.security.SecretStatus
import com.phoesai.waifuagent.data.security.SecretStore
import com.phoesai.waifuagent.data.settings.AppSettings
import com.phoesai.waifuagent.data.settings.VoiceLanguage
import com.phoesai.waifuagent.data.sync.SyncPhase
import com.phoesai.waifuagent.data.sync.SyncUiState
import com.phoesai.waifuagent.data.sync.TursoSyncRepository
import com.phoesai.waifuagent.data.voice.SttManager
import com.phoesai.waifuagent.data.voice.TtsAvailability
import com.phoesai.waifuagent.data.voice.TtsManager
import com.phoesai.waifuagent.ui.navigation.PersonaSwitcher
import com.phoesai.waifuagent.ui.theme.ChipTone
import com.phoesai.waifuagent.ui.theme.ChoiceChip
import com.phoesai.waifuagent.ui.theme.GlassPanel
import com.phoesai.waifuagent.ui.theme.GlassTint
import com.phoesai.waifuagent.ui.theme.MinTouchTarget
import com.phoesai.waifuagent.ui.theme.ScreenColumn
import com.phoesai.waifuagent.ui.theme.SectionTitle
import com.phoesai.waifuagent.ui.theme.StatusChip
import com.phoesai.waifuagent.ui.theme.WaifuPalette
import com.phoesai.waifuagent.ui.theme.WaifuPersona
import com.phoesai.waifuagent.ui.theme.WaifuType
import kotlinx.coroutines.launch

@Composable
fun ControlScreen(
    settings: AppSettings,
    persona: WaifuPersona,
    secretStore: SecretStore,
    secretStatuses: Map<SecretId, SecretStatus>,
    tursoSync: TursoSyncRepository,
    sttManager: SttManager,
    ttsManager: TtsManager,
    pendingSyncCount: Int,
    safetyPolicy: SafetyPolicyRepository,
    requester: ToolRequester,
    onPersonaSelected: (WaifuPersona) -> Unit,
    onSettingsChange: ((AppSettings) -> AppSettings) -> Unit,
    onSyncCompleted: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    var actionError by remember { mutableStateOf<String?>(null) }
    val syncState by tursoSync.state.collectAsStateWithLifecycle()
    val tursoConfigured = secretStatuses[SecretId.TURSO_DB_URL] is SecretStatus.Saved &&
        secretStatuses[SecretId.TURSO_AUTH_TOKEN] is SecretStatus.Saved

    Column(modifier) {
        // Outside the scrolling part, so an error is visible no matter which field caused it.
        SecretErrorBanner(
            actionError = actionError,
            statuses = secretStatuses,
            onCheckAgain = {
                actionError = null
                scope.launch { secretStore.refresh() }
            },
        )
        ScreenColumn(Modifier.weight(1f)) {
            SectionTitle("API KEYS (BYOK)")
            GlassPanel(verticalArrangement = Arrangement.spacedBy(18.dp)) {
                Text(
                    text = "Encrypted with Android Keystore and kept on this phone. SAVED means stored and " +
                        "readable. Used directly by Chat (Gemini → Groq → OpenRouter). No standalone ping button yet.",
                    style = WaifuType.Caption,
                    color = WaifuPalette.TextSecondary,
                )
                SecretId.AI_KEYS.forEach { id ->
                    SecretField(id, secretStatuses[id], secretStore, onError = { actionError = it })
                }
                OpenRouterModelField(settings, onSettingsChange)
            }

            SectionTitle("TURSO SYNC")
            TursoSyncSection(
                secretStatuses = secretStatuses,
                secretStore = secretStore,
                tursoConfigured = tursoConfigured,
                pendingSyncCount = pendingSyncCount,
                syncState = syncState,
                onError = { actionError = it },
                onTest = { scope.launch { tursoSync.testConnection() } },
                onSyncNow = {
                    scope.launch {
                        tursoSync.syncNow(fullPull = false)
                        onSyncCompleted()
                    }
                },
                onFullPull = {
                    scope.launch {
                        tursoSync.syncNow(fullPull = true)
                        onSyncCompleted()
                    }
                },
            )

            SectionTitle("PERSONA & VOICE")
            PersonaAndVoice(settings, persona, sttManager, ttsManager, onPersonaSelected, onSettingsChange)

            SectionTitle("PERMISSIONS & SAFETY")
            SafetySection(safetyPolicy, requester)

            SectionTitle("XIAOMI / HYPEROS CHECKLIST")
            HyperOsChecklist()
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun OpenRouterModelField(
    settings: AppSettings,
    onSettingsChange: ((AppSettings) -> AppSettings) -> Unit,
) {
    var draft by remember(settings.openRouterModelOverride) { mutableStateOf(settings.openRouterModelOverride) }
    var error by remember(settings.openRouterModelOverride) { mutableStateOf<String?>(null) }
    val effectiveModel = settings.openRouterModelOverride.ifBlank { DEFAULT_OPENROUTER_FREE_MODEL }
    val trimmed = draft.trim()
    val isDirty = trimmed != settings.openRouterModelOverride

    fun save() {
        if (trimmed.isEmpty()) {
            error = null
            onSettingsChange { it.copy(openRouterModelOverride = "") }
            return
        }
        val problem = openRouterModelProblem(trimmed)
        error = problem
        if (problem == null) {
            onSettingsChange { it.copy(openRouterModelOverride = trimmed) }
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("OpenRouter :free model", style = WaifuType.CardTitle, modifier = Modifier.weight(1f))
            StatusChip(
                text = if (settings.openRouterModelOverride.isBlank()) "DEFAULT" else "CUSTOM",
                tone = if (settings.openRouterModelOverride.isBlank()) ChipTone.NEUTRAL else ChipTone.PERSONA,
            )
        }
        Text(
            text = "Active: $effectiveModel",
            style = WaifuType.Caption,
            color = WaifuPalette.TextSecondary,
        )
        OutlinedTextField(
            value = draft,
            onValueChange = {
                draft = it
                if (error != null) {
                    val candidate = it.trim()
                    error = if (candidate.isEmpty()) null else openRouterModelProblem(candidate)
                }
            },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            textStyle = WaifuType.Body,
            label = { Text("openrouter_model_override") },
            placeholder = { Text(DEFAULT_OPENROUTER_FREE_MODEL, style = WaifuType.Body) },
            keyboardOptions = KeyboardOptions(
                autoCorrectEnabled = false,
                keyboardType = KeyboardType.Uri,
                imeAction = ImeAction.Done,
            ),
            isError = error != null,
            supportingText = error?.let { msg -> { Text(msg) } },
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Button(
                onClick = ::save,
                enabled = isDirty,
                modifier = Modifier.heightIn(min = MinTouchTarget),
            ) { Text("Save Model", maxLines = 1, softWrap = false) }
            OutlinedButton(
                onClick = {
                    draft = ""
                    error = null
                    onSettingsChange { it.copy(openRouterModelOverride = "") }
                },
                enabled = settings.openRouterModelOverride.isNotEmpty() || draft.isNotEmpty(),
                modifier = Modifier.heightIn(min = MinTouchTarget),
            ) { Text("Reset Default", maxLines = 1, softWrap = false) }
        }
    }
}

private fun openRouterModelProblem(value: String): String? {
    if (value.any { it.isWhitespace() }) return "Remove spaces or line breaks from the model ID."
    return validateModelId(AiProvider.OPENROUTER, value)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TursoSyncSection(
    secretStatuses: Map<SecretId, SecretStatus>,
    secretStore: SecretStore,
    tursoConfigured: Boolean,
    pendingSyncCount: Int,
    syncState: SyncUiState,
    onError: (String?) -> Unit,
    onTest: () -> Unit,
    onSyncNow: () -> Unit,
    onFullPull: () -> Unit,
) {
    val isBusy = syncState.phase == SyncPhase.SYNCING || syncState.phase == SyncPhase.TESTING
    val statusLabel: String
    val statusTone: ChipTone
    when {
        syncState.phase == SyncPhase.SYNCING -> {
            statusLabel = "SYNCING"
            statusTone = ChipTone.WARNING
        }
        syncState.phase == SyncPhase.TESTING -> {
            statusLabel = "TESTING"
            statusTone = ChipTone.WARNING
        }
        !tursoConfigured -> {
            statusLabel = "NOT CONFIGURED"
            statusTone = ChipTone.NEUTRAL
        }
        syncState.phase == SyncPhase.ERROR -> {
            statusLabel = "ERROR"
            statusTone = ChipTone.ERROR
        }
        syncState.lastSyncAt != null -> {
            statusLabel = if (pendingSyncCount == 0) "SYNCED" else "READY"
            statusTone = if (pendingSyncCount == 0) ChipTone.SUCCESS else ChipTone.PERSONA
        }
        else -> {
            statusLabel = "READY"
            statusTone = ChipTone.PERSONA
        }
    }

    GlassPanel(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text(
            text = "HTTPS libSQL pipeline (/v2/pipeline). Local Room stays primary; credentials are stored in " +
                "Android Keystore. Level 0 safety invariants are never overwritten by remote sync.",
            style = WaifuType.Caption,
            color = WaifuPalette.TextSecondary,
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            StatusChip(statusLabel, tone = statusTone)
            StatusChip(
                text = "PENDING: $pendingSyncCount",
                tone = if (pendingSyncCount > 0) ChipTone.WARNING else ChipTone.NEUTRAL,
            )
        }
        syncState.lastSyncAt?.let { lastAt ->
            Text(
                text = "Last sync: $lastAt",
                style = WaifuType.Caption,
                color = WaifuPalette.TextSecondary,
            )
        }
        syncState.lastSummary?.takeIf { it.isNotBlank() }?.let { summary ->
            Text(
                text = summary,
                style = WaifuType.Body,
                color = WaifuPalette.TextPrimary,
            )
        }
        syncState.lastTestResult?.takeIf { it.isNotBlank() }?.let { testOk ->
            Text(
                text = testOk,
                style = WaifuType.Caption,
                color = WaifuPalette.Success,
            )
        }
        syncState.lastError?.takeIf { it.isNotBlank() }?.let { err ->
            Text(
                text = err,
                style = WaifuType.Caption,
                color = WaifuPalette.DangerText,
            )
        }
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Button(
                onClick = onSyncNow,
                enabled = tursoConfigured && !isBusy,
                modifier = Modifier.heightIn(min = MinTouchTarget),
            ) {
                Text(if (syncState.phase == SyncPhase.SYNCING) "Syncing…" else "Sync Now", maxLines = 1, softWrap = false)
            }
            OutlinedButton(
                onClick = onTest,
                enabled = tursoConfigured && !isBusy,
                modifier = Modifier.heightIn(min = MinTouchTarget),
            ) {
                Text("Test Connection", maxLines = 1, softWrap = false)
            }
            OutlinedButton(
                onClick = onFullPull,
                enabled = tursoConfigured && !isBusy,
                modifier = Modifier.heightIn(min = MinTouchTarget),
            ) {
                Text("Full Pull", maxLines = 1, softWrap = false)
            }
        }
        listOf(SecretId.TURSO_DB_URL, SecretId.TURSO_AUTH_TOKEN).forEach { id ->
            SecretField(id, secretStatuses[id], secretStore, onError = onError)
        }
    }
}

/** Lists the failed action, if any, and every stored secret that could not be decrypted. */
@Composable
private fun SecretErrorBanner(
    actionError: String?,
    statuses: Map<SecretId, SecretStatus>,
    onCheckAgain: () -> Unit,
) {
    val unreadable = statuses.entries
        .mapNotNull { (id, status) -> (status as? SecretStatus.Error)?.let { id.label to it.message } }
        .groupBy(keySelector = { it.second }, valueTransform = { it.first })
    if (actionError == null && unreadable.isEmpty()) return

    GlassPanel(
        modifier = Modifier
            .padding(start = 16.dp, end = 16.dp, top = 12.dp)
            .semantics { liveRegion = LiveRegionMode.Polite },
        tint = GlassTint.CRIMSON,
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.ErrorOutline, contentDescription = null, tint = WaifuPalette.DangerText)
            Text("Secure storage problem", style = WaifuType.CardTitle, color = WaifuPalette.DangerText)
        }
        if (actionError != null) Text(actionError, style = WaifuType.Body)
        unreadable.forEach { (message, labels) ->
            Text("${labels.joinToString()}: $message", style = WaifuType.Body)
        }
        TextButton(onClick = onCheckAgain) { Text("Check again") }
    }
}

@Composable
private fun SecretField(
    id: SecretId,
    status: SecretStatus?,
    store: SecretStore,
    onError: (String?) -> Unit,
) {
    val scope = rememberCoroutineScope()
    // Plain remember on purpose: rememberSaveable would write the secret into the saved-state Bundle.
    var text by remember { mutableStateOf("") }
    var revealed by remember { mutableStateOf<String?>(null) } // stored value while it is being shown
    var visible by remember { mutableStateOf(false) }
    var problem by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var confirmClear by remember { mutableStateOf(false) }
    val hasStoredValue = status is SecretStatus.Saved || status is SecretStatus.Error

    fun reset() {
        text = ""
        revealed = null
        visible = false
        problem = null
    }

    fun change(action: suspend () -> SecretResult<Unit>) {
        busy = true
        scope.launch {
            when (val result = action()) {
                is SecretResult.Success -> {
                    reset()
                    onError(null)
                }
                is SecretResult.Failure -> onError("${id.label}: ${result.message}")
            }
            busy = false
        }
    }

    fun save() {
        val value = text.trim()
        problem = secretProblem(id, value)
        if (problem == null) change { store.save(id, value) }
    }

    fun toggleVisibility() {
        when {
            visible -> {
                if (text == revealed) text = "" // drop the decrypted copy as soon as it is hidden
                revealed = null
                visible = false
            }
            text.isEmpty() && status is SecretStatus.Saved -> scope.launch {
                when (val result = store.read(id)) {
                    is SecretResult.Success -> {
                        revealed = result.value
                        text = result.value.orEmpty()
                        visible = true
                    }
                    is SecretResult.Failure -> onError("${id.label}: ${result.message}")
                }
            }
            else -> visible = true
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(id.label, style = WaifuType.CardTitle, modifier = Modifier.weight(1f))
            SecretStatusChip(status)
        }
        OutlinedTextField(
            value = text,
            onValueChange = {
                text = it
                if (problem != null) problem = secretProblem(id, it.trim()) // only nag after a failed save
            },
            modifier = Modifier.fillMaxWidth(),
            enabled = !busy,
            singleLine = true,
            textStyle = WaifuType.Body,
            label = { Text(id.storageKey) },
            placeholder = {
                Text(if (hasStoredValue) "Paste a new value to replace it" else "Paste it here", style = WaifuType.Body)
            },
            visualTransformation = if (visible) VisualTransformation.None else PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(
                autoCorrectEnabled = false,
                keyboardType = KeyboardType.Password, // keeps keyboards from learning or suggesting it
                imeAction = ImeAction.Done,
            ),
            isError = problem != null,
            supportingText = problem?.let { { Text(it) } },
            trailingIcon = {
                IconButton(onClick = ::toggleVisibility) {
                    Icon(
                        imageVector = if (visible) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                        contentDescription = if (visible) "Hide ${id.label}" else "Show ${id.label}",
                    )
                }
            },
        )
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Button(onClick = ::save, enabled = !busy && text.isNotBlank() && text != revealed) { Text("Save") }
            OutlinedButton(
                onClick = { if (hasStoredValue) confirmClear = true else reset() },
                enabled = !busy && (hasStoredValue || text.isNotEmpty()),
            ) { Text("Clear") }
        }
    }

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text("Clear ${id.label}?") },
            text = { Text("The saved value is deleted from this phone and can't be recovered.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmClear = false
                        change { store.clear(id) }
                    },
                ) { Text("Clear", color = WaifuPalette.DangerText) }
            },
            dismissButton = { TextButton(onClick = { confirmClear = false }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun SecretStatusChip(status: SecretStatus?) {
    when (status) {
        null -> StatusChip("CHECKING")
        SecretStatus.NotSet -> StatusChip("NOT SET")
        SecretStatus.Saved -> StatusChip("SAVED", tone = ChipTone.SUCCESS)
        is SecretStatus.Error -> StatusChip("ERROR", tone = ChipTone.ERROR)
    }
}

/** What is wrong with [value], in words the user can act on, or null if it can be saved. */
internal fun secretProblem(id: SecretId, value: String): String? {
    if (value.any { it.isWhitespace() }) return "Remove the space or line break inside this value"
    if (id != SecretId.TURSO_DB_URL) return null
    val scheme = listOf("libsql://", "https://").firstOrNull { value.startsWith(it, ignoreCase = true) }
        ?: return "Start the URL with libsql:// or https://"
    val host = value.drop(scheme.length).takeWhile { it != '/' && it != '?' && it != '#' }
    return if (host.isEmpty()) "Add the database address after $scheme" else null
}

@Composable
private fun PersonaAndVoice(
    settings: AppSettings,
    persona: WaifuPersona,
    sttManager: SttManager,
    ttsManager: TtsManager,
    onPersonaSelected: (WaifuPersona) -> Unit,
    onSettingsChange: ((AppSettings) -> AppSettings) -> Unit,
) {
    GlassPanel(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Column {
            Text("Active persona", style = WaifuType.CardTitle)
            PersonaSwitcher(persona, onPersonaSelected)
        }
        SettingSwitch(
            title = "Persona Lock",
            caption = "The assistant will never switch persona on its own. You still can.",
            checked = settings.personaLocked,
            onCheckedChange = { locked -> onSettingsChange { it.copy(personaLocked = locked) } },
        )
        Column {
            Text("Voice language", style = WaifuType.CardTitle)
            Row(Modifier.selectableGroup(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                VoiceLanguage.entries.forEach { language ->
                    ChoiceChip(
                        label = language.tag,
                        selected = language == settings.voiceLanguage,
                        onClick = { onSettingsChange { it.copy(voiceLanguage = language) } },
                    )
                }
            }
        }
        VoiceEngineStatus(settings.voiceLanguage, sttManager, ttsManager)
        SettingSwitch(
            title = "Auto-speak",
            caption = "Reads new Chat replies aloud while the app is open, if the matching voice is installed.",
            checked = settings.autoSpeak,
            onCheckedChange = { on -> onSettingsChange { it.copy(autoSpeak = on) } },
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Time zone", style = WaifuType.CardTitle)
                Text("Read-only for now", style = WaifuType.Caption, color = WaifuPalette.TextSecondary)
            }
            StatusChip(settings.timezone)
        }
    }
}

/** Real engine state for the selected language. READY only appears after the TTS engine confirmed it. */
@Composable
private fun VoiceEngineStatus(language: VoiceLanguage, sttManager: SttManager, ttsManager: TtsManager) {
    val context = LocalContext.current
    val availability by ttsManager.availability.collectAsStateWithLifecycle()
    var sttAvailable by remember { mutableStateOf<Boolean?>(null) }
    var installError by remember { mutableStateOf<String?>(null) }
    LifecycleResumeEffect(sttManager) {
        sttAvailable = sttManager.isAvailable()
        onPauseOrDispose { }
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Voice engine", style = WaifuType.CardTitle)
        VoiceStatusRow(
            title = "Speech to text",
            detail = when (sttAvailable) {
                null -> "Checking…"
                true -> "A speech service is installed. Whether it understands ${language.tag} only shows when you speak."
                false -> SttManager.UNAVAILABLE_MESSAGE
            },
        ) {
            when (sttAvailable) {
                null -> StatusChip("CHECKING")
                true -> StatusChip("INSTALLED", tone = ChipTone.SUCCESS)
                false -> StatusChip("UNAVAILABLE", tone = ChipTone.ERROR)
            }
        }
        val voice = availability[language] ?: TtsAvailability.Initializing
        VoiceStatusRow(
            title = "Text to speech · ${language.tag}",
            detail = when (voice) {
                TtsAvailability.Initializing -> "Starting the text-to-speech engine…"
                is TtsAvailability.Ready -> "The engine reports a usable ${voice.localeTag} voice."
                is TtsAvailability.MissingVoiceData -> "The engine has no installed ${voice.localeTag} voice."
                is TtsAvailability.Unavailable -> voice.message
            },
        ) {
            when (voice) {
                TtsAvailability.Initializing -> StatusChip("CHECKING")
                is TtsAvailability.Ready -> StatusChip("READY", tone = ChipTone.SUCCESS)
                is TtsAvailability.MissingVoiceData -> StatusChip("MISSING VOICE DATA", tone = ChipTone.WARNING)
                is TtsAvailability.Unavailable -> StatusChip("UNAVAILABLE", tone = ChipTone.ERROR)
            }
        }
        if (voice is TtsAvailability.MissingVoiceData) {
            OutlinedButton(
                onClick = { installError = ttsManager.openVoiceInstaller(context) },
                modifier = Modifier.heightIn(min = MinTouchTarget),
            ) { Text("Install Voice") }
        }
        installError?.let { Text(it, style = WaifuType.Caption, color = WaifuPalette.DangerText) }
    }
}

@Composable
private fun VoiceStatusRow(title: String, detail: String, chip: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(title, style = WaifuType.Body, modifier = Modifier.weight(1f))
            chip()
        }
        Text(detail, style = WaifuType.Caption, color = WaifuPalette.TextSecondary)
    }
}

@Composable
private fun SettingSwitch(title: String, caption: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .toggleable(value = checked, role = Role.Switch, onValueChange = onCheckedChange)
            .heightIn(min = 56.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = WaifuType.CardTitle)
            Text(caption, style = WaifuType.Caption, color = WaifuPalette.TextSecondary)
        }
        Switch(checked = checked, onCheckedChange = null) // the whole row is the switch
    }
}

private class ChecklistItem(val title: String, val steps: String, val why: String)

private val HyperOsItems = listOf(
    ChecklistItem(
        title = "Autostart",
        steps = "App info > Autostart > on",
        why = "Lets reminders come back after a restart.",
    ),
    ChecklistItem(
        title = "Battery Saver: No restrictions",
        steps = "App info > Battery saver > No restrictions",
        why = "Stops HyperOS from freezing the app in the background.",
    ),
    ChecklistItem(
        title = "Recent Apps Lock",
        steps = "Recent apps > long-press this app's card > lock icon",
        why = "Keeps the app running when you clear recent apps.",
    ),
    ChecklistItem(
        title = "Allow restricted settings",
        steps = "App info > top-right menu > Allow restricted settings",
        why = "Android 13+ blocks Accessibility for apps installed from an APK. The menu item only shows up " +
            "after Android has blocked it once.",
    ),
)

@Composable
private fun HyperOsChecklist() {
    Text(
        text = "Reminders and the Floating Orb need the first three. Turn on the orb and choose the default " +
            "assistant in TOOLS. \"Allow restricted settings\" is only for the screen reader in TOOLS. " +
            "The app cannot read these settings, so it shows no status for them. Menu names differ between " +
            "HyperOS versions.",
        style = WaifuType.Caption,
        color = WaifuPalette.TextSecondary,
        modifier = Modifier.padding(horizontal = 4.dp),
    )
    HyperOsItems.forEach { item ->
        GlassPanel(tint = GlassTint.STEEL, verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(item.title, style = WaifuType.CardTitle, modifier = Modifier.weight(1f))
                StatusChip("MANUAL")
            }
            Text(item.steps, style = WaifuType.Body)
            Text(item.why, style = WaifuType.Caption, color = WaifuPalette.TextSecondary)
        }
    }
}
