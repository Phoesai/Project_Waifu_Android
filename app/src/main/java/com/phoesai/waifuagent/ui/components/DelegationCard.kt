package com.phoesai.waifuagent.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.phoesai.waifuagent.domain.DelegationSuggestion
import com.phoesai.waifuagent.ui.theme.ChipTone
import com.phoesai.waifuagent.ui.theme.GlassPanel
import com.phoesai.waifuagent.ui.theme.GlassTint
import com.phoesai.waifuagent.ui.theme.MinTouchTarget
import com.phoesai.waifuagent.ui.theme.StatusChip
import com.phoesai.waifuagent.ui.theme.WaifuPalette
import com.phoesai.waifuagent.ui.theme.WaifuPersona
import com.phoesai.waifuagent.ui.theme.WaifuType

/**
 * Inline delegation card shown above the chat input when unlocked and a specialist persona fits.
 * Cancel is visually distinct and ALWAYS aborts without switching or sending.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DelegationCard(
    currentPersona: WaifuPersona,
    suggestion: DelegationSuggestion,
    onSwitchAndSend: () -> Unit,
    onKeepCurrentAndSend: () -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
) {
    GlassPanel(
        modifier = modifier,
        tint = GlassTint.GOLD,
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                Icons.Rounded.SwapHoriz,
                contentDescription = null,
                tint = WaifuPalette.Warning,
                modifier = Modifier.size(20.dp),
            )
            Text(
                text = "Suggest ${suggestion.target.displayName}",
                style = WaifuType.CardTitle,
                modifier = Modifier.weight(1f),
            )
            StatusChip(suggestion.target.callsign, tone = ChipTone.WARNING)
        }
        Text(suggestion.reason, style = WaifuType.Caption, color = WaifuPalette.TextSecondary)
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Button(
                onClick = onSwitchAndSend,
                modifier = Modifier.heightIn(min = MinTouchTarget),
            ) {
                Text("Switch & Send", maxLines = 1, softWrap = false)
            }
            OutlinedButton(
                onClick = onKeepCurrentAndSend,
                modifier = Modifier.heightIn(min = MinTouchTarget),
            ) {
                Text("Keep ${currentPersona.displayName}", maxLines = 1, softWrap = false)
            }
            TextButton(
                onClick = onCancel,
                colors = ButtonDefaults.textButtonColors(contentColor = WaifuPalette.DangerText),
                modifier = Modifier.heightIn(min = MinTouchTarget),
            ) {
                Text("Cancel", maxLines = 1, softWrap = false)
            }
        }
    }
}
