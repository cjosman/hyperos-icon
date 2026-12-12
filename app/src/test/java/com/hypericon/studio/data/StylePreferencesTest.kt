package com.hypericon.studio.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.hypericon.studio.model.IconMode
import com.hypericon.studio.model.IconStyleConfig
import com.hypericon.studio.model.SafeModeStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class StylePreferencesTest {

    @Test
    fun load_withoutSavedValues_returnsDefaults() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefs = StylePreferences(context.getSharedPreferences("test_defaults_p5", Context.MODE_PRIVATE))

        val loaded = prefs.load(isSystemDark = true)
        assertEquals(IconMode.DEFAULT, loaded.mode)
        assertFalse(loaded.dimWallpaper)
        assertEquals(212f, loaded.tintHue, 0.01f)
        assertEquals(0.75f, loaded.tintIntensity, 0.01f)
        assertTrue(loaded.isSystemDark)
        assertTrue(prefs.isIncrementalPatchEnabled())
    }

    @Test
    fun saveAndLoad_roundTripsStyleIncrementalFlagAndWatchdogStatus() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefs = StylePreferences(context.getSharedPreferences("test_roundtrip_p5", Context.MODE_PRIVATE))

        val custom = IconStyleConfig(
            mode = IconMode.TINTED,
            tintHue = 145f,
            tintIntensity = 0.88f,
            dimWallpaper = true
        )
        prefs.save(custom)
        prefs.setIncrementalPatchEnabled(false)
        prefs.saveSafeModeStatus(SafeModeStatus(lastCheckEpochMs = 999L, lastCheckPassed = true))

        val restored = prefs.load(isSystemDark = false)
        assertEquals(IconMode.TINTED, restored.mode)
        assertEquals(145f, restored.tintHue, 0.01f)
        assertEquals(0.88f, restored.tintIntensity, 0.01f)
        assertTrue(restored.dimWallpaper)
        assertFalse(prefs.isIncrementalPatchEnabled())
        assertEquals(true, prefs.loadSafeModeStatus().lastCheckPassed)

        // Clamping check
        prefs.save(
            IconStyleConfig(
                mode = IconMode.DARK,
                tintHue = 999f,
                tintIntensity = 0.01f
            )
        )
        val clamped = prefs.load()
        assertEquals(360f, clamped.tintHue, 0.01f)
        assertEquals(0.15f, clamped.tintIntensity, 0.01f)
    }
}
