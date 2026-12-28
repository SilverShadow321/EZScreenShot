package com.silvershadow.ezscreenshot

import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.Assert.*
import org.junit.Test
import org.w3c.dom.Element

class LocalizationTest {
    private fun resources(path: String): Map<String,Element> {
        val factory=DocumentBuilderFactory.newInstance().apply { setFeature("http://apache.org/xml/features/disallow-doctype-decl",true) }
        val doc=factory.newDocumentBuilder().parse(File("src/main/res/$path/strings.xml"))
        return (0 until doc.documentElement.childNodes.length).mapNotNull {
            (doc.documentElement.childNodes.item(it) as? Element)?.let { e -> e.getAttribute("name") to e }
        }.toMap()
    }
    @Test fun bothLanguagesCoverEveryTranslatableResourceAndPreserveFormatArguments() {
        val english=resources("values").filterValues { it.getAttribute("translatable")!="false" }
        val placeholders=Regex("%[0-9]+\\$[ds]")
        for(lang in listOf("he","ru")) {
            val translated=resources(if(lang=="he") "values-iw" else "values-ru")
            assertEquals("Complete $lang coverage",english.keys,translated.keys)
            english.forEach { (key,value) ->
                val target=translated.getValue(key)
                assertTrue("Empty $lang/$key",target.textContent.isNotBlank())
                if(value.tagName=="string") {
                    assertEquals("Format $lang/$key",placeholders.findAll(value.textContent).map {it.value}.sorted().toList(),
                        placeholders.findAll(target.textContent).map {it.value}.sorted().toList())
                    assertEquals("Paragraphs $lang/$key",value.textContent.split("\\n\\n").size,target.textContent.split("\\n\\n").size)
                } else {
                    val children=target.getElementsByTagName("item")
                    for(i in 0 until children.length) assertEquals(setOf("%1\$d","%2\$d"),placeholders.findAll(children.item(i).textContent).map {it.value}.toSet())
                }
            }
        }
    }
    @Test fun descriptionsAreInitiallyCollapsedAndDiagnosticsCannotOpen() {
        val root=File("src/main/java/com/silvershadow/ezscreenshot")
        val options=File(root,"CaptureOptionsPanel.kt").readText()
        assertTrue(options.contains("var open by rememberSaveable { mutableStateOf(false) }"))
        assertTrue(options.contains("DescriptionExpander { Text(stringResource(R.string.capture_method_hint)"))
        assertTrue(options.contains("DescriptionExpander { Text(stringResource(R.string.timer_hint)"))
        val main=File(root,"MainActivity.kt").readText()
        assertFalse(main.contains("showReport")); assertFalse(main.contains("ReportScreen"))
        assertTrue(main.contains("DescriptionExpander { Text(stringResource(R.string.allow_screenshots_detail)"))
        assertTrue(File(root,"Diagnostics.kt").readText().contains("fun isOn(context: Context) = false"))
    }
    @Test fun rtlAndLocaleDeclarationsArePresent() {
        val manifest=File("src/main/AndroidManifest.xml").readText()
        assertTrue(manifest.contains("android:supportsRtl=\"true\""))
        assertTrue(manifest.contains("android:localeConfig=\"@xml/locales_config\""))
        val locales=File("src/main/res/xml/locales_config.xml").readText()
        listOf("en","he","ru").forEach {assertTrue(locales.contains("android:name=\"$it\""))}
    }
}
