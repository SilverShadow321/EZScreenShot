package com.silvershadow.ezscreenshot

import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.Assert.*
import org.junit.Test
import kotlin.math.pow

class GalleryPresentationTest {
    private val source = File("src/main/java/com/silvershadow/ezscreenshot")

    @Test fun badgesRemainSingleLineAndKeepSelectionSpace() {
        val badge = File(source, "StorageBadge.kt").readText()
        assertTrue(badge.contains("maxLines = 1"))
        assertTrue(badge.contains("contentDescription = description"))
        assertTrue(badge.contains("border = BorderStroke(1.dp, ink)"))
        val main = File(source, "MainActivity.kt").readText()
        assertTrue(main.contains("padding(start = 6.dp, end = 44.dp, top = 6.dp)"))
        assertFalse(main.contains("max = if (selecting)"))
        for (lang in listOf("values", "values-ru", "values-iw")) {
            val doc = DocumentBuilderFactory.newInstance().newDocumentBuilder()
                .parse(File("src/main/res/$lang/strings.xml"))
            val strings = doc.getElementsByTagName("string")
            for (i in 0 until strings.length) {
                val node = strings.item(i)
                if (node.attributes.getNamedItem("name").nodeValue in setOf("storage_public_compact", "storage_private_compact")) {
                    assertTrue("Compact $lang", node.textContent.length in 1..12)
                }
            }
        }
    }

    @Test fun pastelBadgeTextHasNormalTextContrast() {
        fun luminance(rgb: Long): Double {
            fun channel(shift: Int): Double {
                val v = ((rgb shr shift) and 255).toDouble() / 255
                return if (v <= .04045) v / 12.92 else ((v + .055) / 1.055).pow(2.4)
            }
            return .2126 * channel(16) + .7152 * channel(8) + .0722 * channel(0)
        }
        val badge = File(source, "StorageBadge.kt").readText()
        val colors = Regex("0xFF([A-F0-9]{6})").findAll(badge).map { it.groupValues[1].toLong(16) }.toList()
        assertEquals(4, colors.size)
        for (i in 0..1) {
            assertTrue("Badge contrast", (luminance(colors[i]) + .05) / (luminance(colors[i + 2]) + .05) >= 4.5)
        }
    }

    @Test fun viewerOwnsSafeAreaAndProvidesScrollableActions() {
        val main = File(source, "MainActivity.kt").readText()
        val viewer = main.substringAfter("internal fun CaptureViewer(").substringBefore("private fun ZoomableCapture(")
        assertFalse(viewer.contains("DialogProperties("))
        assertFalse(Regex("(?<!Alert)Dialog\\(").containsMatchIn(viewer))
        assertTrue(main.contains("BoxWithConstraints(Modifier.fillMaxSize().safeDrawingPadding())"))
        assertTrue(main.contains("BoxWithConstraints(Modifier.weight(1f).fillMaxWidth())"))
        assertFalse(main.contains("maxHeight - 80.dp"))
        val actions = File(source, "PrivateCaptureActions.kt").readText()
        assertTrue(actions.contains("modifier.fillMaxWidth().verticalScroll(rememberScrollState())"))
        val grid = File(source, "ViewerActionGrid.kt").readText()
        assertTrue(grid.contains("coerceAtLeast(48.dp)"))
        assertTrue(grid.contains("toDp() + 16.dp"))
        assertTrue(grid.contains("maxOf { it.heightPx }"))
        assertTrue(grid.contains("Modifier.weight(1f).height(actionHeight)"))
        assertTrue(grid.contains("all { it.fits }"))
        val labels = File(source, "ViewerActionText.kt").readText()
        assertTrue(labels.contains("softWrap = false"))
        assertTrue(grid.contains("ActionLabelLayout.wrap(label, textWidth)"))
        val gallery = File(source, "GalleryScreen.kt").readText()
        assertTrue(gallery.contains("if (viewing) {"))
        assertTrue(gallery.contains("BackHandler(enabled = !viewing)"))
    }

    @Test fun popupActionsUseConsistentAccessibleOutlines() {
        val button = File(source, "DialogActionButton.kt").readText()
        assertTrue(button.contains("OutlinedButton("))
        assertTrue(button.contains("border = BorderStroke(1.dp, outline)"))
        assertTrue(button.contains("heightIn(min = 48.dp)"))
        assertTrue(button.contains("Box(Modifier.padding(4.dp))"))
        assertTrue(button.contains("if (destructive) colors.error"))
        assertTrue(button.contains("softWrap = false, maxLines = 1"))
        for (file in listOf("MainActivity.kt", "GalleryScreen.kt", "PrivateCaptureActions.kt")) {
            val content = File(source, file).readText()
            assertFalse("Borderless confirm in $file", Regex("confirmButton\\s*=\\s*\\{\\s*TextButton").containsMatchIn(content))
            assertFalse("Borderless dismiss in $file", Regex("dismissButton\\s*=\\s*\\{\\s*TextButton").containsMatchIn(content))
        }
    }

    @Test fun bothTimerControlsUseTheSameTenSecondLimit() {
        assertEquals(10, CaptureOptions.MAX_DELAY)
        val panel = File(source, "CaptureOptionsPanel.kt").readText()
        assertTrue(panel.contains("shot, 0, CaptureOptions.MAX_DELAY"))
        assertTrue(panel.contains("record, 0, CaptureOptions.MAX_DELAY"))
    }

    @Test fun everyRadioGroupUsesTheSameAccessibleRowSpacing() {
        val row = File(source, "SettingsRadioOption.kt").readText()
        assertTrue(row.contains("heightIn(min = 48.dp)"))
        assertTrue(row.contains("padding(vertical = 8.dp)"))
        assertTrue(row.contains("Spacer(Modifier.width(12.dp))"))
        assertTrue(row.contains("verticalAlignment = Alignment.CenterVertically"))
        for (name in listOf("AppLanguage.kt", "CaptureOptionsPanel.kt", "MainActivity.kt")) {
            val text = File(source, name).readText()
            assertTrue("Shared radio row: $name", text.contains("SettingsRadioOption("))
            assertFalse("No legacy radio rows: $name", text.contains("role = Role.RadioButton"))
        }
    }

    @Test fun selectionUsesOneCompactRowAndAnActionMenu() {
        val gallery = File(source, "GalleryScreen.kt").readText()
        assertFalse(gallery.contains("selectionLimit"))
        assertFalse(gallery.contains("ViewerActionGrid("))
        assertTrue(gallery.contains("DropdownMenu(expanded=selectionMenu"))
        assertTrue(gallery.contains("heightIn(min=56.dp)"))
        assertTrue(gallery.contains("if(!selecting) Text(stringResource(R.string.your_captures"))
    }
}
