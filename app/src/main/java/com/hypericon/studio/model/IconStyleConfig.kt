package com.hypericon.studio.model

data class IconStyleConfig(
    val mode: IconMode = IconMode.DEFAULT,
    val tintHue: Float = 212f,
    val tintIntensity: Float = 0.75f,
    val isSystemDark: Boolean = false,
    val dimWallpaper: Boolean = false
) {
    val effectiveMode: IconMode
        get() = if (mode == IconMode.AUTO) {
            if (isSystemDark) IconMode.DARK else IconMode.DEFAULT
        } else {
            mode
        }

    fun cacheKeySuffix(): String = when (effectiveMode) {
        IconMode.DEFAULT -> "DEFAULT"
        IconMode.DARK -> "DARK"
        IconMode.TINTED -> "TINTED_${tintHue.toInt()}_${(tintIntensity * 100).toInt()}"
        IconMode.AUTO -> "AUTO"
    }
}
