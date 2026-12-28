package com.silvershadow.ezscreenshot

import android.app.PendingIntent
import android.content.Intent
import android.os.Build
import android.service.quicksettings.TileService

/** Quick Settings tile: opens an invisible activity (which collapses the shade) that takes the screenshot. */
class SnapTileService : LocalizedTileService() {

    @android.annotation.SuppressLint("StartActivityAndCollapseDeprecated") // Intent overload is required on Android 12–13; the call is API-guarded.
    override fun onClick() {
        val intent = Intent(this, SnapActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (Build.VERSION.SDK_INT >= 34) {
            startActivityAndCollapse(PendingIntent.getActivity(this, 0, intent, PendingIntent.FLAG_IMMUTABLE))
        } else {
            @Suppress("DEPRECATION")
            startActivityAndCollapse(intent)
        }
    }
}
