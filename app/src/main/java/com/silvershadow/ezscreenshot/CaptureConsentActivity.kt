package com.silvershadow.ezscreenshot

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.media.projection.MediaProjectionConfig
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts

/** Only the system consent UI grants a session. Tokens are not persisted or reused. */
class CaptureConsentActivity : LocalizedActivity() {
    private val approve = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == Activity.RESULT_OK && result.data != null && HelperAccess.method == HelperAccess.Method.Standard) {
            runCatching {
                startForegroundService(Intent(this, StandardCaptureService::class.java)
                    .putExtra("consent", result.data).putExtra("after", intent.getStringExtra("after")))
            }.onFailure { Toast.makeText(this, R.string.standard_failed, Toast.LENGTH_LONG).show() }
        }
        finish()
    }
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState != null) return
        if (StandardCaptureService.ready) { StandardCaptureService.afterApproval(this, intent.getStringExtra("after")); finish(); return }
        val manager = getSystemService(MediaProjectionManager::class.java)
        val request = if (Build.VERSION.SDK_INT >= 34) manager.createScreenCaptureIntent(MediaProjectionConfig.createConfigForDefaultDisplay())
            else manager.createScreenCaptureIntent()
        approve.launch(request)
    }
    companion object {
        fun request(context: Context, after: String = "session") = context.startActivity(
            Intent(context, CaptureConsentActivity::class.java).putExtra("after", after).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}
