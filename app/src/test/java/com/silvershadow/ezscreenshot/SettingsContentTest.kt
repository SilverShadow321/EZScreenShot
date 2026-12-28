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
            "settings_appearance", "settings_usage_guide", "settings_about", "active_recording",
            "about_compatibility", "about_licensing", "about_responsible_title")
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
            assertEquals("Auto Capture", values.getValue(it))
        }
        assertEquals("Auto Capture", values.getValue("tile_watcher"))
    }

    @Test fun homeDescriptionAndDialogShareModeAwareHelp() {
        val values = strings()
        assertEquals("Description", values.getValue("description_title"))
        assertTrue(values.getValue("help_step_3").contains("independently of Auto Capture"))
        assertTrue(values.getValue("help_auto_capture_optional").contains("does not unlock screenshots system-wide"))
        val source = File("src/main/java/com/silvershadow/ezscreenshot/MainActivity.kt").readText()
        assertTrue(source.contains("SettingsSection(stringResource(R.string.description_title))"))
        assertEquals(2, Regex("HelpContent\\(unsupported[),]").findAll(source).count())
        val content = source.substringAfter("private fun HelpContent(").substringBefore("private fun rememberCaptureItems(")
        assertTrue(content.contains("HelperAccess.Method.Standard"))
        assertTrue(content.contains("R.string.standard_help_1"))
        assertTrue(content.contains("HelperAccess.text(R.string.help_step_1)"))
    }

    @Test fun homeDescriptionDoesNotHaveADuplicateHowItWorksButton() {
        val source = File("src/main/java/com/silvershadow/ezscreenshot/MainActivity.kt").readText()
        val home = source.substringAfter("private fun HomeScreen(").substringBefore("private fun CaptureProblemCard(")
        assertTrue(home.contains("SettingsSection(stringResource(R.string.description_title))"))
        assertTrue(home.contains("HelpContent(unsupported)"))
        assertFalse(source.contains("R.string.settings_how_it_works)"))
        assertFalse(source.contains("onHelp: () -> Unit"))
        assertTrue(home.contains("onHowToFix = { showHelp = true }"))
        // Empty Gallery help and contextual troubleshooting remain useful; only Home was redundant.
        val gallery = File("src/main/java/com/silvershadow/ezscreenshot/GalleryScreen.kt").readText()
        assertTrue(gallery.contains("R.string.settings_how_it_works)"))
    }

    @Test fun languageIsTheFirstSettingsSection() {
        val source = File("src/main/java/com/silvershadow/ezscreenshot/MainActivity.kt").readText()
        val settings = source.substringAfter("private fun SettingsScreen(")
        assertTrue(settings.indexOf("LanguageSection()") < settings.indexOf("R.string.active_recording"))
        assertTrue(settings.indexOf("LanguageSection()") < settings.indexOf("CaptureMethodPanel(onChanged)"))
        assertEquals(1, Regex("LanguageSection\\(\\)").findAll(settings).count())
    }

    @Test fun removedUpdaterCannotBeStartedOnResumeOrRenderAnOldPrompt() {
        val source = File("src/main/java/com/silvershadow/ezscreenshot/MainActivity.kt").readText()
        assertFalse(source.contains("Updates.checkIfDue"))
        assertFalse(source.contains("UpdateCard("))
        assertFalse(source.contains("UpdatesSection("))
        assertFalse(File("src/main/java/com/silvershadow/ezscreenshot/UpdateChecker.kt").exists())
        assertFalse(source.contains("R.string.diagnostics_tools"))
        assertFalse(File("src/main/java/com/silvershadow/ezscreenshot/ReportScreen.kt").exists())
    }

    @Test fun setupIsANormalSectionWithNoCollapseState() {
        val source = File("src/main/java/com/silvershadow/ezscreenshot/MainActivity.kt").readText()
        val setup = source.substringAfter("private fun SetupSection(").substringBefore("private fun SetupRow(")
        assertTrue(setup.contains("SettingsSection(stringResource(R.string.settings_setup))"))
        assertTrue(setup.contains("R.string.setup_progress"))
        assertTrue(setup.contains("SetupRow("))
        assertFalse(setup.contains("FoldingSection("))
        assertFalse(setup.contains("initiallyOpen"))
    }

    @Test fun settingsExplanationsHaveSeparateSubjectParagraphs() {
        val values = strings()
        val modes = values.getValue("capture_method_hint").split("\\n\\n")
        assertEquals(4, modes.size)
        listOf("Standard Android:", "Wireless Debugging", "Shizuku:", "Additional information:")
            .forEachIndexed { index, prefix -> assertTrue(modes[index].startsWith(prefix)) }
        val delays = values.getValue("timer_hint").split("\\n\\n")
        assertEquals(3, delays.size)
        listOf("Screenshot delay:", "Recording delay:", "Additional information:")
            .forEachIndexed { index, prefix -> assertTrue(delays[index].startsWith(prefix)) }
        assertEquals(3, values.getValue("fork_credit").split("\\n\\n").size)
        assertEquals(2, values.getValue("about_responsible_text").split("\\n\\n").size)
    }
}
