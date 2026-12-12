package com.hypericon.studio.root

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import com.hypericon.studio.data.StylePreferences
import com.hypericon.studio.model.ArchiveInspection
import com.hypericon.studio.model.DeviceInfo
import com.hypericon.studio.model.StockArchiveInspection
import com.hypericon.studio.model.TargetComponentMatch
import com.hypericon.studio.model.TargetPackageDiagnostics
import com.hypericon.studio.model.ThemeInspectionReport
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.time.Instant
import java.util.Date
import java.util.Locale
import java.util.zip.ZipFile

object ThemeReportParser {

    val STOCK_ICON_ARCHIVE_CANDIDATES = listOf(
        "/system/media/theme/default/icons",
        "/product/media/theme/default/icons",
        "/mi_ext/product/media/theme/default/icons",
        "/system_ext/media/theme/default/icons"
    )

    val TARGET_DIAGNOSTIC_PACKAGES = listOf(
        "com.android.contacts",
        "app.revanced.android.apps.youtube.music",
        "app.revanced.android.gms"
    )

    val TARGET_DIAGNOSTIC_KEYWORDS = listOf(
        "youtube",
        "gms",
        "microg",
        "contacts",
        "dialer",
        "revanced"
    )

    private val launcherSettingKeywords = listOf(
        "icon",
        "label",
        "text",
        "miui_home",
        "launcher"
    )

    private val specialFileKeywords = listOf(
        "theme_values.xml",
        "manifest.xml",
        "description.xml",
        "mask",
        "background",
        "icon_bg",
        "icon_mask",
        "icon_pattern",
        "icon_border",
        "layer_animating_icons",
        "fancy_icons",
        "transform_config.xml"
    )

    fun filterLauncherSettings(lines: List<String>): List<String> {
        return lines
            .map { it.trim() }
            .filter { line ->
                line.isNotEmpty() && launcherSettingKeywords.any { kw ->
                    line.contains(kw, ignoreCase = true)
                }
            }
            .distinct()
            .sorted()
    }

    fun detectDirectorySchema(entries: List<String>): String {
        if (entries.isEmpty()) return "Bilinmiyor (arşiv boş veya ZIP değil)"
        val pngEntries = entries.filter { it.endsWith(".png", ignoreCase = true) }
        val target = if (pngEntries.isNotEmpty()) pngEntries else entries

        val prefixes = target.map { entry ->
            val lastSlash = entry.lastIndexOf('/')
            if (lastSlash <= 0) "(kök dizin)" else entry.substring(0, lastSlash + 1)
        }
        val topPrefixes = prefixes
            .groupingBy { it }
            .eachCount()
            .entries
            .sortedByDescending { it.value }
            .take(3)
            .joinToString(", ") { "${it.key} (${it.value})" }

        return topPrefixes.ifEmpty { "(kök dizin)" }
    }

    fun findSpecialFiles(entries: List<String>): List<String> {
        return entries
            .filter { entry ->
                specialFileKeywords.any { keyword ->
                    entry.contains(keyword, ignoreCase = true)
                }
            }
            .distinct()
            .take(25)
    }

    fun selectCandidateArchivePath(themeDirListing: List<String>): String? {
        val defaultPath = "/data/system/theme/icons"
        val hasDefault = themeDirListing.any { line ->
            val tokens = line.trim().split(Regex("\\s+"))
            tokens.lastOrNull() == "icons"
        }
        if (hasDefault) return defaultPath

        return themeDirListing.firstNotNullOfOrNull { line ->
            val name = line.trim().split(Regex("\\s+")).lastOrNull() ?: return@firstNotNullOfOrNull null
            if (name.startsWith("icons") || name.endsWith(".mtz", ignoreCase = true)) {
                "/data/system/theme/$name"
            } else {
                null
            }
        }
    }

