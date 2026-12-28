package com.silvershadow.ezscreenshot

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow

@Composable
internal fun ViewerActionText(label: String) {
    val style = MaterialTheme.typography.labelLarge
    val density = LocalDensity.current
    val measurer = rememberTextMeasurer(cacheSize = 16)
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val width = constraints.maxWidth
        val fitted = remember(label, width, style, density.density, density.fontScale, measurer) {
            sequenceOf(1f, .93f, .86f).mapNotNull { scale ->
                val candidateStyle = style.copy(fontSize = style.fontSize * scale)
                ActionLabelLayout.wrap(label, width) { value ->
                    measurer.measure(AnnotatedString(value), candidateStyle, softWrap = false, maxLines = 1).size.width
                }?.let { Triple(it, candidateStyle, true) }
            }.firstOrNull() ?: Triple(label, style.copy(fontSize = style.fontSize * .86f), false)
        }
        Text(
            fitted.first,
            Modifier.fillMaxWidth().clearAndSetSemantics { text = AnnotatedString(label) },
            style = fitted.second,
            textAlign = TextAlign.Center,
            // Newlines above occur only at spaces. A too-long whole word can ellipsize, never split.
            softWrap = false,
            maxLines = 2,
            overflow = if (fitted.third) TextOverflow.Clip else TextOverflow.Ellipsis,
        )
    }
}
