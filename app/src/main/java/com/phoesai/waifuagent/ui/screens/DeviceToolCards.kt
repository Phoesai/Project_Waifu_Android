package com.phoesai.waifuagent.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.phoesai.waifuagent.accessibility.AccessibilityState
import com.phoesai.waifuagent.accessibility.ScreenReadResult
import com.phoesai.waifuagent.accessibility.WaifuAccessibilityService
import com.phoesai.waifuagent.data.proposals.WaifuTool
import com.phoesai.waifuagent.data.safety.SafetyPolicy
import com.phoesai.waifuagent.data.tools.LaunchableApp
import com.phoesai.waifuagent.data.tools.LinkFetchResult
import com.phoesai.waifuagent.data.tools.LinkFetcher
import com.phoesai.waifuagent.data.tools.MAX_SMS_CHARS
import com.phoesai.waifuagent.data.tools.ToolPayload
import com.phoesai.waifuagent.data.tools.WebPageContent
import com.phoesai.waifuagent.data.tools.loadLaunchableApps
import com.phoesai.waifuagent.data.tools.sanitizePhoneNumber
import com.phoesai.waifuagent.ui.accessibilitySettingsIntent
import com.phoesai.waifuagent.ui.appDetailsIntent
import com.phoesai.waifuagent.ui.openScreen
import com.phoesai.waifuagent.ui.theme.ChipTone
import com.phoesai.waifuagent.ui.theme.GlassPanel
import com.phoesai.waifuagent.ui.theme.StatusChip
import com.phoesai.waifuagent.ui.theme.WaifuPalette
import com.phoesai.waifuagent.ui.theme.WaifuType
import com.phoesai.waifuagent.ui.theme.withBurmeseLineHeight
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** Hands a request to the approval gate. */
fun interface ToolRequester {
    fun request(tool: WaifuTool, title: String, description: String, payload: String)
}

private const val APP_LIST_LIMIT = 8

@Composable
fun AccessibilityCard(requester: ToolRequester, onSendToChat: (ScreenReadResult.Success) -> Unit) {
    val context = LocalContext.current
    val state by AccessibilityState.state.collectAsStateWithLifecycle()
    var isEnabled by remember { mutableStateOf(WaifuAccessibilityService.isServiceEnabledInSettings(context)) }
    var screenError by remember { mutableStateOf<String?>(null) }
    LifecycleResumeEffect(Unit) {
        isEnabled = WaifuAccessibilityService.isServiceEnabledInSettings(context)
        onPauseOrDispose { }
    }

    GlassPanel {
        ChipRow {
            when {
                state.isConnected -> StatusChip("CONNECTED", tone = ChipTone.SUCCESS)
                isEnabled -> StatusChip("ENABLED (BINDING)", tone = ChipTone.WARNING)
                else -> StatusChip("DISABLED")
            }
            if (state.isReadPending) StatusChip("READING IN 5 S", tone = ChipTone.WARNING)
        }
        Text(
            text = "Tap Read Screen Once, then switch to the app you want to read. After 5 seconds its visible text " +
                "is read a single time. Nothing is read in the background.",
            style = WaifuType.Body,
            color = WaifuPalette.TextSecondary,
        )
        Caption(
            "Password fields are skipped, and known banking, payment and password apps are refused. The list cannot " +
                "know every such app, and Android does not tell this app when a screen is protected (FLAG_SECURE), " +
                "so do not use this on private screens.",
        )
        (state.lastBlockedReason?.let { "Blocked: $it" } ?: state.lastError ?: screenError)
            ?.let { Caption(it, WaifuPalette.DangerText) }
        ButtonRow {
            if (state.isConnected) {
                ToolButton("Read Screen Once", isPrimary = true, enabled = !state.isReadPending) {
                    requester.request(
                        tool = WaifuTool.READ_SCREEN,
                        title = "Read screen once",
                        description = "Reads the visible text of the app you switch to, one time, after 5 seconds.",
                        payload = "{}",
                    )
                }
            }
            ToolButton("Accessibility Settings", isPrimary = !state.isConnected) {
                screenError = context.openScreen(accessibilitySettingsIntent())
            }
        }
        state.lastRead?.let { read ->
            Text("Text from ${read.appLabel}", style = WaifuType.CardTitle.withBurmeseLineHeight(read.appLabel))
            Text(
                text = read.rawText,
                style = WaifuType.Caption.withBurmeseLineHeight(read.rawText),
                maxLines = 8,
                overflow = TextOverflow.Ellipsis,
            )
            Caption(
                buildString {
                    append("${read.rawText.length} characters")
                    if (read.isTruncated) append(", cut off at the limit")
                    if (read.hiddenPasswordFields > 0) append(", ${read.hiddenPasswordFields} password field(s) hidden")
                    append(". Kept in memory only.")
                },
            )
            ButtonRow {
                ToolButton("Send to Chat", isPrimary = true) {
                    onSendToChat(read)
                    AccessibilityState.clearLastRead()
                }
                ToolButton("Discard", onClick = AccessibilityState::clearLastRead)
            }
        }
        if (!state.isConnected) {
            Caption(
                "Xiaomi / HyperOS: if the switch is greyed out or says \"Restricted setting\", open App info > " +
                    "top-right menu > Allow restricted settings, then try again.",
            )
            ToolButton("App Info") { screenError = context.openScreen(context.appDetailsIntent()) }
        }
    }
}

