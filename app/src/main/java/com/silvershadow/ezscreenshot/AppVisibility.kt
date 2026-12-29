package com.silvershadow.ezscreenshot

import android.app.Activity
import android.app.Application
import android.os.Bundle
import android.os.Handler
import android.os.Looper

/** Process-local visibility, not a saved choice: leaving the app never starts a stopped service. */
internal object AppVisibility : Application.ActivityLifecycleCallbacks {
    private val handler = Handler(Looper.getMainLooper())
    private var started = 0
    var visible = false
        private set
    private val background = Runnable {
        if (started == 0) setVisible(false)
    }

    private fun setVisible(value: Boolean) {
        if (visible == value) return
        visible = value
        FloatingCaptureService.appVisibilityChanged()
    }

    override fun onActivityStarted(activity: Activity) {
        handler.removeCallbacks(background)
        started++
        setVisible(true)
    }

    override fun onActivityStopped(activity: Activity) {
        started = (started - 1).coerceAtLeast(0)
        // Bridge Activity transitions/configuration recreation without flashing the overlay.
        // One cancellable callback, not a polling loop; no Activity references are retained.
        if (started == 0) handler.postDelayed(background, 250)
    }

    override fun onActivityCreated(activity: Activity, state: Bundle?) = Unit
    override fun onActivityResumed(activity: Activity) = Unit
    override fun onActivityPaused(activity: Activity) = Unit
    override fun onActivitySaveInstanceState(activity: Activity, state: Bundle) = Unit
    override fun onActivityDestroyed(activity: Activity) = Unit
}

internal object FloatingVisibilityPolicy {
    fun showInApp(appVisible: Boolean, recordingControl: Boolean): Boolean =
        !appVisible || recordingControl
}
