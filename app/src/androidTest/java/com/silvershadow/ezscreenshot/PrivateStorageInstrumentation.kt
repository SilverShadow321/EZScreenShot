package com.silvershadow.ezscreenshot

import android.app.Activity
import android.app.Instrumentation
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.content.ComponentName
import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.os.ParcelFileDescriptor
import android.os.Handler
import android.os.Looper
import android.os.Process
import android.os.ResultReceiver
import android.provider.MediaStore
import java.io.File
import java.security.MessageDigest
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/** Destructive only to its own newly-created fixtures. Run on a dedicated test emulator.
 * Optional -e videoName <existing app-owned demo recording.mp4> tests video operations too.
 * Does not delete or change the supplied recording. No network or test-library dependency.
 */
class PrivateStorageInstrumentation : Instrumentation() {
    private var videoName: String? = null
    private var galleryScale: String? = null
    private var scaleCount = 1000
    private var checkSelection = false
    override fun onCreate(arguments: Bundle?) {
        super.onCreate(arguments)
        videoName = arguments?.getString("videoName")
        galleryScale = arguments?.getString("galleryScale")
        scaleCount = arguments?.getString("count")?.toIntOrNull() ?: 1000
        checkSelection = arguments?.getString("gallerySelection") == "true"
        start()
    }
    override fun onStart() {
        if(checkSelection) {
            try {
                finish(Activity.RESULT_OK, Bundle().apply { putString("stream", GallerySelectionCheck.run(targetContext)) })
            } catch(e: Throwable) {
                finish(Activity.RESULT_CANCELED, Bundle().apply {putString("stream", "FAIL: ${e.javaClass.simpleName}: ${e.message}")})
            }
            return
        }
        galleryScale?.let { mode ->
            try {
                val result = GalleryScaleCheck.run(targetContext, mode, scaleCount, videoName)
                finish(Activity.RESULT_OK, Bundle().apply {putString("stream",result)})
            } catch(e: Throwable) {
                finish(Activity.RESULT_CANCELED, Bundle().apply {putString("stream","FAIL: ${e.javaClass.simpleName}: ${e.message}")})
            }
            return
        }
        val ctx = targetContext
        val originalMode = CaptureStore.mode(ctx)
        val privateCreated = mutableListOf<Uri>()
        val galleryCreated = mutableListOf<Uri>()
        var assertions = 0
        fun verify(value: Boolean, message: String) { check(value) { message }; assertions++ }
        fun verifyRecipient(send: Intent) {
            val latch = CountDownLatch(1)
            var reply: Bundle? = null
            var resultCode = Activity.RESULT_CANCELED
            val receiver = object : ResultReceiver(Handler(Looper.getMainLooper())) {
                override fun onReceiveResult(code: Int, data: Bundle?) { resultCode = code; reply = data; latch.countDown() }
            }
            ctx.startActivity(Intent(send).apply {
                component = ComponentName(context.packageName, ShareProbeActivity::class.java.name)
                putExtra("result", receiver)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            })
            verify(latch.await(15, TimeUnit.SECONDS), "Share recipient did not return")
            verify(reply?.getInt("uid") != Process.myUid(), "Share probe reused app UID")
            verify(resultCode == Activity.RESULT_OK && reply?.getLongArray("sizes")?.size == send.clipData?.itemCount,
                "Recipient could not read every selected stream")
        }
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
            val renamedResult=CaptureStore.renameWithResult(ctx,item,stem)
            verify(renamedResult!=null,"Rename with viewer result failed")
            val renamed = CaptureStore.list(ctx).first { it.name == stem + if (video) ".mp4" else ".png" }
            privateCreated += renamed.uri
            verify(renamedResult==renamed,"Private viewer URI/metadata differ from saved file")
            verify(renamed.date == item.date, "Rename changed capture date")
            verify(digest(renamed.uri) == hash, "Rename changed bytes")
            val before = gallery(renamed.name, video)
            verify(CaptureStore.exportToGallery(ctx, renamed), "Gallery export failed")
            val exported = gallery(renamed.name, video).filterNot { it in before }
            galleryCreated += exported
            verify(exported.size == 1, "Export not published in phone MediaStore")
            verify(digest(exported.single()) == hash, "Export changed bytes")
            verify(digest(renamed.uri) == hash, "Export did not keep private original")
            val publicItem = CaptureStore.list(ctx).first { it.uri == exported.single() }
            val send = CaptureSharing.intent(listOf(renamed.uri, publicItem.uri))
            verify(send.action == Intent.ACTION_SEND_MULTIPLE, "Batch share action incorrect")
            verify(send.clipData?.itemCount == 2, "Not all share URIs receive a grant")
            verify(send.type == if (video) "video/mp4" else "image/png", "Share MIME incorrect")
            verify(send.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION != 0, "Missing read grant")
            verify(send.flags and Intent.FLAG_GRANT_WRITE_URI_PERMISSION == 0, "Unexpected write grant")
            val streamUris = send.getParcelableArrayListExtra<Uri>(Intent.EXTRA_STREAM)
            verify(streamUris == arrayListOf(renamed.uri, publicItem.uri), "Share selection changed")
            verifyRecipient(send)
            verify(!CaptureStore.rename(ctx, publicItem, "../escape"), "Unsafe public name accepted")
            val publicResult=CaptureStore.renameWithResult(ctx,publicItem,"$stem public")
            verify(publicResult!=null,"Public rename with viewer result failed")
            val publicRenamed = CaptureStore.list(ctx).first { it.uri == publicItem.uri }
            verify(publicResult==publicRenamed,"Public viewer URI/metadata differ from saved file")
            verify(publicRenamed.name == "$stem public" + if (video) ".mp4" else ".png", "Public name mismatch")
            verify(publicRenamed.date == publicItem.date, "Public rename changed capture date")
            verify(digest(publicRenamed.uri) == hash, "Public rename changed bytes")
            verify(!CaptureStore.exportToGallery(ctx, publicRenamed), "Public copy exported again")
            val collisionBefore = gallery(renamed.name, video)
            verify(CaptureStore.exportToGallery(ctx, renamed), "Second export fixture failed")
            val collisionUris = gallery(renamed.name, video).filterNot { it in collisionBefore }
            galleryCreated += collisionUris
            verify(collisionUris.size == 1, "Collision fixture missing")
            verify(!CaptureStore.rename(ctx, publicRenamed, renamed.name), "Public collision accepted")
            verify(digest(publicRenamed.uri) == hash, "Collision damaged source")
            verify(CaptureStore.delete(ctx, renamed.uri), "Private deletion failed")
            verify(CaptureStore.list(ctx).none { it.uri == renamed.uri }, "Deleted capture remains listed")
            verify(digest(exported.single()) == hash, "Private deletion removed gallery copy")
        }
        val result = Bundle()
        var code = Activity.RESULT_OK
        try {
            val timerPrefs = ctx.getSharedPreferences("capture_options", Context.MODE_PRIVATE)
            val oldShot = if (timerPrefs.contains("screenshot_delay")) timerPrefs.getInt("screenshot_delay", 1) else null
            val oldRecord = if (timerPrefs.contains("record_delay")) timerPrefs.getInt("record_delay", 3) else null
            try {
                timerPrefs.edit().putInt("screenshot_delay", 60).putInt("record_delay", 60).commit()
                verify(CaptureOptions.screenshotDelay(ctx) == 10, "Legacy screenshot delay not capped")
                verify(CaptureOptions.recordDelay(ctx) == 10, "Legacy recording delay not capped")
                CaptureOptions.setScreenshotDelay(ctx, Int.MAX_VALUE)
                CaptureOptions.setRecordDelay(ctx, Int.MAX_VALUE)
                verify(CaptureOptions.screenshotDelay(ctx) == 10, "Screenshot setter exceeded ten seconds")
                verify(CaptureOptions.recordDelay(ctx) == 10, "Recording setter exceeded ten seconds")
                CaptureOptions.setScreenshotDelay(ctx, -1)
                CaptureOptions.setRecordDelay(ctx, -1)
                verify(CaptureOptions.screenshotDelay(ctx) == 0, "Screenshot setter below zero")
                verify(CaptureOptions.recordDelay(ctx) == 0, "Recording setter below zero")
            } finally {
                timerPrefs.edit().apply {
                    if (oldShot == null) remove("screenshot_delay") else putInt("screenshot_delay", oldShot)
                    if (oldRecord == null) remove("record_delay") else putInt("record_delay", oldRecord)
                }.commit()
            }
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
            verify(!CaptureStore.rename(ctx, CaptureStore.Item(Uri.parse("content://invalid.provider/captures/test.png"), "test.png", 0), "safe"), "Foreign rename accepted")
            videoName?.let { name ->
                val source = gallery(name, true).single()
                val pending = CaptureStore.newVideo(ctx)
                ParcelFileDescriptor.AutoCloseOutputStream(pending.descriptor).use { output ->
                    ctx.contentResolver.openInputStream(source)!!.use { it.copyTo(output) }
                }
                exercise(pending.finish(), true, "EZSS audit video ${System.currentTimeMillis()}")
                val mixed = CaptureSharing.intent(listOf(collision.uri, source))
                verify(mixed.type == "*/*" && mixed.action == Intent.ACTION_SEND_MULTIPLE, "Mixed-media share invalid")
                verifyRecipient(mixed)
                val single = CaptureSharing.intent(listOf(source))
                verify(single.type == "video/mp4" && single.action == Intent.ACTION_SEND, "Single-video share invalid")
                verifyRecipient(single)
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
