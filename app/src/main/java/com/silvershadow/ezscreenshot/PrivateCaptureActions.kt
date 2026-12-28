package com.silvershadow.ezscreenshot

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.Dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** All actions share one inset-safe footer; small windows/large fonts can scroll, not clip. */
@Composable
internal fun CaptureViewerActions(
    item: CaptureStore.Item?,
    onChanged: (String) -> Unit,
    onShare: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // Reserve two text lines at the user's font scale for every action, even one-line labels.
    val actionHeight = (with(LocalDensity.current) {
        MaterialTheme.typography.labelLarge.lineHeight.toDp() * 2
    } + 24.dp).coerceAtLeast(52.dp)
    Surface(color = MaterialTheme.colorScheme.surface, tonalElevation = 2.dp) {
        Column(modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
            item?.let { CaptureItemActions(it, onChanged, actionHeight) }
            Row(
                Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Button(onClick = onShare, enabled = item != null,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    modifier = Modifier.weight(1f).height(actionHeight)) {
                    Text(stringResource(R.string.viewer_share), style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center,
                        maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
                OutlinedButton(onClick = onDelete, enabled = item != null,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.error),
                    modifier = Modifier.weight(1f).height(actionHeight)) {
                    Text(stringResource(R.string.action_delete), style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center,
                        maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

/** Rename either owned storage location; exporting a private copy keeps the original. */
@Composable
internal fun CaptureItemActions(item: CaptureStore.Item, onChanged: (String) -> Unit, actionHeight: Dp) {
    val isPublic = CaptureStore.isGallery(item.uri)
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var rename by remember(item.uri) { mutableStateOf(false) }
    var export by remember(item.uri) { mutableStateOf(false) }
    var name by remember(item.uri, item.name) { mutableStateOf(item.name.substringBeforeLast('.')) }
    var working by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            Text(item.name, Modifier.weight(1f), style = MaterialTheme.typography.bodySmall,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
            StorageBadge(isPublic, Modifier.padding(start = 8.dp, top = 4.dp, bottom = 4.dp))
        }
        // Long translated file-action verbs need the full width, not half of a four-button grid.
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { failed = false; rename = true }, enabled = !working,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                modifier = Modifier.fillMaxWidth().height(actionHeight)) {
                Text(stringResource(R.string.rename_capture), style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center,
                    maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            if (!isPublic) OutlinedButton(onClick = { failed = false; export = true }, enabled = !working,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                modifier = Modifier.fillMaxWidth().height(actionHeight)) {
                Text(stringResource(R.string.export_gallery), style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center,
                    maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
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
                val rtl = androidx.compose.ui.platform.LocalLayoutDirection.current == androidx.compose.ui.unit.LayoutDirection.Rtl
                val extension = androidx.core.text.BidiFormatter.getInstance(rtl).unicodeWrap(
                    if (item.isVideo) ".mp4" else ".png", androidx.core.text.TextDirectionHeuristicsCompat.LTR)
                Text(stringResource(R.string.rename_hint, extension), style = MaterialTheme.typography.bodySmall)
                if (failed) Text(stringResource(R.string.rename_failed), color = MaterialTheme.colorScheme.error)
            }
        },
        confirmButton = {
            TextButton(enabled = !working && CaptureNames.filename(name, item.isVideo) != null, onClick = {
                working = true
                scope.launch {
                    val ok = withContext(Dispatchers.IO) { CaptureStore.rename(context, item, name) }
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
