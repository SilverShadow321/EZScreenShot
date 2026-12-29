package com.silvershadow.ezscreenshot

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.PowerManager
import android.provider.Settings
import android.text.format.DateUtils
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.TextButton
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import android.content.pm.PackageManager
import android.media.AudioManager
import android.media.MediaPlayer
import android.widget.Toast
import android.widget.VideoView
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import android.database.ContentObserver
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.FileObserver
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.view.Window
import android.view.WindowManager
import java.io.File
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.Switch
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import android.graphics.Bitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.collect

/** Owner-facing privacy choices for the app's own window. */
object AppPrivacy {
    private const val PREFS = "settings"
    private const val KEY_ALLOW_SCREENSHOTS = "allow_own_screenshots"

    fun allowsOwnScreenshots(context: Context): Boolean =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getBoolean(KEY_ALLOW_SCREENSHOTS, false)

    fun setAllowOwnScreenshots(context: Context, allow: Boolean) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putBoolean(KEY_ALLOW_SCREENSHOTS, allow).apply()
    }

    fun applyWindowFlags(window: Window, allow: Boolean) {
        if (allow) {
            window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        } else {
            window.setFlags(WindowManager.LayoutParams.FLAG_SECURE, WindowManager.LayoutParams.FLAG_SECURE)
        }
    }
}

class MainActivity : LocalizedActivity() {

    private var refresh by mutableStateOf(0)
    private var theme by mutableStateOf(ThemeMode.MaterialYou)
    private var navigationRequest by mutableStateOf(0)
    private var requestedScreen by mutableStateOf(Screen.Home)
    private var floatingLaunchRequest by mutableStateOf(0)
    private val accessChanged: () -> Unit = { runOnUiThread { refresh++ } }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        navigationRequest = savedInstanceState?.getInt(NAV_REQUEST) ?: 0
        requestedScreen = Screen.entries.firstOrNull { it.name == savedInstanceState?.getString(NAV_TARGET) }
            ?: if (navigationRequest > 0) Screen.Settings else Screen.Home
        floatingLaunchRequest = savedInstanceState?.getInt(FLOATING_REQUEST) ?: 0
        applyNavigationRequest(intent)
        restoreLaunchMode(intent, savedInstanceState == null || savedInstanceState.getString(PROCESS_ID) != AppLaunchMode.processId)
        AppNotifications.migrate(this)
        // The app shows thumbnails of protected captures; keep them out of recents and casting
        // unless the owner explicitly allows screenshots of EZ ScreenShot itself.
        AppPrivacy.applyWindowFlags(window, AppPrivacy.allowsOwnScreenshots(this))
        theme = ThemePrefs.get(this)
        ThemePrefs.apply(this, theme)
        enableEdgeToEdge()
        HelperAccess.addListener(accessChanged)

        val perms = mutableListOf<String>()
        if (Build.VERSION.SDK_INT >= 33) {
            if (checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED)
                perms.add(Manifest.permission.POST_NOTIFICATIONS)
        }
        if (perms.isNotEmpty()) requestPermissions(perms.toTypedArray(), 1)

        setContent {
            EZScreenShotTheme(theme) {
                App(refresh, theme, navigationRequest, requestedScreen, floatingLaunchRequest, onTheme = { theme = it; ThemePrefs.set(this, it) }) { refresh++ }
            }
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putInt(NAV_REQUEST, navigationRequest)
        outState.putString(NAV_TARGET, requestedScreen.name)
        outState.putInt(FLOATING_REQUEST, floatingLaunchRequest)
        outState.putString(PROCESS_ID, AppLaunchMode.processId)
        super.onSaveInstanceState(outState)
    }

    override fun onResume() {
        super.onResume()
        // Some phones kill the whole app when it leaves the recent apps; Android then does not restart
        // the watcher, and the switch would say "on" with nothing watching. The user left it on, so resume.
        if (!LogcatWatcher.running) LogcatWatcher.resumeIfEnabled(this)
        refresh++
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        applyNavigationRequest(intent)
        restoreLaunchMode(intent, newEntry = true)
    }

    private fun restoreLaunchMode(incoming: Intent?, newEntry: Boolean) {
        if (AppLaunchMode.shouldRestoreFloating(AppLaunchMode.prefersFloating(this), incoming?.action == Intent.ACTION_MAIN, newEntry)) {
            requestedScreen = Screen.Home
            navigationRequest++
            floatingLaunchRequest++
        }
    }

    private fun applyNavigationRequest(incoming: Intent?) {
        if (incoming == null) return
        requestedScreen = when (incoming.action) {
            OPEN_SETTINGS -> Screen.Settings
            OPEN_GALLERY -> Screen.Gallery
            OPEN_HOME -> Screen.Home
            else -> return
        }
        navigationRequest++
        // Consume this one-shot action. Recreating the Activity must not replay it, while
        // a genuinely new request must still take precedence over a restored screen.
        setIntent(Intent(incoming).setAction(null))
    }

    companion object {
        private const val NAV_REQUEST = "ez.navigation.request"
        private const val NAV_TARGET = "ez.navigation.target"
        private const val FLOATING_REQUEST = "ez.floating.request"
        private const val PROCESS_ID = "ez.process.id"
        const val OPEN_SETTINGS = "com.silvershadow.ezscreenshot.OPEN_SETTINGS"
        const val OPEN_HOME = "com.silvershadow.ezscreenshot.OPEN_HOME"
        const val OPEN_GALLERY = "com.silvershadow.ezscreenshot.OPEN_GALLERY"
    }

    override fun onDestroy() {
        HelperAccess.removeListener(accessChanged)
        super.onDestroy()
    }
}

/** Time to switch to the app you want to capture. */

private enum class Screen { Home, Gallery, Settings }

@Composable
private fun App(refreshKey: Int, theme: ThemeMode, navigationRequest: Int, requestedScreen: Screen, floatingLaunchRequest: Int, onTheme: (ThemeMode) -> Unit, onChanged: () -> Unit) {
    // Saveable: picking Light/Dark recreates the activity, and we want to stay on Settings.
    var screen by rememberSaveable { mutableStateOf(requestedScreen) }
    var handledRequest by rememberSaveable { mutableIntStateOf(navigationRequest) }
    val savedScreens = androidx.compose.runtime.saveable.rememberSaveableStateHolder()
    LaunchedEffect(navigationRequest) {
        // Consume each new external request once; configuration changes restore the current screen.
        if (navigationRequest != handledRequest) {
            handledRequest = navigationRequest
            screen = requestedScreen
        }
    }
    Crossfade(targetState = screen, label = "screen") { s ->
        savedScreens.SaveableStateProvider(s.name) {
        when (s) {
            Screen.Home -> HomeScreen(refreshKey, onChanged, floatingLaunchRequest, onSettings = { screen = Screen.Settings }, onGallery = { screen = Screen.Gallery })
            Screen.Gallery -> GalleryScreen(onBack = { screen = Screen.Home })
            Screen.Settings -> SettingsScreen(refreshKey, theme, onTheme, onChanged, onBack = { screen = Screen.Home })
        }
        }
    }
}

