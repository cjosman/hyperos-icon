package com.hypericon.studio.engine

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import androidx.test.core.app.ApplicationProvider
import com.hypericon.studio.model.IconMode
import com.hypericon.studio.model.IconStyleConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class IconEngineTest {

    private class ThrowingDrawable : Drawable() {
        override fun draw(canvas: Canvas) {
            throw IllegalStateException("Corrupt vector drawable")
        }

        override fun setAlpha(alpha: Int) = Unit
        override fun setColorFilter(colorFilter: ColorFilter?) = Unit
        @Deprecated("Deprecated in Java")
        override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
    }

    private fun createCenteredCircleDrawable(color: Int, size: Int = 128): Drawable {
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color }
        canvas.drawCircle(size / 2f, size / 2f, size * 0.25f, paint)
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        return BitmapDrawable(ctx.resources, bmp)
    }

    @Test
    fun renderIcon_allModes_produceConfiguredArgb8888Bitmaps() {
        val engine = IconEngine(iconSizePx = 128)
        val adaptive = AdaptiveIconDrawable(
            ColorDrawable(Color.WHITE),
            createCenteredCircleDrawable(Color.BLUE)
        )

        val defaultBmp = engine.renderIcon("pkg.a/Main", adaptive, IconStyleConfig(mode = IconMode.DEFAULT))
        val darkBmp = engine.renderIcon("pkg.a/Main", adaptive, IconStyleConfig(mode = IconMode.DARK))
        val tintedBmp = engine.renderIcon(
            "pkg.a/Main",
            adaptive,
            IconStyleConfig(mode = IconMode.TINTED, tintHue = 140f, tintIntensity = 0.8f)
        )
        val autoDarkBmp = engine.renderIcon(
            "pkg.a/Main",
            adaptive,
            IconStyleConfig(mode = IconMode.AUTO, isSystemDark = true)
        )

        listOf(defaultBmp, darkBmp, tintedBmp, autoDarkBmp).forEach { bmp ->
            assertEquals(128, bmp.width)
            assertEquals(128, bmp.height)
            assertEquals(Bitmap.Config.ARGB_8888, bmp.config)
            assertEquals(0, Color.alpha(bmp.getPixel(0, 0)))
        }
    }

    @Test
    fun renderDark_colorfulForeground_preservesOriginalBrandColorExactly() {
        val engine = IconEngine(iconSizePx = 128)
        val brandColors = listOf(
            Color.rgb(20, 60, 190),   // Dark blue
            Color.rgb(220, 38, 38),   // Brand red
            Color.rgb(22, 163, 74)    // Brand green
        )

        for ((index, brandColor) in brandColors.withIndex()) {
            val adaptive = AdaptiveIconDrawable(
                ColorDrawable(Color.WHITE),
                createCenteredCircleDrawable(brandColor)
            )
            val result = engine.renderIcon("pkg.color$index/Main", adaptive, IconStyleConfig(mode = IconMode.DARK))
            val centerPixel = result.getPixel(64, 64)

            assertEquals("Red channel must be preserved", Color.red(brandColor), Color.red(centerPixel))
            assertEquals("Green channel must be preserved", Color.green(brandColor), Color.green(centerPixel))
            assertEquals("Blue channel must be preserved", Color.blue(brandColor), Color.blue(centerPixel))
        }
    }

    @Test
    fun renderDark_achromaticBlackForeground_liftsToCrispLightSilver() {
        val engine = IconEngine(iconSizePx = 128)
        val adaptive = AdaptiveIconDrawable(
            ColorDrawable(Color.WHITE),
            createCenteredCircleDrawable(Color.BLACK)
        )

        val result = engine.renderIcon("pkg.blacklogo/Main", adaptive, IconStyleConfig(mode = IconMode.DARK))
        val centerPixel = result.getPixel(64, 64)

        assertTrue("Lifted red channel should be light (>220)", Color.red(centerPixel) >= 220)
        assertTrue("Lifted green channel should be light (>220)", Color.green(centerPixel) >= 220)
        assertTrue("Lifted blue channel should be light (>220)", Color.blue(centerPixel) >= 220)
    }

    @Test
    fun renderDark_flatWhiteLegacyIcon_removesWhiteBgAndPlacesOnUniformDarkGraphite() {
        val src = Bitmap.createBitmap(128, 128, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(src)
        canvas.drawColor(Color.WHITE)
        val brandGreen = Color.rgb(34, 197, 94)
        canvas.drawCircle(64f, 64f, 34f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = brandGreen })

        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val engine = IconEngine(iconSizePx = 128)
        val result = engine.renderIcon(
            "pkg.legacywhite/Main",
            BitmapDrawable(ctx.resources, src),
            IconStyleConfig(mode = IconMode.DARK)
        )

        // Outer background inside squircle should be dark graphite, NOT white
        val bgPixel = result.getPixel(64, 10)
        assertTrue("White background must be replaced with dark graphite", Color.red(bgPixel) < 55)
        assertTrue("White background must be replaced with dark graphite", Color.green(bgPixel) < 55)
        assertTrue("White background must be replaced with dark graphite", Color.blue(bgPixel) < 60)

        // Center glyph should preserve brand green
        val centerPixel = result.getPixel(64, 64)
        assertEquals(Color.red(brandGreen), Color.red(centerPixel))
        assertEquals(Color.green(brandGreen), Color.green(centerPixel))
        assertEquals(Color.blue(brandGreen), Color.blue(centerPixel))

        src.recycle()
    }

    @Test
    fun renderDark_fullBleedMultiColorLegacyIcon_doesNotShrinkWithBlackBorder() {
        val src = Bitmap.createBitmap(128, 128, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(src)
        // 4 vibrant quadrants covering the entire icon edge-to-edge (no flat single-color border)
        canvas.drawRect(0f, 0f, 64f, 64f, Paint().apply { color = Color.rgb(255, 60, 60) })
        canvas.drawRect(64f, 0f, 128f, 64f, Paint().apply { color = Color.rgb(60, 140, 255) })
        canvas.drawRect(0f, 64f, 64f, 128f, Paint().apply { color = Color.rgb(60, 220, 100) })
        canvas.drawRect(64f, 64f, 128f, 128f, Paint().apply { color = Color.rgb(255, 200, 40) })

        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val engine = IconEngine(iconSizePx = 128)
        val result = engine.renderIcon(
            "pkg.fullbleed/Main",
            BitmapDrawable(ctx.resources, src),
            IconStyleConfig(mode = IconMode.DARK)
        )

        // Top-left edge pixel inside squircle (e.g. x=45, y=6) must still be vibrant red, NOT black/graphite
        val topLeftEdge = result.getPixel(45, 6)
        assertTrue("Top-left edge must keep red color (no black frame), got R=${Color.red(topLeftEdge)}", Color.red(topLeftEdge) > 150)
        assertTrue(Color.red(topLeftEdge) > Color.blue(topLeftEdge) + 80)

        // Bottom-right edge pixel inside squircle (e.g. x=85, y=121) must still be warm yellow, NOT black/graphite
        val bottomRightEdge = result.getPixel(85, 121)
        assertTrue("Bottom-right edge must keep yellow color (no black frame)", Color.red(bottomRightEdge) > 150 && Color.green(bottomRightEdge) > 120)

        src.recycle()
    }

    @Test
    fun renderIcon_corruptDrawableAndNull_fallbackSafelyWithoutThrowing() {
        val engine = IconEngine(iconSizePx = 96)

        val fromThrowing = engine.renderIcon(
            "pkg.broken/Main",
            ThrowingDrawable(),
            IconStyleConfig(mode = IconMode.DARK)
        )
        val fromNull = engine.renderIcon(
            "pkg.null/Main",
            null,
            IconStyleConfig(mode = IconMode.TINTED)
        )

        assertNotNull(fromThrowing)
        assertEquals(96, fromThrowing.width)
        assertNotNull(fromNull)
        assertEquals(96, fromNull.width)
    }

    @Test
    fun renderIcon_usesLruCacheForSameConfigAndInvalidatesOnConfigChange() {
        val engine = IconEngine(iconSizePx = 96)
        val drawable = ColorDrawable(Color.RED)

        val cfg1 = IconStyleConfig(mode = IconMode.TINTED, tintHue = 30f, tintIntensity = 0.6f)
        val cfg2 = IconStyleConfig(mode = IconMode.TINTED, tintHue = 210f, tintIntensity = 0.6f)

        val first = engine.renderIcon("pkg.cache/Main", drawable, cfg1)
        val second = engine.renderIcon("pkg.cache/Main", drawable, cfg1)
        val different = engine.renderIcon("pkg.cache/Main", drawable, cfg2)

        assertSame(first, second)
        assertNotSame(first, different)
    }

    @Test
    fun colorTransform_tintedBackgroundColors_keepDarkNeutralBaseWithSubtleHueBleed() {
        val (topBlue, bottomBlue) = ColorTransform.createTintedBackgroundColors(210f, 0.9f)
        val (topRed, _) = ColorTransform.createTintedBackgroundColors(0f, 0.9f)

        assertTrue(Color.blue(topBlue) > Color.red(topBlue))
        assertTrue(Color.red(topRed) > Color.blue(topRed))
        assertTrue(Color.red(bottomBlue) < 60 && Color.green(bottomBlue) < 60)
    }

    @Test
    fun legacyIconProcessor_hasLightEdges_detectsWhiteFramedVsDarkFramed() {
        val whiteFramed = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888).apply {
            eraseColor(Color.WHITE)
        }
        val darkFramed = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888).apply {
            eraseColor(Color.rgb(25, 25, 30))
        }

        assertTrue(LegacyIconProcessor.hasLightEdges(whiteFramed))
        assertFalse(LegacyIconProcessor.hasLightEdges(darkFramed))

        whiteFramed.recycle()
        darkFramed.recycle()
    }

    @Test
    fun iconStyleConfig_autoModeResolvesBasedOnSystemDarkFlag() {
        val autoLight = IconStyleConfig(mode = IconMode.AUTO, isSystemDark = false)
        val autoDark = IconStyleConfig(mode = IconMode.AUTO, isSystemDark = true)

        assertEquals(IconMode.DEFAULT, autoLight.effectiveMode)
        assertEquals(IconMode.DARK, autoDark.effectiveMode)
    }
}
