package com.phoesai.waifuagent.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Sms
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.phoesai.waifuagent.ui.theme.ComingSoonPanel
import com.phoesai.waifuagent.ui.theme.GlassPanel
import com.phoesai.waifuagent.ui.theme.GlassTint
import com.phoesai.waifuagent.ui.theme.LocalWaifuColors
import com.phoesai.waifuagent.ui.theme.ScreenColumn
import com.phoesai.waifuagent.ui.theme.SectionTitle
import com.phoesai.waifuagent.ui.theme.WaifuPalette
import com.phoesai.waifuagent.ui.theme.WaifuType

@Composable
fun ToolsScreen(modifier: Modifier = Modifier) {
    ScreenColumn(modifier) {
        ComingSoonPanel(
            title = "Device Tools",
            body = "Shortcuts the assistant can run for you. None of them work yet.",
            arrival = "Comes in P1-5 / P1-7",
        )
        SectionTitle("SHORTCUTS (PREVIEW)")
        GlassPanel(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            ShortcutRow(Icons.Rounded.Apps, "App launcher", "Open an app by name")
            ShortcutRow(Icons.Rounded.Sms, "Call / SMS draft", "Prepared for you, never sent without your approval")
            ShortcutRow(Icons.Rounded.Search, "Web search", "Look something up")
            ShortcutRow(Icons.Rounded.Link, "Summarize a link", "Short summary of a web page")
        }
        SectionTitle("ACTION AUDIT (PREVIEW)")
        GlassPanel(tint = GlassTint.STEEL) {
            Text("No actions recorded", style = WaifuType.CardTitle)
            Text(
                text = "Sending messages, changing device settings and bulk deletes will always ask you first. " +
                    "Each request and its real result will be listed here.",
                style = WaifuType.Body,
                color = WaifuPalette.TextSecondary,
            )
        }
    }
}

@Composable
private fun ShortcutRow(icon: ImageVector, name: String, description: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, contentDescription = null, tint = LocalWaifuColors.current.primary, modifier = Modifier.size(22.dp))
        Column {
            Text(name, style = WaifuType.Body)
            Text(description, style = WaifuType.Caption, color = WaifuPalette.TextSecondary)
        }
    }
}
