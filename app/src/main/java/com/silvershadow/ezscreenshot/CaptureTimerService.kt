package com.silvershadow.ezscreenshot

import android.app.*
import android.content.Intent
import android.content.Context
import android.content.BroadcastReceiver
import android.content.IntentFilter
import android.os.IBinder
import androidx.compose.runtime.snapshotFlow
import androidx.core.content.ContextCompat
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.collectLatest

/** Keeps a user-requested countdown alive after switching apps; Stop never schedules a capture. */
class CaptureTimerService : LocalizedService() {
    private val screenOff = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) { SnapClient.cancelSnapLater() }
    }
    override fun onBind(intent: Intent?): IBinder? = null
    private fun notification(): Notification {
        val left = SnapClient.countdown
        val builder = AppNotifications.builder(this, CHANNEL).setSmallIcon(R.drawable.ic_snap)
            .setContentTitle(getString(R.string.app_name))
            .setContentText(if (left == null) getString(R.string.timer_capturing) else getString(R.string.timer_notification, left))
            .setOngoing(true).setVisibility(Notification.VISIBILITY_SECRET)
        if (left != null) builder.addAction(Notification.Action.Builder(null, getString(R.string.timer_cancel),
            PendingIntent.getService(this, 42, Intent(this, CaptureTimerService::class.java).setAction(CANCEL), PendingIntent.FLAG_IMMUTABLE)).build())
        return builder.build()
    }
    override fun onCreate() {
        super.onCreate()
        alive = true
        getSystemService(NotificationManager::class.java).createNotificationChannel(AppNotifications.channel(this, CHANNEL, getString(R.string.timer_channel), NotificationManager.IMPORTANCE_LOW))
        startForeground(42, notification())
        live = this
        ContextCompat.registerReceiver(this, screenOff, IntentFilter(Intent.ACTION_SCREEN_OFF), ContextCompat.RECEIVER_NOT_EXPORTED)
        update()
    }
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == CANCEL) SnapClient.cancelSnapLater()
        if (intent == null) stopSelf()
        return START_NOT_STICKY
    }
    override fun onDestroy() {
        SnapClient.cancelSnapLater(); alive = false
        if (live === this) live = null
        runCatching { unregisterReceiver(screenOff) }
        super.onDestroy()
    }
    private fun update() {
        if (!SnapClient.timerRunning) stopSelf() else getSystemService(NotificationManager::class.java).notify(42, notification())
    }
    companion object {
        private const val CHANNEL = "capture_timer"
        private const val CANCEL = "com.silvershadow.ezscreenshot.CANCEL_TIMER"
        var alive = false
            private set
        private var live: CaptureTimerService? = null
        fun refresh() { live?.update() }
    }
}
