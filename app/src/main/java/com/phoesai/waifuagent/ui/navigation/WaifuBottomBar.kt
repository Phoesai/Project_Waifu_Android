package com.phoesai.waifuagent.ui.navigation

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.phoesai.waifuagent.ui.theme.LocalWaifuColors
import com.phoesai.waifuagent.ui.theme.WaifuType

/**
 * Fixed bottom bar with chamfered top corners (`techBox` top cuts), subtle primary hairline glow
 * top edge, and active tab emphasis indicator dot.
 */
@Composable
fun WaifuBottomBar(current: AppTab, onSelect: (AppTab) -> Unit, modifier: Modifier = Modifier) {
    val colors = LocalWaifuColors.current
    val cutPx = with(LocalDensity.current) { 14.dp.toPx() }
    val barShape = GenericShape { size, _ ->
        moveTo(cutPx, 0f)
        lineTo(size.width - cutPx, 0f)
        lineTo(size.width, cutPx)
        lineTo(size.width, size.height)
        lineTo(0f, size.height)
        lineTo(0f, cutPx)
        close()
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(barShape)
            .drawBehind {
                val line = 1.dp.toPx()
                drawRect(colors.panelBg.copy(alpha = 0.96f))
                // Top primary hairline glow edge
                drawLine(
                    color = colors.primary.copy(alpha = 0.55f),
                    start = Offset(cutPx, line / 2f),
                    end = Offset(size.width - cutPx, line / 2f),
                    strokeWidth = line,
                )
            }
            .windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal))
            .navigationBarsPadding()
            .selectableGroup(),
    ) {
        AppTab.entries.forEach { tab ->
            TabButton(tab, selected = tab == current, onClick = { onSelect(tab) }, Modifier.weight(1f))
        }
    }
}

@Composable
private fun TabButton(tab: AppTab, selected: Boolean, onClick: () -> Unit, modifier: Modifier) {
    val colors = LocalWaifuColors.current
    val labelColor = if (selected) colors.emphasis else colors.inkMuted
    val iconFrameShape = RoundedCornerShape(10.dp)

    Column(
        modifier = modifier
            .selectable(selected = selected, role = Role.Tab, onClick = onClick)
            .heightIn(min = 60.dp)
            .padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterVertically),
    ) {
        Box(
            modifier = Modifier
                .background(if (selected) colors.primary.copy(alpha = 0.14f) else Color.Transparent, iconFrameShape)
                .then(
                    if (selected) Modifier.border(1.dp, colors.primary.copy(alpha = 0.7f), iconFrameShape)
                    else Modifier,
                )
                .padding(horizontal = 12.dp, vertical = 4.dp),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = tab.icon,
                contentDescription = null, // the label below names the tab
                tint = if (selected) colors.primary else colors.inkMuted,
                modifier = Modifier.size(20.dp),
            )
            if (selected) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .size(5.dp)
                        .background(colors.emphasis, CircleShape),
                )
            }
        }
        Text(
            text = tab.name,
            style = WaifuType.HudLabel,
            fontSize = 9.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            letterSpacing = 0.2.sp,
            color = labelColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
