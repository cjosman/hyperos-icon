package com.hypericon.studio.root

import android.content.Context
import com.hypericon.studio.model.BackupRecord
import com.hypericon.studio.model.BackupState
import com.hypericon.studio.model.BackupStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.FileInputStream
import java.security.MessageDigest
import java.time.Instant

class BackupManager(
    private val baseDir: File,
    private val rootShell: RootCommandExecutor
) {

    constructor(context: Context, rootShell: RootCommandExecutor) : this(context.filesDir, rootShell)

    companion object {
        const val DEFAULT_THEME_ICONS_PATH = "/data/system/theme/icons"
        private const val BACKUP_DIR_NAME = "backups"
        private const val BACKUP_FILE_NAME = "original_icons.bak"
        private const val META_FILE_NAME = "backup_meta.json"
    }

    private val backupDir: File
        get() = File(baseDir, BACKUP_DIR_NAME)

    val backupFile: File
        get() = File(backupDir, BACKUP_FILE_NAME)

    private val metaFile: File
        get() = File(backupDir, META_FILE_NAME)

    suspend fun ensureInitialBackup(
        sourcePath: String = DEFAULT_THEME_ICONS_PATH
    ): BackupRecord = withContext(Dispatchers.IO) {
        if (metaFile.exists() || (backupFile.exists() && backupFile.length() > 0L)) {
            return@withContext readExistingRecord(sourcePath)
        }

        if (!backupDir.exists()) {
            backupDir.mkdirs()
        }

        val previousIsDefaultIcon = readSettingValue("settings get global is_default_icon 2>/dev/null")
        val existsCheck = rootShell.exec("[ -f '$sourcePath' ] && echo EXISTS")
        val sourceExists = existsCheck.out.any { it.trim() == "EXISTS" }

        if (!sourceExists) {
            val createdAt = Instant.now().toString()
            val metaJson = JSONObject().apply {
                put("backupState", BackupState.ORIGINAL_ABSENT.name)
                put("sourcePath", sourcePath)
                put("previousIsDefaultIcon", previousIsDefaultIcon ?: JSONObject.NULL)
                put("createdAtIso", createdAt)
            }
            metaFile.writeText(metaJson.toString(2))

            return@withContext BackupRecord(
                status = BackupStatus.CREATED,
                backupState = BackupState.ORIGINAL_ABSENT,
                sourcePath = sourcePath,
                backupPath = null,
                sha256 = null,
                previousIsDefaultIcon = previousIsDefaultIcon,
                createdAtIso = createdAt,
                message = "Orijinal Durum: Stok Tema — Sıfırlamada varsayılana döner."
            )
        }

        val lsSecurityLine = rootShell.exec("ls -lZ '$sourcePath' 2>&1").out
            .firstOrNull()?.trim().orEmpty()

        val tempBackupFile = File(backupDir, "$BACKUP_FILE_NAME.tmp")
        val copyResult = rootShell.exec(
            "cp '$sourcePath' '${tempBackupFile.absolutePath}' && chmod 644 '${tempBackupFile.absolutePath}'"
        )

        if (!copyResult.isSuccess || !tempBackupFile.exists() || tempBackupFile.length() == 0L) {
            runCatching { tempBackupFile.delete() }
            return@withContext BackupRecord(
                status = BackupStatus.FAILED,
                backupState = null,
                sourcePath = sourcePath,
                backupPath = null,
                sha256 = null,
                previousIsDefaultIcon = previousIsDefaultIcon,
                message = "Yedek kopyalanamadı: ${copyResult.err.joinToString("; ")}"
            )
        }

        val localSha256 = computeSha256(tempBackupFile)
        val sourceSha256 = rootShell.exec("sha256sum '$sourcePath' 2>/dev/null").out
            .firstOrNull()?.trim()?.split(Regex("\\s+"))?.firstOrNull()

        if (!sourceSha256.isNullOrBlank() && !sourceSha256.equals(localSha256, ignoreCase = true)) {
            runCatching { tempBackupFile.delete() }
            return@withContext BackupRecord(
                status = BackupStatus.FAILED,
                backupState = null,
                sourcePath = sourcePath,
                backupPath = null,
                sha256 = null,
                previousIsDefaultIcon = previousIsDefaultIcon,
                message = "SHA-256 doğrulaması başarısız oldu."
            )
        }

        if (!tempBackupFile.renameTo(backupFile)) {
            runCatching {
                tempBackupFile.copyTo(backupFile, overwrite = false)
                tempBackupFile.delete()
            }
        }

        val createdAt = Instant.now().toString()
        val sizeBytes = backupFile.length()

        val metaJson = JSONObject().apply {
            put("backupState", BackupState.FILE_BACKED_UP.name)
            put("sourcePath", sourcePath)
            put("backupPath", backupFile.absolutePath)
            put("sha256", localSha256)
            put("sizeBytes", sizeBytes)
            put("selinuxAndPermLine", lsSecurityLine)
            put("previousIsDefaultIcon", previousIsDefaultIcon ?: JSONObject.NULL)
            put("createdAtIso", createdAt)
        }
        metaFile.writeText(metaJson.toString(2))

        BackupRecord(
            status = BackupStatus.CREATED,
            backupState = BackupState.FILE_BACKED_UP,
            sourcePath = sourcePath,
            backupPath = backupFile.absolutePath,
            sha256 = localSha256,
            sizeBytes = sizeBytes,
            selinuxAndPermLine = lsSecurityLine,
            previousIsDefaultIcon = previousIsDefaultIcon,
            createdAtIso = createdAt,
            message = "Orijinal tema yedeği oluşturuldu ve SHA-256 ile doğrulandı."
        )
    }

    fun verifyBackupFileSha256(expectedSha256: String?): Boolean {
        if (!backupFile.exists() || backupFile.length() == 0L) return false
        if (expectedSha256.isNullOrBlank()) return true
        return computeSha256(backupFile).equals(expectedSha256, ignoreCase = true)
    }

    private suspend fun readSettingValue(cmd: String): String? {
        val out = rootShell.exec(cmd).out.firstOrNull()?.trim()
        return if (out.isNullOrBlank() || out.equals("null", ignoreCase = true)) null else out
    }

    private fun readExistingRecord(defaultSourcePath: String): BackupRecord {
        return runCatching {
            if (metaFile.exists()) {
                val json = JSONObject(metaFile.readText())
                val stateStr = json.optString("backupState", "")
                val state = when (stateStr) {
                    BackupState.ORIGINAL_ABSENT.name -> BackupState.ORIGINAL_ABSENT
                    BackupState.FILE_BACKED_UP.name -> BackupState.FILE_BACKED_UP
                    else -> if (backupFile.exists() && backupFile.length() > 0L) {
                        BackupState.FILE_BACKED_UP
                    } else {
                        BackupState.ORIGINAL_ABSENT
                    }
                }
                val prevDefaultIcon = if (json.isNull("previousIsDefaultIcon")) {
                    null
                } else {
                    json.optString("previousIsDefaultIcon", "").ifEmpty { null }
                }

                val sourcePath = json.optString("sourcePath", defaultSourcePath)
                val createdAt = json.optString("createdAtIso", "").ifEmpty { null }

                if (state == BackupState.ORIGINAL_ABSENT) {
                    return BackupRecord(
                        status = BackupStatus.ALREADY_EXISTS,
                        backupState = BackupState.ORIGINAL_ABSENT,
                        sourcePath = sourcePath,
                        backupPath = null,
                        sha256 = null,
                        previousIsDefaultIcon = prevDefaultIcon,
                        createdAtIso = createdAt,
                        message = "Orijinal Durum: Stok Tema — Sıfırlamada varsayılana döner."
                    )
                }

                if (!backupFile.exists() || backupFile.length() == 0L) {
                    return BackupRecord(
                        status = BackupStatus.FAILED,
                        backupState = null,
                        sourcePath = sourcePath,
                        backupPath = backupFile.absolutePath,
                        sha256 = null,
                        previousIsDefaultIcon = prevDefaultIcon,
                        createdAtIso = createdAt,
                        message = "Kayıtlı yedek dosyası bulunamadı (original_icons.bak eksik)."
                    )
                }

                val actualSha = computeSha256(backupFile)
                val recordedSha = json.optString("sha256", actualSha)
                val verified = recordedSha.equals(actualSha, ignoreCase = true)
                BackupRecord(
                    status = if (verified) BackupStatus.ALREADY_EXISTS else BackupStatus.FAILED,
                    backupState = if (verified) BackupState.FILE_BACKED_UP else null,
                    sourcePath = sourcePath,
                    backupPath = backupFile.absolutePath,
                    sha256 = actualSha,
                    sizeBytes = backupFile.length(),
                    selinuxAndPermLine = json.optString("selinuxAndPermLine", "").ifEmpty { null },
                    previousIsDefaultIcon = prevDefaultIcon,
                    createdAtIso = createdAt,
                    message = if (verified) {
                        "Orijinal yedek mevcut ve SHA-256 bütünlüğü doğrulandı."
                    } else {
                        "Yedek dosyası SHA-256 doğrulamasından geçemedi!"
                    }
                )
            } else {
                val actualSha = computeSha256(backupFile)
                BackupRecord(
                    status = BackupStatus.ALREADY_EXISTS,
                    backupState = BackupState.FILE_BACKED_UP,
                    sourcePath = defaultSourcePath,
                    backupPath = backupFile.absolutePath,
                    sha256 = actualSha,
                    sizeBytes = backupFile.length(),
                    message = "Orijinal yedek mevcut (korunuyor)."
                )
            }
        }.getOrElse { err ->
            BackupRecord(
                status = BackupStatus.FAILED,
                backupState = null,
                sourcePath = defaultSourcePath,
                backupPath = backupFile.absolutePath,
                sha256 = null,
                message = "Mevcut yedek okunamadı: ${err.message}"
            )
        }
    }

    fun computeSha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val buffer = ByteArray(8192)
        FileInputStream(file).use { input ->
            var read = input.read(buffer)
            while (read > 0) {
                digest.update(buffer, 0, read)
                read = input.read(buffer)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }
}
