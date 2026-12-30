package com.phoesai.waifuagent.ui.screens

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationManagerCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.phoesai.waifuagent.accessibility.ScreenReadResult
import com.phoesai.waifuagent.assist.AssistActivity
import com.phoesai.waifuagent.assist.AssistantRoleHelper
import com.phoesai.waifuagent.assist.DefaultAssistantStatus
import com.phoesai.waifuagent.data.db.ActionProposalEntity
import com.phoesai.waifuagent.data.safety.SafetyPolicy
import com.phoesai.waifuagent.data.security.SecretStore
import com.phoesai.waifuagent.data.settings.AppSettings
import com.phoesai.waifuagent.data.tools.LinkSummarizer
import com.phoesai.waifuagent.data.tools.LinkSummary
import com.phoesai.waifuagent.data.tools.LinkSummaryResult
import com.phoesai.waifuagent.service.FloatingOrbService
import com.phoesai.waifuagent.service.OrbState
import com.phoesai.waifuagent.ui.components.MarkdownText
import com.phoesai.waifuagent.ui.notificationSettingsIntent
import com.phoesai.waifuagent.ui.openScreen
import com.phoesai.waifuagent.ui.overlaySettingsIntent
import com.phoesai.waifuagent.ui.theme.ChipTone
import com.phoesai.waifuagent.ui.theme.GlassPanel
import com.phoesai.waifuagent.ui.theme.GlassTint
import com.phoesai.waifuagent.ui.theme.MinTouchTarget
import com.phoesai.waifuagent.ui.theme.ScreenColumn
import com.phoesai.waifuagent.ui.theme.SectionTitle
import com.phoesai.waifuagent.ui.theme.StatusChip
import com.phoesai.waifuagent.ui.theme.WaifuPalette
import com.phoesai.waifuagent.ui.theme.WaifuPersona
import com.phoesai.waifuagent.ui.theme.WaifuType
import com.phoesai.waifuagent.ui.theme.withBurmeseLineHeight
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** Not a public constant in the Android SDK. */
private const val VOICE_ASSIST_ACTION = "android.intent.action.VOICE_ASSIST"

@Composable
fun ToolsScreen(
    policy: SafetyPolicy,
    proposals: List<ActionProposalEntity>?,
    timezone: String,
    secretStore: SecretStore,
    settings: AppSettings,
    persona: WaifuPersona,
    requester: ToolRequester,
    onSendToChat: (ScreenReadResult.Success) -> Unit,
    onOpenControl: () -> Unit,
    onReviewProposal: (ActionProposalEntity) -> Unit,
    onApproveProposal: (ActionProposalEntity) -> Unit,
    onRejectProposal: (ActionProposalEntity) -> Unit,
    modifier: Modifier = Modifier,
) {
    ScreenColumn(modifier) {
        SectionTitle("FLOATING HUD ORB")
        FloatingOrbCard()
        SectionTitle("DEFAULT DIGITAL ASSISTANT")
        DefaultAssistantCard()
        SectionTitle("ACCESSIBILITY SCREEN READER")
        AccessibilityCard(requester, onSendToChat)
        SectionTitle("SHORTCUTS")
        WebSearchCard()
        SummarizeLinkCard(secretStore, settings, persona, onOpenControl)
        AppLauncherCard(policy, requester)
        CallSmsCard(requester)
        SectionTitle("ACTION AUDIT")
        ActionAuditSection(
            proposals = proposals,
            timezone = timezone,
            onReview = onReviewProposal,
            onApprove = onApproveProposal,
            onReject = onRejectProposal,
        )
    }
}

/** Real service, overlay and notification state; the permissions are read again on every resume. */
@Composable
private fun FloatingOrbCard() {
    val context = LocalContext.current
    val orb by OrbState.state.collectAsStateWithLifecycle()
    var canOverlay by remember { mutableStateOf(Settings.canDrawOverlays(context)) }
    var canNotify by remember { mutableStateOf(NotificationManagerCompat.from(context).areNotificationsEnabled()) }
    var screenError by remember { mutableStateOf<String?>(null) }
    LifecycleResumeEffect(Unit) {
        canOverlay = Settings.canDrawOverlays(context)
        canNotify = NotificationManagerCompat.from(context).areNotificationsEnabled()
        onPauseOrDispose { }
    }

    GlassPanel {
        ChipRow {
            StatusChip(
                text = if (orb.isRunning) "RUNNING" else "STOPPED",
                tone = if (orb.isRunning) ChipTone.SUCCESS else ChipTone.NEUTRAL,
            )
            StatusChip(
                text = if (canOverlay) "OVERLAY ALLOWED" else "OVERLAY NEEDED",
                tone = if (canOverlay) ChipTone.SUCCESS else ChipTone.WARNING,
            )
        }
        Text(
            text = "A small orb over other apps, with Chat, Mic, Tasks and Stop. Mic opens the app first: " +
                "nothing listens in the background. The orb never starts by itself.",
            style = WaifuType.Body,
            color = WaifuPalette.TextSecondary,
        )
        if (!canNotify) {
            Caption("Notifications are off, so the orb's notification and its Stop button may not show.", WaifuPalette.Warning)
        }
        (orb.lastError ?: screenError)?.let { Caption(it, WaifuPalette.DangerText) }
        ButtonRow {
            if (orb.isRunning) {
                ToolButton("Stop Orb", isPrimary = true) { FloatingOrbService.stop(context) }
            } else {
                ToolButton("Start Orb", isPrimary = true) { FloatingOrbService.start(context) } // errors go to OrbState
            }
            if (!canOverlay) {
                ToolButton("Grant Overlay") { screenError = context.openScreen(context.overlaySettingsIntent()) }
            }
            if (!canNotify) {
                ToolButton("Notifications") { screenError = context.openScreen(context.notificationSettingsIntent()) }
            }
        }
        Caption(
            "Xiaomi / HyperOS: if the orb's buttons do nothing while another app is open, also allow \"Open new " +
                "windows while running in the background\" in App info > Other permissions.",
        )
    }
}

