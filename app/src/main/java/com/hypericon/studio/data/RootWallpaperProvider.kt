package com.hypericon.studio.data

import android.app.WallpaperManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import androidx.palette.graphics.Palette
import com.hypericon.studio.model.PaletteColor
import com.hypericon.studio.root.RootCommandExecutor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.abs

data class WallpaperData(
    val previewBitmap: Bitmap?,
    val paletteColors: List<PaletteColor>,
    val sourceDescription: String
)

class RootWallpaperProvider(
    private val context: Context,
    private val rootShell: RootCommandExecutor
) {

    companion object {
        private const val MAX_PREVIEW_DIM = 720
        private val WALLPAPER_CANDIDATES = listOf(
            "/data/user_de/0/com.miui.aod/files/templates/current/wallpaper_home",
            "/data/system/users/0/wallpaper",
            "/data/system/users/0/wallpaper_orig"
        )

        val DEFAULT_IOS_PALETTE: List<PaletteColor> = listOf(
            PaletteColor(0xFF0A84FF.toInt(), 210f, "Mavi"),
            PaletteColor(0xFF5E5CE6.toInt(), 241f, "Çivit"),
            PaletteColor(0xFFBF5AF2.toInt(), 280f, "Mor"),
            PaletteColor(0xFFFF375F.toInt(), 348f, "Mercan"),
            PaletteColor(0xFFFF9F0A.toInt(), 36f, "Kehribar"),
            PaletteColor(0xFF30D158.toInt(), 135f, "Zümrüt")
        )
    }

    suspend fun loadWallpaperData(): WallpaperData = withContext(Dispatchers.IO) {
        val systemColors = extractFromWallpaperManager()
        val (bitmap, bitmapSource) = loadWallpaperBitmapViaRoot()

        val paletteFromBitmap = bitmap?.let { extractPaletteFromBitmap(it) }.orEmpty()
        val mergedColors = mergeDistinctColors(paletteFromBitmap + systemColors)

        val finalColors = when {
            mergedColors.size >= 4 -> mergedColors.take(6)
            mergedColors.isNotEmpty() -> (mergedColors + DEFAULT_IOS_PALETTE)
                .distinctBy { (it.hue / 24f).toInt() }
                .take(6)
            else -> DEFAULT_IOS_PALETTE
        }

        val sourceDesc = when {
            bitmap != null -> "Root ($bitmapSource)"
            systemColors.isNotEmpty() -> "WallpaperManager"
            else -> "Varsayılan iOS Paleti"
        }

        WallpaperData(
            previewBitmap = bitmap,
            paletteColors = finalColors,
            sourceDescription = sourceDesc
        )
    }

    private fun extractFromWallpaperManager(): List<PaletteColor> {
        return runCatching {
            val wm = WallpaperManager.getInstance(context)
            val colors = wm.getWallpaperColors(WallpaperManager.FLAG_SYSTEM) ?: return emptyList()
            val raw = listOfNotNull(
                colors.primaryColor?.toArgb(),
                colors.secondaryColor?.toArgb(),
                colors.tertiaryColor?.toArgb()
            )
            raw.mapIndexed { idx, argb ->
                PaletteColor(
                    argb = argb,
                    hue = extractHue(argb),
                    label = "Sistem ${idx + 1}"
                )
            }
        }.getOrDefault(emptyList())
    }

    private suspend fun loadWallpaperBitmapViaRoot(): Pair<Bitmap?, String> {
        val tempFile = File(context.cacheDir, "wallpaper_preview.tmp")
        try {
            for (candidate in WALLPAPER_CANDIDATES) {
                val exists = rootShell.exec("[ -f '$candidate' ] && echo EXISTS").out
                    .any { it.trim() == "EXISTS" }
                if (!exists) continue

                val copied = rootShell.exec(
                    "cp '$candidate' '${tempFile.absolutePath}' && chmod 644 '${tempFile.absolutePath}'"
                )
                if (copied.isSuccess && tempFile.exists() && tempFile.length() > 0L) {
                    val decoded = decodeSampledBitmap(tempFile, MAX_PREVIEW_DIM)
                    if (decoded != null) {
                        return decoded to candidate
                    }
                }
            }
        } finally {
            runCatching { if (tempFile.exists()) tempFile.delete() }
        }
        return null to "Okunamadı"
    }

    private fun decodeSampledBitmap(file: File, maxDim: Int): Bitmap? {
        return runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.absolutePath, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

            var sampleSize = 1
            while (bounds.outWidth / sampleSize > maxDim || bounds.outHeight / sampleSize > maxDim) {
                sampleSize *= 2
            }

            val decodeOpts = BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            BitmapFactory.decodeFile(file.absolutePath, decodeOpts)
        }.getOrNull()
    }

    private fun extractPaletteFromBitmap(bitmap: Bitmap): List<PaletteColor> {
        return runCatching {
            val palette = Palette.from(bitmap)
                .maximumColorCount(16)
                .generate()

            val orderedSwatches = listOfNotNull(
                palette.vibrantSwatch?.let { it to "Canlı" },
                palette.lightVibrantSwatch?.let { it to "Açık Canlı" },
                palette.darkVibrantSwatch?.let { it to "Koyu Canlı" },
                palette.mutedSwatch?.let { it to "Yumuşak" },
                palette.lightMutedSwatch?.let { it to "Pastel" },
                palette.dominantSwatch?.let { it to "Baskın" }
            )

            val swatches = if (orderedSwatches.size >= 4) {
                orderedSwatches
            } else {
                orderedSwatches + palette.swatches
                    .sortedByDescending { it.population }
                    .mapIndexed { idx, sw -> sw to "Ton ${idx + 1}" }
            }

            swatches.map { (swatch, label) ->
                PaletteColor(
                    argb = swatch.rgb,
                    hue = extractHue(swatch.rgb),
                    label = label
                )
            }
        }.getOrDefault(emptyList())
    }

    private fun mergeDistinctColors(colors: List<PaletteColor>): List<PaletteColor> {
        val result = mutableListOf<PaletteColor>()
        for (color in colors) {
            val tooClose = result.any { existing ->
                val diff = abs(existing.hue - color.hue)
                minOf(diff, 360f - diff) < 18f
            }
            if (!tooClose) {
                result.add(color)
            }
            if (result.size >= 6) break
        }
        return result
    }

    private fun extractHue(argb: Int): Float {
        val hsv = FloatArray(3)
        Color.colorToHSV(argb, hsv)
        return hsv[0]
    }
}
