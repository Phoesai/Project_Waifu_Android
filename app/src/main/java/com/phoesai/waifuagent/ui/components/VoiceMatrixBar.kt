package com.phoesai.waifuagent.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.VolumeOff
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.phoesai.waifuagent.ui.theme.LocalWaifuColors
import com.phoesai.waifuagent.ui.theme.WaifuType

/** Honest Android voice engine readiness state shown in [VoiceMatrixBar]. */
enum class VoiceMatrixState(val pillLabel: String) {
    READY("TTS READY"),
    MISSING_VOICE("NO VOICE DATA"),
    NO_ENGINE("NO ENGINE"),
    MUTED("MUTED"),
}

/**
 * Full-width translucent strip directly below the hero hologram card displaying the
 * real Android TTS / voice engine state.
 */
@Composable
fun VoiceMatrixBar(
    state: VoiceMatrixState,
    modifier: Modifier = Modifier,
    labelOverride: String? = null,
) {
    val colors = LocalWaifuColors.current
    val pillColor = when (state) {
        VoiceMatrixState.READY -> colors.primary
        VoiceMatrixState.MISSING_VOICE,
        VoiceMatrixState.NO_ENGINE,
        -> colors.emphasis
        VoiceMatrixState.MUTED -> colors.inkMuted
    }
    val shape = RoundedCornerShape(10.dp)
    val pillShape = RoundedCornerShape(999.dp)

    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(colors.panelBg, shape)
            .border(1.dp, colors.panelBorder, shape)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = when (state) {
                    VoiceMatrixState.READY -> Icons.Rounded.VolumeUp
                    VoiceMatrixState.MISSING_VOICE,
                    VoiceMatrixState.NO_ENGINE,
                    -> Icons.Rounded.GraphicEq
                    VoiceMatrixState.MUTED -> Icons.Rounded.VolumeOff
                },
                contentDescription = null,
                tint = colors.primary,
                modifier = Modifier.size(16.dp),
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = "VOICE MATRIX:",
                style = WaifuType.HudLabel,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                color = colors.inkPrimary,
            )
        }

        Row(
            modifier = Modifier
                .background(pillColor.copy(alpha = 0.14f), pillShape)
                .border(1.dp, pillColor.copy(alpha = 0.55f), pillShape)
                .padding(horizontal = 10.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Text(
                text = labelOverride ?: state.pillLabel,
                style = WaifuType.HudLabel,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                color = pillColor,
            )
        }
    }
}
