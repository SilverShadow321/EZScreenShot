package com.silvershadow.ezscreenshot

import java.io.File
import org.junit.Assert.*
import org.junit.Test

class AppLaunchModeTest {
    private val root = File("src/main/java/com/silvershadow/ezscreenshot")

    @Test fun onlyANewNormalLaunchRestoresThePreferredFloatingMode() {
        listOf(false,true).forEach { preferred ->
            listOf(false,true).forEach { launcher ->
                listOf(false,true).forEach { newEntry ->
                    assertEquals(preferred && launcher && newEntry,
                        AppLaunchMode.shouldRestoreFloating(preferred,launcher,newEntry))
                }
            }
        }
    }

    @Test fun closeButtonsRememberDifferentModesWithoutStoppingVideo() {
        val mode = File(root,"AppLaunchMode.kt").readText()
        val floating = mode.substringAfter("fun closeFloating(").substringBefore("fun closeApp(")
        val app = mode.substringAfter("fun closeApp(").substringBefore("@Composable")
        assertTrue(floating.contains("remember(context, true)"))
        assertTrue(floating.contains("task.finishAndRemoveTask()"))
        assertTrue(app.contains("remember(context, false)"))
        assertTrue(app.contains("FloatingCaptureService.closeWhenRecordingStops()"))
        assertFalse(mode.contains("Recorder.stop("))
        assertFalse(mode.contains("Recorder.start("))
    }

    @Test fun appCloseKeepsOnlyAnActiveStopNotFinishingControls() {
        assertFalse(AppLaunchMode.keepRecordingControl(Recorder.State.Idle))
        assertTrue(AppLaunchMode.keepRecordingControl(Recorder.State.Countdown(3)))
        assertTrue(AppLaunchMode.keepRecordingControl(Recorder.State.Recording(10)))
        assertFalse(AppLaunchMode.keepRecordingControl(Recorder.State.Finishing))
        val service=File(root,"FloatingCaptureService.kt").readText()
        assertTrue(service.contains("closeAfterRecording && (Recorder.captureStopped || Recorder.state == Recorder.State.Idle)"))
        assertTrue(service.indexOf("closeAfterRecording &&") < service.indexOf("val recording = Recorder.state"))
    }

    @Test fun restorationIsOneShotAndUsesTheNormalPermissionChecks() {
        val controls = File(root,"CaptureOptionsPanel.kt").readText()
        assertTrue(controls.contains("launchRequest != handledLaunch"))
        assertTrue(controls.contains("lifecycle.withResumed { toggle(true) }"))
        assertTrue(controls.contains("awaitClose { HelperAccess.removeListener(changed) }"))
        assertTrue(controls.contains("LaunchedEffect(launchRequest, choiceGeneration)"))
        assertTrue(controls.contains("AppLaunchMode.remember(context, enable)"))
        assertTrue(controls.contains("CaptureConsentActivity.request(context, \"floating\")"))
        val activity = File(root,"MainActivity.kt").readText()
        assertTrue(activity.contains("FloatingControls(onChanged, floatingLaunchRequest)"))
        assertTrue(activity.contains("Intent.ACTION_MAIN, newEntry"))
        assertTrue(activity.contains("savedInstanceState.getString(PROCESS_ID) != AppLaunchMode.processId"))
        val service = File(root,"FloatingCaptureService.kt").readText()
        val visits = service.substringAfter("settingsButton.setOnClickListener {").substringBefore("recordButton.setOnClickListener")
        assertFalse(visits.contains("AppLaunchMode.remember"))
    }

    @Test fun closeIsAvailableOnAppScreens() {
        val activity = File(root,"MainActivity.kt").readText()
        assertTrue(Regex("AppCloseButton\\(\\)").findAll(activity).count() >= 4)
        assertTrue(File(root,"GalleryScreen.kt").readText().contains("AppCloseButton(enabled=!busy)"))
    }

    @Test fun recordingStopCannotCoverAppCloseEvenInRtl() {
        val mode=File(root,"AppLaunchMode.kt").readText()
        assertTrue(mode.contains("Modifier.absolutePadding(right = 56.dp)"))
        val activity=File(root,"MainActivity.kt").readText()
        assertTrue(Regex("recordingHeaderModifier\\(\\)").findAll(activity).count() >= 4)
        val gallery=File(root,"GalleryScreen.kt").readText()
        assertTrue(gallery.contains("modifier=recordingHeaderModifier()"))
        assertTrue(gallery.contains("Icon(Icons.Default.CheckCircle"))
    }
}
