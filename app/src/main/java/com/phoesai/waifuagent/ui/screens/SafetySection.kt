package com.phoesai.waifuagent.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.phoesai.waifuagent.data.proposals.WaifuTool
import com.phoesai.waifuagent.data.safety.RiskLevel
import com.phoesai.waifuagent.data.safety.SafetyPolicy
import com.phoesai.waifuagent.data.safety.SafetyPolicyRepository
import com.phoesai.waifuagent.ui.components.RiskChip
import com.phoesai.waifuagent.ui.theme.ChoiceChip
import com.phoesai.waifuagent.ui.theme.GlassPanel
import com.phoesai.waifuagent.ui.theme.GlassTint
import com.phoesai.waifuagent.ui.theme.MinTouchTarget
import com.phoesai.waifuagent.ui.theme.WaifuPalette
import com.phoesai.waifuagent.ui.theme.WaifuType

private val RiskLevel.examples: String
    get() = when (this) {
        RiskLevel.P0_READ -> "Read the screen once, when you ask."
        RiskLevel.P1_SAFE_WRITE -> "Safe local writes. No tool uses this yet."
        RiskLevel.P2_USER_SESSION -> "Open an app from the launcher."
        RiskLevel.P3_DATA_MUTATION -> "Change stored data. No tool uses this yet."
        RiskLevel.P4_EXTERNAL_ACTION -> "Prepare a call or an SMS draft."
        RiskLevel.P5_SYSTEM_OPS -> "Change device settings. No tool uses this yet."
        RiskLevel.P6_SOVEREIGN -> "Clear the chat or wipe memories."
    }

@Composable
fun SafetySection(safetyPolicy: SafetyPolicyRepository, requester: ToolRequester) {
    val policy by safetyPolicy.policy.collectAsStateWithLifecycle()
    GlassPanel(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Caption("Applies to the actions in TOOLS and to bulk deletes. ALLOW runs without asking. Every run is in the Action Audit.")
        RiskLevel.entries.forEach { risk ->
            Column {
                RiskChip(risk)
                Caption(risk.examples)
                Row(Modifier.selectableGroup(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    risk.allowedModes.forEach { mode ->
                        ChoiceChip(mode.name, selected = policy.modeFor(risk) == mode, onClick = { safetyPolicy.setMode(risk, mode) })
                    }
                }
                if (risk.alwaysAsks) {
                    Caption(
                        "Mandatory Master confirmation (ALLOW disabled by safety invariant; P6 uses 2-step confirmation)",
                        WaifuPalette.Warning,
                    )
                }
            }
        }
    }
    BlockedAppsCard(policy, safetyPolicy)
    GlassPanel(tint = GlassTint.CRIMSON) {
        Text("Wipe Non-L0 Memories", style = WaifuType.CardTitle)
        Caption("Deletes every memory from L1 to L7. The L0 safety rules are never touched. Asks twice.")
        ToolButton("Wipe Memories") {
            requester.request(
                tool = WaifuTool.WIPE_MEMORIES,
                title = "Wipe all L1–L7 memories",
                description = "Deletes every memory except the L0 safety rules. This cannot be undone.",
                payload = "{}",
            )
        }
    }
}

@Composable
private fun BlockedAppsCard(policy: SafetyPolicy, safetyPolicy: SafetyPolicyRepository) {
    var newPackage by rememberSaveable { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var confirmReset by remember { mutableStateOf(false) }

    GlassPanel {
        Text("Blocked Apps", style = WaifuType.CardTitle)
        Caption(
            "Blocked apps are never read or opened. The protected words below are matched against app names and package " +
                "names. They are a best effort, not a complete list: add any other private app yourself.",
        )
        Text("Protected (always on)", style = WaifuType.Body)
        Caption((SafetyPolicy.PROTECTED_PATTERNS + SafetyPolicy.SYSTEM_PACKAGES).joinToString(" · "))
        Caption("Password fields and Project Waifu itself are never read either.")
        if (policy.userBlockedPackages.isNotEmpty()) Text("Added by you", style = WaifuType.Body)
        policy.userBlockedPackages.sorted().forEach { name ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(name, style = WaifuType.Caption, modifier = Modifier.weight(1f))
                IconButton(onClick = { safetyPolicy.removeBlockedPackage(name) }, modifier = Modifier.size(MinTouchTarget)) {
                    Icon(Icons.Rounded.Close, contentDescription = "Unblock $name", tint = WaifuPalette.TextSecondary)
                }
            }
        }
        OutlinedTextField(
            value = newPackage,
            onValueChange = {
                newPackage = it
                error = null
            },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            label = { Text("Package name") },
            placeholder = { Text("com.example.app", style = WaifuType.Body, color = WaifuPalette.TextSecondary) },
            textStyle = WaifuType.Body,
        )
        error?.let { Caption(it, WaifuPalette.DangerText) }
        ButtonRow {
            ToolButton("Block App", isPrimary = true, enabled = newPackage.isNotBlank()) {
                error = safetyPolicy.addBlockedPackage(newPackage)
                if (error == null) newPackage = ""
            }
            ToolButton("Reset Defaults", enabled = policy.userBlockedPackages.isNotEmpty()) { confirmReset = true }
        }
    }

    if (confirmReset) {
        AlertDialog(
            onDismissRequest = { confirmReset = false },
            title = { Text("Reset blocked apps?") },
            text = { Text("Removes the apps you added. The built-in protection stays on.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmReset = false
                        safetyPolicy.resetBlockedPackages()
                    },
                ) { Text("Reset", color = WaifuPalette.DangerText) }
            },
            dismissButton = { TextButton(onClick = { confirmReset = false }) { Text("Cancel") } },
        )
    }
}
