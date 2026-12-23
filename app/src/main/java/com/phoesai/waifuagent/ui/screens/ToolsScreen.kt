package com.phoesai.waifuagent.ui.screens

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Sms
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationManagerCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.phoesai.waifuagent.assist.AssistActivity
import com.phoesai.waifuagent.assist.AssistantRoleHelper
import com.phoesai.waifuagent.assist.DefaultAssistantStatus
import com.phoesai.waifuagent.service.FloatingOrbService
import com.phoesai.waifuagent.service.OrbState
import com.phoesai.waifuagent.ui.notificationSettingsIntent
import com.phoesai.waifuagent.ui.openScreen
import com.phoesai.waifuagent.ui.overlaySettingsIntent
import com.phoesai.waifuagent.ui.theme.ChipTone
import com.phoesai.waifuagent.ui.theme.GlassPanel
import com.phoesai.waifuagent.ui.theme.GlassTint
import com.phoesai.waifuagent.ui.theme.LocalWaifuColors
import com.phoesai.waifuagent.ui.theme.MinTouchTarget
import com.phoesai.waifuagent.ui.theme.ScreenColumn
import com.phoesai.waifuagent.ui.theme.SectionTitle
import com.phoesai.waifuagent.ui.theme.StatusChip
import com.phoesai.waifuagent.ui.theme.WaifuPalette
import com.phoesai.waifuagent.ui.theme.WaifuType
import com.phoesai.waifuagent.ui.theme.withBurmeseLineHeight

/** Not a public constant in the Android SDK. */
private const val VOICE_ASSIST_ACTION = "android.intent.action.VOICE_ASSIST"

@Composable
fun ToolsScreen(modifier: Modifier = Modifier) {
    ScreenColumn(modifier) {
        SectionTitle("FLOATING HUD ORB")
        FloatingOrbCard()
        SectionTitle("DEFAULT DIGITAL ASSISTANT")
        DefaultAssistantCard()
        SectionTitle("SHORTCUTS")
        WebSearchCard()
        GlassPanel(tint = GlassTint.STEEL, verticalArrangement = Arrangement.spacedBy(14.dp)) {
            PreviewRow(Icons.Rounded.Apps, "App launcher", "Open an app by name. Needs permission to see your installed apps.")
            PreviewRow(Icons.Rounded.Sms, "Call / SMS draft", "Prepared for you, never sent without your approval.")
            PreviewRow(Icons.Rounded.Link, "Summarize a link", "Short summary of a web page.")
            StatusChip("Comes in P1-7", tone = ChipTone.WARNING)
        }
        SectionTitle("ACTION AUDIT (PREVIEW)")
        GlassPanel(tint = GlassTint.STEEL) {
            Text("No actions recorded", style = WaifuType.CardTitle)
            Text(
                text = "Sending messages, changing device settings and bulk deletes will always ask you first. " +
                    "Each request and its real result will be listed here.",
                style = WaifuType.Body,
                color = WaifuPalette.TextSecondary,
            )
            StatusChip("Comes in P1-7", tone = ChipTone.WARNING)
        }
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ChipRow(content: @Composable () -> Unit) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) { content() }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ButtonRow(content: @Composable () -> Unit) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) { content() }
}

@Composable
private fun ToolButton(label: String, isPrimary: Boolean = false, enabled: Boolean = true, onClick: () -> Unit) {
    val modifier = Modifier.heightIn(min = MinTouchTarget)
    if (isPrimary) {
        Button(onClick = onClick, modifier = modifier, enabled = enabled) { Text(label, maxLines = 1) }
    } else {
        OutlinedButton(onClick = onClick, modifier = modifier, enabled = enabled) { Text(label, maxLines = 1) }
    }
}

@Composable
private fun Caption(text: String, color: Color = WaifuPalette.TextSecondary) {
    Text(text, style = WaifuType.Caption, color = color)
}

@Composable
private fun PreviewRow(icon: ImageVector, name: String, description: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, contentDescription = null, tint = LocalWaifuColors.current.primary, modifier = Modifier.size(22.dp))
        Column {
            Text(name, style = WaifuType.Body)
            Text(description, style = WaifuType.Caption, color = WaifuPalette.TextSecondary)
        }
    }
}
