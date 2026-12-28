package com.silvershadow.ezscreenshot

/** Explicit word-boundary wrapping: never split a long word to leave a trailing letter. */
internal object ActionLabelLayout {
    fun wrap(text: String, width: Int, measure: (String) -> Int): String? {
        if (width <= 0) return null
        val words = text.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
        if (words.isEmpty()) return ""
        val lines = mutableListOf<String>()
        var line = ""
        for (word in words) {
            if (measure(word) > width) return null
            val candidate = if (line.isEmpty()) word else "$line $word"
            if (measure(candidate) <= width) line = candidate
            else {
                lines += line
                if (lines.size >= 2) return null
                line = word
            }
        }
        return (lines + line).joinToString("\n")
    }
}
