package com.phoesai.waifuagent.ui

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.phoesai.waifuagent.accessibility.WaifuAccessibilityService
import com.phoesai.waifuagent.data.ai.ChatMessage
import com.phoesai.waifuagent.data.ai.MessageRole
import com.phoesai.waifuagent.data.reminders.ReminderScheduler
import com.phoesai.waifuagent.data.security.SecretId
import com.phoesai.waifuagent.data.security.SecretStatus
import com.phoesai.waifuagent.data.security.SecretStore
import com.phoesai.waifuagent.data.sync.SyncPhase
import com.phoesai.waifuagent.data.sync.SyncUiState
import com.phoesai.waifuagent.ui.theme.ChipTone
import com.phoesai.waifuagent.ui.theme.GlassPanel
import com.phoesai.waifuagent.ui.theme.GlassTint
import com.phoesai.waifuagent.ui.theme.LocalWaifuColors
import com.phoesai.waifuagent.ui.theme.MinTouchTarget
import com.phoesai.waifuagent.ui.theme.StatusChip
import com.phoesai.waifuagent.ui.theme.WaifuPalette
import com.phoesai.waifuagent.ui.theme.WaifuThemeTokens
import com.phoesai.waifuagent.ui.theme.WaifuType
import com.phoesai.waifuagent.ui.theme.withWaifuBurmeseTypography
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Pure-Kotlin badge tones so diagnostics formatting is unit-testable without Compose/Android. */
enum class DiagnosticsTone { NEUTRAL, PERSONA, SUCCESS, WARNING, ERROR }

data class DiagnosticsBadge(val label: String, val tone: DiagnosticsTone)

enum class AiDiagnosticsStatus { NO_REQUEST, OK, ERROR, MISSING_KEYS }

data class AiDiagnosticsState(
    val status: AiDiagnosticsStatus = AiDiagnosticsStatus.NO_REQUEST,
    val providerName: String? = null,
    val model: String? = null,
    val fallbackNotes: List<String> = emptyList(),
    val lastError: String? = null,
    val timestampMillis: Long? = null,
)

data class TursoDiagnosticsState(
    val phase: SyncPhase = SyncPhase.OFFLINE,
    val isConfigured: Boolean = false,
    val pendingChanges: Int = 0,
    val lastSyncAt: String? = null,
    val lastSummary: String? = null,
    val lastError: String? = null,
)

/**
 * Safe Keystore status record. Intentionally has no field for raw key text, tokens, or prefixes.
 */
data class KeystoreKeyState(
    val secretId: SecretId,
    val label: String,
    val status: SecretStatus?,
)

enum class PermissionCheckState { GRANTED, MISSING, MANUAL, UNAVAILABLE }

data class PermissionCheckItem(
    val id: String,
    val title: String,
    val detail: String,
    val state: PermissionCheckState,
)

/** Immutable, pure-Kotlin snapshot rendered by [DiagnosticsSheet]. */
data class DiagnosticsSnapshot(
    val ai: AiDiagnosticsState,
    val turso: TursoDiagnosticsState,
    val keystoreKeys: List<KeystoreKeyState>,
    val permissions: List<PermissionCheckItem>,
)

private val RedactionPatterns = listOf(
    Regex("AIza[0-9A-Za-z_\\-]{8,}"),
    Regex("gsk_[0-9A-Za-z_\\-]{8,}"),
    Regex("sk-or-[0-9A-Za-z_\\-]{8,}"),
    Regex("sk-[0-9A-Za-z_\\-]{12,}"),
    Regex("(?i)Bearer\\s+[0-9A-Za-z._\\-]{8,}"),
    Regex("(?i)([?&](?:key|token|auth)=)[^&\\s]+"),
)

/**
 * Normalizes and redacts token-like substrings from diagnostic error strings before displaying.
 */
