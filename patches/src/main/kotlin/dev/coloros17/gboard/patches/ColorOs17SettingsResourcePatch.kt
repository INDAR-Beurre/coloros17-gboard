package dev.coloros17.gboard.patches

import app.morphe.patcher.patch.document
import app.morphe.patcher.patch.patch
import app.morphe.patcher.patch.resourcePatch
import org.w3c.dom.Document
import org.w3c.dom.Element
import org.w3c.dom.Node

private val LIQUID_GLASS_WALLPAPERS = listOf("citrus", "waves", "night", "petals", "dusk")

/**
 * Bundles the five GPL-3.0 Liquid Glass preset wallpapers (from Panta-Morphe) as APK assets under
 * assets/coloros17/glass/<name>.webp so the AGSL refraction shader bends razor-sharp 1200x960 artwork.
 */
internal val liquidGlassAssetsPatch = resourcePatch(
    description = "Bundles the Liquid Glass preset wallpapers into Gboard assets.",
) {
    compatibleWith(Constants.COMPATIBILITY_GBOARD)

    finalize {
        val loader = object {}.javaClass.classLoader
        for (name in LIQUID_GLASS_WALLPAPERS) {
            val target = this["assets/coloros17/glass/$name.webp", false]
            target.parentFile?.mkdirs()
            checkNotNull(loader.getResourceAsStream("liquid-glass/$name.webp")) {
                "Missing liquid-glass/$name.webp in patch resources."
            }.use { input -> target.outputStream().use { input.copyTo(it) } }
        }
    }
}

private const val ANDROID_NS = "http://schemas.android.com/apk/res/android"
private const val SETTINGS_ACTIVITY_CLASS =
    "dev.coloros17.gboard.extension.settings.ColorOs17SettingsActivity"
private const val SETTINGS_ENTRY_KEY = "coloros17_ui_settings_entry"
private const val SETTINGS_ENTRY_TITLE = "UI & Patches"
private const val GBOARD_PATCHES_ENTRY_KEY = "gboard_patches_entry"
private const val HEADER_PREFERENCE_TAG =
    "com.google.android.libraries.inputmethod.settings.widget.HeaderPreference"
private const val RATE_US_PREFERENCE_TAG =
    "com.google.android.libraries.inputmethod.rateus.RateUsPreference"
private val SETTINGS_XML_PATHS = listOf(
    "res/xml/settings.xml",
    "res/xml/settings_legacy.xml",
)

/**
 * Registers ColorOs17SettingsActivity in AndroidManifest.xml and injects a single unified
 * "UI & Patches" entry in Gboard's Settings menu, folding jasonwu1994/Gboard-patches' separate
 * "Patches" entry into the unified hub while keeping its activity registered as a sub-setting.
 */
internal val colorOs17SettingsResourcePatch = patch(
    description = "Registers the unified UI & Patches Settings screen inside Gboard Settings.",
) {
    compatibleWith(Constants.COMPATIBILITY_GBOARD)

    dependsOn(liquidGlassAssetsPatch)

    execute {
        applySettingsInjection()
    }

    finalize {
        // Re-sync targetPackage after Package Rename and remove any duplicate "Patches" entry.
        syncIntentTargetPackage()
    }
}

private fun applySettingsInjection() {
    document("AndroidManifest.xml").use { manifestDoc ->
        val manifest = manifestDoc.documentElement
        val application = manifest.childElements("application").firstOrNull()
            ?: error("Missing <application> in AndroidManifest.xml")
        val packageName = manifest.getAttribute("package").ifBlank { Constants.GBOARD_PACKAGE_NAME }

        val existingActivity = application.childElements("activity").firstOrNull {
            it.androidAttr("name") == SETTINGS_ACTIVITY_CLASS
        }
        val activity = existingActivity ?: manifestDoc.createElement("activity").also {
            application.appendChild(it)
        }
        activity.setAndroidAttr("name", SETTINGS_ACTIVITY_CLASS)
        activity.setAndroidAttr("label", SETTINGS_ENTRY_TITLE)
        activity.setAndroidAttr("exported", "true")
        activity.setAndroidAttr("theme", "@android:style/Theme.DeviceDefault.NoActionBar")

        SETTINGS_XML_PATHS.forEach { xmlPath ->
            try {
                document(xmlPath).use { settingsDoc ->
                    applyColorOs17SettingsEntry(settingsDoc, packageName)
                }
            } catch (_: Throwable) {
                // Legacy settings XML may be absent on some builds; ignore cleanly.
            }
        }
    }
}

