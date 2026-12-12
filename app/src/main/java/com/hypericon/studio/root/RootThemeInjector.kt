package com.hypericon.studio.root

import com.hypericon.studio.model.BackupRecord
import com.hypericon.studio.model.BackupState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.launch
import java.io.File

sealed interface InjectionStep {
    val message: String

    data class Progress(override val message: String) : InjectionStep
    data class Success(override val message: String) : InjectionStep
    data class Error(
        override val message: String,
        val rolledBack: Boolean = false
    ) : InjectionStep
}

class RootThemeInjector(
    private val rootShell: RootCommandExecutor,
    private val backupManager: BackupManager,
    private val safeModeWatchdog: SafeModeWatchdog? = null
) {

    companion object {
        const val TARGET_ICONS_PATH = "/data/system/theme/icons"
        const val STAGED_TARGET_PATH = "/data/system/theme/icons.new"
        const val OWNER_GROUP = "system_theme:system_theme"
        const val FILE_MODE = "664"
        const val SELINUX_CONTEXT = "u:object_r:theme_data_file:s0"
    }

    fun applyTheme(
        stagedArchive: File,
        watchdogScope: CoroutineScope? = null
    ): Flow<InjectionStep> = flow {
        if (!stagedArchive.exists() || stagedArchive.length() == 0L) {
            emit(InjectionStep.Error("Paketlenen tema arşivi bulunamadı veya boş."))
            return@flow
        }

        emit(InjectionStep.Progress("Orijinal yedek durumu doğrulanıyor..."))
        val backup = backupManager.ensureInitialBackup()
        if (!backup.isReadyForInjection) {
            emit(
                InjectionStep.Error(
                    "Güvenli yedek doğrulanamadığı için enjeksiyon iptal edildi: ${backup.message}"
                )
            )
            return@flow
        }

        emit(InjectionStep.Progress("Sistem temasına atomik olarak yazılıyor..."))
        val writeError = atomicInstallArchive(stagedArchive.absolutePath)
        if (writeError != null) {
            emit(InjectionStep.Progress("Yazma hatası oluştu, otomatik geri alma yapılıyor..."))
            rootShell.exec("rm -f '$STAGED_TARGET_PATH'")
            rollbackToBackup(backup)
            emit(
                InjectionStep.Error(
                    message = "Sistem temasına yazılamadı: $writeError",
                    rolledBack = true
                )
            )
            return@flow
        }

        emit(InjectionStep.Progress("Simge önbellekleri temizleniyor..."))
        clearIconCaches()

        emit(InjectionStep.Progress("Başlatıcı yenileniyor..."))
        rootShell.exec("settings put global is_default_icon 0")
        rootShell.exec("am force-stop com.miui.home")

        val launcherPid = waitForLauncherPid()
        val suffix = if (launcherPid != null) " (PID: $launcherPid)" else ""

        if (safeModeWatchdog != null && watchdogScope != null) {
            watchdogScope.launch(Dispatchers.IO) {
                safeModeWatchdog.monitorAfterInjection(
                    onRestoreOriginal = {
                        restoreOriginal().collect()
                    }
                )
            }
        }

        emit(InjectionStep.Success("Tema başarıyla uygulandı ve başlatıcı yenilendi$suffix."))
    }.flowOn(Dispatchers.IO)

    fun restoreOriginal(): Flow<InjectionStep> = flow {
        emit(InjectionStep.Progress("Yedek kaydı kontrol ediliyor..."))
        val backup = backupManager.ensureInitialBackup()
        if (!backup.isReadyForInjection) {
            emit(InjectionStep.Error("Geçerli yedek kaydı bulunamadı: ${backup.message}"))
            return@flow
        }

        when (backup.backupState) {
            BackupState.FILE_BACKED_UP -> {
                emit(InjectionStep.Progress("Yedek SHA-256 bütünlüğü doğrulanıyor..."))
                if (!backupManager.verifyBackupFileSha256(backup.sha256)) {
                    emit(InjectionStep.Error("Yedek dosyasının SHA-256 doğrulaması başarısız oldu!"))
                    return@flow
                }

                emit(InjectionStep.Progress("Orijinal simge arşivi geri yükleniyor..."))
                val writeError = atomicInstallArchive(backupManager.backupFile.absolutePath)
                if (writeError != null) {
                    rootShell.exec("rm -f '$STAGED_TARGET_PATH'")
                    emit(InjectionStep.Error("Orijinal arşiv geri yüklenemedi: $writeError"))
                    return@flow
                }
            }

            BackupState.ORIGINAL_ABSENT -> {
                emit(InjectionStep.Progress("Özel simge arşivi kaldırılıyor (stok temaya dönüş)..."))
                val rmResult = rootShell.exec("rm -f '$TARGET_ICONS_PATH' '$STAGED_TARGET_PATH'")
                if (!rmResult.isSuccess) {
                    emit(
                        InjectionStep.Error(
                            "Arşiv kaldırılamadı: ${rmResult.err.joinToString("; ")}"
                        )
                    )
                    return@flow
                }
            }

            null -> {
                emit(InjectionStep.Error("Yedek durumu belirsiz."))
                return@flow
            }
        }

        val targetDefaultIconValue = backup.previousIsDefaultIcon ?: "1"
        rootShell.exec("settings put global is_default_icon $targetDefaultIconValue")

        emit(InjectionStep.Progress("Simge önbellekleri temizleniyor..."))
        clearIconCaches()

        emit(InjectionStep.Progress("Başlatıcı yenileniyor..."))
        rootShell.exec("am force-stop com.miui.home")

        val launcherPid = waitForLauncherPid()
        val suffix = if (launcherPid != null) " (PID: $launcherPid)" else ""
        emit(InjectionStep.Success("Orijinal simgeler geri yüklendi ve başlatıcı yenilendi$suffix."))
    }.flowOn(Dispatchers.IO)

    private suspend fun atomicInstallArchive(sourceFilePath: String): String? {
        val steps = listOf(
            "cp" to "cp '$sourceFilePath' '$STAGED_TARGET_PATH'",
            "chown" to "chown $OWNER_GROUP '$STAGED_TARGET_PATH'",
            "chmod" to "chmod $FILE_MODE '$STAGED_TARGET_PATH'",
            "chcon" to "chcon $SELINUX_CONTEXT '$STAGED_TARGET_PATH'",
            "mv" to "mv -f '$STAGED_TARGET_PATH' '$TARGET_ICONS_PATH'"
        )
        for ((name, cmd) in steps) {
            val res = rootShell.exec(cmd)
            if (!res.isSuccess) {
                val errText = res.err.joinToString("; ").ifBlank { "çıkış kodu ${res.code}" }
                return "$name başarısız ($errText)"
            }
        }
        return null
    }

    private suspend fun rollbackToBackup(backup: BackupRecord) {
        when (backup.backupState) {
            BackupState.FILE_BACKED_UP -> {
                if (backupManager.verifyBackupFileSha256(backup.sha256)) {
                    atomicInstallArchive(backupManager.backupFile.absolutePath)
                }
            }
            BackupState.ORIGINAL_ABSENT -> {
                rootShell.exec("rm -f '$TARGET_ICONS_PATH'")
            }
            null -> Unit
        }
    }

    private suspend fun clearIconCaches() {
        // Strictly clear only icon caches; never touch /data/user/0/com.miui.home/databases
        val cacheDirs = listOf(
            "/data/system/theme_magic/customized_icons",
            "/data/system/theme_magic/customized_icons_1",
            "/data/user/0/com.miui.home/cache"
        )
        for (dir in cacheDirs) {
            rootShell.exec("[ -d '$dir' ] && rm -rf '$dir'/* || true")
        }

        val remaining = rootShell.exec(
            "[ -d /data/system/theme_magic/customized_icons ] && ls -A /data/system/theme_magic/customized_icons 2>/dev/null"
        ).out.filter { it.isNotBlank() }

        if (remaining.isNotEmpty()) {
            rootShell.exec("find /data/system/theme_magic/customized_icons -mindepth 1 -delete 2>/dev/null || true")
        }
    }

    private suspend fun waitForLauncherPid(): String? {
        delay(300L)
        repeat(3) {
            val pid = rootShell.exec("pidof com.miui.home").out.firstOrNull()?.trim()
            if (!pid.isNullOrBlank()) return pid
            delay(350L)
        }
        return null
    }
}