@Composable
private fun DefaultAssistantCard() {
    val context = LocalContext.current
    var status by remember { mutableStateOf(AssistantRoleHelper.status(context)) }
    var error by remember { mutableStateOf<String?>(null) }
    LifecycleResumeEffect(Unit) {
        status = AssistantRoleHelper.status(context)
        onPauseOrDispose { }
    }

    GlassPanel {
        ChipRow {
            when (status) {
                DefaultAssistantStatus.Default -> StatusChip("DEFAULT", tone = ChipTone.SUCCESS)
                DefaultAssistantStatus.NotDefault -> StatusChip("NOT DEFAULT")
                DefaultAssistantStatus.Unknown -> StatusChip("UNKNOWN", tone = ChipTone.WARNING)
            }
        }
        Text(
            text = "Opens Chat with the microphone on from the phone's assistant gesture or button. " +
                "It never reads your screen.",
            style = WaifuType.Body,
            color = WaifuPalette.TextSecondary,
        )
        if (status == DefaultAssistantStatus.Unknown) {
            Caption("This phone did not say which assistant is selected. Check it in Settings.", WaifuPalette.Warning)
        }
        error?.let { Caption(it, WaifuPalette.DangerText) }
        ButtonRow {
            ToolButton("Choose Digital Assistant", isPrimary = true) {
                error = AssistantRoleHelper.openAssistantSettings(context)
            }
            ToolButton("Test Assist Launch") {
                error = context.openScreen(
                    Intent(context, AssistActivity::class.java).setAction(VOICE_ASSIST_ACTION),
                    notFoundMessage = "Android did not open the assist screen.",
                )
            }
        }
        Caption(
            "Xiaomi / HyperOS: Settings > Apps > Default apps > Assist & voice input > Digital assistant app. " +
                "The test only checks this app, not the phone's gesture or button.",
        )
    }
}

@Composable
private fun WebSearchCard() {
    val context = LocalContext.current
    var query by rememberSaveable { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }

    fun search() {
        val text = query.trim()
        if (text.isEmpty()) return
        // Android 11+ hides browsers from resolveActivity() without a <queries> entry, so it would report
        // "no browser" on phones that have one. Starting the intent gives the real answer.
        val uri = Uri.parse("https://www.google.com/search?q=${Uri.encode(text)}")
        error = context.openScreen(Intent(Intent.ACTION_VIEW, uri), notFoundMessage = "No browser app could open the search.")
    }

    GlassPanel {
        Text("Web search", style = WaifuType.CardTitle)
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            placeholder = { Text("Search Google in your browser", style = WaifuType.Body, color = WaifuPalette.TextSecondary) },
            textStyle = WaifuType.Body.withBurmeseLineHeight(query),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { search() }),
        )
        error?.let { Caption(it, WaifuPalette.DangerText) }
        ToolButton("Search", isPrimary = true, enabled = query.isNotBlank(), onClick = ::search)
    }
}

