package com.phoesai.waifuagent.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Upload
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.phoesai.waifuagent.ui.theme.WaifuGridBackdrop
import com.phoesai.waifuagent.ui.theme.WaifuPersona
import com.phoesai.waifuagent.ui.theme.WaifuThemeTokens
import com.phoesai.waifuagent.ui.theme.liquidGlass
import java.io.File
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Real on-device storage usage measured directly from the app's private directories.
 * Zero fake numbers — never fabricates a sandbox size.
 */
data class AppStorageBreakdown(
    val databaseBytes: Long,
    val filesBytes: Long,
    val cacheBytes: Long,
) {
    val totalBytes: Long get() = databaseBytes + filesBytes + cacheBytes
}

private fun directorySizeBytes(dir: File?): Long {
    if (dir == null || !dir.exists()) return 0L
    return dir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
}

private fun formatBytes(bytes: Long): String = when {
    bytes >= 1024L * 1024L -> String.format(Locale.US, "%.1f MB", bytes / (1024f * 1024f))
    bytes >= 1024L -> String.format(Locale.US, "%.0f KB", bytes / 1024f)
    else -> "$bytes B"
}

/**
 * `BackupDataScreen` — Backup & Data Storage Breakdown UI (Task F3.4).
 *
 * - Actions: `Export backup` (excludes Android Keystore secrets), `Import backup`,
 *   and `What is included`.
 * - Storage: Real measured breakdown (`Room DB`, `App Files`, `Cache`, and `Total`).
 * - Styled with `WaifuGridBackdrop` (persona-tinted dual-scale grid) and `Modifier.liquidGlass(...)`.
 */
@Composable
fun BackupDataScreen(
    persona: WaifuPersona,
    onBack: () -> Unit = {},
    onExportBackup: () -> Unit = {},
    onImportBackup: () -> Unit = {},
    onWhatIsIncluded: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var storage by remember(context) { mutableStateOf<AppStorageBreakdown?>(null) }
    LaunchedEffect(context) {
        storage = withContext(Dispatchers.IO) {
            val dbDir = context.getDatabasePath("waifu.db").parentFile
            AppStorageBreakdown(
                databaseBytes = directorySizeBytes(dbDir),
                filesBytes = directorySizeBytes(context.filesDir),
                cacheBytes = directorySizeBytes(context.cacheDir),
            )
        }
    }

    WaifuGridBackdrop(
        modifier = modifier,
        primaryGlow = persona.primaryAccent,
        secondaryGlow = persona.secondaryAccent,
    ) {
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
                    text = "Backup & Data",
                    color = WaifuThemeTokens.InkPrimary,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }

            // Backup Actions Card
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .liquidGlass(accentColor = persona.primaryAccent, cornerRadius = 14.dp),
            ) {
                BackupActionRow(
                    icon = Icons.Rounded.Upload,
                    title = "Export backup",
                    subtitle = "API keys and credentials stay encrypted in Android Keystore and are never exported.",
                    accent = WaifuThemeTokens.Warning,
                    onClick = onExportBackup,
                )
                HorizontalDivider(color = WaifuThemeTokens.GlassBorderLight.copy(alpha = 0.25f))
                BackupActionRow(
                    icon = Icons.Rounded.Download,
                    title = "Import backup",
                    subtitle = "Restore saved chats, settings, and local data.",
                    accent = persona.primaryAccent,
                    onClick = onImportBackup,
                )
                HorizontalDivider(color = WaifuThemeTokens.GlassBorderLight.copy(alpha = 0.25f))
                BackupActionRow(
                    icon = Icons.Rounded.Info,
                    title = "What is included",
                    subtitle = "View which local tables and preferences are exported.",
                    accent = WaifuThemeTokens.InkSecondary,
                    onClick = onWhatIsIncluded,
                )
            }

            // Honest Keystore reminder note
            Text(
                text = "Backup excludes Android Keystore secrets. API keys and saved channel " +
                    "credentials remain bound to this app installation and must be re-entered after uninstalling.",
                color = WaifuThemeTokens.InkSecondary,
                fontSize = 12.sp,
                lineHeight = 17.sp,
                modifier = Modifier.padding(horizontal = 4.dp),
            )

            Spacer(Modifier.height(2.dp))

            // Storage Breakdown section
            Text(
                text = "STORAGE",
                color = persona.primaryAccent,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace,
                letterSpacing = 1.sp,
                modifier = Modifier.padding(horizontal = 4.dp),
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .liquidGlass(accentColor = persona.secondaryAccent, cornerRadius = 14.dp)
                    .padding(horizontal = 14.dp, vertical = 6.dp),
            ) {
                StorageRow(
                    label = "Room Database",
                    value = storage?.let { formatBytes(it.databaseBytes) } ?: "...",
                )
                HorizontalDivider(color = WaifuThemeTokens.GlassBorderLight.copy(alpha = 0.2f))
                StorageRow(
                    label = "App Files",
                    value = storage?.let { formatBytes(it.filesBytes) } ?: "...",
                )
                HorizontalDivider(color = WaifuThemeTokens.GlassBorderLight.copy(alpha = 0.2f))
                StorageRow(
                    label = "Cache",
                    value = storage?.let { formatBytes(it.cacheBytes) } ?: "...",
                )
                HorizontalDivider(color = persona.primaryAccent.copy(alpha = 0.35f))
                StorageRow(
                    label = "Total",
                    value = storage?.let { formatBytes(it.totalBytes) } ?: "...",
                    highlight = true,
                    accent = persona.primaryAccent,
                )
            }
        }
    }
}

@Composable
private fun BackupActionRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    accent: androidx.compose.ui.graphics.Color,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = accent,
            modifier = Modifier
                .size(34.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(accent.copy(alpha = 0.14f))
                .border(1.dp, accent.copy(alpha = 0.35f), RoundedCornerShape(8.dp))
                .padding(7.dp),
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
        )
    }
}

@Composable
private fun StorageRow(
    label: String,
    value: String,
    highlight: Boolean = false,
    accent: androidx.compose.ui.graphics.Color = WaifuThemeTokens.InkPrimary,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            color = if (highlight) WaifuThemeTokens.InkPrimary else WaifuThemeTokens.InkSecondary,
            fontSize = 13.sp,
            fontWeight = if (highlight) FontWeight.SemiBold else FontWeight.Normal,
        )
        Text(
            text = value,
            color = if (highlight) accent else WaifuThemeTokens.InkPrimary,
            fontSize = 13.sp,
            fontWeight = if (highlight) FontWeight.Bold else FontWeight.Medium,
            fontFamily = FontFamily.Monospace,
        )
    }
}
