package com.phoesai.waifuagent.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.phoesai.waifuagent.ui.theme.ChipTone
import com.phoesai.waifuagent.ui.theme.ComingSoonPanel
import com.phoesai.waifuagent.ui.theme.GlassPanel
import com.phoesai.waifuagent.ui.theme.ScreenColumn
import com.phoesai.waifuagent.ui.theme.SectionTitle
import com.phoesai.waifuagent.ui.theme.StatusChip
import com.phoesai.waifuagent.ui.theme.WaifuPalette
import com.phoesai.waifuagent.ui.theme.WaifuType

/** List position is the numeric level used by the `memory_records` schema in the spec. */
private val MemoryLevels = listOf(
    "System & Safety Invariants",
    "Working Memory",
    "Episodic Memory",
    "Semantic Memory",
    "Preference Memory",
    "Procedural Memory",
    "Decision Memory",
    "Relationship Memory",
)

@Composable
fun BrainScreen(modifier: Modifier = Modifier) {
    ScreenColumn(modifier) {
        ComingSoonPanel(
            title = "Memory",
            body = "Search, edit and delete what the assistant remembers, sorted into 8 levels. Nothing is remembered yet.",
            arrival = "Room SQLite arrives in P1-4a",
        )
        SectionTitle("MEMORY LEVELS (PREVIEW)")
        GlassPanel(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            MemoryLevels.forEachIndexed { level, name ->
                Row(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    StatusChip("L$level", tone = ChipTone.PERSONA)
                    Column {
                        Text(name, style = WaifuType.Body)
                        if (level == 0) {
                            Text("Read-only for the AI", style = WaifuType.Caption, color = WaifuPalette.TextSecondary)
                        }
                    }
                }
            }
        }
    }
}
