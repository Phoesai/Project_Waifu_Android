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
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Phone
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Send
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.phoesai.waifuagent.ui.theme.WaifuPersona

private val SettingsOledBg = Color(0xFF05070D)
private val SettingsSurfaceGlass = Color(0xCC0B1120)
private val SettingsBorderLight = Color(0x33FFFFFF)
private val SettingsInkPrimary = Color(0xFFF1F5F9)
private val SettingsInkSecondary = Color(0xFF94A3B8)
private val SettingsInkMuted = Color(0xFF64748B)
private val SettingsGoldWarning = Color(0xFFF59E0B)

/** A single navigable row inside a settings group. */
data class SettingsTreeItem(
    val id: String,
    val title: String,
    val subtitle: String,
    val icon: ImageVector,
    val trailingBadge: String? = null,
    val keywords: List<String> = emptyList(),
)

/** A titled section grouping related settings items. */
data class SettingsTreeGroup(
    val id: String,
    val title: String,
    val items: List<SettingsTreeItem>,
)

/** Optional actionable warning banner shown at the top of Settings when setup is incomplete. */
data class SettingsActionBanner(
    val title: String,
    val message: String,
    val actionLabel: String = "Fix now",
)

/** Default consolidated settings tree tailored for Project Waifu. */
fun defaultSettingsTreeGroups(): List<SettingsTreeGroup> = listOf(
    SettingsTreeGroup(
        id = "core",
        title = "CORE & MODELS",
        items = listOf(
            SettingsTreeItem(
                id = "models",
                title = "AI models & API keys",
                subtitle = "Providers, active model, and encrypted key storage",
                icon = Icons.Rounded.Memory,
                keywords = listOf("api", "key", "gemini", "openai", "llm", "provider"),
            ),
            SettingsTreeItem(
                id = "voice",
                title = "Voice & Burmese speech",
                subtitle = "Speech-to-text, text-to-speech, and wake triggers",
                icon = Icons.Rounded.GraphicEq,
                keywords = listOf("tts", "stt", "mic", "my-mm", "burmese", "audio"),
            ),
            SettingsTreeItem(
                id = "memory",
                title = "Brain & memory",
                subtitle = "Local memory graph, biography capture, and recall",
                icon = Icons.Rounded.Psychology,
                keywords = listOf("graph", "notes", "decisions", "context"),
            ),
        ),
    ),
    SettingsTreeGroup(
        id = "channels",
        title = "CHANNELS & CALLS",
        items = listOf(
            SettingsTreeItem(
                id = "messaging",
                title = "Messaging channels",
                subtitle = "Telegram bot DMs and owner-only lock",
                icon = Icons.Rounded.Send,
                keywords = listOf("telegram", "bot", "dm", "remote"),
            ),
            SettingsTreeItem(
                id = "calls",
                title = "AI calls & phone settings",
                subtitle = "Auto-answer rules, call voice, and privacy toggles",
                icon = Icons.Rounded.Phone,
                keywords = listOf("dial", "answer", "recording", "summary"),
            ),
            SettingsTreeItem(
                id = "notifications",
                title = "Notifications & HyperOS setup",
                subtitle = "Permissions, overlay HUD, and background checklist",
                icon = Icons.Rounded.Notifications,
                keywords = listOf("permission", "hyperos", "autostart", "battery", "overlay"),
            ),
        ),
    ),
    SettingsTreeGroup(
        id = "system",
        title = "APPEARANCE & SYSTEM",
        items = listOf(
            SettingsTreeItem(
                id = "appearance",
                title = "Theme & persona",
                subtitle = "OLED palette, persona accent, and layout",
                icon = Icons.Rounded.Palette,
                keywords = listOf("oled", "gold", "crimson", "cyan", "color", "persona"),
            ),
            SettingsTreeItem(
                id = "privacy",
                title = "Privacy & security",
                subtitle = "Owner lock screen, action pass gates, and Keystore",
                icon = Icons.Rounded.Security,
                keywords = listOf("lock", "gate", "keystore", "p4", "safety"),
            ),
            SettingsTreeItem(
                id = "backup",
                title = "Backup & data",
                subtitle = "Export, import, and real on-device storage breakdown",
                icon = Icons.Rounded.CloudUpload,
                keywords = listOf("storage", "export", "import", "room", "cache"),
            ),
            SettingsTreeItem(
                id = "advanced",
                title = "Advanced",
                subtitle = "Diagnostics, logs, and experimental switches",
                icon = Icons.Rounded.Tune,
                keywords = listOf("debug", "logs", "diagnostics"),
            ),
            SettingsTreeItem(
                id = "about",
                title = "About",
                subtitle = "App version, build info, and licenses",
                icon = Icons.Rounded.Info,
                keywords = listOf("version", "build", "license"),
            ),
        ),
    ),
)

/**
 * Searchable Settings Tree & Actionable Warning Banner (Frontend Backlog — Task F2.3).
 *
 * Self-contained with zero dependencies on unmerged theme PRs so CI builds cleanly on `main`:
 * - Top bar (`Back`, `Settings`).
 * - Live `Search settings` pill filtering across group titles, item labels, subtitles, and keywords.
 * - Optional actionable warning banner (gold accent) with one-tap fix button.
 * - Consolidated grouped cards with OLED `#05070D` styling.
 */
