package com.phoesai.waifuagent.ui.screens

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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Send
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import com.phoesai.waifuagent.ui.theme.WaifuPersona

private val ChannelOledBg = Color(0xFF05070D)
private val ChannelSurfaceGlass = Color(0xCC0B1120)
private val ChannelBorderLight = Color(0x33FFFFFF)
private val ChannelInkPrimary = Color(0xFFF1F5F9)
private val ChannelInkSecondary = Color(0xFF94A3B8)
private val ChannelInkMuted = Color(0xFF64748B)
private val ChannelSuccess = Color(0xFF10B981)
private val ChannelWarning = Color(0xFFF59E0B)
private val ChannelDanger = Color(0xFFF43F5E)

/**
 * Honest connection status for a messaging channel row.
 * Never fakes a "Connected" state when credentials or owner binding are missing.
 */
enum class ChannelUiStatus(val label: String) {
    CONNECTED("Connected"),
    CONNECTING("Connecting..."),
    NOT_PAIRED("Not paired"),
    NOT_CONNECTED("Not connected"),
    FAILED("Connection failed"),
}

data class MessagingChannelItem(
    val id: String,
    val name: String,
    val description: String,
    val status: ChannelUiStatus,
    val icon: ImageVector = Icons.Rounded.Send,
    val errorDetail: String? = null,
)

/**
 * Default honest channel list for Project Waifu.
 * Currently focused on Telegram Bot DMs (matching Task 4.2's `TelegramChannelBridge`).
 */
fun defaultMessagingChannels(
    telegramStatus: ChannelUiStatus = ChannelUiStatus.NOT_PAIRED,
    telegramError: String? = null,
): List<MessagingChannelItem> = listOf(
    MessagingChannelItem(
        id = "telegram",
        name = "Telegram",
        description = "Control ${"Project Waifu"} via private Telegram bot DMs",
        status = telegramStatus,
        icon = Icons.Rounded.Send,
        errorDetail = telegramError,
    ),
)

/**
 * Honest Messaging Channel Status List (Frontend Backlog — Task F1.3).
 *
 * Self-contained with zero dependencies on unmerged theme PRs so CI builds cleanly on `main`.
 */
@Composable
fun MessagingChannelsScreen(
    persona: WaifuPersona,
    channels: List<MessagingChannelItem> = defaultMessagingChannels(),
    onBack: () -> Unit = {},
    onChannelClick: (MessagingChannelItem) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val accent = persona.primaryAccent

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(ChannelOledBg)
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
                    imageVector = Icons.Rounded.ArrowBack,
                    contentDescription = "Back",
                    tint = ChannelInkPrimary,
                )
            }
            Text(
                text = "Messaging channels",
                color = ChannelInkPrimary,
                fontSize = 18.sp,
                fontWeight = FontWeight.SemiBold,
            )
        }

        // Subtitle
        Text(
            text = "Connect a remote messaging channel to message ${persona.displayName} and run " +
                "approved tasks from another device. Remote commands never bypass P4+ confirmation gates.",
            color = ChannelInkSecondary,
            fontSize = 13.sp,
            lineHeight = 19.sp,
            modifier = Modifier.padding(horizontal = 4.dp),
        )

        Spacer(Modifier.height(2.dp))

        // Section label
        Text(
            text = "PLATFORMS",
            color = accent,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace,
            letterSpacing = 1.sp,
            modifier = Modifier.padding(horizontal = 4.dp),
        )

        // Channels card
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(ChannelSurfaceGlass)
                .border(1.dp, accent.copy(alpha = 0.35f), RoundedCornerShape(14.dp)),
        ) {
            channels.forEachIndexed { index, item ->
                ChannelStatusRow(
                    item = item,
                    accent = accent,
                    onClick = { onChannelClick(item) },
                )
                if (index < channels.lastIndex) {
                    HorizontalDivider(color = ChannelBorderLight.copy(alpha = 0.25f))
                }
            }
        }

        // Honest owner-lock note
        Text(
            text = "Owner-only lock: only messages from your bound owner ID are accepted. " +
                "Anyone else is ignored.",
            color = ChannelInkMuted,
            fontSize = 12.sp,
            lineHeight = 17.sp,
            modifier = Modifier.padding(horizontal = 4.dp),
        )
    }
}

@Composable
private fun ChannelStatusRow(
    item: MessagingChannelItem,
    accent: Color,
    onClick: () -> Unit,
) {
    val statusColor = when (item.status) {
        ChannelUiStatus.CONNECTED -> ChannelSuccess
        ChannelUiStatus.CONNECTING -> ChannelWarning
        ChannelUiStatus.NOT_PAIRED -> ChannelInkSecondary
        ChannelUiStatus.NOT_CONNECTED -> ChannelInkMuted
        ChannelUiStatus.FAILED -> ChannelDanger
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = item.icon,
            contentDescription = null,
            tint = accent,
            modifier = Modifier
                .size(36.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(accent.copy(alpha = 0.14f))
                .border(1.dp, accent.copy(alpha = 0.35f), RoundedCornerShape(10.dp))
                .padding(8.dp),
        )
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = item.name,
                color = ChannelInkPrimary,
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium,
            )
            Text(
                text = item.description,
                color = ChannelInkSecondary,
                fontSize = 12.sp,
                lineHeight = 16.sp,
            )
            if (!item.errorDetail.isNullOrBlank()) {
                Text(
                    text = item.errorDetail,
                    color = ChannelDanger,
                    fontSize = 11.sp,
                    lineHeight = 15.sp,
                )
            }
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(statusColor),
            )
            Text(
                text = item.status.label,
                color = statusColor,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
            )
            Icon(
                imageVector = Icons.Rounded.ChevronRight,
                contentDescription = null,
                tint = ChannelInkMuted,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}
