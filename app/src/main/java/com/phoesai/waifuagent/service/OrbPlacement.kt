package com.phoesai.waifuagent.service

import kotlin.math.roundToInt

/** Where the orb rests, independent of screen size and rotation. */
data class OrbPlacement(val isRightEdge: Boolean = true, val yFraction: Float = 0.35f)

/** Positions, in pixels, inside the usable screen area of [width] x [height]. */
class OrbArea(
    private val width: Int,
    private val height: Int,
    private val orbSize: Int,
    private val margin: Int,
) {
    private val maxX = (width - orbSize).coerceAtLeast(0)
    private val maxY = (height - orbSize).coerceAtLeast(0)

    fun clampX(x: Int): Int = x.coerceIn(0, maxX)
    fun clampY(y: Int): Int = y.coerceIn(0, maxY)

    fun restingX(placement: OrbPlacement): Int = clampX(if (placement.isRightEdge) maxX - margin else margin)
    fun restingY(placement: OrbPlacement): Int = clampY((placement.yFraction * maxY).roundToInt())

    /** The nearest side edge, at the height where the orb was let go. */
    fun snap(x: Int, y: Int): OrbPlacement = OrbPlacement(
        isRightEdge = x + orbSize / 2 >= width / 2,
        yFraction = if (maxY == 0) 0f else clampY(y).toFloat() / maxY,
    )

    /** Top-left corner of the menu: on the side facing the middle of the screen, never off screen. */
    fun menuPosition(orbX: Int, orbY: Int, menuWidth: Int, menuHeight: Int, gap: Int): Pair<Int, Int> {
        val opensLeft = orbX + orbSize / 2 >= width / 2
        val x = if (opensLeft) orbX - gap - menuWidth else orbX + orbSize + gap
        val y = orbY + (orbSize - menuHeight) / 2
        return x.coerceIn(0, (width - menuWidth).coerceAtLeast(0)) to
            y.coerceIn(0, (height - menuHeight).coerceAtLeast(0))
    }
}
