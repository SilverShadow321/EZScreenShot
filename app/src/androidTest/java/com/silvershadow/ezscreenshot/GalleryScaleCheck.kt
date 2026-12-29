package com.silvershadow.ezscreenshot

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.os.SystemClock
import android.provider.MediaStore
import android.content.ContentUris
import androidx.paging.PagingSource
import kotlinx.coroutines.*
import java.io.File
import java.nio.file.Files
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMuxer

/** Dedicated emulator fixtures only. seed intentionally retains fixtures for UI/jank measurement;
 * cleanup deletes only this test's fixed prefix. Never use on a personal library. */
internal object GalleryScaleCheck {
    private const val PREFIX = "EZScaleTest_020_"
    fun run(context: Context, mode: String, count: Int, videoName: String?): String = runBlocking {
        val dir=File(context.filesDir,"captures").apply {mkdirs()}
        if(mode=="cleanup") {
            val removed=dir.listFiles { file -> file.name.startsWith(PREFIX) }!!.count {it.delete()}
            File(context.cacheDir,"${PREFIX}source.mp4").delete()
            return@runBlocking "CLEANUP: $removed dedicated scale fixtures removed; other files untouched."
        }
        require(count in listOf(1000,10000))
        val png=Bitmap.createBitmap(32,48,Bitmap.Config.ARGB_8888).apply {eraseColor(Color.rgb(35,90,170))}
        val output=java.io.ByteArrayOutputStream().also {png.compress(Bitmap.CompressFormat.PNG,100,it)}.toByteArray();png.recycle()
        val video=File(context.cacheDir,"${PREFIX}source.mp4")
        // Valid tiny clips, not hard links (Android SELinux rejects app-created hard links).
        val videoBytes = tinyVideo(video)
        val before=SystemClock.elapsedRealtime()
        repeat(count) {i ->
            val isVideo=video.isFile && i%10==0
            val file=File(dir,"$PREFIX${i.toString().padStart(5,'0')}.${if(isVideo) "mp4" else "png"}")
            if(!file.exists()) file.writeBytes(if(isVideo) videoBytes else output)
            file.setLastModified(System.currentTimeMillis()-i*1000L)
        }
        val seedMs=SystemClock.elapsedRealtime()-before
        val index=GalleryIndex(context)
        val scope=CoroutineScope(SupervisorJob()+Dispatchers.Default)
        val subscription=index.observe(scope)
        try {
            val started=SystemClock.elapsedRealtime()
            withTimeout(120000) {
                while(!index.indexing.value) delay(20)
                while(index.indexing.value) delay(20)
            }
            check(!index.failed.value) {"Index synchronization failed"}
            val indexMs=SystemClock.elapsedRealtime()-started
            val source=index.GallerySource()
            val timings=mutableListOf<Long>()
            for(offset in listOf(0,count/2,count-48)) {
                val t=SystemClock.elapsedRealtime()
                val loaded=source.load(PagingSource.LoadParams.Refresh(offset,48,true))
                timings+=SystemClock.elapsedRealtime()-t
                check(loaded is PagingSource.LoadResult.Page)
                check(loaded.data.size<=48 && loaded.data.isNotEmpty())
                check(loaded.itemsBefore+loaded.data.size+loaded.itemsAfter>=count)
                check(loaded.data.map {it.uri}.distinct().size==loaded.data.size)
                check(loaded.data.filter {it.isVideo && !CaptureStore.isGallery(it.uri)}.all {it.durationMs==null})
            }
            val first=source.load(PagingSource.LoadParams.Refresh(0,48,true)) as PagingSource.LoadResult.Page
            first.data.forEachIndexed { position,item -> check(index.positionOf(item.uri)==position) {"Stable viewer rank mismatch"} }
            check(index.positionOf(android.net.Uri.parse("content://${context.packageName}.files/captures/not-present.png"))==null)
            val middle=source.load(PagingSource.LoadParams.Refresh(count/2,96,true)) as PagingSource.LoadResult.Page
            val previous=source.load(PagingSource.LoadParams.Prepend(middle.prevKey!!,48,true)) as PagingSource.LoadResult.Page
            val combined=source.load(PagingSource.LoadParams.Refresh(count/2-48,144,true)) as PagingSource.LoadResult.Page
            check(previous.data.map {it.uri}+middle.data.map {it.uri}==combined.data.map {it.uri}) {"Prepend skipped/duplicated metadata"}
            repeat(12) {GalleryThumbnails.load(context,first.data[it],320,426)}
            check(GalleryThumbnails.memoryBytes()<=GalleryThumbnails.RAM_BYTES)
            val cache=File(context.cacheDir,"gallery-thumbnails").listFiles()?.sumOf {it.length()} ?: 0L
            check(cache<=GalleryThumbnails.DISK_BYTES)
            "PASS: $count fixtures (${if(video.isFile) count/10 else 0} video entries); seed=${seedMs}ms; index=${indexMs}ms; page48=${timings}ms; thumbnailRAM=${GalleryThumbnails.memoryBytes()}; disk=$cache. Fixtures retained for UI measurement."
        } finally {
            subscription.close();scope.cancel();scope.coroutineContext[Job]!!.join()
            GalleryThumbnails.clearMemory();index.close()
        }
    }

    private fun tinyVideo(file: File): ByteArray {
        val width=32;val height=48
        val codec=MediaCodec.createEncoderByType("video/avc")
        val muxer=MediaMuxer(file.path,MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        var started=false
        try {
            codec.configure(MediaFormat.createVideoFormat("video/avc",width,height).apply {
                setInteger(MediaFormat.KEY_COLOR_FORMAT,MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Flexible)
                setInteger(MediaFormat.KEY_BIT_RATE,20000);setInteger(MediaFormat.KEY_FRAME_RATE,1);setInteger(MediaFormat.KEY_I_FRAME_INTERVAL,1)
            },null,null,MediaCodec.CONFIGURE_FLAG_ENCODE)
            codec.start()
            val pixels=ByteArray(width*height*3/2).apply {fill(128.toByte(),width*height,size)}
            repeat(3) {frame ->
                val input=codec.dequeueInputBuffer(1000000);check(input>=0)
                if(frame<2) {codec.getInputBuffer(input)!!.apply {clear();put(pixels)};codec.queueInputBuffer(input,0,pixels.size,frame*1000000L,0)}
                else codec.queueInputBuffer(input,0,0,2000000L,MediaCodec.BUFFER_FLAG_END_OF_STREAM)
            }
            val info=MediaCodec.BufferInfo();var track=-1;var end=false
            val deadline=SystemClock.elapsedRealtime()+15000
            while(!end && SystemClock.elapsedRealtime()<deadline) {
                val out=codec.dequeueOutputBuffer(info,10000)
                if(out==MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {track=muxer.addTrack(codec.outputFormat);muxer.start();started=true}
                else if(out>=0) {
                    if(info.size>0 && info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG==0) {
                        check(started);val buffer=codec.getOutputBuffer(out)!!;buffer.position(info.offset);buffer.limit(info.offset+info.size)
                        muxer.writeSampleData(track,buffer,info)
                    }
                    end=info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM!=0;codec.releaseOutputBuffer(out,false)
                }
            }
            check(end);muxer.stop();started=false
        } finally {if(started) runCatching {muxer.stop()};muxer.release();runCatching {codec.stop()};codec.release()}
        return file.readBytes().also {check(it.size in 100..65536)}
    }
}