fun sanitizeDiagnosticDetail(raw: String, maxLength: Int = 220): String {
    val collapsed = raw.replace(Regex("\\s+"), " ").trim()
    if (collapsed.isEmpty()) return ""
    var redacted = collapsed
    RedactionPatterns.forEachIndexed { index, regex ->
        redacted = if (index == RedactionPatterns.lastIndex) {
            regex.replace(redacted) { match -> "${match.groupValues[1]}[redacted]" }
        } else {
            regex.replace(redacted, "[redacted]")
        }
    }
    return if (redacted.length > maxLength) redacted.take(maxLength - 1) + "…" else redacted
}

/**
 * Derives honest AI Router / fallback diagnostics from the real in-memory/loaded [messages].
 * Local-device notices (`isLocalNotice = true`) are ignored so they do not mask AI errors/replies.
 */
fun deriveAiDiagnostics(
    messages: List<ChatMessage>,
    missingAllKeys: Boolean = false,
): AiDiagnosticsState {
    val lastAiMessage = messages.lastOrNull { msg ->
        msg.role == MessageRole.ASSISTANT || (msg.role == MessageRole.SYSTEM && !msg.isLocalNotice)
    }

    return when {
        lastAiMessage == null && missingAllKeys -> AiDiagnosticsState(
            status = AiDiagnosticsStatus.MISSING_KEYS,
            lastError = "No AI API keys are saved yet.",
        )
        lastAiMessage == null -> AiDiagnosticsState(status = AiDiagnosticsStatus.NO_REQUEST)
        lastAiMessage.role == MessageRole.ASSISTANT -> AiDiagnosticsState(
            status = AiDiagnosticsStatus.OK,
            providerName = lastAiMessage.providerUsed?.displayName,
            model = lastAiMessage.modelUsed,
            fallbackNotes = lastAiMessage.fallbackNotes.map { sanitizeDiagnosticDetail(it) }
                .filter { it.isNotEmpty() },
            timestampMillis = lastAiMessage.timestampMillis,
        )
        missingAllKeys -> AiDiagnosticsState(
            status = AiDiagnosticsStatus.MISSING_KEYS,
            lastError = sanitizeDiagnosticDetail(lastAiMessage.text),
            timestampMillis = lastAiMessage.timestampMillis,
        )
        else -> AiDiagnosticsState(
            status = AiDiagnosticsStatus.ERROR,
            lastError = sanitizeDiagnosticDetail(lastAiMessage.text),
            timestampMillis = lastAiMessage.timestampMillis,
        )
    }
}

fun formatAiBadge(ai: AiDiagnosticsState): DiagnosticsBadge = when (ai.status) {
    AiDiagnosticsStatus.NO_REQUEST -> DiagnosticsBadge("NO RECENT REQUEST", DiagnosticsTone.NEUTRAL)
    AiDiagnosticsStatus.MISSING_KEYS -> DiagnosticsBadge("KEYS MISSING", DiagnosticsTone.WARNING)
    AiDiagnosticsStatus.ERROR -> DiagnosticsBadge("LAST ERROR", DiagnosticsTone.ERROR)
    AiDiagnosticsStatus.OK -> {
        if (ai.fallbackNotes.isNotEmpty()) {
            DiagnosticsBadge("FALLBACK USED", DiagnosticsTone.WARNING)
        } else {
            DiagnosticsBadge("LAST OK", DiagnosticsTone.SUCCESS)
        }
    }
}

/**
 * Formats Turso sync state honestly. Never reports `"SYNCED"` when unconfigured, offline,
 * testing, syncing, in error, with pending local rows, or before a real sync timestamp exists.
 */
