package com.phoesai.waifuagent.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.phoesai.waifuagent.ui.theme.ComingSoonPanel
import com.phoesai.waifuagent.ui.theme.GlassPanel
import com.phoesai.waifuagent.ui.theme.ScreenColumn
import com.phoesai.waifuagent.ui.theme.SectionTitle
import com.phoesai.waifuagent.ui.theme.WaifuPalette
import com.phoesai.waifuagent.ui.theme.WaifuType

private val TaskStatuses = listOf(
    "INBOX" to Color(0xFF22D3EE),
    "PLANNED" to Color(0xFF60A5FA),
    "IN_PROGRESS" to WaifuPalette.Warning,
    "BLOCKED" to WaifuPalette.Danger,
    "COMPLETED" to WaifuPalette.Success,
    "CANCELLED" to WaifuPalette.TextSecondary,
    "ARCHIVED" to WaifuPalette.TextSecondary,
)

@Composable
fun AssistantScreen(modifier: Modifier = Modifier) {
    ScreenColumn(modifier) {
        ComingSoonPanel(
            title = "Tasks & Reminders",
            body = "Quick-add in English or Burmese, with subtasks, priorities and alarms. Nothing is stored yet.",
            arrival = "Comes in P1-4a / P1-5",
        )
        SectionTitle("TASK STATUSES (PREVIEW)")
        GlassPanel(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            TaskStatuses.forEach { (name, color) ->
                Row(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.size(8.dp).background(color, CircleShape))
                    Text(name, style = WaifuType.HudLabel)
                }
            }
        }
    }
}
