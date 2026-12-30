package com.phoesai.waifuagent.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.phoesai.waifuagent.ui.theme.GlassPanel
import com.phoesai.waifuagent.ui.theme.GlassTint
import com.phoesai.waifuagent.ui.theme.LocalWaifuColors
import com.phoesai.waifuagent.ui.theme.MinTouchTarget
import com.phoesai.waifuagent.ui.theme.WaifuPalette
import com.phoesai.waifuagent.ui.theme.WaifuPersona
import com.phoesai.waifuagent.ui.theme.WaifuType

/**
 * Compact glass caption strip tuned for standard Myanmar Unicode (`\u1000`–`\u109F`).
 * Uses untrimmed generous line-height (`WaifuType.Burmese` / `32.sp`) so stacked ascenders and
 * descenders (`ေ`, `ျ`, `ြ`, `ု`, `ူ`) are never clipped, and enforces `>= 48.dp` touch targets on
 * interactive controls.
 */
@Composable
fun BurmeseCaptionBar(
    persona: WaifuPersona,
    ringState: AvatarRingState,
    statusLabel: String,
    caption: String,
    placeholder: String,
    modifier: Modifier = Modifier,
    isWarning: Boolean = false,
    tint: GlassTint? = null,
    actionContentDescription: String = "Cancel",
    onAction: (() -> Unit)? = null,
) {
    val colors = LocalWaifuColors.current
    val resolvedText = caption.ifBlank { placeholder }
    val hasBurmese = resolvedText.any { it in '\u1000'..'\u109F' }
    val captionStyle = if (hasBurmese) {
        WaifuType.Burmese.copy(
            fontSize = 15.sp,
            lineHeight = 32.sp,
            lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None),
        )
    } else {
        WaifuType.Body.copy(
            lineHeight = 24.sp,
            lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None),
        )
    }

    GlassPanel(
        modifier = modifier.fillMaxWidth(),
        tint = if (isWarning) GlassTint.GOLD else tint,
        contentPadding = PaddingValues(start = 10.dp, end = if (onAction != null) 4.dp else 12.dp, top = 6.dp, bottom = 8.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            PersonaAvatarBadge(
                persona = persona,
                ringState = ringState,
                badgeSize = 36.dp,
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = statusLabel,
                    style = WaifuType.HudLabel,
                    color = when {
                        isWarning -> WaifuPalette.Warning
                        ringState == AvatarRingState.ERROR -> WaifuPalette.DangerText
                        else -> colors.chipText
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = resolvedText,
                    style = captionStyle,
                    color = if (caption.isBlank()) WaifuPalette.TextSecondary else WaifuPalette.TextPrimary,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (onAction != null) {
                IconButton(
                    onClick = onAction,
                    modifier = Modifier.size(MinTouchTarget),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = actionContentDescription,
                        tint = WaifuPalette.TextSecondary,
                    )
                }
            }
        }
    }
}