fun formatTursoBadge(turso: TursoDiagnosticsState): DiagnosticsBadge = when {
    turso.phase == SyncPhase.SYNCING -> DiagnosticsBadge("SYNCING", DiagnosticsTone.WARNING)
    turso.phase == SyncPhase.TESTING -> DiagnosticsBadge("TESTING", DiagnosticsTone.WARNING)
    !turso.isConfigured || turso.phase == SyncPhase.OFFLINE ->
        DiagnosticsBadge("OFFLINE", DiagnosticsTone.NEUTRAL)
    turso.phase == SyncPhase.ERROR -> DiagnosticsBadge("ERROR", DiagnosticsTone.ERROR)
    turso.phase == SyncPhase.PENDING || turso.pendingChanges > 0 ->
        DiagnosticsBadge("PENDING", DiagnosticsTone.WARNING)
    turso.phase == SyncPhase.OK && !turso.lastSyncAt.isNullOrBlank() ->
        DiagnosticsBadge("SYNCED", DiagnosticsTone.SUCCESS)
    else -> DiagnosticsBadge("READY", DiagnosticsTone.PERSONA)
}

fun formatKeystoreBadge(status: SecretStatus?): DiagnosticsBadge = when (status) {
    null -> DiagnosticsBadge("CHECKING", DiagnosticsTone.NEUTRAL)
    SecretStatus.NotSet -> DiagnosticsBadge("NOT SET", DiagnosticsTone.NEUTRAL)
    SecretStatus.Saved -> DiagnosticsBadge("SAVED", DiagnosticsTone.SUCCESS)
    is SecretStatus.Error -> DiagnosticsBadge("ERROR", DiagnosticsTone.ERROR)
}

fun formatKeystoreSummary(keys: List<KeystoreKeyState>): String {
    if (keys.isEmpty()) return "No keystore entries inspected yet."
    val saved = keys.count { it.status is SecretStatus.Saved }
    val errors = keys.count { it.status is SecretStatus.Error }
    val checking = keys.count { it.status == null }
    val notSet = keys.count { it.status is SecretStatus.NotSet }
    return buildList {
        add("$saved saved")
        add("$notSet not set")
        if (errors > 0) add("$errors error")
        if (checking > 0) add("$checking checking")
    }.joinToString(" · ")
}

fun formatPermissionBadge(state: PermissionCheckState): DiagnosticsBadge = when (state) {
    PermissionCheckState.GRANTED -> DiagnosticsBadge("ON", DiagnosticsTone.SUCCESS)
    PermissionCheckState.MISSING -> DiagnosticsBadge("OFF", DiagnosticsTone.WARNING)
    PermissionCheckState.MANUAL -> DiagnosticsBadge("MANUAL", DiagnosticsTone.NEUTRAL)
    PermissionCheckState.UNAVAILABLE -> DiagnosticsBadge("UNAVAILABLE", DiagnosticsTone.ERROR)
}

fun formatDiagnosticsHeadline(snapshot: DiagnosticsSnapshot): String {
    val keystoreErrors = snapshot.keystoreKeys.count { it.status is SecretStatus.Error }
    val aiHasIssue = snapshot.ai.status == AiDiagnosticsStatus.ERROR ||
        snapshot.ai.status == AiDiagnosticsStatus.MISSING_KEYS
    val tursoHasIssue = snapshot.turso.phase == SyncPhase.ERROR
    val missingPerms = snapshot.permissions.count { it.state == PermissionCheckState.MISSING }
    val issues = buildList {
        if (aiHasIssue) add("AI")
        if (tursoHasIssue) add("Turso")
        if (keystoreErrors > 0) add("Keystore ($keystoreErrors)")
        if (missingPerms > 0) add("$missingPerms permission(s) off")
    }
    return if (issues.isEmpty()) {
        "No active errors reported. Manual HyperOS toggles remain unverified by Android."
    } else {
        "Attention: ${issues.joinToString(", ")}."
    }
}

