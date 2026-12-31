package com.phoesai.waifuagent.ui.navigation

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.BatteryStd
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.Sync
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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.phoesai.waifuagent.data.security.SecretId
import com.phoesai.waifuagent.data.security.SecretStatus
import com.phoesai.waifuagent.ui.theme.LocalWaifuColors
import com.phoesai.waifuagent.ui.theme.WaifuPersona
import com.phoesai.waifuagent.ui.theme.WaifuType
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun WaifuHeader(
    tab: AppTab,
    persona: WaifuPersona,
    secretStatuses: Map<SecretId, SecretStatus>,
    onPersonaSelected: (WaifuPersona) -> Unit,
    onMenuClick: (() -> Unit)? = null,
    onVaultClick: (() -> Unit)? = null,
    syncStateLabel: String = "OFFLINE",
    batteryPercent: Int? = null,
    isCharging: Boolean = false,
    voiceStatusLabel: String = "TTS READY",
    activeProviderLabel: String = "GEMINI",
    modifier: Modifier = Modifier,
) {
    val colors = LocalWaifuColors.current
    var clockText by remember { mutableStateOf(formatCurrentTime()) }
    LaunchedEffect(Unit) {
        while (true) {
            clockText = formatCurrentTime()
            delay(1_000L)
        }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .drawBehind {
                drawRect(colors.surface.copy(alpha = 0.85f))
                val line = 1.dp.toPx()
                val y = size.height - line / 2
                drawLine(colors.panelBorder, Offset(0f, y), Offset(size.width, y), line)
            }
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Top))
            .padding(start = 12.dp, end = 12.dp, top = 6.dp, bottom = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        // Row 1: Top status bar
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (onMenuClick != null) {
                IconButton(
                    onClick = onMenuClick,
                    modifier = Modifier.size(30.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Menu,
                        contentDescription = "Open menu",
                        tint = colors.primary,
                        modifier = Modifier.size(18.dp),
                    )
                }
            } else {
                Box(
                    modifier = Modifier
                        .size(22.dp)
                        .background(colors.primary.copy(alpha = 0.16f), RoundedCornerShape(6.dp))
                        .border(1.dp, colors.primary.copy(alpha = 0.6f), RoundedCornerShape(6.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .background(colors.primary, CircleShape),
                    )
                }
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "PROJECT WAIFU //",
                    fontFamily = FontFamily.Monospace,
                    fontSize = 8.sp,
                    fontWeight = FontWeight.Bold,
                    color = colors.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "LIFEOS V1.0",
                    fontFamily = FontFamily.Monospace,
                    fontSize = 8.sp,
                    color = colors.inkMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Box(
                modifier = Modifier
                    .width(1.dp)
                    .height(18.dp)
                    .background(colors.panelBorder),
            )

            Text(
                text = clockText,
                fontFamily = FontFamily.Monospace,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                color = colors.inkPrimary,
                maxLines = 1,
            )

            if (onVaultClick != null) {
                Row(
                    modifier = Modifier
                        .background(colors.panelBg, RoundedCornerShape(6.dp))
                        .border(1.dp, colors.panelBorder, RoundedCornerShape(6.dp))
                        .clickable(onClick = onVaultClick)
                        .padding(horizontal = 6.dp, vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Folder,
                        contentDescription = "Vault",
                        tint = colors.emphasis,
                        modifier = Modifier.size(11.dp),
                    )
                    Text(
                        text = "VAULT",
                        fontFamily = FontFamily.Monospace,
                        fontSize = 8.sp,
                        fontWeight = FontWeight.Bold,
                        color = colors.inkPrimary,
                    )
                }
            }

            // Honest Room/Turso sync indicator
            val syncIcon = when (syncStateLabel.uppercase(Locale.US)) {
                "SYNCED" -> Icons.Rounded.CloudDone
                "SYNCING" -> Icons.Rounded.Sync
                else -> Icons.Rounded.CloudOff
            }
            val syncColor = when (syncStateLabel.uppercase(Locale.US)) {
                "SYNCED" -> colors.primary
                "SYNCING", "PENDING" -> colors.emphasis
                else -> colors.inkMuted
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Icon(
                    imageVector = syncIcon,
                    contentDescription = "Sync state: $syncStateLabel",
                    tint = syncColor,
                    modifier = Modifier.size(12.dp),
                )
                Text(
                    text = syncStateLabel.uppercase(Locale.US),
                    fontFamily = FontFamily.Monospace,
                    fontSize = 8.sp,
                    color = syncColor,
                    maxLines = 1,
                )
            }

            if (batteryPercent != null) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(1.dp),
                ) {
                    Icon(
                        imageVector = if (isCharging) Icons.Rounded.BatteryChargingFull else Icons.Rounded.BatteryStd,
                        contentDescription = "Battery $batteryPercent%",
                        tint = if (isCharging) colors.primary else colors.inkPrimary,
                        modifier = Modifier.size(13.dp),
                    )
                    Text(
                        text = "${batteryPercent.coerceIn(0, 100)}%",
                        fontFamily = FontFamily.Monospace,
                        fontSize = 8.sp,
                        color = colors.inkPrimary,
                        maxLines = 1,
                    )
                }
            }
        }

        // Row 2: Persona Sub-Header & 3-segment Pill Switcher
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .background(persona.primaryAccent.copy(alpha = 0.16f), RoundedCornerShape(10.dp))
                        .border(1.dp, persona.primaryAccent, RoundedCornerShape(10.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = persona.icon,
                        contentDescription = persona.displayName,
                        tint = persona.primaryAccent,
                        modifier = Modifier.size(18.dp),
                    )
                }

                Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        Text(
                            text = persona.displayName.uppercase(Locale.US),
                            style = WaifuType.HudLabel,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = colors.inkPrimary,
                            maxLines = 1,
                        )
                        Text(
                            text = "CORE",
                            fontFamily = FontFamily.Monospace,
                            fontSize = 8.sp,
                            fontWeight = FontWeight.Bold,
                            color = persona.primaryAccent,
                            modifier = Modifier
                                .border(1.dp, persona.primaryAccent.copy(alpha = 0.6f), RoundedCornerShape(999.dp))
                                .padding(horizontal = 5.dp, vertical = 1.dp),
                        )
                    }
                    Text(
                        text = "COMPANION • ${activeProviderLabel.uppercase(Locale.US)}",
                        fontFamily = FontFamily.Monospace,
                        fontSize = 8.sp,
                        color = colors.inkMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    val savedKeys = SecretId.AI_KEYS.count { secretStatuses[it] is SecretStatus.Saved }
                    Text(
                        text = "$voiceStatusLabel • KEYS $savedKeys/${SecretId.AI_KEYS.size}",
                        fontFamily = FontFamily.Monospace,
                        fontSize = 8.sp,
                        color = colors.emphasis,
                        maxLines = 1,
                    )
                }
            }

            PersonaSwitcher(active = persona, onSelect = onPersonaSelected)
        }
    }
}

