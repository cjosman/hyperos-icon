package com.hypericon.studio.packager

import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import com.hypericon.studio.engine.IconEngine
import com.hypericon.studio.model.IconMode
import com.hypericon.studio.model.IconStyleConfig
import com.hypericon.studio.model.InstalledApp
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.util.zip.ZipEntry
import java.util.zip.ZipFile

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ThemePackagerTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun packageTheme_writesStoredZipEntriesAndNormalizesShortActivityName() = runTest {
        val engine = IconEngine(iconSizePx = 64)
        val packager = ThemePackager(tempFolder.root, engine)

        val apps = listOf(
            InstalledApp("com.example.one", ".MainActivity", "Bir"),
            InstalledApp("com.example.two", "", "İki")
        )

        val progressList = packager.packageTheme(
            apps = apps,
            styleConfig = IconStyleConfig(mode = IconMode.DARK),
            iconLoader = { ColorDrawable(Color.BLUE) },
            preserveStockMeta = true
        ).toList()

        val finalProgress = progressList.last()
        val archive = finalProgress.stagedArchive
        assertNotNull(archive)
        assertTrue(archive!!.exists())

        ZipFile(archive).use { zip ->
            val hashOne = zip.getEntry("res/drawable-xxhdpi/com.example.one#com.example.one.MainActivity.png")
            val actOne = zip.getEntry("res/drawable-xxhdpi/com.example.one.MainActivity.png")
            val pkgOne = zip.getEntry("res/drawable-xxhdpi/com.example.one.png")
            val pkgTwo = zip.getEntry("res/drawable-xxhdpi/com.example.two.png")

            assertNotNull(hashOne)
            assertNotNull(actOne)
            assertNotNull(pkgOne)
            assertNotNull(pkgTwo)

            listOf(hashOne, actOne, pkgOne, pkgTwo).forEach { entry ->
                assertEquals(ZipEntry.STORED, entry.method)
                assertEquals(entry.size, entry.compressedSize)
                assertTrue(entry.size > 0L)
                assertTrue(entry.crc != 0L)
            }
        }
    }

    @Test
    fun packageTheme_multiActivityContactsPackage_preservesBothDistinctIconsWithoutOverwriting() = runTest {
        val engine = IconEngine(iconSizePx = 64)
        val packager = ThemePackager(tempFolder.root, engine)

        val peopleApp = InstalledApp(
            packageName = "com.android.contacts",
            activityName = "com.android.contacts.activities.PeopleActivity",
            label = "Kişiler"
        )
        val dialerApp = InstalledApp(
            packageName = "com.android.contacts",
            activityName = "com.android.contacts.activities.TwelveKeyDialer",
            label = "Telefon"
        )

        val finalProgress = packager.packageTheme(
            apps = listOf(peopleApp, dialerApp),
            styleConfig = IconStyleConfig(mode = IconMode.DEFAULT),
            iconLoader = { app ->
                if (app.activityName.endsWith("PeopleActivity")) {
                    ColorDrawable(Color.rgb(255, 140, 0))
                } else {
                    ColorDrawable(Color.rgb(0, 200, 80))
                }
            },
            preserveStockMeta = false
        ).toList().last()

        val archive = finalProgress.stagedArchive!!
        ZipFile(archive).use { zip ->
            val peopleHash = zip.getEntry(
                "res/drawable-xxhdpi/com.android.contacts#com.android.contacts.activities.PeopleActivity.png"
            )
            val peopleAct = zip.getEntry(
                "res/drawable-xxhdpi/com.android.contacts.activities.PeopleActivity.png"
            )
            val dialerHash = zip.getEntry(
                "res/drawable-xxhdpi/com.android.contacts#com.android.contacts.activities.TwelveKeyDialer.png"
            )
            val dialerAct = zip.getEntry(
                "res/drawable-xxhdpi/com.android.contacts.activities.TwelveKeyDialer.png"
            )
            val pkgFallback = zip.getEntry("res/drawable-xxhdpi/com.android.contacts.png")

            assertNotNull(peopleHash)
            assertNotNull(peopleAct)
            assertNotNull(dialerHash)
            assertNotNull(dialerAct)
            assertNotNull(pkgFallback)

            val peopleBytes = zip.getInputStream(peopleHash).use { it.readBytes() }
            val dialerBytes = zip.getInputStream(dialerHash).use { it.readBytes() }
            assertFalse(
                "PeopleActivity and TwelveKeyDialer must keep distinct rendered icons",
                peopleBytes.contentEquals(dialerBytes)
            )
        }
    }

    @Test
    fun packageTheme_repackagedRevancedApp_writesHashActivityAndPackageEntries() = runTest {
        val engine = IconEngine(iconSizePx = 64)
        val packager = ThemePackager(tempFolder.root, engine)

        val revancedMusic = InstalledApp(
            packageName = "app.revanced.android.apps.youtube.music",
            activityName = "com.google.android.apps.youtube.music.activities.MusicActivity",
            label = "YT Music"
        )

        val finalProgress = packager.packageTheme(
            apps = listOf(revancedMusic),
            styleConfig = IconStyleConfig(mode = IconMode.TINTED, tintHue = 0f, tintIntensity = 0.8f),
            iconLoader = { ColorDrawable(Color.RED) },
            preserveStockMeta = false
        ).toList().last()

        val archive = finalProgress.stagedArchive!!
        ZipFile(archive).use { zip ->
            val hashEntry = zip.getEntry(
                "res/drawable-xxhdpi/app.revanced.android.apps.youtube.music#com.google.android.apps.youtube.music.activities.MusicActivity.png"
            )
            val activityEntry = zip.getEntry(
                "res/drawable-xxhdpi/com.google.android.apps.youtube.music.activities.MusicActivity.png"
            )
            val pkgEntry = zip.getEntry(
                "res/drawable-xxhdpi/app.revanced.android.apps.youtube.music.png"
            )

            assertNotNull(hashEntry)
            assertNotNull(activityEntry)
            assertNotNull(pkgEntry)

            listOf(hashEntry, activityEntry, pkgEntry).forEach { entry ->
                assertEquals(ZipEntry.STORED, entry.method)
                assertEquals(entry.size, entry.compressedSize)
            }
        }
    }

    @Test
    fun packageTheme_preservesStockMetaXmlAndHonorsDetectedSchemaPrefix() = runTest {
        val engine = IconEngine(iconSizePx = 64)
        val packager = ThemePackager(tempFolder.root, engine)

        val themeValuesBytes = "<MIUI_Theme_Values><integer name=\"icon_scale\">100</integer></MIUI_Theme_Values>".toByteArray()
        val customSchema = ThemeArchiveSchema(
            iconDirPrefix = "",
            stockArchivePath = "/product/media/theme/default/icons",
            preservedMetaEntries = mapOf("theme_values.xml" to themeValuesBytes),
            hasThemeValuesXml = true
        )

        val apps = listOf(InstalledApp("com.whatsapp", "", "WhatsApp"))

        val finalProgress = packager.packageTheme(
            apps = apps,
            styleConfig = IconStyleConfig(mode = IconMode.TINTED, tintHue = 190f, tintIntensity = 0.7f),
            iconLoader = { ColorDrawable(Color.GREEN) },
            preserveStockMeta = true,
            overrideSchema = customSchema
        ).toList().last()

        val archive = finalProgress.stagedArchive!!
        ZipFile(archive).use { zip ->
            val iconEntry = zip.getEntry("com.whatsapp.png")
            val metaEntry = zip.getEntry("theme_values.xml")

            assertNotNull(iconEntry)
            assertNotNull(metaEntry)
            assertEquals(ZipEntry.STORED, iconEntry.method)
            assertEquals(ZipEntry.STORED, metaEntry.method)

            val readMeta = zip.getInputStream(metaEntry).use { it.readBytes() }
            assertArrayEquals(themeValuesBytes, readMeta)
        }
    }
}
