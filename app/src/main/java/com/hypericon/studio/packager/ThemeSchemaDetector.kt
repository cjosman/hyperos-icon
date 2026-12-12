package com.hypericon.studio.packager

import android.content.Context
import com.hypericon.studio.root.RootCommandExecutor
import com.hypericon.studio.root.ThemeReportParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.zip.ZipFile

class ThemeSchemaDetector(
    private val cacheDir: File,
    private val rootShell: RootCommandExecutor
) {

    constructor(context: Context, rootShell: RootCommandExecutor) : this(context.cacheDir, rootShell)

    companion object {
        private val META_FILE_NAMES = setOf(
            "theme_values.xml",
            "config.xml",
            "transform_config.xml"
        )
        private const val MAX_META_FILE_BYTES = 256 * 1024
    }

    suspend fun detect(
        preserveStockMeta: Boolean = true,
        candidatePaths: List<String> = ThemeReportParser.STOCK_ICON_ARCHIVE_CANDIDATES
    ): ThemeArchiveSchema = withContext(Dispatchers.IO) {
        val tempCopy = File(cacheDir, "detect_stock_icons.tmp")
        try {
            for (candidate in candidatePaths) {
                val exists = rootShell.exec("[ -f '$candidate' ] && echo EXISTS").out
                    .any { it.trim() == "EXISTS" }
                if (!exists) continue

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
                    val detected = parseZipSchema(readableFile, candidate, preserveStockMeta)
                    if (detected != null) {
                        return@withContext detected
                    }
                }
            }
        } finally {
            runCatching { if (tempCopy.exists()) tempCopy.delete() }
        }

        ThemeArchiveSchema()
    }

    fun parseZipSchema(
        zipFile: File,
        sourcePath: String?,
        preserveStockMeta: Boolean
    ): ThemeArchiveSchema? {
        return runCatching {
            ZipFile(zipFile).use { zip ->
                val pngPrefixes = mutableListOf<String>()
                val preserved = LinkedHashMap<String, ByteArray>()
                var hasThemeValues = false
                var hasTransformConfig = false

                val enumeration = zip.entries()
                while (enumeration.hasMoreElements()) {
                    val entry = enumeration.nextElement()
                    if (entry.isDirectory) continue
                    val name = entry.name

                    if (name.endsWith(".png", ignoreCase = true)) {
                        val lastSlash = name.lastIndexOf('/')
                        val prefix = if (lastSlash <= 0) "" else name.substring(0, lastSlash + 1)
                        pngPrefixes.add(prefix)
                    }

                    val baseName = name.substringAfterLast('/').lowercase()
                    if (baseName == "theme_values.xml") hasThemeValues = true
                    if (baseName == "transform_config.xml") hasTransformConfig = true

                    if (preserveStockMeta && baseName in META_FILE_NAMES && entry.size in 1..MAX_META_FILE_BYTES) {
                        val bytes = zip.getInputStream(entry).use { it.readBytes() }
                        if (bytes.isNotEmpty()) {
                            preserved[name] = bytes
                        }
                    }
                }

                val dominantPrefix = pngPrefixes
                    .groupingBy { it }
                    .eachCount()
                    .maxByOrNull { it.value }
                    ?.key
                    ?: ThemeArchiveSchema.DEFAULT_ICON_DIR_PREFIX

                ThemeArchiveSchema(
                    iconDirPrefix = dominantPrefix,
                    stockArchivePath = sourcePath,
                    preservedMetaEntries = preserved,
                    hasThemeValuesXml = hasThemeValues,
                    hasTransformConfigXml = hasTransformConfig
                )
            }
        }.getOrNull()
    }
}
