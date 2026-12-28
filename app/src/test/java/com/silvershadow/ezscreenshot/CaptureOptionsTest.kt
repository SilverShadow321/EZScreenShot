package com.silvershadow.ezscreenshot

import org.junit.Assert.*
import org.junit.Test

class CaptureOptionsTest {
    @Test fun timersStayInSafeRange() {
        assertEquals(0, CaptureOptions.boundedDelay(Int.MIN_VALUE))
        assertEquals(0, CaptureOptions.boundedDelay(0))
        assertEquals(2, CaptureOptions.boundedDelay(2))
        assertEquals(60, CaptureOptions.boundedDelay(60))
        assertEquals(60, CaptureOptions.boundedDelay(Int.MAX_VALUE))
    }
    @Test fun opacityCannotBecomeInvisibleOrInvalid() {
        assertEquals(.2f, CaptureOptions.safeOpacity(-1f))
        assertEquals(.5f, CaptureOptions.safeOpacity(.5f))
        assertEquals(1f, CaptureOptions.safeOpacity(5f))
        assertEquals(.5f, CaptureOptions.safeOpacity(Float.NaN))
        assertEquals(.5f, CaptureOptions.safeOpacity(Float.POSITIVE_INFINITY))
    }
    @Test fun versionsRequireThreeNumbers() {
        assertEquals(listOf(0, 1, 0), ReleaseText.version("v0.1.0"))
        assertNull(ReleaseText.version("v0.1.0-malicious"))
        assertNull(ReleaseText.version("1.2"))
        assertNull(ReleaseText.version("999999999.1.0"))
    }
    @Test fun versionsCompareNumerically() {
        assertTrue(ReleaseText.compare(listOf(0, 10, 0), listOf(0, 2, 0)) > 0)
        assertEquals(0, ReleaseText.compare(listOf(0, 1, 0), listOf(0, 1, 0)))
    }
    @Test fun releaseTextDoesNotRenderHtmlOrRemoteImages() {
        val lines = ReleaseText.parse("<!-- hidden -->\n# Title\n- **Safe** [link](https://example.com) <script>text</script>")
        assertEquals(2, lines.size)
        assertEquals(ReleaseText.Kind.Heading, lines[0].kind)
        assertEquals(ReleaseText.Kind.Bullet, lines[1].kind)
        assertTrue(lines[1].spans.any { it.bold && it.text == "Safe" })
        assertFalse(lines.flatMap { it.spans }.any { '<' in it.text || "https://" in it.text })
    }
}
