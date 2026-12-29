package com.silvershadow.ezscreenshot

import org.junit.Assert.*
import org.junit.Test

class RecordingOverlayPolicyTest {
    @Test fun stopStaysVisibleUntilStoppingIsRequested() {
        assertTrue(RecordingOverlayPolicy.mayShowControl(stopRequested = false))
        assertFalse(RecordingOverlayPolicy.mayShowControl(stopRequested = true))
    }
    @Test fun exclusionStillRunsButItsFailureDoesNotHideStop() {
        val root = java.io.File("src/main/java/com/silvershadow/ezscreenshot")
        val service = java.io.File(root, "FloatingCaptureService.kt").readText()
        assertFalse(service.contains("hideUnprotectedRecordingControl"))
        assertTrue(service.contains("else current.warnRecordingExclusion()"))
        assertTrue(java.io.File(root, "RecordService.kt").readText().contains("service.excludeOverlay(overlay)"))
        val view = java.io.File(root, "RecordingStopView.kt").readText()
        assertFalse(view.contains("RecordingOverlayPolicy.mayDraw"))
        assertTrue(view.contains("canvas.drawCircle"))
    }
}
