package com.hypericon.studio.engine

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader

data class BitmapColorStats(
    val meanLuminance: Float,
    val meanSaturation: Float,
    val opaquePixelCount: Int
)

object ColorTransform {

    const val DARK_BG_TOP = 0xFF28282C.toInt()
    const val DARK_BG_BOTTOM = 0xFF161619.toInt()
    private const val DARK_TOP_HIGHLIGHT = 0x12FFFFFF // ~7% white subtle 1px glass edge

    private const val TINT_BASE_TOP = 0xFF1F1F22.toInt()
    private const val TINT_BASE_BOTTOM = 0xFF101012.toInt()

    private const val LIFTED_LIGHT_R = 242 // #F2F2F7
    private const val LIFTED_LIGHT_G = 242
    private const val LIFTED_LIGHT_B = 247

    fun drawUniformDarkBackground(canvas: Canvas, sizePx: Int) {
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f,
                0f,
                0f,
                sizePx.toFloat(),
                DARK_BG_TOP,
                DARK_BG_BOTTOM,
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(0f, 0f, sizePx.toFloat(), sizePx.toFloat(), bgPaint)

        // Subtle 1px top glass highlight
        val highlightPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = DARK_TOP_HIGHLIGHT
            strokeWidth = 1f
        }
        canvas.drawLine(0f, 0.5f, sizePx.toFloat(), 0.5f, highlightPaint)
    }

    /**
     * Preserves 100% of colorful pixels (saturation >= 0.15) untouched.
     * Lifts ONLY achromatic black / very dark gray pixels (saturation < 0.15 && value/lum < 0.24)
     * to crisp light silver (#F2F2F7) so dark logos remain clearly legible on dark graphite.
     */
    fun liftDarkAchromaticPixels(source: Bitmap): Bitmap {
        val w = source.width
        val h = source.height
        val pixels = IntArray(w * h)
        source.getPixels(pixels, 0, w, 0, 0, w, h)

        val hsv = FloatArray(3)
        for (i in pixels.indices) {
            val px = pixels[i]
            val a = Color.alpha(px)
            if (a < 16) continue

            val r = Color.red(px)
            val g = Color.green(px)
            val b = Color.blue(px)
            Color.colorToHSV(px, hsv)
            val sat = hsv[1]
            val value = hsv[2]
            val lum = (0.2126f * r + 0.7152f * g + 0.0722f * b) / 255f

            if (sat < 0.15f && (value < 0.24f || lum < 0.24f)) {
                pixels[i] = Color.argb(a, LIFTED_LIGHT_R, LIFTED_LIGHT_G, LIFTED_LIGHT_B)
            }
        }

        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        out.setPixels(pixels, 0, w, 0, 0, w, h)
        return out
    }

    /**
     * Applies gentle ~86% dark-mode brightness balancing + subtle edge depth to full-bleed
     * multi-color/photographic icons without shifting hue or adding any black border.
     */
    fun applyGentleFullBleedDarkBalance(source: Bitmap, sizePx: Int): Bitmap {
        val output = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)

        val balanceMatrix = ColorMatrix(
            floatArrayOf(
                0.86f, 0f, 0f, 0f, 0f,
                0f, 0.86f, 0f, 0f, 0f,
                0f, 0f, 0.86f, 0f, 0f,
                0f, 0f, 0f, 1f, 0f
            )
        )
        val bitmapPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
            colorFilter = ColorMatrixColorFilter(balanceMatrix)
        }
        val dst = android.graphics.Rect(0, 0, sizePx, sizePx)
        canvas.drawBitmap(source, null, dst, bitmapPaint)

        // Very subtle edge depth vignette
        val vignettePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(
                sizePx / 2f,
                sizePx / 2f,
                sizePx * 0.72f,
                intArrayOf(Color.TRANSPARENT, Color.argb(24, 0, 0, 0)),
                floatArrayOf(0.65f, 1.0f),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(0f, 0f, sizePx.toFloat(), sizePx.toFloat(), vignettePaint)

        // Subtle 1px top glass highlight for visual consistency
        val highlightPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = DARK_TOP_HIGHLIGHT
            strokeWidth = 1f
        }
        canvas.drawLine(0f, 0.5f, sizePx.toFloat(), 0.5f, highlightPaint)

        return output
    }

    fun analyzeBitmap(bitmap: Bitmap): BitmapColorStats {
        val width = bitmap.width
        val height = bitmap.height
        if (width <= 0 || height <= 0) {
            return BitmapColorStats(0.5f, 0f, 0)
        }

        val step = maxOf(1, minOf(width, height) / 32)
        val hsv = FloatArray(3)
        var lumSum = 0.0
        var satSum = 0.0
        var count = 0

        var y = 0
        while (y < height) {
            var x = 0
            while (x < width) {
                val pixel = bitmap.getPixel(x, y)
                val alpha = Color.alpha(pixel)
                if (alpha >= 32) {
                    val r = Color.red(pixel) / 255f
                    val g = Color.green(pixel) / 255f
                    val b = Color.blue(pixel) / 255f
                    val lum = 0.2126f * r + 0.7152f * g + 0.0722f * b
                    Color.colorToHSV(pixel, hsv)
                    lumSum += lum
                    satSum += hsv[1]
                    count++
                }
                x += step
            }
            y += step
        }

        if (count == 0) {
            return BitmapColorStats(0.5f, 0f, 0)
        }

        return BitmapColorStats(
            meanLuminance = (lumSum / count).toFloat().coerceIn(0f, 1f),
            meanSaturation = (satSum / count).toFloat().coerceIn(0f, 1f),
            opaquePixelCount = count
        )
    }

    /**
     * Maps a monochrome or grayscale-converted foreground into the user-selected
     * iOS tint hue and intensity. (TINTED mode — untouched)
     */
    fun createTintedColorMatrix(
        tintHue: Float,
        tintIntensity: Float,
        isMonochromeSource: Boolean
    ): ColorMatrix {
        val hue = ((tintHue % 360f) + 360f) % 360f
        val intensity = tintIntensity.coerceIn(0.15f, 1.0f)

        val tintColor = Color.HSVToColor(floatArrayOf(hue, 0.25f + 0.70f * intensity, 1.0f))
        val tr = Color.red(tintColor) / 255f
        val tg = Color.green(tintColor) / 255f
        val tb = Color.blue(tintColor) / 255f

        return if (isMonochromeSource) {
            ColorMatrix(
                floatArrayOf(
                    0f, 0f, 0f, 0f, tr * 255f,
                    0f, 0f, 0f, 0f, tg * 255f,
                    0f, 0f, 0f, 0f, tb * 255f,
                    0f, 0f, 0f, 1f, 0f
                )
            )
        } else {
            val scale = 0.72f
            val lift = 0.28f
            val lr = 0.2126f
            val lg = 0.7152f
            val lb = 0.0722f

            ColorMatrix(
                floatArrayOf(
                    lr * tr * scale, lg * tr * scale, lb * tr * scale, 0f, tr * lift * 255f,
                    lr * tg * scale, lg * tg * scale, lb * tg * scale, 0f, tg * lift * 255f,
                    lr * tb * scale, lg * tb * scale, lb * tb * scale, 0f, tb * lift * 255f,
                    0f, 0f, 0f, 1f, 0f
                )
            )
        }
    }

    fun createTintedBackgroundColors(tintHue: Float, tintIntensity: Float): Pair<Int, Int> {
        val hue = ((tintHue % 360f) + 360f) % 360f
        val intensity = tintIntensity.coerceIn(0.15f, 1.0f)
        val tintRgb = Color.HSVToColor(floatArrayOf(hue, 0.85f, 0.90f))

        val topBlend = 0.08f + 0.10f * intensity
        val bottomBlend = 0.05f + 0.07f * intensity

        return blendColors(TINT_BASE_TOP, tintRgb, topBlend) to
            blendColors(TINT_BASE_BOTTOM, tintRgb, bottomBlend)
    }

    fun blendColors(base: Int, overlay: Int, ratio: Float): Int {
        val r = ratio.coerceIn(0f, 1f)
        val inv = 1f - r
        val red = (Color.red(base) * inv + Color.red(overlay) * r).toInt().coerceIn(0, 255)
        val green = (Color.green(base) * inv + Color.green(overlay) * r).toInt().coerceIn(0, 255)
        val blue = (Color.blue(base) * inv + Color.blue(overlay) * r).toInt().coerceIn(0, 255)
        return Color.argb(255, red, green, blue)
    }
}
