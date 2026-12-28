package com.silvershadow.ezscreenshot

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.foundation.selection.selectable
import androidx.compose.ui.semantics.Role
import kotlin.math.roundToInt

@Composable
internal fun CaptureMethodPanel(onChanged: () -> Unit) {
    val context = LocalContext.current
    ElevatedCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.capture_method), fontWeight = FontWeight.SemiBold)
            HelperAccess.Method.entries.forEach { method ->
                val title = when (method) {
                    HelperAccess.Method.Standard -> R.string.standard_title
                    HelperAccess.Method.Own -> R.string.method_own
                    HelperAccess.Method.Shizuku -> R.string.method_shizuku
                }
                Row(Modifier.fillMaxWidth().selectable(selected = HelperAccess.method == method, role = Role.RadioButton, onClick = {
                        if (!HelperAccess.choose(context, method)) Toast.makeText(context, R.string.mode_busy, Toast.LENGTH_LONG).show()
                        onChanged()
                    }), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                    RadioButton(HelperAccess.method == method, onClick = null)
                    Text(stringResource(title))
                }
            }
            Text(stringResource(R.string.capture_method_hint), style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
internal fun StandardCaptureCard() {
    val context = LocalContext.current
    val left = SnapClient.countdown
    ElevatedCard(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.standard_title), fontWeight = FontWeight.SemiBold)
            Text(stringResource(R.string.standard_detail))
            Button(onClick = {
                if (left != null) SnapClient.cancelSnapLater()
                else if (!StandardCaptureService.ready) CaptureConsentActivity.request(context, "screenshot")
                else SnapClient.snapLater(context, CaptureOptions.screenshotDelay(context), "manual")
            }, enabled = !SnapClient.capturing && (!SnapClient.timerRunning || left != null)) {
                Text(if (left != null) stringResource(R.string.floating_cancel, left) else stringResource(R.string.floating_take))
            }
            if (StandardCaptureService.ready) OutlinedButton(onClick = { StandardCaptureService.stop(context) }) {
                Text(stringResource(R.string.standard_stop))
            }
        }
    }
}

@Composable
internal fun FloatingControls(onChanged: () -> Unit, detailed: Boolean = false) {
    val context = LocalContext.current
    LaunchedEffect(FloatingCaptureService.running) {
        if (FloatingCaptureService.running) (context as? android.app.Activity)?.moveTaskToBack(true)
    }
    ElevatedCard(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.floating_title), fontWeight = FontWeight.SemiBold)
            Text(stringResource(if (detailed) R.string.floating_hint else R.string.floating_hint_short), style = MaterialTheme.typography.bodySmall)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                Text(if (FloatingCaptureService.running) stringResource(R.string.floating_on) else stringResource(R.string.floating_off), Modifier.weight(1f))
                Switch(checked = FloatingCaptureService.running, modifier = Modifier.semantics { contentDescription = context.getString(R.string.floating_title) }, onCheckedChange = { enable ->
                    if (!enable) FloatingCaptureService.stop(context)
                    else if (!context.getSystemService(android.app.NotificationManager::class.java).areNotificationsEnabled()) {
                        Toast.makeText(context, R.string.notifications_required, Toast.LENGTH_LONG).show()
                        context.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName))
                    }
                    else if (!Settings.canDrawOverlays(context)) {
                        runCatching { context.startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${context.packageName}"))) }
                        Toast.makeText(context, R.string.floating_permission_hint, Toast.LENGTH_LONG).show()
                    } else if (HelperAccess.method == HelperAccess.Method.Standard && !StandardCaptureService.ready) {
                        CaptureConsentActivity.request(context, "floating")
                    } else if (SnapClient.status() != SnapClient.Status.Ready) {
                        context.startActivity(HelperAccess.fixIntent(context))
                    } else FloatingCaptureService.start(context)
                    onChanged()
                })
            }
        }
    }
}

@Composable
internal fun CaptureOptionsPanel(onChanged: () -> Unit) {
    val context = LocalContext.current
    var shot by remember { mutableIntStateOf(CaptureOptions.screenshotDelay(context)) }
    var record by remember { mutableIntStateOf(CaptureOptions.recordDelay(context)) }
    var opacity by remember { mutableFloatStateOf(CaptureOptions.opacity(context)) }
    var scale by remember { mutableFloatStateOf(CaptureOptions.scale(context)) }
    ElevatedCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.timer_title), fontWeight = FontWeight.SemiBold)
            DelayControl(stringResource(R.string.timer_screenshot), shot) {
                shot = it; CaptureOptions.setScreenshotDelay(context, it); onChanged()
            }
            DelayControl(stringResource(R.string.timer_recording), record) {
                record = it; CaptureOptions.setRecordDelay(context, it); onChanged()
            }
            Text(stringResource(R.string.timer_hint), style = MaterialTheme.typography.bodySmall)
            HorizontalDivider()
            Text(stringResource(R.string.floating_appearance), fontWeight = FontWeight.SemiBold)
            Text(stringResource(R.string.floating_opacity, (opacity * 100).roundToInt()))
            Slider(value = opacity, onValueChange = { opacity = it }, valueRange = .2f..1f,
                onValueChangeFinished = { CaptureOptions.setOpacity(context, opacity); FloatingCaptureService.refresh(); onChanged() })
            Text(stringResource(R.string.floating_size, (scale * 100).roundToInt()))
            Slider(value = scale, onValueChange = { scale = it }, valueRange = .8f..1.4f,
                onValueChangeFinished = { CaptureOptions.setScale(context, scale); FloatingCaptureService.refresh(); onChanged() })
            FloatingControls(onChanged, detailed = true)
        }
    }
}

@Composable
private fun DelayControl(title: String, value: Int, changed: (Int) -> Unit) {
    Text(stringResource(R.string.timer_value, title, value))
    Row {
        OutlinedButton(onClick = { changed((value - 1).coerceAtLeast(0)) }, enabled = value > 0) { Text("−") }
        Slider(value = value.toFloat(), onValueChange = { changed(it.roundToInt()) },
            valueRange = 0f..CaptureOptions.MAX_DELAY.toFloat(), steps = CaptureOptions.MAX_DELAY - 1,
            modifier = Modifier.weight(1f).padding(horizontal = 8.dp))
        OutlinedButton(onClick = { changed((value + 1).coerceAtMost(CaptureOptions.MAX_DELAY)) }, enabled = value < CaptureOptions.MAX_DELAY) { Text("+") }
    }
}
