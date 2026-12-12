package com.hypericon.studio.ui.customize

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class EyedropperSamplerTest {

    @Test
    fun mapCropCoordinates_wideBitmapOnPortraitView_cropsHorizontallyAndClampsBounds() {
        // 400x200 bitmap displayed inside 100x200 portrait view -> scale = 1.0, offsetX = -150
        val (centerX, centerY) = EyedropperSampler.mapCropCoordinates(
            touchX = 50f,
            touchY = 100f,
            viewWidth = 100f,
            viewHeight = 200f,
            bitmapWidth = 400,
            bitmapHeight = 200
        )
        assertEquals(200, centerX)
        assertEquals(100, centerY)

        // Left edge of view (x=0) maps to bitmap x=150
        val (leftX, _) = EyedropperSampler.mapCropCoordinates(
            touchX = 0f,
            touchY = 0f,
            viewWidth = 100f,
            viewHeight = 200f,
            bitmapWidth = 400,
            bitmapHeight = 200
        )
        assertEquals(150, leftX)

        // Extreme out-of-bounds coordinates clamp safely within [0, width-1] / [0, height-1]
        val (minX, minY) = EyedropperSampler.mapCropCoordinates(
            touchX = -5000f,
            touchY = -5000f,
            viewWidth = 100f,
            viewHeight = 200f,
            bitmapWidth = 400,
            bitmapHeight = 200
        )
        assertEquals(0, minX)
        assertEquals(0, minY)

        val (maxX, maxY) = EyedropperSampler.mapCropCoordinates(
            touchX = 5000f,
            touchY = 5000f,
            viewWidth = 100f,
            viewHeight = 200f,
            bitmapWidth = 400,
            bitmapHeight = 200
        )
        assertEquals(399, maxX)
        assertEquals(199, maxY)
    }

    @Test
    fun rgbToTintParams_extractsAccurateHueAndClampedIntensity() {
        val (redHue, redIntensity) = EyedropperSampler.rgbToTintParams(Color.RED)
        assertEquals(0f, redHue, 1f)
        assertEquals(1.0f, redIntensity, 0.01f)

        val (greenHue, greenIntensity) = EyedropperSampler.rgbToTintParams(Color.GREEN)
        assertEquals(120f, greenHue, 1f)
        assertEquals(1.0f, greenIntensity, 0.01f)

        val (blueHue, blueIntensity) = EyedropperSampler.rgbToTintParams(Color.BLUE)
        assertEquals(240f, blueHue, 1f)
        assertEquals(1.0f, blueIntensity, 0.01f)

        // Pure gray has 0 saturation -> clamped to 0.15 minimum intensity
        val (_, grayIntensity) = EyedropperSampler.rgbToTintParams(Color.GRAY)
        assertEquals(0.15f, grayIntensity, 0.001f)
    }

    @Test
    fun sampleAt_twoToneBitmap_samplesExpectedRegionSafely() {
        val bmp = Bitmap.createBitmap(100, 100, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        canvas.drawRect(0f, 0f, 50f, 100f, Paint().apply { color = Color.RED })
        canvas.drawRect(50f, 0f, 100f, 100f, Paint().apply { color = Color.BLUE })

        val leftSample = EyedropperSampler.sampleAt(
            bitmap = bmp,
            touchX = 20f,
            touchY = 50f,
            viewWidth = 100f,
            viewHeight = 100f
        )
        assertTrue(leftSample.tintHue < 5f || leftSample.tintHue > 355f)
        assertEquals(1.0f, leftSample.tintIntensity, 0.02f)

        val rightSample = EyedropperSampler.sampleAt(
            bitmap = bmp,
            touchX = 80f,
            touchY = 50f,
            viewWidth = 100f,
            viewHeight = 100f
        )
        assertEquals(240f, rightSample.tintHue, 2f)
        assertEquals(1.0f, rightSample.tintIntensity, 0.02f)

        // Out-of-bounds touch must not crash
        val oobSample = EyedropperSampler.sampleAt(
            bitmap = bmp,
            touchX = 999f,
            touchY = -999f,
            viewWidth = 100f,
            viewHeight = 100f
        )
        assertEquals(99, oobSample.bitmapX)
        assertEquals(0, oobSample.bitmapY)

        bmp.recycle()
    }
}
