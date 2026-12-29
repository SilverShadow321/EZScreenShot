package com.silvershadow.ezscreenshot

import android.content.Intent
import android.content.res.ColorStateList
import android.net.Uri
import android.provider.Settings
import android.widget.SeekBar
import android.widget.Toast
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.lifecycle.withResumed
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import kotlin.math.roundToInt

@Composable
internal fun CaptureMethodPanel(onChanged: () -> Unit) {
    val context = LocalContext.current
    ElevatedCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SettingsHeading(stringResource(R.string.capture_method))
            Column(Modifier.selectableGroup()) {
            HelperAccess.Method.entries.forEach { method ->
                val title = when (method) {
                    HelperAccess.Method.Standard -> R.string.standard_title
                    HelperAccess.Method.Own -> R.string.method_own
                    HelperAccess.Method.Shizuku -> R.string.method_shizuku
                }
                SettingsRadioOption(stringResource(title), HelperAccess.method == method) {
                    if (!HelperAccess.choose(context, method)) Toast.makeText(context, R.string.mode_busy, Toast.LENGTH_LONG).show()
                    onChanged()
                }
            }
            }
            DescriptionExpander { Text(stringResource(R.string.capture_method_hint), fontSize = 14.sp, lineHeight = 20.sp) }
        }
    }
}

/** A single large Start/Stop toggle on Home. No mode card is duplicated in Settings. */
@Composable
internal fun FloatingControls(onChanged: () -> Unit, launchRequest: Int = 0) {
    val context = LocalContext.current
    val running = FloatingCaptureService.running
    var launching by rememberSaveable { mutableStateOf(false) }
    var handledLaunch by rememberSaveable { mutableIntStateOf(0) }
    var choiceGeneration by remember { mutableIntStateOf(0) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(running, launching) {
        if (running && launching) {
            launching = false
            (context as? android.app.Activity)?.moveTaskToBack(true)
        }
    }
    fun toggle(enable: Boolean) {
        choiceGeneration++
        AppLaunchMode.remember(context, enable)
        launching = enable
        if (!enable) FloatingCaptureService.stop(context)
        else if (!context.getSystemService(android.app.NotificationManager::class.java).areNotificationsEnabled()) {
            Toast.makeText(context, R.string.notifications_required, Toast.LENGTH_LONG).show()
            context.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName))
        } else if (!Settings.canDrawOverlays(context)) {
            runCatching { context.startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${context.packageName}"))) }
            Toast.makeText(context, R.string.floating_permission_hint, Toast.LENGTH_LONG).show()
        } else if (HelperAccess.method == HelperAccess.Method.Standard && !StandardCaptureService.ready) {
            CaptureConsentActivity.request(context, "floating")
        } else if (SnapClient.status() != SnapClient.Status.Ready) {
            context.startActivity(HelperAccess.fixIntent(context))
        } else FloatingCaptureService.start(context)
        onChanged()
    }
    LaunchedEffect(launchRequest, choiceGeneration) {
        if (launchRequest != 0 && launchRequest != handledLaunch) {
            handledLaunch = launchRequest
            lifecycle.withResumed { }
            // A previously started daemon can report just after this process is recreated.
            // Wait for its existing callback, not a timer/polling loop or automatic pairing.
            if (HelperAccess.method == HelperAccess.Method.Own && SnapClient.status() == SnapClient.Status.NotRunning) {
                withTimeoutOrNull(2_000) {
                    callbackFlow {
                        val changed: () -> Unit = { trySend(Unit) }
                        HelperAccess.addListener(changed)
                        trySend(Unit)
                        awaitClose { HelperAccess.removeListener(changed) }
                    }.first { HelperAccess.method != HelperAccess.Method.Own || SnapClient.status() != SnapClient.Status.NotRunning }
                }
            }
            lifecycle.withResumed { toggle(true) }
        }
    }
    Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
        Row(Modifier.fillMaxWidth().toggleable(running, role = Role.Switch, onValueChange = ::toggle)
            .heightIn(min = 76.dp).padding(horizontal = 22.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(if (running) R.string.floating_stop_short else R.string.floating_start_short),
                Modifier.weight(1f), fontSize = 26.sp, fontWeight = FontWeight.SemiBold)
            Switch(running, onCheckedChange = null, modifier = Modifier.clearAndSetSemantics {})
        }
    }
}