@Composable
fun SettingsTreeScreen(
    persona: WaifuPersona,
    groups: List<SettingsTreeGroup> = remember { defaultSettingsTreeGroups() },
    warningBanner: SettingsActionBanner? = null,
    onBack: () -> Unit = {},
    onWarningActionClick: () -> Unit = {},
    onItemClick: (SettingsTreeItem) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    var searchQuery by remember { mutableStateOf("") }
    val accent = persona.primaryAccent

    val filteredGroups = remember(groups, searchQuery) {
        val query = searchQuery.trim().lowercase()
        if (query.isEmpty()) {
            groups
        } else {
            groups.mapNotNull { group ->
                val matchesGroup = group.title.lowercase().contains(query)
                val matchingItems = if (matchesGroup) {
                    group.items
                } else {
                    group.items.filter { item ->
                        item.title.lowercase().contains(query) ||
                            item.subtitle.lowercase().contains(query) ||
                            item.keywords.any { it.lowercase().contains(query) }
                    }
                }
                if (matchingItems.isEmpty()) null else group.copy(items = matchingItems)
            }
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(SettingsOledBg)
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
                    tint = SettingsInkPrimary,
                )
            }
            Text(
                text = "Settings",
                color = SettingsInkPrimary,
                fontSize = 18.sp,
                fontWeight = FontWeight.SemiBold,
            )
        }

        // Live Search Settings Pill
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(46.dp)
                .clip(RoundedCornerShape(23.dp))
                .background(SettingsSurfaceGlass)
                .border(1.dp, accent.copy(alpha = 0.4f), RoundedCornerShape(23.dp))
                .padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.Search,
                contentDescription = null,
                tint = SettingsInkSecondary,
                modifier = Modifier.size(18.dp),
            )
            Box(
                modifier = Modifier.weight(1f),
                contentAlignment = Alignment.CenterStart,
            ) {
                if (searchQuery.isEmpty()) {
                    Text(
                        text = "Search settings",
                        color = SettingsInkMuted,
                        fontSize = 14.sp,
                    )
                }
                BasicTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    singleLine = true,
                    textStyle = TextStyle(color = SettingsInkPrimary, fontSize = 14.sp),
                    cursorBrush = SolidColor(accent),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            if (searchQuery.isNotEmpty()) {
                IconButton(
                    onClick = { searchQuery = "" },
                    modifier = Modifier.size(28.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Clear search",
                        tint = SettingsInkSecondary,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
        }

        // Actionable Warning Banner
        if (warningBanner != null && searchQuery.isBlank()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(SettingsGoldWarning.copy(alpha = 0.14f))
                    .border(1.dp, SettingsGoldWarning.copy(alpha = 0.55f), RoundedCornerShape(16.dp))
                    .padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(SettingsGoldWarning.copy(alpha = 0.2f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.WarningAmber,
                        contentDescription = null,
                        tint = SettingsGoldWarning,
                        modifier = Modifier.size(19.dp),
                    )
                }
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    Text(
                        text = warningBanner.title,
                        color = SettingsGoldWarning,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = warningBanner.message,
                        color = SettingsInkSecondary,
                        fontSize = 12.sp,
                        lineHeight = 16.sp,
                    )
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(16.dp))
                        .background(SettingsGoldWarning)
                        .clickable(onClick = onWarningActionClick)
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                ) {
                    Text(
                        text = warningBanner.actionLabel,
                        color = Color.Black,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
        }

        // Filtered Settings Groups
        if (filteredGroups.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 36.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "No settings match \"$searchQuery\"",
                    color = SettingsInkSecondary,
                    fontSize = 14.sp,
                )
            }
        } else {
            filteredGroups.forEach { group ->
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = group.title,
                        color = accent,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace,
                        letterSpacing = 1.sp,
                        modifier = Modifier.padding(horizontal = 4.dp),
                    )
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(SettingsSurfaceGlass)
                            .border(1.dp, SettingsBorderLight.copy(alpha = 0.55f), RoundedCornerShape(16.dp)),
                    ) {
                        group.items.forEachIndexed { index, item ->
                            SettingsTreeRow(
                                item = item,
                                accent = accent,
                                onClick = { onItemClick(item) },
                            )
                            if (index < group.items.lastIndex) {
                                HorizontalDivider(color = SettingsBorderLight.copy(alpha = 0.25f))
                            }
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun SettingsTreeRow(
    item: SettingsTreeItem,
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
            imageVector = item.icon,
            contentDescription = null,
            tint = accent,
            modifier = Modifier
                .size(34.dp)
                .clip(RoundedCornerShape(9.dp))
                .background(accent.copy(alpha = 0.14f))
                .border(1.dp, accent.copy(alpha = 0.35f), RoundedCornerShape(9.dp))
                .padding(7.dp),
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = item.title,
                color = SettingsInkPrimary,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = item.subtitle,
                color = SettingsInkSecondary,
                fontSize = 12.sp,
                lineHeight = 16.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (!item.trailingBadge.isNullOrBlank()) {
            Text(
                text = item.trailingBadge,
                color = accent,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
            )
        }
        Icon(
            imageVector = Icons.Rounded.ChevronRight,
            contentDescription = null,
            tint = SettingsInkMuted,
            modifier = Modifier.size(18.dp),
        )
    }
}
