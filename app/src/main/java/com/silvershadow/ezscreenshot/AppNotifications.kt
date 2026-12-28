package com.silvershadow.ezscreenshot

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context

/** Android does not let apps change badging after a channel is submitted. Migrate once. */
internal object AppNotifications {
    private const val SUFFIX = ".no_badge"
    private fun id(base: String) = base + SUFFIX

    fun channel(context: Context, base: String, name: CharSequence, importance: Int): NotificationChannel {
        val manager = context.getSystemService(NotificationManager::class.java)
        val old = manager.getNotificationChannel(base)
        return NotificationChannel(id(base), name, old?.importance ?: importance).apply {
            setShowBadge(false)
            if (old != null) {
                description = old.description
                group = old.group
                setSound(old.sound, old.audioAttributes)
                vibrationPattern = old.vibrationPattern
                enableVibration(old.shouldVibrate())
                enableLights(old.shouldShowLights())
                lightColor = old.lightColor
                lockscreenVisibility = old.lockscreenVisibility
                if (manager.isNotificationPolicyAccessGranted) setBypassDnd(old.canBypassDnd())
            }
        }
    }

    fun builder(context: Context, base: String) = Notification.Builder(context, id(base))
        .setBadgeIconType(Notification.BADGE_ICON_NONE).setNumber(0)

    fun migrate(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java)
        val old = manager.notificationChannels.filterNot { it.id.endsWith(SUFFIX) }
        if (old.isEmpty()) return
        old.forEach { manager.createNotificationChannel(channel(context, it.id, it.name, it.importance)) }
        // Dismiss only obsolete result notifications, never a running foreground-service control.
        manager.activeNotifications.filter {
            !it.notification.channelId.endsWith(SUFFIX) && it.notification.flags and Notification.FLAG_FOREGROUND_SERVICE == 0
        }.forEach { manager.cancel(it.tag, it.id) }
        val active = manager.activeNotifications.map { it.notification.channelId }.toSet()
        old.filterNot { it.id in active }.forEach { manager.deleteNotificationChannel(it.id) }
    }
}
