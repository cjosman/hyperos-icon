package com.hypericon.studio.packager

import android.content.Context
import android.graphics.Bitmap
import android.graphics.drawable.Drawable
import com.hypericon.studio.cache.IconDiskCache
import com.hypericon.studio.engine.IconEngine
import com.hypericon.studio.model.IconStyleConfig
import com.hypericon.studio.model.InstalledApp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import java.io.BufferedOutputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.atomic.AtomicInteger
import java.util.zip.CRC32
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream

data class PackagingProgress(
    val current: Int,
    val total: Int,
    val currentAppLabel: String,
    val stageMessage: String,
    val stagedArchive: File? = null,
    val entryCount: Int = 0,
    val cacheHits: Int = 0,
    val renderedCount: Int = 0
)

private data class RenderedIconPayload(
    val app: InstalledApp,
    val pngBytes: ByteArray
)

class ThemePackager(
    private val baseDir: File,
    private val iconEngine: IconEngine,
    private val schemaDetector: ThemeSchemaDetector? = null,
    private val diskCache: IconDiskCache? = null
) {

    constructor(
        context: Context,
        iconEngine: IconEngine,
        schemaDetector: ThemeSchemaDetector? = null,
        diskCache: IconDiskCache? = IconDiskCache(context)
    ) : this(context.filesDir, iconEngine, schemaDetector, diskCache)

    companion object {
        const val STAGING_DIR_NAME = "staging"
        const val STAGED_ARCHIVE_NAME = "icons.tmp"
        const val ACTIVE_ARCHIVE_NAME = "active_icons.zip"
        private const val MAX_CONCURRENCY = 4
    }

    val activeArchiveFile: File
        get() = File(File(baseDir, STAGING_DIR_NAME), ACTIVE_ARCHIVE_NAME)

    fun packageTheme(
        apps: List<InstalledApp>,
        styleConfig: IconStyleConfig,
        iconLoader: (InstalledApp) -> Drawable?,
        preserveStockMeta: Boolean = true,
        overrideSchema: ThemeArchiveSchema? = null
    ): Flow<PackagingProgress> = channelFlow {
        val total = apps.size
        send(
            PackagingProgress(
                current = 0,
                total = total,
                currentAppLabel = "",
                stageMessage = "Tema şeması doğrulanıyor..."
            )
        )

        val schema = overrideSchema
            ?: schemaDetector?.detect(preserveStockMeta = preserveStockMeta)
            ?: ThemeArchiveSchema()

        val semaphore = Semaphore(MAX_CONCURRENCY)
        val completedCounter = AtomicInteger(0)
        val cacheHitCounter = AtomicInteger(0)
        val renderedCounter = AtomicInteger(0)

        val payloads = coroutineScope {
            apps.map { app ->
                async(Dispatchers.Default) {
                    semaphore.withPermit {
                        val cachedBytes = diskCache?.get(app, styleConfig)
                        val bytes = if (cachedBytes != null) {
                            cacheHitCounter.incrementAndGet()
                            cachedBytes
                        } else {
                            val drawable = runCatching { iconLoader(app) }.getOrNull()
                            val bitmap = iconEngine.renderIcon(
                                componentKey = app.componentKey,
                                drawable = drawable,
                                config = styleConfig
                            )
                            val encoded = encodeBitmapToPng(bitmap)
                            diskCache?.put(app, styleConfig, encoded)
                            renderedCounter.incrementAndGet()
                            encoded
                        }

                        val done = completedCounter.incrementAndGet()
                        trySend(
                            PackagingProgress(
                                current = done,
                                total = total,
                                currentAppLabel = app.label,
                                stageMessage = "Simgeler işleniyor $done/$total...",
                                cacheHits = cacheHitCounter.get(),
                                renderedCount = renderedCounter.get()
                            )
                        )
                        RenderedIconPayload(app = app, pngBytes = bytes)
                    }
                }
            }.awaitAll()
        }

        val hits = cacheHitCounter.get()
        val rendered = renderedCounter.get()

        send(
            PackagingProgress(
                current = total,
                total = total,
                currentAppLabel = "",
                stageMessage = "STORED tema arşivi paketleniyor...",
                cacheHits = hits,
                renderedCount = rendered
            )
        )

        val stagingDir = File(baseDir, STAGING_DIR_NAME).apply { mkdirs() }
        val stagedFile = File(stagingDir, STAGED_ARCHIVE_NAME)
        if (stagedFile.exists()) {
            stagedFile.delete()
        }

        val allPackageNames = payloads.map { it.app.packageName }.toSet()
        val writtenEntries = HashSet<String>()

        ZipOutputStream(BufferedOutputStream(FileOutputStream(stagedFile))).use { zos ->
            for (payload in payloads) {
                val pkg = payload.app.packageName
                val fullActivity = payload.app.normalizedActivityName
                val hasValidActivity = fullActivity.isNotEmpty() &&
                    !fullActivity.contains('/') &&
                    !fullActivity.contains(' ')

                if (hasValidActivity) {
                    val componentHashEntry = schema.iconEntryPath("$pkg#$fullActivity.png")
                    if (writtenEntries.add(componentHashEntry)) {
                        writeStoredEntry(zos, componentHashEntry, payload.pngBytes)
                    }

                    if (fullActivity !in allPackageNames) {
                        val activityOnlyEntry = schema.iconEntryPath("$fullActivity.png")
                        if (writtenEntries.add(activityOnlyEntry)) {
                            writeStoredEntry(zos, activityOnlyEntry, payload.pngBytes)
                        }
                    }
                }

                val packageEntry = schema.iconEntryPath("$pkg.png")
                if (writtenEntries.add(packageEntry)) {
                    writeStoredEntry(zos, packageEntry, payload.pngBytes)
                }
            }

            if (preserveStockMeta) {
                for ((metaPath, metaBytes) in schema.preservedMetaEntries) {
                    if (writtenEntries.add(metaPath)) {
                        writeStoredEntry(zos, metaPath, metaBytes)
                    }
                }
            }
        }

        send(
            PackagingProgress(
                current = total,
                total = total,
                currentAppLabel = "",
                stageMessage = "Arşiv doğrulanıyor...",
                cacheHits = hits,
                renderedCount = rendered
            )
        )

        val verifiedCount = verifyZipIntegrity(stagedFile)
        if (verifiedCount <= 0 || verifiedCount < payloads.size) {
            throw IllegalStateException(
                "Arşiv bütünlük doğrulaması başarısız (beklenen >= ${payloads.size}, bulunan: $verifiedCount)."
            )
        }

        // Persist a copy of the latest active archive for fast incremental patching
        runCatching {
            stagedFile.copyTo(activeArchiveFile, overwrite = true)
        }

        send(
            PackagingProgress(
                current = total,
                total = total,
                currentAppLabel = "",
                stageMessage = "Arşiv hazır ($verifiedCount giriş • $hits önbellek, $rendered yeni).",
                stagedArchive = stagedFile,
                entryCount = verifiedCount,
                cacheHits = hits,
                renderedCount = rendered
            )
        )
    }.flowOn(Dispatchers.IO)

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

    private fun verifyZipIntegrity(archiveFile: File): Int {
        if (!archiveFile.exists() || archiveFile.length() == 0L) return 0
        return ZipFile(archiveFile).use { zip ->
            var count = 0
            val entries = zip.entries()
            while (entries.hasMoreElements()) {
                val entry = entries.nextElement()
                if (!entry.isDirectory && entry.size > 0L) {
                    count++
                }
            }
            count
        }
    }
}
