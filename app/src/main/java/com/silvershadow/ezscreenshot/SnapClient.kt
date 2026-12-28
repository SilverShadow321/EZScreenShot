package com.silvershadow.ezscreenshot

import android.content.ComponentName
import android.content.Context
import android.content.ServiceConnection
import android.os.DeadObjectException
import android.os.IBinder
import android.os.ParcelFileDescriptor
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlin.coroutines.resume

/** App-side access to the capture helper, plus saving the result to the gallery. */
object SnapClient {

    enum class Status { NotRunning, NeedsPermission, Ready }

    /** [uri] is set only when the screenshot was saved; otherwise [message] says what went wrong. */
    data class SnapResult(val message: String, val uri: android.net.Uri? = null)

    private const val TAG = "EZScreenShot"

    /** The connected helper, if any. Shared by manual captures and the watcher. */
    @Volatile
    var service: ICaptureService? = null
        private set

    private var connection: ServiceConnection? = null
    private val connectMutex = Mutex()
    private val captureMutex = Mutex()
    var capturing by mutableStateOf(false)
        private set

    fun status(): Status = when {
        !HelperAccess.running() -> Status.NotRunning
        !HelperAccess.allowed() -> Status.NeedsPermission
        else -> Status.Ready
    }

    /**
     * Binds once and reuses the connection. Binding on every retry leaked one connection per
     * watcher cycle (every 3 s) because nothing called unbindUserService.
     */
    suspend fun connect(context: Context): ICaptureService = connectMutex.withLock {
        service?.takeIf { it.asBinder().pingBinder() }?.let { return@withLock it }
        val app = context.applicationContext
        if (connection != null) disconnect(app)
        try {
            withTimeout(8_000) {
                suspendCancellableCoroutine { cont ->
                    val conn = object : ServiceConnection {
                        override fun onServiceConnected(name: ComponentName, binder: IBinder) {
                            if (connection !== this || !cont.isActive) return
                            val s = ICaptureService.Stub.asInterface(binder)
                            service = s
                            if (cont.isActive) cont.resume(s)
                        }

                        override fun onServiceDisconnected(name: ComponentName) {
                            service = null
                        }
                    }
                    synchronized(this@SnapClient) {
                        connection = conn
                        HelperAccess.bind(app, HelperKind.Capture, conn)
                    }
                }
            }
        } catch (e: TimeoutCancellationException) {
            disconnect(app)
            throw e
        } catch (e: CancellationException) {
            disconnect(app)
            throw e
        }
    }

    @Synchronized
    fun disconnect(context: Context, remove: Boolean = false) {
        val conn = connection ?: return
        connection = null
        service = null
        runCatching { HelperAccess.unbind(context.applicationContext, HelperKind.Capture, conn, remove) }
    }

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    /** Seconds left before a delayed capture, or null when none is pending. Compose observes it. */
    var countdown by mutableStateOf<Int?>(null)
        private set
    private var pendingSnap: Job? = null
    private var pendingSource: String? = null
    var timerRunning by mutableStateOf(false)
        private set
    var floatingPending by mutableStateOf(false)
        private set

    /** Waits [seconds] so the user can switch apps, then captures and shows the result notification. */
    fun snapLater(context: Context, seconds: Int, source: String = "delayed") {
        if (pendingSnap?.isActive == true || (CaptureTimerService.alive && !timerRunning)) return
        val app = context.applicationContext
        val delaySeconds = CaptureOptions.boundedDelay(seconds)
        if (delaySeconds > 0 && !app.getSystemService(android.app.NotificationManager::class.java).areNotificationsEnabled()) {
            android.widget.Toast.makeText(app, R.string.notifications_required, android.widget.Toast.LENGTH_LONG).show()
            return
        }
        countdown = delaySeconds.takeIf { it > 0 }
        pendingSource = source
        timerRunning = true
        floatingPending = source == "floating"
        publishState()
        try {
            app.startForegroundService(android.content.Intent(app, CaptureTimerService::class.java))
        } catch (_: Exception) {
            countdown = null; pendingSource = null; timerRunning = false; floatingPending = false
            publishState()
            SnapNotifier.show(app, SnapResult(app.getString(R.string.timer_start_failed)))
            return
        }
        pendingSnap = appScope.launch {
            try {
                for (left in delaySeconds downTo 1) {
                    countdown = left
                    publishState()
                    delay(1_000)
                }
                countdown = null
                publishState()
                SnapNotifier.show(app, snap(app, source))
            } finally {
                countdown = null
                pendingSource = null
                timerRunning = false
                floatingPending = false
                publishState()
            }
        }
    }

