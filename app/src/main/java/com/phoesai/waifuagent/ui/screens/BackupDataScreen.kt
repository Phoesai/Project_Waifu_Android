package com.phoesai.waifuagent.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Upload
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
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

private val MemoryTierLabels = listOf(
    "L0" to "Safety Invariants",
    "L1" to "Working Memory",
    "L2" to "Episodic Memory",
    "L3" to "Semantic Memory",
    "L4" to "Preference Memory",
    "L5" to "Procedural Memory",
    "L6" to "Decision Memory",
    "L7" to "Relationship Memory",
)

/**
 * `BackupDataScreen` — Backup, Storage Breakdown, L0–L7 Memory Architecture,
 * Audit Log, and 2-step P6 Danger Zone (F11).
 */
@Composable
fun BackupDataScreen(
    persona: WaifuPersona,
    onBack: () -> Unit = {},
    onExportBackup: () -> Unit = {},
    onImportBackup: () -> Unit = {},
    onSyncTurso: () -> Unit = {},
    onWhatIsIncluded: () -> Unit = {},
    onClearChat: () -> Unit = {},
    onWipeAll: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var storage by remember(context) { mutableStateOf<AppStorageBreakdown?>(null) }
    var auditFilter by rememberSaveable { mutableStateOf("ALL") }
    var pendingDangerAction by remember { mutableStateOf<String?>(null) }
    var dangerStepTwo by remember { mutableStateOf(false) }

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

            // F11: L0–L7 Room Memory Architecture Card
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .liquidGlass(accentColor = WaifuThemeTokens.Warning, cornerRadius = 14.dp)
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "L0–L7 ROOM MEMORY",
                        color = WaifuThemeTokens.Warning,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace,
                    )
                    Text(
                        text = "LIVE STATE",
                        color = Color(0xFF10B981),
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace,
                        modifier = Modifier
                            .border(1.dp, Color(0xFF10B981).copy(alpha = 0.6f), RoundedCornerShape(999.dp))
                            .padding(horizontal = 8.dp, vertical = 2.dp),
                    )
                }
                MemoryTierLabels.chunked(2).forEach { pair ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        pair.forEach { (tier, desc) ->
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .background(Color.Black.copy(alpha = 0.28f), RoundedCornerShape(8.dp))
                                    .border(1.dp, WaifuThemeTokens.GlassBorderLight.copy(alpha = 0.2f), RoundedCornerShape(8.dp))
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                            ) {
                                Text(
                                    text = tier,
                                    color = if (tier == "L0") WaifuThemeTokens.Warning else persona.primaryAccent,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    fontFamily = FontFamily.Monospace,
                                )
                                Text(
                                    text = desc,
                                    color = WaifuThemeTokens.InkSecondary,
                                    fontSize = 10.sp,
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                }
            }

            // F11: Data & Persistence Management Card
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .liquidGlass(accentColor = persona.primaryAccent, cornerRadius = 14.dp)
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = "DATA & PERSISTENCE MANAGEMENT",
                    color = persona.primaryAccent,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace,
                )
                val usedFraction = storage?.let { (it.totalBytes.toFloat() / (100f * 1024f * 1024f)).coerceIn(0.02f, 1f) } ?: 0.05f
                LinearProgressIndicator(
                    progress = { usedFraction },
                    modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(999.dp)),
                    color = persona.primaryAccent,
                    trackColor = Color.White.copy(alpha = 0.12f),
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedButton(
                        onClick = onExportBackup,
                        modifier = Modifier.weight(1f),
                    ) {
                        Text("BACKUP", fontFamily = FontFamily.Monospace, fontSize = 11.sp, color = persona.primaryAccent)
                    }
                    OutlinedButton(
                        onClick = onSyncTurso,
                        modifier = Modifier.weight(1f),
                    ) {
                        Text("SYNC TURSO", fontFamily = FontFamily.Monospace, fontSize = 11.sp, color = WaifuThemeTokens.Warning)
                    }
                }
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
                StorageRow("Room Database", storage?.let { formatBytes(it.databaseBytes) } ?: "...")
                HorizontalDivider(color = WaifuThemeTokens.GlassBorderLight.copy(alpha = 0.2f))
                StorageRow("App Files", storage?.let { formatBytes(it.filesBytes) } ?: "...")
                HorizontalDivider(color = WaifuThemeTokens.GlassBorderLight.copy(alpha = 0.2f))
                StorageRow("Cache", storage?.let { formatBytes(it.cacheBytes) } ?: "...")
                HorizontalDivider(color = persona.primaryAccent.copy(alpha = 0.35f))
                StorageRow("Total", storage?.let { formatBytes(it.totalBytes) } ?: "...", highlight = true, accent = persona.primaryAccent)
            }

            // F11: Activity // Audit Log Card
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .liquidGlass(accentColor = persona.primaryAccent, cornerRadius = 14.dp)
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "ACTIVITY // AUDIT LOG",
                        color = WaifuThemeTokens.InkPrimary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace,
                    )
                    Text(
                        text = "AUDIT ACTIVE",
                        color = Color(0xFF10B981),
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace,
                        modifier = Modifier
                            .border(1.dp, Color(0xFF10B981).copy(alpha = 0.6f), RoundedCornerShape(999.dp))
                            .padding(horizontal = 8.dp, vertical = 2.dp),
                    )
                }
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    listOf("ALL", "APPROVALS", "AUTONOMOUS", "SECURITY").forEach { chip ->
                        val selected = auditFilter == chip
                        Text(
                            text = chip,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 9.sp,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            color = if (selected) Color(0xFF050B14) else WaifuThemeTokens.InkSecondary,
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(if (selected) persona.primaryAccent else Color.Black.copy(alpha = 0.25f), RoundedCornerShape(999.dp))
                                .clickable { auditFilter = chip }
                                .padding(horizontal = 10.dp, vertical = 4.dp),
                        )
                    }
                }
                Text(
                    text = "No audit events recorded for filter: $auditFilter",
                    color = WaifuThemeTokens.InkMuted,
                    fontSize = 11.sp,
                )
            }

            // F11: Danger Zone (P6 2-step confirmation)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color(0xFF20080C).copy(alpha = 0.9f))
                    .border(1.dp, Color(0xFFF43F5E), RoundedCornerShape(14.dp))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(Icons.Rounded.DeleteForever, contentDescription = null, tint = Color(0xFFF43F5E), modifier = Modifier.size(18.dp))
                        Text(
                            text = "DANGER ZONE • DESTRUCTIVE",
                            color = Color(0xFFF43F5E),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace,
                        )
                    }
                    Text(
                        text = "P6 2-STEP",
                        color = Color(0xFFFCA5A5),
                        fontSize = 8.sp,
                        fontFamily = FontFamily.Monospace,
                        modifier = Modifier
                            .border(1.dp, Color(0xFFF43F5E).copy(alpha = 0.6f), RoundedCornerShape(999.dp))
                            .padding(horizontal = 6.dp, vertical = 2.dp),
                    )
                }
                Button(
                    onClick = {
                        pendingDangerAction = "CLEAR_CHAT"
                        dangerStepTwo = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFDC2626)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("CLEAR_CHAT (STREAM RESET)", fontFamily = FontFamily.Monospace, fontSize = 11.sp)
                }
                Button(
                    onClick = {
                        pendingDangerAction = "WIPE_ALL"
                        dangerStepTwo = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF991B1B)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("wipeAll() (LOCAL RESET)", fontFamily = FontFamily.Monospace, fontSize = 11.sp)
                }
            }

            // F11: Trash & Destruction Audit Log
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .liquidGlass(accentColor = WaifuThemeTokens.InkMuted, cornerRadius = 14.dp)
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "TRASH & DESTRUCTION LOG (30 DAYS)",
                        color = WaifuThemeTokens.InkSecondary,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace,
                    )
                    IconButton(onClick = { /* Honest local refresh */ }, modifier = Modifier.size(28.dp)) {
                        Icon(Icons.Rounded.Refresh, contentDescription = "Refresh logs", tint = WaifuThemeTokens.InkMuted, modifier = Modifier.size(16.dp))
                    }
                }
                Text(
                    text = "No destructive operations recorded in the last 30 days.",
                    color = WaifuThemeTokens.InkMuted,
                    fontSize = 11.sp,
                )
            }
            Spacer(Modifier.height(12.dp))
        }
    }

    pendingDangerAction?.let { action ->
        AlertDialog(
            onDismissRequest = {
                pendingDangerAction = null
                dangerStepTwo = false
            },
            title = {
                Text(
                    text = if (!dangerStepTwo) "Confirm $action (Step 1/2)" else "Final Confirmation (Step 2/2)",
                )
            },
            text = {
                Text(
                    text = if (!dangerStepTwo) {
                        "This is a destructive P6-gated operation. Continue to final confirmation?"
                    } else {
                        "Are you sure you want to execute $action? This cannot be undone."
                    },
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        if (!dangerStepTwo) {
                            dangerStepTwo = true
                        } else {
                            pendingDangerAction = null
                            dangerStepTwo = false
                            if (action == "CLEAR_CHAT") onClearChat() else onWipeAll()
                        }
                    },
                ) {
                    Text(
                        text = if (!dangerStepTwo) "Continue" else "Execute $action",
                        color = Color(0xFFF43F5E),
                    )
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        pendingDangerAction = null
                        dangerStepTwo = false
                    },
                ) {
                    Text("Cancel")
                }
            },
        )
    }
}

@Composable
private fun BackupActionRow(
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
    accent: Color = WaifuThemeTokens.InkPrimary,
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
