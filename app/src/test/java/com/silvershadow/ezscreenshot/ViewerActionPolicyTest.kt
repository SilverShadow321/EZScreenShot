package com.silvershadow.ezscreenshot

import org.junit.Assert.*
import org.junit.Test

class ViewerActionPolicyTest {
    @Test fun ordinaryPhoneUsesTwoRowsForThreeOrFourActions() {
        for (width in listOf(280f, 320f, 360f, 412f, 480f, 600f)) {
            assertEquals(2, ViewerActionPolicy.columns(width) { true })
        }
    }

    @Test fun narrowWindowsOrLongTranslatedWordsFallBackToFullWidth() {
        assertEquals(1, ViewerActionPolicy.columns(240f) { true })
        assertEquals(1, ViewerActionPolicy.columns(412f) { false })
    }

    @Test fun wideWindowsCanUseOneRowButNeverForceClippedWords() {
        assertEquals(4, ViewerActionPolicy.columns(800f) { true })
        assertEquals(2, ViewerActionPolicy.columns(800f) { it == 2 })
        assertEquals(1, ViewerActionPolicy.columns(800f) { false })
    }
}
