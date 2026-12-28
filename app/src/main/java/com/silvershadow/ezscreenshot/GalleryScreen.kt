package com.silvershadow.ezscreenshot

import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.paging.LoadState
import androidx.paging.compose.collectAsLazyPagingItems
import androidx.paging.compose.itemKey
import kotlinx.coroutines.*

private var sharedIndex: GalleryIndex? = null

/** The grid and viewer share one bounded paging stream; neither materializes the whole library. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun GalleryScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val index = remember { synchronized(GalleryIndex::class.java) {
        sharedIndex ?: GalleryIndex(context.applicationContext).also { sharedIndex = it }
    } }
    val captures = index.pages.collectAsLazyPagingItems()
    val indexing by index.indexing.collectAsState()
    val indexFailed by index.failed.collectAsState()
    val scope = rememberCoroutineScope()
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val snackbar = remember { SnackbarHostState() }
    val grid = rememberLazyGridState()
    var viewerStart by rememberSaveable { mutableStateOf<Int?>(null) }
    var showHelp by remember { mutableStateOf(false) }
    var selecting by rememberSaveable { mutableStateOf(false) }
    // Selection stores only explicitly selected snapshots, never all library metadata.
    val selectionSaver = remember { listSaver<Map<String,CaptureStore.Item>,String>(
        save = { items -> items.values.take(100).flatMap {
            listOf(it.uri.toString(),it.name,it.date.toString(),it.isVideo.toString(),it.durationMs?.toString() ?: "")
        } },
        restore = { values -> values.chunked(5).take(100).mapNotNull { fields ->
            if(fields.size != 5) null else {
                val uri = android.net.Uri.parse(fields[0])
                if(uri.scheme != "content" || uri.authority !in setOf(android.provider.MediaStore.AUTHORITY,context.packageName+".files")) null
                else CaptureStore.Item(uri,fields[1],fields[2].toLongOrNull() ?: 0L,fields[3]=="true",fields[4].toLongOrNull())
            }
        }.associateBy { it.uri.toString() } }
    ) }
    var selected by rememberSaveable(stateSaver = selectionSaver) { mutableStateOf<Map<String,CaptureStore.Item>>(emptyMap()) }
    var confirmDelete by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    val failed = indexFailed || captures.loadState.refresh is LoadState.Error || captures.loadState.append is LoadState.Error
    DisposableEffect(index,lifecycle) {
        val job = scope.launch { lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            val observer = index.observe(this)
            try { awaitCancellation() } finally { observer.close() }
        } }
        onDispose { job.cancel(); GalleryThumbnails.clearMemory() }
    }
    // Refresh selected metadata by URI after rename/deletion without disturbing unrelated choices.
    LaunchedEffect(indexing) {
        if(!indexing && selected.isNotEmpty()) selected = selected.keys.mapNotNull { key ->
            index.find(android.net.Uri.parse(key))?.let { key to it }
        }.toMap()
    }
    fun message(text: String) { scope.launch { snackbar.showSnackbar(text) } }
    fun toggle(item: CaptureStore.Item) {
        val id = item.uri.toString()
        if(id in selected) selected = selected - id
        else if(selected.size < 100) selected = selected + (id to item)
        else message(context.getString(R.string.gallery_selection_limit))
    }
    fun runSelected(delete: Boolean) {
        val items = selected.values.toList()
        busy = true; confirmDelete = false
        scope.launch {
            try {
                val count = withContext(Dispatchers.IO) { items.count {
                    if(delete) CaptureStore.delete(context,it.uri)
                    else !CaptureStore.isGallery(it.uri) && CaptureStore.exportToGallery(context,it)
                } }
                selecting = false; selected = emptyMap()
                message(if(count==0) context.getString(if(delete) R.string.gallery_delete_failed else R.string.export_failed)
                    else context.getString(if(delete) R.string.deleted_captures else R.string.gallery_exported,count))
            } finally { busy = false }
        }
    }
    BackHandler { if(selecting && !busy) {selecting=false;selected=emptyMap()} else if(!busy) onBack() }
    Scaffold(snackbarHost={SnackbarHost(snackbar)},topBar={
        TopAppBar(title={Text(stringResource(R.string.gallery))},navigationIcon={
            IconButton(onClick=onBack,enabled=!busy) {Icon(Icons.AutoMirrored.Filled.ArrowBack,stringResource(R.string.back))}
        },actions={
            TextButton(onClick={selecting=!selecting;selected=emptyMap()},enabled=!busy) {
                Text(stringResource(if(selecting) R.string.cancel else R.string.select))
            }
        })
    }) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            Text(stringResource(R.string.your_captures,captures.itemCount),Modifier.padding(horizontal=16.dp))
            if(indexing) LinearProgressIndicator(Modifier.fillMaxWidth())
            if(failed) Row(Modifier.fillMaxWidth().padding(12.dp),verticalAlignment=Alignment.CenterVertically) {
                Text(stringResource(R.string.gallery_load_failed),Modifier.weight(1f))
                TextButton(onClick={index.retry();captures.retry()}) {Text(stringResource(R.string.gallery_retry))}
            }
            if(selecting) {
                Text(stringResource(R.string.selected_count,selected.size),Modifier.padding(horizontal=16.dp))
                Row(Modifier.fillMaxWidth().padding(horizontal=12.dp),horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                    FilledTonalButton(onClick={if(!shareCaptures(context,selected.values.map {it.uri})) message(context.getString(R.string.share_failed))},
                        enabled=selected.isNotEmpty()&&!busy,modifier=Modifier.weight(1f)) {Text(stringResource(R.string.action_share))}
                    OutlinedButton(onClick={confirmDelete=true},enabled=selected.isNotEmpty()&&!busy,modifier=Modifier.weight(1f)) {Text(stringResource(R.string.action_delete))}
                }
                val canExport=selected.values.any {!CaptureStore.isGallery(it.uri)}
                TextButton(onClick={runSelected(false)},enabled=canExport&&!busy,modifier=Modifier.fillMaxWidth()) {Text(stringResource(R.string.save_to_gallery))}
                if(selected.isNotEmpty()&&!canExport) Text(stringResource(R.string.export_already_public),Modifier.padding(horizontal=16.dp))
                if(busy) LinearProgressIndicator(Modifier.fillMaxWidth())
            }
            if(captures.itemCount==0) Box(Modifier.weight(1f).fillMaxWidth(),contentAlignment=Alignment.Center) {
                if(indexing || captures.loadState.refresh is LoadState.Loading) CircularProgressIndicator()
                else Column(horizontalAlignment=Alignment.CenterHorizontally) {
                    Text(stringResource(R.string.no_captures_title))
                    Text(stringResource(R.string.no_captures_body),Modifier.padding(16.dp))
                    TextButton(onClick={showHelp=true}) {Text(stringResource(R.string.settings_how_it_works))}
                }
            } else LazyVerticalGrid(columns=GridCells.Adaptive(150.dp),state=grid,modifier=Modifier.weight(1f),
                contentPadding=PaddingValues(12.dp),horizontalArrangement=Arrangement.spacedBy(10.dp),verticalArrangement=Arrangement.spacedBy(10.dp)) {
                items(count=captures.itemCount,key=captures.itemKey { it.uri.toString() },contentType={"capture"}) { position ->
                    val item = captures[position]
                    if(item==null) Box(Modifier.fillMaxWidth().aspectRatio(3f/4f),contentAlignment=Alignment.Center) {CircularProgressIndicator()}
                    else CaptureCard(item,Modifier.fillMaxWidth(),selecting,item.uri.toString() in selected,
                        onClick={if(!busy) {if(selecting) toggle(item) else viewerStart=position}},
                        onLongClick={if(!busy) {selecting=true;toggle(item)}})
                }
            }
        }
    }
    viewerStart?.let { start -> if(captures.itemCount>0) CaptureViewer(captures,start.coerceIn(0,captures.itemCount-1),
        onDismiss={viewerStart=null},onDeleted={viewerStart=null;message(it)}) else viewerStart=null }
    if(showHelp) HelpDialog(Build.VERSION.SDK_INT<34&&HelperAccess.method!=HelperAccess.Method.Standard) {showHelp=false}
    if(confirmDelete) AlertDialog(onDismissRequest={confirmDelete=false},title={Text(stringResource(R.string.delete_selected_title,selected.size))},
        text={Text(stringResource(R.string.delete_selected_body))},confirmButton={TextButton(onClick={runSelected(true)}) {Text(stringResource(R.string.action_delete))}},
        dismissButton={TextButton(onClick={confirmDelete=false}) {Text(stringResource(R.string.cancel))}})
}
