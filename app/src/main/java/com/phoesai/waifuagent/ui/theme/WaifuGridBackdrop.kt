package com.phoesai.waifuagent.ui.theme

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Lightweight static Cyber OLED (`#05070D`) grid backdrop with subtle cyan/gold/persona
 * radial corner glows — matches the `PROJECT WAIFU // LIFEOS` & `BRAIN` SVG Graph vibe.
 *
 * Zero animation loops, zero per-frame allocations, and zero extra dependencies.
 */
@Composable
fun WaifuGridBackdrop(
    modifier: Modifier = Modifier,
    gridSpacing: Dp = 32.dp,
    primaryGlow: Color? = null,
    secondaryGlow: Color? = null,
    content: @Composable BoxScope.() -> Unit,
) {
    val colors = LocalWaifuColors.current
    val gridColor = primaryGlow ?: colors.primary
    val cornerAccent = secondaryGlow ?: colors.secondary

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(WaifuThemeTokens.OledBackground),
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val stepPx = gridSpacing.toPx().coerceAtLeast(1f)

            // Subtle corner radial glows (top-left primary, bottom-right secondary)
            drawRect(
                brush = Brush.radialGradient(
                    colors = listOf(gridColor.copy(alpha = 0.14f), Color.Transparent),
                    center = Offset(size.width * 0.12f, size.height * 0.08f),
                    radius = size.maxDimension * 0.55f,
                ),
            )
            drawRect(
                brush = Brush.radialGradient(
                    colors = listOf(cornerAccent.copy(alpha = 0.08f), Color.Transparent),
                    center = Offset(size.width * 0.90f, size.height * 0.92f),
                    radius = size.maxDimension * 0.50f,
                ),
            )

            // Vertical & horizontal cyber grid lines (~8% primary opacity)
            val lineColor = gridColor.copy(alpha = 0.08f)
            val stroke = 1.dp.toPx()
            var x = 0f
            while (x <= size.width) {
                drawLine(lineColor, Offset(x, 0f), Offset(x, size.height), strokeWidth = stroke)
                x += stepPx
            }
            var y = 0f
            while (y <= size.height) {
                drawLine(lineColor, Offset(0f, y), Offset(size.width, y), strokeWidth = stroke)
                y += stepPx
            }
        }
        content()
    }
}