@Composable
fun AppLauncherCard(policy: SafetyPolicy, requester: ToolRequester) {
    val context = LocalContext.current
    var query by rememberSaveable { mutableStateOf("") }
    var refresh by remember { mutableIntStateOf(0) } // apps may have been installed or removed meanwhile
    LifecycleResumeEffect(Unit) {
        refresh++
        onPauseOrDispose { }
    }
    val apps by produceState<List<LaunchableApp>?>(initialValue = null, policy, refresh) {
        value = loadLaunchableApps(context.applicationContext, policy)
    }

    GlassPanel {
        Text("App launcher", style = WaifuType.CardTitle)
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            placeholder = { Text("Search your apps", style = WaifuType.Body, color = WaifuPalette.TextSecondary) },
            textStyle = WaifuType.Body.withBurmeseLineHeight(query),
        )
        val all = apps
        if (all == null) {
            Caption("Loading apps…")
            return@GlassPanel
        }
        val text = query.trim()
        val matches = all.filter { it.label.contains(text, ignoreCase = true) || it.packageName.contains(text, ignoreCase = true) }
        if (matches.isEmpty()) Caption(if (all.isEmpty()) "Android listed no apps." else "No app matches.")
        matches.take(APP_LIST_LIMIT).forEach { app ->
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = app.label,
                    style = WaifuType.Body.withBurmeseLineHeight(app.label),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (app.isBlocked) {
                    StatusChip("BLOCKED", tone = ChipTone.ERROR)
                } else {
                    ToolButton("Open") {
                        requester.request(
                            tool = WaifuTool.OPEN_APP,
                            title = "Open ${app.label}",
                            description = "Opens the app. Project Waifu does nothing inside it.",
                            payload = ToolPayload.openApp(app.packageName, app.label),
                        )
                    }
                }
            }
        }
        if (matches.size > APP_LIST_LIMIT) Caption("Showing $APP_LIST_LIMIT of ${matches.size}. Type to narrow the list.")
        Caption("Every launch is recorded in the Action Audit.")
    }
}