    /** Stops a delayed capture that is still counting down. */
    fun cancelSnapLater(source: String? = null) {
        if (countdown != null && (source == null || source == pendingSource)) pendingSnap?.cancel()
    }

    private fun publishState() { FloatingCaptureService.stateChanged(); CaptureTimerService.refresh() }

    /** Captures the screen and saves it to the selected location. Returns a message for the user. */
    suspend fun snap(context: Context, source: String = "watcher"): SnapResult = withContext(Dispatchers.IO) {
        if (!captureMutex.tryLock()) return@withContext SnapResult(context.getString(R.string.capture_busy))
        try {
            withContext(Dispatchers.Main) { capturing = true; publishState() }
            if (Recorder.state != Recorder.State.Idle) return@withContext SnapResult(context.getString(R.string.capture_busy))
            if (!context.getSystemService(android.os.PowerManager::class.java).isInteractive ||
                context.getSystemService(android.app.KeyguardManager::class.java).isKeyguardLocked) {
                return@withContext SnapResult(context.getString(R.string.capture_locked))
            }
            Diagnostics.log(context, "capture start ($source)")
            when (status()) {
                Status.NotRunning -> return@withContext SnapResult(context.getString(HelperAccess.text(R.string.shizuku_not_running)))
                Status.NeedsPermission -> return@withContext SnapResult(context.getString(HelperAccess.text(R.string.shizuku_permission_missing)))
                Status.Ready -> Unit
            }
            Log.i(TAG, "snap: connecting")
            val saved = if (HelperAccess.method == HelperAccess.Method.Standard) {
                FloatingCaptureService.hideForCapture()
                val bitmap = StandardCaptureService.capture()
                try { CaptureStore.saveBitmap(context, bitmap) } finally { bitmap.recycle() }
            } else {
            val svc = connect(context)
            Log.i(TAG, "snap: connected, capturing")
            // The watcher has just checked the screen; other captures have no such record yet.
            if (source != "watcher" && Diagnostics.isOn(context)) {
                Diagnostics.keepPhoneLog(context, svc)
                runCatching { svc.inspectScreen() }.onSuccess { Diagnostics.logScreen(context, it) }
            }
            FloatingCaptureService.hideForCapture()
            val pfd = withTimeout(15_000) { svc.capture() }
            runCatching { svc.lastCaptureInfo() }.onSuccess { Diagnostics.log(context, "capture done $it") }
            Log.i(TAG, "snap: got pipe, saving")
            // Close the pipe on every path: a leaked read end blocks the helper's writer forever.
            ParcelFileDescriptor.AutoCloseInputStream(pfd).use { input ->
                CaptureStore.save(context) { out -> input.copyTo(out) }
            }
            }
            Log.i(TAG, "snap: saved ${saved.name}")
            Diagnostics.log(context, "saved ${saved.bytes / 1024} KB")
            val result = SnapResult(
                context.getString(R.string.saved_to, saved.name, CaptureStore.locationLabel(context)),
                saved.uri,
            )
            CaptureStatus.record(context, success = true, message = result.message)
            result
        } catch (e: TimeoutCancellationException) {
            // Also a CancellationException, but nobody cancelled: the helper was too slow. Tell the user.
            Log.w(TAG, "snap timed out", e)
            Diagnostics.log(context, "capture failed: no answer in time")
            disconnect(context.applicationContext, remove = true)
            val message = context.getString(R.string.error_helper_slow)
            CaptureStatus.record(context, success = false, message = message)
            SnapResult(message)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "snap failed", e)
            Diagnostics.log(context, "capture failed: ${e.javaClass.simpleName} ${e.message}")
            if (e is DeadObjectException || e is android.os.RemoteException) {
                disconnect(context.applicationContext)
            }
            val detail = e.message ?: e.javaClass.simpleName
            val message = when {
                detail.contains("SurfaceFlinger allows secure layers only") ->
                    context.getString(R.string.error_secure_refused)
                // DRM video comes back in a buffer that only the display hardware may read.
                detail.contains("protected buffers") ->
                    context.getString(R.string.error_protected_video)
                detail.contains("did not answer the capture request") ->
                    context.getString(R.string.error_capture_timeout)
                else -> context.getString(R.string.screenshot_failed, detail)
            }
            CaptureStatus.record(context, success = false, message = message)
            SnapResult(message)
        } finally {
            try {
                FloatingCaptureService.restoreAfterCapture()
            } finally {
                withContext(Dispatchers.Main + kotlinx.coroutines.NonCancellable) { capturing = false; publishState() }
                captureMutex.unlock()
            }
        }
    }
}
