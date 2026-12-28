package com.silvershadow.ezscreenshot

import android.content.Context

/** Only user preferences. No screenshots, credentials or pairing material live here. */
object CaptureOptions {
    const val MAX_DELAY = 10
    const val DEFAULT_SCREENSHOT_DELAY = 1
    fun boundedDelay(value: Int) = value.coerceIn(0, MAX_DELAY)
    private fun prefs(context: Context) = context.getSharedPreferences("capture_options", Context.MODE_PRIVATE)
    fun screenshotDelay(context: Context) = boundedDelay(prefs(context).getInt("screenshot_delay", DEFAULT_SCREENSHOT_DELAY))
    fun recordDelay(context: Context) = boundedDelay(prefs(context).getInt("record_delay", 3))
    fun setScreenshotDelay(context: Context, value: Int) = prefs(context).edit().putInt("screenshot_delay", boundedDelay(value)).apply()
    fun setRecordDelay(context: Context, value: Int) = prefs(context).edit().putInt("record_delay", boundedDelay(value)).apply()
    fun opacity(context: Context) = safeOpacity(prefs(context).getFloat("opacity", .5f))
    fun setOpacity(context: Context, value: Float) = prefs(context).edit().putFloat("opacity", safeOpacity(value)).apply()
    internal fun safeOpacity(value: Float) = if (value.isFinite()) value.coerceIn(.2f, 1f) else .5f
    internal fun safeScale(value: Float) = if (value.isFinite()) value.coerceIn(.8f, 1.4f) else 1f
    fun scale(context: Context) = safeScale(prefs(context).getFloat("scale", 1f))
    fun setScale(context: Context, value: Float) = prefs(context).edit().putFloat("scale", safeScale(value)).apply()
    fun position(context: Context) = Pair(prefs(context).getFloat("x", 1f).coerceIn(0f, 1f), prefs(context).getFloat("y", .45f).coerceIn(0f, 1f))
    fun setPosition(context: Context, x: Float, y: Float) = prefs(context).edit().putFloat("x", x.coerceIn(0f, 1f)).putFloat("y", y.coerceIn(0f, 1f)).apply()
}
