package com.phoesai.waifuagent.ui.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * 135° diagonal translucent glass surface with persona-tinted glowing border.
 * Pass a [WaifuShapes] chamfer shape for hero HUD panels or keep rounded corners for scrolling cards.
 */
@Composable
fun Modifier.liquidGlass(
    accentColor: Color = LocalWaifuColors.current.primary,
    cornerRadius: Dp = GlassTokens.Radius,
    shape: Shape = RoundedCornerShape(cornerRadius),
): Modifier {
    val colors = LocalWaifuColors.current
    return this
        .clip(shape)
        .background(
            Brush.linearGradient(
                colors = listOf(
                    colors.glassTop(null),
                    colors.glassBottom(null),
                ),
                start = Offset.Zero,
                end = Offset(Float.POSITIVE_INFINITY, Float.POSITIVE_INFINITY),
            ),
        )
        .border(
            width = 1.dp,
            brush = Brush.linearGradient(
                colors = listOf(
                    accentColor.copy(alpha = 0.65f),
                    colors.panelBorder,
                    accentColor.copy(alpha = 0.25f),
                ),
            ),
            shape = shape,
        )
}
