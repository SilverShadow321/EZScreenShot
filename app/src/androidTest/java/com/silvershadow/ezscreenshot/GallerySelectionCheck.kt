package com.silvershadow.ezscreenshot

import android.content.Context
import android.content.ContextWrapper
import android.net.Uri
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import java.io.File
import java.util.UUID

/** Isolated metadata fixtures only: never deletes/exports real media or touches the live index. */
internal object GallerySelectionCheck {
    fun run(context: Context): String = runBlocking {
        val dir = File(context.cacheDir, "selection-check-" + UUID.randomUUID()).apply { check(mkdirs()) }
        check(dir.canonicalPath.startsWith(context.cacheDir.canonicalPath + File.separator))
        val isolated = object : ContextWrapper(context) {
            override fun getNoBackupFilesDir() = dir
            override fun getApplicationContext(): Context = this
        }
        val index = GalleryIndex(isolated)
        var assertions = 0
        fun verify(value: Boolean, message: String) { check(value) { message }; assertions++ }
        fun uri(i: Int) = "content://${context.packageName}.files/selection-fixture-${i.toString().padStart(5, '0')}.png"
        try {
            val db = index.writableDatabase
            verify(File(db.path).canonicalPath.startsWith(dir.canonicalPath + File.separator), "Test index not isolated")
            db.beginTransaction()
            try {
                val insert = db.compileStatement("INSERT INTO captures(uri,name,date,video,duration,source,size) VALUES(?,?,?,0,NULL,?,0)")
                try {
                    repeat(10000) { i ->
                        insert.bindString(1, uri(i)); insert.bindString(2, "selection-fixture-$i.png")
                        insert.bindLong(3, i.toLong()); insert.bindString(4, if(i % 2 == 0) "private" else "images")
                        insert.executeInsert()
                    }
                } finally { insert.close() }
                db.setTransactionSuccessful()
            } finally { db.endTransaction() }
            val token = "snapshot-one"
            verify(index.selectAllSnapshot(token) == GallerySelectionStats(10000, 5000), "Select all missed unloaded rows")
            val loaded = (0 until 48).map(::uri)
            verify(index.selectionMembers(token, loaded).size == 48, "Loaded checkbox membership incorrect")
            verify(index.selectionBatch(token).size == 48, "Default metadata batch is not bounded")
            verify(index.selectionBatch(token, limit = 100000).size == 101, "Share probe allocated unbounded metadata")
            verify(!CaptureSharing.canShare(10000), "Oversized selection can be shared")
            verify(runCatching { CaptureSharing.intent((0..100).map { Uri.parse(uri(it)) }) }.exceptionOrNull() is IllegalArgumentException,
                "Oversized share intent accepted")
            db.delete("captures", "uri=?", arrayOf(uri(0)))
            db.execSQL("INSERT INTO captures(uri,name,date,video,source,size) VALUES(?,? ,0,0,'images',0)", arrayOf(uri(10000), "new-item.png"))
            verify(index.selectionStats(token) == GallerySelectionStats(9999, 4999), "Deleted metadata retained in selected count")
            verify(index.selectionMembers(token, listOf(uri(10000))).isEmpty(), "New arrival silently selected")
            db.execSQL("INSERT INTO captures(uri,name,date,video,source,size) VALUES(?,?,999999,0,'images',0)", arrayOf(uri(0), "replacement.png"))
            verify(index.selectionStats(token).count == 9999, "Reused provider ID silently selected replacement")
            verify(index.selectionMembers(token, listOf(uri(0))).isEmpty(), "Replacement checkbox remains selected")
            index.toggleSelection(token, Uri.parse(uri(0)))
            verify(index.selectionStats(token).count == 10000, "Cannot explicitly select a replacement item")
            index.toggleSelection(token, Uri.parse(uri(0)))
            verify(index.selectionStats(token).count == 9999, "Cannot unselect a replacement item")
            db.delete("captures", "uri=?", arrayOf(uri(0)))
            index.toggleSelection(token, Uri.parse(uri(1)))
            verify(index.selectionStats(token).count == 9998, "Individual deselection failed after Select all")
            verify(index.selectionMembers(token, listOf(uri(1))).isEmpty(), "Deselected checkbox remains checked")
            index.toggleSelection(token, Uri.parse(uri(1)))
            verify(index.selectionStats(token).count == 9999, "Individual reselection failed")
            GalleryIndex(isolated).use { reopened ->
                verify(reopened.selectionStats(token).count == 9999, "Selection did not survive index reopen")
            }
            val second = "snapshot-two"
            verify(index.selectAllSnapshot(second).count == 10000, "Refreshing snapshot missed new item")
            verify(index.selectionStats(token).count == 0, "Abandoned selection snapshots accumulate")
            var after = ""; var rows = 0; var batches = 0
            while(true) {
                val page = index.selectionBatch(second, after)
                if(page.isEmpty()) break
                verify(page.size <= GalleryIndex.PAGE, "Unbounded page")
                verify(page.first().uri.toString() > after, "Keyset paging repeated/skipped progress")
                after = page.last().uri.toString(); rows += page.size; batches++
            }
            verify(rows == 10000 && batches == 209, "Select all did not span the complete library")
            var calls = 0
            val completed = index.processSelection(second) { calls++; it.uri.toString() != uri(1) }
            verify(calls == 10000 && completed == 9999, "Batch action skipped rows or retried failed items")
            verify(index.selectionStats(second).count == 1, "Successful action progress not committed")
            verify(index.selectionBatch(second).single().uri.toString() == uri(1), "Wrong failed row retained")
            index.clearSelection(second)
            verify(index.selectionStats(second).count == 0, "Unselect all did not clear selection")
            val cancel = "snapshot-cancel"
            index.selectAllSnapshot(cancel)
            var attempts = 0; var cancelled = false
            try { index.processSelection(cancel) {
                attempts++; if(attempts == 3) throw CancellationException("test cancellation")
                true
            } } catch(_: CancellationException) { cancelled = true }
            verify(cancelled && attempts == 3, "Bulk action ignored cancellation")
            verify(index.selectionStats(cancel).count == 9998, "Cancelled batch lost committed progress")
            index.clearSelection(cancel)
            verify(db.rawQuery("SELECT COUNT(*) FROM captures", null).use {it.moveToFirst(); it.getInt(0)} == 10000,
                "Metadata-only action modified capture records")
            "PASS: $assertions selection assertions; 10000 isolated rows / $batches bounded pages; snapshot, exclusions, new arrivals, bulk progress/cancellation and unselect verified. No real media touched."
        } finally {
            index.close()
            check(dir.canonicalPath.startsWith(context.cacheDir.canonicalPath + File.separator))
            check(dir.deleteRecursively())
        }
    }
}
