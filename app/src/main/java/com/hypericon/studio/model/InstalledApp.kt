package com.hypericon.studio.model

data class InstalledApp(
    val packageName: String,
    val activityName: String,
    val label: String,
    val targetActivity: String? = null,
    val versionCode: Long = 0L,
    val lastUpdateTime: Long = 0L
) {
    val normalizedActivityName: String
        get() {
            val trimmed = activityName.trim()
            return when {
                trimmed.isEmpty() -> ""
                trimmed.startsWith(".") -> "$packageName$trimmed"
                !trimmed.contains('.') -> "$packageName.$trimmed"
                else -> trimmed
            }
        }

    val componentKey: String
        get() = "$packageName/$normalizedActivityName"
}
