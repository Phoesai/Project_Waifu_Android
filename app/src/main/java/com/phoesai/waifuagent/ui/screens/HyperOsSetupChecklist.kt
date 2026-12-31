package com.phoesai.waifuagent.ui.screens

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.phoesai.waifuagent.ui.theme.WaifuPalette
import com.phoesai.waifuagent.ui.theme.WaifuPersona
import com.phoesai.waifuagent.ui.theme.WaifuType

/**
 * Single step in the guided HyperOS setup checklist (ported from `My_AI_Waifu`'s `HyperOsSetupChecklist`).
 *
 * Keeps honest status: steps that Android lets the app read show live completion; HyperOS-specific
 * manual toggles remain explicitly marked as unverified (`isCompleted = false`) until opened/checked
 * by the user.
 */
data class HyperOsChecklistStep(
    val id: String,
    val title: String,
    val subtitle: String,
    val isCompleted: Boolean = false,
    val isManualOnly: Boolean = false,
    val requiresUserConfirmation: Boolean = true,
)

/**
 * Builds the default HyperOS checklist steps tailored for Xiaomi devices (e.g. Xiaomi Civi 2).
 */
fun defaultHyperOsChecklistSteps(
    overlayPermissionGranted: Boolean = false,
    accessibilityEnabled: Boolean = false,
): List<HyperOsChecklistStep> = listOf(
    HyperOsChecklistStep(
        id = "overlay",
        title = "Display Over Other Apps",
        subtitle = "Required for the floating HUD orb overlay. Tap to open overlay settings.",
        isCompleted = overlayPermissionGranted,
        isManualOnly = false,
    ),
    HyperOsChecklistStep(
        id = "accessibility",
        title = "Accessibility Service",
        subtitle = "Enable Project Waifu in Installed Services (on-demand read-only screen text).",
        isCompleted = accessibilityEnabled,
        isManualOnly = false,
    ),
    HyperOsChecklistStep(
        id = "autostart",
        title = "Autostart & Battery Saver",
        subtitle = "App info > Autostart > on, and Battery saver > No restrictions.",
        isCompleted = false,
        isManualOnly = true,
    ),
    HyperOsChecklistStep(
        id = "restricted_settings",
        title = "Allow Restricted Settings",
        subtitle = "App info > top-right menu > Allow restricted settings (Android 13+ APK sideload).",
        isCompleted = false,
        isManualOnly = true,
    ),
    HyperOsChecklistStep(
        id = "developer_options",
        title = "Developer Options",
        subtitle = "Settings > About phone > tap OS/MIUI version 7 times to unlock Developer options.",
        isCompleted = false,
        isManualOnly = true,
    ),
    HyperOsChecklistStep(
        id = "usb_wireless_debugging",
        title = "USB / Wireless Debugging",
        subtitle = "Developer options > USB debugging / Wireless debugging for ADB sideload & testing on ${Build.MODEL.ifBlank { "this device" }}.",
        isCompleted = false,
        isManualOnly = true,
    ),
)

/**
 * Opens the most relevant Android / HyperOS settings screen for a checklist step.
 */
fun openHyperOsStepSettings(context: Context, stepId: String) {
    val intent = when (stepId) {
        "overlay" -> Intent(
            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
            Uri.parse("package:${context.packageName}"),
        )
        "accessibility" -> Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
        "autostart", "restricted_settings" -> Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.parse("package:${context.packageName}"),
        )
        "developer_options", "usb_wireless_debugging" -> Intent(
            Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS,
        )
        else -> Intent(Settings.ACTION_SETTINGS)
    }.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    runCatching { context.startActivity(intent) }.onFailure {
        runCatching {
            context.startActivity(
                Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        }
    }
}

/**
 * Compact dark-grid HyperOS Setup Checklist UI (ported from `My_AI_Waifu`).
 */
@Composable
fun HyperOsSetupChecklist(
    steps: List<HyperOsChecklistStep>,
    persona: WaifuPersona,
    onStepClick: (HyperOsChecklistStep) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val requiredSteps = steps.filterNot { it.isManualOnly }
    val manualSteps = steps.filter { it.isManualOnly }
    val completedCount = requiredSteps.count { it.isCompleted }
    val accentColor = persona.primaryAccent
    val highlightColor = persona.secondaryAccent
    val successColor = WaifuPalette.Success

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(persona.bg)
            .border(1.dp, accentColor.copy(alpha = 0.45f), RoundedCornerShape(14.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "HyperOS Setup Checklist",
                style = WaifuType.CardTitle,
                color = Color.White,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text = "$completedCount / ${requiredSteps.size} verified",
                color = if (completedCount == requiredSteps.size && requiredSteps.isNotEmpty()) {
                    successColor
                } else {
                    highlightColor
                },
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
            )
        }

        if (requiredSteps.isNotEmpty()) {
            Text(
                text = "REQUIRED ($completedCount/${requiredSteps.size})",
                color = highlightColor,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.8.sp,
            )
            requiredSteps.forEach { step ->
                HyperOsStepRow(
                    step = step,
                    accentColor = accentColor,
                    highlightColor = highlightColor,
                    successColor = successColor,
                    onClick = {
                        openHyperOsStepSettings(context, step.id)
                        onStepClick(step)
                    },
                )
            }
        }

        if (manualSteps.isNotEmpty()) {
            Text(
                text = "MANUAL GUIDES (${manualSteps.size})",
                color = Color.White.copy(alpha = 0.55f),
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.8.sp,
                modifier = Modifier.padding(top = 4.dp),
            )
            manualSteps.forEach { step ->
                HyperOsStepRow(
                    step = step,
                    accentColor = accentColor,
                    highlightColor = highlightColor,
                    successColor = successColor,
                    onClick = {
                        openHyperOsStepSettings(context, step.id)
                        onStepClick(step)
                    },
                )
            }
        }
    }
}

@Composable
private fun HyperOsStepRow(
    step: HyperOsChecklistStep,
    accentColor: Color,
    highlightColor: Color,
    successColor: Color,
    onClick: () -> Unit,
) {
    val borderColor = when {
        step.isCompleted -> successColor.copy(alpha = 0.55f)
        step.isManualOnly -> accentColor.copy(alpha = 0.20f)
        else -> accentColor.copy(alpha = 0.35f)
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(Color.White.copy(alpha = 0.04f))
            .border(1.dp, borderColor, RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            modifier = Modifier
                .size(18.dp)
                .clip(CircleShape)
                .background(
                    if (step.isCompleted) successColor else Color.Transparent,
                )
                .border(
                    1.5.dp,
                    when {
                        step.isCompleted -> successColor
                        step.isManualOnly -> Color.White.copy(alpha = 0.35f)
                        else -> highlightColor.copy(alpha = 0.7f)
                    },
                    CircleShape,
                ),
        )
        Column(modifier = Modifier.weight(1f)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = step.title,
                    color = Color.White,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                )
                Text(
                    text = when {
                        step.isCompleted -> "ON"
                        step.isManualOnly -> "MANUAL"
                        else -> "TAP TO OPEN"
                    },
                    color = when {
                        step.isCompleted -> successColor
                        step.isManualOnly -> Color.White.copy(alpha = 0.5f)
                        else -> highlightColor
                    },
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }
            Text(
                text = step.subtitle,
                color = Color.White.copy(alpha = 0.7f),
                fontSize = 12.sp,
            )
        }
    }
}