@Composable
private fun SummarizeLinkCard(
    secretStore: SecretStore,
    settings: AppSettings,
    persona: WaifuPersona,
    onOpenControl: () -> Unit,
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    val summarizer = remember(secretStore) { LinkSummarizer(secretStore) }

    var url by rememberSaveable { mutableStateOf("") }
    var statusText by remember { mutableStateOf<String?>(null) }
    var errorText by remember { mutableStateOf<String?>(null) }
    var missingKeys by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<LinkSummary?>(null) }
    var isBusy by remember { mutableStateOf(false) }
    var activeJob by remember { mutableStateOf<Job?>(null) }
    var activeRequestId by remember { mutableLongStateOf(0L) }

    fun stop() {
        activeRequestId++
        val toCancel = activeJob
        activeJob = null
        isBusy = false
        statusText = null
        toCancel?.cancel()
    }

    fun startSummarize() {
        if (isBusy) return
        val targetUrl = url.trim()
        LinkSummarizer.validateUrlSyntax(targetUrl)?.let { err ->
            errorText = err
            missingKeys = false
            return
        }
        val reqId = ++activeRequestId
        isBusy = true
        errorText = null
        missingKeys = false
        statusText = "Checking link…"
        result = null

        activeJob = scope.launch {
            try {
                when (
                    val outcome = summarizer.summarize(
                        rawUrl = targetUrl,
                        persona = persona,
                        settings = settings,
                        onStatus = { nextStatus ->
                            if (activeRequestId == reqId) statusText = nextStatus
                        },
                    )
                ) {
                    is LinkSummaryResult.Success -> if (activeRequestId == reqId) {
                        result = outcome.data
                    }
                    is LinkSummaryResult.Failure -> if (activeRequestId == reqId) {
                        errorText = outcome.message
                        missingKeys = outcome.missingAllKeys
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } finally {
                if (activeRequestId == reqId) {
                    isBusy = false
                    statusText = null
                    activeJob = null
                }
            }
        }
    }

    fun openInBrowser() {
        val targetUrl = url.trim()
        val syntaxErr = LinkSummarizer.validateUrlSyntax(targetUrl)
        if (syntaxErr != null) {
            errorText = syntaxErr
            missingKeys = false
            return
        }
        errorText = context.openScreen(
            Intent(Intent.ACTION_VIEW, Uri.parse(targetUrl)),
            notFoundMessage = "No browser app could open this link.",
        )
    }

    GlassPanel(tint = GlassTint.STEEL) {
        Text("Summarize a link", style = WaifuType.CardTitle)
        Caption(
            "Fetches one public https:// page (up to 512 KB, private IPs blocked), wraps its text as untrusted data, " +
                "and summarizes it with your BYOK AI keys.",
        )
        OutlinedTextField(
            value = url,
            onValueChange = {
                url = it
                if (errorText != null) {
                    errorText = null
                    missingKeys = false
                }
            },
            modifier = Modifier.fillMaxWidth(),
            enabled = !isBusy,
            singleLine = true,
            label = { Text("HTTPS URL") },
            placeholder = { Text("https://example.com/article", style = WaifuType.Body, color = WaifuPalette.TextSecondary) },
            textStyle = WaifuType.Body,
            keyboardOptions = KeyboardOptions(
                autoCorrectEnabled = false,
                keyboardType = KeyboardType.Uri,
                imeAction = ImeAction.Done,
            ),
            keyboardActions = KeyboardActions(onDone = { startSummarize() }),
        )
        statusText?.let { Caption(it, WaifuPalette.Warning) }
        errorText?.let { err ->
            Text(err, style = WaifuType.Caption.withBurmeseLineHeight(err), color = WaifuPalette.DangerText)
            if (missingKeys) {
                TextButton(onClick = onOpenControl, modifier = Modifier.heightIn(min = MinTouchTarget)) {
                    Text("Open Control")
                }
            }
        }
        ButtonRow {
            if (isBusy) {
                ToolButton("Stop", isPrimary = true, onClick = ::stop)
            } else {
                ToolButton("Summarize", isPrimary = true, enabled = url.isNotBlank(), onClick = ::startSummarize)
            }
            ToolButton("Open in Browser", enabled = url.isNotBlank(), onClick = ::openInBrowser)
        }
        result?.let { data ->
            GlassPanel(tint = persona.glass, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = data.pageTitle,
                    style = WaifuType.CardTitle.withBurmeseLineHeight(data.pageTitle),
                )
                ChipRow {
                    StatusChip("${data.provider.displayName} / ${data.model}", tone = ChipTone.PERSONA)
                }
                if (data.fallbackAttempts.isNotEmpty()) {
                    Caption(
                        text = "Fallback used: ${data.fallbackAttempts.joinToString(" · ") { "${it.provider.displayName}: ${it.detail}" }}",
                        color = WaifuPalette.Warning,
                    )
                }
                MarkdownText(markdown = data.summary)
                ButtonRow {
                    ToolButton("Copy Summary") {
                        clipboard.setText(AnnotatedString(data.summary))
                        Toast.makeText(context, "Copied summary", Toast.LENGTH_SHORT).show()
                    }
                    ToolButton("Clear") { result = null }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ChipRow(content: @Composable () -> Unit) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) { content() }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ButtonRow(content: @Composable () -> Unit) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) { content() }
}

@Composable
internal fun ToolButton(label: String, isPrimary: Boolean = false, enabled: Boolean = true, onClick: () -> Unit) {
    val modifier = Modifier.heightIn(min = MinTouchTarget)
    if (isPrimary) {
        Button(onClick = onClick, modifier = modifier, enabled = enabled) { Text(label, maxLines = 1) }
    } else {
        OutlinedButton(onClick = onClick, modifier = modifier, enabled = enabled) { Text(label, maxLines = 1) }
    }
}

@Composable
internal fun Caption(text: String, color: Color = WaifuPalette.TextSecondary) {
    Text(text, style = WaifuType.Caption, color = color)
}
