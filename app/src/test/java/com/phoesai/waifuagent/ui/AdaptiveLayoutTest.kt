package com.phoesai.waifuagent.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AdaptiveLayoutTest {

    @Test
    fun compactPhonePortraitResolvesSingleColumn() {
        val spec = resolveAdaptiveLayout(widthDp = 393, heightDp = 873)
        assertEquals(WaifuWidthClass.COMPACT, spec.widthClass)
        assertEquals(1, spec.columns)
        assertEquals(16, spec.horizontalPaddingDp)
        assertEquals(600, spec.contentMaxWidthDp)
        assertFalse(spec.useSplitPane)
        assertFalse(spec.isLandscape)
        assertEquals(393, spec.widthDp)
        assertEquals(873, spec.heightDp)
    }

    @Test
    fun mediumBreakpointsCoverLowerAndUpperBounds() {
        val lower = resolveAdaptiveLayout(widthDp = 600, heightDp = 960)
        assertEquals(WaifuWidthClass.MEDIUM, lower.widthClass)
        assertEquals(2, lower.columns)
        assertEquals(24, lower.horizontalPaddingDp)
        assertEquals(760, lower.contentMaxWidthDp)
        assertFalse(lower.useSplitPane)
        assertFalse(lower.isLandscape)

        val upper = resolveAdaptiveLayout(widthDp = 839, heightDp = 900)
        assertEquals(WaifuWidthClass.MEDIUM, upper.widthClass)
        assertEquals(2, upper.columns)
        assertEquals(24, upper.horizontalPaddingDp)
        assertEquals(760, upper.contentMaxWidthDp)
        assertFalse(upper.useSplitPane)
        assertFalse(upper.isLandscape)
    }

    @Test
    fun expandedBreakpointsEnableSplitPane() {
        val threshold = resolveAdaptiveLayout(widthDp = 840, heightDp = 900)
        assertEquals(WaifuWidthClass.EXPANDED, threshold.widthClass)
        assertEquals(3, threshold.columns)
        assertEquals(32, threshold.horizontalPaddingDp)
        assertEquals(1120, threshold.contentMaxWidthDp)
        assertTrue(threshold.useSplitPane)
        assertFalse(threshold.isLandscape)

        val tablet = resolveAdaptiveLayout(widthDp = 1280, heightDp = 800)
        assertEquals(WaifuWidthClass.EXPANDED, tablet.widthClass)
        assertEquals(3, tablet.columns)
        assertEquals(32, tablet.horizontalPaddingDp)
        assertEquals(1120, tablet.contentMaxWidthDp)
        assertTrue(tablet.useSplitPane)
        assertTrue(tablet.isLandscape)
    }

    @Test
    fun landscapeFlagReflectsDimensions() {
        val phoneLandscape = resolveAdaptiveLayout(widthDp = 873, heightDp = 393)
        assertTrue(phoneLandscape.isLandscape)
        assertEquals(WaifuWidthClass.EXPANDED, phoneLandscape.widthClass)

        val square = resolveAdaptiveLayout(widthDp = 600, heightDp = 600)
        assertFalse(square.isLandscape)

        val heightOmitted = resolveAdaptiveLayout(widthDp = 900)
        assertFalse(heightOmitted.isLandscape)
        assertEquals(0, heightOmitted.heightDp)
    }

    @Test
    fun zeroAndNegativeDimensionsSafelyFallbackToCompact() {
        val zero = resolveAdaptiveLayout(widthDp = 0, heightDp = 0)
        assertEquals(WaifuWidthClass.COMPACT, zero.widthClass)
        assertEquals(1, zero.columns)
        assertEquals(16, zero.horizontalPaddingDp)
        assertFalse(zero.useSplitPane)
        assertFalse(zero.isLandscape)
        assertEquals(0, zero.widthDp)
        assertEquals(0, zero.heightDp)

        val negative = resolveAdaptiveLayout(widthDp = -320, heightDp = -640)
        assertEquals(WaifuWidthClass.COMPACT, negative.widthClass)
        assertEquals(1, negative.columns)
        assertEquals(16, negative.horizontalPaddingDp)
        assertFalse(negative.useSplitPane)
        assertFalse(negative.isLandscape)
        assertEquals(0, negative.widthDp)
        assertEquals(0, negative.heightDp)
    }

    @Test
    fun resolveWidthClassHandlesBoundaryValues() {
        assertEquals(WaifuWidthClass.COMPACT, resolveWidthClass(-1))
        assertEquals(WaifuWidthClass.COMPACT, resolveWidthClass(0))
        assertEquals(WaifuWidthClass.COMPACT, resolveWidthClass(599))
        assertEquals(WaifuWidthClass.MEDIUM, resolveWidthClass(600))
        assertEquals(WaifuWidthClass.MEDIUM, resolveWidthClass(839))
        assertEquals(WaifuWidthClass.EXPANDED, resolveWidthClass(840))
        assertEquals(WaifuWidthClass.EXPANDED, resolveWidthClass(1280))
    }
}
