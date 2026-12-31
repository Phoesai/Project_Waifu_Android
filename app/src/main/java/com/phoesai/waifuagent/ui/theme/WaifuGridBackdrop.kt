package com.phoesai.waifuagent.ui.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Dual-scale cyberpunk HUD backdrop synced with Project_Waifu (03) `src/index.css`:
 * - 32.dp major grid lines
 * - 8.dp fine grid lines
 * - Top-center radial glow ellipse centered at (50%, -20%), dynamically tinted by active persona.
 */
@Composable
fun WaifuGridBackdrop(
    modifier: Modifier = Modifier,
    gridSpacing: Dp = 32.dp,
    fineGridSpacing: Dp = 8.dp,
    primaryGlow: Color? = null,
    secondaryGlow: Color? = null,
    content: @Composable BoxScope.() -> Unit,
) {
    val colors = LocalWaifuColors.current
    val majorLineColor = primaryGlow?.copy(alpha = 0.08f) ?: colors.gridMajor
    val fineLineColor = secondaryGlow?.copy(alpha = 0.03f) ?: colors.gridFine
    val topGlowColor = (primaryGlow ?: colors.glow).copy(alpha = 0.22f)
    val ambientAccentColor = (secondaryGlow ?: colors.emphasis).copy(alpha = 0.10f)

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background),
    ) {
        Spacer(
            modifier = Modifier
                .fillMaxSize()
                .drawWithCache {
                    val majorStepPx = gridSpacing.toPx().coerceAtLeast(1f)
                    val fineStepPx = fineGridSpacing.toPx().coerceAtLeast(1f)
                    val majorStroke = 1.dp.toPx()
                    val fineStroke = 0.5.dp.toPx()

                    // Base top-center radial glow ellipse matching (50%, -20%)
                    val topCenterBrush = Brush.radialGradient(
                        colors = listOf(topGlowColor, Color.Transparent),
                        center = Offset(size.width * 0.5f, 0f),
                        radius = size.maxDimension * 0.65f,
                    )
                    // Subtle lower-corner accent bloom
                    val ambientBrush = Brush.radialGradient(
                        colors = listOf(ambientAccentColor, Color.Transparent),
                        center = Offset(size.width * 0.85f, size.height * 0.92f),
                        radius = size.maxDimension * 0.45f,
                    )

                    onDrawBehind {
                        // Draw top-center ellipse glow shifted to (50%, -20%)
                        scale(scaleX = 1.35f, scaleY = 0.72f, pivot = Offset(size.width * 0.5f, -size.height * 0.20f)) {
                            drawRect(brush = topCenterBrush)
                        }
                        drawRect(brush = ambientBrush)

                        // Fine 8.dp grid
                        var fx = 0f
                        while (fx <= size.width) {
                            drawLine(fineLineColor, Offset(fx, 0f), Offset(fx, size.height), strokeWidth = fineStroke)
                            fx += fineStepPx
                        }
                        var fy = 0f
                        while (fy <= size.height) {
                            drawLine(fineLineColor, Offset(0f, fy), Offset(size.width, fy), strokeWidth = fineStroke)
                            fy += fineStepPx
                        }

                        // Major 32.dp grid
                        var mx = 0f
                        while (mx <= size.width) {
                            drawLine(majorLineColor, Offset(mx, 0f), Offset(mx, size.height), strokeWidth = majorStroke)
                            mx += majorStepPx
                        }
                        var my = 0f
                        while (my <= size.height) {
                            drawLine(majorLineColor, Offset(0f, my), Offset(size.width, my), strokeWidth = majorStroke)
                            my += majorStepPx
                        }
                    }
                },
        )
        content()
    }
}