fun buildDiagnosticsSnapshot(
    ai: AiDiagnosticsState,
    syncUiState: SyncUiState,
    secretStatuses: Map<SecretId, SecretStatus>,
    permissions: List<PermissionCheckItem>,
): DiagnosticsSnapshot {
    val tursoConfigured = secretStatuses[SecretId.TURSO_DB_URL] is SecretStatus.Saved &&
        secretStatuses[SecretId.TURSO_AUTH_TOKEN] is SecretStatus.Saved
    val keys = SecretId.entries.map { id ->
        KeystoreKeyState(
            secretId = id,
            label = id.label,
            status = secretStatuses[id],
        )
    }
    return DiagnosticsSnapshot(
        ai = ai,
        turso = TursoDiagnosticsState(
            phase = syncUiState.phase,
            isConfigured = tursoConfigured,
            pendingChanges = syncUiState.pendingChanges,
            lastSyncAt = syncUiState.lastSyncAt,
            lastSummary = syncUiState.lastSummary?.let { sanitizeDiagnosticDetail(it) },
            lastError = syncUiState.lastError?.let { sanitizeDiagnosticDetail(it) },
        ),
        keystoreKeys = keys,
        permissions = permissions,
    )
}

/**
 * Reads live Android / HyperOS permission states safely without throwing.
 * Call on [Dispatchers.IO].
 */
private fun readSystemPermissionChecks(context: Context): List<PermissionCheckItem> {
    val overlayState = runCatching {
        if (Settings.canDrawOverlays(context)) PermissionCheckState.GRANTED else PermissionCheckState.MISSING
    }.getOrDefault(PermissionCheckState.UNAVAILABLE)

    val accessibilityState = runCatching {
        if (WaifuAccessibilityService.isServiceEnabledInSettings(context)) {
            PermissionCheckState.GRANTED
        } else {
            PermissionCheckState.MISSING
        }
    }.getOrDefault(PermissionCheckState.UNAVAILABLE)

    val notificationState = runCatching {
        if (ReminderScheduler.canNotify(context)) PermissionCheckState.GRANTED else PermissionCheckState.MISSING
    }.getOrDefault(PermissionCheckState.UNAVAILABLE)

    val micState = runCatching {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED
        ) {
            PermissionCheckState.GRANTED
        } else {
            PermissionCheckState.MISSING
        }
    }.getOrDefault(PermissionCheckState.UNAVAILABLE)

    return listOf(
        PermissionCheckItem(
            id = "overlay",
            title = "Display Over Other Apps",
            detail = "Floating HUD orb overlay permission (live Android check).",
            state = overlayState,
        ),
        PermissionCheckItem(
            id = "accessibility",
            title = "Accessibility Service",
            detail = "Read-only on-demand screen text service in Android Settings.",
            state = accessibilityState,
        ),
        PermissionCheckItem(
            id = "notifications",
            title = "Notifications",
            detail = "Required for reminder alerts.",
            state = notificationState,
        ),
        PermissionCheckItem(
            id = "microphone",
            title = "Microphone (RECORD_AUDIO)",
            detail = "Foreground push-to-talk voice input only.",
            state = micState,
        ),
        PermissionCheckItem(
            id = "autostart",
            title = "HyperOS Autostart & Battery Saver",
            detail = "Android does not expose HyperOS background toggle state to apps.",
            state = PermissionCheckState.MANUAL,
        ),
        PermissionCheckItem(
            id = "restricted_settings",
            title = "Allow Restricted Settings",
            detail = "Manual check for Android 13+ sideloaded APKs.",
            state = PermissionCheckState.MANUAL,
        ),
        PermissionCheckItem(
            id = "developer_options",
            title = "Developer Options",
            detail = "Manual HyperOS check (Settings > About phone).",
            state = PermissionCheckState.MANUAL,
        ),
        PermissionCheckItem(
            id = "usb_wireless_debugging",
            title = "USB / Wireless Debugging",
            detail = "Manual HyperOS check for ADB sideload & testing.",
            state = PermissionCheckState.MANUAL,
        ),
    )
}

private fun DiagnosticsTone.toChipTone(): ChipTone = when (this) {
    DiagnosticsTone.NEUTRAL -> ChipTone.NEUTRAL
    DiagnosticsTone.PERSONA -> ChipTone.PERSONA
    DiagnosticsTone.SUCCESS -> ChipTone.SUCCESS
    DiagnosticsTone.WARNING -> ChipTone.WARNING
    DiagnosticsTone.ERROR -> ChipTone.ERROR
}

