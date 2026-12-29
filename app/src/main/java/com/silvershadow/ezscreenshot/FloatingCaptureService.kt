package com.silvershadow.ezscreenshot

import android.app.*
import android.content.*
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.IBinder
import android.provider.Settings
import android.view.*
import android.widget.GridLayout
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.Toast
import androidx.compose.runtime.*
import androidx.core.content.ContextCompat
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.collectLatest
import kotlin.math.abs
import kotlin.math.roundToInt

/** User-started overlay. No pixels are sampled until the user requests a capture. */
class FloatingCaptureService : LocalizedService() {
    private val connectScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private class OverlayButton(context: Context) : ImageButton(context) {
        override fun performClick(): Boolean = super.performClick()
    }
    private lateinit var manager: WindowManager
    private lateinit var root: GridLayout
    private lateinit var button: OverlayButton
    private lateinit var recordButton: OverlayButton
    private lateinit var galleryButton: OverlayButton
    private lateinit var settingsButton: OverlayButton
    private lateinit var closeButton: OverlayButton
    private lateinit var layout: WindowManager.LayoutParams
    private var attached = false
    private var screenOn = true
    private var captureHidden = 0
    private var compact = false
    private var stopSurface: RecordingStopView? = null
    private var recordingHidden = false
    private var exclusionWarningShown = false
    private var closeAfterRecording = false
    private var lastConfiguration = Configuration()
    private var lastWindowWidth = 0
    private var lastWindowHeight = 0
    private val screenEvents = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            screenOn = intent.action != Intent.ACTION_SCREEN_OFF
            if (!screenOn) SnapClient.cancelSnapLater("floating")
            updateVisibility()
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        lastConfiguration = Configuration(resources.configuration)
        live = this
        manager = getSystemService(WindowManager::class.java)
        lastWindowWidth = manager.currentWindowMetrics.bounds.width()
        lastWindowHeight = manager.currentWindowMetrics.bounds.height()
        val notifications = getSystemService(NotificationManager::class.java)
        notifications.createNotificationChannel(AppNotifications.channel(this, CHANNEL, getString(R.string.floating_channel), NotificationManager.IMPORTANCE_LOW))
        val open = PendingIntent.getActivity(this, 41, settingsIntent(this), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val stop = PendingIntent.getService(this, 41, Intent(this, FloatingCaptureService::class.java).setAction(ACTION_STOP), PendingIntent.FLAG_IMMUTABLE)
        startForeground(41, AppNotifications.builder(this, CHANNEL).setSmallIcon(R.drawable.ic_snap)
            .setContentTitle(getString(R.string.app_name)).setContentText(getString(R.string.floating_notification))
            .setContentIntent(open).addAction(Notification.Action.Builder(null, getString(R.string.floating_stop), stop).build())
            .setOngoing(true).setVisibility(Notification.VISIBILITY_SECRET).build())
        if (!Settings.canDrawOverlays(this)) { stopSelf(); return }
        root = GridLayout(this).apply {
            columnCount = FloatingGeometry.BUTTON_COUNT
            setPadding(dp(4), dp(4), dp(4), dp(4))
            elevation = dp(6).toFloat()
            background = GradientDrawable().apply { setColor(Color.rgb(25, 61, 98)); cornerRadius = dp(28).toFloat() }
        }
        fun icon(drawable: Int, description: Int, size: Int) = OverlayButton(this).apply {
            setImageResource(drawable); contentDescription = getString(description)
            setBackgroundColor(Color.TRANSPARENT); scaleType = ImageView.ScaleType.CENTER_INSIDE
            layoutParams = GridLayout.LayoutParams().apply { width = dp(size); height = dp(size) }
            setPadding(dp(12), dp(12), dp(12), dp(12)); isClickable = true; isFocusable = true
        }
        button = icon(R.drawable.ic_floating_camera, R.string.floating_take, 48)
        recordButton = icon(R.drawable.ic_floating_video, R.string.rec_start, 48)
        galleryButton = icon(R.drawable.ic_floating_gallery, R.string.gallery, 48)
        settingsButton = icon(R.drawable.ic_floating_settings, R.string.floating_settings, 48)
        closeButton = icon(R.drawable.ic_floating_close, R.string.floating_close, 48)
        root.addView(button)
        root.addView(recordButton)
        root.addView(galleryButton)
        root.addView(settingsButton)
        root.addView(closeButton)
        closeButton.setOnClickListener { AppLaunchMode.closeFloating(this@FloatingCaptureService) }
        settingsButton.setOnClickListener {
            SnapClient.cancelSnapLater("floating")
            startActivity(settingsIntent(this@FloatingCaptureService))
        }
        galleryButton.setOnClickListener {
            SnapClient.cancelSnapLater("floating")
            startActivity(navigationIntent(this@FloatingCaptureService, MainActivity.OPEN_GALLERY))
        }
        recordButton.setOnClickListener {
            if (Recorder.state != Recorder.State.Idle) return@setOnClickListener
            if (!Recorder.supported()) Toast.makeText(this, R.string.recording_advanced_only, Toast.LENGTH_LONG).show()
            else if (Recorder.state == Recorder.State.Idle) Recorder.start(this) else Recorder.stop(this)
        }
        layout = WindowManager.LayoutParams(WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN, PixelFormat.TRANSLUCENT).apply {
            gravity = Gravity.TOP or Gravity.LEFT
            setFitInsetsTypes(0)
        }
        button.setOnClickListener {
            if (Recorder.state != Recorder.State.Idle) Toast.makeText(this, R.string.mode_busy, Toast.LENGTH_SHORT).show()
            else if (SnapClient.countdown != null) SnapClient.cancelSnapLater()
            else SnapClient.snapLater(this, CaptureOptions.screenshotDelay(this), "floating")
        }
        var startX = 0; var startY = 0; var downX = 0f; var downY = 0f; var moved = false
        val slop = ViewConfiguration.get(this).scaledTouchSlop
        val drag = View.OnTouchListener { view, event ->
            if (!view.isEnabled) return@OnTouchListener true
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    startX = layout.x; startY = layout.y; downX = event.rawX; downY = event.rawY; moved = false; true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = event.rawX - downX; val dy = event.rawY - downY
                    if (abs(dx) > slop || abs(dy) > slop) moved = true
                    if (moved && !compact) { layout.x = startX + dx.roundToInt(); layout.y = startY + dy.roundToInt(); clampAndMove() }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (moved && !compact) savePosition() else if (!moved) view.performClick()
                    true
                }
                MotionEvent.ACTION_CANCEL -> { if (moved && !compact) savePosition(); true }
                else -> false
            }
        }
        button.setOnTouchListener(drag); recordButton.setOnTouchListener(drag); galleryButton.setOnTouchListener(drag)
        settingsButton.setOnTouchListener(drag); closeButton.setOnTouchListener(drag)
        try {
            applyAppearance()
            manager.addView(root, layout); attached = true; running = true
            ContextCompat.registerReceiver(this, screenEvents, IntentFilter().apply {
                addAction(Intent.ACTION_SCREEN_OFF); addAction(Intent.ACTION_SCREEN_ON); addAction(Intent.ACTION_USER_PRESENT)
            }, ContextCompat.RECEIVER_NOT_EXPORTED)
            renderState()
            if (HelperAccess.method != HelperAccess.Method.Standard && Recorder.state == Recorder.State.Idle) connectScope.launch {
                try { SnapClient.connect(applicationContext) } catch (e: CancellationException) { throw e } catch (_: Exception) { /* Next capture reports a useful error. */ }
            }
        } catch (_: Exception) {
            Toast.makeText(this, R.string.floating_start_failed, Toast.LENGTH_LONG).show(); stopSelf()
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            AppLaunchMode.remember(this, false)
            stop(this)
        } else if (intent == null) stopSelf()
        return START_NOT_STICKY
    }

    private fun dp(value: Int) = (resources.displayMetrics.density * value).roundToInt()
    private fun limits(): IntArray {
        val metrics = manager.currentWindowMetrics
        val insets = metrics.windowInsets.getInsetsIgnoringVisibility(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout())
        root.measure(View.MeasureSpec.makeMeasureSpec((metrics.bounds.width() - insets.left - insets.right - dp(12)).coerceAtLeast(1), View.MeasureSpec.AT_MOST),
            View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED))
        return intArrayOf(insets.left + dp(6), insets.top + dp(6),
            (metrics.bounds.width() - insets.right - root.measuredWidth - dp(6)).coerceAtLeast(insets.left + dp(6)),
            (metrics.bounds.height() - insets.bottom - root.measuredHeight - dp(6)).coerceAtLeast(insets.top + dp(6)))
    }
    private fun reposition() {
        if (compact) {
            val bounds = limits()
            layout.x = bounds[2]; layout.y = bounds[1]
            clampAndMove()
            return
        }
        val bounds = limits(); val (x, y) = CaptureOptions.position(this)
        layout.x = (bounds[0] + (bounds[2] - bounds[0]) * x).roundToInt()
        layout.y = (bounds[1] + (bounds[3] - bounds[1]) * y).roundToInt()
        clampAndMove()
    }
    private fun clampAndMove() {
        val bounds = limits(); layout.x = layout.x.coerceIn(bounds[0], bounds[2]); layout.y = layout.y.coerceIn(bounds[1], bounds[3])
        if (attached) runCatching { manager.updateViewLayout(root, layout) }.onFailure { stopSelf() }
    }
    private fun savePosition() {
        val b = limits()
        CaptureOptions.setPosition(this, (layout.x - b[0]).toFloat() / (b[2] - b[0]).coerceAtLeast(1),
            (layout.y - b[1]).toFloat() / (b[3] - b[1]).coerceAtLeast(1))
    }
    private fun applyAppearance() {
        root.alpha = if (compact) 1f else CaptureOptions.opacity(this)
        root.elevation = if (compact) 0f else dp(6).toFloat()
        button.visibility = if (compact) View.GONE else View.VISIBLE
        recordButton.visibility = if (compact) View.GONE else View.VISIBLE
        galleryButton.visibility = if (compact) View.GONE else View.VISIBLE
        settingsButton.visibility = if (compact) View.GONE else View.VISIBLE
        closeButton.visibility = if (compact) View.GONE else View.VISIBLE
        root.setPadding(if (compact) 0 else dp(4), if (compact) 0 else dp(4), if (compact) 0 else dp(4), if (compact) 0 else dp(4))
        root.background = if (compact) null else GradientDrawable().apply {
            setColor(Color.rgb(25, 61, 98))
            cornerRadius = dp(28).toFloat()
        }
        if (compact && stopSurface == null) {
            recordingHidden = false
            exclusionWarningShown = false
            stopSurface = RecordingStopView(this) {
                if (compact && !recordingHidden && Recorder.state != Recorder.State.Idle) warnRecordingExclusion()
            }.apply {
                layoutParams = GridLayout.LayoutParams(GridLayout.spec(0), GridLayout.spec(0)).apply {
                    width = dp(48); height = dp(48)
                }
                setOnClickListener { Recorder.stop(this@FloatingCaptureService) }
                root.addView(this)
            }
        } else if (!compact) {
            stopSurface?.let { root.removeView(it) }
            stopSurface = null
            recordingHidden = false
        }
        val metrics = manager.currentWindowMetrics
        val insets = metrics.windowInsets.getInsetsIgnoringVisibility(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout())
        val availablePixels = metrics.bounds.width() - insets.left - insets.right - dp(12)
        val panel = FloatingGeometry.fitPanel(dp(FloatingGeometry.buttonSize(CaptureOptions.scale(this))), dp(48), availablePixels, dp(4))
        listOf(button, recordButton, galleryButton, settingsButton, closeButton).forEachIndexed { index, view ->
            val pixels = if (compact) dp(FloatingGeometry.STOP_BUTTON) else panel.buttonSize
            view.layoutParams = GridLayout.LayoutParams(GridLayout.spec(index / panel.columns), GridLayout.spec(index % panel.columns)).apply {
                width = pixels; height = pixels
            }
        }
        reposition()
    }
    private fun updateVisibility() {
        if (attached) root.visibility = if (screenOn && !getSystemService(KeyguardManager::class.java).isKeyguardLocked &&
            FloatingVisibilityPolicy.showInApp(AppVisibility.visible, compact) &&
            RecordingOverlayPolicy.mayShowControl(stopRequested = recordingHidden) && captureHidden == 0 && !SnapClient.floatingPending && !SnapClient.capturing) View.VISIBLE else View.INVISIBLE
    }
    private fun warnRecordingExclusion() {
        if (!exclusionWarningShown && !recordingHidden) {
            exclusionWarningShown = true
            Toast.makeText(this, R.string.recording_overlay_warning, Toast.LENGTH_LONG).show()
        }
    }
    private fun renderState() {
        if (!attached) return
        if (closeAfterRecording && (Recorder.captureStopped || Recorder.state == Recorder.State.Idle)) {
            stop(this)
            return
        }
        val recording = Recorder.state != Recorder.State.Idle
        val nextCompact = recording && !Recorder.captureStopped
        val changed = compact != nextCompact
        compact = nextCompact
        button.alpha = if (!recording) 1f else .4f
        button.isEnabled = !recording
        settingsButton.isEnabled = true
        settingsButton.alpha = 1f
        galleryButton.isEnabled = true
        galleryButton.alpha = 1f
        recordButton.isEnabled = !recording
        recordButton.setImageResource(R.drawable.ic_floating_video)
        recordButton.contentDescription = getString(R.string.rec_start)
        recordButton.alpha = if (!recording && Recorder.supported()) 1f else .3f
        closeButton.isEnabled = true
        if (!Recorder.supported()) recordButton.contentDescription = getString(R.string.recording_advanced_only)
        if (changed) applyAppearance()
        updateVisibility()
    }
    override fun onConfigurationChanged(newConfig: Configuration) {
        val bounds = manager.currentWindowMetrics.bounds
        val geometryChanged = newConfig.densityDpi != lastConfiguration.densityDpi ||
            newConfig.orientation != lastConfiguration.orientation ||
            bounds.width() != lastWindowWidth || bounds.height() != lastWindowHeight
        super.onConfigurationChanged(newConfig)
        lastConfiguration = Configuration(newConfig)
        lastWindowWidth = bounds.width()
        lastWindowHeight = bounds.height()
        if (!attached) return
        button.contentDescription = getString(R.string.floating_take)
        settingsButton.contentDescription = getString(R.string.floating_settings)
        galleryButton.contentDescription = getString(R.string.gallery)
        closeButton.contentDescription = getString(R.string.floating_close)
        stopSurface?.contentDescription = getString(R.string.rec_stop)
        // Text/locale/theme changes must not map the saved normalized position again.
        // Window insets can differ while our Activity is foreground, causing a visible jump.
        if (geometryChanged) applyAppearance() else clampAndMove()
        renderState()
    }
    override fun onDestroy() {
        SnapClient.cancelSnapLater("floating")
        connectScope.cancel()
        runCatching { unregisterReceiver(screenEvents) }
        if (attached) runCatching { manager.removeViewImmediate(root) }
        attached = false; running = false
        if (live === this) live = null
        super.onDestroy()
    }
    companion object {
        private const val CHANNEL = "floating_control"
        private const val ACTION_STOP = "com.silvershadow.ezscreenshot.STOP_FLOATING"
        private var liveRef: java.lang.ref.WeakReference<FloatingCaptureService>? = null
        private var live: FloatingCaptureService?
            get() = liveRef?.get()
            set(value) { liveRef = value?.let { java.lang.ref.WeakReference(it) } }
        private fun settingsIntent(context: Context) = navigationIntent(context, MainActivity.OPEN_SETTINGS)
        private fun navigationIntent(context: Context, action: String) = Intent(context, MainActivity::class.java)
            .setAction(action)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        var running by mutableStateOf(false)
            private set
        fun start(context: Context) {
            runCatching { ContextCompat.startForegroundService(context, Intent(context, FloatingCaptureService::class.java)) }
                .onFailure { Toast.makeText(context, R.string.floating_start_failed, Toast.LENGTH_LONG).show() }
        }
        fun stop(context: Context) {
            context.stopService(Intent(context, FloatingCaptureService::class.java))
            if (HelperAccess.method == HelperAccess.Method.Standard) StandardCaptureService.stop(context)
        }
        fun refresh() { live?.applyAppearance() }
        /** Visibility only: never stop capture consent, recording or the user's enabled mode. */
        fun appVisibilityChanged() { live?.updateVisibility() }
        /** App X keeps only active Stop, then closes instead of resurrecting the full toolbar. */
        fun closeWhenRecordingStops() {
            live?.let { it.closeAfterRecording = true; it.renderState() }
        }
        fun recordingControlHidden() = live?.recordingHidden == true
        /** Hide Stop on the tap itself, before any Binder or file work. Main thread only. */
        fun hideStopImmediately() {
            live?.let { if (it.compact) { it.recordingHidden = true; it.updateVisibility() } }
        }
        /** Only after helper acknowledgement: capture controls stay disabled; Settings and X work. */
        fun captureHasStopped() {
            Recorder.captureStopped = true
            live?.renderState()
        }
        /** Main-thread event dispatch, independent of an Activity's Compose frame clock. */
        fun stateChanged() { live?.renderState() }
        /** Let the compositor replace the full toolbar before the first encoded frame. */
        suspend fun settleRecordingLayout() {
            if (live != null) { live?.renderState(); delay(180) }
        }
        /** Wait only at recording start, not once per encoded frame. Do not release this View-owned handle. */
        suspend fun recordingLayer(): SurfaceControl? {
            repeat(50) {
                val current = live ?: return null
                current.stopSurface?.layer()?.let { return it }
                delay(20)
            }
            return null
        }
        suspend fun confirmRecordingExclusion(surface: SurfaceControl?, confirmed: Boolean) {
            live?.let { current ->
                if (surface != null && confirmed && current.stopSurface?.confirmExclusion(surface) == true) {
                    Diagnostics.log(current, "record overlay layer excluded")
                } else current.warnRecordingExclusion()
            }
            // Settle the separate layer before encoding; never hide Stop because exclusion failed.
            delay(180)
        }
        suspend fun hideForCapture() {
            withContext(Dispatchers.Main) { live?.let { it.captureHidden++; it.updateVisibility() } }
            delay(180) // Let the compositor remove our button before capturing.
        }
        suspend fun restoreAfterCapture() = withContext(Dispatchers.Main + NonCancellable) {
            live?.let { it.captureHidden = (it.captureHidden - 1).coerceAtLeast(0); it.updateVisibility() }
        }
    }
}
