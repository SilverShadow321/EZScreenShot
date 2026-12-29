package com.silvershadow.ezscreenshot

import android.net.Uri
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

internal data class GallerySelectionStats(val count: Int = 0, val privateCount: Int = 0) {
    fun includesAll(total: Int) = total > 0 && count == total
}

/** Snapshot only indexed IDs on disk. Newly added media is never silently selected. */
internal suspend fun GalleryIndex.selectAllSnapshot(token: String): GallerySelectionStats = withContext(Dispatchers.IO) {
    val db = writableDatabase
    db.beginTransaction()
    try {
        // One active Gallery selection; replace abandoned snapshots instead of accumulating them.
        db.delete("gallery_selection", null, null)
        db.execSQL("INSERT INTO gallery_selection(token,uri,date) SELECT ?,uri,date FROM captures", arrayOf(token))
        db.setTransactionSuccessful()
    } finally { db.endTransaction() }
    selectionStatsNow(token)
}

private fun GalleryIndex.selectionStatsNow(token: String): GallerySelectionStats =
    readableDatabase.rawQuery("SELECT COUNT(*),COALESCE(SUM(CASE WHEN c.source='private' THEN 1 ELSE 0 END),0) " +
        "FROM gallery_selection s JOIN captures c ON c.uri=s.uri AND c.date=s.date WHERE s.token=?", arrayOf(token)).use {
        it.moveToFirst(); GallerySelectionStats(it.getInt(0), it.getInt(1))
    }

internal suspend fun GalleryIndex.selectionStats(token: String): GallerySelectionStats =
    withContext(Dispatchers.IO) { selectionStatsNow(token) }

internal suspend fun GalleryIndex.clearSelection(token: String) = withContext(Dispatchers.IO) {
    writableDatabase.delete("gallery_selection", "token=?", arrayOf(token))
}

internal suspend fun GalleryIndex.toggleSelection(token: String, uri: Uri) = withContext(Dispatchers.IO) {
    val db = writableDatabase
    db.beginTransaction()
    try {
        val chosen = db.rawQuery("SELECT 1 FROM gallery_selection s JOIN captures c ON c.uri=s.uri AND c.date=s.date " +
            "WHERE s.token=? AND s.uri=?", arrayOf(token, uri.toString())).use { it.moveToFirst() }
        db.delete("gallery_selection", "token=? AND uri=?", arrayOf(token, uri.toString()))
        if (!chosen) {
            db.execSQL("INSERT OR IGNORE INTO gallery_selection(token,uri,date) SELECT ?,uri,date FROM captures WHERE uri=?",
                arrayOf(token, uri.toString()))
        }
        db.setTransactionSuccessful()
    } finally { db.endTransaction() }
}

/** Only the bounded loaded pages are checked for grid checkbox state. */
internal suspend fun GalleryIndex.selectionMembers(token: String, loaded: List<String>): Set<String> =
    withContext(Dispatchers.IO) {
        buildSet {
            loaded.chunked(200).forEach { batch ->
                val placeholders = batch.joinToString(",") { "?" }
                readableDatabase.rawQuery("SELECT s.uri FROM gallery_selection s JOIN captures c ON c.uri=s.uri AND c.date=s.date " +
                    "WHERE s.token=? AND s.uri IN ($placeholders)",
                    (listOf(token) + batch).toTypedArray()).use { c -> while (c.moveToNext()) add(c.getString(0)) }
            }
        }
    }

private fun GalleryIndex.selectionBatchNow(token: String, after: String, limit: Int): List<CaptureStore.Item> =
    readableDatabase.rawQuery("SELECT c.uri,c.name,c.date,c.video,c.duration FROM gallery_selection s " +
        "JOIN captures c ON c.uri=s.uri AND c.date=s.date WHERE s.token=? AND s.uri>? ORDER BY s.uri LIMIT ?",
        arrayOf(token, after, limit.coerceIn(1, CaptureSharing.MAX_ITEMS + 1).toString())).use { c ->
        buildList {
            while (c.moveToNext()) add(CaptureStore.Item(Uri.parse(c.getString(0)), c.getString(1), c.getLong(2),
                c.getInt(3) != 0, if (c.isNull(4)) null else c.getLong(4)))
        }
    }

internal suspend fun GalleryIndex.selectionBatch(token: String, after: String = "", limit: Int = GalleryIndex.PAGE): List<CaptureStore.Item> =
    withContext(Dispatchers.IO) { selectionBatchNow(token, after, limit) }

/** Keyset batches survive index removals, never retain a whole library, and check cancellation per item. */
internal suspend fun GalleryIndex.processSelection(token: String, action: (CaptureStore.Item) -> Boolean): Int =
    withContext(Dispatchers.IO) {
        var after = ""
        var count = 0
        while (true) {
            currentCoroutineContext().ensureActive()
            val batch = selectionBatchNow(token, after, GalleryIndex.PAGE)
            if (batch.isEmpty()) break
            val completed = mutableListOf<String>()
            try {
                for (item in batch) {
                    currentCoroutineContext().ensureActive()
                    val ok = try { action(item) } catch (e: CancellationException) { throw e } catch (_: Exception) { false }
                    if (ok) { count++; completed += item.uri.toString() }
                }
            } finally {
                // No suspension here: persist completed progress even on cancellation, with one
                // transaction per bounded batch instead of a disk commit for every media item.
                if (completed.isNotEmpty()) {
                    val db = writableDatabase
                    db.beginTransaction()
                    try {
                        completed.forEach { uri -> db.delete("gallery_selection", "token=? AND uri=?", arrayOf(token, uri)) }
                        db.setTransactionSuccessful()
                    } finally { db.endTransaction() }
                }
            }
            after = batch.last().uri.toString()
        }
        count
    }
