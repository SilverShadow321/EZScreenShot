package com.silvershadow.ezscreenshot

/** dp geometry, independent of display density. Keep every normal button equal. */
internal object FloatingGeometry {
    const val PADDING = 4
    const val BUTTON = 48
    const val STOP_BUTTON = 48
    const val BUTTON_COUNT = 5
    data class Panel(val columns: Int, val buttonSize: Int)
    fun buttonSize(scale: Float) = (BUTTON * CaptureOptions.safeScale(scale)).toInt().coerceAtLeast(48)
    fun panelHeight(scale: Float) = buttonSize(scale) + PADDING * 2
    /** Keep equal >=48dp targets: cap large sizes to fit, then wrap on narrow windows. */
    fun panel(scale: Float, availableWidth: Int): Panel =
        fitPanel(buttonSize(scale), BUTTON, availableWidth, PADDING)

    /** Same units for all arguments (dp or physical pixels); avoids per-button rounding overflow. */
    fun fitPanel(requestedSize: Int, minimumSize: Int, availableWidth: Int, padding: Int): Panel {
        val usable = (availableWidth - padding * 2).coerceAtLeast(minimumSize)
        val columns = (usable / minimumSize).coerceIn(1, BUTTON_COUNT)
        return Panel(columns, requestedSize.coerceAtMost(usable / columns).coerceAtLeast(minimumSize))
    }
}
