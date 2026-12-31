package com.phoesai.waifuagent.ui.navigation

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.phoesai.waifuagent.data.security.SecretId
import com.phoesai.waifuagent.data.security.SecretStatus
import com.phoesai.waifuagent.ui.theme.ChipTone
import com.phoesai.waifuagent.ui.theme.ChoiceChip
import com.phoesai.waifuagent.ui.theme.LocalWaifuColors
import com.phoesai.waifuagent.ui.theme.StatusChip
import com.phoesai.waifuagent.ui.theme.WaifuPersona
import com.phoesai.waifuagent.ui.theme.WaifuType

@Composable
fun WaifuHeader(
    tab: AppTab,
    persona: WaifuPersona,
    secretStatuses: Map<SecretId, SecretStatus>,
    onPersonaSelected: (WaifuPersona) -> Unit,
    onMenuClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val colors = LocalWaifuColors.current
    Column(
        modifier = modifier
            .fillMaxWidth()
            .drawBehind {
                drawRect(colors.surface.copy(alpha = 0.72f))
                val line = 1.dp.toPx()
                val y = size.height - line / 2
                drawLine(colors.panelBorder, Offset(0f, y), Offset(size.width, y), line)
            }
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Top))
            .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 2.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (onMenuClick != null) {
                IconButton(onClick = onMenuClick) {
                    Icon(
                        imageVector = Icons.Rounded.Menu,
                        contentDescription = "Open menu",
                        tint = colors.chipText,
                    )
                }
            }
            Column(Modifier.weight(1f)) {
                Text(
                    text = tab.titleFor(persona),
                    style = WaifuType.ScreenTitle,
                    color = colors.chipText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.semantics { heading() },
                )
                Text(
                    text = tab.subtitleFor(persona),
                    style = WaifuType.HudLabel,
                    color = colors.emphasis,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            KeyCountBadge(secretStatuses)
        }
        PersonaSwitcher(persona, onPersonaSelected)
    }
}

/** Counts only AI keys that were decrypted successfully. It says nothing about whether they work. */
@Composable
private fun KeyCountBadge(statuses: Map<SecretId, SecretStatus>) {
    val keys = SecretId.AI_KEYS.map { statuses[it] }
    val saved = keys.count { it is SecretStatus.Saved }
    StatusChip(
        text = "KEYS ${if (null in keys) "-" else saved}/${keys.size}",
        tone = when {
            keys.any { it is SecretStatus.Error } -> ChipTone.ERROR
            saved > 0 -> ChipTone.PERSONA
            else -> ChipTone.NEUTRAL
        },
    )
}

/** Alice / Zero Two / Mikasa. Shared by the header and the Control tab; scrolls when the font is large. */
@Composable
fun PersonaSwitcher(active: WaifuPersona, onSelect: (WaifuPersona) -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier
            .horizontalScroll(rememberScrollState())
            .selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        WaifuPersona.entries.forEach { persona ->
            ChoiceChip(
                label = persona.displayName,
                selected = persona == active,
                onClick = { onSelect(persona) },
                icon = persona.icon,
            )
        }
    }
}
