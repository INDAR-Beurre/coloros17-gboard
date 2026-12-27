package dev.coloros17.gboard.patches

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element
import java.io.StringReader
import javax.xml.parsers.DocumentBuilderFactory
import org.xml.sax.InputSource

class ColorOs17SettingsResourcePatchTest {
    @Test
    fun `consolidates separate Patches entry into single UI and Patches entry`() {
        val xml = """
            <PreferenceScreen xmlns:android="http://schemas.android.com/apk/res/android">
                <androidx.preference.PreferenceCategory android:title="General">
                    <com.google.android.libraries.inputmethod.rateus.RateUsPreference
                        android:icon="@drawable/ic_rate"
                        android:key="rate_us" />
                    <com.google.android.libraries.inputmethod.settings.widget.HeaderPreference
                        android:key="gboard_patches_entry"
                        android:title="Patches"
                        android:persistent="false"
                        android:selectable="true">
                        <intent
                            android:action="android.intent.action.MAIN"
                            android:targetPackage="dev.coloros17.gboard"
                            android:targetClass="dev.jason.gboardpatches.extension.settings.GboardPatchesSettingsActivity" />
                    </com.google.android.libraries.inputmethod.settings.widget.HeaderPreference>
                </androidx.preference.PreferenceCategory>
            </PreferenceScreen>
        """.trimIndent()

        val factory = DocumentBuilderFactory.newInstance().apply { isNamespaceAware = true }
        val doc = factory.newDocumentBuilder().parse(InputSource(StringReader(xml)))

        applyColorOs17SettingsEntry(doc, "dev.coloros17.gboard")

        val headers = (0 until doc.getElementsByTagName("com.google.android.libraries.inputmethod.settings.widget.HeaderPreference").length)
            .map { doc.getElementsByTagName("com.google.android.libraries.inputmethod.settings.widget.HeaderPreference").item(it) as Element }

        assertEquals(1, headers.size)
        val entry = headers.single()
        assertEquals("UI & Patches", entry.getAttributeNS("http://schemas.android.com/apk/res/android", "title"))
        assertEquals("coloros17_ui_settings_entry", entry.getAttributeNS("http://schemas.android.com/apk/res/android", "key"))

        val intent = entry.getElementsByTagName("intent").item(0) as Element
        assertEquals("dev.coloros17.gboard", intent.getAttributeNS("http://schemas.android.com/apk/res/android", "targetPackage"))
        assertEquals(
            "dev.coloros17.gboard.extension.settings.ColorOs17SettingsActivity",
            intent.getAttributeNS("http://schemas.android.com/apk/res/android", "targetClass"),
        )
        assertTrue(headers.none { it.getAttributeNS("http://schemas.android.com/apk/res/android", "key") == "gboard_patches_entry" })
    }

    @Test
    fun `gboardPatchesSettingsPatch skips duplicate Patches row when UI and Patches entry exists`() {
        val factory = DocumentBuilderFactory.newInstance().apply { isNamespaceAware = true }
        val manifest = factory.newDocumentBuilder().parse(
            InputSource(StringReader("""<manifest xmlns:android="http://schemas.android.com/apk/res/android" package="dev.coloros17.gboard"><application /></manifest>""")),
        )
        val settingsXml = """
            <PreferenceScreen xmlns:android="http://schemas.android.com/apk/res/android">
                <androidx.preference.PreferenceCategory android:title="General">
                    <com.google.android.libraries.inputmethod.settings.widget.HeaderPreference
                        android:key="coloros17_ui_settings_entry"
                        android:title="UI &amp; Patches" />
                </androidx.preference.PreferenceCategory>
            </PreferenceScreen>
        """.trimIndent()
        val s1 = factory.newDocumentBuilder().parse(InputSource(StringReader(settingsXml)))
        val s2 = factory.newDocumentBuilder().parse(InputSource(StringReader(settingsXml)))

        dev.jason.gboardpatches.patches.gboard.shared.applyGboardPatchesSettings(manifest, listOf(s1, s2))

        for (doc in listOf(s1, s2)) {
            val headers = doc.getElementsByTagName("com.google.android.libraries.inputmethod.settings.widget.HeaderPreference")
            assertEquals(1, headers.length)
            val only = headers.item(0) as Element
            assertEquals("coloros17_ui_settings_entry", only.getAttributeNS("http://schemas.android.com/apk/res/android", "key"))
        }
        val activities = manifest.getElementsByTagName("activity")
        assertEquals(1, activities.length)
        assertEquals(
            "dev.jason.gboardpatches.extension.settings.GboardPatchesSettingsActivity",
            (activities.item(0) as Element).getAttributeNS("http://schemas.android.com/apk/res/android", "name"),
        )
    }

    @Test
    fun `bundles all five Panta liquid glass WebP artworks on classpath`() {
        val artworks = listOf("citrus", "waves", "night", "petals", "dusk")
        for (name in artworks) {
            val stream = javaClass.classLoader?.getResourceAsStream("liquid-glass/$name.webp")
            assertTrue("Missing liquid-glass/$name.webp resource", stream != null)
            val header = ByteArray(12)
            val read = stream!!.use { it.read(header) }
            assertEquals("Short WebP header for $name", 12, read)
            assertEquals("RIFF", String(header, 0, 4))
            assertEquals("WEBP", String(header, 8, 4))
        }
    }
}