// ── Home Screen ──────────────────────────────────────────────────────────────

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun HomeScreen(refreshKey: Int, onChanged: () -> Unit, floatingLaunchRequest: Int, onSettings: () -> Unit, onGallery: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    var showHelp by remember { mutableStateOf(false) }
    @Suppress("UNUSED_EXPRESSION") refreshKey

    val status = SnapClient.status()
    val watcher = LogcatWatcher.state
    val enabled = LogcatWatcher.isEnabled(context)
    val failure = CaptureStatus.failure(context)
    val unsupported = Build.VERSION.SDK_INT < 34 && HelperAccess.method != HelperAccess.Method.Standard
    val compatibilityDismissed = CaptureStatus.compatibilityDismissed(context)
    val startedLabel = stringResource(R.string.watcher_started)
    val stoppedLabel = stringResource(R.string.watcher_stopped)

    fun toggleWatcher() {
        // Read the stored choice at tap time. Compose treats every ::toggleWatcher reference as equal
        // and keeps the first one, so a value captured during composition goes stale.
        val wasEnabled = LogcatWatcher.isEnabled(context)
        if (wasEnabled) LogcatWatcher.stop(context) else LogcatWatcher.start(context)
        onChanged()
        scope.launch {
            delay(300)
            onChanged()
            snackbar.showSnackbar(if (wasEnabled) stoppedLabel else startedLabel)
        }
    }

    Box(Modifier.fillMaxSize()) {
        Scaffold(
            snackbarHost = { SnackbarHost(snackbar) },
            topBar = {
                TopAppBar(
                    modifier = recordingHeaderModifier(),
                    title = { Text(stringResource(R.string.app_name), fontWeight = FontWeight.SemiBold,
                        maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    actions = {
                        IconButton(onClick = onGallery) {
                            Icon(painterResource(R.drawable.ic_gallery), stringResource(R.string.gallery))
                        }
                        IconButton(onClick = onSettings) {
                            Icon(Icons.Default.Settings, stringResource(R.string.settings))
                        }
                        AppCloseButton()
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.background,
                    ),
                )
            },
            containerColor = MaterialTheme.colorScheme.background,
        ) { padding ->
            Column(
                Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp),
                // Keep sections compact; the Description card has its own separation below.
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                if (failure != null || (unsupported && !compatibilityDismissed)) {
                    CaptureProblemCard(
                        failure = failure,
                        onHowToFix = { showHelp = true },
                        onDismiss = {
                            CaptureStatus.dismiss(context)
                            onChanged()
                        },
                    )
                }

                FloatingControls(onChanged, floatingLaunchRequest)

                if (HelperAccess.method == HelperAccess.Method.Standard) {
                    Text(stringResource(R.string.standard_title), Modifier.padding(top = 16.dp))
                }
                else WatcherCard(
                    status = status,
                    watcher = watcher,
                    enabled = enabled,
                    setupStepsLeft = HelperAccess.setupSteps(context, onChanged).count { !it.done },
                    onToggle = ::toggleWatcher,
                    onSetup = onSettings,
                    onFixAccess = {
                        runCatching {
                            context.startActivity(
                                HelperAccess.fixIntent(context).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                            )
                        }
                    },
                    onAllow = { HelperAccess.requestPermission() },
                )

                Spacer(Modifier.height(12.dp))
                SettingsSection(stringResource(R.string.description_title)) {
                    HelpContent(unsupported)
                }

                Spacer(Modifier.height(20.dp))
            }
        }

    }

    if (showHelp) HelpDialog(unsupported = unsupported, onDismiss = { showHelp = false })
}

@Composable
private fun CaptureProblemCard(
    failure: CaptureStatus.Failure?,
    onHowToFix: () -> Unit,
    onDismiss: () -> Unit,
) {
    val content = MaterialTheme.colorScheme.onErrorContainer
    Card(
        Modifier
            .fillMaxWidth()
            .padding(bottom = 12.dp)
            .semantics { liveRegion = LiveRegionMode.Assertive },
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
        shape = RoundedCornerShape(20.dp),
    ) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                stringResource(if (failure != null) R.string.capture_failed_title else R.string.compat_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = content,
            )
            Text(
                failure?.message ?: stringResource(R.string.compat_body),
                fontSize = 13.sp,
                color = content,
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(
                    onClick = onHowToFix,
                    colors = ButtonDefaults.textButtonColors(contentColor = content),
                ) { Text(stringResource(R.string.action_how_to_fix)) }
                TextButton(
                    onClick = onDismiss,
                    colors = ButtonDefaults.textButtonColors(contentColor = content),
                ) { Text(stringResource(R.string.action_dismiss)) }
            }
        }
    }
}

