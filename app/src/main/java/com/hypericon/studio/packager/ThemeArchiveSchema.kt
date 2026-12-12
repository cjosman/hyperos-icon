package com.hypericon.studio.packager

data class ThemeArchiveSchema(
    val iconDirPrefix: String = DEFAULT_ICON_DIR_PREFIX,
    val stockArchivePath: String? = null,
    val preservedMetaEntries: Map<String, ByteArray> = emptyMap(),
    val hasThemeValuesXml: Boolean = false,
    val hasTransformConfigXml: Boolean = false
) {
    companion object {
        const val DEFAULT_ICON_DIR_PREFIX = "res/drawable-xxhdpi/"
    }

    fun iconEntryPath(fileName: String): String {
        val prefix = when {
            iconDirPrefix.isEmpty() -> ""
            iconDirPrefix.endsWith("/") -> iconDirPrefix
            else -> "$iconDirPrefix/"
        }
        return "$prefix$fileName"
    }
}
