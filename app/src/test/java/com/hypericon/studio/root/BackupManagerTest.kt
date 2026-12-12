package com.hypericon.studio.root

import com.hypericon.studio.model.BackupState
import com.hypericon.studio.model.BackupStatus
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class BackupManagerTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private class FakeRootShell(
        var sourceFile: File? = null,
        var isDefaultIconSetting: String = "0"
    ) : RootCommandExecutor {

        override suspend fun isRootGranted(): Boolean = true

        override suspend fun exec(cmd: String): ShellResult {
            return when {
                cmd.startsWith("settings get global is_default_icon") -> {
                    ShellResult(listOf(isDefaultIconSetting), emptyList(), 0, true)
                }

                cmd.contains("&& echo EXISTS") -> {
                    if (sourceFile?.exists() == true) {
                        ShellResult(listOf("EXISTS"), emptyList(), 0, true)
                    } else {
                        ShellResult(emptyList(), emptyList(), 1, false)
                    }
                }

                cmd.startsWith("ls -lZ") -> {
                    ShellResult(
                        listOf("-rw-rw-r-- 1 system_theme system_theme u:object_r:theme_data_file:s0 128 icons"),
                        emptyList(),
                        0,
                        true
                    )
                }

                cmd.startsWith("cp '") -> {
                    val dstPath = cmd.substringAfter("' '").substringBefore("'")
                    val src = sourceFile ?: return ShellResult(emptyList(), listOf("missing"), 1, false)
                    File(dstPath).apply {
                        parentFile?.mkdirs()
                        writeBytes(src.readBytes())
                    }
                    ShellResult(emptyList(), emptyList(), 0, true)
                }

                cmd.startsWith("sha256sum") -> {
                    // Let BackupManager rely on its own local SHA-256 or match exact digest
                    ShellResult(emptyList(), emptyList(), 0, true)
                }

                else -> ShellResult(emptyList(), emptyList(), 0, true)
            }
        }
    }

    @Test
    fun ensureInitialBackup_whenStockIconsAbsent_recordsOriginalAbsentAndNeverOverwrites() = runTest {
        val fakeShell = FakeRootShell(sourceFile = null, isDefaultIconSetting = "0")
        val manager = BackupManager(tempFolder.root, fakeShell)

        val first = manager.ensureInitialBackup()
        assertEquals(BackupStatus.CREATED, first.status)
        assertEquals(BackupState.ORIGINAL_ABSENT, first.backupState)
        assertEquals("0", first.previousIsDefaultIcon)
        assertNull(first.backupPath)
        assertTrue(first.isReadyForInjection)

        // Even if /data/system/theme/icons appears later (after our injection), original state must remain ORIGINAL_ABSENT
        val laterFile = tempFolder.newFile("later_icons").apply { writeText("injected-zip") }
        fakeShell.sourceFile = laterFile
        fakeShell.isDefaultIconSetting = "1"

        val second = manager.ensureInitialBackup()
        assertEquals(BackupStatus.ALREADY_EXISTS, second.status)
        assertEquals(BackupState.ORIGINAL_ABSENT, second.backupState)
        assertEquals("0", second.previousIsDefaultIcon)
        assertTrue(second.isReadyForInjection)
    }

    @Test
    fun ensureInitialBackup_whenIconsPresent_backsUpWithSha256AndVerifiesIntegrity() = runTest {
        val originalSource = tempFolder.newFile("orig_icons").apply {
            writeBytes("hyperos-original-icons-payload".toByteArray())
        }
        val fakeShell = FakeRootShell(sourceFile = originalSource, isDefaultIconSetting = "0")
        val manager = BackupManager(tempFolder.root, fakeShell)

        val created = manager.ensureInitialBackup()
        assertEquals(BackupStatus.CREATED, created.status)
        assertEquals(BackupState.FILE_BACKED_UP, created.backupState)
        assertEquals("0", created.previousIsDefaultIcon)
        assertTrue(!created.sha256.isNullOrBlank())
        assertTrue(created.isReadyForInjection)
        assertTrue(manager.verifyBackupFileSha256(created.sha256))

        // Second call returns ALREADY_EXISTS with intact SHA-256
        val existing = manager.ensureInitialBackup()
        assertEquals(BackupStatus.ALREADY_EXISTS, existing.status)
        assertEquals(BackupState.FILE_BACKED_UP, existing.backupState)
        assertEquals(created.sha256, existing.sha256)

        // Tampering with backup file causes SHA-256 verification to fail
        manager.backupFile.writeBytes("corrupted".toByteArray())
        assertFalse(manager.verifyBackupFileSha256(created.sha256))
    }
}
