package com.silvershadow.ezscreenshot

import org.junit.Assert.*
import org.junit.Test

class RecordingOverlayPolicyTest {
    @Test fun unconfirmedOrReplacementLayerNeverDrawsDuringVideo() {
        assertFalse(RecordingOverlayPolicy.mayDraw(excluded = false, countingDown = false))
    }
    @Test fun visibleControlRequiresExclusionAfterCountdown() {
        assertTrue(RecordingOverlayPolicy.mayDraw(excluded = true, countingDown = false))
        assertTrue(RecordingOverlayPolicy.mayDraw(excluded = false, countingDown = true))
        assertTrue(RecordingOverlayPolicy.mayDraw(excluded = true, countingDown = true))
    }
}
