package com.hypericon.studio.packager

import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import com.hypericon.studio.cache.IconDiskCache
import com.hypericon.studio.engine.IconEngine
import com.hypericon.studio.model.IconMode
import com.hypericon.studio.model.IconStyleConfig
import com.hypericon.studio.model.InstalledApp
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
import java.io.File
import java.io.FileOutputStream
import java.util.zip.CRC32
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class IncrementalThemePatcherTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun patchArchiveFile_preservesExistingEntriesAndUpdatesOnlyTargetPackageAsStored() {
        val baseZip = File(tempFolder.root, "base_icons.zip")
        val existingAppBytes = "existing-unrelated-png-bytes".toByteArray()
        val oldTargetBytes = "stale-target-icon-bytes".toByteArray()
        val metaXmlBytes = "<MIUI_Theme_Values/>".toByteArray()

        ZipOutputStream(FileOutputStream(baseZip)).use { zos ->
            writeStored(zos, "res/drawable-xxhdpi/com.untouched.app.png", existingAppBytes)
            writeStored(zos, "res/drawable-xxhdpi/com.target.updated.png", oldTargetBytes)
            writeStored(zos, "theme_values.xml", metaXmlBytes)
        }

        val cache = IconDiskCache(tempFolder.newFolder("files"))
        val engine = IconEngine(iconSizePx = 64)
        val patcher = IncrementalThemePatcher(
            baseDir = tempFolder.root,
            cacheDir = tempFolder.newFolder("cache"),
            iconEngine = engine,
            diskCache = cache
        )

        val updatedApp = InstalledApp(
            packageName = "com.target.updated",
            activityName = "com.target.updated.MainActivity",
            label = "Updated App",
            versionCode = 2L,
            lastUpdateTime = 5000L
        )

        val outputZip = File(tempFolder.root, "patched_icons.zip")
        val entryCount = patcher.patchArchiveFile(
            baseArchive = baseZip,
            outputArchive = outputZip,
            targetApps = listOf(updatedApp),
            styleConfig = IconStyleConfig(mode = IconMode.DARK),
            iconLoader = { ColorDrawable(Color.CYAN) },
            schema = ThemeArchiveSchema("res/drawable-xxhdpi/")
        )

        assertTrue(entryCount >= 5)
        ZipFile(outputZip).use { zip ->
            val untouched = zip.getEntry("res/drawable-xxhdpi/com.untouched.app.png")
            val meta = zip.getEntry("theme_values.xml")
            val targetHash = zip.getEntry("res/drawable-xxhdpi/com.target.updated#com.target.updated.MainActivity.png")
            val targetAct = zip.getEntry("res/drawable-xxhdpi/com.target.updated.MainActivity.png")
            val targetPkg = zip.getEntry("res/drawable-xxhdpi/com.target.updated.png")

            assertNotNull(untouched)
            assertNotNull(meta)
            assertNotNull(targetHash)
            assertNotNull(targetAct)
            assertNotNull(targetPkg)

            listOf(untouched, meta, targetHash, targetAct, targetPkg).forEach { entry ->
                assertEquals(ZipEntry.STORED, entry.method)
                assertEquals(entry.size, entry.compressedSize)
            }

            assertArrayEquals(existingAppBytes, zip.getInputStream(untouched).use { it.readBytes() })
            assertArrayEquals(metaXmlBytes, zip.getInputStream(meta).use { it.readBytes() })

            val newTargetBytes = zip.getInputStream(targetPkg).use { it.readBytes() }
            assertFalse("Target icon bytes must be replaced", newTargetBytes.contentEquals(oldTargetBytes))
            assertTrue(newTargetBytes.size > 16)
        }
    }

    private fun writeStored(zos: ZipOutputStream, name: String, data: ByteArray) {
        val crc = CRC32().apply { update(data) }.value
        val entry = ZipEntry(name).apply {
            method = ZipEntry.STORED
            size = data.size.toLong()
            compressedSize = data.size.toLong()
            this.crc = crc
        }
        zos.putNextEntry(entry)
        zos.write(data)
        zos.closeEntry()
    }
}
