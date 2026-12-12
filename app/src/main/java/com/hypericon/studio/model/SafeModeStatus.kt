package com.hypericon.studio.model

data class SafeModeStatus(
    val lastCheckEpochMs: Long = 0L,
    val lastCheckPassed: Boolean? = null,
    val triggeredRecovery: Boolean = false,
    val recoveryReason: String? = null,
    val recoveryEpochMs: Long = 0L
)
