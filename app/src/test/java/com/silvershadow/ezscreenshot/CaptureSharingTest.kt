package com.silvershadow.ezscreenshot

import org.junit.Assert.assertEquals
import org.junit.Test

class CaptureSharingTest {
    @Test fun mediaSelectionUsesTheRightMimeType() {
        assertEquals("image/png", CaptureSharing.mimeType(listOf(false)))
        assertEquals("image/png", CaptureSharing.mimeType(listOf(false, false)))
        assertEquals("video/mp4", CaptureSharing.mimeType(listOf(true, true)))
        assertEquals("*/*", CaptureSharing.mimeType(listOf(false, true)))
        assertEquals("*/*", CaptureSharing.mimeType(listOf(true, false)))
    }
    @Test(expected = IllegalArgumentException::class)
    fun emptySelectionCannotBeShared() { CaptureSharing.mimeType(emptyList()) }
}
