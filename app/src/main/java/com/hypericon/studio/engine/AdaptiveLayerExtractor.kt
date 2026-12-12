package com.hypericon.studio.engine

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.Drawable

data class ExtractedLayers(
    val isAdaptive: Boolean,
    val background: Drawable?,
    val foreground: Drawable?,
    val monochrome: Drawable?
)

object AdaptiveLayerExtractor {

    fun extract(drawable: Drawable): ExtractedLayers {
        return if (drawable is AdaptiveIconDrawable) {
            ExtractedLayers(
                isAdaptive = true,
                background = drawable.background,
                foreground = drawable.foreground,
                monochrome = drawable.monochrome
            )
        } else {
            ExtractedLayers(
                isAdaptive = false,
                background = null,
                foreground = drawable,
                monochrome = null
            )
        }
    }

    /**
     * Renders an adaptive foreground/monochrome layer using Android's standard
     * 108dp layer -> 72dp viewport mapping (25% bleed on each side: -25%..125%).
     */
    fun rasterizeAdaptiveLayer(drawable: Drawable, sizePx: Int): Bitmap {
        val bitmap = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val bleed = (sizePx * 0.25f).toInt()
        val copy = drawable.constantState?.newDrawable()?.mutate() ?: drawable
        copy.setBounds(-bleed, -bleed, sizePx + bleed, sizePx + bleed)
        copy.draw(canvas)
        return bitmap
    }

    /**
     * Detects when an adaptive foreground layer itself covers the entire square
     * with opaque pixels (full-bleed foreground).
     */
    fun isOpaqueFullBleed(bitmap: Bitmap): Boolean {
        val w = bitmap.width
        val h = bitmap.height
        if (w < 8 || h < 8) return false

        var total = 0
        var opaque = 0
        val stepX = maxOf(1, w / 24)
        val stepY = maxOf(1, h / 24)

        var x = 0
        while (x < w) {
            if (Color.alpha(bitmap.getPixel(x, 1)) >= 220) opaque++
            if (Color.alpha(bitmap.getPixel(x, h - 2)) >= 220) opaque++
            total += 2
            x += stepX
        }
        var y = 0
        while (y < h) {
            if (Color.alpha(bitmap.getPixel(1, y)) >= 220) opaque++
            if (Color.alpha(bitmap.getPixel(w - 2, y)) >= 220) opaque++
            total += 2
            y += stepY
        }

        return total > 0 && opaque.toFloat() / total.toFloat() >= 0.92f
    }

    fun rasterizeDrawable(drawable: Drawable, sizePx: Int, paddingPx: Int = 0): Bitmap {
        val bitmap = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val copy = drawable.constantState?.newDrawable()?.mutate() ?: drawable
        copy.setBounds(paddingPx, paddingPx, sizePx - paddingPx, sizePx - paddingPx)
        copy.draw(canvas)
        return bitmap
    }
}
