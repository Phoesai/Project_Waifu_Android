package com.phoesai.waifuagent.ui.navigation

import androidx.compose.foundation.background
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
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.phoesai.waifuagent.ui.theme.LocalWaifuColors
import com.phoesai.waifuagent.ui.theme.WaifuPalette
import com.phoesai.waifuagent.ui.theme.WaifuType

private val BarColor = Color(0xFF020712).copy(alpha = 0.95f)

/** Fixed bottom bar. Its colour runs under the gesture area; its buttons stay above it. */
@Composable
fun WaifuBottomBar(current: AppTab, onSelect: (AppTab) -> Unit, modifier: Modifier = Modifier) {
    val colors = LocalWaifuColors.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .drawBehind {
                val line = 1.dp.toPx()
                drawRect(BarColor)
                drawLine(
                    color = colors.primary.copy(alpha = 0.35f),
                    start = Offset(0f, line / 2),
                    end = Offset(size.width, line / 2),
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
    val content = if (selected) colors.chipText else WaifuPalette.TextSecondary
    Column(
        modifier = modifier
            .selectable(selected = selected, role = Role.Tab, onClick = onClick)
            .heightIn(min = 60.dp)
            .padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically),
    ) {
        Box(
            modifier = Modifier
                .background(if (selected) colors.chipBg else Color.Transparent, CircleShape)
                .padding(horizontal = 16.dp, vertical = 3.dp),
        ) {
            Icon(
                imageVector = tab.icon,
                contentDescription = null, // the label below names the tab
                tint = if (selected) colors.primary else content,
                modifier = Modifier.size(22.dp),
            )
        }
        Text(
            text = tab.name,
            style = WaifuType.HudLabel,
            fontSize = 10.sp,
            letterSpacing = 0.sp,
            color = content,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