/**
 * Modal bottom sheet displaying real runtime diagnostics only:
 * - AI Router / fallback last outcome & error
 * - Turso sync phase, pending queue count, and last error
 * - Android Keystore / [SecretStore] configured flags (never raw secret values or prefixes)
 * - Live Android permission states + honest `MANUAL` HyperOS toggles
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun DiagnosticsSheet(
    aiDiagnostics: AiDiagnosticsState,
    syncUiState: SyncUiState,
    secretStore: SecretStore,
    secretStatuses: Map<SecretId, SecretStatus>,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var refreshTick by remember { mutableIntStateOf(0) }
    var isRefreshing by remember { mutableStateOf(true) }
    var permissions by remember { mutableStateOf<List<PermissionCheckItem>>(emptyList()) }

    LaunchedEffect(refreshTick, context, secretStore) {
        isRefreshing = true
        val loadedPermissions = withContext(Dispatchers.IO) {
            if (refreshTick > 0) {
                secretStore.refresh()
            }
            readSystemPermissionChecks(context)
        }
        permissions = loadedPermissions
        isRefreshing = false
    }

    val snapshot = remember(aiDiagnostics, syncUiState, secretStatuses, permissions) {
        buildDiagnosticsSnapshot(
            ai = aiDiagnostics,
            syncUiState = syncUiState,
            secretStatuses = secretStatuses,
            permissions = permissions,
        )
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = WaifuThemeTokens.MidnightSurface,
        contentColor = WaifuPalette.TextPrimary,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Diagnostics", style = WaifuType.ScreenTitle, color = LocalWaifuColors.current.chipText)
                TextButton(onClick = onDismiss) { Text("Close") }
            }

            Text(
                text = formatDiagnosticsHeadline(snapshot),
                style = WaifuType.Caption,
                color = WaifuPalette.TextSecondary,
            )

            OutlinedButton(
                onClick = { refreshTick++ },
                enabled = !isRefreshing,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = MinTouchTarget),
            ) {
                Text(if (isRefreshing) "Checking…" else "Refresh Diagnostics")
            }

            // 1. AI Router / Fallback
            GlassPanel(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                val badge = formatAiBadge(snapshot.ai)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("AI Router / Fallback", style = WaifuType.CardTitle, modifier = Modifier.weight(1f))
                    StatusChip(badge.label, tone = badge.tone.toChipTone())
                }
                when (snapshot.ai.status) {
                    AiDiagnosticsStatus.NO_REQUEST -> Text(
                        text = "No recent request in this session yet.",
                        style = WaifuType.Caption,
                        color = WaifuPalette.TextSecondary,
                    )
                    AiDiagnosticsStatus.MISSING_KEYS -> Text(
                        text = snapshot.ai.lastError ?: "No AI API keys are saved yet.",
                        style = WaifuType.Caption,
                        color = WaifuPalette.Warning,
                    )
                    AiDiagnosticsStatus.OK -> {
                        val routeLine = listOfNotNull(snapshot.ai.providerName, snapshot.ai.model)
                            .joinToString(" · ")
                            .ifBlank { "Provider completed (no metadata stored)." }
                        Text(routeLine, style = WaifuType.Body)
                        if (snapshot.ai.fallbackNotes.isNotEmpty()) {
                            snapshot.ai.fallbackNotes.forEach { note ->
                                Text(
                                    text = "Fallback: $note",
                                    style = WaifuType.Caption.withWaifuBurmeseTypography(note),
                                    color = WaifuPalette.Warning,
                                )
                            }
                        } else {
                            Text(
                                text = "No fallback errors on the latest reply.",
                                style = WaifuType.Caption,
                                color = WaifuPalette.TextSecondary,
                            )
                        }
                    }
                    AiDiagnosticsStatus.ERROR -> {
                        val errText = snapshot.ai.lastError.orEmpty().ifBlank { "Unknown request error." }
                        Text(
                            text = errText,
                            style = WaifuType.Caption.withWaifuBurmeseTypography(errText),
                            color = WaifuPalette.DangerText,
                        )
                    }
                }
            }

            // 2. Turso Sync
            GlassPanel(tint = GlassTint.STEEL, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                val badge = formatTursoBadge(snapshot.turso)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Turso Sync", style = WaifuType.CardTitle, modifier = Modifier.weight(1f))
                    StatusChip(badge.label, tone = badge.tone.toChipTone())
                }
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    StatusChip(
                        text = "PHASE: ${snapshot.turso.phase.name}",
                        tone = ChipTone.NEUTRAL,
                    )
                    StatusChip(
                        text = "PENDING: ${snapshot.turso.pendingChanges}",
                        tone = if (snapshot.turso.pendingChanges > 0) ChipTone.WARNING else ChipTone.NEUTRAL,
                    )
                }
                Text(
                    text = if (snapshot.turso.isConfigured) {
                        "Credentials: saved & readable in Keystore."
                    } else {
                        "Credentials: not configured (local Room stays primary)."
                    },
                    style = WaifuType.Caption,
                    color = WaifuPalette.TextSecondary,
                )
                snapshot.turso.lastSyncAt?.let { lastAt ->
                    Text("Last sync: $lastAt", style = WaifuType.Caption, color = WaifuPalette.TextSecondary)
                }
                snapshot.turso.lastSummary?.takeIf { it.isNotBlank() }?.let { summary ->
                    Text(summary, style = WaifuType.Body)
                }
                snapshot.turso.lastError?.takeIf { it.isNotBlank() }?.let { err ->
                    Text(
                        text = err,
                        style = WaifuType.Caption.withWaifuBurmeseTypography(err),
                        color = WaifuPalette.DangerText,
                    )
                }
            }

            // 3. Keystore / SecretStore (flags only — never secret text or prefixes)
            GlassPanel(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Keystore / SecretStore", style = WaifuType.CardTitle)
                Text(
                    text = "${formatKeystoreSummary(snapshot.keystoreKeys)}. Values and prefixes are never displayed.",
                    style = WaifuType.Caption,
                    color = WaifuPalette.TextSecondary,
                )
                snapshot.keystoreKeys.forEachIndexed { index, key ->
                    if (index > 0) HorizontalDivider(color = Color.White.copy(alpha = 0.08f))
                    val badge = formatKeystoreBadge(key.status)
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(key.label, style = WaifuType.Body, modifier = Modifier.weight(1f))
                            StatusChip(badge.label, tone = badge.tone.toChipTone())
                        }
                        if (key.status is SecretStatus.Error) {
                            Text(
                                text = sanitizeDiagnosticDetail(key.status.message),
                                style = WaifuType.Caption,
                                color = WaifuPalette.DangerText,
                            )
                        }
                    }
                }
            }

            // 4. HyperOS / Android Permissions
            GlassPanel(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("HyperOS & Android Permissions", style = WaifuType.CardTitle)
                if (snapshot.permissions.isEmpty()) {
                    Text("Checking system permissions…", style = WaifuType.Caption, color = WaifuPalette.TextSecondary)
                } else {
                    snapshot.permissions.forEachIndexed { index, item ->
                        if (index > 0) HorizontalDivider(color = Color.White.copy(alpha = 0.08f))
                        val badge = formatPermissionBadge(item.state)
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(item.title, style = WaifuType.Body, modifier = Modifier.weight(1f))
                                StatusChip(badge.label, tone = badge.tone.toChipTone())
                            }
                            Text(
                                text = item.detail,
                                style = WaifuType.Caption,
                                color = WaifuPalette.TextSecondary,
                            )
                        }
                    }
                }
            }
        }
    }
}
