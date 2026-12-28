package com.silvershadow.ezscreenshot

import android.app.Activity
import android.app.Instrumentation
import android.content.ContentUris
import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.os.ParcelFileDescriptor
import android.provider.MediaStore
import java.io.File
import java.security.MessageDigest

/** Destructive only to its own newly-created fixtures. Run on a dedicated test emulator.
 * Optional -e videoName <existing app-owned demo recording.mp4> tests video operations too.
 * Does not delete or change the supplied recording. No network or test-library dependency.
 */
class PrivateStorageInstrumentation : Instrumentation() {
    private var videoName: String? = null
    override fun onCreate(arguments: Bundle?) {
        super.onCreate(arguments)
        videoName = arguments?.getString("videoName")
        start()
    }
    override fun onStart() {
        val ctx = targetContext
        val originalMode = CaptureStore.mode(ctx)
        val privateCreated = mutableListOf<Uri>()
        val galleryCreated = mutableListOf<Uri>()
        var assertions = 0
        fun verify(value: Boolean, message: String) { check(value) { message }; assertions++ }
        fun digest(uri: Uri): List<Byte> = ctx.contentResolver.openInputStream(uri)!!.use {
            val sha = MessageDigest.getInstance("SHA-256")
            val buffer = ByteArray(8192)
            while (true) { val n = it.read(buffer); if (n < 0) break; sha.update(buffer, 0, n) }
            sha.digest().toList()
        }
        fun gallery(name: String, video: Boolean): List<Uri> {
            val collection = if (video) MediaStore.Video.Media.EXTERNAL_CONTENT_URI else MediaStore.Images.Media.EXTERNAL_CONTENT_URI
            return ctx.contentResolver.query(collection, arrayOf("_id"),
                "_display_name=? AND owner_package_name=? AND is_pending=0", arrayOf(name, ctx.packageName), null)!!.use { cursor ->
                buildList { while (cursor.moveToNext()) add(ContentUris.withAppendedId(collection, cursor.getLong(0))) }
            }
        }
        fun exercise(saved: CaptureStore.Saved, video: Boolean, stem: String) {
            privateCreated += saved.uri
            val item = CaptureStore.list(ctx).first { it.uri == saved.uri }
            verify(item.isVideo == video, "Wrong private media type")
            val hash = digest(item.uri)
            verify(!CaptureStore.renamePrivate(ctx, item, "../escape"), "Path-like rename accepted")
            verify(CaptureStore.renamePrivate(ctx, item, stem), "Rename failed")
            val renamed = CaptureStore.list(ctx).first { it.name == stem + if (video) ".mp4" else ".png" }
            privateCreated += renamed.uri
            verify(renamed.date == item.date, "Rename changed capture date")
            verify(digest(renamed.uri) == hash, "Rename changed bytes")
            val before = gallery(renamed.name, video)
            verify(CaptureStore.exportToGallery(ctx, renamed), "Gallery export failed")
            val exported = gallery(renamed.name, video).filterNot { it in before }
            galleryCreated += exported
            verify(exported.size == 1, "Export not published in phone MediaStore")
            verify(digest(exported.single()) == hash, "Export changed bytes")
            verify(digest(renamed.uri) == hash, "Export did not keep private original")
            verify(CaptureStore.delete(ctx, renamed.uri), "Private deletion failed")
            verify(CaptureStore.list(ctx).none { it.uri == renamed.uri }, "Deleted capture remains listed")
            verify(digest(exported.single()) == hash, "Private deletion removed gallery copy")
        }
        val result = Bundle()
        var code = Activity.RESULT_OK
        try {
            CaptureStore.setMode(ctx, CaptureStore.Mode.App)
            val image = Bitmap.createBitmap(40, 30, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.BLUE) }
            val first = CaptureStore.saveBitmap(ctx, image)
            privateCreated += first.uri
            Thread.sleep(5)
            val collision = CaptureStore.saveBitmap(ctx, image)
            privateCreated += collision.uri
            val collisionItem = CaptureStore.list(ctx).first { it.uri == collision.uri }
            verify(!CaptureStore.renamePrivate(ctx, collisionItem, first.name), "Collision overwrote another capture")
            image.recycle()
            exercise(first, false, "EZSS audit image ${System.currentTimeMillis()}")
            verify(!CaptureStore.delete(ctx, Uri.parse("content://invalid.provider/captures/test.png")), "Foreign URI accepted")
            videoName?.let { name ->
                val source = gallery(name, true).single()
                val pending = CaptureStore.newVideo(ctx)
                ParcelFileDescriptor.AutoCloseOutputStream(pending.descriptor).use { output ->
                    ctx.contentResolver.openInputStream(source)!!.use { it.copyTo(output) }
                }
                exercise(pending.finish(), true, "EZSS audit video ${System.currentTimeMillis()}")
                verify(gallery(name, true).single() == source, "Supplied demo recording changed")
            }
            result.putString("stream", "PASS: $assertions private storage assertions; image=true video=${videoName != null}\n")
        } catch (t: Throwable) {
            code = Activity.RESULT_CANCELED
            result.putString("stream", "FAIL after $assertions assertions: ${t.stackTraceToString()}\n")
        } finally {
            privateCreated.forEach { CaptureStore.delete(ctx, it) }
            galleryCreated.forEach { CaptureStore.delete(ctx, it) }
            CaptureStore.setMode(ctx, originalMode)
        }
        finish(code, result)
    }
}
