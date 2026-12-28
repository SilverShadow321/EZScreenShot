package com.silvershadow.ezscreenshot

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.CancellationSignal
import android.util.LruCache
import android.util.Size
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import java.io.File
import java.security.MessageDigest

/** Target-sized thumbnails only. Two decoders, 8 MiB RAM and 32 MiB private cache on disk.
 * Nothing is uploaded, backed up, or decoded for the rest of the library. */
internal object GalleryThumbnails {
    const val RAM_BYTES = 8 * 1024 * 1024
    const val DISK_BYTES = 32L * 1024 * 1024
    private val permits = Semaphore(2)
    private val memory = object : LruCache<String, Bitmap>(RAM_BYTES) {
        override fun sizeOf(key: String, value: Bitmap) = value.allocationByteCount
    }
    private fun hash(value: String) = MessageDigest.getInstance("SHA-256").digest(value.toByteArray())
        .joinToString("") { "%02x".format(it) }
    private fun prefix(uri: String) = hash(uri) + "_"
    private fun directory(context: Context) = File(context.cacheDir,"gallery-thumbnails").apply { mkdirs() }
    suspend fun load(context: Context, item: CaptureStore.Item, width: Int, height: Int): Bitmap? {
        val key = prefix(item.uri.toString()) + hash("${item.name}/${item.date}/$width/$height")
        memory.get(key)?.let { return it }
        return permits.withPermit { withContext(Dispatchers.IO) {
            memory.get(key)?.let { return@withContext it }
            val disk = File(directory(context),"$key.png")
            if(disk.isFile) BitmapFactory.decodeFile(disk.path)?.let {
                currentCoroutineContext().ensureActive(); memory.put(key,it); disk.setLastModified(System.currentTimeMillis())
                return@withContext it
            }
            val signal = CancellationSignal()
            // Cancellation of await reaches finally immediately, then cancels the provider decoder.
            val work = async(Dispatchers.IO) {
                runCatching { context.contentResolver.loadThumbnail(item.uri,Size(width,height),signal) }.getOrElse {
                    if(signal.isCanceled) null else CaptureStore.thumbnail(context,item.uri,width,height)
                }
            }
            val decoded = try { work.await() } finally { signal.cancel() }
            val bitmap = decoded?.let {
                val scale = minOf(1f, width.toFloat()/it.width, height.toFloat()/it.height)
                if(scale < 1f) Bitmap.createScaledBitmap(it,maxOf(1,(it.width*scale).toInt()),maxOf(1,(it.height*scale).toInt()),true) else it
            }
            currentCoroutineContext().ensureActive()
            if(bitmap != null) {
                memory.put(key,bitmap)
                runCatching {
                    val temp = File(disk.path + ".${Thread.currentThread().id}.pending")
                    try { temp.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG,100,it) }; temp.renameTo(disk) }
                    finally { temp.delete() }
                    trim(directory(context))
                }
            }
            bitmap
        } }
    }
    @Synchronized private fun trim(dir: File) {
        val files = dir.listFiles()?.sortedByDescending { it.lastModified() } ?: return
        var bytes = 0L
        files.forEach { bytes += it.length(); if(bytes > DISK_BYTES) it.delete() }
    }
    fun clearMemory() = memory.evictAll()
    fun invalidate(context: Context, uri: android.net.Uri) {
        val prefix = prefix(uri.toString())
        memory.snapshot().keys.filter { it.startsWith(prefix) }.forEach { memory.remove(it) }
        directory(context).listFiles { file -> file.name.startsWith(prefix) }?.forEach { it.delete() }
    }
    internal fun memoryBytes() = memory.size()
}
