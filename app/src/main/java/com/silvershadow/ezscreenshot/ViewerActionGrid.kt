package com.silvershadow.ezscreenshot

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp

/** Select columns by usable width AND real translated words, not phone pixels or model names. */
internal object ViewerActionPolicy {
    fun columns(widthDp: Float, labelsFit: (Int) -> Boolean): Int =
        listOf(4, 2).firstOrNull { count ->
            widthDp >= (if (count == 4) 680f else 280f) && labelsFit(count)
        } ?: 1
}

@Composable
internal fun ViewerActionGrid(labels: List<String>, enabled: Boolean, actionEnabled: (Int) -> Boolean = { true }, onAction: (Int) -> Unit) {
    val density = LocalDensity.current
    val direction = LocalLayoutDirection.current
    val style = MaterialTheme.typography.labelLarge
    val measurer = rememberTextMeasurer(cacheSize = 32)
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val widthPx = constraints.maxWidth
        val measured = remember(labels, widthPx, density.density, density.fontScale, direction, style, measurer) {
            fun fit(columns: Int): List<ViewerActionLabel> {
                val textWidth = with(density) {
                    ((maxWidth - 32.dp - 8.dp * (columns - 1)) / columns - 24.dp).roundToPx()
                }.coerceAtLeast(1)
                return labels.map { label ->
                    sequenceOf(1f, .93f, .86f).mapNotNull { scale ->
                        val candidate = style.copy(fontSize = style.fontSize * scale)
                        ActionLabelLayout.wrap(label, textWidth) { value ->
                            measurer.measure(AnnotatedString(value), candidate, softWrap = false, maxLines = 1).size.width
                        }?.let { wrapped ->
                            val height = measurer.measure(AnnotatedString(wrapped), candidate, softWrap = false, maxLines = 2).size.height
                            ViewerActionLabel(label, wrapped, candidate, height, true)
                        }
                    }.firstOrNull() ?: ViewerActionLabel(label, label, style,
                        measurer.measure(AnnotatedString(label), style, softWrap = false, maxLines = 1).size.height, false)
                }
            }
            val candidates = mutableMapOf<Int, List<ViewerActionLabel>>()
            val columns = ViewerActionPolicy.columns(maxWidth.value) { count ->
                candidates.getOrPut(count) { fit(count) }.all { it.fits }
            }
            columns to candidates.getOrPut(columns) { fit(columns) }
        }
        // Actual measured text, including fallback font metrics, sets a shared minimum height.
        // No fixed dp height derived only from an assumed Latin line height.
        val actionHeight = with(density) { measured.second.maxOf { it.heightPx }.toDp() + 16.dp }
            .coerceAtLeast(48.dp)
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            measured.second.chunked(measured.first).forEachIndexed { row, actions ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    actions.forEachIndexed { column, label ->
                        val index = row * measured.first + column
                        val modifier = Modifier.weight(1f).height(actionHeight)
                        if (index == labels.lastIndex - 1) {
                            Button(onClick = { onAction(index) }, enabled = enabled && actionEnabled(index), modifier = modifier,
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)) { ViewerActionText(label) }
                        } else {
                            val destructive = index == labels.lastIndex
                            val ink = if (destructive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                            OutlinedButton(onClick = { onAction(index) }, enabled = enabled && actionEnabled(index), modifier = modifier,
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = ink),
                                border = BorderStroke(1.dp, if (destructive) ink else MaterialTheme.colorScheme.outline)) {
                                ViewerActionText(label)
                            }
                        }
                    }
                    repeat(measured.first - actions.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}