@Composable
private fun WatcherCard(
    status: SnapClient.Status,
    watcher: LogcatWatcher.State,
    enabled: Boolean,
    setupStepsLeft: Int,
    onToggle: () -> Unit,
    onSetup: () -> Unit,
    onFixAccess: () -> Unit,
    onAllow: () -> Unit,
) {
    val context = LocalContext.current
    val ready = status == SnapClient.Status.Ready
    val active = enabled && ready && watcher == LogcatWatcher.State.Active
    val blocked = enabled && !ready
    val unsupported = Build.VERSION.SDK_INT < 34
    val title = stringResource(
        when {
            !enabled -> R.string.watcher_title_off
            active -> R.string.watcher_title_on
            blocked -> HelperAccess.text(R.string.watcher_title_blocked)
            else -> R.string.watcher_title_starting
        },
    )
    val body = stringResource(
        when {
            !enabled -> R.string.watcher_body_off
            active -> R.string.watcher_body_on
            status == SnapClient.Status.NotRunning -> HelperAccess.text(R.string.watcher_body_shizuku)
            status == SnapClient.Status.NeedsPermission -> HelperAccess.text(R.string.watcher_body_permission)
            else -> HelperAccess.text(R.string.watcher_body_starting)
        },
    )
    val attention = LocalAttentionColors.current
    val container = when {
        blocked -> attention.container
        enabled -> MaterialTheme.colorScheme.secondaryContainer
        else -> MaterialTheme.colorScheme.surfaceVariant
    }
    val content = when {
        blocked -> attention.content
        else -> MaterialTheme.colorScheme.onSurface
    }

    Column {
        Card(
            Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = container, contentColor = content),
            shape = RoundedCornerShape(24.dp),
        ) {
            Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .toggleable(value = enabled, role = Role.Switch, onValueChange = { onToggle() })
                        .heightIn(min = 56.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        title,
                        modifier = Modifier.weight(1f),
                        fontSize = 25.sp,
                        lineHeight = 30.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Spacer(Modifier.width(12.dp))
                    Switch(
                        checked = enabled,
                        onCheckedChange = null,
                        modifier = Modifier.clearAndSetSemantics {},
                    )
                }
                Text(body, fontSize = 15.sp, lineHeight = 21.sp)

                when (status) {
                    SnapClient.Status.NotRunning -> Button(
                        onClick = onFixAccess,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
                        shape = RoundedCornerShape(14.dp),
                    ) { Text(stringResource(HelperAccess.text(R.string.action_open_shizuku)), fontWeight = FontWeight.SemiBold) }
                    SnapClient.Status.NeedsPermission -> Button(
                        onClick = onAllow,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
                        shape = RoundedCornerShape(14.dp),
                    ) { Text(stringResource(R.string.action_allow), fontWeight = FontWeight.SemiBold) }
                    SnapClient.Status.Ready -> Unit
                }

                HorizontalDivider(color = content.copy(alpha = .18f))
                StatusRow(
                    label = stringResource(HelperAccess.text(R.string.status_shizuku)),
                    detail = stringResource(if (ready) R.string.shizuku_detail else R.string.shizuku_detail_needed),
                    ok = ready,
                    value = when (status) {
                        SnapClient.Status.Ready -> stringResource(R.string.status_connected)
                        SnapClient.Status.NeedsPermission -> stringResource(R.string.status_permission_needed)
                        SnapClient.Status.NotRunning -> stringResource(R.string.status_not_running)
                    },
                )
                HorizontalDivider(color = content.copy(alpha = .18f))
                StatusRow(
                    label = stringResource(R.string.status_protected_screens),
                    detail = stringResource(
                        if (unsupported) R.string.protected_detail_unsupported else R.string.protected_detail_supported,
                    ),
                    ok = !unsupported,
                    value = stringResource(
                        if (unsupported) R.string.value_android14_needed else R.string.about_supported,
                    ),
                )
            }
        }

        if (setupStepsLeft > 0) {
            TextButton(onClick = onSetup, modifier = Modifier.align(Alignment.CenterHorizontally)) {
                Text(
                    if (setupStepsLeft == 1) {
                        stringResource(R.string.finish_setup_one)
                    } else {
                        stringResource(R.string.finish_setup_many, setupStepsLeft)
                    },
                )
            }
        }
    }
}

@Composable
private fun RecordButton(ready: Boolean) {
    val context = LocalContext.current
    val state = Recorder.state
    // A running recording keeps its Stop button even if Shizuku drops out.
    if (!ready && state == Recorder.State.Idle) return
    val recording = state is Recorder.State.Recording

    OutlinedButton(
        onClick = {
            // Read at tap time, not from the composition that created this lambda.
            when (Recorder.state) {
                Recorder.State.Idle -> Recorder.start(context)
                is Recorder.State.Countdown, is Recorder.State.Recording -> Recorder.stop(context)
                Recorder.State.Finishing -> Unit
            }
        },
        enabled = state != Recorder.State.Finishing,
        modifier = Modifier.padding(top = 12.dp).fillMaxWidth().heightIn(min = 52.dp),
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.5.dp, if (recording) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.outline),
        colors = ButtonDefaults.outlinedButtonColors(
            containerColor = if (recording) MaterialTheme.colorScheme.error else Color.Transparent,
            contentColor = if (recording) MaterialTheme.colorScheme.onError else MaterialTheme.colorScheme.onSurface,
        ),
    ) {
        if (recording) {
            // The square "stop" mark.
            Box(Modifier.size(14.dp).background(MaterialTheme.colorScheme.onError, RoundedCornerShape(3.dp)))
            Spacer(Modifier.width(10.dp))
        }
        Text(
            when (state) {
                Recorder.State.Idle -> stringResource(R.string.action_record)
                is Recorder.State.Countdown -> stringResource(R.string.record_countdown, state.left)
                is Recorder.State.Recording -> stringResource(R.string.record_stop, clockText(state.seconds * 1000L))
                Recorder.State.Finishing -> stringResource(R.string.record_saving)
            },
            fontSize = 16.sp,
            fontWeight = FontWeight.SemiBold,
        )
    }
    if (state == Recorder.State.Idle) {
        val minutes = Recorder.MAX_SECONDS / 60
        Text(
            pluralStringResource(R.plurals.record_hint, minutes, CaptureOptions.recordDelay(context), minutes),
            modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
            textAlign = TextAlign.Center,
            fontSize = 14.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** m:ss */
private fun clockText(ms: Long): String = DateUtils.formatElapsedTime(ms / 1000).removePrefix("0")

@Composable
private fun StatusRow(label: String, detail: String?, ok: Boolean, value: String) {
    val success = LocalSuccessColor.current
    Row(verticalAlignment = Alignment.Top) {
        Box(
            Modifier
                .padding(top = 5.dp)
                .size(9.dp)
                .clip(CircleShape)
                .background(if (ok) success else MaterialTheme.colorScheme.error),
        )
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(label, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
            if (!detail.isNullOrBlank()) {
                Text(detail, fontSize = 13.sp)
            }
        }
        Text(
            value,
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.End,
            color = if (ok) success else MaterialTheme.colorScheme.error,
        )
    }
}

@Composable
internal fun RadioMark(selected: Boolean) {
    Box(
        Modifier
            .size(20.dp)
            .clip(CircleShape)
            .border(
                width = 2.dp,
                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                shape = CircleShape,
            ),
        contentAlignment = Alignment.Center,
    ) {
        if (selected) {
            Box(Modifier.size(10.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary))
        }
    }
}

@Composable
internal fun HelpDialog(unsupported: Boolean, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.help_title)) },
        text = {
            HelpContent(unsupported, Modifier.verticalScroll(rememberScrollState()))
        },
        confirmButton = {
            DialogActionButton(stringResource(R.string.help_close), onClick = onDismiss)
        },
    )
}