    fun formatMarkdownReport(
        generatedAtIso: String,
        deviceInfo: DeviceInfo,
        themeDirListing: List<String>,
        themeMagicListing: List<String> = emptyList(),
        compatibilityV12Listing: List<String> = emptyList(),
        stockArchives: List<StockArchiveInspection> = emptyList(),
        archiveInspection: ArchiveInspection?,
        launcherCachePaths: List<String>,
        matchedSettings: Map<String, List<String>>,
        targetDiagnostics: TargetPackageDiagnostics = TargetPackageDiagnostics(),
        watchdogSummary: String? = null
    ): String = buildString {
        appendLine("# HyperOS Tema Yapısı Spesifikasyonu (Cihaz Çıktısı)")
        appendLine()
        appendLine("> Oluşturulma Zamanı: `$generatedAtIso`")
        appendLine()
        appendLine("## Cihaz ve Root Bilgisi")
        appendLine("- **Model (`ro.product.model`):** `${deviceInfo.model}`")
        appendLine("- **Android Sürümü (`ro.build.version.release`):** `${deviceInfo.androidRelease}`")
        appendLine("- **HyperOS Sürümü (`ro.mi.os.version.name`):** `${deviceInfo.hyperOsVersion}`")
        appendLine("- **Root Sağlayıcı (`su -v`):** `${deviceInfo.suVersion}`")
        appendLine()
        appendLine("## Tema Dosya Yolları ve İzinler (`/data/system/theme/`)")
        if (themeDirListing.isEmpty()) {
            appendLine("- `/data/system/theme/` dizini okunamadı veya boş.")
        } else {
            appendLine("```text")
            themeDirListing.forEach { appendLine(it) }
            appendLine("```")
        }
        appendLine()
        appendLine("## `/data/system/theme_magic/` İçeriği")
        if (themeMagicListing.isEmpty()) {
            appendLine("- Dizin boş veya okunamadı.")
        } else {
            appendLine("```text")
            themeMagicListing.forEach { appendLine(it) }
            appendLine("```")
        }
        appendLine()
        appendLine("## `/data/system/theme/compatibility-v12/` İçeriği")
        if (compatibilityV12Listing.isEmpty()) {
            appendLine("- Dizin boş veya okunamadı.")
        } else {
            appendLine("```text")
            compatibilityV12Listing.forEach { appendLine(it) }
            appendLine("```")
        }
        appendLine()
        appendLine("## Stok Sistem Simge Arşivleri")
        if (stockArchives.isEmpty()) {
            appendLine("- Bilinen sistem yollarında stok `icons` arşivi bulunamadı.")
        } else {
            stockArchives.forEach { stock ->
                appendLine("### `${stock.archivePath}`")
                appendLine("- **Dizin Şeması:** `${stock.detectedDirectorySchema}`")
                appendLine("- **`theme_values.xml`:** `${if (stock.hasThemeValuesXml) "Var" else "Yok"}`")
                appendLine("- **`transform_config.xml`:** `${if (stock.hasTransformConfigXml) "Var" else "Yok"}`")
                appendLine("```text")
                if (stock.sampleEntries.isEmpty()) {
                    appendLine("(ZIP girişi okunamadı)")
                } else {
                    stock.sampleEntries.forEach { appendLine(it) }
                }
                appendLine("```")
            }
        }
        appendLine()
        appendLine("## `com.miui.home` ve Sistem Önbellek Yolları")
        if (launcherCachePaths.isEmpty()) {
            appendLine("- Bilinen önbellek dizinlerinden hiçbiri bulunamadı.")
        } else {
            launcherCachePaths.forEach { appendLine("- `$it`") }
        }
        appendLine()
        appendLine("## Aktif Kullanıcı Tema Arşivi (`/data/system/theme/icons`)")
        if (archiveInspection == null) {
            appendLine("- `/data/system/theme/icons` mevcut değil (stok tema aktif).")
        } else {
            appendLine("- **Arşiv Yolu:** `${archiveInspection.archivePath}`")
            appendLine("- **Dosya Boyutu:** `${archiveInspection.sizeBytes}` bayt")
            appendLine("- **Dosya Türü:** `${archiveInspection.fileTypeDescription}`")
            appendLine("- **`ls -lZ` Çıktısı:** `${archiveInspection.lsSecurityLine}`")
            appendLine("- **Dizin Şeması:** `${archiveInspection.detectedDirectorySchema}`")
            appendLine("- **Örnek PNG:** `${archiveInspection.samplePngEntry ?: "Bulunamadı"}`")
            appendLine("- **Örnek PNG Çözünürlüğü:** `${archiveInspection.samplePngResolution ?: "Ölçülemedi"}`")
            appendLine("- **Özel Dosyalar:** ${if (archiveInspection.specialFiles.isEmpty()) "`Yok`" else archiveInspection.specialFiles.joinToString(", ") { "`$it`" }}")
            appendLine()
            appendLine("### İlk ${archiveInspection.sampleEntries.size} Arşiv Girişi")
            appendLine("```text")
            if (archiveInspection.sampleEntries.isEmpty()) {
                appendLine("(ZIP girişi okunamadı)")
            } else {
                archiveInspection.sampleEntries.forEach { appendLine(it) }
            }
            appendLine("```")
        }
        appendLine()
        appendLine("## Başlatıcı Sistem Ayar Anahtarları (Faz 4 İçin)")
        matchedSettings.forEach { (namespace, entries) ->
            appendLine("### `settings list $namespace` (${entries.size} eşleşme)")
            if (entries.isEmpty()) {
                appendLine("- Eşleşme yok.")
            } else {
                appendLine("```text")
                entries.take(60).forEach { appendLine(it) }
                if (entries.size > 60) {
                    appendLine("... (+${entries.size - 60} satır daha)")
                }
                appendLine("```")
            }
        }
        appendLine()
        appendLine("## Sorunlu Paket / Bileşen Eşleşmeleri")
        appendLine("### PackageManager Bileşenleri (`CATEGORY_LAUNCHER`)")
        if (targetDiagnostics.components.isEmpty()) {
            appendLine("- Hedef paketlerden yüklü bileşen bulunamadı.")
        } else {
            appendLine("```text")
            targetDiagnostics.components.forEach { c ->
                val targetSuffix = if (!c.targetActivity.isNullOrBlank()) " -> targetActivity=${c.targetActivity}" else ""
                appendLine("${c.packageName} / ${c.activityName}$targetSuffix [${c.label}]")
            }
            appendLine("```")
        }
        appendLine("### `/data/system/theme_magic/customized_icons/` Eşleşmeleri")
        if (targetDiagnostics.customizedIconMatches.isEmpty()) {
            appendLine("- Eşleşen önbellek dosyası yok.")
        } else {
            appendLine("```text")
            targetDiagnostics.customizedIconMatches.take(50).forEach { appendLine(it) }
            appendLine("```")
        }
        appendLine("### Stok `layer_animating_icons` / `fancy_icons` Eşleşmeleri")
        if (targetDiagnostics.stockAnimatingOrFancyMatches.isEmpty()) {
            appendLine("- Stok arşivlerde eşleşen animasyonlu/fancy simge bulunamadı.")
        } else {
            appendLine("```text")
            targetDiagnostics.stockAnimatingOrFancyMatches.take(50).forEach { appendLine(it) }
            appendLine("```")
        }
        appendLine()
        appendLine("## Safe-Mode Watchdog")
        appendLine("- **Watchdog Son Kontrol:** `${watchdogSummary ?: "Henüz yapılmadı"}`")
    }
}

