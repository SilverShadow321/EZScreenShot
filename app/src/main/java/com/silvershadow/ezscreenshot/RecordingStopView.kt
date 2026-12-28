package com.silvershadow.ezscreenshot

import android.content.Context
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.PorterDuff
import android.view.SurfaceControl
import android.view.SurfaceHolder
import android.view.SurfaceView

/** A separate, explicitly excludable layer; no per-frame app-side drawing or polling. */
internal class RecordingStopView(context: Context, private val onUnprotectedSurface: () -> Unit) : SurfaceView(context), SurfaceHolder.Callback {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private var ready = false
    private var excluded = false

    init {
        setZOrderOnTop(true)
        holder.setFormat(PixelFormat.TRANSLUCENT)
        holder.addCallback(this)
        isClickable = true
        isFocusable = true
        contentDescription = context.getString(R.string.rec_stop)
    }

    override fun getAccessibilityClassName(): CharSequence = android.widget.Button::class.java.name
    override fun performClick(): Boolean = super.performClick()

    fun layer(): SurfaceControl? = if (ready) surfaceControl?.takeIf { it.isValid } else null

    fun confirmExclusion(expected: SurfaceControl): Boolean {
        if (layer() !== expected) return false
        excluded = true
        drawControl()
        return true
    }

    override fun surfaceCreated(holder: SurfaceHolder) {
        ready = true
        excluded = false
        drawControl()
        // A replacement layer must never show pixels in an already-running recording.
        if (Recorder.state !is Recorder.State.Countdown) post(onUnprotectedSurface)
    }

    override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) = drawControl()
    override fun surfaceDestroyed(holder: SurfaceHolder) { ready = false; excluded = false }

    private fun drawControl() {
        if (!ready) return
        val canvas = runCatching { holder.lockCanvas() }.getOrNull() ?: return
        try {
            canvas.drawColor(Color.TRANSPARENT, PorterDuff.Mode.CLEAR)
            if (RecordingOverlayPolicy.mayDraw(excluded, Recorder.state is Recorder.State.Countdown)) {
                val alpha = canvas.saveLayerAlpha(0f, 0f, width.toFloat(), height.toFloat(), 128)
                val x = width / 2f
                val y = height / 2f
                paint.color = Color.rgb(221, 235, 250)
                canvas.drawCircle(x, y, minOf(x, y), paint)
                paint.color = Color.rgb(23, 54, 84)
                val half = 6 * resources.displayMetrics.density
                canvas.drawRect(x - half, y - half, x + half, y + half, paint)
                canvas.restoreToCount(alpha)
            }
        } finally { runCatching { holder.unlockCanvasAndPost(canvas) } }
    }
}
