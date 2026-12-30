package com.phoesai.waifuagent.ui.screens

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.DeveloperMode
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
 * `AdvancedSettingsScreen` — Diagnostics, Logs & Experimental Controls (Task F3.5).
 *
 * Uses shared [WaifuGridBackdrop], [WaifuThemeTokens], and [Modifier.liquidGlass].
 */
@Composable
fun AdvancedSettingsScreen(
    persona: WaifuPersona,
    verboseLoggingEnabled: Boolean = false,
    onVerboseLoggingChange: (Boolean) -> Unit = {},
    experimentalFlagsEnabled: Boolean = false,
    onExperimentalFlagsChange: (Boolean) -> Unit = {},
    onBack: () -> Unit = {},
    onViewLogsClick: () -> Unit = {},
    onExportDiagnosticsClick: () -> Unit = {},
    onClearCacheClick: () -> Unit = {},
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
                    text = "Advanced",
                    color = WaifuThemeTokens.InkPrimary,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }

            // Diagnostics & Logs section
            SectionHeader(text = "DIAGNOSTICS & LOGS", accent = accent)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .liquidGlass(accentColor = accent, cornerRadius = 16.dp),
            ) {
                AdvancedToggleRow(
                    icon = Icons.Rounded.BugReport,
                    title = "Verbose debug logging",
                    subtitle = "Writes detailed runtime events locally. Disable after troubleshooting.",
                    checked = verboseLoggingEnabled,
                    onCheckedChange = onVerboseLoggingChange,
                    accent = accent,
                )
                HorizontalDivider(color = WaifuThemeTokens.GlassBorderLight.copy(alpha = 0.25f))
                AdvancedActionRow(
                    icon = Icons.Rounded.Terminal,
                    title = "View runtime logs",
                    subtitle = "Inspect recent local diagnostic entries.",
                    accent = accent,
                    onClick = onViewLogsClick,
                )
                HorizontalDivider(color = WaifuThemeTokens.GlassBorderLight.copy(alpha = 0.25f))
                AdvancedActionRow(
                    icon = Icons.Rounded.Description,
                    title = "Export diagnostic report",
                    subtitle = "Saves a local snapshot without API keys or passwords.",
                    accent = accent,
                    onClick = onExportDiagnosticsClick,
                )
            }

            // Experimental section
            SectionHeader(text = "EXPERIMENTAL", accent = accent)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .liquidGlass(accentColor = accent, cornerRadius = 16.dp),
            ) {
                AdvancedToggleRow(
                    icon = Icons.Rounded.DeveloperMode,
                    title = "Enable preview features",
                    subtitle = "Unlock in-progress UI and agent behaviors before release.",
                    checked = experimentalFlagsEnabled,
                    onCheckedChange = onExperimentalFlagsChange,
                    accent = accent,
                )
            }

            // Maintenance section
            SectionHeader(text = "MAINTENANCE", accent = WaifuThemeTokens.CrimsonPrimary)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .liquidGlass(accentColor = WaifuThemeTokens.CrimsonPrimary, cornerRadius = 16.dp),
            ) {
                AdvancedActionRow(
                    icon = Icons.Rounded.DeleteOutline,
                    title = "Clear temporary cache",
                    subtitle = "Removes cached files only. Your chats and keys stay intact.",
                    accent = WaifuThemeTokens.CrimsonPrimary,
                    onClick = onClearCacheClick,
                )
            }

            Spacer(Modifier.height(6.dp))
        }
    }
}

/**
 * `AboutScreen` — Honest Version, Device Runtime Info & Licenses (Task F3.5).
 *
 * Uses shared [WaifuGridBackdrop], [WaifuThemeTokens], and [Modifier.liquidGlass].
 */