class RootThemeInspector(
    private val context: Context,
    private val rootShell: RootCommandExecutor
) {

    suspend fun inspect(): ThemeInspectionReport = withContext(Dispatchers.IO) {
        val generatedAt = Instant.now().toString()

        val model = readSingleProp("ro.product.model")
        val androidRelease = readSingleProp("ro.build.version.release")
        val hyperOsVersion = readSingleProp("ro.mi.os.version.name")
        val suVersion = rootShell.exec("su -v").out.firstOrNull()?.trim().orEmpty().ifEmpty { "Bilinmiyor" }

        val deviceInfo = DeviceInfo(
            model = model,
            androidRelease = androidRelease,
            hyperOsVersion = hyperOsVersion,
            suVersion = suVersion
        )

        val themeDirListing = rootShell.exec("ls -laZ /data/system/theme/ 2>&1").out
            .filter { it.isNotBlank() }

        val themeMagicListing = rootShell.exec("ls -laZ /data/system/theme_magic/ 2>&1").out
            .filter { it.isNotBlank() }

        val compatibilityV12Listing = rootShell.exec("ls -laZ /data/system/theme/compatibility-v12/ 2>&1").out
            .filter { it.isNotBlank() }

        val stockArchives = inspectStockArchives()

        val candidateArchivePath = ThemeReportParser.selectCandidateArchivePath(themeDirListing)
            ?: "/data/system/theme/icons"
        val archiveExists = rootShell.exec("[ -f '$candidateArchivePath' ] && echo EXISTS").out
            .any { it.trim() == "EXISTS" }

        val archiveInspection = if (archiveExists) {
            inspectArchive(candidateArchivePath)
        } else {
            null
        }

        val candidateCaches = listOf(
            "/data/user/0/com.miui.home/cache",
            "/data/user/0/com.miui.home/files",
            "/data/system/theme_magic",
            "/data/system/package_cache",
            "/data/system/theme/icons"
        )
        val existingCachePaths = candidateCaches.mapNotNull { path ->
            val check = rootShell.exec("[ -e '$path' ] && ls -ldZ '$path' 2>&1")
            if (check.isSuccess && check.out.isNotEmpty()) {
                check.out.first().trim()
            } else {
                null
            }
        }

        val matchedSettings = linkedMapOf(
            "system" to ThemeReportParser.filterLauncherSettings(
                rootShell.exec("settings list system 2>/dev/null").out
            ),
            "secure" to ThemeReportParser.filterLauncherSettings(
                rootShell.exec("settings list secure 2>/dev/null").out
            ),
            "global" to ThemeReportParser.filterLauncherSettings(
                rootShell.exec("settings list global 2>/dev/null").out
            )
        )

        val targetDiagnostics = collectTargetPackageDiagnostics(stockArchives)
        val safeStatus = StylePreferences(context).loadSafeModeStatus()
        val dateFmt = SimpleDateFormat("dd.MM.yyyy HH:mm:ss", Locale.forLanguageTag("tr"))
        val watchdogSummary = when {
            safeStatus.triggeredRecovery -> "Kurtarma Tetiklendi (${safeStatus.recoveryReason.orEmpty()})"
            safeStatus.lastCheckPassed == true -> "Başarılı (${dateFmt.format(Date(safeStatus.lastCheckEpochMs))})"
            else -> "Henüz yapılmadı"
        }

        val markdown = ThemeReportParser.formatMarkdownReport(
            generatedAtIso = generatedAt,
            deviceInfo = deviceInfo,
            themeDirListing = themeDirListing,
            themeMagicListing = themeMagicListing,
            compatibilityV12Listing = compatibilityV12Listing,
            stockArchives = stockArchives,
            archiveInspection = archiveInspection,
            launcherCachePaths = existingCachePaths,
            matchedSettings = matchedSettings,
            targetDiagnostics = targetDiagnostics,
            watchdogSummary = watchdogSummary
        )

        ThemeInspectionReport(
            generatedAtIso = generatedAt,
            deviceInfo = deviceInfo,
            themeDirListing = themeDirListing,
            themeMagicListing = themeMagicListing,
            compatibilityV12Listing = compatibilityV12Listing,
            stockArchives = stockArchives,
            archiveInspection = archiveInspection,
            launcherCachePaths = existingCachePaths,
            matchedSettings = matchedSettings,
            targetDiagnostics = targetDiagnostics,
            markdownReport = markdown
        )
    }

    private suspend fun inspectStockArchives(): List<StockArchiveInspection> {
        val found = mutableListOf<StockArchiveInspection>()
        val tempCopy = File(context.cacheDir, "inspect_stock_icons.tmp")

        for (candidate in ThemeReportParser.STOCK_ICON_ARCHIVE_CANDIDATES) {
            val exists = rootShell.exec("[ -f '$candidate' ] && echo EXISTS").out
                .any { it.trim() == "EXISTS" }
            if (!exists) continue

            try {
                val directFile = File(candidate)
                val readableFile = if (directFile.canRead()) {
                    directFile
                } else {
                    val copied = rootShell.exec(
                        "cp '$candidate' '${tempCopy.absolutePath}' && chmod 644 '${tempCopy.absolutePath}'"
                    )
                    if (copied.isSuccess && tempCopy.exists() && tempCopy.length() > 0L) tempCopy else null
                }

                if (readableFile != null) {
                    runCatching {
                        ZipFile(readableFile).use { zip ->
                            val allEntries = mutableListOf<String>()
                            val enum = zip.entries()
                            while (enum.hasMoreElements()) {
                                allEntries.add(enum.nextElement().name)
                            }
                            val animatingOrFancy = allEntries.filter { entry ->
                                entry.contains("layer_animating_icons", ignoreCase = true) ||
                                    entry.contains("fancy_icons", ignoreCase = true)
                            }.take(60)
                            found.add(
                                StockArchiveInspection(
                                    archivePath = candidate,
                                    sampleEntries = allEntries.take(30),
                                    detectedDirectorySchema = ThemeReportParser.detectDirectorySchema(allEntries),
                                    hasThemeValuesXml = allEntries.any { it.endsWith("theme_values.xml", ignoreCase = true) },
                                    hasTransformConfigXml = allEntries.any { it.endsWith("transform_config.xml", ignoreCase = true) },
                                    animatingOrFancyEntries = animatingOrFancy
                                )
                            )
                        }
                    }
                }
            } finally {
                runCatching { if (tempCopy.exists()) tempCopy.delete() }
            }
        }
        return found
    }

    private suspend fun collectTargetPackageDiagnostics(
        stockArchives: List<StockArchiveInspection>
    ): TargetPackageDiagnostics {
        val pm = context.packageManager
        val launcherIntent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
        }
        val targetSet = ThemeReportParser.TARGET_DIAGNOSTIC_PACKAGES.toSet()

        val components = runCatching {
            pm.queryIntentActivities(
                launcherIntent,
                PackageManager.ResolveInfoFlags.of(PackageManager.MATCH_ALL.toLong())
            ).mapNotNull { info ->
                val ai = info.activityInfo ?: return@mapNotNull null
                val pkg = ai.packageName ?: return@mapNotNull null
                if (pkg !in targetSet) return@mapNotNull null
                val rawAct = ai.name.orEmpty()
                val fullAct = if (rawAct.startsWith(".")) "$pkg$rawAct" else rawAct
                val label = runCatching { info.loadLabel(pm)?.toString().orEmpty() }.getOrDefault("")
                TargetComponentMatch(
                    packageName = pkg,
                    activityName = fullAct,
                    targetActivity = ai.targetActivity,
                    label = label
                )
            }
        }.getOrDefault(emptyList())

        val dynamicKeywords = (ThemeReportParser.TARGET_DIAGNOSTIC_KEYWORDS +
            components.flatMap { listOf(it.packageName, it.activityName) })
            .filter { it.isNotBlank() }
            .distinct()

        val customizedFiles = rootShell.exec(
            "ls -1 /data/system/theme_magic/customized_icons/ 2>/dev/null"
        ).out
            .map { it.trim() }
            .filter { fileName ->
                fileName.isNotEmpty() && dynamicKeywords.any { kw ->
                    fileName.contains(kw, ignoreCase = true)
                }
            }
            .sorted()

        val stockAnimatingMatches = stockArchives
            .flatMap { stock ->
                stock.animatingOrFancyEntries.map { "${stock.archivePath}::$it" }
            }
            .filter { line ->
                dynamicKeywords.any { kw -> line.contains(kw, ignoreCase = true) }
            }
            .ifEmpty {
                stockArchives.flatMap { stock ->
                    stock.animatingOrFancyEntries.take(15).map { "${stock.archivePath}::$it" }
                }
            }

        return TargetPackageDiagnostics(
            components = components,
            customizedIconMatches = customizedFiles,
            stockAnimatingOrFancyMatches = stockAnimatingMatches
        )
    }

    private suspend fun readSingleProp(prop: String): String {
        return rootShell.exec("getprop $prop").out
            .firstOrNull()
            ?.trim()
            .orEmpty()
            .ifEmpty { "Bilinmiyor" }
    }

    private suspend fun inspectArchive(archivePath: String): ArchiveInspection {
        val lsLine = rootShell.exec("ls -lZ '$archivePath' 2>&1").out
            .firstOrNull()?.trim().orEmpty().ifEmpty { "Okunamadı" }

        val sizeBytes = rootShell.exec("stat -c %s '$archivePath' 2>/dev/null || wc -c < '$archivePath'").out
            .firstOrNull()?.trim()?.toLongOrNull() ?: 0L

        val fileDesc = rootShell.exec("file '$archivePath' 2>/dev/null").out
            .firstOrNull()?.trim().orEmpty().ifEmpty { "file komutu mevcut değil" }

        val tempCopy = File(context.cacheDir, "inspect_theme_icons.tmp")
        var allEntries: List<String> = emptyList()
        var samplePngEntry: String? = null
        var samplePngResolution: String? = null

        try {
            val copyResult = rootShell.exec(
                "cp '$archivePath' '${tempCopy.absolutePath}' && chmod 644 '${tempCopy.absolutePath}'"
            )
            if (copyResult.isSuccess && tempCopy.exists() && tempCopy.length() > 0L) {
                runCatching {
                    ZipFile(tempCopy).use { zip ->
                        val entriesList = mutableListOf<String>()
                        val enumeration = zip.entries()
                        while (enumeration.hasMoreElements()) {
                            val entry = enumeration.nextElement()
                            entriesList.add(entry.name)
                            if (samplePngEntry == null && !entry.isDirectory && entry.name.endsWith(".png", ignoreCase = true)) {
                                samplePngEntry = entry.name
                                samplePngResolution = measurePngResolution(zip, entry.name)
                            }
                        }
                        allEntries = entriesList
                    }
                }
            }
        } finally {
            runCatching { if (tempCopy.exists()) tempCopy.delete() }
        }

        val sampleEntries = allEntries.take(40)
        val schema = ThemeReportParser.detectDirectorySchema(allEntries)
        val specialFiles = ThemeReportParser.findSpecialFiles(allEntries)

        return ArchiveInspection(
            archivePath = archivePath,
            sizeBytes = sizeBytes,
            fileTypeDescription = fileDesc,
            lsSecurityLine = lsLine,
            sampleEntries = sampleEntries,
            detectedDirectorySchema = schema,
            specialFiles = specialFiles,
            samplePngEntry = samplePngEntry,
            samplePngResolution = samplePngResolution
        )
    }

    private fun measurePngResolution(zip: ZipFile, entryName: String): String? {
        return runCatching {
            val entry = zip.getEntry(entryName) ?: return null
            val options = BitmapFactory.Options().apply {
                inJustDecodeBounds = true
            }
            zip.getInputStream(entry).use { stream ->
                BitmapFactory.decodeStream(stream, null, options)
            }
            if (options.outWidth > 0 && options.outHeight > 0) {
                "${options.outWidth}x${options.outHeight}"
            } else {
                null
            }
        }.getOrNull()
    }
}
