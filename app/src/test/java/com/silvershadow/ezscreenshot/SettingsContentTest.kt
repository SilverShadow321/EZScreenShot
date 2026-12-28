package com.silvershadow.ezscreenshot

import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.Assert.*
import org.junit.Test

/** Resource/source contract checks complement installed-emulator navigation and layout tests. */
class SettingsContentTest {
    private fun strings(): Map<String, String> {
        val factory = DocumentBuilderFactory.newInstance().apply {
            setFeature("http://apache.org/xml/features/disallow-doctype-decl", true)
        }
        return File("src/main/res/values").listFiles()!!.filter { it.name.startsWith("strings") }.flatMap { file ->
            val nodes = factory.newDocumentBuilder().parse(file).getElementsByTagName("string")
            (0 until nodes.length).map { index ->
                val node = nodes.item(index)
                node.attributes.getNamedItem("name").nodeValue to node.textContent
            }
        }.toMap()
    }

    @Test fun sectionHeadingsAreDistinctAndConcise() {
        val values = strings()
        val keys = listOf("capture_method", "settings_setup", "timer_title", "floating_appearance",
            "method_title", "settings_captures", "settings_recording", "settings_privacy",
            "settings_appearance", "settings_usage_guide", "settings_about", "active_recording")
        val headings = keys.map { values.getValue(it) }
        assertEquals(keys.size, headings.distinct().size)
        assertTrue(headings.all { it.length in 5..24 })
        assertFalse(values.containsKey("settings_feedback"))
        assertFalse(values.containsKey("settings_updates"))
    }

    @Test fun autoCaptureTerminologyCoversEveryHomeState() {
        val values = strings()
        listOf("watcher_title_on", "watcher_title_off", "watcher_title_starting",
            "watcher_title_blocked", "own_watcher_title_blocked").forEach {
            assertTrue(values.getValue(it).startsWith("Auto Capture:"))
        }
        assertEquals("Auto Capture", values.getValue("tile_watcher"))
    }

    @Test fun removedUpdaterCannotBeStartedOnResumeOrRenderAnOldPrompt() {
        val source = File("src/main/java/com/silvershadow/ezscreenshot/MainActivity.kt").readText()
        assertFalse(source.contains("Updates.checkIfDue"))
        assertFalse(source.contains("UpdateCard("))
        assertFalse(source.contains("UpdatesSection("))
        assertFalse(File("src/main/java/com/silvershadow/ezscreenshot/UpdateChecker.kt").exists())
        assertTrue(source.contains("R.string.diagnostics_tools"))
    }
}
