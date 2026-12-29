package com.silvershadow.ezscreenshot

/** Exclusion capability must not make the recording Stop control disappear. */
internal object RecordingOverlayPolicy {
    fun mayShowControl(stopRequested: Boolean) = !stopRequested
}
