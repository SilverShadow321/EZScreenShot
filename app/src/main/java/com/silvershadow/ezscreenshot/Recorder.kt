package com.silvershadow.ezscreenshot

import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** App-side state and settings of the screen recorder. The UI only reads [state] and calls start/stop. */
object Recorder {

    sealed interface State {
        data object Idle : State
        /** Seconds left before recording starts, so the user can switch apps. */
        data class Countdown(val left: Int) : State
        data class Recording(val seconds: Int) : State
        /** Stop was asked for; the video file is being finished. */
        data object Finishing : State
    }

    /** Observed by Compose; changed on the main thread only. */
    var state by mutableStateOf<State>(State.Idle)
        internal set

    const val MAX_SECONDS = 120
    val FPS_CHOICES = listOf(15, 20, 30)
    private const val DEFAULT_FPS = 20
    private const val PREFS = "settings"
    private const val KEY_FPS = "record_fps"

    /** Android 14+ only: older versions refuse protected screens to every non-system app. */
    fun supported(): Boolean = Build.VERSION.SDK_INT >= 34 && HelperAccess.method != HelperAccess.Method.Standard

    fun fps(context: Context): Int =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getInt(KEY_FPS, DEFAULT_FPS)
            .takeIf { it in FPS_CHOICES } ?: DEFAULT_FPS

    fun setFps(context: Context, fps: Int) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putInt(KEY_FPS, fps).apply()
    }

    /** Set by [stop] when the service has not come up yet. */
    internal var cancelRequested = false
        private set

    /** Capture-stop acknowledgement survives closing/reopening the floating service during saving. */
    internal var captureStopped = false

    /** Starts the countdown and then the recording. Problems are reported by notification. */
    fun start(context: Context) {
        if (state != State.Idle) return
        val app = context.applicationContext
        val problem = when {
            !supported() -> R.string.rec_error_unsupported
            else -> when (SnapClient.status()) {
                SnapClient.Status.NotRunning -> HelperAccess.text(R.string.shizuku_not_running)
                SnapClient.Status.NeedsPermission -> HelperAccess.text(R.string.shizuku_permission_missing)
                SnapClient.Status.Ready -> null
            }
        }
        if (problem != null) {
            RecordService.showFailure(app, app.getString(problem))
            return
        }
        cancelRequested = false
        captureStopped = false
        update(app, State.Countdown(CaptureOptions.recordDelay(app)))
        try {
            app.startForegroundService(Intent(app, RecordService::class.java))
        } catch (e: Exception) {
            Log.w("EZScreenShot", "recording service did not start: $e")
            update(app, State.Idle)
            RecordService.showFailure(app, app.getString(R.string.rec_error_start))
        }
    }

    /** Cancels a countdown, or ends the recording and saves the video. */
    fun stop(context: Context) {
        if (state == State.Idle) return
        FloatingCaptureService.hideStopImmediately()
        val service = RecordService.instance
        if (service != null) service.requestStop("user") else cancelRequested = true
    }

    /** Main thread only. The tile follows when the kind of state changes. */
    internal fun update(context: Context, next: State) {
        if (next == State.Idle) captureStopped = false
        val changed = next::class != state::class
        state = next
        FloatingCaptureService.stateChanged()
        if (changed) RecordTileService.refresh(context)
    }
}
