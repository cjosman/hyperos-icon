package com.hypericon.studio.root

import com.hypericon.studio.model.ArchiveInspection
import com.hypericon.studio.model.DeviceInfo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ThemeReportParserTest {

    @Test
    fun filterLauncherSettings_matchesKeywordsCaseInsensitivelyAndSorts() {
        val raw = listOf(
            "screen_brightness=120",
            "miui_home_icon_size=2",
            "launcher_hide_app_label=1",
            "LAUNCHER_HIDE_APP_LABEL=1",
            "font_text_scale=1.0",
            "wifi_on=1",
            "status_bar_show_network_speed=0"
        )

        val filtered = ThemeReportParser.filterLauncherSettings(raw)

        assertEquals(4, filtered.size)
        assertTrue(filtered.contains("miui_home_icon_size=2"))
        assertTrue(filtered.contains("launcher_hide_app_label=1"))
        assertTrue(filtered.contains("font_text_scale=1.0"))
    }

    @Test
    fun detectDirectorySchema_identifiesDominantDrawableDirectory() {
        val entries = listOf(
            "theme_values.xml",
            "res/drawable-xxhdpi/com.whatsapp.png",
            "res/drawable-xxhdpi/com.android.settings.png",
            "res/drawable-xxhdpi/com.miui.gallery.png",
            "res/drawable-xxxhdpi/com.miui.home.png"
        )

        val schema = ThemeReportParser.detectDirectorySchema(entries)
        assertTrue(schema.startsWith("res/drawable-xxhdpi/ (3)"))
    }

    @Test
    fun findSpecialFiles_detectsMasksAndXmlConfigs() {
        val entries = listOf(
            "res/drawable-xxhdpi/com.whatsapp.png",
            "res/drawable-xxhdpi/icon_mask.png",
            "theme_values.xml",
            "layer_animating_icons/com.android.calendar/0.png"
        )

        val specials = ThemeReportParser.findSpecialFiles(entries)
        assertEquals(3, specials.size)
        assertTrue(specials.contains("theme_values.xml"))
        assertTrue(specials.contains("res/drawable-xxhdpi/icon_mask.png"))
    }

    @Test
    fun selectCandidateArchivePath_prefersDefaultIconsAndFallsBackToAlternative() {
        val listingWithDefault = listOf(
            "drwxr-xr-x 2 theme theme u:object_r:theme_data_file:s0 4096 2026-01-01 12:00 .",
            "-rw-r--r-- 1 theme theme u:object_r:theme_data_file:s0 123456 2026-01-01 12:00 icons",
            "-rw-r--r-- 1 theme theme u:object_r:theme_data_file:s0 98765 2026-01-01 12:00 com.android.systemui"
        )
        assertEquals("/data/system/theme/icons", ThemeReportParser.selectCandidateArchivePath(listingWithDefault))

        val listingWithAlt = listOf(
            "-rw-r--r-- 1 theme theme u:object_r:theme_data_file:s0 54321 2026-01-01 12:00 icons_custom.mtz"
        )
        assertEquals("/data/system/theme/icons_custom.mtz", ThemeReportParser.selectCandidateArchivePath(listingWithAlt))
    }

    @Test
    fun formatMarkdownReport_includesAllSpecSections() {
        val md = ThemeReportParser.formatMarkdownReport(
            generatedAtIso = "2026-12-12T12:00:00Z",
            deviceInfo = DeviceInfo(
                model = "24129PN74G",
                androidRelease = "17",
                hyperOsVersion = "OS4.0.1.0",
                suVersion = "28100:APatch"
            ),
            themeDirListing = listOf("-rw-r--r-- 1 theme theme u:object_r:theme_data_file:s0 4096 icons"),
            archiveInspection = ArchiveInspection(
                archivePath = "/data/system/theme/icons",
                sizeBytes = 4096L,
                fileTypeDescription = "Zip archive data",
                lsSecurityLine = "-rw-r--r-- 1 theme theme u:object_r:theme_data_file:s0 4096 icons",
                sampleEntries = listOf("res/drawable-xxhdpi/com.whatsapp.png"),
                detectedDirectorySchema = "res/drawable-xxhdpi/ (1)",
                specialFiles = listOf("theme_values.xml"),
                samplePngEntry = "res/drawable-xxhdpi/com.whatsapp.png",
                samplePngResolution = "192x192"
            ),
            launcherCachePaths = listOf("/data/user/0/com.miui.home/cache"),
            matchedSettings = mapOf("system" to listOf("miui_home_icon_size=1"))
        )

        assertTrue(md.contains("# HyperOS Tema Yapısı Spesifikasyonu"))
        assertTrue(md.contains("24129PN74G"))
        assertTrue(md.contains("OS4.0.1.0"))
        assertTrue(md.contains("28100:APatch"))
        assertTrue(md.contains("192x192"))
        assertTrue(md.contains("miui_home_icon_size=1"))
    }
}
