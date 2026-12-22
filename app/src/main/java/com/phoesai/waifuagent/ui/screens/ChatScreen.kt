package com.phoesai.waifuagent.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.phoesai.waifuagent.ui.components.AICoreHUD
import com.phoesai.waifuagent.ui.components.AICoreState
import com.phoesai.waifuagent.ui.theme.ChipTone
import com.phoesai.waifuagent.ui.theme.ChoiceChip
import com.phoesai.waifuagent.ui.theme.GlassPanel
import com.phoesai.waifuagent.ui.theme.GlassTint
import com.phoesai.waifuagent.ui.theme.LocalWaifuColors
import com.phoesai.waifuagent.ui.theme.MinTouchTarget
import com.phoesai.waifuagent.ui.theme.StatusChip
import com.phoesai.waifuagent.ui.theme.WaifuPalette
import com.phoesai.waifuagent.ui.theme.WaifuPersona
import com.phoesai.waifuagent.ui.theme.WaifuType

@Composable
fun ChatScreen(persona: WaifuPersona, modifier: Modifier = Modifier) {
    // Only the preview strip changes this for now. The chat engine (P1-3) will drive it.
    var hudState by rememberSaveable { mutableStateOf(AICoreState.IDLE) }

    Column(modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            item(key = "persona") { PersonaSummary(persona) }
            item(key = "hud") { AICoreHUD(hudState, persona) }
            item(key = "hud-preview") { HudPreviewStrip(hudState, persona, onSelect = { hudState = it }) }
            item(key = "welcome") { WelcomeCard(persona) }
            item(key = "empty") { ChatEmptyState() }
        }
        ChatInputPreview(persona, Modifier.padding(start = 16.dp, end = 16.dp, bottom = 10.dp))
    }
}

@Composable
private fun PersonaSummary(persona: WaifuPersona) {
    val colors = LocalWaifuColors.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(44.dp)
                .background(colors.chipBg, CircleShape)
                .border(1.dp, colors.chipBorder, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(persona.icon, contentDescription = null, tint = colors.chipText, modifier = Modifier.size(22.dp))
        }
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(persona.displayName, style = WaifuType.CardTitle, modifier = Modifier.weight(1f))
                StatusChip(persona.callsign, tone = ChipTone.PERSONA)
            }
            Text(persona.role, style = WaifuType.Caption, color = WaifuPalette.TextSecondary)
        }
    }
}

/** Lets every HUD state be checked by hand on a real phone. */
@Composable
private fun HudPreviewStrip(selected: AICoreState, persona: WaifuPersona, onSelect: (AICoreState) -> Unit) {
    var expanded by rememberSaveable { mutableStateOf(true) }
    GlassPanel(contentPadding = PaddingValues(vertical = 2.dp), verticalArrangement = Arrangement.Top) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClickLabel = if (expanded) "Collapse" else "Expand") { expanded = !expanded }
                .heightIn(min = MinTouchTarget)
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("HUD Preview (P1-2)", style = WaifuType.HudLabel, modifier = Modifier.weight(1f))
            Icon(
                imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                contentDescription = null,
                tint = WaifuPalette.TextSecondary,
            )
        }
        if (expanded) {
            Row(
                modifier = Modifier
                    .horizontalScroll(rememberScrollState())
                    .padding(start = 12.dp, end = 12.dp, bottom = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                AICoreState.entries.forEach { state ->
                    ChoiceChip(
                        label = state.label,
                        selected = state == selected,
                        onClick = { onSelect(state) },
                        dot = state.color(persona),
                    )
                }
            }
        }
    }
}

@Composable
private fun WelcomeCard(persona: WaifuPersona) {
    GlassPanel {
        // Standard Myanmar Unicode sample for checking glyph shaping on the phone.
        Text("မင်္ဂလာပါ သခင် — စနစ် အဆင်သင့်ဖြစ်ပါပြီ။", style = WaifuType.Burmese)
        Text(
            text = "${persona.callsign} · ${persona.displayName} calls you ${persona.callsUser.joinToString(" / ")}",
            style = WaifuType.Caption,
            lineHeight = WaifuType.Burmese.lineHeight * 0.75f, // the line can contain Burmese
            color = WaifuPalette.TextSecondary,
        )
    }
}

@Composable
private fun ChatEmptyState() {
    GlassPanel(tint = GlassTint.STEEL) {
        Text("Chat engine arrives in P1-3", style = WaifuType.CardTitle)
        Text(
            text = "Nothing is sent or answered yet. You can already save your API keys in Control.",
            style = WaifuType.Body,
            color = WaifuPalette.TextSecondary,
        )
    }
}

/** Shows where the input will be. Not a text field, so it can't be mistaken for a working one. */
@Composable
private fun ChatInputPreview(persona: WaifuPersona, modifier: Modifier = Modifier) {
    GlassPanel(
        modifier = modifier.clearAndSetSemantics {
            contentDescription = "Chat input. Not available until P1-3."
            disabled()
        },
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Rounded.Mic, contentDescription = null, tint = WaifuPalette.TextSecondary)
            Text(
                text = "Message ${persona.displayName} (from P1-3)",
                style = WaifuType.Body,
                color = WaifuPalette.TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Icon(Icons.Rounded.Lock, contentDescription = null, tint = WaifuPalette.TextSecondary)
        }
    }
}
