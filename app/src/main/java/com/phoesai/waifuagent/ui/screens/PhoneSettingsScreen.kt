package com.phoesai.waifuagent.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.phoesai.waifuagent.ui.theme.WaifuGridBackdrop
import com.phoesai.waifuagent.ui.theme.WaifuPersona
import com.phoesai.waifuagent.ui.theme.WaifuThemeTokens
import com.phoesai.waifuagent.ui.theme.liquidGlass

/**
 * Privacy-First Call Settings Toggles (Frontend Backlog — Task F1.9).
 *
 * Uses shared [WaifuGridBackdrop], [WaifuThemeTokens], and [Modifier.liquidGlass].
 */
@Composable
fun PhoneSettingsScreen(
    persona: WaifuPersona,
    callVoiceLabel: String = "Change",
    generateSummariesEnabled: Boolean = false,
    onGenerateSummariesChange: (Boolean) -> Unit = {},
    recordCallsEnabled: Boolean = false,
    onRecordCallsChange: (Boolean) -> Unit = {},
    onBack: () -> Unit = {},
    onCallVoiceClick: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val accent = persona.primaryAccent

    WaifuGridBackdrop(modifier = modifier, primaryGlow = accent) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // Top bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                IconButton(onClick = onBack) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Back",
                        tint = WaifuThemeTokens.InkPrimary,
                    )
                }
                Text(
                    text = "Phone settings",
                    color = WaifuThemeTokens.InkPrimary,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }

            // Call voice selector card
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .liquidGlass(accentColor = accent, cornerRadius = 16.dp)
                    .clickable(onClick = onCallVoiceClick)
                    .padding(horizontal = 14.dp, vertical = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Mic,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(22.dp),
                )
                Text(
                    text = "Call voice",
                    color = WaifuThemeTokens.InkPrimary,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = callVoiceLabel,
                    color = accent,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                Icon(
                    imageVector = Icons.Rounded.ChevronRight,
                    contentDescription = null,
                    tint = WaifuThemeTokens.InkMuted,
                    modifier = Modifier.size(18.dp),
                )
            }

            Spacer(Modifier.height(2.dp))

            // Section: Records
            Text(
                text = "RECORDS",
                color = accent,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace,
                letterSpacing = 1.sp,
                modifier = Modifier.padding(horizontal = 4.dp),
            )

            // Toggle 1: Generate call summaries, tasks and message drafts
            PrivacyToggleCard(
                icon = Icons.Rounded.AutoAwesome,
                title = "Generate call summaries, tasks and message drafts",
                disclosure = "When enabled, the transcript is sent to your selected AI model service " +
                    "for summarization. The original transcript remains encrypted on this device. " +
                    "No transcript is sent while this is off.",
                checked = generateSummariesEnabled,
                onCheckedChange = onGenerateSummariesChange,
                accent = accent,
            )

            // Toggle 2: Record calls on this phone
            PrivacyToggleCard(
                icon = Icons.Rounded.VolumeUp,
                title = "Record calls on this phone",
                disclosure = "Off by default. Records both the other person and the AI during AI calls, " +
                    "stores the audio encrypted on this phone only, and never uploads it. Play or delete " +
                    "a recording from the call's history entry; deleting the call deletes its recording. " +
                    "Many places require telling the other person before recording — make sure you're allowed to.",
                checked = recordCallsEnabled,
                onCheckedChange = onRecordCallsChange,
                accent = accent,
            )
        }
    }
}

@Composable
private fun PrivacyToggleCard(
    icon: ImageVector,
    title: String,
    disclosure: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    accent: Color,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .liquidGlass(accentColor = accent, cornerRadius = 16.dp)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(22.dp),
            )
            Text(
                text = title,
                color = WaifuThemeTokens.InkPrimary,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                lineHeight = 19.sp,
                modifier = Modifier.weight(1f),
            )
            Switch(
                checked = checked,
                onCheckedChange = onCheckedChange,
                colors = SwitchDefaults.colors(
                    checkedThumbColor = Color.Black,
                    checkedTrackColor = accent,
                ),
            )
        }
        Text(
            text = disclosure,
            color = WaifuThemeTokens.InkSecondary,
            fontSize = 12.sp,
            lineHeight = 17.sp,
        )
    }
}
