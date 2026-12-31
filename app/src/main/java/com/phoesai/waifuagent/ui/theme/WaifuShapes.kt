package com.phoesai.waifuagent.ui.theme

import androidx.compose.foundation.shape.GenericShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Reusable chamfered HUD shapes matching Project_Waifu (03) clip-path geometry.
 * Best applied to hero chrome, header/bottom framing, and compact status tags so
 * scrolling Burmese text blocks remain spacious and unclipped.
 */
object WaifuShapes {

    /** Top-left and bottom-right chamfered corners (density-aware via [LocalDensity]). */
    @Composable
    fun chamferTlBr(cut: Dp = 14.dp): GenericShape {
        val cutPx = with(LocalDensity.current) { cut.toPx() }
        return remember(cutPx) { chamferTlBrPx(cutPx) }
    }

    /** Top-right and bottom-left chamfered corners (density-aware via [LocalDensity]). */
    @Composable
    fun chamferTrBl(cut: Dp = 14.dp): GenericShape {
        val cutPx = with(LocalDensity.current) { cut.toPx() }
        return remember(cutPx) { chamferTrBlPx(cutPx) }
    }

    /** All four corners chamfered (hero HUD panels and action boxes). */
    @Composable
    fun techBox(cut: Dp = 16.dp): GenericShape {
        val cutPx = with(LocalDensity.current) { cut.toPx() }
        return remember(cutPx) { techBoxPx(cutPx) }
    }

    /** Compact octagon tag shape for status badges and callsign chips. */
    @Composable
    fun techTag(cut: Dp = 8.dp): GenericShape = techBox(cut)

    fun chamferTlBrPx(cutPx: Float): GenericShape = GenericShape { size, _ ->
        val c = cutPx.coerceAtLeast(0f).coerceAtMost(minOf(size.width, size.height) / 2f)
        moveTo(c, 0f)
        lineTo(size.width, 0f)
        lineTo(size.width, size.height - c)
        lineTo(size.width - c, size.height)
        lineTo(0f, size.height)
        lineTo(0f, c)
        close()
    }

    fun chamferTrBlPx(cutPx: Float): GenericShape = GenericShape { size, _ ->
        val c = cutPx.coerceAtLeast(0f).coerceAtMost(minOf(size.width, size.height) / 2f)
        moveTo(0f, 0f)
        lineTo(size.width - c, 0f)
        lineTo(size.width, c)
        lineTo(size.width, size.height)
        lineTo(c, size.height)
        lineTo(0f, size.height - c)
        close()
    }

    fun techBoxPx(cutPx: Float): GenericShape = GenericShape { size, _ ->
        val c = cutPx.coerceAtLeast(0f).coerceAtMost(minOf(size.width, size.height) / 2f)
        moveTo(c, 0f)
        lineTo(size.width - c, 0f)
        lineTo(size.width, c)
        lineTo(size.width, size.height - c)
        lineTo(size.width - c, size.height)
        lineTo(c, size.height)
        lineTo(0f, size.height - c)
        lineTo(0f, c)
        close()
    }
}
