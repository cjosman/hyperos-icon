package com.hypericon.studio.model

data class DeviceInfo(
    val model: String,
    val androidRelease: String,
    val hyperOsVersion: String,
    val suVersion: String
)

data class ArchiveInspection(
    val archivePath: String,
    val sizeBytes: Long,
    val fileTypeDescription: String,
    val lsSecurityLine: String,
    val sampleEntries: List<String>,
    val detectedDirectorySchema: String,
    val specialFiles: List<String>,
    val samplePngEntry: String?,
    val samplePngResolution: String?
)

data class StockArchiveInspection(
    val archivePath: String,
    val sampleEntries: List<String>,
    val detectedDirectorySchema: String,
    val hasThemeValuesXml: Boolean,
    val hasTransformConfigXml: Boolean,
    val animatingOrFancyEntries: List<String> = emptyList()
)

data class TargetComponentMatch(
    val packageName: String,
    val activityName: String,
    val targetActivity: String?,
    val label: String
)

data class TargetPackageDiagnostics(
    val components: List<TargetComponentMatch> = emptyList(),
    val customizedIconMatches: List<String> = emptyList(),
    val stockAnimatingOrFancyMatches: List<String> = emptyList()
)

data class ThemeInspectionReport(
    val generatedAtIso: String,
    val deviceInfo: DeviceInfo,
    val themeDirListing: List<String>,
    val themeMagicListing: List<String> = emptyList(),
    val compatibilityV12Listing: List<String> = emptyList(),
    val stockArchives: List<StockArchiveInspection> = emptyList(),
    val archiveInspection: ArchiveInspection?,
    val launcherCachePaths: List<String>,
    val matchedSettings: Map<String, List<String>>,
    val targetDiagnostics: TargetPackageDiagnostics = TargetPackageDiagnostics(),
    val markdownReport: String
)
