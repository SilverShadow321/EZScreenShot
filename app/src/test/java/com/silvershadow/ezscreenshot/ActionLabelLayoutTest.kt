package com.silvershadow.ezscreenshot

import org.junit.Assert.*
import org.junit.Test

class ActionLabelLayoutTest {
    private fun wrap(value: String, width: Int) = ActionLabelLayout.wrap(value, width) { it.length }

    @Test fun neverSplitsOneLongWordOrLeavesTrailingLetter() {
        assertNull(wrap("application", 10))
        assertNull(wrap("Переименовать", 12))
        assertEquals("Переименовать", wrap("Переименовать", 13))
    }

    @Test fun twoLinesBreakOnlyBetweenWholeWords() {
        assertEquals("Export to\ngallery", wrap("Export to gallery", 10))
        assertEquals("Экспорт в\nгалерею", wrap("Экспорт в галерею", 10))
        assertEquals("Rename\ncapture", wrap("Rename capture", 7))
    }

    @Test fun requestsSmallerFontInsteadOfThirdLine() {
        assertNull(wrap("three whole words", 5))
        assertNull(wrap("label", 0))
        assertEquals("", wrap("", 20))
    }
}
