package com.silvershadow.ezscreenshot

import org.junit.Assert.assertEquals
import org.junit.Test

class CaptureSharingTest {
    @Test fun sharingRemainsBoundedWhenSelectAllExceedsOneHundred() {
        assertEquals(false, CaptureSharing.canShare(0))
        assertEquals(true, CaptureSharing.canShare(1))
        assertEquals(true, CaptureSharing.canShare(100))
        assertEquals(false, CaptureSharing.canShare(101))
        assertEquals(false, CaptureSharing.canShare(10000))
        assertEquals(false, GallerySelectionStats().includesAll(0))
        assertEquals(false, GallerySelectionStats(99).includesAll(100))
        assertEquals(true, GallerySelectionStats(10000).includesAll(10000))
    }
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
