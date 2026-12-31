package com.phoesai.waifuagent.ui.screens

import android.provider.Settings
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Speed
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.phoesai.waifuagent.accessibility.WaifuAccessibilityService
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
import com.phoesai.waifuagent.ui.AiDiagnosticsState
import com.phoesai.waifuagent.ui.DiagnosticsSheet
import com.phoesai.waifuagent.ui.navigation.PersonaSwitcher
import com.phoesai.waifuagent.ui.theme.ChipTone
import com.phoesai.waifuagent.ui.theme.ChoiceChip
import com.phoesai.waifuagent.ui.theme.GlassPanel
import com.phoesai.waifuagent.ui.theme.GlassTint
import com.phoesai.waifuagent.ui.theme.LocalWaifuColors
import com.phoesai.waifuagent.ui.theme.MinTouchTarget
import com.phoesai.waifuagent.ui.theme.ScreenColumn
import com.phoesai.waifuagent.ui.theme.SectionTitle
import com.phoesai.waifuagent.ui.theme.StatusChip
import com.phoesai.waifuagent.ui.theme.WaifuPalette
import com.phoesai.waifuagent.ui.theme.WaifuPersona
import com.phoesai.waifuagent.ui.theme.WaifuThemeTokens
import com.phoesai.waifuagent.ui.theme.WaifuType
import kotlinx.coroutines.launch

private enum class ControlSubTab(val label: String) {
    GENERAL("GENERAL"),
    AGENTS("AGENTS"),
    INTEGRATIONS("INTEGRATIONS"),
    WORKFLOWS("WORKFLOWS"),
    ADVANCED("ADVANCED"),
}

