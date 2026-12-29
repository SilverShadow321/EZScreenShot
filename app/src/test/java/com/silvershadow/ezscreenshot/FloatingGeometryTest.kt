package com.silvershadow.ezscreenshot

import org.junit.Assert.*
import org.junit.Test

class FloatingGeometryTest {
    @Test fun defaultPanelIsThirtyPercentShorter() {
        assertEquals(56, FloatingGeometry.panelHeight(1f))
        assertEquals(80 * 7 / 10, FloatingGeometry.panelHeight(1f))
    }
    @Test fun buttonsHaveAccessibleEqualSizingAtAllScales() {
        listOf(.8f, 1f, 1.4f, Float.NaN, Float.POSITIVE_INFINITY).forEach {
            assertTrue(FloatingGeometry.buttonSize(it) in 48..67)
        }
        assertEquals(48, FloatingGeometry.STOP_BUTTON)
    }
    @Test fun screenshotDefaultIsOneSecond() {
        assertEquals(1, CaptureOptions.DEFAULT_SCREENSHOT_DELAY)
        assertEquals(1f, CaptureOptions.safeScale(Float.NaN))
    }
    @Test fun fiveButtonsFitNarrowPhoneAtLargestScale() {
        val panel = FloatingGeometry.panel(1.4f, 320 - 12)
        assertEquals(5, panel.columns)
        val width = panel.columns * panel.buttonSize + 2 * FloatingGeometry.PADDING
        assertTrue(width <= 320 - 12) // retain the two 6dp edge margins
        assertEquals(56, FloatingGeometry.panelHeight(1f))
    }
    @Test fun tinyWindowsWrapRatherThanClipTheCloseButton() {
        for (available in 60..1000) {
            listOf(.8f, 1f, 1.4f, Float.NaN).forEach { scale ->
                val panel = FloatingGeometry.panel(scale, available)
                assertTrue(panel.columns in 1..5)
                assertTrue(panel.buttonSize >= 48)
                assertTrue(panel.columns * panel.buttonSize + 2 * FloatingGeometry.PADDING <= available)
            }
        }
        assertEquals(4, FloatingGeometry.panel(1f, 228).columns)
        assertEquals(5, FloatingGeometry.panel(1f, 308).columns)
    }
    @Test fun fractionalDensitiesDoNotClipRoundedButtons() {
        listOf(1f,1.75f,2.625f,3f,3.5f).forEach { density ->
            fun pixels(dp: Int) = kotlin.math.round(dp*density).toInt()
            for(width in listOf(228,248,308,399)) {
                val available = pixels(width)
                val panel = FloatingGeometry.fitPanel(pixels(67),pixels(48),available,pixels(4))
                assertTrue(panel.columns*panel.buttonSize+2*pixels(4) <= available)
                assertTrue(panel.buttonSize >= pixels(48))
            }
        }
    }
}