/** One source for the always-visible Home description and the existing help dialog. */
@Composable
private fun HelpContent(unsupported: Boolean, modifier: Modifier = Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (HelperAccess.method == HelperAccess.Method.Standard) {
            listOf(R.string.standard_help_1, R.string.standard_help_2, R.string.standard_help_3)
                .forEach { Text(stringResource(it), fontSize = 14.sp, lineHeight = 20.sp) }
        } else {
            Text(stringResource(HelperAccess.text(R.string.help_step_1)), fontSize = 14.sp, lineHeight = 20.sp)
            Text(stringResource(R.string.help_step_2), fontSize = 14.sp, lineHeight = 20.sp)
            Text(stringResource(R.string.help_step_3), fontSize = 14.sp, lineHeight = 20.sp)
            Text(stringResource(R.string.triggers_detail), fontSize = 14.sp, lineHeight = 20.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(stringResource(R.string.help_auto_capture_optional), fontSize = 14.sp, lineHeight = 20.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (unsupported && HelperAccess.method != HelperAccess.Method.Standard) {
            Text(stringResource(R.string.about_android12_note), fontSize = 14.sp, lineHeight = 20.sp,
                color = MaterialTheme.colorScheme.error)
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun CaptureCard(
    item: CaptureStore.Item,
    modifier: Modifier,
    selecting: Boolean,
    selected: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    val context = LocalContext.current
    var thumb by remember(item.uri, item.name, item.date) { mutableStateOf<Bitmap?>(null) }
    var loaded by remember(item.uri) { mutableStateOf(false) }
    LaunchedEffect(item.uri, item.name, item.date) {
        thumb = GalleryThumbnails.load(context, item, 320, 426)
        loaded = true
    }
    val time = captureTime(item.date)
    val storageLabel = stringResource(if (CaptureStore.isGallery(item.uri)) R.string.storage_public_badge else R.string.storage_private_badge)
    val duration = item.durationMs?.let { clockText(it) }
    val description = when {
        !item.isVideo -> stringResource(R.string.capture_content_description, time)
        duration == null -> stringResource(R.string.video_content_description, time)
        else -> stringResource(R.string.video_content_description_length, time, duration)
    }
    val selectedState = selected
    Card(
        modifier = modifier.combinedClickable(
            onClick = onClick,
            onLongClick = onLongClick,
            role = Role.Button,
        ).semantics { if (selecting) this.selected = selectedState },
        colors = CardDefaults.cardColors(containerColor = Color.Transparent),
        shape = RoundedCornerShape(16.dp),
    ) {
        Box {
            Column {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .aspectRatio(3f / 4f)
                        .clip(RoundedCornerShape(16.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(16.dp)),
                ) {
                    val bitmap = thumb
                    if (bitmap != null) {
                        androidx.compose.foundation.Image(
                            bitmap = bitmap.asImageBitmap(),
                            contentDescription = "$description, $storageLabel",
                            contentScale = ContentScale.Crop,
                            // Thumbnails are already target-sized; avoid cubic filtering during flings.
                            filterQuality = FilterQuality.Low,
                            modifier = Modifier.fillMaxSize(),
                        )
                    } else if (!loaded) {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                        }
                    } else {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text(stringResource(R.string.gallery_thumbnail_failed), Modifier.padding(12.dp)) }
                    }
                    // Always reserve the selection marker's space: selecting must not reflow the label.
                    Row(Modifier.fillMaxWidth().padding(start = 6.dp, end = 44.dp, top = 6.dp)) {
                        StorageBadge(CaptureStore.isGallery(item.uri))
                    }
                    if (item.isVideo) {
                        // The description above already says it is a video and how long it is.
                        Row(
                            Modifier
                                .align(Alignment.BottomStart)
                                .padding(8.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(Color.Black.copy(alpha = .7f))
                                .padding(horizontal = 6.dp, vertical = 3.dp)
                                .clearAndSetSemantics {},
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(Icons.Filled.PlayArrow, null, tint = Color.White, modifier = Modifier.size(18.dp))
                            if (duration != null) Text(duration, color = Color.White, fontSize = 13.sp)
                        }
                    }
                }
                Text(
                    time,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp),
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            if (selecting) {
                Box(
                    Modifier
                        .align(Alignment.TopEnd)
                        .padding(8.dp)
                        .size(26.dp)
                        .clip(CircleShape)
                        .background(
                            if (selected) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.surface.copy(alpha = .92f),
                        )
                        .border(1.dp, MaterialTheme.colorScheme.outline, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    if (selected) {
                        Icon(
                            Icons.Filled.CheckCircle,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun CaptureViewer(
    captures: androidx.paging.compose.LazyPagingItems<CaptureStore.Item>,
    initialIndex: Int,
    initialUri: String?,
    index: GalleryIndex,
    onLocationChanged: (String, Int) -> Unit,
    onDismiss: () -> Unit,
    onDeleted: (String) -> Unit,
) {
    val context = LocalContext.current
    val pager = rememberPagerState(initialPage = initialIndex, pageCount = { captures.itemCount })
    var anchorUri by rememberSaveable { mutableStateOf(initialUri) }
    var restoring by remember { mutableStateOf(true) }
    var minimumRevision by remember { mutableLongStateOf(0L) }
    var alignedRevision by remember { mutableLongStateOf(-1L) }
    val entryRevision = remember { index.revision.value }
    var restoreFailed by remember { mutableStateOf(false) }
    var changedItem by remember { mutableStateOf<CaptureStore.Item?>(null) }
    val revision by index.revision.collectAsState()
    val indexing by index.indexing.collectAsState()
    val indexFailed by index.failed.collectAsState()
    val refreshing = captures.loadState.refresh is androidx.paging.LoadState.Loading || indexing
    val viewerFailed = restoreFailed || indexFailed || captures.loadState.refresh is androidx.paging.LoadState.Error
    fun retryViewer() { restoreFailed=false;index.retry();captures.retry() }
    val loadedUris = captures.itemSnapshotList.items.map { it.uri.toString() }
    // Restore by URI, not a potentially shifted row number. Work runs only on metadata/page events.
    LaunchedEffect(revision,refreshing,viewerFailed,loadedUris,anchorUri,minimumRevision) {
        if(refreshing) { restoring=true;return@LaunchedEffect }
        if(viewerFailed) return@LaunchedEffect
        if(captures.itemCount==0 || revision<minimumRevision) return@LaunchedEffect
        if(restoring || alignedRevision!=revision) {
            restoring=true
            try {
            val position = anchorUri?.let { index.positionOf(android.net.Uri.parse(it)) }
            if(position==null && anchorUri!=null && (changedItem!=null || revision<=entryRevision)) return@LaunchedEffect
            val target = GalleryNavigation.restorePosition(position,initialIndex,captures.itemCount) ?: return@LaunchedEffect
            if(pager.currentPage!=target) pager.scrollToPage(target)
            val item=captures[target]
            if(item!=null && (position==null || item.uri.toString()==anchorUri)) {
                anchorUri=item.uri.toString();changedItem=null
                alignedRevision=revision;restoring=false
                onLocationChanged(item.uri.toString(),target)
            }
            } catch(e: kotlinx.coroutines.CancellationException) { throw e }
            catch(_: Exception) { restoreFailed=true }
        }
    }
    LaunchedEffect(pager) {
        snapshotFlow {
            if(!restoring && !indexing && alignedRevision==revision && !pager.isScrollInProgress &&
                captures.loadState.refresh is androidx.paging.LoadState.NotLoading &&
                pager.settledPage in 0 until captures.itemCount)
                captures.itemSnapshotList.let { captures.peek(pager.settledPage) } else null
        }.collect { item ->
            if(item!=null) { anchorUri=item.uri.toString();onLocationChanged(item.uri.toString(),pager.settledPage) }
        }
    }
    var confirm by remember { mutableStateOf(false) }
    val current = changedItem ?: if (pager.currentPage < captures.itemCount) captures[pager.currentPage] else null
    val viewerScope = rememberCoroutineScope()
    val video = current?.isVideo == true
    val location = stringResource(
        when {
            current?.uri?.authority != MediaStore.AUTHORITY -> R.string.location_app
            video -> R.string.location_gallery_video
            else -> R.string.location_gallery
        },
    )
    val deletedMessage = stringResource(if (video) R.string.video_deleted else R.string.screenshot_deleted)
    val deleteFailedMessage =
        stringResource(if (video) R.string.video_delete_failed else R.string.screenshot_delete_failed)

    // The viewer shares the Activity's window and its existing privacy flags.
    val allowOwnScreenshots = AppPrivacy.allowsOwnScreenshots(context)

    BackHandler(onBack = onDismiss)

    if(captures.itemCount==0) {
        Column(Modifier.fillMaxSize().safeDrawingPadding()) {
            Row(Modifier.fillMaxWidth().then(recordingHeaderModifier()),verticalAlignment=Alignment.CenterVertically) {
                IconButton(onClick=onDismiss) { Icon(Icons.AutoMirrored.Filled.ArrowBack,stringResource(R.string.back)) }
                Spacer(Modifier.weight(1f))
                AppCloseButton()
            }
            Box(Modifier.weight(1f).fillMaxWidth(),contentAlignment=Alignment.Center) {
                if(refreshing && !indexFailed) CircularProgressIndicator()
                else Column(horizontalAlignment=Alignment.CenterHorizontally) {
                    Text(stringResource(if(viewerFailed)
                        R.string.gallery_load_failed else R.string.no_captures_title))
                    TextButton(onClick=::retryViewer) {Text(stringResource(R.string.gallery_retry))}
                }
            }
        }
        return
    }

        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        // Use the Activity's real constraints. Older Compose full-screen Dialog measurement can
        // exceed the actual window on edge-to-edge Android/OEM configurations.
        BoxWithConstraints(Modifier.fillMaxSize().safeDrawingPadding()) {
        Column(
            Modifier.fillMaxSize(),
        ) {
            Row(
                Modifier.fillMaxWidth().then(recordingHeaderModifier()).padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onDismiss) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back))
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        stringResource(if (video) R.string.viewer_title_video else R.string.viewer_title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        current?.let { stringResource(R.string.viewer_metadata, relativeTime(context, it.date), location) } ?: "",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Text(
                    stringResource(R.string.viewer_page, pager.currentPage + 1, captures.itemCount),
                    modifier = if (FloatingCaptureService.running && AppLaunchMode.keepRecordingControl(Recorder.state)) Modifier.widthIn(max = 64.dp) else Modifier,
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                AppCloseButton()
            }

            if(viewerFailed) Row(Modifier.fillMaxWidth().padding(horizontal=12.dp),verticalAlignment=Alignment.CenterVertically) {
                Text(stringResource(R.string.gallery_load_failed),Modifier.weight(1f))
                TextButton(onClick=::retryViewer) {Text(stringResource(R.string.gallery_retry))}
            }

            // Measure the real header first; no assumed 80dp height on OEM fonts/large text.
            BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
            val footerLimit = maxHeight
            Column(Modifier.fillMaxSize()) {
            HorizontalPager(
                state = pager,
                modifier = Modifier.weight(1f).fillMaxWidth(),
                // Keeps the same capture on screen when a new one is added in front of it.
                key = { captures.peek(it)?.uri?.toString() ?: it },
            ) { page ->
                val item = (if(page==pager.currentPage) changedItem else null) ?: captures[page] ?: return@HorizontalPager
                androidx.compose.runtime.key(item.uri) {
                if (item.isVideo) {
                    // Only the settled page gets a player, so paging away releases it.
                    VideoCapture(item, active = pager.settledPage == page, secure = !allowOwnScreenshots)
                } else {
                    ZoomableCapture(item)
                }
                }
            }

            CaptureViewerActions(
                current, onChanged={updated,message ->
                    val before=current ?: updated
                    changedItem=updated;anchorUri=updated.uri.toString();restoring=true
                    minimumRevision=revision+1
                    onLocationChanged(updated.uri.toString(),pager.currentPage)
                    index.refreshItem(before,updated)
                    Toast.makeText(context,message,Toast.LENGTH_SHORT).show()
                },
                onShare = { current?.let { shareCapture(context, it.uri) } },
                onDelete = { confirm = true },
                modifier = Modifier.heightIn(max = footerLimit),
                enabled = !restoring,
            )
            }
            }
        }
        }
        }
    if (confirm) {
        AlertDialog(
            onDismissRequest = { confirm = false },
            title = { Text(stringResource(R.string.viewer_delete_title)) },
            text = { Text(stringResource(R.string.viewer_delete_body, location)) },
            confirmButton = {
                DialogActionButton(
                    label = stringResource(R.string.viewer_delete_confirm),
                    destructive = true,
                    onClick = {
                        confirm = false
                        val item = current
                        if (item != null) {
                            viewerScope.launch {
                                val deleted = withContext(Dispatchers.IO) { CaptureStore.delete(context, item.uri) }
                                onDeleted(if (deleted) deletedMessage else deleteFailedMessage)
                            }
                        }
                    },
                )
            },
            dismissButton = {
                DialogActionButton(stringResource(R.string.viewer_cancel), onClick = { confirm = false })
            },
        )
    }
}

@Composable
private fun ZoomableCapture(item: CaptureStore.Item) {
    val context = LocalContext.current
    var bitmap by remember(item.uri) { mutableStateOf<Bitmap?>(null) }
    var loaded by remember(item.uri) { mutableStateOf(false) }
    var scale by remember(item.uri) { mutableStateOf(1f) }
    var offset by remember(item.uri) { mutableStateOf(Offset.Zero) }
    var zoomed by remember(item.uri) { mutableStateOf(false) }
    LaunchedEffect(item.uri) {
        bitmap = withContext(Dispatchers.IO) { CaptureStore.fullImage(context, item.uri) }
        loaded = true
    }
    Box(
        Modifier.fillMaxSize().background(Color.Black),
        contentAlignment = Alignment.Center,
    ) {
        val image = bitmap
        if (image != null) {
            val transform = if (zoomed) {
                Modifier.pointerInput(item.uri) {
                    detectTransformGestures { _, pan, zoom, _ ->
                        scale = (scale * zoom).coerceIn(1f, 4f)
                        offset += pan
                    }
                }
            } else {
                Modifier
            }
            androidx.compose.foundation.Image(
                bitmap = image.asImageBitmap(),
                contentDescription = stringResource(R.string.capture_content_description, relativeTime(context, item.date)),
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(item.uri) {
                        detectTapGestures(
                            onDoubleTap = {
                                zoomed = !zoomed
                                scale = if (zoomed) 2f else 1f
                                offset = Offset.Zero
                            },
                        )
                    }
                    .then(transform)
                    .graphicsLayer {
                        scaleX = scale
                        scaleY = scale
                        translationX = offset.x
                        translationY = offset.y
                    },
            )
        } else if (loaded) {
            Text(stringResource(R.string.gallery_thumbnail_failed), color = Color.White, modifier = Modifier.padding(24.dp))
        } else {
            CircularProgressIndicator(color = Color.White)
        }
    }
}

@Composable
private fun VideoCapture(item: CaptureStore.Item, active: Boolean, secure: Boolean) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var poster by remember(item.uri) { mutableStateOf<Bitmap?>(null) }
    var view by remember(item.uri) { mutableStateOf<VideoView?>(null) }
    var player by remember(item.uri) { mutableStateOf<MediaPlayer?>(null) }
    var playing by remember(item.uri) { mutableStateOf(false) }
    var started by remember(item.uri) { mutableStateOf(false) }
    var failed by remember(item.uri) { mutableStateOf(false) }
    var position by remember(item.uri) { mutableIntStateOf(0) }
    var duration by remember(item.uri) { mutableIntStateOf(item.durationMs?.toInt() ?: 0) }

    LaunchedEffect(item.uri) {
        poster = withContext(Dispatchers.IO) { CaptureStore.videoFrame(context, item.uri, 1080, 2400) }
    }
    DisposableEffect(item.uri, lifecycle) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE) {
                view?.pause()
                playing = false
            }
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
    LaunchedEffect(playing) {
        while (playing) {
            view?.let { position = it.currentPosition }
            delay(200)
        }
    }

    Column(Modifier.fillMaxSize().background(Color.Black)) {
        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            if (active && !failed) {
                AndroidView(
                    factory = { viewContext ->
                        VideoView(viewContext).apply {
                            // Must be set before the surface is created.
                            setSecure(secure)
                            // The videos are silent, so do not stop the user's music.
                            setAudioFocusRequest(AudioManager.AUDIOFOCUS_NONE)
                            setOnPreparedListener { prepared ->
                                player = prepared
                                duration = prepared.duration
                                // Also runs again after the app was in the background.
                                prepared.seekTo(position.coerceAtLeast(1).toLong(), MediaPlayer.SEEK_CLOSEST)
                            }
                            setOnCompletionListener {
                                playing = false
                                position = duration
                            }
                            setOnErrorListener { _, _, _ ->
                                playing = false
                                failed = true
                                true
                            }
                            setVideoURI(item.uri)
                            view = this
                        }
                    },
                    // Paged away or closed: free the player.
                    onRelease = {
                        it.stopPlayback()
                        view = null
                        player = null
                        playing = false
                        started = false
                        position = 0
                    },
                )
            }
            // Covers the empty surface until the user first presses play.
            val frame = poster
            if (frame != null && (!started || failed)) {
                androidx.compose.foundation.Image(
                    bitmap = frame.asImageBitmap(),
                    contentDescription = null,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize().background(Color.Black),
                )
            }
            if (failed) {
                Text(
                    stringResource(R.string.video_play_failed),
                    modifier = Modifier.background(Color.Black.copy(alpha = .7f)).padding(12.dp),
                    color = Color.White,
                )
            }
        }
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val label = stringResource(if (playing) R.string.video_pause else R.string.video_play)
            IconButton(
                onClick = {
                    val video = view
                    if (video != null) {
                        if (video.isPlaying) {
                            video.pause()
                            playing = false
                        } else {
                            if (duration > 0 && position >= duration) {
                                position = 0
                                video.seekTo(0)
                            }
                            video.start()
                            started = true
                            playing = true
                        }
                    }
                },
                enabled = player != null && !failed,
                modifier = Modifier.size(48.dp).semantics { contentDescription = label },
            ) {
                if (playing) {
                    // There is no pause icon in the small icon set.
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        repeat(2) { Box(Modifier.width(5.dp).height(18.dp).background(Color.White)) }
                    }
                } else {
                    Icon(Icons.Filled.PlayArrow, null, tint = Color.White, modifier = Modifier.size(32.dp))
                }
            }
            val seekLabel = stringResource(R.string.video_position)
            Slider(
                value = position.coerceIn(0, duration).toFloat(),
                onValueChange = {
                    position = it.toInt()
                    started = true
                    player?.seekTo(it.toLong(), MediaPlayer.SEEK_CLOSEST)
                },
                valueRange = 0f..duration.coerceAtLeast(1).toFloat(),
                enabled = player != null && !failed,
                colors = SliderDefaults.colors(
                    thumbColor = Color.White,
                    activeTrackColor = Color.White,
                    inactiveTrackColor = Color.White.copy(alpha = .3f),
                ),
                modifier = Modifier.weight(1f).padding(horizontal = 8.dp).semantics { contentDescription = seekLabel },
            )
            Text(
                stringResource(R.string.video_time, clockText(position.toLong()), clockText(duration.toLong())),
                color = Color.White,
                fontSize = 13.sp,
            )
        }
    }
}

/** "Today, 18:21", or the date and time for older captures, in the phone's own format. */
@Composable
private fun captureTime(time: Long): String {
    if (time <= 0) return ""
    val context = LocalContext.current
    val locales = androidx.compose.ui.platform.LocalConfiguration.current.locales.toLanguageTags()
    return remember(time, context, locales) {
    val clock = DateUtils.formatDateTime(context, time, DateUtils.FORMAT_SHOW_TIME)
    if (DateUtils.isToday(time)) context.getString(R.string.capture_today, clock) else DateUtils.formatDateTime(
        context,
        time,
        DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_ABBREV_MONTH or DateUtils.FORMAT_SHOW_TIME,
    )
    }
}

private fun relativeTime(context: Context, time: Long): String =
    if (time <= 0) "" else java.text.DateFormat.getDateTimeInstance(
        java.text.DateFormat.SHORT, java.text.DateFormat.SHORT, context.resources.configuration.locales[0],
    ).format(java.util.Date(time))

private fun shareCapture(context: Context, uri: Uri) {
    if (!shareCaptures(context, listOf(uri))) {
        Toast.makeText(context, R.string.share_failed, Toast.LENGTH_LONG).show()
    }
}

internal fun shareCaptures(context: Context, uris: List<Uri>): Boolean = runCatching {
    context.startActivity(Intent.createChooser(CaptureSharing.intent(uris), null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    true
}.getOrDefault(false)

/** Always-visible setup steps, with the next unfinished step first. */
@Composable
private fun SetupSection(steps: List<SetupStep>) {
    val next = steps.indexOfFirst { !it.done }
    val complete = next == -1
    SettingsSection(stringResource(R.string.settings_setup)) {
        Text(stringResource(R.string.setup_progress, steps.count { it.done }, steps.size),
            fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(8.dp))
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            if (!complete) {
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                    shape = RoundedCornerShape(14.dp),
                ) {
                    Box(Modifier.fillMaxWidth().padding(14.dp)) { SetupRow(next + 1, steps[next], highlighted = true) }
                }
            }
            steps.forEachIndexed { i, step -> if (i != next) SetupRow(i + 1, step, highlighted = false) }
        }
    }
}

@Composable
private fun SetupRow(number: Int, step: SetupStep, highlighted: Boolean) {
    val success = LocalSuccessColor.current
    Row(verticalAlignment = Alignment.Top) {
        Box(Modifier.size(24.dp), contentAlignment = Alignment.Center) {
            if (step.done) {
                Icon(Icons.Filled.CheckCircle, contentDescription = stringResource(R.string.done_description), tint = success, modifier = Modifier.size(24.dp))
            } else {
                Box(
                    Modifier
                        .size(22.dp)
                        .clip(CircleShape)
                        .border(1.5.dp, if (highlighted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        "$number", fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                        color = if (highlighted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(step.title, fontWeight = if (step.done) FontWeight.Normal else FontWeight.SemiBold)
            if (!step.done) {
                DescriptionExpander { Text(step.detail, fontSize = 14.sp) }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 4.dp)) {
                    step.actions.forEachIndexed { i, (label, action) ->
                        if (i == 0 && highlighted) {
                            Button(onClick = action, enabled = step.ready, shape = RoundedCornerShape(12.dp)) { Text(label) }
                        } else if (i == 0) {
                            FilledTonalButton(onClick = action, enabled = step.ready, shape = RoundedCornerShape(12.dp)) { Text(label) }
                        } else {
                            TextButton(onClick = action, enabled = step.ready) { Text(label) }
                        }
                    }
                }
            }
        }
    }
}

// ── Settings Screen ──────────────────────────────────────────────────────────

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SettingsScreen(refreshKey: Int, theme: ThemeMode, onTheme: (ThemeMode) -> Unit, onChanged: () -> Unit, onBack: () -> Unit) {
    val context = LocalContext.current
    var storageMode by remember { mutableStateOf(CaptureStore.mode(context)) }
    var allowScreenshots by remember { mutableStateOf(AppPrivacy.allowsOwnScreenshots(context)) }
    fun setAllowScreenshots(allow: Boolean) {
        allowScreenshots = allow
        AppPrivacy.setAllowOwnScreenshots(context, allow)
        (context as? Activity)?.let { AppPrivacy.applyWindowFlags(it.window, allow) }
    }
    @Suppress("UNUSED_EXPRESSION") refreshKey
    val scroll = rememberScrollState()
    BackHandler(onBack = onBack)
    // Read here, not inside the section, so that the buttons follow when the helper starts or stops.
    val ownRunning = HelperAccess.running()
    var stopping by remember { mutableStateOf(false) }
    val stopScope = rememberCoroutineScope()

    if (stopping) {
        AlertDialog(
            onDismissRequest = { stopping = false },
            title = { Text(stringResource(if (HelperAccess.method == HelperAccess.Method.Shizuku) R.string.stop_shizuku_title else R.string.stop_own_title)) },
            text = { Text(stringResource(if (HelperAccess.method == HelperAccess.Method.Shizuku) R.string.stop_shizuku_body else R.string.stop_own_body)) },
            confirmButton = {
                DialogActionButton(
                    label = stringResource(R.string.stop_confirm),
                    destructive = true,
                    onClick = {
                        stopping = false
                        stopScope.launch {
                            if (!HelperAccess.stop(context)) {
                                val busy = Recorder.state != Recorder.State.Idle
                                Toast.makeText(context, if (busy) R.string.method_busy else R.string.stop_failed, Toast.LENGTH_SHORT).show()
                            }
                            onChanged()
                        }
                    },
                )
            },
            dismissButton = {
                DialogActionButton(stringResource(R.string.viewer_cancel), onClick = { stopping = false })
            },
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                modifier = recordingHeaderModifier(),
                title = { Text(stringResource(R.string.settings), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back))
                    }
                },
                actions = { AppCloseButton() },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                ),
            )
        },
        containerColor = MaterialTheme.colorScheme.background,
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(scroll)
                .padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            LanguageSection()
            if (Recorder.state != Recorder.State.Idle) SettingsSection(stringResource(R.string.active_recording)) { RecordButton(ready = true) }
            CaptureMethodPanel(onChanged)
            SetupSection(HelperAccess.setupSteps(context, onChanged))

            CaptureOptionsPanel(onChanged)

            if (HelperAccess.method != HelperAccess.Method.Standard) SettingsSection(stringResource(R.string.method_title)) {
                Text(stringResource(if (HelperAccess.method == HelperAccess.Method.Shizuku) R.string.method_shizuku else R.string.method_own), fontWeight = FontWeight.Medium)
                DescriptionExpander { Text(stringResource(if (HelperAccess.method == HelperAccess.Method.Shizuku) R.string.method_shizuku_detail else R.string.method_own_detail)) }
                if (ownRunning) {
                    OutlinedButton(onClick = { stopping = true }, modifier = Modifier.fillMaxWidth()) {
                        Text(stringResource(if (HelperAccess.method == HelperAccess.Method.Shizuku) R.string.stop_shizuku else R.string.stop_own))
                    }
                } else {
                    Button(onClick = { context.startActivity(HelperAccess.fixIntent(context)) }, modifier = Modifier.fillMaxWidth()) {
                        Text(stringResource(HelperAccess.text(R.string.action_open_shizuku)))
                    }
                }
            }

            SettingsSection(stringResource(R.string.settings_captures)) {
                Column(Modifier.selectableGroup()) {
                    CaptureStore.Mode.entries.forEach { mode ->
                        val selected = storageMode == mode
                        SettingsRadioOption(
                            stringResource(if (mode == CaptureStore.Mode.Gallery) R.string.storage_gallery else R.string.storage_app),
                            selected,
                        ) {
                            if (!selected) {
                                CaptureStore.setMode(context, mode)
                                storageMode = mode
                            }
                        }
                    }
                }
            // Storage descriptions are grouped below both choices, never under each radio button.
            DescriptionExpander {
                Text(stringResource(R.string.storage_gallery) + ": " + stringResource(R.string.storage_gallery_detail), fontSize = 14.sp)
                Text(stringResource(R.string.storage_app) + ": " + stringResource(R.string.storage_app_detail), fontSize = 14.sp)
            }
            }

            if (Recorder.supported()) {
                SettingsSection(stringResource(R.string.settings_recording)) {
                    var fps by remember { mutableStateOf(Recorder.fps(context)) }
                    Text(stringResource(R.string.recording_fps), fontSize = 14.sp)
                    Column(Modifier.selectableGroup()) {
                        Recorder.FPS_CHOICES.forEach { choice ->
                            SettingsRadioOption(stringResource(R.string.fps_title, choice), fps == choice) {
                                Recorder.setFps(context, choice)
                                fps = choice
                            }
                        }
                    }
                    DescriptionExpander {
                        listOf(R.string.fps_15_detail, R.string.fps_20_detail, R.string.fps_30_detail).forEachIndexed { index, detail ->
                            Text(stringResource(R.string.fps_title, Recorder.FPS_CHOICES[index]) + ": " + stringResource(detail), fontSize = 14.sp)
                        }
                    Text(
                        stringResource(R.string.recording_note),
                        fontSize = 14.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    }
                }
            }

            SettingsSection(stringResource(R.string.settings_privacy)) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = 56.dp)
                        .clickable { setAllowScreenshots(!allowScreenshots) },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            stringResource(R.string.allow_screenshots_title),
                            fontWeight = FontWeight.Medium,
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Switch(
                        checked = allowScreenshots,
                        onCheckedChange = { setAllowScreenshots(it) },
                    )
                }
                DescriptionExpander { Text(stringResource(R.string.allow_screenshots_detail), fontSize = 14.sp, lineHeight = 20.sp) }
            }
            SettingsSection(stringResource(R.string.settings_appearance)) {
                Column(Modifier.selectableGroup()) {
                    ThemeMode.entries.forEach { mode ->
                        SettingsRadioOption(stringResource(mode.labelRes), mode == theme) {
                            if (mode != theme) onTheme(mode)
                        }
                    }
                }
            }

            FoldingSection(
                title = stringResource(R.string.settings_usage_guide),
                detail = stringResource(R.string.settings_how_it_works_detail),
                initiallyOpen = false,
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (HelperAccess.method == HelperAccess.Method.Standard) {
                        listOf(R.string.standard_help_1, R.string.standard_help_2, R.string.standard_help_3)
                            .forEach { Text(stringResource(it), fontSize = 14.sp) }
                    } else {
                    listOf(
                        HelperAccess.text(R.string.how_it_works_1),
                        HelperAccess.text(R.string.how_it_works_2),
                        R.string.how_it_works_3,
                        R.string.how_it_works_4,
                        R.string.how_it_works_5,
                    ).forEach { Text(stringResource(it), fontSize = 14.sp) }
                    Text(
                        stringResource(R.string.settings_triggers),
                        modifier = Modifier.padding(top = 6.dp),
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(stringResource(R.string.triggers_detail), fontSize = 14.sp)
                    }
                }
            }

            SettingsSection(stringResource(R.string.settings_about)) {
                val versionName = remember {
                    runCatching {
                        context.packageManager.getPackageInfo(context.packageName, 0).versionName
                    }.getOrNull() ?: ""
                }
                Row {
                    Text(stringResource(R.string.about_version), Modifier.weight(1f), fontSize = 14.sp)
                    Text(versionName, fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Spacer(Modifier.height(4.dp))
                Row {
                    Text(stringResource(R.string.about_min_android), Modifier.weight(1f), fontSize = 14.sp)
                    Text(stringResource(R.string.about_min_android_value), fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                AboutLink(R.string.about_more_apps, R.string.about_more_apps_value, R.string.about_more_apps_url)
            }

            SettingsSection(stringResource(R.string.about_compatibility)) {
                DescriptionExpander { Text(stringResource(R.string.about_android12_note), fontSize = 14.sp, lineHeight = 20.sp) }
            }

            SettingsSection(stringResource(R.string.about_licensing)) {
                DescriptionExpander { Text(stringResource(R.string.fork_credit), fontSize = 14.sp, lineHeight = 20.sp) }
                AboutLink(R.string.about_source, R.string.about_source_value, R.string.about_source_url)
                AboutLink(R.string.about_licence, R.string.about_licence_value, R.string.about_licence_url)
            }

            SettingsSection(stringResource(R.string.about_responsible_title)) {
                DescriptionExpander { Text(stringResource(R.string.about_responsible_text), fontSize = 14.sp, lineHeight = 20.sp) }
            }

            Spacer(Modifier.height(20.dp))
        }
    }
}

/** An About row that opens a web page in the browser. */
@Composable
private fun AboutLink(label: Int, value: Int, url: Int) {
    val context = LocalContext.current
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button) {
                runCatching {
                    context.startActivity(
                        Intent(Intent.ACTION_VIEW, android.net.Uri.parse(context.getString(url)))
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                    )
                }.onFailure {
                    android.widget.Toast.makeText(context, R.string.about_no_browser, android.widget.Toast.LENGTH_SHORT).show()
                }
            }
            .heightIn(min = 48.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(stringResource(label), Modifier.weight(1f), fontSize = 14.sp)
        Text(
            stringResource(value),
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.primary,
        )
    }
}

/** A settings card that opens and closes when its heading is tapped. */
@Composable
private fun FoldingSection(
    title: String,
    detail: String,
    initiallyOpen: Boolean,
    container: Color = MaterialTheme.colorScheme.surfaceVariant,
    content: Color = MaterialTheme.colorScheme.onSurface,
    leading: (@Composable () -> Unit)? = null,
    body: @Composable () -> Unit,
) {
    // Keyed on the default, so finishing the last setup step folds the card and losing one opens it.
    var open by rememberSaveable(initiallyOpen) { mutableStateOf(initiallyOpen) }
    val state = stringResource(if (open) R.string.section_open else R.string.section_closed)
    Card(
        Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = container, contentColor = content),
        shape = RoundedCornerShape(16.dp),
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .clickable(role = Role.Button) { open = !open }
                .semantics { stateDescription = state }
                .padding(20.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (leading != null) {
                leading()
                Spacer(Modifier.width(12.dp))
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                SettingsHeading(title)
                Text(detail, fontSize = 14.sp)
            }
            Icon(
                if (open) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown,
                contentDescription = null,
            )
        }
        if (open) Box(Modifier.padding(start = 20.dp, end = 20.dp, bottom = 20.dp)) { body() }
    }
}

@Composable
private fun SettingsSection(title: String, content: @Composable () -> Unit) {
    Card(
        Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant,
            contentColor = MaterialTheme.colorScheme.onSurface,
        ),
        shape = RoundedCornerShape(16.dp),
    ) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            SettingsHeading(title)
            Spacer(Modifier.height(4.dp))
            content()
        }
    }
}
