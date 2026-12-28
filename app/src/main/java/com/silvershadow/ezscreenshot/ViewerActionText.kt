package com.silvershadow.ezscreenshot

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow

/** Measured with the same width/style used to size the entire action row. */
internal data class ViewerActionLabel(
    val original: String,
    val wrapped: String,
    val style: TextStyle,
    val heightPx: Int,
    val fits: Boolean,
)

@Composable
internal fun ViewerActionText(label: ViewerActionLabel) {
    Text(
        label.wrapped,
        Modifier.fillMaxWidth().clearAndSetSemantics { text = AnnotatedString(label.original) },
        style = label.style,
        textAlign = TextAlign.Center,
        // Newlines occur only at spaces, never inside a word or before its last letter.
        softWrap = false,
        maxLines = 2,
        overflow = if (label.fits) TextOverflow.Clip else TextOverflow.Ellipsis,
    )
}