@Composable
fun AboutScreen(
    persona: WaifuPersona,
    appName: String = "Project Waifu",
    versionName: String = "0.1",
    packageName: String = "com.phoesai.waifuagent",
    onBack: () -> Unit = {},
    onLicensesClick: () -> Unit = {},
    onSourceClick: () -> Unit = {},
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
                    text = "About",
                    color = WaifuThemeTokens.InkPrimary,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }

            // Hero app identity card
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .liquidGlass(accentColor = accent, cornerRadius = 16.dp)
                    .padding(vertical = 22.dp, horizontal = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(56.dp)
                        .clip(CircleShape)
                        .background(accent.copy(alpha = 0.16f))
                        .border(1.dp, accent.copy(alpha = 0.6f), CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = persona.displayName.take(1).uppercase(),
                        color = accent,
                        fontSize = 24.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
                Text(
                    text = appName,
                    color = WaifuThemeTokens.InkPrimary,
                    fontSize = 19.sp,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = "Active persona: ${persona.displayName}",
                    color = WaifuThemeTokens.InkSecondary,
                    fontSize = 13.sp,
                )
            }

            // Build & Device info card (honest runtime values)
            SectionHeader(text = "BUILD & DEVICE", accent = accent)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .liquidGlass(accentColor = accent, cornerRadius = 16.dp)
                    .padding(horizontal = 14.dp, vertical = 6.dp),
            ) {
                AboutInfoRow(label = "Version", value = versionName)
                HorizontalDivider(color = WaifuThemeTokens.GlassBorderLight.copy(alpha = 0.2f))
                AboutInfoRow(label = "Package", value = packageName)
                HorizontalDivider(color = WaifuThemeTokens.GlassBorderLight.copy(alpha = 0.2f))
                AboutInfoRow(label = "Android SDK", value = "API ${Build.VERSION.SDK_INT} (${Build.VERSION.RELEASE})")
                HorizontalDivider(color = WaifuThemeTokens.GlassBorderLight.copy(alpha = 0.2f))
                AboutInfoRow(label = "Device", value = "${Build.MANUFACTURER} ${Build.MODEL}")
            }

            // Links & Legal
            SectionHeader(text = "OPEN SOURCE & LEGAL", accent = accent)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .liquidGlass(accentColor = accent, cornerRadius = 16.dp),
            ) {
                AdvancedActionRow(
                    icon = Icons.Rounded.Info,
                    title = "Open-source licenses",
                    subtitle = "Third-party libraries and notices.",
                    accent = accent,
                    onClick = onLicensesClick,
                )
                HorizontalDivider(color = WaifuThemeTokens.GlassBorderLight.copy(alpha = 0.25f))
                AdvancedActionRow(
                    icon = Icons.Rounded.Code,
                    title = "Source repository",
                    subtitle = "Phoesai/Project_Waifu_Android",
                    accent = accent,
                    onClick = onSourceClick,
                )
            }

            Spacer(Modifier.height(6.dp))
        }
    }
}

@Composable
private fun SectionHeader(text: String, accent: Color) {
    Text(
        text = text,
        color = accent,
        fontSize = 11.sp,
        fontWeight = FontWeight.Bold,
        fontFamily = FontFamily.Monospace,
        letterSpacing = 1.sp,
        modifier = Modifier.padding(horizontal = 4.dp),
    )
}

@Composable
private fun AdvancedToggleRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    accent: Color,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = accent,
            modifier = Modifier.size(22.dp),
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = WaifuThemeTokens.InkPrimary,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
            )
            Text(
                text = subtitle,
                color = WaifuThemeTokens.InkSecondary,
                fontSize = 12.sp,
                lineHeight = 16.sp,
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.Black,
                checkedTrackColor = accent,
            ),
        )
    }
}

@Composable
private fun AdvancedActionRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    accent: Color,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = accent,
            modifier = Modifier.size(22.dp),
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = WaifuThemeTokens.InkPrimary,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
            )
            Text(
                text = subtitle,
                color = WaifuThemeTokens.InkSecondary,
                fontSize = 12.sp,
                lineHeight = 16.sp,
            )
        }
        Icon(
            imageVector = Icons.Rounded.ChevronRight,
            contentDescription = null,
            tint = WaifuThemeTokens.InkMuted,
            modifier = Modifier.size(18.dp),
        )
    }
}

@Composable
private fun AboutInfoRow(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            color = WaifuThemeTokens.InkSecondary,
            fontSize = 13.sp,
        )
        Text(
            text = value,
            color = WaifuThemeTokens.InkPrimary,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            fontFamily = FontFamily.Monospace,
        )
    }
}
