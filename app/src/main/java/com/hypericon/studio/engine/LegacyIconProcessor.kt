package com.hypericon.studio.engine

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrixColorFilter
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import kotlin.math.roundToInt
import kotlin.math.sqrt

object LegacyIconProcessor {

    private const val OPTICAL_FILL_RATIO = 0.64f
    private const val FLAT_BORDER_RATIO_THRESHOLD = 0.70f
    private const val BORDER_MATCH_TOLERANCE = 34f
    private const val FEATHER_TOLERANCE = 58f

    private sealed interface BorderAnalysis {
        data object TransparentBorder : BorderAnalysis
        data class FlatSolidBorder(val borderColor: Int) : BorderAnalysis
        data object FullBleedMultiColor : BorderAnalysis
    }

    /**
     * Detects whether a legacy icon has a bright/white outer frame along its perimeter.
     * Kept intact for TINTED mode.
     */
    fun hasLightEdges(bitmap: Bitmap): Boolean {
        val w = bitmap.width
        val h = bitmap.height
        if (w < 8 || h < 8) return false

        val marginX = maxOf(1, (w * 0.12f).toInt())
        val marginY = maxOf(1, (h * 0.12f).toInt())
        var lightCount = 0
        var opaqueCount = 0

        fun sample(x: Int, y: Int) {
            val px = bitmap.getPixel(x, y)
            if (Color.alpha(px) >= 180) {
                opaqueCount++
                val lum = (0.2126f * Color.red(px) + 0.7152f * Color.green(px) + 0.0722f * Color.blue(px)) / 255f
                if (lum >= 0.78f) lightCount++
            }
        }

        val stepX = maxOf(1, w / 24)
        val stepY = maxOf(1, h / 24)

        var x = 0
        while (x < w) {
            sample(x, marginY)
            sample(x, h - 1 - marginY)
            x += stepX
        }
        var y = 0
        while (y < h) {
            sample(marginX, y)
            sample(w - 1 - marginX, y)
            y += stepY
        }

        if (opaqueCount < 8) return false
        return lightCount.toFloat() / opaqueCount.toFloat() >= 0.55f
    }

    /**
     * DARK mode legacy icon processor:
     * - Transparent border: centers glyph at ~64% optical fill over uniform dark graphite.
     * - Route A (Flat solid background >= 70% border match): 4-edge BFS flood-fill + 1px AA feather,
     *   tight bbox optical centering (~64% fill) over uniform dark graphite, preserving brand colors.
     * - Route B (Full-bleed / multi-color / gradient): full-bleed 0..sizePx with gentle ~86% dark balance,
     *   NO shrinking and NO black border.
     */
    fun processDarkLegacy(source: Bitmap, sizePx: Int): Bitmap {
        return when (val analysis = analyzeBorder(source)) {
            BorderAnalysis.TransparentBorder -> {
                renderGlyphCenteredOnDark(source, sizePx)
            }

            is BorderAnalysis.FlatSolidBorder -> {
                val extracted = floodFillRemoveBorder(source, analysis.borderColor)
                try {
                    val bbox = findOpaqueBoundingBox(extracted)
                    if (bbox == null || bbox.width() < 4 || bbox.height() < 4) {
                        // Solid single-color icon with no distinct inner glyph -> Route B full-bleed
                        ColorTransform.applyGentleFullBleedDarkBalance(source, sizePx)
                    } else {
                        renderGlyphCenteredOnDark(extracted, sizePx, precomputedBbox = bbox)
                    }
                } finally {
                    extracted.recycle()
                }
            }

            BorderAnalysis.FullBleedMultiColor -> {
                ColorTransform.applyGentleFullBleedDarkBalance(source, sizePx)
            }
        }
    }

    /**
     * TINTED mode legacy processor — kept strictly untouched.
     */
    fun processTintedLegacy(
        source: Bitmap,
        sizePx: Int,
        tintHue: Float,
        tintIntensity: Float
    ): Bitmap {
        val output = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)
        val (bgTop, bgBottom) = ColorTransform.createTintedBackgroundColors(tintHue, tintIntensity)
        drawGradientBackground(canvas, sizePx, bgTop, bgBottom)

