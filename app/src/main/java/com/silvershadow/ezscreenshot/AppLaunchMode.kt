package com.silvershadow.ezscreenshot

import android.app.Activity
import android.app.ActivityManager
import android.content.Context
import androidx.compose.foundation.layout.absolutePadding
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp

/** A launch preference only. Never starts a service, capture or recording at boot. */
internal object AppLaunchMode {
    val processId: String = java.util.UUID.randomUUID().toString()
    private fun prefs(context: Context) = context.getSharedPreferences("launch_mode", Context.MODE_PRIVATE)
    fun prefersFloating(context: Context) = prefs(context).getBoolean("floating", false)
    fun remember(context: Context, floating: Boolean) = prefs(context).edit().putBoolean("floating", floating).apply()

    fun shouldRestoreFloating(preferred: Boolean, launcher: Boolean, newEntry: Boolean) =
        preferred && launcher && newEntry

    fun keepRecordingControl(state: Recorder.State) =
        state is Recorder.State.Countdown || state is Recorder.State.Recording

    fun closeFloating(context: Context) {
        remember(context, true)
        FloatingCaptureService.stop(context)
        // Close only our hidden main task, without starting an Activity. The next icon tap is a
        // fresh launch, not a resume of an old Settings/Gallery screen left behind the toolbar.
        context.getSystemService(ActivityManager::class.java).appTasks.forEach { task ->
            runCatching {
                if (task.taskInfo.baseIntent.component?.className == MainActivity::class.java.name)
                    task.finishAndRemoveTask()
            }
        }
    }

    fun closeApp(context: Context) {
        remember(context, false)
        // Closing UI must not discard a video. Keep active recording Stop reachable; a pending
        // save can finish without the full toolbar. Neither path starts a new recording.
        if (keepRecordingControl(Recorder.state)) FloatingCaptureService.closeWhenRecordingStops()
        else FloatingCaptureService.stop(context)
        (context as? Activity)?.finishAndRemoveTask()
    }
}

@Composable
internal fun AppCloseButton(enabled: Boolean = true) {
    val context = LocalContext.current
    IconButton(onClick = { AppLaunchMode.closeApp(context) }, enabled = enabled) {
        Icon(painterResource(R.drawable.ic_floating_close), stringResource(R.string.close_app))
    }
}

/** Stop is physically top-right, including Hebrew; reserve that corner rather than logical end. */
@Composable
internal fun recordingHeaderModifier(): Modifier =
    if (FloatingCaptureService.running && AppLaunchMode.keepRecordingControl(Recorder.state))
        Modifier.absolutePadding(right = 56.dp)
    else Modifier
