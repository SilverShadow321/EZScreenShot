package com.silvershadow.ezscreenshot

import android.app.*
import android.content.*
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.Image
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.*
import android.view.WindowManager
import android.widget.Toast
import androidx.compose.runtime.*
import androidx.core.content.ContextCompat
import kotlinx.coroutines.*
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** One consented session, one virtual display. No active image surface or image polling when idle. */
class StandardCaptureService : LocalizedService() {
    private var projection: MediaProjection? = null
    private var display: VirtualDisplay? = null
    private var reader: ImageReader? = null
    private val handler = Handler(Looper.getMainLooper())
    private val ended = object : MediaProjection.Callback() { override fun onStop() { stopSelf() } }
    private val screenOff = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) { SnapClient.cancelSnapLater(); stopSelf() }
    }
    override fun onBind(intent: Intent?): IBinder? = null
    override fun onCreate() {
        super.onCreate()
        ContextCompat.registerReceiver(this, screenOff, IntentFilter(Intent.ACTION_SCREEN_OFF), ContextCompat.RECEIVER_NOT_EXPORTED)
    }
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent == null || intent.action == STOP) { stopSelf(); return START_NOT_STICKY }
        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(AppNotifications.channel(this, CHANNEL, getString(R.string.standard_title), NotificationManager.IMPORTANCE_LOW))
        val stop = PendingIntent.getService(this, 43, Intent(this, StandardCaptureService::class.java).setAction(STOP), PendingIntent.FLAG_IMMUTABLE)
        val open = PendingIntent.getActivity(this, 43, Intent(this, MainActivity::class.java).setAction(MainActivity.OPEN_SETTINGS), PendingIntent.FLAG_IMMUTABLE)
        val notification = AppNotifications.builder(this, CHANNEL).setSmallIcon(R.drawable.ic_snap)
            .setContentTitle(getString(R.string.app_name)).setContentText(getString(R.string.standard_notification))
            .setContentIntent(open).setOngoing(true).setVisibility(Notification.VISIBILITY_SECRET)
            .addAction(Notification.Action.Builder(null, getString(R.string.standard_stop), stop).build()).build()
        startForeground(43, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION)
        if (projection != null) return START_NOT_STICKY
        try {
            @Suppress("DEPRECATION")
            val consent = intent.getParcelableExtra<Intent>("consent") ?: error("Missing consent")
            check(HelperAccess.method == HelperAccess.Method.Standard)
            projection = getSystemService(MediaProjectionManager::class.java).getMediaProjection(Activity.RESULT_OK, consent)
            projection!!.registerCallback(ended, handler)
            live = this; ready = true
            afterApproval(this, intent.getStringExtra("after"))
        } catch (_: Exception) {
            Toast.makeText(this, R.string.standard_failed, Toast.LENGTH_LONG).show(); stopSelf()
        }
        return START_NOT_STICKY
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    private suspend fun take(): Bitmap = withContext(Dispatchers.Main) {
        val current = projection ?: error(getString(R.string.standard_approve))
        val bounds = getSystemService(WindowManager::class.java).maximumWindowMetrics.bounds
        val width = bounds.width(); val height = bounds.height(); val dpi = resources.configuration.densityDpi
        val images = ImageReader.newInstance(width, height, PixelFormat.RGBA_8888, 2)
        reader = images
        var image: Image? = null
        try {
            image = withTimeout(5_000) {
                suspendCancellableCoroutine<Image> { continuation ->
                    images.setOnImageAvailableListener({ source ->
                        val frame = runCatching { source.acquireLatestImage() }.getOrNull() ?: return@setOnImageAvailableListener
                        if (continuation.isActive) continuation.resume(frame) { frame.close() } else frame.close()
                    }, handler)
                    try {
                        if (display == null) {
                            display = current.createVirtualDisplay("EZ ScreenShot", width, height, dpi,
                                DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR, images.surface, null, handler)
                        } else {
                            display!!.resize(width, height, dpi)
                            display!!.surface = images.surface
                        }
                    } catch (e: Exception) { if (continuation.isActive) continuation.resumeWithException(e) }
                }
            }
            withContext(Dispatchers.Default) {
                val frame = image!!
                val plane = frame.planes[0]
                val paddedWidth = plane.rowStride / plane.pixelStride
                val padded = Bitmap.createBitmap(paddedWidth, frame.height, Bitmap.Config.ARGB_8888)
                try {
                    padded.copyPixelsFromBuffer(plane.buffer)
                    if (paddedWidth == frame.width) padded else Bitmap.createBitmap(padded, 0, 0, frame.width, frame.height)
                } finally { if (paddedWidth != frame.width) padded.recycle() }
            }
        } finally {
            runCatching { display?.surface = null }
            image?.close(); images.setOnImageAvailableListener(null, null); images.close()
            if (reader === images) reader = null
        }
    }
    override fun onDestroy() {
        ready = false; if (live === this) live = null
        SnapClient.cancelSnapLater()
        FloatingCaptureService.stop(this)
        runCatching { display?.release() }; display = null
        runCatching { reader?.close() }; reader = null
        projection?.let { it.unregisterCallback(ended); runCatching { it.stop() } }; projection = null
        runCatching { unregisterReceiver(screenOff) }
        super.onDestroy()
    }
    companion object {
        private const val CHANNEL = "standard_capture"
        private const val STOP = "com.silvershadow.ezscreenshot.STOP_STANDARD"
        private var live: StandardCaptureService? = null
        var ready by mutableStateOf(false)
            private set
        suspend fun capture(): Bitmap = live?.take() ?: error("Approve screen capture in EZ ScreenShot first")
        fun stop(context: Context) { context.stopService(Intent(context, StandardCaptureService::class.java)) }
        fun afterApproval(context: Context, after: String?) {
            when (after) {
                "floating" -> FloatingCaptureService.start(context)
                "screenshot" -> SnapClient.snapLater(context, CaptureOptions.screenshotDelay(context), "standard")
            }
        }
    }
}