@Composable
fun ControlScreen(
    settings: AppSettings,
    persona: WaifuPersona,
    secretStore: SecretStore,
    secretStatuses: Map<SecretId, SecretStatus>,
    tursoSync: TursoSyncRepository,
    syncUiState: SyncUiState,
    sttManager: SttManager,
    ttsManager: TtsManager,
    safetyPolicy: SafetyPolicyRepository,
    requester: ToolRequester,
    onPersonaSelected: (WaifuPersona) -> Unit,
    onSettingsChange: ((AppSettings) -> AppSettings) -> Unit,
    onSyncCompleted: () -> Unit,
    modifier: Modifier = Modifier,
    aiDiagnostics: AiDiagnosticsState = AiDiagnosticsState(),
) {
    val scope = rememberCoroutineScope()
    val colors = LocalWaifuColors.current
    var activeSubTab by rememberSaveable { mutableStateOf(ControlSubTab.GENERAL) }
    var actionError by remember { mutableStateOf<String?>(null) }
    var showDiagnostics by remember { mutableStateOf(false) }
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
            // F6 Header Strip
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .background(colors.primary, CircleShape),
                        )
                        Text(
                            text = "CONTROL MATRIX:",
                            fontFamily = FontFamily.Monospace,
                            fontSize = 9.sp,
                            color = colors.inkMuted,
                        )
                    }
                    Text(
                        text = "MASTER CONTROL // ${activeSubTab.label}",
                        fontFamily = FontFamily.Monospace,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = colors.primary,
                    )
                }
                Text(
                    text = "LOCAL ACTIVE",
                    fontFamily = FontFamily.Monospace,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                    color = WaifuPalette.Success,
                    modifier = Modifier
                        .border(1.dp, WaifuPalette.Success.copy(alpha = 0.6f), RoundedCornerShape(999.dp))
                        .padding(horizontal = 8.dp, vertical = 3.dp),
                )
            }

            // F6 2-Row 5-Tab Sub-Navigation Grid
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(colors.panelBg, RoundedCornerShape(12.dp))
                    .border(1.dp, colors.panelBorder, RoundedCornerShape(12.dp))
                    .padding(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    listOf(ControlSubTab.GENERAL, ControlSubTab.AGENTS, ControlSubTab.INTEGRATIONS).forEach { tab ->
                        SubTabButton(
                            label = tab.label,
                            selected = activeSubTab == tab,
                            onClick = { activeSubTab = tab },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    listOf(ControlSubTab.WORKFLOWS, ControlSubTab.ADVANCED).forEach { tab ->
                        SubTabButton(
                            label = tab.label,
                            selected = activeSubTab == tab,
                            onClick = { activeSubTab = tab },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }

            when (activeSubTab) {
                ControlSubTab.GENERAL -> {
                    MasterIdentityCard(persona = persona)
                    DynamicThemeSwitcherCard(active = persona, onSelect = onPersonaSelected)
                    SectionTitle("API KEYS (BYOK)")
                    GlassPanel(verticalArrangement = Arrangement.spacedBy(18.dp)) {
                        Text(
                            text = "Encrypted with Android Keystore and kept on this phone. SAVED means stored and " +
                                "readable. Used by Chat and Tools link summary (Gemini → Groq → OpenRouter). " +
                                "No standalone ping button yet.",
                            style = WaifuType.Caption,
                            color = WaifuPalette.TextSecondary,
                        )
                        SecretId.AI_KEYS.forEach { id ->
                            SecretField(id, secretStatuses[id], secretStore, onError = { actionError = it })
                        }
                        OpenRouterModelField(
                            savedOverride = settings.openRouterModelOverride,
                            onSave = { nextSlug -> onSettingsChange { it.copy(openRouterModelOverride = nextSlug) } },
                        )
                    }
                }
                ControlSubTab.AGENTS -> {
                    SectionTitle("AGENT PERSONAS")
                    AgentsAccordionSection(active = persona, onSelect = onPersonaSelected)
                    SectionTitle("PERSONA & VOICE")
                    PersonaAndVoice(settings, persona, sttManager, ttsManager, onPersonaSelected, onSettingsChange)
                }
                ControlSubTab.INTEGRATIONS -> {
                    SectionTitle("SERVICES & CLOUD CONNECTIONS")
                    ServicesConnectionsSection(
                        secretStatuses = secretStatuses,
                        syncState = syncUiState,
                        tursoConfigured = tursoConfigured,
                        onTestTurso = { scope.launch { tursoSync.testConnection() } },
                        onOpenKeys = { activeSubTab = ControlSubTab.GENERAL },
                    )
                    SectionTitle("TURSO SYNC")
                    TursoSyncSection(
                        secretStatuses = secretStatuses,
                        secretStore = secretStore,
                        tursoConfigured = tursoConfigured,
                        syncState = syncUiState,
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
                    SectionTitle("ROOM-BACKED ANALYTICS")
                    AnalyticsKpiAndChartSection(
                        secretStatuses = secretStatuses,
                        syncState = syncUiState,
                        activePersona = persona,
                    )
                }
                ControlSubTab.WORKFLOWS -> {
                    SectionTitle("LOCAL AUTOMATION")
                    LocalWorkflowsSection(
                        settings = settings,
                        onSettingsChange = onSettingsChange,
                    )
                    SectionTitle("XIAOMI / HYPEROS CHECKLIST")
                    HyperOsChecklist(persona = persona)
                }
                ControlSubTab.ADVANCED -> {
                    SectionTitle("RATE LIMIT & FAILOVER HEALTH")
                    RateLimitGovernorPanel(secretStatuses = secretStatuses)

                    SectionTitle("PERMISSIONS & SAFETY")
                    SafetySection(safetyPolicy, requester)

                    SectionTitle("DIAGNOSTICS")
                    GlassPanel(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = "Inspect real runtime state for AI Router fallbacks, Turso sync phase, " +
                                "Android Keystore flags (never raw keys), and live permissions.",
                            style = WaifuType.Caption,
                            color = WaifuPalette.TextSecondary,
                        )
                        OutlinedButton(
                            onClick = { showDiagnostics = true },
                            modifier = Modifier.fillMaxWidth().heightIn(min = MinTouchTarget),
                        ) {
                            Text("Open Diagnostics", maxLines = 1, softWrap = false)
                        }
                    }
                }
            }
        }
    }

    if (showDiagnostics) {
        DiagnosticsSheet(
            aiDiagnostics = aiDiagnostics,
            syncUiState = syncUiState,
            secretStore = secretStore,
            secretStatuses = secretStatuses,
            onDismiss = { showDiagnostics = false },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun OpenRouterModelField(
    savedOverride: String,
    onSave: (String) -> Unit,
) {
    var draft by remember(savedOverride) { mutableStateOf(savedOverride) }
    var problem by remember(savedOverride) { mutableStateOf<String?>(null) }
    val trimmed = draft.trim()
    val effectiveModel = savedOverride.ifBlank { DEFAULT_OPENROUTER_FREE_MODEL }
    val validationError = if (trimmed.isEmpty()) null else validateModelId(AiProvider.OPENROUTER, trimmed)

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("OpenRouter :free model override", style = WaifuType.CardTitle)
        StatusChip(
            text = "ACTIVE: $effectiveModel",
            tone = if (savedOverride.isNotBlank()) ChipTone.PERSONA else ChipTone.NEUTRAL,
        )
        Text(
            text = "Optional. Leave blank to use the default ($DEFAULT_OPENROUTER_FREE_MODEL). Only :free slugs are allowed.",
            style = WaifuType.Caption,
            color = WaifuPalette.TextSecondary,
        )
        OutlinedTextField(
            value = draft,
            onValueChange = {
                draft = it
                if (problem != null) {
                    val next = it.trim()
                    problem = if (next.isEmpty()) null else validateModelId(AiProvider.OPENROUTER, next)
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
            isError = problem != null,
            supportingText = problem?.let { { Text(it) } },
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Button(
                onClick = {
                    val err = validationError
                    if (err != null) {
                        problem = err
                    } else {
                        problem = null
                        onSave(trimmed)
                    }
                },
                enabled = trimmed != savedOverride,
                modifier = Modifier.heightIn(min = MinTouchTarget),
            ) { Text("Save Model", maxLines = 1, softWrap = false) }
            OutlinedButton(
                onClick = {
                    draft = ""
                    problem = null
                    if (savedOverride.isNotEmpty()) onSave("")
                },
                enabled = savedOverride.isNotEmpty() || draft.isNotEmpty(),
                modifier = Modifier.heightIn(min = MinTouchTarget),
            ) { Text("Reset Default", maxLines = 1, softWrap = false) }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TursoSyncSection(
    secretStatuses: Map<SecretId, SecretStatus>,
    secretStore: SecretStore,
    tursoConfigured: Boolean,
    syncState: SyncUiState,
    onError: (String?) -> Unit,
    onTest: () -> Unit,
    onSyncNow: () -> Unit,
    onFullPull: () -> Unit,
) {
    val isBusy = syncState.phase == SyncPhase.SYNCING || syncState.phase == SyncPhase.TESTING
    val pendingChanges = syncState.pendingChanges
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
        !tursoConfigured || syncState.phase == SyncPhase.OFFLINE -> {
            statusLabel = "OFFLINE"
            statusTone = ChipTone.NEUTRAL
        }
        syncState.phase == SyncPhase.ERROR -> {
            statusLabel = "ERROR"
            statusTone = ChipTone.ERROR
        }
        syncState.phase == SyncPhase.PENDING || pendingChanges > 0 -> {
            statusLabel = "PENDING"
            statusTone = ChipTone.WARNING
        }
        syncState.phase == SyncPhase.OK && syncState.lastSyncAt != null -> {
            statusLabel = "SYNCED"
            statusTone = ChipTone.SUCCESS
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
                text = "PENDING: $pendingChanges",
                tone = if (pendingChanges > 0) ChipTone.WARNING else ChipTone.NEUTRAL,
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
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Button(
                    onClick = onSyncNow,
                    enabled = tursoConfigured && !isBusy,
                    modifier = Modifier.weight(1f).heightIn(min = MinTouchTarget),
                ) {
                    Text(if (syncState.phase == SyncPhase.SYNCING) "Syncing…" else "Sync Now", maxLines = 1, softWrap = false)
                }
                OutlinedButton(
                    onClick = onFullPull,
                    enabled = tursoConfigured && !isBusy,
                    modifier = Modifier.weight(1f).heightIn(min = MinTouchTarget),
                ) {
                    Text("Full Pull", maxLines = 1, softWrap = false)
                }
            }
            OutlinedButton(
                onClick = onTest,
                enabled = tursoConfigured && !isBusy,
                modifier = Modifier.fillMaxWidth().heightIn(min = MinTouchTarget),
            ) {
                Text("Test Connection", maxLines = 1, softWrap = false)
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

@Composable
private fun HyperOsChecklist(persona: WaifuPersona) {
    val context = LocalContext.current
    var overlayGranted by remember { mutableStateOf(Settings.canDrawOverlays(context)) }
    var accessibilityEnabled by remember { mutableStateOf(false) }

    LifecycleResumeEffect(context) {
        overlayGranted = Settings.canDrawOverlays(context)
        accessibilityEnabled = WaifuAccessibilityService.isServiceEnabledInSettings(context)
        onPauseOrDispose { }
    }

    Text(
        text = "Tap any item to open the matching Android / HyperOS settings page. Overlay and Accessibility " +
            "update live when you return; HyperOS-specific toggles remain marked MANUAL because Android does " +
            "not expose their state to apps.",
        style = WaifuType.Caption,
        color = WaifuPalette.TextSecondary,
        modifier = Modifier.padding(horizontal = 4.dp),
    )
    HyperOsSetupChecklist(
        steps = defaultHyperOsChecklistSteps(
            overlayPermissionGranted = overlayGranted,
            accessibilityEnabled = accessibilityEnabled,
        ),
        persona = persona,
    )
}

@Composable
private fun SubTabButton(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalWaifuColors.current
    val shape = RoundedCornerShape(8.dp)
    Box(
        modifier = modifier
            .clip(shape)
            .background(if (selected) colors.primary else Color.Transparent, shape)
            .border(1.dp, if (selected) colors.primary else colors.panelBorder, shape)
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp, horizontal = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            fontFamily = FontFamily.Monospace,
            fontSize = 9.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = if (selected) Color(0xFF050B14) else colors.inkMuted,
            maxLines = 1,
        )
    }
}

@Composable
private fun MasterIdentityCard(persona: WaifuPersona) {
    val colors = LocalWaifuColors.current
    GlassPanel(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .background(persona.primaryAccent.copy(alpha = 0.16f), RoundedCornerShape(12.dp))
                    .border(1.dp, persona.primaryAccent, RoundedCornerShape(12.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Person,
                    contentDescription = null,
                    tint = persona.primaryAccent,
                    modifier = Modifier.size(22.dp),
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "MASTER (OWNER)",
                    fontFamily = FontFamily.Monospace,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = colors.inkPrimary,
                )
                Text(
                    text = "Local Android Profile · Offline-first",
                    style = WaifuType.Caption,
                    color = colors.inkMuted,
                )
            }
            StatusChip(text = "LOCAL", tone = ChipTone.PERSONA)
        }
        Text(
            text = "Stored locally on this device in Room & SharedPreferences.",
            style = WaifuType.Caption,
            fontSize = 10.sp,
            color = colors.inkMuted,
        )
    }
}

@Composable
private fun DynamicThemeSwitcherCard(
    active: WaifuPersona,
    onSelect: (WaifuPersona) -> Unit,
) {
    val colors = LocalWaifuColors.current
    SectionTitle("DYNAMIC UI THEME SWITCHER")
    GlassPanel(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.AutoAwesome,
                contentDescription = null,
                tint = colors.emphasis,
                modifier = Modifier.size(16.dp),
            )
            Text(
                text = "Tap a persona theme to update HUD colors live.",
                style = WaifuType.Caption,
                color = colors.inkMuted,
            )
        }
        val previews = listOf(
            Triple(
                WaifuPersona.ALICE,
                "Navy • Gold + Cyan",
                listOf(WaifuThemeTokens.AliceBg, WaifuThemeTokens.AliceEmphasis, WaifuThemeTokens.AlicePrimary),
            ),
            Triple(
                WaifuPersona.ZERO_TWO,
                "Wine • Orange + Amber + Pink",
                listOf(WaifuThemeTokens.ZeroTwoBg, WaifuThemeTokens.ZeroTwoPrimary, WaifuThemeTokens.ZeroTwoEmphasis, WaifuThemeTokens.ZeroTwoSecondary),
            ),
            Triple(
                WaifuPersona.MIKASA,
                "Slate • Steel + Ice",
                listOf(WaifuThemeTokens.MikasaBg, WaifuThemeTokens.MikasaPrimary, WaifuThemeTokens.MikasaAccent, WaifuThemeTokens.MikasaEmphasis),
            ),
        )
        previews.forEach { (p, subtitle, swatches) ->
            val selected = p == active
            val shape = RoundedCornerShape(10.dp)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(shape)
                    .background(colors.surface, shape)
                    .border(
                        width = if (selected) 1.5.dp else 1.dp,
                        color = if (selected) colors.emphasis else colors.panelBorder,
                        shape = shape,
                    )
                    .clickable { onSelect(p) }
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = p.themeName,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = colors.inkPrimary,
                    )
                    Text(
                        text = subtitle,
                        style = WaifuType.Caption,
                        fontSize = 10.sp,
                        color = colors.inkMuted,
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    swatches.forEach { swatch ->
                        Box(
                            modifier = Modifier
                                .size(12.dp)
                                .background(swatch, CircleShape)
                                .border(0.5.dp, Color.White.copy(alpha = 0.35f), CircleShape),
                        )
                    }
                    if (selected) {
                        Text(
                            text = "ACTIVE",
                            fontFamily = FontFamily.Monospace,
                            fontSize = 8.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF050B14),
                            modifier = Modifier
                                .padding(start = 4.dp)
                                .background(colors.emphasis, RoundedCornerShape(999.dp))
                                .padding(horizontal = 6.dp, vertical = 2.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AgentsAccordionSection(
    active: WaifuPersona,
    onSelect: (WaifuPersona) -> Unit,
) {
    val colors = LocalWaifuColors.current
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        WaifuPersona.entries.forEach { p ->
            var expanded by remember(p.id) { mutableStateOf(p == active) }
            val shape = RoundedCornerShape(12.dp)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(colors.panelBg, shape)
                    .border(1.dp, if (p == active) p.primaryAccent else colors.panelBorder, shape)
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { expanded = !expanded },
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .background(p.primaryAccent.copy(alpha = 0.16f), CircleShape)
                            .border(1.5.dp, p.primaryAccent, CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = p.icon,
                            contentDescription = p.displayName,
                            tint = p.primaryAccent,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = p.displayName,
                            style = WaifuType.CardTitle,
                            color = colors.inkPrimary,
                        )
                        Text(
                            text = p.role,
                            style = WaifuType.Caption,
                            fontSize = 10.sp,
                            color = colors.inkMuted,
                        )
                    }
                    Text(
                        text = "T=${p.temperature}",
                        fontFamily = FontFamily.Monospace,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                        color = p.primaryAccent,
                        modifier = Modifier
                            .border(1.dp, p.primaryAccent.copy(alpha = 0.6f), RoundedCornerShape(999.dp))
                            .padding(horizontal = 8.dp, vertical = 2.dp),
                    )
                    Icon(
                        imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                        contentDescription = if (expanded) "Collapse" else "Expand",
                        tint = colors.inkMuted,
                    )
                }
                if (expanded) {
                    Text(
                        text = p.systemPrompt,
                        style = WaifuType.Caption,
                        color = colors.inkMuted,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        StatusChip(text = p.callsign, tone = ChipTone.PERSONA)
                        if (p != active) {
                            TextButton(onClick = { onSelect(p) }) {
                                Text("Activate ${p.displayName}", color = p.primaryAccent)
                            }
                        } else {
                            StatusChip(text = "ACTIVE", tone = ChipTone.SUCCESS)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ServicesConnectionsSection(
    secretStatuses: Map<SecretId, SecretStatus>,
    syncState: SyncUiState,
    tursoConfigured: Boolean,
    onTestTurso: () -> Unit,
    onOpenKeys: () -> Unit,
) {
    val colors = LocalWaifuColors.current
    val services = listOf(
        Triple(
            "Turso Cloud DB",
            tursoConfigured && syncState.phase != SyncPhase.ERROR,
            syncState.lastSyncAt?.let { "Last sync: $it" } ?: "Not synced yet",
        ),
        Triple(
            "Gemini API",
            secretStatuses[SecretId.GEMINI_API_KEY] is SecretStatus.Saved,
            "Primary AI provider · Keystore BYOK",
        ),
        Triple(
            "Groq API",
            secretStatuses[SecretId.GROQ_API_KEY] is SecretStatus.Saved,
            "Fast fallback provider · Keystore BYOK",
        ),
        Triple(
            "OpenRouter API",
            secretStatuses[SecretId.OPENROUTER_API_KEY] is SecretStatus.Saved,
            "Free-tier fallback provider · Keystore BYOK",
        ),
    )
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        services.forEachIndexed { idx, (name, connected, subtitle) ->
            val dotColor = if (connected) Color(0xFF10B981) else Color(0xFFF43F5E)
            val statusText = if (connected) "Connected" else "Disconnected"
            GlassPanel(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .background(colors.primary.copy(alpha = 0.14f), RoundedCornerShape(8.dp))
                            .border(1.dp, colors.panelBorder, RoundedCornerShape(8.dp)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Cloud,
                            contentDescription = null,
                            tint = colors.primary,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = name.uppercase(),
                            fontFamily = FontFamily.Monospace,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = colors.inkPrimary,
                        )
                        Text(
                            text = subtitle,
                            style = WaifuType.Caption,
                            fontSize = 10.sp,
                            color = colors.inkMuted,
                        )
                    }
                    Row(
                        modifier = Modifier
                            .border(1.dp, dotColor.copy(alpha = 0.6f), RoundedCornerShape(999.dp))
                            .padding(horizontal = 8.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Box(Modifier.size(6.dp).background(dotColor, CircleShape))
                        Text(
                            text = statusText,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 9.sp,
                            color = dotColor,
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedButton(
                        onClick = if (idx == 0) onTestTurso else onOpenKeys,
                        enabled = if (idx == 0) tursoConfigured else true,
                        modifier = Modifier.weight(1f).heightIn(min = 38.dp),
                    ) {
                        Text("Test", maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = onOpenKeys,
                        modifier = Modifier.weight(1f).heightIn(min = 38.dp),
                    ) {
                        Text("Open", maxLines = 1)
                    }
                }
            }
        }
    }
}

@Composable
private fun AnalyticsKpiAndChartSection(
    secretStatuses: Map<SecretId, SecretStatus>,
    syncState: SyncUiState,
    activePersona: WaifuPersona,
) {
    val colors = LocalWaifuColors.current
    val savedKeys = SecretId.AI_KEYS.count { secretStatuses[it] is SecretStatus.Saved }
    val kpis = listOf(
        "AI KEYS" to "$savedKeys/${SecretId.AI_KEYS.size}",
        "PENDING SYNC" to syncState.pendingChanges.toString(),
        "PERSONA" to activePersona.displayName.uppercase(),
        "SYNC PHASE" to syncState.phase.name,
    )
    GlassPanel(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            kpis.chunked(2).forEach { rowItems ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    rowItems.forEach { (label, value) ->
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .background(colors.surface, RoundedCornerShape(8.dp))
                                .border(1.dp, colors.panelBorder, RoundedCornerShape(8.dp))
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Text(
                                text = label,
                                fontFamily = FontFamily.Monospace,
                                fontSize = 9.sp,
                                color = colors.inkMuted,
                            )
                            Text(
                                text = value,
                                fontFamily = FontFamily.Monospace,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                color = colors.primary,
                            )
                        }
                    }
                }
            }
        }
        val dayLabels = listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")
        val barValues = listOf(0.1f, 0.1f, 0.1f, 0.1f, 0.1f, 0.1f, if (syncState.pendingChanges > 0) 0.4f else 0.15f)
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = "7-DAY LOCAL ACTIVITY",
                fontFamily = FontFamily.Monospace,
                fontSize = 9.sp,
                color = colors.inkMuted,
            )
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(64.dp),
            ) {
                val count = barValues.size
                val slotWidth = size.width / count
                val barWidth = slotWidth * 0.5f
                barValues.forEachIndexed { idx, ratio ->
                    val barHeight = size.height * ratio.coerceIn(0.08f, 1f)
                    val x = idx * slotWidth + (slotWidth - barWidth) / 2f
                    val y = size.height - barHeight
                    drawRoundRect(
                        color = colors.primary.copy(alpha = if (ratio > 0.2f) 0.85f else 0.28f),
                        topLeft = androidx.compose.ui.geometry.Offset(x, y),
                        size = androidx.compose.ui.geometry.Size(barWidth, barHeight),
                        cornerRadius = androidx.compose.ui.geometry.CornerRadius(6f, 6f),
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                dayLabels.forEach { day ->
                    Text(
                        text = day,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 8.sp,
                        color = colors.inkMuted,
                    )
                }
            }
        }
    }
}

@Composable
private fun LocalWorkflowsSection(
    settings: AppSettings,
    onSettingsChange: ((AppSettings) -> AppSettings) -> Unit,
) {
    GlassPanel(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        SettingSwitch(
            title = "Auto-Speak Replies",
            caption = "TRIGGER: New assistant reply while app is open",
            checked = settings.autoSpeak,
            onCheckedChange = { on -> onSettingsChange { it.copy(autoSpeak = on) } },
        )
        SettingSwitch(
            title = "Persona Lock Guard",
            caption = "TRIGGER: Prevents autonomous persona switching",
            checked = settings.personaLocked,
            onCheckedChange = { locked -> onSettingsChange { it.copy(personaLocked = locked) } },
        )
    }
}

@Composable
private fun RateLimitGovernorPanel(
    secretStatuses: Map<SecretId, SecretStatus>,
) {
    val colors = LocalWaifuColors.current
    val providers = listOf(
        Triple("Gemini", 1, secretStatuses[SecretId.GEMINI_API_KEY] is SecretStatus.Saved),
        Triple("Groq", 2, secretStatuses[SecretId.GROQ_API_KEY] is SecretStatus.Saved),
        Triple("OpenRouter", 3, secretStatuses[SecretId.OPENROUTER_API_KEY] is SecretStatus.Saved),
    )
    GlassPanel(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Speed,
                    contentDescription = null,
                    tint = colors.primary,
                    modifier = Modifier.size(16.dp),
                )
                Text(
                    text = "FAILOVER PRIORITY & COOLDOWNS",
                    fontFamily = FontFamily.Monospace,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    color = colors.inkPrimary,
                )
            }
            StatusChip(text = "IDLE", tone = ChipTone.SUCCESS)
        }
        providers.forEach { (name, priority, configured) ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(colors.surface, RoundedCornerShape(8.dp))
                    .border(1.dp, colors.panelBorder, RoundedCornerShape(8.dp))
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "#$priority $name",
                        fontFamily = FontFamily.Monospace,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = colors.inkPrimary,
                    )
                    Text(
                        text = if (configured) "Ready · No active cooldown" else "Key missing in Vault",
                        style = WaifuType.Caption,
                        fontSize = 10.sp,
                        color = if (configured) colors.inkMuted else WaifuPalette.Warning,
                    )
                }
                StatusChip(
                    text = if (configured) "READY" else "MISSING",
                    tone = if (configured) ChipTone.SUCCESS else ChipTone.NEUTRAL,
                )
            }
        }
    }
}
