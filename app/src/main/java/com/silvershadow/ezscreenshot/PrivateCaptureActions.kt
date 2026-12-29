package com.silvershadow.ezscreenshot

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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

/** All actions share one inset-safe footer; small windows/large fonts can scroll, not clip. */
@Composable
internal fun CaptureViewerActions(
    item: CaptureStore.Item?,
    onChanged: (CaptureStore.Item, String) -> Unit,
    onShare: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val isPublic = item?.let { CaptureStore.isGallery(it.uri) } ?: true
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var rename by remember(item?.uri) { mutableStateOf(false) }
    var export by remember(item?.uri) { mutableStateOf(false) }
    var name by remember(item?.uri, item?.name) { mutableStateOf(item?.name?.substringBeforeLast('.') ?: "") }
    var working by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    val labels = buildList {
        add(stringResource(R.string.rename_capture))
        if (!isPublic) add(stringResource(R.string.export_gallery))
        add(stringResource(R.string.viewer_share))
        add(stringResource(R.string.action_delete))
    }
    Surface(color = MaterialTheme.colorScheme.surface, tonalElevation = 2.dp) {
        Column(modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(bottom = 12.dp)) {
            item?.let {
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                    verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                    Text(it.name, Modifier.weight(1f), style = MaterialTheme.typography.bodySmall,
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                    StorageBadge(isPublic, Modifier.padding(start = 8.dp))
                }
            }
            ViewerActionGrid(labels, enabled = enabled && item != null && !working) { index ->
                when (index) {
                    0 -> { failed = false; rename = true }
                    labels.lastIndex -> onDelete()
                    labels.lastIndex - 1 -> onShare()
                    else -> { failed = false; export = true }
                }
            }
        }
    }
    if (rename && item != null) AlertDialog(
        onDismissRequest = { if (!working) rename = false },
        title = { Text(stringResource(R.string.rename_capture)) },
        text = {
            Column {
                OutlinedTextField(value = name, onValueChange = { name = it.take(200); failed = false }, singleLine = true,
                    enabled = !working, isError = failed || CaptureNames.filename(name, item.isVideo) == null,
                    label = { Text(stringResource(R.string.capture_name)) })
                val rtl = androidx.compose.ui.platform.LocalLayoutDirection.current == androidx.compose.ui.unit.LayoutDirection.Rtl
                val extension = androidx.core.text.BidiFormatter.getInstance(rtl).unicodeWrap(
                    if (item.isVideo) ".mp4" else ".png", androidx.core.text.TextDirectionHeuristicsCompat.LTR)
                Text(stringResource(R.string.rename_hint, extension), style = MaterialTheme.typography.bodySmall)
                if (failed) Text(stringResource(R.string.rename_failed), color = MaterialTheme.colorScheme.error)
            }
        },
        confirmButton = {
            DialogActionButton(label = stringResource(R.string.rename_capture),
                enabled = !working && CaptureNames.filename(name, item.isVideo) != null, onClick = {
                working = true
                scope.launch {
                    val renamed = withContext(Dispatchers.IO) { CaptureStore.renameWithResult(context, item, name) }
                    working = false
                    if (renamed != null) { rename = false; onChanged(renamed,context.getString(R.string.rename_done)) } else failed = true
                }
            })
        },
        dismissButton = { DialogActionButton(stringResource(R.string.viewer_cancel), enabled = !working, onClick = { rename = false }) },
    )
    if (export && item != null) AlertDialog(
        onDismissRequest = { if (!working) export = false },
        title = { Text(stringResource(R.string.export_gallery)) },
        text = { Text(stringResource(if (failed) R.string.export_failed else R.string.export_warning)) },
        confirmButton = {
            DialogActionButton(label = stringResource(if (working) R.string.exporting else R.string.export_gallery), enabled = !working, onClick = {
                working = true
                scope.launch {
                    val ok = withContext(Dispatchers.IO) { CaptureStore.exportToGallery(context, item) }
                    working = false
                    if (ok) { export = false; onChanged(item,context.getString(R.string.export_done)) } else failed = true
                }
            })
        },
        dismissButton = { DialogActionButton(stringResource(R.string.viewer_cancel), enabled = !working, onClick = { export = false }) },
    )
}
