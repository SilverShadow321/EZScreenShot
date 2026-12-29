package com.silvershadow.ezscreenshot

import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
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
    var viewerUri by rememberSaveable { mutableStateOf<String?>(null) }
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
    var selectionToken by rememberSaveable { mutableStateOf<String?>(null) }
    var selectionRevision by remember { mutableIntStateOf(0) }
    var allStats by remember { mutableStateOf(GallerySelectionStats()) }
    var selectedLoaded by remember { mutableStateOf<Set<String>>(emptySet()) }
    var confirmDelete by remember { mutableStateOf(false) }
    var selectionMenu by remember { mutableStateOf(false) }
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
        if(!indexing && selectionToken == null && selected.isNotEmpty()) selected = selected.keys.mapNotNull { key ->
            index.find(android.net.Uri.parse(key))?.let { key to it }
        }.toMap()
    }
    val loadedUris = captures.itemSnapshotList.items.map { it.uri.toString() }
    LaunchedEffect(selectionToken, selectionRevision, indexing, loadedUris) {
        val token = selectionToken
        if(token == null) { allStats = GallerySelectionStats(); selectedLoaded = emptySet() }
        else try {
            allStats = index.selectionStats(token)
            selectedLoaded = index.selectionMembers(token, loadedUris)
        } catch(e: CancellationException) { throw e }
        catch(_: Exception) {
            allStats = GallerySelectionStats(); selectedLoaded = emptySet()
            snackbar.showSnackbar(context.getString(R.string.gallery_load_failed))
        }
    }
    val selectedCount = if(selectionToken == null) selected.size else allStats.count
    val allChosen = if(selectionToken == null) selectedCount > 0 && selectedCount == captures.itemCount
        else allStats.includesAll(captures.itemCount)
    fun message(text: String) { scope.launch { snackbar.showSnackbar(text) } }
    fun clearSelected() {
        val token = selectionToken
        selectionToken = null; selected = emptyMap(); selectedLoaded = emptySet(); allStats = GallerySelectionStats()
        if(token != null) scope.launch {
            try { index.clearSelection(token) } catch(e: CancellationException) { throw e } catch(_: Exception) { }
        }
    }
    fun toggleAll(checked: Boolean) {
        if(busy) return
        if(!checked) { clearSelected(); return }
        busy = true
        scope.launch {
            try {
                val token = java.util.UUID.randomUUID().toString()
                val stats = index.selectAllSnapshot(token)
                selected = emptyMap(); allStats = stats; selectionToken = token; selectionRevision++
            } catch(e: CancellationException) { throw e }
            catch(_: Exception) { message(context.getString(R.string.gallery_load_failed)) }
            finally { busy = false }
        }
    }
    fun toggle(item: CaptureStore.Item) {
        val id = item.uri.toString()
        val token = selectionToken
        if(token != null) {
            busy = true
            scope.launch {
                try { index.toggleSelection(token, item.uri); selectionRevision++ }
                catch(e: CancellationException) { throw e }
                catch(_: Exception) { message(context.getString(R.string.gallery_load_failed)) }
                finally { busy = false }
            }
            return
        }
        if(id in selected) selected = selected - id
        else if(selected.size < CaptureSharing.MAX_ITEMS) selected = selected + (id to item)
        else message(context.getString(R.string.gallery_selection_limit))
    }
    fun runSelected(delete: Boolean) {
        if(busy) return
        val items = selected.values.toList()
        val token = selectionToken
        busy = true; confirmDelete = false
        scope.launch {
            try {
                val action: (CaptureStore.Item) -> Boolean = {
                    if(delete) CaptureStore.delete(context,it.uri)
                    else !CaptureStore.isGallery(it.uri) && CaptureStore.exportToGallery(context,it)
                }
                val count = if(token != null) index.processSelection(token, action)
                    else withContext(Dispatchers.IO) { items.count { currentCoroutineContext().ensureActive(); action(it) } }
                selecting = false; clearSelected()
                message(if(count==0) context.getString(if(delete) R.string.gallery_delete_failed else R.string.export_failed)
                    else context.getString(if(delete) R.string.deleted_captures else R.string.gallery_exported,count))
            } catch(e: CancellationException) { throw e }
            catch(_: Exception) { message(context.getString(R.string.gallery_action_failed)) }
            finally { busy = false; selectionRevision++ }
        }
    }
    fun shareSelected() {
        if(busy) return
        val token = selectionToken
        val items = selected.values.toList()
        busy = true
        scope.launch {
            try {
                val uris = (if(token == null) items else index.selectionBatch(token, limit = CaptureSharing.MAX_ITEMS + 1)).map { it.uri }
                if(uris.size>CaptureSharing.MAX_ITEMS) message(context.getString(R.string.gallery_share_limit))
                else if(uris.isEmpty()) message(context.getString(R.string.share_failed))
                else if(!shareCaptures(context, uris)) message(context.getString(R.string.share_failed))
            } catch(e: CancellationException) { throw e }
            catch(_: Exception) { message(context.getString(R.string.share_failed)) }
            finally { busy = false }
        }
    }
    fun backFromGrid() {
        when(GalleryNavigation.back(selecting,busy)) {
            GalleryNavigation.Back.Ignore -> Unit
            GalleryNavigation.Back.CancelSelection -> {selecting=false;clearSelected()}
            GalleryNavigation.Back.Home -> onBack()
        }
    }
    // Paging starts with zero rows during recreation; that is not a request to close the viewer.
    val viewing = viewerStart != null
    BackHandler(enabled = !viewing) { backFromGrid() }
    if (viewing) {
        CaptureViewer(captures, viewerStart!!, viewerUri, index,
            onLocationChanged={uri,position -> viewerUri=uri;viewerStart=position},
            onDismiss={viewerStart=null;viewerUri=null},
            onDeleted={viewerStart=null;viewerUri=null;message(it)})
    } else {
    Scaffold(snackbarHost={SnackbarHost(snackbar)},topBar={
        TopAppBar(modifier=recordingHeaderModifier(),title={Text(stringResource(if(selecting) R.string.selected_count else R.string.gallery, selectedCount),
            maxLines=1,overflow=TextOverflow.Ellipsis)},navigationIcon={
            IconButton(onClick=::backFromGrid,enabled=!busy) {Icon(Icons.AutoMirrored.Filled.ArrowBack,stringResource(R.string.back))}
        },actions={
            IconButton(onClick={if(!busy) {selecting=!selecting;clearSelected()}},enabled=!busy) {
                Icon(Icons.Default.CheckCircle,stringResource(if(selecting) R.string.cancel else R.string.select),
                    tint=if(selecting) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface)
            }
            AppCloseButton(enabled=!busy)
        })
    }) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            if(!selecting) Text(stringResource(R.string.your_captures,captures.itemCount),Modifier.padding(horizontal=16.dp))
            if(indexing) LinearProgressIndicator(Modifier.fillMaxWidth())
            if(failed) Row(Modifier.fillMaxWidth().padding(12.dp),verticalAlignment=Alignment.CenterVertically) {
                Text(stringResource(R.string.gallery_load_failed),Modifier.weight(1f))
                TextButton(onClick={index.retry();captures.retry()}) {Text(stringResource(R.string.gallery_retry))}
            }
            if(selecting) {
                // One compact row, not a multi-row action panel that shifts the grid half a screen.
                Row(Modifier.fillMaxWidth().heightIn(min=56.dp).padding(horizontal=12.dp),verticalAlignment=Alignment.CenterVertically) {
                    Text(stringResource(if(allChosen) R.string.gallery_unselect_all else R.string.gallery_select_all),
                        Modifier.weight(1f),maxLines=1,overflow=TextOverflow.Ellipsis)
                    Switch(checked=allChosen,onCheckedChange={toggleAll(it)},enabled=!busy&&captures.itemCount>0,
                        modifier=Modifier.semantics { contentDescription=context.getString(R.string.gallery_select_all) })
                    Box {
                        IconButton(onClick={selectionMenu=true},enabled=!busy) {
                            Icon(Icons.Default.MoreVert,stringResource(R.string.gallery_selection_actions))
                        }
                        DropdownMenu(expanded=selectionMenu,onDismissRequest={selectionMenu=false}) {
                            DropdownMenuItem(text={Text(stringResource(R.string.action_share))},
                                enabled=!busy&&CaptureSharing.canShare(selectedCount),
                                onClick={selectionMenu=false;shareSelected()})
                            if(selectedCount>CaptureSharing.MAX_ITEMS) Text(stringResource(R.string.gallery_share_limit),Modifier.widthIn(max=280.dp).padding(12.dp))
                            DropdownMenuItem(text={Text(stringResource(R.string.action_delete))},enabled=selectedCount>0&&!busy,
                                onClick={selectionMenu=false;confirmDelete=true})
                            val canExport=if(selectionToken == null) selected.values.any {!CaptureStore.isGallery(it.uri)} else allStats.privateCount>0
                            DropdownMenuItem(text={Text(stringResource(R.string.save_to_gallery))},enabled=canExport&&!busy,
                                onClick={selectionMenu=false;runSelected(false)})
                            if(selectedCount>0&&!canExport) Text(stringResource(R.string.export_already_public),Modifier.widthIn(max=280.dp).padding(12.dp))
                        }
                    }
                }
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
                    else CaptureCard(item,Modifier.fillMaxWidth(),selecting,if(selectionToken == null) item.uri.toString() in selected else item.uri.toString() in selectedLoaded,
                        onClick={if(!busy) {if(selecting) toggle(item) else {viewerUri=item.uri.toString();viewerStart=position}}},
                        onLongClick={if(!busy) {selecting=true;toggle(item)}})
                }
            }
        }
    }
    }
    if(showHelp) HelpDialog(Build.VERSION.SDK_INT<34&&HelperAccess.method!=HelperAccess.Method.Standard) {showHelp=false}
    if(confirmDelete) AlertDialog(onDismissRequest={confirmDelete=false},title={Text(stringResource(R.string.delete_selected_title,selectedCount))},
        text={Text(stringResource(R.string.delete_selected_body))},
        confirmButton={DialogActionButton(stringResource(R.string.action_delete),onClick={runSelected(true)},destructive=true)},
        dismissButton={DialogActionButton(stringResource(R.string.cancel),onClick={confirmDelete=false})})
}