@Composable
fun CallSmsCard(requester: ToolRequester) {
    var number by rememberSaveable { mutableStateOf("") }
    var message by rememberSaveable { mutableStateOf("") }
    val cleanNumber = sanitizePhoneNumber(number)

    GlassPanel {
        Text("Call / SMS draft", style = WaifuType.CardTitle)
        OutlinedTextField(
            value = number,
            onValueChange = { number = it.take(40) },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            label = { Text("Phone number") },
            isError = number.isNotBlank() && cleanNumber == null,
            textStyle = WaifuType.Body.withBurmeseLineHeight(number),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
        )
        if (number.isNotBlank() && cleanNumber == null) {
            Caption("Use 3 to 15 digits, with an optional + in front. Codes with * or # are not allowed.", WaifuPalette.DangerText)
        }
        OutlinedTextField(
            value = message,
            onValueChange = { message = it.take(MAX_SMS_CHARS) },
            modifier = Modifier.fillMaxWidth(),
            maxLines = 5,
            label = { Text("SMS text") },
            textStyle = WaifuType.Body.withBurmeseLineHeight(message),
        )
        ButtonRow {
            ToolButton("Prepare Call Draft", isPrimary = true, enabled = cleanNumber != null) {
                requester.request(
                    tool = WaifuTool.DRAFT_CALL,
                    title = "Call $cleanNumber",
                    description = "Opens the phone app with this number. Master must tap Call there.",
                    payload = ToolPayload.call(cleanNumber.orEmpty()),
                )
            }
            ToolButton("Prepare SMS Draft", isPrimary = true, enabled = cleanNumber != null && message.isNotBlank()) {
                requester.request(
                    tool = WaifuTool.DRAFT_SMS,
                    title = "SMS to $cleanNumber",
                    description = "Opens the SMS app with this draft. Master must tap Send there.",
                    payload = ToolPayload.sms(cleanNumber.orEmpty(), message.trim()),
                )
            }
        }
        Caption(
            "Always requires Master confirmation and only opens a draft — never places calls or sends SMS automatically.",
        )
        Caption("The number and text are kept in the Action Audit, and go to your Turso database if you use sync.")
    }
}

@Composable
fun SummarizeLinkCard(
    isChatBusy: Boolean,
    onSummarizePage: (WebPageContent) -> Unit,
) {
    val scope = rememberCoroutineScope()
    var urlInput by rememberSaveable { mutableStateOf("") }
    var isFetching by remember { mutableStateOf(false) }
    var fetchError by remember { mutableStateOf<String?>(null) }
    var fetchJob by remember { mutableStateOf<Job?>(null) }
    var requestId by remember { mutableIntStateOf(0) }

    DisposableEffect(Unit) {
        onDispose {
            requestId++
            fetchJob?.cancel()
            fetchJob = null
        }
    }

    fun startFetch() {
        val target = urlInput.trim()
        if (target.isEmpty() || isFetching || isChatBusy) return
        val currentId = ++requestId
        fetchError = null
        isFetching = true
        fetchJob = scope.launch {
            try {
                when (val result = LinkFetcher.fetch(target)) {
                    is LinkFetchResult.Failure -> {
                        if (requestId == currentId) fetchError = result.message
                    }
                    is LinkFetchResult.Success -> {
                        if (requestId == currentId) {
                            urlInput = ""
                            onSummarizePage(result.page)
                        }
                    }
                }
            } finally {
                if (requestId == currentId) {
                    isFetching = false
                    fetchJob = null
                }
            }
        }
    }

    GlassPanel {
        Text("Summarize a link", style = WaifuType.CardTitle)
        OutlinedTextField(
            value = urlInput,
            onValueChange = {
                urlInput = it
                if (fetchError != null) fetchError = null
            },
            modifier = Modifier.fillMaxWidth(),
            enabled = !isFetching,
            singleLine = true,
            placeholder = { Text("https://example.com/article", style = WaifuType.Body, color = WaifuPalette.TextSecondary) },
            textStyle = WaifuType.Body,
            keyboardOptions = KeyboardOptions(
                autoCorrectEnabled = false,
                keyboardType = KeyboardType.Uri,
                imeAction = ImeAction.Go,
            ),
            keyboardActions = KeyboardActions(onGo = { startFetch() }),
        )
        fetchError?.let { Caption(it, WaifuPalette.DangerText) }
        if (isChatBusy && !isFetching) {
            Caption("Finish the active Chat request or persona card first.", WaifuPalette.Warning)
        }
        ButtonRow {
            if (isFetching) {
                ToolButton("Fetching…", isPrimary = true, enabled = false) {}
                ToolButton("Cancel") {
                    requestId++
                    fetchJob?.cancel()
                    fetchJob = null
                    isFetching = false
                }
            } else {
                ToolButton(
                    label = "Summarize",
                    isPrimary = true,
                    enabled = urlInput.isNotBlank() && !isChatBusy,
                    onClick = ::startFetch,
                )
            }
        }
        Caption(
            "Fetches public HTTPS pages (max 512 KB, JS-only sites may have no readable text) and summarizes " +
                "in Chat. Raw page text is wrapped as untrusted data and not saved to Room.",
        )
    }
}
