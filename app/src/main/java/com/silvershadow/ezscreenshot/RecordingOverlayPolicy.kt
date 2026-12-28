package com.silvershadow.ezscreenshot

/** Never draw a new/unconfirmed surface after the recording countdown. */
internal object RecordingOverlayPolicy {
    fun mayDraw(excluded: Boolean, countingDown: Boolean) = excluded || countingDown
}
