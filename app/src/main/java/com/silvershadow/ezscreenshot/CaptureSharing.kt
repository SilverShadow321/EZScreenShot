package com.silvershadow.ezscreenshot

import android.content.ClipData
import android.content.Intent
import android.net.Uri

/** Small, allocation-only policy shared by single and multiple explicit share requests. */
internal object CaptureSharing {
    const val MAX_ITEMS = 100
    fun canShare(count: Int) = count in 1..MAX_ITEMS
    fun mimeType(video: List<Boolean>): String {
        require(video.isNotEmpty())
        return when {
            video.all { it } -> "video/mp4"
            video.none { it } -> "image/png"
            else -> "*/*"
        }
    }

    fun intent(selection: List<Uri>): Intent {
        val uris = selection.distinct()
        require(canShare(uris.size) && uris.all { it.scheme == "content" })
        val clips = ClipData.newRawUri("EZ ScreenShot", uris.first())
        uris.drop(1).forEach { clips.addItem(ClipData.Item(it)) }
        return Intent(if (uris.size == 1) Intent.ACTION_SEND else Intent.ACTION_SEND_MULTIPLE).apply {
            type = mimeType(uris.map(CaptureStore::isVideo))
            if (uris.size == 1) putExtra(Intent.EXTRA_STREAM, uris.single())
            else putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(uris))
            clipData = clips
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }
}
