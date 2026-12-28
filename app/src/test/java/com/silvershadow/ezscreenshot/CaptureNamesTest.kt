package com.silvershadow.ezscreenshot

import org.junit.Assert.*
import org.junit.Test

class CaptureNamesTest {
    @Test fun preserveFormats() {
        assertEquals("My photo.png", CaptureNames.filename(" My photo ", false))
        assertEquals("Clip.mp4", CaptureNames.filename("Clip.MP4", true))
        assertEquals("Photo.png", CaptureNames.filename("Photo.png", false))
    }
    @Test fun rejectPathsAndControlCharacters() {
        listOf("", "  ", "..", "../secret", "a/b", "a\\b", ".hidden", "line\nfeed", "final.").forEach {
            assertNull("Should reject $it", CaptureNames.filename(it, false))
        }
    }
    @Test fun allowUnicodeButRespectFilesystemByteLimit() {
        assertEquals("חיפה.png", CaptureNames.filename("חיפה", false))
        assertEquals("Видео.mp4", CaptureNames.filename("Видео", true))
        assertNull(CaptureNames.filename("א".repeat(101), false))
        assertNull(CaptureNames.filename("x".repeat(201), true))
    }
}
