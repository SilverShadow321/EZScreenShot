package com.silvershadow.ezscreenshot

import org.junit.Assert.*
import org.junit.Test

class CaptureOptionsTest {
    @Test fun timersStayInSafeRange() {
        assertEquals(0, CaptureOptions.boundedDelay(Int.MIN_VALUE))
        assertEquals(0, CaptureOptions.boundedDelay(0))
        assertEquals(2, CaptureOptions.boundedDelay(2))
        assertEquals(10, CaptureOptions.boundedDelay(10))
        assertEquals(10, CaptureOptions.boundedDelay(60))
        assertEquals(10, CaptureOptions.boundedDelay(Int.MAX_VALUE))
    }
    @Test fun opacityCannotBecomeInvisibleOrInvalid() {
        assertEquals(.2f, CaptureOptions.safeOpacity(-1f))
        assertEquals(.5f, CaptureOptions.safeOpacity(.5f))
        assertEquals(1f, CaptureOptions.safeOpacity(5f))
        assertEquals(.5f, CaptureOptions.safeOpacity(Float.NaN))
        assertEquals(.5f, CaptureOptions.safeOpacity(Float.POSITIVE_INFINITY))
    }
}