        val lightEdges = hasLightEdges(source)
        val prepared = if (lightEdges) stripNearWhiteBackground(source) else source

        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
            colorFilter = ColorMatrixColorFilter(
                ColorTransform.createTintedColorMatrix(
                    tintHue = tintHue,
                    tintIntensity = tintIntensity,
                    isMonochromeSource = false
                )
            )
        }

        val padding = if (lightEdges) (sizePx * 0.08f).toInt() else (sizePx * 0.12f).toInt()
        val dst = Rect(padding, padding, sizePx - padding, sizePx - padding)
        canvas.drawBitmap(prepared, null, dst, paint)

        if (prepared !== source) {
            prepared.recycle()
        }
        return output
    }

    private fun analyzeBorder(bitmap: Bitmap): BorderAnalysis {
        val w = bitmap.width
        val h = bitmap.height
        if (w < 8 || h < 8) return BorderAnalysis.FullBleedMultiColor

        val insetX = maxOf(1, (w * 0.03f).toInt())
        val insetY = maxOf(1, (h * 0.03f).toInt())
        val opaqueSamples = ArrayList<Int>(128)
        var totalSamples = 0
        var transparentCount = 0

        fun collect(x: Int, y: Int) {
            totalSamples++
            val px = bitmap.getPixel(x, y)
            if (Color.alpha(px) < 32) {
                transparentCount++
            } else {
                opaqueSamples.add(px)
            }
        }

        val stepX = maxOf(1, w / 32)
        val stepY = maxOf(1, h / 32)
        var x = insetX
        while (x < w - insetX) {
            collect(x, insetY)
            collect(x, h - 1 - insetY)
            x += stepX
        }
        var y = insetY
        while (y < h - insetY) {
            collect(insetX, y)
            collect(w - 1 - insetX, y)
            y += stepY
        }

        if (totalSamples == 0) return BorderAnalysis.FullBleedMultiColor
        if (transparentCount.toFloat() / totalSamples.toFloat() >= FLAT_BORDER_RATIO_THRESHOLD) {
            return BorderAnalysis.TransparentBorder
        }
        if (opaqueSamples.isEmpty()) return BorderAnalysis.TransparentBorder

        // Quantize border colors to 5-bit buckets to find the dominant border color
        val bucketCounts = HashMap<Int, Int>()
        val bucketSamples = HashMap<Int, MutableList<Int>>()
        for (px in opaqueSamples) {
            val key = ((Color.red(px) shr 3) shl 10) or
                ((Color.green(px) shr 3) shl 5) or
                (Color.blue(px) shr 3)
            bucketCounts[key] = (bucketCounts[key] ?: 0) + 1
            bucketSamples.getOrPut(key) { mutableListOf() }.add(px)
        }

        val dominantKey = bucketCounts.maxByOrNull { it.value }?.key
            ?: return BorderAnalysis.FullBleedMultiColor
        val dominantList = bucketSamples[dominantKey].orEmpty()
        if (dominantList.isEmpty()) return BorderAnalysis.FullBleedMultiColor

        var rSum = 0
        var gSum = 0
        var bSum = 0
        for (px in dominantList) {
            rSum += Color.red(px)
            gSum += Color.green(px)
            bSum += Color.blue(px)
        }
        val refColor = Color.rgb(
            rSum / dominantList.size,
            gSum / dominantList.size,
            bSum / dominantList.size
        )

        val matched = opaqueSamples.count { colorDistance(it, refColor) <= BORDER_MATCH_TOLERANCE }
        val matchRatio = matched.toFloat() / opaqueSamples.size.toFloat()

        return if (matchRatio >= FLAT_BORDER_RATIO_THRESHOLD) {
            BorderAnalysis.FlatSolidBorder(refColor)
        } else {
            BorderAnalysis.FullBleedMultiColor
        }
    }

    private fun floodFillRemoveBorder(source: Bitmap, borderColor: Int): Bitmap {
        val w = source.width
        val h = source.height
        val pixels = IntArray(w * h)
        source.getPixels(pixels, 0, w, 0, 0, w, h)

        val visited = BooleanArray(w * h)
        val removed = BooleanArray(w * h)
        val queue = IntArray(w * h)
        var head = 0
        var tail = 0

        fun tryEnqueue(x: Int, y: Int) {
            val idx = y * w + x
            if (visited[idx]) return
            val px = pixels[idx]
            val a = Color.alpha(px)
            if (a < 24 || colorDistance(px, borderColor) <= BORDER_MATCH_TOLERANCE) {
                visited[idx] = true
                removed[idx] = true
                queue[tail++] = idx
            }
        }

        // Seed from all 4 outer edges
        for (x in 0 until w) {
            tryEnqueue(x, 0)
            tryEnqueue(x, h - 1)
        }
        for (y in 0 until h) {
            tryEnqueue(0, y)
            tryEnqueue(w - 1, y)
        }

        while (head < tail) {
            val idx = queue[head++]
            val cx = idx % w
            val cy = idx / w
            if (cx > 0) tryEnqueue(cx - 1, cy)
            if (cx < w - 1) tryEnqueue(cx + 1, cy)
            if (cy > 0) tryEnqueue(cx, cy - 1)
            if (cy < h - 1) tryEnqueue(cx, cy + 1)
        }

        // Clear removed pixels and apply 1px soft AA feather on immediate neighbors
        for (y in 0 until h) {
            val rowOffset = y * w
            for (x in 0 until w) {
                val idx = rowOffset + x
                if (removed[idx]) {
                    pixels[idx] = Color.TRANSPARENT
                } else {
                    val touchesRemoved = (x > 0 && removed[idx - 1]) ||
                        (x < w - 1 && removed[idx + 1]) ||
                        (y > 0 && removed[idx - w]) ||
                        (y < h - 1 && removed[idx + w])
                    if (touchesRemoved) {
                        val px = pixels[idx]
                        val dist = colorDistance(px, borderColor)
                        if (dist < FEATHER_TOLERANCE) {
                            val factor = ((dist - BORDER_MATCH_TOLERANCE) /
                                (FEATHER_TOLERANCE - BORDER_MATCH_TOLERANCE)).coerceIn(0f, 1f)
                            val newAlpha = (Color.alpha(px) * factor).roundToInt().coerceIn(0, 255)
                            pixels[idx] = Color.argb(newAlpha, Color.red(px), Color.green(px), Color.blue(px))
                        }
                    }
                }
            }
        }

        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        out.setPixels(pixels, 0, w, 0, 0, w, h)
        return out
    }

    private fun renderGlyphCenteredOnDark(
        glyphSource: Bitmap,
        sizePx: Int,
        precomputedBbox: Rect? = null
    ): Bitmap {
        val bbox = precomputedBbox ?: findOpaqueBoundingBox(glyphSource)
        if (bbox == null || bbox.width() <= 0 || bbox.height() <= 0) {
            return ColorTransform.applyGentleFullBleedDarkBalance(glyphSource, sizePx)
        }

        val lifted = ColorTransform.liftDarkAchromaticPixels(glyphSource)
        try {
            val output = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(output)
            ColorTransform.drawUniformDarkBackground(canvas, sizePx)

            val targetMax = sizePx * OPTICAL_FILL_RATIO
            val scale = minOf(
                targetMax / bbox.width().toFloat(),
                targetMax / bbox.height().toFloat()
            )
            val dstW = bbox.width() * scale
            val dstH = bbox.height() * scale
            val left = (sizePx - dstW) / 2f
            val top = (sizePx - dstH) / 2f
            val dstRect = RectF(left, top, left + dstW, top + dstH)

            val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
            canvas.drawBitmap(lifted, bbox, dstRect, paint)
            return output
        } finally {
            lifted.recycle()
        }
    }

    private fun findOpaqueBoundingBox(bitmap: Bitmap): Rect? {
        val w = bitmap.width
        val h = bitmap.height
        val pixels = IntArray(w * h)
        bitmap.getPixels(pixels, 0, w, 0, 0, w, h)

        var minX = w
        var minY = h
        var maxX = -1
        var maxY = -1

        for (y in 0 until h) {
            val rowOffset = y * w
            for (x in 0 until w) {
                if (Color.alpha(pixels[rowOffset + x]) > 20) {
                    if (x < minX) minX = x
                    if (x > maxX) maxX = x
                    if (y < minY) minY = y
                    if (y > maxY) maxY = y
                }
            }
        }

        if (maxX < minX || maxY < minY) return null
        return Rect(minX, minY, maxX + 1, maxY + 1)
    }

    private fun colorDistance(c1: Int, c2: Int): Float {
        val dr = (Color.red(c1) - Color.red(c2)).toFloat()
        val dg = (Color.green(c1) - Color.green(c2)).toFloat()
        val db = (Color.blue(c1) - Color.blue(c2)).toFloat()
        return sqrt(dr * dr + dg * dg + db * db)
    }

    private fun stripNearWhiteBackground(source: Bitmap): Bitmap {
        val w = source.width
        val h = source.height
        val pixels = IntArray(w * h)
        source.getPixels(pixels, 0, w, 0, 0, w, h)

        for (i in pixels.indices) {
            val px = pixels[i]
            val a = Color.alpha(px)
            if (a == 0) continue
            val r = Color.red(px)
            val g = Color.green(px)
            val b = Color.blue(px)
            val maxC = maxOf(r, maxOf(g, b))
            val minC = minOf(r, minOf(g, b))
            val chroma = maxC - minC
            val lum = (0.2126f * r + 0.7152f * g + 0.0722f * b) / 255f

            if (chroma < 26 && lum > 0.86f) {
                val fade = ((0.96f - lum) / 0.10f).coerceIn(0f, 1f)
                val newAlpha = (a * fade).toInt()
                pixels[i] = Color.argb(newAlpha, r, g, b)
            }
        }

        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        out.setPixels(pixels, 0, w, 0, 0, w, h)
        return out
    }

    private fun drawGradientBackground(canvas: Canvas, sizePx: Int, topColor: Int, bottomColor: Int) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f,
                0f,
                0f,
                sizePx.toFloat(),
                topColor,
                bottomColor,
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(0f, 0f, sizePx.toFloat(), sizePx.toFloat(), paint)
    }
}
