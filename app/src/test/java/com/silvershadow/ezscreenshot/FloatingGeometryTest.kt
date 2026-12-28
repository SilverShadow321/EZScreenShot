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
    @Test fun fourButtonsFitNarrowPhoneAtLargestScale() {
        val width = 4 * FloatingGeometry.buttonSize(1.4f) + 2 * FloatingGeometry.PADDING
        assertTrue(width <= 320 - 12) // retain the two 6dp edge margins
        assertEquals(56, FloatingGeometry.panelHeight(1f))
    }
}
