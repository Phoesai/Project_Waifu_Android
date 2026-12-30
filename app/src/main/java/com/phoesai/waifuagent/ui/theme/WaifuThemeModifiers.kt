package com.phoesai.waifuagent.ui.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

@Composable
fun Modifier.liquidGlass(
    accentColor: Color = LocalWaifuColors.current.primary,
    cornerRadius: Dp = GlassTokens.Radius,
): Modifier {
    val colors = LocalWaifuColors.current
    val shape = RoundedCornerShape(cornerRadius)
    return this
        .clip(shape)
        .background(
            Brush.verticalGradient(
                colors = listOf(
                    colors.glassTop(null),
                    colors.glassBottom(null),
                ),
            ),
        )
        .border(
            width = 1.dp,
            brush = Brush.linearGradient(
                colors = listOf(
                    accentColor.copy(alpha = 0.65f),
                    WaifuThemeTokens.GlassBorderLight,
                    accentColor.copy(alpha = 0.2f),
                ),
            ),
            shape = shape,
        )
}
