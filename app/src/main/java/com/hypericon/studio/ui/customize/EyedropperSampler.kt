package com.hypericon.studio.ui.customize

import android.graphics.Bitmap
import android.graphics.Color
import kotlin.math.max
import kotlin.math.roundToInt

data class EyedropperSample(
    val argb: Int,
    val tintHue: Float,
    val tintIntensity: Float,
    val bitmapX: Int,
    val bitmapY: Int
)

object EyedropperSampler {

    fun mapCropCoordinates(
        touchX: Float,
        touchY: Float,
        viewWidth: Float,
        viewHeight: Float,
        bitmapWidth: Int,
        bitmapHeight: Int
    ): Pair<Int, Int> {
        if (viewWidth <= 0f || viewHeight <= 0f || bitmapWidth <= 0 || bitmapHeight <= 0) {
            return 0 to 0
        }

        val scale = max(viewWidth / bitmapWidth.toFloat(), viewHeight / bitmapHeight.toFloat())
        val scaledWidth = bitmapWidth * scale
        val scaledHeight = bitmapHeight * scale
        val offsetX = (viewWidth - scaledWidth) / 2f
        val offsetY = (viewHeight - scaledHeight) / 2f

        val bx = ((touchX - offsetX) / scale).roundToInt().coerceIn(0, bitmapWidth - 1)
        val by = ((touchY - offsetY) / scale).roundToInt().coerceIn(0, bitmapHeight - 1)
        return bx to by
    }

    fun rgbToTintParams(argb: Int): Pair<Float, Float> {
        val hsv = FloatArray(3)
        Color.colorToHSV(argb, hsv)
        val hue = hsv[0].coerceIn(0f, 360f)
        val intensity = hsv[1].coerceIn(0.15f, 1.0f)
        return hue to intensity
    }

    fun sampleAt(
        bitmap: Bitmap,
        touchX: Float,
        touchY: Float,
        viewWidth: Float,
        viewHeight: Float
    ): EyedropperSample {
        if (bitmap.isRecycled || bitmap.width <= 0 || bitmap.height <= 0) {
            return EyedropperSample(
                argb = 0xFF0A84FF.toInt(),
                tintHue = 210f,
                tintIntensity = 0.75f,
                bitmapX = 0,
                bitmapY = 0
            )
        }

        val (cx, cy) = mapCropCoordinates(
            touchX = touchX,
            touchY = touchY,
            viewWidth = viewWidth,
            viewHeight = viewHeight,
            bitmapWidth = bitmap.width,
            bitmapHeight = bitmap.height
        )

        var rSum = 0
        var gSum = 0
        var bSum = 0
        var count = 0

        for (dy in -1..1) {
            val y = (cy + dy).coerceIn(0, bitmap.height - 1)
            for (dx in -1..1) {
                val x = (cx + dx).coerceIn(0, bitmap.width - 1)
                val px = bitmap.getPixel(x, y)
                rSum += Color.red(px)
                gSum += Color.green(px)
                bSum += Color.blue(px)
                count++
            }
        }

        val avgArgb = Color.argb(
            255,
            (rSum / count).coerceIn(0, 255),
            (gSum / count).coerceIn(0, 255),
            (bSum / count).coerceIn(0, 255)
        )
        val (hue, intensity) = rgbToTintParams(avgArgb)

        return EyedropperSample(
            argb = avgArgb,
            tintHue = hue,
            tintIntensity = intensity,
            bitmapX = cx,
            bitmapY = cy
        )
    }
}
