package com.silvershadow.ezscreenshot

import java.io.File
import org.junit.Assert.*
import org.junit.Test

class FloatingNavigationTest {
    private val root = File("src/main/java/com/silvershadow/ezscreenshot")

    @Test fun fullPanelHidesOnlyWhileAppIsVisible() {
        assertFalse(FloatingVisibilityPolicy.showInApp(appVisible = true, recordingControl = false))
        assertTrue(FloatingVisibilityPolicy.showInApp(appVisible = false, recordingControl = false))
    }

    @Test fun recordingStopRemainsReachableInTheApp() {
        assertTrue(FloatingVisibilityPolicy.showInApp(appVisible = true, recordingControl = true))
        assertTrue(FloatingVisibilityPolicy.showInApp(appVisible = false, recordingControl = true))
    }

    @Test fun gearAndExternalNavigationDoNotEndTheSession() {
        val service = File(root, "FloatingCaptureService.kt").readText()
        val gear = service.substringAfter("settingsButton.setOnClickListener {").substringBefore("recordButton.setOnClickListener")
        assertTrue(gear.contains("startActivity(settingsIntent"))
        assertFalse(gear.contains("stop("))
        assertFalse(gear.contains("Recorder.stop"))
        assertTrue(service.substringAfter("private fun settingsIntent").substringBefore("var running").contains("MainActivity.OPEN_SETTINGS"))
        val navigation = File(root, "MainActivity.kt").readText()
            .substringAfter("private fun applyNavigationRequest").substringBefore("companion object")
        assertFalse(navigation.contains("FloatingCaptureService.stop"))
        assertTrue(navigation.contains("setAction(null)"))
    }

    @Test fun galleryIsBetweenVideoAndSettingsAndKeepsTheSession() {
        val service = File(root, "FloatingCaptureService.kt").readText()
        assertTrue(service.indexOf("root.addView(recordButton)") < service.indexOf("root.addView(galleryButton)"))
        assertTrue(service.indexOf("root.addView(galleryButton)") < service.indexOf("root.addView(settingsButton)"))
        val gallery = service.substringAfter("galleryButton.setOnClickListener {").substringBefore("recordButton.setOnClickListener")
        assertTrue(gallery.contains("MainActivity.OPEN_GALLERY"))
        assertFalse(gallery.contains("stop("))
        assertTrue(service.contains("galleryButton.isEnabled = true"))
        val activity = File(root, "MainActivity.kt").readText()
        assertTrue(activity.contains("OPEN_GALLERY -> Screen.Gallery"))
        assertTrue(activity.contains("outState.putString(NAV_TARGET, requestedScreen.name)"))
    }

    @Test fun visibilityIsEventDrivenAndCannotResurrectStoppedControls() {
        val source = File(root, "AppVisibility.kt").readText()
        assertTrue(source.contains("onActivityStarted"))
        assertTrue(source.contains("onActivityStopped"))
        assertTrue(source.contains("handler.removeCallbacks(background)"))
        assertFalse(source.contains("FloatingCaptureService.start("))
        assertFalse(source.contains("StandardCaptureService.stop("))
        val app = File(root, "AppLanguage.kt").readText()
        assertTrue(app.contains("registerActivityLifecycleCallbacks(AppVisibility)"))
        val service = File(root, "FloatingCaptureService.kt").readText()
        assertTrue(service.contains("FloatingVisibilityPolicy.showInApp(AppVisibility.visible, compact)"))
        assertTrue(service.contains("closeButton.setOnClickListener { AppLaunchMode.closeFloating("))
    }

    @Test fun nonGeometricConfigurationChangesKeepTheCurrentPosition() {
        val service = File(root, "FloatingCaptureService.kt").readText()
        val change = service.substringAfter("override fun onConfigurationChanged").substringBefore("override fun onDestroy")
        assertTrue(change.contains("newConfig.densityDpi != lastConfiguration.densityDpi"))
        assertTrue(change.contains("if (geometryChanged) applyAppearance() else clampAndMove()"))
        assertTrue(change.contains("settingsButton.contentDescription = getString(R.string.floating_settings)"))
    }
}
