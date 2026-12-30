package com.phoesai.waifuagent.ui

import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.dp

/**
 * Material-aligned window width breakpoints in dp without extra window-size-class dependencies.
 *
 * - [COMPACT]: `< 600dp` (phones in portrait, narrow split-screen panes)
 * - [MEDIUM]: `600dp..839dp` (small tablets, foldables, wide split-screen panes)
 * - [EXPANDED]: `>= 840dp` (phones in wide landscape such as Xiaomi Civi 2, tablets, desktop)
 */
enum class WaifuWidthClass {
    COMPACT,
    MEDIUM,
    EXPANDED,
}

/**
 * Resolved adaptive layout parameters derived from window width and height in dp.
 */
data class AdaptiveLayoutSpec(
    val widthClass: WaifuWidthClass,
    val columns: Int,
    val horizontalPaddingDp: Int,
    val contentMaxWidthDp: Int,
    val useSplitPane: Boolean,
    val isLandscape: Boolean,
    val widthDp: Int,
    val heightDp: Int,
)

const val WAIFU_MEDIUM_MIN_WIDTH_DP = 600
const val WAIFU_EXPANDED_MIN_WIDTH_DP = 840

/**
 * Classifies [widthDp] into a [WaifuWidthClass].
 * Non-positive widths safely fall back to [WaifuWidthClass.COMPACT].
 */
fun resolveWidthClass(widthDp: Int): WaifuWidthClass {
    if (widthDp <= 0) return WaifuWidthClass.COMPACT
    return when {
        widthDp < WAIFU_MEDIUM_MIN_WIDTH_DP -> WaifuWidthClass.COMPACT
        widthDp < WAIFU_EXPANDED_MIN_WIDTH_DP -> WaifuWidthClass.MEDIUM
        else -> WaifuWidthClass.EXPANDED
    }
}

/**
 * Resolves pure-Kotlin adaptive layout metrics for [widthDp] and optional [heightDp].
 * Non-positive dimensions are clamped to `0` and safely resolve to [WaifuWidthClass.COMPACT].
 */
fun resolveAdaptiveLayout(widthDp: Int, heightDp: Int = 0): AdaptiveLayoutSpec {
    val safeWidth = widthDp.coerceAtLeast(0)
    val safeHeight = heightDp.coerceAtLeast(0)
    val widthClass = resolveWidthClass(safeWidth)
    val isLandscape = safeWidth > 0 && safeHeight > 0 && safeWidth > safeHeight

    return when (widthClass) {
        WaifuWidthClass.COMPACT -> AdaptiveLayoutSpec(
            widthClass = widthClass,
            columns = 1,
            horizontalPaddingDp = 16,
            contentMaxWidthDp = WAIFU_MEDIUM_MIN_WIDTH_DP,
            useSplitPane = false,
            isLandscape = isLandscape,
            widthDp = safeWidth,
            heightDp = safeHeight,
        )

        WaifuWidthClass.MEDIUM -> AdaptiveLayoutSpec(
            widthClass = widthClass,
            columns = 2,
            horizontalPaddingDp = 24,
            contentMaxWidthDp = 760,
            useSplitPane = false,
            isLandscape = isLandscape,
            widthDp = safeWidth,
            heightDp = safeHeight,
        )

        WaifuWidthClass.EXPANDED -> AdaptiveLayoutSpec(
            widthClass = widthClass,
            columns = 3,
            horizontalPaddingDp = 32,
            contentMaxWidthDp = 1120,
            useSplitPane = true,
            isLandscape = isLandscape,
            widthDp = safeWidth,
            heightDp = safeHeight,
        )
    }
}

/**
 * Remembers the current [AdaptiveLayoutSpec] from [LocalConfiguration].
 */
@Composable
fun rememberAdaptiveLayout(): AdaptiveLayoutSpec {
    val configuration = LocalConfiguration.current
    val widthDp = configuration.screenWidthDp
    val heightDp = configuration.screenHeightDp
    return remember(widthDp, heightDp) {
        resolveAdaptiveLayout(widthDp = widthDp, heightDp = heightDp)
    }
}

/**
 * Constrains content to the recommended maximum width for [spec].
 */
fun Modifier.waifuContentWidth(spec: AdaptiveLayoutSpec): Modifier =
    widthIn(max = spec.contentMaxWidthDp.dp)

/**
 * Applies the recommended horizontal screen padding for [spec].
 */
fun Modifier.waifuAdaptivePadding(spec: AdaptiveLayoutSpec): Modifier =
    padding(horizontal = spec.horizontalPaddingDp.dp)
