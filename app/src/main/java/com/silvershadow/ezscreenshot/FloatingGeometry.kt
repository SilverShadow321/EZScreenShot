package com.silvershadow.ezscreenshot

/** dp geometry, independent of display density. Keep every normal button equal. */
internal object FloatingGeometry {
    const val PADDING = 4
    const val BUTTON = 48
    const val STOP_BUTTON = 48
    fun buttonSize(scale: Float) = (BUTTON * CaptureOptions.safeScale(scale)).toInt().coerceAtLeast(48)
    fun panelHeight(scale: Float) = buttonSize(scale) + PADDING * 2
}