@Composable
internal fun CaptureOptionsPanel(onChanged: () -> Unit) {
    val context = LocalContext.current
    var shot by remember { mutableIntStateOf(CaptureOptions.screenshotDelay(context)) }
    var record by remember { mutableIntStateOf(CaptureOptions.recordDelay(context)) }
    var opacity by remember { mutableIntStateOf((CaptureOptions.opacity(context) * 100).roundToInt()) }
    var scale by remember { mutableIntStateOf((CaptureOptions.scale(context) * 100).roundToInt()) }
    Column(verticalArrangement = Arrangement.spacedBy(20.dp)) {
        ElevatedCard(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SettingsHeading(stringResource(R.string.timer_title))
                PreferenceSlider(stringResource(R.string.timer_screenshot), shot, 0, CaptureOptions.MAX_DELAY,
                    stringResource(R.string.timer_seconds_short, shot), changed = {
                        shot = it; CaptureOptions.setScreenshotDelay(context, it); onChanged()
                    })
                PreferenceSlider(stringResource(R.string.timer_recording), record, 0, CaptureOptions.MAX_DELAY,
                    stringResource(R.string.timer_seconds_short, record), changed = {
                        record = it; CaptureOptions.setRecordDelay(context, it); onChanged()
                    })
                DescriptionExpander { Text(stringResource(R.string.timer_hint), fontSize = 14.sp, lineHeight = 20.sp) }
            }
        }
        ElevatedCard(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SettingsHeading(stringResource(R.string.floating_appearance))
                PreferenceSlider(stringResource(R.string.opacity_label), opacity, 20, 100,
                    stringResource(R.string.percent_short, opacity), changed = { opacity = it }, finished = {
                        CaptureOptions.setOpacity(context, opacity / 100f); FloatingCaptureService.refresh(); onChanged()
                    })
                PreferenceSlider(stringResource(R.string.size_label), scale, 80, 140,
                    stringResource(R.string.percent_short, scale), changed = { scale = it }, finished = {
                        CaptureOptions.setScale(context, scale / 100f); FloatingCaptureService.refresh(); onChanged()
                    })
            }
        }
    }
}

/** One consistent, accessible section-heading style throughout Settings. */
@Composable
internal fun SettingsHeading(title: String) {
    Text(title, Modifier.semantics { heading() }, fontSize = 22.sp, lineHeight = 28.sp, fontWeight = FontWeight.SemiBold)
}

/** Only explanatory copy folds; changing a setting never requires opening this panel. */
@Composable
internal fun DescriptionExpander(body: @Composable () -> Unit) {
    var open by rememberSaveable { mutableStateOf(false) }
    val state = stringResource(if (open) R.string.section_open else R.string.section_closed)
    Column {
        TextButton(onClick = { open = !open }, modifier = Modifier.fillMaxWidth().semantics {
            stateDescription = state
        }) {
            Text(stringResource(R.string.description_title), Modifier.weight(1f), textAlign = androidx.compose.ui.text.style.TextAlign.Start)
            Icon(if (open) androidx.compose.material.icons.Icons.Filled.KeyboardArrowUp else androidx.compose.material.icons.Icons.Filled.KeyboardArrowDown, null)
        }
        if (open) Column(Modifier.padding(bottom = 8.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) { body() }
    }
}

/** Classic thin Android track/round thumb with readable value and equal 48dp step targets. */
@Composable
private fun PreferenceSlider(title: String, value: Int, min: Int, max: Int, display: String,
                             changed: (Int) -> Unit, finished: () -> Unit = {}) {
    val currentChange by rememberUpdatedState(changed)
    val currentFinish by rememberUpdatedState(finished)
    val tint = MaterialTheme.colorScheme.primary.toArgb()
    val track = MaterialTheme.colorScheme.outline.copy(alpha = .3f).toArgb()
    Column {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(title, Modifier.weight(1f))
            Text(display, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onPrimaryContainer)
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            FilledTonalIconButton(onClick = { currentChange((value - 1).coerceAtLeast(min)); currentFinish() },
                enabled = value > min, modifier = Modifier.size(48.dp)) {
                Icon(painterResource(R.drawable.ic_decrease), stringResource(R.string.slider_decrease, title), Modifier.size(26.dp))
            }
            AndroidView(modifier = Modifier.weight(1f).height(48.dp), factory = { context ->
                SeekBar(context).apply {
                    this.max = max - min
                    progress = value - min
                    setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                        override fun onProgressChanged(bar: SeekBar, progress: Int, fromUser: Boolean) {
                            if (fromUser) {
                                currentChange(progress + min)
                                // Keyboard/accessibility adjustments do not send a touch-stop event.
                                if (!bar.isPressed) currentFinish()
                            }
                        }
                        override fun onStartTrackingTouch(bar: SeekBar) = Unit
                        override fun onStopTrackingTouch(bar: SeekBar) { currentFinish() }
                    })
                }
            }, update = { bar ->
                bar.contentDescription = title
                bar.progressTintList = ColorStateList.valueOf(tint)
                bar.thumbTintList = ColorStateList.valueOf(tint)
                bar.progressBackgroundTintList = ColorStateList.valueOf(track)
                if (bar.progress != value - min) bar.progress = value - min
            })
            FilledTonalIconButton(onClick = { currentChange((value + 1).coerceAtMost(max)); currentFinish() },
                enabled = value < max, modifier = Modifier.size(48.dp)) {
                Icon(Icons.Filled.Add, stringResource(R.string.slider_increase, title), Modifier.size(26.dp))
            }
        }
    }
}
