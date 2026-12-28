package com.silvershadow.ezscreenshot

import android.content.Context
import android.content.Intent
import android.content.ServiceConnection

/** Public Android capture API, with explicit consent; never delegates to a privileged helper. */
internal object StandardAccess : AccessBackend {
    override fun running() = StandardCaptureService.ready
    override fun allowed() = running()
    override fun requestPermission() = Unit
    override fun addListener(changed: () -> Unit) = Unit
    override fun removeListener(changed: () -> Unit) = Unit
    override fun bind(context: Context, kind: HelperKind, connection: ServiceConnection): Unit =
        error("Standard mode does not bind privileged helpers")
    override fun unbind(context: Context, kind: HelperKind, connection: ServiceConnection, remove: Boolean) = Unit
    override suspend fun stop(context: Context): Boolean { StandardCaptureService.stop(context); return true }
    override fun fixIntent(context: Context) = Intent(context, CaptureConsentActivity::class.java)
    override fun reportLine(context: Context, status: SnapClient.Status) = "Standard Android MediaProjection: $status"
    override fun setupSteps(context: Context, onChanged: () -> Unit) = listOf(SetupStep(
        context.getString(R.string.standard_title), context.getString(R.string.standard_detail), running(),
        actions = listOf(context.getString(R.string.standard_approve) to { context.startActivity(fixIntent(context)) }),
    ))
}
