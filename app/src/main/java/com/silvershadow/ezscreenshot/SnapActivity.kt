package com.silvershadow.ezscreenshot

import android.app.Activity
import android.os.Bundle
import android.widget.Toast
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Invisible activity used by the tile: finishes at once, then captures after the shade has closed. */
class SnapActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val app = applicationContext
        if (HelperAccess.method == HelperAccess.Method.Standard && !StandardCaptureService.ready) {
            CaptureConsentActivity.request(this, "screenshot"); finish(); return
        }
        scope.launch {
            delay(700)
            SnapClient.snapLater(app, CaptureOptions.screenshotDelay(app), "tile")
        }
        finish()
    }

    private companion object {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    }
}
