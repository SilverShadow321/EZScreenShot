package com.silvershadow.ezscreenshot

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Private-only operations. Export keeps the original, rename never overwrites another capture. */
@Composable
internal fun PrivateCaptureActions(item: CaptureStore.Item, onChanged: (String) -> Unit) {
    if (CaptureStore.isGallery(item.uri)) return
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var rename by remember(item.uri) { mutableStateOf(false) }
    var export by remember(item.uri) { mutableStateOf(false) }
    var name by remember(item.uri) { mutableStateOf(item.name.substringBeforeLast('.')) }
    var working by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
        Text(item.name, style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { failed = false; rename = true }, enabled = !working, modifier = Modifier.weight(1f)) { Text(stringResource(R.string.rename_capture)) }
            OutlinedButton(onClick = { failed = false; export = true }, enabled = !working, modifier = Modifier.weight(1f)) { Text(stringResource(R.string.export_gallery)) }
        }
    }
    if (rename) AlertDialog(
        onDismissRequest = { if (!working) rename = false },
        title = { Text(stringResource(R.string.rename_capture)) },
        text = {
            Column {
                OutlinedTextField(value = name, onValueChange = { name = it.take(200); failed = false }, singleLine = true,
                    enabled = !working, isError = failed || CaptureNames.filename(name, item.isVideo) == null,
                    label = { Text(stringResource(R.string.capture_name)) })
                Text(stringResource(R.string.rename_hint, if (item.isVideo) ".mp4" else ".png"), style = MaterialTheme.typography.bodySmall)
                if (failed) Text(stringResource(R.string.rename_failed), color = MaterialTheme.colorScheme.error)
            }
        },
        confirmButton = {
            TextButton(enabled = !working && CaptureNames.filename(name, item.isVideo) != null, onClick = {
                working = true
                scope.launch {
                    val ok = withContext(Dispatchers.IO) { CaptureStore.renamePrivate(context, item, name) }
                    working = false
                    if (ok) { rename = false; onChanged(context.getString(R.string.rename_done)) } else failed = true
                }
            }) { Text(stringResource(R.string.rename_capture)) }
        },
        dismissButton = { TextButton(enabled = !working, onClick = { rename = false }) { Text(stringResource(R.string.viewer_cancel)) } },
    )
    if (export) AlertDialog(
        onDismissRequest = { if (!working) export = false },
        title = { Text(stringResource(R.string.export_gallery)) },
        text = { Text(stringResource(if (failed) R.string.export_failed else R.string.export_warning)) },
        confirmButton = {
            TextButton(enabled = !working, onClick = {
                working = true
                scope.launch {
                    val ok = withContext(Dispatchers.IO) { CaptureStore.exportToGallery(context, item) }
                    working = false
                    if (ok) { export = false; onChanged(context.getString(R.string.export_done)) } else failed = true
                }
            }) { Text(stringResource(if (working) R.string.exporting else R.string.export_gallery)) }
        },
        dismissButton = { TextButton(enabled = !working, onClick = { export = false }) { Text(stringResource(R.string.viewer_cancel)) } },
    )
}
