package com.hypericon.studio.engine

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.ColorMatrixColorFilter
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.drawable.Drawable
import android.util.LruCache
import com.hypericon.studio.model.IconMode
import com.hypericon.studio.model.IconStyleConfig

class IconEngine(
    val iconSizePx: Int = 192,
    maxCacheKb: Int = ((Runtime.getRuntime().maxMemory() / 1024L) / 10L).toInt().coerceIn(8 * 1024, 32 * 1024)
) {

    private val bitmapCache = object : LruCache<String, Bitmap>(maxCacheKb) {
        override fun sizeOf(key: String, value: Bitmap): Int {
            return (value.allocationByteCount / 1024).coerceAtLeast(1)
        }
    }

    fun clearCache() {
        bitmapCache.evictAll()
    }

    fun getCached(componentKey: String, config: IconStyleConfig): Bitmap? {
        val key = buildCacheKey(componentKey, config)
        return bitmapCache.get(key)
    }

    fun renderIcon(
        componentKey: String,
        drawable: Drawable?,
        config: IconStyleConfig
    ): Bitmap {
        val cacheKey = buildCacheKey(componentKey, config)
        bitmapCache.get(cacheKey)?.let { cached ->
            if (!cached.isRecycled) return cached
        }

        if (drawable == null) {
            return createFallbackPlaceholder()
        }

        val rendered = runCatching {
            val raw = when (config.effectiveMode) {
                IconMode.DEFAULT -> renderDefault(drawable)
                IconMode.DARK -> renderDark(drawable)
                IconMode.TINTED -> renderTinted(drawable, config.tintHue, config.tintIntensity)
                IconMode.AUTO -> renderDefault(drawable)
            }
            applySquircleMask(raw)
        }.getOrElse {
            runCatching {
                applySquircleMask(AdaptiveLayerExtractor.rasterizeDrawable(drawable, iconSizePx))
            }.getOrElse {
                createFallbackPlaceholder()
            }
        }

        bitmapCache.put(cacheKey, rendered)
        return rendered
    }

    companion object {
        const val ENGINE_VERSION = 2
    }

    private fun buildCacheKey(componentKey: String, config: IconStyleConfig): String {
        return "v$ENGINE_VERSION|$componentKey|${config.cacheKeySuffix()}|$iconSizePx"
    }

    private fun renderDefault(drawable: Drawable): Bitmap {
        return AdaptiveLayerExtractor.rasterizeDrawable(drawable, iconSizePx)
    }

    private fun renderDark(drawable: Drawable): Bitmap {
        val layers = AdaptiveLayerExtractor.extract(drawable)
        if (!layers.isAdaptive || layers.foreground == null) {
            val legacy = AdaptiveLayerExtractor.rasterizeDrawable(drawable, iconSizePx)
            return try {
                LegacyIconProcessor.processDarkLegacy(legacy, iconSizePx)
            } finally {
                legacy.recycle()
            }
        }

        val fgBitmap = AdaptiveLayerExtractor.rasterizeAdaptiveLayer(layers.foreground, iconSizePx)
        return try {
            if (AdaptiveLayerExtractor.isOpaqueFullBleed(fgBitmap)) {
                LegacyIconProcessor.processDarkLegacy(fgBitmap, iconSizePx)
            } else {
                val output = Bitmap.createBitmap(iconSizePx, iconSizePx, Bitmap.Config.ARGB_8888)
                val canvas = Canvas(output)
                ColorTransform.drawUniformDarkBackground(canvas, iconSizePx)

                val liftedFg = ColorTransform.liftDarkAchromaticPixels(fgBitmap)
                try {
                    val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
                    canvas.drawBitmap(liftedFg, 0f, 0f, paint)
                } finally {
                    liftedFg.recycle()
                }
                output
            }
        } finally {
            fgBitmap.recycle()
        }
    }

    private fun renderTinted(drawable: Drawable, tintHue: Float, tintIntensity: Float): Bitmap {
        val layers = AdaptiveLayerExtractor.extract(drawable)
        if (!layers.isAdaptive || layers.foreground == null) {
            val legacy = AdaptiveLayerExtractor.rasterizeDrawable(drawable, iconSizePx)
            return try {
                LegacyIconProcessor.processTintedLegacy(legacy, iconSizePx, tintHue, tintIntensity)
            } finally {
                legacy.recycle()
            }
        }

        val output = Bitmap.createBitmap(iconSizePx, iconSizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)
        val (bgTop, bgBottom) = ColorTransform.createTintedBackgroundColors(tintHue, tintIntensity)
        drawVerticalGradient(canvas, bgTop, bgBottom)

        val useMonochrome = layers.monochrome != null
        val sourceLayer = layers.monochrome ?: layers.foreground
        val fgBitmap = AdaptiveLayerExtractor.rasterizeAdaptiveLayer(sourceLayer, iconSizePx)
        try {
            val matrix = ColorTransform.createTintedColorMatrix(
                tintHue = tintHue,
                tintIntensity = tintIntensity,
                isMonochromeSource = useMonochrome
            )
            val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
                colorFilter = ColorMatrixColorFilter(matrix)
            }
            canvas.drawBitmap(fgBitmap, 0f, 0f, paint)
        } finally {
            fgBitmap.recycle()
        }

        return output
    }

    private fun drawVerticalGradient(canvas: Canvas, topColor: Int, bottomColor: Int) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f,
                0f,
                0f,
                iconSizePx.toFloat(),
                topColor,
                bottomColor,
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(0f, 0f, iconSizePx.toFloat(), iconSizePx.toFloat(), paint)
    }

    private fun applySquircleMask(source: Bitmap): Bitmap {
        val masked = Bitmap.createBitmap(iconSizePx, iconSizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(masked)

        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
            shader = BitmapShader(source, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
        }
        val cornerRadius = iconSizePx * 0.225f
        val rect = RectF(0f, 0f, iconSizePx.toFloat(), iconSizePx.toFloat())
        canvas.drawRoundRect(rect, cornerRadius, cornerRadius, paint)

        if (source !== masked) {
            source.recycle()
        }
        return masked
    }

    private fun createFallbackPlaceholder(): Bitmap {
        val bitmap = Bitmap.createBitmap(iconSizePx, iconSizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        drawVerticalGradient(canvas, ColorTransform.DARK_BG_TOP, ColorTransform.DARK_BG_BOTTOM)
        return applySquircleMask(bitmap)
    }
}