internal fun syncIntentTargetPackage() {
    val currentPkg = document("AndroidManifest.xml").use { manifestDoc ->
        manifestDoc.documentElement.getAttribute("package").ifBlank { Constants.GBOARD_PACKAGE_NAME }
    }
    SETTINGS_XML_PATHS.forEach { xmlPath ->
        try {
            document(xmlPath).use { settingsDoc ->
                applyColorOs17SettingsEntry(settingsDoc, currentPkg)
            }
        } catch (_: Throwable) {
        }
    }
}

internal fun applyColorOs17SettingsEntry(doc: Document, packageName: String) {
    val root = doc.documentElement
    val allEntries = root.childElements().flatMap { parent ->
        if (parent.tagName == "androidx.preference.PreferenceCategory") {
            parent.childElements()
        } else {
            sequenceOf(parent)
        }
    }.toList()

    // Consolidate: remove the separate "Patches" top-level row (it stays reachable inside UI & Patches).
    allEntries.filter { it.androidAttr("key") == GBOARD_PATCHES_ENTRY_KEY }.forEach { duplicate ->
        duplicate.parentNode?.removeChild(duplicate)
    }

    val footer = root.childElements().firstOrNull {
        it.tagName == "com.android.settingslib.widget.FooterPreference"
    }
    val targetCategory = root.childElements("androidx.preference.PreferenceCategory").lastOrNull()
    val iconRef = allEntries.firstOrNull { it.tagName == RATE_US_PREFERENCE_TAG }?.androidAttr("icon")

    val existing = allEntries.firstOrNull { it.androidAttr("key") == SETTINGS_ENTRY_KEY }
    val entry = existing?.takeIf { it.tagName == HEADER_PREFERENCE_TAG }
        ?: doc.createElement(HEADER_PREFERENCE_TAG).also { created ->
            when {
                existing != null -> existing.parentNode.replaceChild(created, existing)
                targetCategory != null -> targetCategory.appendChild(created)
                footer != null -> root.insertBefore(created, footer)
                else -> root.appendChild(created)
            }
        }

    entry.setAndroidAttr("persistent", "false")
    entry.setAndroidAttr("title", SETTINGS_ENTRY_TITLE)
    entry.setAndroidAttr("selectable", "true")
    entry.setAndroidAttr("key", SETTINGS_ENTRY_KEY)
    if (!iconRef.isNullOrBlank()) {
        entry.setAndroidAttr("icon", iconRef)
    }

    val intent = entry.childElements("intent").firstOrNull()
        ?: doc.createElement("intent").also { entry.appendChild(it) }
    intent.setAndroidAttr("action", "android.intent.action.MAIN")
    intent.setAndroidAttr("targetPackage", packageName)
    intent.setAndroidAttr("targetClass", SETTINGS_ACTIVITY_CLASS)
}

private fun Element.childElements(tagName: String? = null): Sequence<Element> = sequence {
    val nodes = childNodes
    for (i in 0 until nodes.length) {
        val node = nodes.item(i)
        if (node.nodeType == Node.ELEMENT_NODE && node is Element) {
            if (tagName == null || node.tagName == tagName) {
                yield(node)
            }
        }
    }
}

private fun Element.androidAttr(localName: String): String? {
    val ns = getAttributeNS(ANDROID_NS, localName)
    if (ns.isNotBlank()) return ns
    return getAttribute("android:$localName").takeIf { it.isNotBlank() }
}

private fun Element.setAndroidAttr(localName: String, value: String) {
    setAttributeNS(ANDROID_NS, "android:$localName", value)
}
