package com.hypericon.studio.cache

import android.content.Context
import com.hypericon.studio.model.IconMode
import com.hypericon.studio.model.IconStyleConfig
import com.hypericon.studio.model.InstalledApp
import java.io.File
import java.security.MessageDigest
import kotlin.math.roundToInt

class IconDiskCache(
    private val baseDir: File,
    private val maxStyleDirs: Int = DEFAULT_MAX_STYLE_DIRS,
    private val nowMsProvider: () -> Long = { System.currentTimeMillis() }
) {

    constructor(context: Context) : this(context.filesDir)

    companion object {
        private const val CACHE_DIR_NAME = "icon_cache"
        const val DEFAULT_MAX_STYLE_DIRS = 3
        const val ENGINE_VERSION = 2
    }

    private val cacheRoot: File
        get() = File(baseDir, CACHE_DIR_NAME)

    private val dirLock = Any()

    fun styleHash(config: IconStyleConfig): String {
        val baseKey = when (config.effectiveMode) {
            IconMode.DEFAULT -> "DEFAULT"
            IconMode.DARK -> "DARK"
            IconMode.TINTED -> {
                val hue = config.tintHue.roundToInt().coerceIn(0, 360)
                val intensity = (config.tintIntensity * 100f).roundToInt().coerceIn(15, 100)
                "TINTED_${hue}_$intensity"
            }
            IconMode.AUTO -> "AUTO"
        }
        return "v${ENGINE_VERSION}_$baseKey"
    }

    fun get(app: InstalledApp, config: IconStyleConfig): ByteArray? {
        val styleDir = File(cacheRoot, styleHash(config))
        val targetFile = File(styleDir, buildEntryFileName(app))
        if (!targetFile.exists() || targetFile.length() == 0L) {
            return null
        }
        return runCatching {
            val bytes = targetFile.readBytes()
            if (bytes.isNotEmpty()) {
                styleDir.setLastModified(nowMsProvider())
                bytes
            } else {
                null
            }
        }.getOrNull()
    }

    fun put(app: InstalledApp, config: IconStyleConfig, pngBytes: ByteArray) {
        if (pngBytes.isEmpty()) return
        val styleKey = styleHash(config)
        val keyPrefix = "${componentKeyHash(app.componentKey)}_"
        val targetName = buildEntryFileName(app)

        synchronized(dirLock) {
            val styleDir = File(cacheRoot, styleKey).apply { mkdirs() }

            // Clean up stale cached files for previous versionCode / lastUpdateTime of this component
            styleDir.listFiles()?.forEach { existing ->
                if (existing.isFile &&
                    existing.name.startsWith(keyPrefix) &&
                    existing.name != targetName
                ) {
                    runCatching { existing.delete() }
                }
            }

            val targetFile = File(styleDir, targetName)
            val tmpFile = File(styleDir, "$targetName.tmp")
            runCatching {
                tmpFile.writeBytes(pngBytes)
                if (!tmpFile.renameTo(targetFile)) {
                    tmpFile.copyTo(targetFile, overwrite = true)
                    tmpFile.delete()
                }
            }.onFailure {
                runCatching { tmpFile.delete() }
            }

            styleDir.setLastModified(nowMsProvider())
            evictOldStyleDirsLocked()
        }
    }

    fun cacheSizeBytes(): Long {
        if (!cacheRoot.exists()) return 0L
        return cacheRoot.walkTopDown()
            .filter { it.isFile }
            .sumOf { it.length() }
    }

    fun styleDirectoryCount(): Int {
        if (!cacheRoot.exists()) return 0
        return cacheRoot.listFiles()?.count { it.isDirectory } ?: 0
    }

    fun clearAll() {
        synchronized(dirLock) {
            if (cacheRoot.exists()) {
                cacheRoot.deleteRecursively()
            }
        }
    }

    private fun evictOldStyleDirsLocked() {
        val dirs = cacheRoot.listFiles()?.filter { it.isDirectory } ?: return
        if (dirs.size <= maxStyleDirs) return

        val excessCount = dirs.size - maxStyleDirs
        dirs.sortedBy { it.lastModified() }
            .take(excessCount)
            .forEach { oldest ->
                runCatching { oldest.deleteRecursively() }
            }
    }

    private fun buildEntryFileName(app: InstalledApp): String {
        val hash = componentKeyHash(app.componentKey)
        return "${hash}_${app.versionCode}_${app.lastUpdateTime}.png"
    }

    private fun componentKeyHash(componentKey: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(componentKey.toByteArray(Charsets.UTF_8))
        return digest.take(8).joinToString("") { "%02x".format(it) }
    }
}
