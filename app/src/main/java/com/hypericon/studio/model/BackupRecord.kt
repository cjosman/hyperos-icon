package com.hypericon.studio.model

enum class BackupState {
    FILE_BACKED_UP,
    ORIGINAL_ABSENT
}

enum class BackupStatus {
    CREATED,
    ALREADY_EXISTS,
    FAILED
}

data class BackupRecord(
    val status: BackupStatus,
    val backupState: BackupState?,
    val sourcePath: String,
    val backupPath: String?,
    val sha256: String?,
    val sizeBytes: Long = 0L,
    val selinuxAndPermLine: String? = null,
    val previousIsDefaultIcon: String? = null,
    val createdAtIso: String? = null,
    val message: String = ""
) {
    val isReadyForInjection: Boolean
        get() = status != BackupStatus.FAILED && backupState != null
}
