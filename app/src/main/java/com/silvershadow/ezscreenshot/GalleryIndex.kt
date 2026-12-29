package com.silvershadow.ezscreenshot

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.database.ContentObserver
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import android.net.Uri
import android.os.FileObserver
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import androidx.paging.*
import kotlinx.coroutines.*
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.File
import java.nio.file.Files
import java.util.Collections
import java.util.WeakHashMap

/** Persistent metadata-only cache. No capture bytes or video decoders are used during listing.
 * Observers and the worker exist only while Gallery is STARTED. A provider without row IDs uses
 * generation-based metadata deltas and a lightweight ID reconciliation, not a media rescan. */
internal class GalleryIndex(context: Context) : SQLiteOpenHelper(context.applicationContext,
    File(context.noBackupFilesDir, "gallery-index.db").path, null, 1) {
    private val app = context.applicationContext
    // The registry must not keep a cancelled grid/viewer paging generation alive.
    private val sources = Collections.synchronizedSet(Collections.newSetFromMap(WeakHashMap<GallerySource,Boolean>()))
    private fun invalidatePages() = synchronized(sources) { sources.toList() }.forEach { it.invalidate() }
    private val lock = Mutex()
    val indexing = MutableStateFlow(false)
    val failed = MutableStateFlow(false)
    val revision = MutableStateFlow(0L)
    private val syncJob = ThreadLocal<Job>()
    @Volatile private var refreshRequest: (() -> Unit)? = null
    @Volatile private var itemRefreshRequest: ((CaptureStore.Item,CaptureStore.Item) -> Unit)? = null
    val pages = Pager(PagingConfig(pageSize = PAGE, initialLoadSize = PAGE * 2,
        prefetchDistance = 12, maxSize = PAGE * 4, enablePlaceholders = true, jumpThreshold = PAGE * 3)) {
        GallerySource().also { source -> sources.add(source); source.registerInvalidatedCallback { sources.remove(source) } }
    }.flow

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE captures(uri TEXT PRIMARY KEY,name TEXT NOT NULL,date INTEGER NOT NULL,video INTEGER NOT NULL,duration INTEGER,source TEXT NOT NULL,size INTEGER NOT NULL DEFAULT 0)")
        db.execSQL("CREATE INDEX capture_order ON captures(date DESC,uri ASC)")
        db.execSQL("CREATE INDEX capture_name ON captures(source,name)")
        db.execSQL("CREATE TABLE versions(source TEXT PRIMARY KEY,version TEXT,generation INTEGER)")
        db.execSQL("CREATE TEMP TABLE IF NOT EXISTS seen(uri TEXT PRIMARY KEY)")
    }
    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
    override fun onOpen(db: SQLiteDatabase) {
        super.onOpen(db)
        db.execSQL("CREATE INDEX IF NOT EXISTS capture_name ON captures(source,name)")
        db.execSQL("CREATE TABLE IF NOT EXISTS gallery_selection(token TEXT NOT NULL,uri TEXT NOT NULL,date INTEGER NOT NULL,PRIMARY KEY(token,uri)) WITHOUT ROWID")
    }

    private fun put(db: SQLiteDatabase, item: CaptureStore.Item, source: String, size: Long = 0) {
        db.insertWithOnConflict("captures", null, ContentValues().apply {
            put("uri", item.uri.toString()); put("name", item.name); put("date", item.date)
            put("video", if (item.isVideo) 1 else 0); put("duration", item.durationMs)
            put("source", source); put("size", size)
        }, SQLiteDatabase.CONFLICT_REPLACE)
    }
    private fun read(cursor: Cursor) = CaptureStore.Item(Uri.parse(cursor.getString(0)), cursor.getString(1),
        cursor.getLong(2), cursor.getInt(3) != 0, if (cursor.isNull(4)) null else cursor.getLong(4))

    private inline fun transaction(job: Job?, body: () -> Unit) {
        syncJob.set(job)
        try {
            val db = writableDatabase
            db.beginTransaction()
            try { body(); db.setTransactionSuccessful() } finally { db.endTransaction() }
        } finally { syncJob.remove() }
    }

    suspend fun find(uri: Uri): CaptureStore.Item? = withContext(Dispatchers.IO) {
        readableDatabase.rawQuery("SELECT uri,name,date,video,duration FROM captures WHERE uri=?", arrayOf(uri.toString()))
            .use { if (it.moveToFirst()) read(it) else null }
    }

    /** Resolve one stable media ID without loading the library or decoding any media. */
    suspend fun positionOf(uri: Uri): Int? = withContext(Dispatchers.IO) { lock.withLock {
        val db = readableDatabase
        val date = db.rawQuery("SELECT date FROM captures WHERE uri=?", arrayOf(uri.toString()))
            .use { if(it.moveToFirst()) it.getLong(0) else null } ?: return@withLock null
        db.rawQuery("SELECT COUNT(*) FROM captures WHERE date>? OR (date=? AND uri<?)",
            arrayOf(date.toString(),date.toString(),uri.toString())).use { it.moveToFirst();it.getInt(0) }
    } }

    internal inner class GallerySource : PagingSource<Int, CaptureStore.Item>() {
        override val jumpingSupported = true
        override fun getRefreshKey(state: PagingState<Int, CaptureStore.Item>): Int? = state.anchorPosition?.let { (it / PAGE) * PAGE }
        override suspend fun load(params: LoadParams<Int>): LoadResult<Int, CaptureStore.Item> = withContext(Dispatchers.IO) {
            try {
                currentCoroutineContext().ensureActive()
                lock.withLock {
                val db = readableDatabase
                val total = db.rawQuery("SELECT COUNT(*) FROM captures", null).use { it.moveToFirst(); it.getInt(0) }
                val window = GalleryPaging.window(params.key,params.loadSize,total,params is LoadParams.Prepend)
                val offset = window.offset
                val result = db.rawQuery("SELECT uri,name,date,video,duration FROM captures ORDER BY date DESC,uri ASC LIMIT ? OFFSET ?",
                    arrayOf(window.count.toString(), offset.toString())).use { c -> buildList { while(c.moveToNext()) add(read(c)) } }
                LoadResult.Page(result, if (offset == 0) null else offset,
                    if (offset + result.size >= total) null else offset + result.size,
                    itemsBefore = offset, itemsAfter = maxOf(0, total - offset - result.size))
                }
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) { LoadResult.Error(e) }
        }
    }

    /** Start once per active Gallery lifecycle. Disposing cancels all queued/decoding work. */
    fun observe(scope: CoroutineScope): AutoCloseable {
        val trigger = Channel<Unit>(Channel.CONFLATED)
        val dirty = linkedSetOf<Uri>()
        val privateNames = linkedSetOf<String>()
        var reconcile = true
        val guard = Any()
        fun changed(uri: Uri? = null, name: String? = null) {
            synchronized(guard) {
                if (uri != null && uri.lastPathSegment?.toLongOrNull() != null &&
                    uri.pathSegments.any { it == "images" || it == "video" }) dirty.add(uri)
                else if (name != null) privateNames.add(name)
                else reconcile = true
                if (dirty.size + privateNames.size > 512) { dirty.clear(); privateNames.clear(); reconcile = true }
            }
            trigger.trySend(Unit)
        }
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean, uri: Uri?) = changed(uri)
        }
        app.contentResolver.registerContentObserver(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, true, observer)
        app.contentResolver.registerContentObserver(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, true, observer)
        val dir = File(app.filesDir, "captures").apply { mkdirs() }
        val files = object : FileObserver(dir, CLOSE_WRITE or DELETE or MOVED_FROM or MOVED_TO) {
            override fun onEvent(event: Int, path: String?) = changed(name = path)
        }.also { it.startWatching() }
        val job = scope.launch {
            for (unused in trigger) {
                delay(180) // Coalesce export/rename bursts; no periodic background polling.
                val work = synchronized(guard) { Triple(reconcile, dirty.toList(), privateNames.toList()).also {
                    reconcile = false; dirty.clear(); privateNames.clear()
                } }
                indexing.value = true
                try {
                    withContext(Dispatchers.IO) { lock.withLock {
                        transaction(currentCoroutineContext()[Job]) {
                            if(work.first) {
                                syncPublic(false); syncPublic(true); syncPrivate()
                            } else {
                                work.second.forEach { syncPublicRow(it) }
                                work.third.forEach { syncPrivateName(it) }
                            }
                        }
                        // Invalidate before readers acquire the index lock and see a new row count.
                        invalidatePages()
                        revision.value++
                    } }
                    failed.value = false
                } catch(e: CancellationException) { throw e }
                catch(e: Exception) {
                    failed.value = true
                    synchronized(guard) { reconcile = true } // A later event/retry must recover the entire rolled-back batch.
                }
                finally { indexing.value = false }
            }
        }
        val request: () -> Unit = { changed() }
        val requestItems: (CaptureStore.Item,CaptureStore.Item) -> Unit = { before,after ->
            for(item in listOf(before,after)) {
                if(CaptureStore.isGallery(item.uri)) changed(uri=item.uri) else changed(name=item.name)
            }
        }
        refreshRequest = request
        itemRefreshRequest = requestItems
        changed()
        return AutoCloseable {
            if(refreshRequest === request) refreshRequest = null
            if(itemRefreshRequest === requestItems) itemRefreshRequest = null
            app.contentResolver.unregisterContentObserver(observer); files.stopWatching(); trigger.close(); job.cancel()
        }
    }

    // Retry uses the active lifecycle worker, never a job that outlives a backgrounded Gallery.
    fun retry() { refreshRequest?.invoke() }
    /** User mutations already know their rows/files; do not rescan a large library for them. */
    fun refreshItem(before: CaptureStore.Item, after: CaptureStore.Item) { itemRefreshRequest?.invoke(before,after) }

    private fun collection(video: Boolean) = if(video) MediaStore.Video.Media.EXTERNAL_CONTENT_URI else MediaStore.Images.Media.EXTERNAL_CONTENT_URI
    private fun projection(video: Boolean) = arrayOf("_id", "_display_name", "date_added", "owner_package_name", "is_pending", "generation_modified") +
        if(video) arrayOf("duration") else emptyArray()
    private fun publicItem(c: Cursor, video: Boolean): CaptureStore.Item? {
        val name = c.getString(1) ?: return null
        if(c.getInt(4) != 0 || !(c.getString(3) == app.packageName || name.startsWith("Secure_"))) return null
        return CaptureStore.Item(ContentUris.withAppendedId(collection(video), c.getLong(0)), name, c.getLong(2) * 1000,
            video, if(video) c.getLong(6).takeIf { it > 0 } else null)
    }
    private fun syncPublicRow(uri: Uri) {
        val video = uri.pathSegments.contains("video")
        val item = try {
            app.contentResolver.query(uri, projection(video), null, null, null)?.use { if(it.moveToFirst()) publicItem(it,video) else null }
        } catch(_: SecurityException) { null } // Notifications can refer to another app's unreadable media.
        // Normalize provider external_primary aliases to stable collection IDs.
        val canonical = ContentUris.withAppendedId(collection(video), ContentUris.parseId(uri)).toString()
        if(item == null) writableDatabase.delete("captures", "uri=?", arrayOf(canonical))
        else put(writableDatabase,item,if(video) "videos" else "images")
    }
    private fun syncPublic(video: Boolean) {
        val db = writableDatabase
        val source = if(video) "videos" else "images"
        val version = MediaStore.getVersion(app, MediaStore.VOLUME_EXTERNAL_PRIMARY)
        // The generation belongs to a volume. Query primary-volume deltas; a version reset forces reconciliation.
        val generation = MediaStore.getGeneration(app, MediaStore.VOLUME_EXTERNAL_PRIMARY)
        val prior = db.rawQuery("SELECT version,generation FROM versions WHERE source=?", arrayOf(source)).use {
            if(it.moveToFirst()) it.getString(0) to it.getLong(1) else null
        }
        val full = prior == null || prior.first != version || generation < prior.second ||
            MediaStore.getExternalVolumeNames(app).any { it != MediaStore.VOLUME_EXTERNAL_PRIMARY }
        val owned = "(owner_package_name=? OR _display_name LIKE ?) AND is_pending=0"
        val selection = if(full) owned else "$owned AND generation_modified>?"
        val args = if(full) arrayOf(app.packageName,"Secure_%") else arrayOf(app.packageName,"Secure_%",prior!!.second.toString())
        app.contentResolver.query(collection(video),projection(video),selection,args,null)?.use { cursor ->
            while(cursor.moveToNext()) { syncJob.get()?.ensureActive()
                publicItem(cursor,video)?.let { put(db,it,source) } }
        } ?: error("MediaStore query failed")
        // Only IDs are reconciled for deletion; no thumbnail/duration extraction or full item list.
        db.execSQL("CREATE TEMP TABLE IF NOT EXISTS seen(uri TEXT PRIMARY KEY)"); db.delete("seen",null,null)
        val insert = db.compileStatement("INSERT OR IGNORE INTO seen(uri) VALUES(?)")
        try { app.contentResolver.query(collection(video),arrayOf("_id"),owned,arrayOf(app.packageName,"Secure_%"),null)?.use { cursor ->
            while(cursor.moveToNext()) { syncJob.get()?.ensureActive(); insert.bindString(1,ContentUris.withAppendedId(collection(video),cursor.getLong(0)).toString()); insert.executeInsert() }
        } ?: error("MediaStore ID query failed") } finally { insert.close() }
        db.execSQL("DELETE FROM captures WHERE source=? AND uri NOT IN (SELECT uri FROM seen)",arrayOf(source))
        db.insertWithOnConflict("versions",null,ContentValues().apply { put("source",source); put("version",version);put("generation",generation) },SQLiteDatabase.CONFLICT_REPLACE)
    }
    private fun syncPrivateName(name: String) {
        if(name.contains('/') || name.contains('\\') || name == "." || name == "..") return
        val file = File(File(app.filesDir,"captures"),name)
        val item = CaptureStore.indexedPrivateItem(app,file)
        if(item != null) put(writableDatabase,item,"private",file.length())
        else writableDatabase.delete("captures","source='private' AND name=?",arrayOf(name))
    }
    private fun syncPrivate() {
        val db = writableDatabase
        db.execSQL("CREATE TEMP TABLE IF NOT EXISTS seen(uri TEXT PRIMARY KEY)"); db.delete("seen",null,null)
        val insert = db.compileStatement("INSERT OR IGNORE INTO seen(uri) VALUES(?)")
        try { Files.newDirectoryStream(File(app.filesDir,"captures").toPath()).use { paths -> paths.forEach { path ->
            syncJob.get()?.ensureActive()
            val file = path.toFile()
            // Retain the old gallery's cleanup of interrupted, unpublished PNGs only.
            if(file.name.endsWith(".png.pending") && file.lastModified() < System.currentTimeMillis()-30*60000L) file.delete()
            if(file.name.endsWith(".png") || file.name.endsWith(".mp4")) {
                // Skip re-opening an unchanged video index. Persisted size/date are enough for this pass.
                val cached = db.rawQuery("SELECT uri,date,size FROM captures WHERE source='private' AND name=?",arrayOf(file.name)).use {
                    if(it.moveToFirst() && it.getLong(1)==file.lastModified() && it.getLong(2)==file.length()) it.getString(0) else null
                }
                val uri = cached ?: CaptureStore.indexedPrivateItem(app,file)?.also { put(db,it,"private",file.length()) }?.uri?.toString()
                if(uri != null) {insert.bindString(1,uri);insert.executeInsert()}
            }
        } } } finally { insert.close() }
        db.execSQL("DELETE FROM captures WHERE source='private' AND uri NOT IN (SELECT uri FROM seen)")
    }
    override fun close() {
        invalidatePages()
        super.close()
    }
    companion object { const val PAGE = 48 }
}
