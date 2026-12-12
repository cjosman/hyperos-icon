package com.hypericon.studio.packager

import android.content.Context
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.drawable.Drawable
import com.hypericon.studio.cache.IconDiskCache
import com.hypericon.studio.data.AppRepository
import com.hypericon.studio.data.StylePreferences
import com.hypericon.studio.engine.IconEngine
import com.hypericon.studio.model.IconMode
import com.hypericon.studio.model.IconStyleConfig
import com.hypericon.studio.model.InstalledApp
import com.hypericon.studio.root.BackupManager
import com.hypericon.studio.root.InjectionStep
import com.hypericon.studio.root.RootCommandExecutor
import com.hypericon.studio.root.RootLauncherPidProvider
import com.hypericon.studio.root.RootShellManager
import com.hypericon.studio.root.RootThemeInjector
import com.hypericon.studio.root.SafeModeWatchdog
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedOutputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.util.zip.CRC32
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream

sealed interface PatchResult {
    data class Patched(val packageName: String, val entryCount: Int) : PatchResult
    data class Skipped(val reason: String) : PatchResult
    data class Failed(val reason: String) : PatchResult
}

class IncrementalThemePatcher(
    private val baseDir: File,
    private val cacheDir: File,
    private val iconEngine: IconEngine,
    private val diskCache: IconDiskCache
) {

    constructor(context: Context) : this(
        baseDir = context.filesDir,
        cacheDir = context.cacheDir,
        iconEngine = IconEngine(iconSizePx = 192),
        diskCache = IconDiskCache(context)
    )

    private val stagingDir: File
        get() = File(baseDir, ThemePackager.STAGING_DIR_NAME)

    private val activeArchiveFile: File
        get() = File(stagingDir, ThemePackager.ACTIVE_ARCHIVE_NAME)

    suspend fun patchPackage(
        context: Context,
        packageName: String,
        watchdogScope: CoroutineScope? = null
    ): PatchResult = withContext(Dispatchers.IO) {
        val stylePrefs = StylePreferences(context)
        if (!stylePrefs.isIncrementalPatchEnabled()) {
            return@withContext PatchResult.Skipped("Artımlı yama devre dışı.")
        }

        val uiMode = context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
        val isSystemDark = uiMode == Configuration.UI_MODE_NIGHT_YES
        val styleConfig = stylePrefs.load(isSystemDark = isSystemDark)

        if (styleConfig.effectiveMode == IconMode.DEFAULT) {
            return@withContext PatchResult.Skipped("Aktif özel tema modu yok (Varsayılan).")
        }

        val rootShell = RootShellManager()
        if (!rootShell.isRootGranted()) {
            return@withContext PatchResult.Skipped("Root erişimi yok.")
        }

        val themeExists = rootShell.exec("[ -f '${RootThemeInjector.TARGET_ICONS_PATH}' ] && echo EXISTS")
            .out.any { it.trim() == "EXISTS" }
        if (!themeExists) {
            return@withContext PatchResult.Skipped("/data/system/theme/icons mevcut değil.")
        }

        val appRepository = AppRepository(context)
        val targetApps = appRepository.loadLauncherAppsForPackage(packageName)
        if (targetApps.isEmpty()) {
            return@withContext PatchResult.Skipped("$packageName için başlatılabilir aktivite yok.")
        }

        var tempBaseCopy: File? = null
        try {
            val baseArchive = resolveBaseArchive(rootShell).also { (file, isTemp) ->
                if (isTemp) tempBaseCopy = file
            }.first ?: return@withContext PatchResult.Failed("Mevcut tema arşivi okunamadı.")

            val schema = detectPrefixFromArchive(baseArchive)
            stagingDir.mkdirs()
            val patchedFile = File(stagingDir, "icons_patched.tmp")

            val entryCount = patchArchiveFile(
                baseArchive = baseArchive,
                outputArchive = patchedFile,
                targetApps = targetApps,
                styleConfig = styleConfig,
                iconLoader = { app -> appRepository.loadAppIcon(app) },
                schema = schema
            )

            if (entryCount <= 0) {
                return@withContext PatchResult.Failed("Yamalanmış arşiv doğrulanamadı.")
            }

            runCatching { patchedFile.copyTo(activeArchiveFile, overwrite = true) }

            val backupManager = BackupManager(context, rootShell)
            val watchdog = SafeModeWatchdog(
                pidProvider = RootLauncherPidProvider(rootShell),
                stylePreferences = stylePrefs
            )
            val injector = RootThemeInjector(
                rootShell = rootShell,
                backupManager = backupManager,
                safeModeWatchdog = watchdog
            )

            var errorMsg: String? = null
            injector.applyTheme(
                stagedArchive = patchedFile,
                watchdogScope = watchdogScope
            ).collect { step ->
                if (step is InjectionStep.Error) {
                    errorMsg = step.message
                }
            }

            if (errorMsg != null) {
                PatchResult.Failed(errorMsg!!)
            } else {
                PatchResult.Patched(packageName, entryCount)
            }
        } catch (t: Throwable) {
            PatchResult.Failed(t.message ?: "Artımlı yama hatası")
        } finally {
            tempBaseCopy?.let { runCatching { it.delete() } }
        }
    }

    /**
     * Copies all non-target entries from [baseArchive] verbatim as STORED entries and
     * inserts/replaces only the entries belonging to [targetApps].
     */
    fun patchArchiveFile(
        baseArchive: File,
        outputArchive: File,
        targetApps: List<InstalledApp>,
        styleConfig: IconStyleConfig,
        iconLoader: (InstalledApp) -> Drawable?,
        schema: ThemeArchiveSchema = ThemeArchiveSchema()
    ): Int {
        val newEntries = LinkedHashMap<String, ByteArray>()
        val targetPackageNames = targetApps.map { it.packageName }.toSet()

        for (app in targetApps) {
            val cached = diskCache.get(app, styleConfig)
            val pngBytes = cached ?: run {
                val drawable = runCatching { iconLoader(app) }.getOrNull()
                val bmp = iconEngine.renderIcon(app.componentKey, drawable, styleConfig)
                val encoded = encodeBitmapToPng(bmp)
                diskCache.put(app, styleConfig, encoded)
                encoded
            }

            val pkg = app.packageName
            val fullActivity = app.normalizedActivityName
            val hasValidActivity = fullActivity.isNotEmpty() &&
                !fullActivity.contains('/') &&
                !fullActivity.contains(' ')

            if (hasValidActivity) {
                newEntries.putIfAbsent(schema.iconEntryPath("$pkg#$fullActivity.png"), pngBytes)
                if (fullActivity !in targetPackageNames) {
                    newEntries.putIfAbsent(schema.iconEntryPath("$fullActivity.png"), pngBytes)
                }
            }
            newEntries.putIfAbsent(schema.iconEntryPath("$pkg.png"), pngBytes)
        }

        if (outputArchive.exists()) {
            outputArchive.delete()
        }
        outputArchive.parentFile?.mkdirs()

        val writtenNames = HashSet<String>()
        ZipFile(baseArchive).use { inputZip ->
            ZipOutputStream(BufferedOutputStream(FileOutputStream(outputArchive))).use { zos ->
                // 1. Copy all existing entries verbatim except those being replaced
                val enumeration = inputZip.entries()
                while (enumeration.hasMoreElements()) {
                    val existing = enumeration.nextElement()
                    if (existing.isDirectory) continue
                    val name = existing.name
                    if (name in newEntries || !writtenNames.add(name)) continue

                    val data = inputZip.getInputStream(existing).use { it.readBytes() }
                    writeStoredEntry(zos, name, data)
                }

                // 2. Write newly rendered/cached entries for the patched package
                for ((entryName, bytes) in newEntries) {
                    if (writtenNames.add(entryName)) {
                        writeStoredEntry(zos, entryName, bytes)
                    }
                }
            }
        }

        // Verify archive integrity
        return ZipFile(outputArchive).use { zip ->
            var count = 0
            val e = zip.entries()
            while (e.hasMoreElements()) {
                val entry = e.nextElement()
                if (!entry.isDirectory && entry.size > 0L) count++
            }
            count
        }
    }

    private suspend fun resolveBaseArchive(rootShell: RootCommandExecutor): Pair<File?, Boolean> {
        if (activeArchiveFile.exists() && activeArchiveFile.length() > 0L) {
            return activeArchiveFile to false
        }
        val tmp = File(cacheDir, "patch_base_icons.tmp")
        val copied = rootShell.exec(
            "cp '${RootThemeInjector.TARGET_ICONS_PATH}' '${tmp.absolutePath}' && chmod 644 '${tmp.absolutePath}'"
        )
        return if (copied.isSuccess && tmp.exists() && tmp.length() > 0L) {
            tmp to true
        } else {
            runCatching { tmp.delete() }
            null to false
        }
    }

    private fun detectPrefixFromArchive(archive: File): ThemeArchiveSchema {
        return runCatching {
            ZipFile(archive).use { zip ->
                val prefixes = mutableListOf<String>()
                val e = zip.entries()
                while (e.hasMoreElements()) {
                    val entry = e.nextElement()
                    if (!entry.isDirectory && entry.name.endsWith(".png", ignoreCase = true)) {
                        val idx = entry.name.lastIndexOf('/')
                        prefixes.add(if (idx <= 0) "" else entry.name.substring(0, idx + 1))
                    }
                }
                val dominant = prefixes.groupingBy { it }.eachCount().maxByOrNull { it.value }?.key
                    ?: ThemeArchiveSchema.DEFAULT_ICON_DIR_PREFIX
                ThemeArchiveSchema(iconDirPrefix = dominant)
            }
        }.getOrDefault(ThemeArchiveSchema())
    }

    private fun encodeBitmapToPng(bitmap: Bitmap): ByteArray {
        val stream = ByteArrayOutputStream(16 * 1024)
        bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream)
        return stream.toByteArray()
    }

    private fun writeStoredEntry(zos: ZipOutputStream, entryName: String, data: ByteArray) {
        val crc = CRC32().apply { update(data) }.value
        val entry = ZipEntry(entryName).apply {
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
