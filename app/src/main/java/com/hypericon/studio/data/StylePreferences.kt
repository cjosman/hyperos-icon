package com.hypericon.studio.data

import android.content.Context
import android.content.SharedPreferences
import com.hypericon.studio.model.IconMode
import com.hypericon.studio.model.IconStyleConfig
import com.hypericon.studio.model.SafeModeStatus

class StylePreferences(private val prefs: SharedPreferences) {

    constructor(context: Context) : this(
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    )

    companion object {
        private const val PREFS_NAME = "hypericon_style_prefs"
        private const val KEY_MODE = "mode"
        private const val KEY_TINT_HUE = "tint_hue"
        private const val KEY_TINT_INTENSITY = "tint_intensity"
        private const val KEY_DIM_WALLPAPER = "dim_wallpaper"
        private const val KEY_INCREMENTAL_PATCH_ENABLED = "incremental_patch_enabled"

        private const val KEY_WD_LAST_CHECK_MS = "wd_last_check_epoch_ms"
        private const val KEY_WD_LAST_PASSED = "wd_last_check_passed"
        private const val KEY_WD_TRIGGERED = "wd_triggered_recovery"
        private const val KEY_WD_REASON = "wd_recovery_reason"
        private const val KEY_WD_RECOVERY_MS = "wd_recovery_epoch_ms"
    }

    fun load(isSystemDark: Boolean = false): IconStyleConfig {
        val modeName = prefs.getString(KEY_MODE, IconMode.DEFAULT.name)
        val mode = runCatching { IconMode.valueOf(modeName ?: IconMode.DEFAULT.name) }
            .getOrDefault(IconMode.DEFAULT)

        val hue = prefs.getFloat(KEY_TINT_HUE, 212f).coerceIn(0f, 360f)
        val intensity = prefs.getFloat(KEY_TINT_INTENSITY, 0.75f).coerceIn(0.15f, 1.0f)
        val dimWallpaper = prefs.getBoolean(KEY_DIM_WALLPAPER, false)

        return IconStyleConfig(
            mode = mode,
            tintHue = hue,
            tintIntensity = intensity,
            isSystemDark = isSystemDark,
            dimWallpaper = dimWallpaper
        )
    }

    fun save(config: IconStyleConfig) {
        prefs.edit()
            .putString(KEY_MODE, config.mode.name)
            .putFloat(KEY_TINT_HUE, config.tintHue.coerceIn(0f, 360f))
            .putFloat(KEY_TINT_INTENSITY, config.tintIntensity.coerceIn(0.15f, 1.0f))
            .putBoolean(KEY_DIM_WALLPAPER, config.dimWallpaper)
            .apply()
    }

    fun isIncrementalPatchEnabled(): Boolean {
        return prefs.getBoolean(KEY_INCREMENTAL_PATCH_ENABLED, true)
    }

    fun setIncrementalPatchEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_INCREMENTAL_PATCH_ENABLED, enabled).apply()
    }

    fun loadSafeModeStatus(): SafeModeStatus {
        val passedInt = prefs.getInt(KEY_WD_LAST_PASSED, -1)
        val passed = when (passedInt) {
            1 -> true
            0 -> false
            else -> null
        }
        return SafeModeStatus(
            lastCheckEpochMs = prefs.getLong(KEY_WD_LAST_CHECK_MS, 0L),
            lastCheckPassed = passed,
            triggeredRecovery = prefs.getBoolean(KEY_WD_TRIGGERED, false),
            recoveryReason = prefs.getString(KEY_WD_REASON, null),
            recoveryEpochMs = prefs.getLong(KEY_WD_RECOVERY_MS, 0L)
        )
    }

    fun saveSafeModeStatus(status: SafeModeStatus) {
        val passedInt = when (status.lastCheckPassed) {
            true -> 1
            false -> 0
            null -> -1
        }
        prefs.edit()
            .putLong(KEY_WD_LAST_CHECK_MS, status.lastCheckEpochMs)
            .putInt(KEY_WD_LAST_PASSED, passedInt)
            .putBoolean(KEY_WD_TRIGGERED, status.triggeredRecovery)
            .putString(KEY_WD_REASON, status.recoveryReason)
            .putLong(KEY_WD_RECOVERY_MS, status.recoveryEpochMs)
            .apply()
    }
}