private fun formatCurrentTime(): String {
    val formatter = SimpleDateFormat("HH:mm:ss", Locale.US)
    return formatter.format(Date())
}

/** Compact 3-segment pill switcher: ALICE | ZERO TWO | MIKASA. */
@Composable
fun PersonaSwitcher(
    active: WaifuPersona,
    onSelect: (WaifuPersona) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalWaifuColors.current
    val containerShape = RoundedCornerShape(999.dp)
    Row(
        modifier = modifier
            .background(colors.panelBg, containerShape)
            .border(1.dp, colors.panelBorder, containerShape)
            .horizontalScroll(rememberScrollState())
            .selectableGroup()
            .padding(2.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        WaifuPersona.entries.forEach { persona ->
            val selected = persona == active
            val segShape = RoundedCornerShape(999.dp)
            Row(
                modifier = Modifier
                    .clip(segShape)
                    .background(if (selected) persona.primaryAccent.copy(alpha = 0.18f) else Color.Transparent, segShape)
                    .then(
                        if (selected) Modifier.border(1.dp, persona.primaryAccent, segShape)
                        else Modifier,
                    )
                    .selectable(selected = selected, role = Role.Tab, onClick = { onSelect(persona) })
                    .padding(horizontal = 7.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(5.dp)
                        .background(
                            if (selected) persona.primaryAccent else colors.inkMuted.copy(alpha = 0.6f),
                            CircleShape,
                        ),
                )
                Text(
                    text = persona.displayName.uppercase(Locale.US),
                    fontFamily = FontFamily.Monospace,
                    fontSize = 8.sp,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                    color = if (selected) colors.inkPrimary else colors.inkMuted,
                    maxLines = 1,
                )
            }
        }
    }
}
