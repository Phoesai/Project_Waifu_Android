package com.phoesai.waifuagent.ui.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Liquid Glass Card / Panel Modifier (OLED Dark + Specular 1.dp Border).
 * Ported from `Phoesai/My_AI_Waifu`'s `WaifuThemeModifiers.kt` using [WaifuThemeTokens].
 */
fun Modifier.liquidGlass(
    accentColor: Color = WaifuThemeTokens.CyanPrimary,
    cornerRadius: Dp = GlassTokens.Radius,
): Modifier {
    val shape = RoundedCornerShape(cornerRadius)
    return this
        .clip(shape)
        .background(
            Brush.verticalGradient(
                colors = listOf(
                    WaifuThemeTokens.MidnightSurfaceTop,
                    WaifuThemeTokens.MidnightSurfaceGlass,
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
