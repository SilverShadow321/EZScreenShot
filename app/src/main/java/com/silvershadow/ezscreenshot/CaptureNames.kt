package com.silvershadow.ezscreenshot

/** A display filename only, never a path. Keep the actual encoding's extension. */
internal object CaptureNames {
    fun filename(input: String, video: Boolean): String? {
        val extension = if (video) ".mp4" else ".png"
        var base = java.text.Normalizer.normalize(input.trim(), java.text.Normalizer.Form.NFC)
        if (base.endsWith(extension, ignoreCase = true)) base = base.dropLast(extension.length).trim()
        if (base.isBlank() || base.startsWith('.') || base.endsWith('.') ||
            base.any { it == '/' || it == '\\' || it.isISOControl() } || base.toByteArray(Charsets.UTF_8).size > 200 ||
            base.toByteArray(Charsets.UTF_8).toString(Charsets.UTF_8) != base) return null
        return base + extension
    }
}
